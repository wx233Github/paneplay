package com.guanlan.compare.ui

import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.guanlan.compare.ui.theme.MenuClosedScale
import com.guanlan.compare.ui.theme.rememberMenuExpandSpec
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import kotlin.math.max
import kotlin.math.min

/**
 * 全项目**唯一**的下拉菜单外壳（用户 2026-10-18 拍板：所有下拉统一成参考图的菜单观感）。
 *
 * 为什么不用 M3 `DropdownMenu`：它按「start 对齐父容器 → end 对齐父容器 → 贴窗口边缘」挑位置，
 * 而**贴窗口那两条边距是 0**、也没有 margin 参数（已核对源码与官方文档）。于是同一份代码下
 * ⋮ 菜单走 end 对齐（看起来有 16dp 边距）、倍速菜单走贴窗口（贴边）—— 不可配置。
 *
 * 做法：**自己算一次位置**（[MenuPopupPositionProvider]，候选顺序与 M3 一致，只把「贴窗口」
 * 那一档改成「离窗口边留 [MenuEdgeMargin]」）。位置在布局前就算好 —— 没有测量、没有事后补偿，
 * 因此不会「第一次和第二次出现的位置不一样」，也没有首帧跳动。
 *
 * 外观仍用 M3 的 `Surface` + 调用方传入的 `DropdownMenuItem`；圆角/底色/宽度策略与改造前一致。
 *
 * ⚠ **锚点由调用方负责**：本组件必须放进**只包触发件**的 wrap `Box`（图标/文字按钮/箭头），
 * 否则菜单会跑到整行的左边缘（真机 2026-10-02 控制面板参考路、2026-10-18 解码方式各犯一次）。
 */
@Composable
internal fun AppDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    containerColor: Color = MenuDefaults.containerColor,
    content: @Composable ColumnScope.() -> Unit,
) {
    // 与 M3 同款：先记「目标为 true」，退场动画跑完再真正移除 Popup
    val expandedState = remember { MutableTransitionState(false) }
    expandedState.targetState = expanded
    if (!expandedState.currentState && !expandedState.targetState) return

    val screenWidth = LocalConfiguration.current.screenWidthDp.dp
    val maxWidth = (screenWidth - 32.dp).coerceAtLeast(MinMenuWidth)
    // 边距与间距在这里换算成像素：定位器只吃像素（`calculatePosition` 全是整数坐标）
    val density = LocalDensity.current
    val edgeMarginPx = with(density) { MenuEdgeMargin.roundToPx() }
    val gapPx = with(density) { MenuAnchorGap.roundToPx() }
    // 缩放原点由定位器算、用**普通对象**带出来（不走 State：布局期写 State 会触发重组，
    // 而原点只在绘制期读）。中心缩放会让边框四面一起外扩，读起来像在抖。
    val origin = remember { MenuTransformOrigin() }
    val expandSpec = rememberMenuExpandSpec()

    Popup(
        popupPositionProvider = remember(edgeMarginPx, gapPx) {
            MenuPopupPositionProvider(
                edgeMarginPx = edgeMarginPx,
                gapPx = gapPx,
                onOrigin = { origin.value = it },
            )
        },
        onDismissRequest = onDismissRequest,
        // focusable = true：外点与返回键都能关（与 M3 菜单一致）
        properties = PopupProperties(focusable = true),
    ) {
        // ⚠ 进场动画**只改绘制层**：一旦用 `AnimatedVisibility` 之类会改变「是否参与布局」的容器，
        // 首帧 `Popup` 量到的尺寸就是 0/半成品，定位器按错误尺寸算位置 → 下一帧再挪一次
        // （真机 2026-10-20 报「菜单边框跳动」）。故内容恒定按最终尺寸布局，缩放/淡入走 graphicsLayer。
        val transition = updateTransition(expandedState, label = "menu")
        val scale by transition.animateFloat(transitionSpec = { expandSpec }) {
            if (it) 1f else MenuClosedScale
        }
        val alpha by transition.animateFloat(transitionSpec = { expandSpec }) {
            if (it) 1f else 0f
        }
        Surface(
            modifier = Modifier
                .widthIn(min = MinMenuWidth, max = maxWidth)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    this.alpha = alpha
                    this.transformOrigin = origin.value
                },
            shape = MaterialTheme.shapes.large,
            color = containerColor,
            tonalElevation = MenuDefaults.TonalElevation,
            shadowElevation = MenuDefaults.ShadowElevation,
        ) {
            Column(
                Modifier
                    .width(IntrinsicSize.Max)
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = MenuVerticalPadding),
            ) {
                content()
            }
        }
    }
}

/**
 * 菜单定位：候选顺序照 M3（start→end→贴窗口），只是贴窗口时**留 [MenuEdgeMargin]**。
 *
 * 全部用整数像素算，`calculatePosition` 在布局前调用，因此结果唯一、可重复 —— 不会出现
 * 「第一次和第二次不一样」。
 */
