package com.guanlan.compare.ui.glass

import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.guanlan.compare.ui.theme.Scrim

/**
 * 浮起的面板卡片（「显示方式 / 视频信息 / 顶栏玻璃调参」这几个面板的唯一外壳）。
 *
 * 默认形态是**四周留白的独立卡片**，不是贴屏幕下沿的"托底窗"：真机对照图里参考实现的面板
 * 下沿离屏幕底还有一段距离、四角全圆、左右也不贴边（`FloatingPlayerPanel` 默认就是留边居中式的定位）。
 * 例外是 [bottomAligned] = true 的贴底档（给「要边看顶栏边调」的调参面板用）。
 *
 * ## 为什么不用 `ModalBottomSheet`
 * M3 那个把「内容滚动」和「面板位置」联动在一起：内容一滚，整块面板跟着上下跑、还能往下拽关掉。
 * 参考实现（only_player 的 `FloatingPlayerPanel` / `QuickSettingsDialog`）不是这个行为 ——
 * 它是一块**停住不动的圆角面板**，只有面板内部的内容在滚；出场是**淡入 + 轻微放大**，
 * 不是从底部滑上来的位移。用户 2026-10 明确要的就是后者（并明确否掉前者）。
 *
 * ## 两条行为契约（都有用户报障背景）
 * 1. **面板不动**：滚动只发生在 [content] 自己的滚动容器里（本组件不挂任何拖拽手势 →
 *    「往下拽就关」这件事在这套实现里根本不存在）。
 * 2. **关只有两种**：点面板外的空白、按系统返回。`BackHandler` 必须注册在本组件里 ——
 *    `Dialog` 档是窗口级、不注册的话系统返回会落到 Activity 默认处理（回桌面，真机报过两次）。
 *
 * @param fixedHeight 传具体值 = **固定高度**（显示方式那类"选择器面板"）；
 *   传 `null` = **自适应高度**（视频信息那类"内容面板"：内容多少就多高，超过上限才滚）。
 */
