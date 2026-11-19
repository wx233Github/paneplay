package com.guanlan.compare.ui

import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Alignment
import com.guanlan.compare.ui.theme.MenuShiftDistance
import com.guanlan.compare.ui.theme.rememberMenuEnterSpec
import com.guanlan.compare.ui.theme.rememberMenuExitSpec
import com.guanlan.compare.ui.theme.rememberMenuFadeSpec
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
 * **锚点由调用方负责**：本组件必须放进**只包触发件**的 wrap `Box`（图标/文字按钮/箭头），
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

    val screenWidth = LocalConfiguration.current.screenWidthDp.dp
    val maxWidth = (screenWidth - 32.dp).coerceAtLeast(MinMenuWidth)
    // 边距与间距在这里换算成像素：定位器只吃像素（`calculatePosition` 全是整数坐标）
    val density = LocalDensity.current
    val edgeMarginPx = with(density) { MenuEdgeMargin.roundToPx() }
    val gapPx = with(density) { MenuAnchorGap.roundToPx() }
    // 「菜单在触发件上方还是下方」由定位器算、用**普通对象**带出来（布局期写 State 会触发重组）
    val placement = remember { MenuPlacement() }
    // 直接读全局档位，**不能**读 `LocalMenuMotion.current`：CompositionLocal 的默认值
    // 只求值一次并缓存，用户改设置后菜单拿到的还是旧档位（真机 2026-10-22 报「切换没用」）。
    val motion = MenuMotionState.current
    val fadeSpec = rememberMenuFadeSpec(motion)
    // 展开/收回各自的规格：收回按用户拍板取展开的 60%（展开 920ms 时收回不能也 920ms）
    val enterSpec = rememberMenuEnterSpec(motion)
    val exitSpec = rememberMenuExitSpec(motion)
    // 菜单最终高度：**必须存在 Popup 外**。Popup 的内容每次「开→关→开」都会重建，
    // 放在里面 remember 会归零 → 外层定高盒子（= Popup 窗口高度）塌成 0 → 空白一帧 = 闪一下。
    // 真机 2026-10-25 实测：单次打开不闪、连续开关才闪，正是这条。
    var fullHeightPx by remember { mutableIntStateOf(0) }
    var pendingMeasure by remember { mutableStateOf(true) }
    LaunchedEffect(expanded) { if (expanded) pendingMeasure = true }

    // 动画状态**必须放在 Popup 外**：Popup 内容每次「开→关→开」都会重建，而 `currentState`
    // 只在动画真正跑完才翻转 —— 中途打断时 `!current && !target` 会让 Popup 当场销毁又重建，
    // 窗口空白一帧 = 闪一下（真机 2026-10-25：单次打开不闪、连续开关才闪）。
    // 现在自己记「还要不要活」，只在收回动画真的归零后才销毁。
        val transition = updateTransition(expandedState, label = "menu")
        val alpha by transition.animateFloat(
            // 展开：先亮（80ms）；**收回：跟着缩回的节奏淡出**，否则 80ms 就淡没了、
            // 根本看不到高度在缩（真机 2026-10-22 报「反向收回也没有」）。
            transitionSpec = { if (targetState) fadeSpec else exitSpec },
        ) { if (it) 1f else 0f }
        // **整层 alpha 只服务收回**（用户 2026-11-11：「收起按以前的来」）：
        // 展开时 snap 到 1 —— 卡片第一帧就是实色，投影满强度跟着长（「新甲」，2026-11-10 拍板）；
        // 收回时仍按 exitSpec 淡出 —— 与 2026-10-22 的老行为一致，收得利落，不会盯着一条越缩越细的实心卡片。
        // 🚫 不要把它改成展开也用 fadeSpec：那等于把「影子先立起来」那个报障放回来。
        val layerAlpha by transition.animateFloat(
            transitionSpec = { if (targetState) snap() else exitSpec },
        ) { if (it) 1f else 0f }
        val reveal by transition.animateFloat(
            // `Transition.Segment` 给的是 initialState/targetState：targetState=true 表示正在展开
            transitionSpec = { if (targetState) enterSpec else exitSpec },
        ) { if (it) 1f else 0f }
        // ⑥ 落位 / ⑦ 滑入：只动绘制位移（不改布局，碰不到定位）
        val shift by transition.animateFloat(
            // `Transition.Segment` 给的是 initialState/targetState：targetState=true 表示正在展开
            transitionSpec = { if (targetState) enterSpec else exitSpec },
        ) { if (it) 0f else 1f }
    var keepAlive by remember { mutableStateOf(expanded) }
    if (expanded) keepAlive = true
    if (keepAlive && !expanded && reveal <= 0.001f) keepAlive = false
    if (!keepAlive) return
    Popup(
        popupPositionProvider = remember(edgeMarginPx, gapPx) {
            MenuPopupPositionProvider(
                edgeMarginPx = edgeMarginPx,
                gapPx = gapPx,
                onPlacedAbove = { placement.opensUp = it },
            )
        },
        onDismissRequest = onDismissRequest,
        // focusable = true：外点与返回键都能关（与 M3 菜单一致）
        properties = PopupProperties(focusable = true),
    ) {
        // 进场动画：**卡片真的长高**（用户 2026-10-20 选定方案 B —— 圆角与阴影全程跟着卡片走）。
        // 不许缩放：带阴影的卡片缩放时阴影逐帧重算，边框会闪（真机实测关掉系统动画就不闪）。
        // 🚫 也不许再给**整层** alpha 淡入（用户 2026-11-10 逐帧核对后拍板 → 改「新甲」）：
        //    容器底与页面底只差 12/255，整层淡到 0.6 时卡片本体看不见，而投影是往暗方向叠、
        //    同样的 alpha 先被眼睛读到 —— 观感就是「影子先立起来、卡片后长出来」，落定那一下
        //    影子还会突然变实。现在卡片第一帧就是实色，影子跟着它一起长。
        // 高度在变 = 布局尺寸在变，所以**外层用一个固定高度的空盒子把 Popup 撑住**，
        //    窗口尺寸恒定 → 定位器不会每帧重算（历史坑：跳动 / 偏移都出在「尺寸驱动位置」上）。

        // 只量不画：拿到菜单**最终高度**，给外层当定高（也用于把卡片高度从 0 长到它）。
        // 两条禁令（都由真机录屏逐帧取证得来）：
        // ① 动画期间不得写状态 —— 动画每帧高度都在变，测量再写状态会形成「写 → 重组 → 再测量」的
        //    回环，某帧量到半成品就画出空卡片（2026-10-23：内容每约 280ms 掉一帧）。
        // ② **绝不能把高度复位成 0** —— 外层定高盒子的高度就是 Popup 窗口高度，归零那一帧整个窗口
        //    塌成 0 高、界面空白，下一帧再撑回来，肉眼就是「闪一下」。连续开关必现（2026-10-25 真机：
        //    单次打开不闪，只有连续开关才闪）。旧值先留着当兜底，测到新值再替换。
        SubcomposeLayout { constraints ->
            val placeable = subcompose("menuHeight") {
                MenuCard(
                    containerColor = containerColor,
                    maxWidth = maxWidth,
                    modifier = Modifier.clearAndSetSemantics {},
                    content = content,
                )
            }.firstOrNull()?.measure(
                // maxHeight 必须给上界：卡片内部是 verticalScroll，收到无限高约束会直接抛异常
                Constraints(maxWidth = constraints.maxWidth, maxHeight = constraints.maxHeight),
            )
            val h = placeable?.height ?: 0
            // 每次展开只写一次：旧高度继续兜底，测到新值才替换（绝不清零）。
            if (pendingMeasure && h > 0) {
                pendingMeasure = false
                if (h != fullHeightPx) fullHeightPx = h
            }
            layout(0, 0) {}
        }

        val cardHeightDp = with(density) { (fullHeightPx * reveal).toInt().toDp() }
        val fullHeightDp = with(density) { fullHeightPx.toDp() }
        val shiftPx = with(density) { MenuShiftDistance.toPx() } * shift
        Box(
            Modifier
                .height(fullHeightDp)
                .graphicsLayer {
                    // 用 `layerAlpha` 而不是 `alpha`：`layerAlpha` 在展开方向是 snap（第一帧实色）、
                    // 只在收回方向才淡出。整层淡入会让「几乎等于页面色」的卡片底先隐形、只剩投影可读
                    // （用户 2026-11-10 报「阴影后置、抖一下」），所以展开那一侧必须跳变。
                    this.alpha = layerAlpha
                    when (motion.effect) {
                        MenuEffect.DROP -> translationY = -shiftPx
                        MenuEffect.SLIDE -> translationX = shiftPx
                        else -> Unit
                    }
                },
            contentAlignment = if (placement.opensUp) Alignment.BottomStart else Alignment.TopStart,
        ) {
            MenuCard(
                containerColor = containerColor,
                maxWidth = maxWidth,
                modifier = Modifier.height(cardHeightDp),
                // ⑧ 逐项浮现：高度先长，内容再多淡一层（近似“一项项出现”）
                contentAlpha = if (motion.effect == MenuEffect.FADE) alpha else 1f,
                content = content,
            )
        }
    }
}