internal class MenuPopupPositionProvider(
    private val edgeMarginPx: Int = 0,
    private val gapPx: Int = 0,
    private val onOrigin: (TransformOrigin) -> Unit = {},
) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val x =
            menuPositionX(
                anchorLeft = anchorBounds.left,
                anchorRight = anchorBounds.right,
                menuWidth = popupContentSize.width,
                windowWidth = windowSize.width,
                margin = edgeMarginPx,
                rtl = layoutDirection == LayoutDirection.Rtl,
            )
        val y =
            menuPositionY(
                anchorTop = anchorBounds.top,
                anchorBottom = anchorBounds.bottom,
                menuHeight = popupContentSize.height,
                windowHeight = windowSize.height,
                gap = gapPx,
                margin = edgeMarginPx,
            )
        onOrigin(
            menuTransformOrigin(
                anchor = anchorBounds,
                menu = IntRect(x, y, x + popupContentSize.width, y + popupContentSize.height),
            ),
        )
        return IntOffset(x, y)
    }
}

/** 缩放原点在布局期算好、绘制期读 —— 用普通字段而不是 State（布局期写 State 会引发重组）。 */
internal class MenuTransformOrigin {
    var value: TransformOrigin = TransformOrigin(0f, 0f)
}

/**
 * 缩放原点：取菜单与锚点**相交区域**的中心（M3 同款）—— 菜单在锚点下方就往上方那角长，
 * 在右侧就往左侧那角长。取中心缩放会让边框四面一起外扩，看起来像在抖。
 */
internal fun menuTransformOrigin(anchor: IntRect, menu: IntRect): TransformOrigin {
    val pivotX =
        when {
            menu.left >= anchor.right -> 0f
            menu.right <= anchor.left -> 1f
            menu.width == 0 -> 0f
            else -> {
                val center = (max(anchor.left, menu.left) + min(anchor.right, menu.right)) / 2
                (center - menu.left).toFloat() / menu.width
            }
        }
    val pivotY =
        when {
            menu.top >= anchor.bottom -> 0f
            menu.bottom <= anchor.top -> 1f
            menu.height == 0 -> 0f
            else -> {
                val center = (max(anchor.top, menu.top) + min(anchor.bottom, menu.bottom)) / 2
                (center - menu.top).toFloat() / menu.height
            }
        }
    return TransformOrigin(pivotX, pivotY)
}

/**
 * 水平落点：① 左边缘对齐锚点左边缘；② 放不下就右边缘对齐锚点右边缘；③ 仍放不下就贴窗口
 * —— 但留 [margin]，🚫 不贴到 0（M3 就是 0，那正是"菜单贴边"的来源）。
 *
 * 最后再夹一次，保证菜单**完整落在窗口内且两侧都不小于 margin**（窄窗口下两边冲突时以左侧为准）。
 */
internal fun menuPositionX(
    anchorLeft: Int,
    anchorRight: Int,
    menuWidth: Int,
    windowWidth: Int,
    margin: Int,
    rtl: Boolean,
): Int {
    val startAligned = if (rtl) anchorRight - menuWidth else anchorLeft
    val endAligned = if (rtl) anchorLeft else anchorRight - menuWidth
    val flushRight = windowWidth - margin - menuWidth
    val x =
        when {
            startAligned >= margin && startAligned + menuWidth <= windowWidth - margin -> startAligned
            endAligned >= margin && endAligned + menuWidth <= windowWidth - margin -> endAligned
            else -> flushRight
        }
    val upper = max(margin, windowWidth - margin - menuWidth)
    return min(max(x, margin), upper)
}

/**
 * 竖直落点：① 在锚点下方（留 [gap]）；② 放不下就上方；③ 都放不下就夹进窗口（两侧留 [margin]）。
 */
internal fun menuPositionY(
    anchorTop: Int,
    anchorBottom: Int,
    menuHeight: Int,
    windowHeight: Int,
    gap: Int,
    margin: Int,
): Int {
    val below = anchorBottom + gap
    val above = anchorTop - gap - menuHeight
    val y =
        when {
            below + menuHeight <= windowHeight - margin -> below
            above >= margin -> above
            else -> windowHeight - margin - menuHeight
        }
    val upper = max(margin, windowHeight - margin - menuHeight)
    return min(max(y, margin), upper)
}

/**
 * 菜单**右边缘**离屏幕边的最小距离。
 *
 * 🚫 不得改成 0：改成 0 就回到「菜单贴着屏幕边」的老问题（真机 2026-10-19 倍速菜单）。
 */
internal val MenuEdgeMargin = 16.dp

/** 菜单与触发件的竖直间距（留一点更像"从按钮下展开"）。 */
internal val MenuAnchorGap = 4.dp

/** 菜单内容上下内边距（与 M3 `DropdownMenu` 的 `DropdownMenuVerticalPadding` 同档）。 */
internal val MenuVerticalPadding = 8.dp

/** 菜单进场缩放起点（M3 同档；减动效不影响：只改缩放幅度，不额外加时长）。 */
internal const val MenuEnterScale = 0.9f

/** 菜单**最小宽度**：命令型菜单只有一项时不该缩成比触发图标还窄的窄条。 */
internal val MinMenuWidth = 112.dp