@Composable
internal fun BottomPanel(
    /** 面板标题；传 null 表示不要标题（如「视频信息」：那行文件名本身就是标题）。 */
    title: String?,
    onDismiss: () -> Unit,
    /**
     * 标题栏右侧插槽（可选）：放「从文件管理器选择」这类入口图标。
     * 不影响其他面板（默认为 null，标题仍占满整行居中）。
     */
    titleAction: (@Composable () -> Unit)? = null,
    /**
     * 底部固定动作条（可选）：贴在卡片下沿、**不随内容滚动**。
     * 用于「选中某行后才出现」的操作按钮（如更换视频面板的「替换 / 加到空槽」）。
     * 不动滚动区高度：由外壳按内容 + 动作条一起撑高（自适应档）。
     */
    footer: (@Composable () -> Unit)? = null,
    /**
     * 标题下的**固定头**（可选）：放在滚动区之外、不随内容滚动。
     * 用于「搜索 + 筛选 + 排序」这类要始终钉在列表上方的控件（可配合 [contentScrollState] 做收拢动画）。
     */
    header: (@Composable () -> Unit)? = null,
    /** 标题是否左对齐（默认居中；传 true = 靠左，与「更换视频」面板一致）。 */
    titleAlignStart: Boolean = false,
    /** 标题行竖直内边距（默认 8dp；紧凑面板可传更小值缩短标题与内容的间距）。 */
    titleVerticalPadding: androidx.compose.ui.unit.Dp = 8.dp,
    /**
     * 外部传入的内容 `ScrollState`（可选）：传了就用它驱动内容滚动，调用方可读 `value`
     * 做「搜索框随滚动收拢」这类动画。
     */
    contentScrollState: androidx.compose.foundation.ScrollState? = null,
    /**
     * 内容是否由外壳包一层 `verticalScroll`。传 `false` = 内容自己滚（如 `LazyColumn`），
     * 外壳只做裁剪、不再套滚动容器 —— 否则 `LazyColumn` 嵌在 `verticalScroll` 里会抛
     * 「infinite maximum height」且不虚拟化（长列表必卡）。
     */
    scrollable: Boolean = true,
    modifier: Modifier = Modifier,
    fixedHeight: Dp? = null,
    /**
     * 自适应档的**高度上限**（`fixedHeight == null` 时才用）。
     *
     * 传屏幕高度的某个比例，让面板"装得下就贴着内容收、装不下才滚" —— 写死固定高度会出现
     * 「内容全都显示完了、下面那截空白照样能滚」（用户报障）。
     */
    maxHeight: Dp? = null,
    /**
     * 遮罩强度；0f = **不要暗压**（要一边看底下的内容一边调参数的面板用）。
     *
     * `DialogProperties` 没有 dim 参数，只能落到 window：不设就吃系统默认
     * `android:backgroundDimAmount = 0.6`（真机截图实测 0.59）。取 0f 时**连窗口级的
     * `FLAG_DIM_BEHIND` 一起摘掉** —— 只 `setDimAmount(0f)` 而留着 flag，某些版本上仍会压一层。
     * 同窗口档（[sameWindow] = true）没有窗口可设，dim 由本组件自己画成黑底透明度。
     */
    dim: Float = Scrim.Modal,
    /**
     * `true` = 面板贴屏幕底（离底 16dp + 导航栏留位），`false` = 竖直居中。
     *
     * 贴底档给「边看顶栏边调」的面板用：居中的对话框正好盖住顶栏，用户没法对着顶栏拖滑杆。
     */
    bottomAligned: Boolean = false,
    /**
     * `true` = 面板作为**同窗口浮层**渲染（不建 `Dialog` 窗口），默认 `false` = 原 `Dialog` 窗口形态。
     *
     * 更换视频面板必须用同窗口档：`Dialog` 是独立窗口，里面 `requestFocus` + `keyboard.show()`
     * 拉不起输入法（用户 2026-11-23 报「搜索框点了不弹键盘」），而播放列表的搜索（同窗口浮层）
     * 正常 —— 把它换成页面内浮层后输入法行为与播放列表一致。其余面板保持 `Dialog` 不动。
     */
    sameWindow: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    BackHandler(enabled = true) { onDismiss() }
    // 出场：淡入 + 缩放（0.96 → 1）。参考实现用的就是这一对，没有位移。
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val progress by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = tween(durationMillis = 180),
        label = "bottomPanelEnter",
    )

    if (sameWindow) {
        // 同窗口浮层：不建 Dialog 窗口，直接在页面内叠一层遮罩 + 卡片。
        // 输入法在同一窗口里正常工作（Dialog 窗口里 requestFocus/keyboard.show 不弹，用户 2026-11-23 报）。
        Box(Modifier.fillMaxSize()) {
            // 遮罩 + 点空白关闭：dim 直接画成黑底透明度（Dialog 档的 dim 由 window FLAG_DIM_BEHIND 负责）。
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = dim.coerceIn(0f, 1f)))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss,
                    ),
            )
            // 评审 2026-11-29：输入法让位交给卡片自身的 imePadding()（Compose 随键盘动画平滑更新），
            // 不再用手写 animateDpAsState 追踪 ime inset。安全区留位保留在这一层 Box。
            Box(
                Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout)),
                contentAlignment = if (bottomAligned) Alignment.BottomCenter else Alignment.Center,
            ) {
                BottomPanelCard(
                    modifier = modifier.imePadding(),
                    progress = progress,
                    title = title,
                    titleAction = titleAction,
                    footer = footer,
                    header = header,
                    titleAlignStart = titleAlignStart,
                    titleVerticalPadding = titleVerticalPadding,
                    contentScrollState = contentScrollState,
                    scrollable = scrollable,
                    fixedHeight = fixedHeight,
                    maxHeight = maxHeight,
                    insetNavigationBar = false,
                    content = content,
                )
            }
        }
    } else {
        Dialog(
            onDismissRequest = onDismiss,
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            // 面板遮罩强度：`DialogProperties` 没有 dim 参数，必须落到 window。
            // 不设就是系统默认 `android:backgroundDimAmount = 0.6`（真机截图实测 0.59），
            // 与预测返回的层间压暗不一致；默认统一取 `Scrim.Modal`（0.32，对齐 Material 3 scrim）。
            // 只改遮罩强度，**不要**动下面那层「点外面关闭」的透明点击区（它跟 dim 无关）。
            val panelView = LocalView.current
            SideEffect {
                val window = (panelView.parent as? DialogWindowProvider)?.window ?: return@SideEffect
                if (dim > 0f) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
                    window.setDimAmount(dim.coerceIn(0f, 1f))
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
                    window.setDimAmount(0f)
                }
            }
            // 默认居中浮起（照 Muiix `WindowDialog` 的口径：`DialogContentLayout` + `outsideMargin`
            // 四边留白 + `maxWidth` 上限 + `cornerRadius` 全圆角）。**默认不是贴屏幕下沿的托底窗**；
            // 贴底档只给调参面板（居中正好盖住顶栏）。
            Box(
                Modifier.fillMaxSize(),
                contentAlignment = if (bottomAligned) Alignment.BottomCenter else Alignment.Center,
            ) {
                // 点面板外的空白关闭（吃掉点击、不留涟漪）
                Box(
                    Modifier
                        .fillMaxSize()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onDismiss,
                        ),
                )
                BottomPanelCard(
                    modifier = modifier,
                    progress = progress,
                    title = title,
                    titleAction = titleAction,
                    footer = footer,
                    header = header,
                    titleAlignStart = titleAlignStart,
                    titleVerticalPadding = titleVerticalPadding,
                    contentScrollState = contentScrollState,
                    scrollable = scrollable,
                    fixedHeight = fixedHeight,
                    maxHeight = maxHeight,
                    insetNavigationBar = bottomAligned,
                    content = content,
                )
            }
        }
    }
}