/**
 * 菜单卡片本体（一处实现，两处使用：测量副本 + 可见卡片）。
 *
 * 高度由调用方给（`Modifier.height(...)`）—— 展开时从 0 长到最终高度，圆角与阴影始终跟着卡片走。
 */
@Composable
private fun MenuCard(
    containerColor: Color,
    maxWidth: Dp,
    modifier: Modifier,
    contentAlpha: Float = 1f,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.widthIn(min = MinMenuWidth, max = maxWidth),
        shape = MaterialTheme.shapes.large,
        color = containerColor,
        tonalElevation = MenuDefaults.TonalElevation,
        shadowElevation = MenuDefaults.ShadowElevation,
    ) {
        Column(
            Modifier
                .width(IntrinsicSize.Max)
                .verticalScroll(rememberScrollState())
                .padding(vertical = MenuVerticalPadding)
                .graphicsLayer { alpha = contentAlpha },
        ) {
            content()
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
    private val onPlacedAbove: (Boolean) -> Unit = {},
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
        onPlacedAbove(y < anchorBounds.top)
        return IntOffset(x, y)
    }
}

/** 「菜单落在触发件上方」的标记：布局期写、绘制期读（普通字段，不触发重组）。 */
internal class MenuPlacement {
    var opensUp: Boolean = false
}

/**
 * 水平落点：**左边缘对齐锚点，再平移入库**（与 Floating UI 的 `shift` + `padding` 同义）。
 *
 * `x = clamp(锚点左, margin, 窗口宽 − margin − 菜单宽)` —— 放不下时**只平移、不改对齐**。
 *
 * 没有「右边缘对齐锚点」这一档：那是 M3 的候选顺序（start→end→贴窗口），在「同一控制条上
 * 相邻两个触发件」时会让两个菜单一左一右（真机 2026-10-20 报倍速菜单偏移到左边）；
 * 主流做法（Floating UI / Popper）只平移。
 * 也不许贴到 0：两侧一律留 [margin]（M3 贴窗口那档是 0，正是「菜单贴边」的来源）。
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
    val upper = max(margin, windowWidth - margin - menuWidth)
    return startAligned.coerceIn(margin, upper)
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
 * 不得改成 0：改成 0 就回到「菜单贴着屏幕边」的老问题（真机 2026-10-19 倍速菜单）。
 */
internal val MenuEdgeMargin = 16.dp

/** 菜单与触发件的竖直间距（留一点更像"从按钮下展开"）。 */
internal val MenuAnchorGap = 4.dp

/** 菜单内容上下内边距（与 M3 `DropdownMenu` 的 `DropdownMenuVerticalPadding` 同档）。 */
internal val MenuVerticalPadding = 8.dp

/** 菜单进场缩放起点（M3 同档；减动效不影响：只改缩放幅度，不额外加时长）。 */
internal const val MenuEnterScale = 0.9f

/**
 * 菜单**最小宽度**。
 *
 * 112dp 只够「命令型菜单」两项短词；设置页的选择行要同时排下「单选圈 + 液态玻璃」，
 * 112dp 会把档位名挤成省略号（用户 2026-11-12 拍板统一选择行后定到 200dp）。
 * 命令型菜单变宽没有副作用：它本来就 `widthIn(min = …, max = 屏宽 − 32dp)`，内容短就短用。
 */
internal val MinMenuWidth = 200.dp