/**
 * 面板卡片本体（底、圆角、留白、进出动画、标题 / 固定头 / 滚动内容 / 动作条）。
 *
 * 抽出来给两种宿主共用一份，保证 `Dialog` 档与同窗口档视觉一致：**唯一差异**是
 * `insetNavigationBar` —— `Dialog` 贴底档要在卡片下沿补导航栏留位；同窗口档的安全区留位
 * 已由外层系统栏留位与 `imePadding()` 负责，这里不再叠。
 */
@Composable
private fun BottomPanelCard(
    modifier: Modifier,
    progress: Float,
    title: String?,
    titleAction: (@Composable () -> Unit)?,
    footer: (@Composable () -> Unit)?,
    header: (@Composable () -> Unit)?,
    titleAlignStart: Boolean,
    titleVerticalPadding: Dp,
    contentScrollState: androidx.compose.foundation.ScrollState?,
    scrollable: Boolean,
    fixedHeight: Dp?,
    maxHeight: Dp?,
    insetNavigationBar: Boolean,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        // 四角全圆（不再只圆上面两个角）——参考实现是**独立浮起的一张卡片**
        shape = RoundedCornerShape(28.dp),
        modifier = modifier
            // 四周留白：左右 16dp、下方 24dp。 别做成贴屏幕下沿的"托底窗"：
            // 真机对照图里参考的面板下沿离屏幕底还有一段（用户明确否定贴底形态）。
            // 照参考的 `AppDialogDefaults.dialogMargin = 16.dp`：四边各 16dp。
            // 不要在这里再叠 `widthIn(max = 520.dp)` —— 参考的宽度上限是
            // 「屏宽 − 2 × 16dp」（跟屏幕走），写死 520 会在宽屏上再砍一刀，
            // 那正是「两边间距显得大」的来源（用户报障）。
            .padding(16.dp)
            // 贴底档：卡片下沿要离系统手势区/导航栏一段，否则最后一行压在手势条上
            .then(if (insetNavigationBar) Modifier.navigationBarsPadding() else Modifier)
            .fillMaxWidth()
            .then(
                if (fixedHeight != null) {
                    Modifier.height(fixedHeight)
                } else {
                    // 自适应高度：内容多少就多高，超上限才滚（上限留出顶栏与安全区）
                    Modifier.heightIn(max = maxHeight ?: 560.dp)
                },
            )
            .graphicsLayer {
                alpha = progress
                val scale = 0.96f + 0.04f * progress
                scaleX = scale
                scaleY = scale
            },
    ) {
        Column(Modifier.fillMaxWidth()) {
            // 这里曾经有一个 32×4dp 的"拖拽把手"（底部弹层时代的遗留 ✗）：
            // 它不接拖动、却暗示"可以往下拉关"，而本面板是**居中浮起卡片**、关闭方式是
            // 点外面/返回键 —— 用户问「这个横条是干什么的」，答案就是"没用"，故删除。
            if (title != null || titleAction != null) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = titleVerticalPadding),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        title.orEmpty(),
                        style = MaterialTheme.typography.titleMedium,
                        textAlign = if (titleAlignStart) TextAlign.Start else TextAlign.Center,
                        maxLines = 2,
                        modifier = Modifier
                            .weight(1f),
                    )
                    titleAction?.invoke()
                }
            }
            // 内容超出上限时**底部渐隐**：面板能滚、却"看不出还有内容、也看不出能滑"
            //（用户报障）。渐隐到卡片底色，判据是 `canScrollForward`（滚到底自动消失）。
            // 画在**滚动之外**这一层：叠加矩形不随内容滚动，始终贴视口下沿。
            header?.invoke()
            if (scrollable) {
            val internalScrollState = rememberScrollState()
            val scrollState = contentScrollState ?: internalScrollState
            val panelColor = MaterialTheme.colorScheme.surfaceContainerLow
            Column(
                Modifier
                    .fillMaxWidth()
                    // 两档都必须给**有限**高度约束：Dialog 的内容拿到的是无限高，
                    // 直接把 verticalScroll 挂上去会抛「Vertically scrollable component was
                    // measured with an infinity maximum height」（固定档走 weight，
                    // 自适应档给一个上限）。
                    .then(
                        if (fixedHeight != null) {
                            Modifier.weight(1f)
                        } else {
                            // 这里原来写死 480dp，把面板传进来的上限（如显示方式面板的
                            // 「屏高 72%」）**架空了** ✗ —— 内容多于 480dp 就被截在视口外，
                            // 看起来像"内容没了"。改为与面板同一个上限。
                            Modifier.heightIn(max = maxHeight ?: 480.dp)
                        },
                    )
                    .drawWithContent {
                        drawContent()
                        if (scrollState.canScrollForward) {
                            val fadePx = 28.dp.toPx()
                            drawRect(
                                brush = Brush.verticalGradient(
                                    colors = listOf(Color.Transparent, panelColor),
                                    startY = size.height - fadePx,
                                    endY = size.height,
                                ),
                            )
                        }
                    }
                    .verticalScroll(scrollState)
                    // 内容区**不再叠水平内边距**（原来是 20dp）：参考 `AppDialog` 的卡片
                    // 只有外边距 16dp、内容直接铺到卡片边，由各节自己的留白决定观感。
                    // 叠了之后每边 = 16 + 20 = 36dp，内容被明显收窄（用户报「离边框太远、
                    // 排版不能横向拉长」）。两个面板共用本组件，改这里即两处一起对齐。
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                content = content,
            )
            } else {
                // 内容自带滚动（LazyColumn）：直接铺在外层 Column 里，靠它自己的 weight 占高。
                content()
            }
            // 底部固定动作条：放在滚动区之外，滚动列表时按钮常驻可见。
            footer?.invoke()
        }
    }
}
