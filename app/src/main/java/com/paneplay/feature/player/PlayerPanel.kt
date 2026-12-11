package com.paneplay.feature.player

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.paneplay.diagnostics.RuntimeLog
import com.paneplay.feature.home.thumbnailProgressFraction
import com.paneplay.media.library.LibraryThumbnailCache
import com.paneplay.media.library.loadVideoThumbnail
import com.paneplay.ui.components.ClearPanelSearchButton
import com.paneplay.ui.components.PanelSearchScroll
import com.paneplay.ui.components.collapseWithSearchFraction
import com.paneplay.ui.theme.Scrim
import kotlin.math.abs
import kotlin.math.roundToInt

/** 卡片本体的测试标记：高度门按它量实际布局尺寸。 */
internal const val PlayerPanelCardTag = "播放面板"

/** 进场位移 = 卡片高 / 13（420dp 卡 ≈ 32dp，与参考稿的 B 方案一致）。 */
private const val PlayerPanelEnterOffsetDivisor = 13

/** 退场位移 = 卡片高 / 15（≈ 26dp），比进场略小：退场不抢注意力。 */
private const val PlayerPanelExitOffsetDivisor = 15

/** 弹簧阻尼 0.6 → 过冲约 9%（32dp 里约 3dp），比 `DampingRatioMediumBouncy`(0.5) 收敛。 */
private const val PlayerPanelSpringDamping = 0.6f

/**
 * 透明度只在前 80ms 到位：卡片一出现就该是实心的。
 * 若与位移同一时钟，中段整张卡半透明、文字发虚 —— 那正是「不丝滑」的来源。
 */
private const val PlayerPanelFadeInMs = 80

/** 退场时长；遮罩同步淡出，避免卡片还在、背景已亮。 */
private const val PlayerPanelExitMs = 240

/** 遮罩淡入淡出。比卡片进场略短，让「压暗」先落定。 */
private const val PlayerPanelScrimMs = 200

/** 卡片与屏边的距离（参考实现 `FloatingPlayerPanelDefaults.Margin`）。 */
internal val PlayerPanelMargin = 12.dp

/** 卡片圆角（参考实现 `PlayerPanelTokens.containerCornerRadius`）。 */
internal val PlayerPanelCornerRadius = 28.dp

/** 卡片投影（参考实现 `FloatingPlayerPanelDefaults.Elevation`）。 */

/** 竖屏卡片高度占可用高度的比例（参考实现 `DefaultPortraitHeightFraction`）。 */
internal const val PlayerPanelPortraitHeightFraction = 0.45f

/**
 * 竖屏卡片高度的上限比例（用户 2026-11-07 定 D 方案时给的「封顶 70%」）。
 *
 * 不设上限的话「标题栏 + 6 行」在大屏竖屏上会吃到半屏以上，播放列表变成主角、画面成配角。
 */
private const val PlayerPanelHeightCapFraction = 0.70f

/** D 方案的目标行数：卡片高到「正好放下 6 行」为止。 */
private const val PlayerPanelPlaylistRows = 6f

/** 列表 `contentPadding` 的上下之和（上 2dp + 下 4dp），算卡片高时一起计入。 */
private const val PlayerPanelPlaylistPaddingDp = 6f

/** 标题栏的上下内边距（与 [PlayerPanelHeader] 里的 padding 同一组数值）。 */
private val PlayerPanelHeaderTopPadding = 16.dp
private val PlayerPanelHeaderBottomPadding = 10.dp

/** 横屏卡片宽度占可用宽度的比例（参考实现 `DefaultLandscapeWidthFraction`）。 */
private const val PlayerPanelLandscapeWidthFraction = 0.45f

/** 横屏卡片宽度上限（参考实现 `MaxLandscapeWidth`）。 */
private val PlayerPanelMaxLandscapeWidth = 400.dp

/** 子页切换的淡入淡出时长（参考实现 `AnimatedContent(fadeIn togetherWith fadeOut)`）。 */
private const val PlayerPanelPageFadeMs = 150

/** 卡片标题栏里返回键的触点（与顶栏控件同尺寸）。 */
private val PlayerPanelBackButtonSize = 40.dp

/** 播放速度范围与步进：范围 0.1×~8.0×，圆形 −/＋ 每次 0.25×，落点统一吸附到 0.1×（2026-12-10 用户拍板）。 */
private const val PlayerSpeedMin = 0.1f
private const val PlayerSpeedMax = 8f
private const val PlayerSpeedStep = 0.25f

/** 速度吸附到 0.1× 的整数倍：拖动与步进都走它，避免出现 2.61× 这类两位小数。 */
private fun snapSpeed(value: Float): Float =
    ((value * 10).roundToInt() / 10f).coerceIn(PlayerSpeedMin, PlayerSpeedMax)

/**
 * 播放页浮动卡片当前停在哪一页。
 *
 * 照参考实现的 `MenuRoute` 取子集：它不是路由栈，只有「根菜单 + 两个从角落控件直达的子页」，
 * 子页一律返回根菜单，关卡片只能从根菜单关（同参考实现的 `navigationIcon` 回 `MenuRoute.Root`）。
 */
internal enum class PlayerPanelRoute { Menu, Playlist, PlaybackSpeed }

/**
 * 播放列表里的一支。
 *
 * [isCurrent] 标出当前正在播的那一条；[uri] 取缩略图；[durationMs] 与 [progressMs] 一起
 * 拼第二行的时长读数（「0:31/16:08」「16:08」「已看完」）。
 *
 * 这里**不写体积**（用户 2026-11-08「整个播放列表都不再显示体积」）：第二行只有一条读数，
 * 200% 字阶下才不会把时间挤掉。
 */
internal data class PlayerPlaylistItem(
    val uri: Uri,
    val title: String,
    val isCurrent: Boolean,
    val durationMs: Long = 0L,
    val progressMs: Long = -1L,
)

/**
 * 播放列表的画面数据与三个动作。
 *
 * 自 2026-11-05 起它照的是**播放器自己的队列**（用户拍板要真删除与真重排）：三个动作由宿主
 * 直接落在 `Player` 上（`seekToMediaItem` / `removeMediaItem` / `moveMediaItem`），
 * 队列不写盘，退出播放页即清空。
 */
internal data class PlayerPlaylist(
    val items: List<PlayerPlaylistItem>,
    val onSelect: (Int) -> Unit,
    val onRemove: (Int) -> Unit,
    val onMove: (from: Int, to: Int) -> Unit,
)

/**
 * 播放页的屏内浮动卡片，一个容器装三页：菜单 / 播放列表 / 播放速度。
 *
 * 参考实现把 `MenuRoute.Playlist` 与 `MenuRoute.PlaybackSpeed` 都渲染在同一个
 * `FloatingPlayerPanel` 里，由角落控件 `OpenPanel(route)` 直达、返回键回根菜单；
 * 这里容器同形，但返回键的动作不同：用户 2026-11-06 要求子页返回**直接关卡片回画面**。
 *
 * [route] 为 null = 卡片关闭。关闭时内容停在**最后那一页**上继续播出退场动画
 * （参考实现的 `lastVisibleRoute` 同法），否则关卡片会先闪回菜单再淡出。
 */
@Composable
internal fun PlayerPanel(
    route: PlayerPanelRoute?,
    playlist: PlayerPlaylist,
    /** 播放器上的实时位置：当前那一支的「已看 x%」跟着它走，否则停在最近一次落盘的位置上。 */
    currentPositionMs: Long,
    speed: Float,
    onSpeedChange: (Float) -> Unit,
    onDismiss: () -> Unit,
    onOpenVideoInfo: () -> Unit,
    onOpenFilter: () -> Unit,
) {
    var lastRoute by remember { mutableStateOf(PlayerPanelRoute.Menu) }
    LaunchedEffect(route) { if (route != null) lastRoute = route }
    val shown = route ?: lastRoute
    // 搜索默认折叠：卡片竖屏只有 45% 高（一屏 5 行），搜索框一行就要吃掉将近一整行的高度。
    // 折叠时只留标题栏右侧一枚放大镜（用户 2026-11-07 定案）
    // 默认收起（用户 2026-11-23）：搜索框由顶栏放大镜开合，不当作列表顶部内容随滚动消失。
    var searchOpen by remember { mutableStateOf(false) }
    var searchTick by remember { mutableStateOf(0) }
    var query by remember { mutableStateOf("") }
    // 靶心键每按一次加一：滚动状态在播放列表页里，动作得从标题栏传进去
    var locateTick by remember { mutableStateOf(0) }

    // 卡片不是模态窗口，系统返回不会替它关：任何一页的返回都是关卡片
    BackHandler(enabled = route != null, onBack = onDismiss)

    PlayerPanelCard(
        visible = route != null,
        title = when (shown) {
            PlayerPanelRoute.Menu -> "更多"
            PlayerPanelRoute.Playlist -> "正在播放"
            PlayerPanelRoute.PlaybackSpeed -> "播放速度"
        },
        // 参考实现的标题带计量（`now_playing_with_count`）：卡片里一次只看得见三四行，
        // 用户要知道「一共几支、这一支在哪一段」。计量单独挂右端 —— 拼进标题里，
        // 320dp × 200% 字阶下标题会被省略号吃掉，剩下「正在播放 …」
        trailing = when (shown) {
            // 「12 / 178」而不是「178 项」：一屏只有五行，光知道总量不够 —— 用户 2026-11-07
            // 选定的乙方案用这一串数字替代「按首字分组」来给位置感（中文片名首字分组是废的）
            PlayerPanelRoute.Playlist -> {
                val current = playlist.items.indexOfFirst { it.isCurrent }
                if (current >= 0) "${current + 1} / ${playlist.items.size}" else "${playlist.items.size} 项"
            }

            else -> null
        },
        // 子页的返回键 = 关卡片回到画面。参考实现是回根菜单，但用户 2026-11-06 明确说
        // 「播放列表返回按钮怎么是回到更多页面」——他要的是一次回到视频，不是先落一层菜单
        onBack = if (shown == PlayerPanelRoute.Menu) null else onDismiss,
        onDismiss = onDismiss,
        headerActions = if (shown != PlayerPanelRoute.Playlist) {
            null
        } else {
            {
                IconButton(
                    onClick = {
                        // 放大镜是**开合开关**：展开态点它=收起（同时收键盘），收起态点它=展开并聚焦。
                        // 之前的实现只会 `searchOpen = true`，导致点图标无法收拢（用户 2026-11-25 报）。
                        val open = !searchOpen
                        if (com.paneplay.BuildConfig.DEBUG) com.paneplay.diagnostics.RuntimeLog.log("search:tap panel=player searchOpen=$searchOpen -> $open")
                        searchOpen = open
                        if (open) searchTick++
                    },
                    modifier = Modifier.size(PlayerPanelHeaderActionSize),
                ) {
                    Icon(
                        Icons.Outlined.Search,
                        contentDescription = if (searchOpen) "收起搜索" else "搜索播放列表",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(20.dp),
                    )
                }
                IconButton(
                    onClick = { locateTick++ },
                    modifier = Modifier.size(PlayerPanelHeaderActionSize),
                ) {
                    Icon(
                        // 靶心：Material 里「回到当前位置」的标准图形（用户 2026-11-07 从三枚候选里挑的）
                        Icons.Outlined.MyLocation,
                        contentDescription = "定位到正在播放",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        },
        compact = shown == PlayerPanelRoute.PlaybackSpeed,
        headerContent = if (shown == PlayerPanelRoute.PlaybackSpeed) {
            {
                PlayerSpeedHeader(
                    onReset = { onSpeedChange(1f) },
                    onClose = onDismiss,
                )
            }
        } else {
            null
        },
    ) {
        AnimatedContent(
            targetState = shown,
            transitionSpec = {
                fadeIn(tween(PlayerPanelPageFadeMs)) togetherWith fadeOut(tween(PlayerPanelPageFadeMs))
            },
            label = "player-panel-page",
        ) { page ->
            when (page) {
                PlayerPanelRoute.Menu -> PlayerMenuContent(
                    onOpenVideoInfo = onOpenVideoInfo,
                    onOpenFilter = onOpenFilter,
                )

                PlayerPanelRoute.Playlist -> PlayerPlaylistContent(
                    playlist = playlist,
                    currentPositionMs = currentPositionMs,
                    searchOpen = searchOpen,
                    query = query,
                    onQueryChange = { query = it },
                    locateTick = locateTick,
                    searchTick = searchTick,
                    onSearchCollapsed = { searchOpen = false },
                )
                PlayerPanelRoute.PlaybackSpeed -> PlayerSpeedContent(speed, onSpeedChange)
            }
        }
    }
}

/**
 * 卡片本体（底、描边、投影、标题栏、进出动画）—— 三页共用的一份壳。
 *
 * 不能写成 `if (visible)`：那样只有进场动画没有退场。两段动画（点空白关闭的遮罩层、
 * 卡片本体）各自独立，退场时也都还在。
 */
@Composable
private fun PlayerPanelCard(
    visible: Boolean,
    title: String,
    trailing: String?,
    onBack: (() -> Unit)?,
    onDismiss: () -> Unit,
    headerActions: (@Composable RowScope.() -> Unit)? = null,
    /** 紧凑弹窗模式：内容自适应高度的圆角小卡片（宽约 320dp、居中），用于播放速度页。 */
    compact: Boolean = false,
    /** 紧凑模式下的自定义标题栏；为 null 时用默认 [PlayerPanelHeader]。 */
    headerContent: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(Modifier.fillMaxSize()) {
        // 点空白关闭：只吃掉点击，不要涟漪（同屏是视频画面，涟漪会像画面自己在闪）。
        // 这一层同时就是遮罩：卡片后面压 `Scrim.Modal`（0.32 黑），否则面板浮在亮色的
        // 列表页/画面上边界不清（用户 2026-11-07 定的遮罩档位，与全应用模态同一真源）。
        // 遮罩铺**整屏**（不受下面的系统栏内边距影响），否则安全区那两条会露出未压暗的边
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(animationSpec = tween(PlayerPanelScrimMs)),
            exit = fadeOut(animationSpec = tween(PlayerPanelScrimMs)),
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = Scrim.Modal))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss,
                    ),
            )
        }
        // 可用区 = 整屏扣掉系统栏与卡片外边距；`maxHeight` 就是算高度时能用的那一份
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))
                .padding(PlayerPanelMargin),
        ) {
            val landscape = maxWidth > maxHeight
            val density = LocalDensity.current
            val typography = MaterialTheme.typography
            val headerLineDp = with(density) { typography.titleMedium.lineHeight.toDp() }
            val rowTextDp = with(density) {
                typography.bodyMedium.lineHeight.toDp() + typography.labelSmall.lineHeight.toDp()
            }
            val thumbnailDp = PlaylistThumbnailWidth / PlaylistThumbnailAspect
            val rowHeightDp = maxOf(thumbnailDp, rowTextDp) + PlaylistRowVerticalPadding * 2
            val headerHeightDp = PlayerPanelHeaderTopPadding + PlayerPanelHeaderBottomPadding +
                maxOf(PlayerPanelBackButtonSize, headerLineDp)
            val cardHeightDp = playerPanelCardHeightDp(
                availableHeightDp = maxHeight.value,
                headerHeightDp = headerHeightDp.value,
                rowHeightDp = rowHeightDp.value,
                landscape = landscape,
            )
            val imeDensity = androidx.compose.ui.platform.LocalDensity.current
            val imeBottomDp = with(imeDensity) { WindowInsets.ime.getBottom(imeDensity).toDp() }
            val animatedImeBottom by androidx.compose.animation.core.animateDpAsState(
                targetValue = imeBottomDp,
                animationSpec = androidx.compose.animation.core.tween(220),
                label = "playerPanelIme",
            )
            AnimatedVisibility(
                visible = visible,
                // B 方案：从下方 32dp 弹上来（弹簧带约 3dp 过冲），退场 240ms 加速离场。
                // 不要换回 scaleIn/scaleOut：面板锚在底边，从中心缩放会让底边往屏幕外跑、
                // 中段文字压在半透明里移动，看起来是「胀出来」而不是「升起来」。
                enter = slideInVertically(
                    animationSpec = spring(
                        dampingRatio = PlayerPanelSpringDamping,
                        stiffness = Spring.StiffnessMediumLow,
                    ),
                    initialOffsetY = { it / PlayerPanelEnterOffsetDivisor },
                ) + fadeIn(animationSpec = tween(PlayerPanelFadeInMs)),
                exit = slideOutVertically(
                    animationSpec = tween(PlayerPanelExitMs, easing = FastOutLinearInEasing),
                    targetOffsetY = { it / PlayerPanelExitOffsetDivisor },
                ) + fadeOut(animationSpec = tween(PlayerPanelExitMs)),
                modifier = Modifier
                    .align(
                        when {
                            compact -> Alignment.BottomCenter
                            landscape -> Alignment.CenterEnd
                            else -> Alignment.BottomCenter
                        },
                    )
                    // 紧凑弹窗贴底但不高到屏幕最底：底部留 32dp
                    .padding(bottom = if (compact) 32.dp else animatedImeBottom)
                    .then(
                        when {
                            compact -> Modifier.widthIn(max = 340.dp).fillMaxWidth()
                            landscape ->
                                Modifier
                                    .fillMaxWidth(PlayerPanelLandscapeWidthFraction)
                                    .widthIn(max = PlayerPanelMaxLandscapeWidth)
                            else -> Modifier.fillMaxWidth()
                        },
                    )
                    // 紧凑弹窗高度随内容；常规卡片按行数算（D 方案），不再写死 45% / 铺满
                    .then(if (compact) Modifier else Modifier.height(cardHeightDp.dp)),
            ) {
                val shape = RoundedCornerShape(PlayerPanelCornerRadius)
                Column(
                    Modifier
                        .then(if (compact) Modifier.fillMaxWidth() else Modifier.fillMaxSize())
                        // 高度门要能量到实物尺寸（`PlayerPanelHeightTest` 只算数，量不到布局）
                        .testTag(PlayerPanelCardTag)
                        // 分层照 Material 3 的模态底面板来做：容器色位 + 遮罩，不靠投影。
                        // M3 规范（m3.material.io/styles/elevation/tokens）里 bottom sheet (modal)
                        // 的 resting level 是 **1dp**，而 1dp 在 0.32 遮罩上根本看不出；
                        // Material 组件的 sheet 默认色位是 `colorSurfaceContainerLow`、
                        // `tonalElevation = 0`（material-components-android BottomSheet.md）。
                        // 我们之前那圈 16dp 是照参考实现抄的 —— 那边卡片直接压在视频上、没有遮罩，
                        // 才需要投影把它挑出来；这里叠上去只是卡缘多一圈暗晕，开合时还会跟着
                        // scale 一起糊（用户 2026-11-10「弹出播放列表开始时四周有阴影」）。
                        .clip(shape)
                        // 不透明容器：M3 的 sheet 是不透明的，半透明会让亮画面从卡片里透出来
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                        .border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f), shape)
                        // 吃掉落在卡片上的点击，免得穿透到底下那层「点空白关闭」
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {},
                        ),
                ) {
                    if (headerContent != null) {
                        headerContent()
                    } else {
                        PlayerPanelHeader(
                            title = title,
                            trailing = trailing,
                            onBack = onBack,
                            actions = headerActions,
                        )
                    }
                    content()
                }
            }
        }
    }
}

/**
 * 卡片高度（用户 2026-11-07 定 D 方案）：可用高度的 45% 起，按「标题栏 + 6 行」长，封顶可用高度。
 *
 * 竖屏再压一层 70% 的顶：竖屏过高会让播放列表抢走画面。横屏不压顶——横屏的可用高就是手机
 * 的短边（约 342dp），本来也长不过 6 行，压顶只会让平板横屏也变成通栏。
 *
 * 横屏算出来小于可用高度时，调用点用 `CenterEnd` 对齐自动变成「垂直居中的短卡」：
 * 手机横屏（可用高 < 目标高）取值等于可用高 → 仍是满高，观感与改造前一致。
 */
internal fun playerPanelCardHeightDp(
    availableHeightDp: Float,
    headerHeightDp: Float,
    rowHeightDp: Float,
    landscape: Boolean,
): Float {
    if (availableHeightDp <= 0f) return 0f
    val target = headerHeightDp +
        PlayerPanelPlaylistRows * (rowHeightDp + PlaylistRowSpacing.value) +
        PlayerPanelPlaylistPaddingDp
    val lower = availableHeightDp * PlayerPanelPortraitHeightFraction
    val upper = if (landscape) availableHeightDp else availableHeightDp * PlayerPanelHeightCapFraction
    return target.coerceIn(lower.coerceAtMost(upper), upper)
}

/**
 * 标题栏：返回键在左、标题紧随其后、计量贴右。
 *
 * 标题**不居中**：居中时两侧要留等宽空位，320dp × 200% 字阶下标题被压掉一半；
 * 左对齐后标题只让出返回键那一枚，`weight(1f)` 让它先吃剩余宽度，计量（「3 项」）保持完整。
 */
@Composable
private fun PlayerPanelHeader(
    title: String,
    trailing: String?,
    onBack: (() -> Unit)?,
    actions: (@Composable RowScope.() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = if (onBack == null) 16.dp else 6.dp,
                // 右侧有动作键时不额外留白：动作键自己带 40dp 触点，再垫 16dp 会把它推到卡片外缘
                end = if (actions == null) 16.dp else 4.dp,
                top = 16.dp,
                bottom = 10.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.size(PlayerPanelBackButtonSize),
            ) {
                Icon(
                    // 与播放页顶栏一致：MD3 的导航图标是无圈箭头（用户 2026-11-06「返回按键用 md3 样式」）
                    Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = "关闭卡片",
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(24.dp),
                )
            }
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            // 200% 字阶 + 320dp 屏时「正在播放」四个字要 ~128dp，标题栏只剩 ~90dp；
            // 单行会被省略成「正…」（实测出图），两行才读得出是哪个页
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            Text(
                text = trailing,
                // 用户 2026-11-06「“30 项”该大一些」：labelMedium 在 280dp 卡片里像脚注，
                // 提到 titleMedium 才读得出「这是一共有几支」的量级
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
        actions?.invoke(this)
    }
}

private val PlaylistThumbnailWidth = 64.dp

/** 缩略图比例：参考实现用 16:10（比 16:9 稳，行高不会因为片名换行而抖）。 */
private const val PlaylistThumbnailAspect = 16f / 10f

/** 播放列表行的上下内边距（行高 = max(缩略图高, 两行文字高) + 这一对）。 */
private val PlaylistRowVerticalPadding = 8.dp

/**
 * 行间距。
 *
 * 从 6dp 收到 2dp：乙方案（用户 2026-11-07 定稿）把行高从 86dp 压到 56dp 换密度，
 * 行间还留 6dp 的话一屏又少掉半行 —— 间距在等高的列表里本来也不承担分组职责。
 */
private val PlaylistRowSpacing = 2.dp

/** 标题栏动作键的触点（与卡片返回键同尺寸）。 */
private val PlayerPanelHeaderActionSize = 40.dp

/** 右侧常驻滚动条：宽 4dp、短列表不出、最小拇指 24dp。 */
private val PlaylistScrollRailWidth = 4.dp
private val PlaylistScrollRailMinThumb = 24.dp

/** 缩略图底的进度条（保留：用户 2026-11-07「1留」）。 */
private val PlaylistProgressBarHeight = 2.dp

/** 看完的那枚对勾的直径（16dp 圆 + 11dp 勾，在 64×40 的缩略图上不至于盖住画面主体）。 */
private val PlaylistCompletedBadgeSize = 16.dp
private val PlaylistCompletedBadgeIconSize = 11.dp

/**
 * 播放列表行的缩略图（16:10、64×40）。
 *
 * 取图走 [loadVideoThumbnail]（系统缩略图 / 内嵌封面 → 跨进程抓帧两条路兜底），
 * 结果进 [LibraryThumbnailCache]，滚动时同一支只付一次代价。
 * 取不到就画一枚影片占位图标 —— 与视频库/历史行的口径一致（不画渐变、也不留空白）。
 *
 * 缩略图上只剩两样东西：贴底 2dp 的进度条、右上角的对勾（看完才画）。
 * 时长角标 2026-11-08 撤掉了 —— 时长读数搬到第二行（`0:31/16:08`），缩略图里再放一枚
 * 「1:30:23」既重复又要压字阶（200% 下 64dp 宽放不下，曾用 `Density(fontScale = 1f)` 硬锁）。
 * 当前项**不画**播放圈：40dp 高的缩略图里对勾与圆圈会叠在一起（量到重叠 16×7px），
 * 当前项改由行左侧的主色竖条 + 行底 + 片名 SemiBold 三样一起标。
 */
@Composable
private fun PlaylistThumbnail(item: PlayerPlaylistItem, progressMs: Long, completed: Boolean) {
    val context = LocalContext.current
    val key = item.uri.toString()
    // 状态必须**按 uri 重建**：`produceState(initialValue, key)` 只让 producer 重跑，
    // `remember` 出来的状态对象不跟着换，`if (value == null)` 于是永远看到上一支的图 ——
    // 删掉一行后下面每一行都顶着前一行的缩略图（用户 2026-11-06「删除播放列表的视频缩略图不会更新」）。
    var cached by remember(key) { mutableStateOf<Bitmap?>(LibraryThumbnailCache.get(key)) }
    LaunchedEffect(key) {
        if (cached == null) cached = loadVideoThumbnail(context, item.uri)
    }
    // 取成局部量：delegated property 不能被智能转换，后面 `frame != null` 的分支编译不过
    val frame = cached
    // 尺寸对两种状态都恒定（列表不许因为某行还没取到图就跳一下），但底色只给真有图的那一态：
    // 当前行本身就是 surfaceContainerHighest，占位块再刷同色就整块隐形，只剩一枚小图标飘着。
    Box(
        Modifier
            .width(PlaylistThumbnailWidth)
            .aspectRatio(PlaylistThumbnailAspect)
            .clip(RoundedCornerShape(8.dp))
            .background(
                if (frame != null) {
                    MaterialTheme.colorScheme.surfaceContainerHighest
                } else {
                    // 占位态也要有块看得见的底，否则 64×40 的位置只剩一枚图标飘在行里，
                    // 读起来仍然像「没有缩略图」（用户 2026-11-05 报的就是这个观感）
                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                },
            )
            .testTag("播放列表缩略图"),
        contentAlignment = Alignment.Center,
    ) {
        if (frame != null) {
            Image(
                bitmap = frame.asImageBitmap(),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        } else {
            Icon(
                Icons.Outlined.Movie,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
        // 看完的对勾：右上角（右下角被时长角标占着）。取主流口径 —— Plex / Jellyfin 都是
        // 「一个符号 + 满进度条」，不靠文字也能扫出「这条看过了」。
        if (completed) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 3.dp, end = 3.dp)
                    .size(PlaylistCompletedBadgeSize)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
                    .testTag("播放列表已看完"),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Outlined.Check,
                    contentDescription = "已看完",
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(PlaylistCompletedBadgeIconSize),
                )
            }
        }
        // 进度条贴最底：看过多少一眼能看出来，不用去读第二行的百分比
        thumbnailProgressFraction(progressMs, item.durationMs)?.let { watched ->
            Box(
                Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .height(PlaylistProgressBarHeight)
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.24f)),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(watched)
                        .height(PlaylistProgressBarHeight)
                        .background(MaterialTheme.colorScheme.primary),
                )
            }
        }
    }
}

/**
 * 第二行读数：「0:31/16:08 · 4.7GB」（时间在前、体积在后）。
 *
 * 时间在前不是随手排的：320dp + 200% 字阶下这一行放不下，末尾会被省略号吃掉 ——
 * 时间在前，被吃掉的只是体积；反过来会把最关键的时间吃掉。
 * 两段都可缺（体积 `0` = 未知），都缺返回 null（这一行不画，不留孤零零的「·」）。
 */
internal fun playlistMetaText(item: PlayerPlaylistItem, currentPositionMs: Long): String? {
    // 当前这一支读播放头（正在重播就从 0:00 起算），其余读记录
    val progressMs = if (item.isCurrent) currentPositionMs else item.progressMs
    return playlistTimeText(progressMs, item.durationMs, isCurrent = item.isCurrent)
}

/**
 * 拖动重排的落点：把第 [from] 行往下/往上拖了 [dragY] 像素之后，它应该停在哪个下标。
 *
 * 判据是**中心距离最近**：只有「纵向范围相交」分不出「同一行」与「越过去了」，
 * 这一点与仓库里 `VideoBadgeLayoutTest` 的取舍一致。没量到高度的行（还没进视口）用平均值兜底。
 */
internal fun playlistDropIndex(from: Int, dragY: Float, itemHeights: List<Float>): Int {
    if (itemHeights.isEmpty() || from !in itemHeights.indices) return from
    val known = itemHeights.filter { it > 0f }
    val fallback = if (known.isEmpty()) 1f else known.average().toFloat()

    fun heightOf(index: Int): Float = itemHeights[index].takeIf { it > 0f } ?: fallback

    fun centerOf(index: Int): Float {
        var y = 0f
        for (k in 0 until index) y += heightOf(k)
        return y + heightOf(index) / 2f
    }
    val dragged = centerOf(from) + dragY
    var best = from
    var bestDistance = Float.MAX_VALUE
    for (index in itemHeights.indices) {
        val distance = abs(centerOf(index) - dragged)
        if (distance < bestDistance) {
            bestDistance = distance
            best = index
        }
    }
    return best
}

/**
 * 播放列表页：一支一行（56dp 量级），当前那一支高亮且不可点（点了也是重播同一支）。
 *
 * 三类交互照参考实现：点行换片、行尾 ✕ 出队（**仅当队列 >1 项**，否则删除键会把最后一支
 * 也删掉，播放器就空了）、长按拖动重排。三者都落在播放器队列上。
 *
 * 乙方案（用户 2026-11-07 定稿）的三样页级装置：搜索（默认折叠在标题栏）、靶心回到当前项、
 * 右侧常驻滚动条 —— 一屏只有五行左右，长列表没有这三样就没有位置感。
 */
@Composable
private fun PlayerPlaylistContent(
    playlist: PlayerPlaylist,
    currentPositionMs: Long,
    searchOpen: Boolean,
    query: String,
    onQueryChange: (String) -> Unit,
    locateTick: Int,
    searchTick: Int,
    onSearchCollapsed: () -> Unit = {},
) {
    val searchFocusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    if (playlist.items.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                "没有可播放的条目",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }
    // 整表 prog:row 日志已移除：它对全部行 forEachIndexed 打成百上千行，连同磁盘写入在播放列表面板造成可见卡顿
    // （用户 2026-11-24 报卡顿；日志显示一次触发即打 215 行）。保留下方只打当前行 idx 的 prog:shown。
    // 取证（用户 2026-11-09「还是闪」）：上面那轮 `prog:row` 打的是队列里的记录值，
    // 判不出「当前行实际渲染成了什么」。这里把当前行真正用的文本也打一条，
    // 录屏里那一帧 `0:00/0:23` 才能与日志逐条对上。
    val shownIndex = playlist.items.indexOfFirst { it.isCurrent }
    // 只在「当前行」切换时打一条；不再随每 500ms 进度变化重复拼文本+写盘，减少播放列表重组（用户 2026-11-23 报卡顿）。
    LaunchedEffect(shownIndex) {
        if (com.paneplay.BuildConfig.DEBUG && shownIndex >= 0) RuntimeLog.log("prog:shown idx=$shownIndex")
    }
    val listState = rememberLazyListState()
    val searchHeight = with(LocalDensity.current) { 56.dp.toPx() }
    val searchScope = rememberCoroutineScope()
    val searchScrollConnection = remember(searchHeight) { PanelSearchScroll(false, searchHeight, searchScope) }
    val searchFraction = searchScrollConnection.fraction
    LaunchedEffect(searchOpen, searchTick) {
        searchScrollConnection.setOpen(searchOpen)
        if (searchOpen) {
            withFrameNanos { }
            if (searchScrollConnection.fraction == 1f && searchFocusRequester.requestFocus()) keyboard?.show()
        }
    }
    var wasVisible by remember { mutableStateOf(false) }
    LaunchedEffect(searchFraction > 0f) {
        if (searchFraction > 0f) {
            wasVisible = true
        } else if (wasVisible) {
            wasVisible = false
            focusManager.clearFocus()
            keyboard?.hide()
            if (searchOpen) onSearchCollapsed()
        }
    }
    // 过滤只影响「看哪几行」，动作仍然拿**原始下标**：onSelect/onRemove/onMove 都落在播放器队列上
    val rows = remember(playlist.items, query) {
        if (query.isBlank()) {
            playlist.items.withIndex().toList()
        } else {
            val needle = query.trim()
            playlist.items.withIndex().filter { it.value.title.contains(needle, ignoreCase = true) }
        }
    }
    // 打开时滚到当前项：长列表里不滚的话，用户第一眼看到的是一堆与此无关的行。
    // key 必须是 Unit —— 拿 items.size 当 key 的话，删掉一行就会重新滚到当前项，
    // 用户刚在第五行下手，列表自己被拉回第一行（用户 2026-11-06 的报障）
    LaunchedEffect(Unit) {
        val current = playlist.items.indexOfFirst { it.isCurrent }
        if (current > 0) listState.scrollToItem(current)
    }
    // 靶心：从标题栏按下来（locateTick 递增）就滚回当前这一支
    LaunchedEffect(locateTick) {
        if (locateTick == 0) return@LaunchedEffect
        val target = rows.indexOfFirst { it.value.isCurrent }
        if (target >= 0) listState.animateScrollToItem(target)
    }
    var draggingIndex by remember { mutableStateOf<Int?>(null) }
    var dragOffset by remember { mutableStateOf(0f) }
    // 当前项竖条的颜色先取出来：`drawBehind` 的 lambda 是 DrawScope，不在组合作用域里
    val currentMarkerColor = MaterialTheme.colorScheme.primary
    val density = LocalDensity.current
    val rowHeightPx = with(density) { 56.dp.toPx() }
    // 实测每行高度（拖拽落点按真实行高算，行高不一致时不至于错位）；仅布局期写、组合期不读。
    val rowHeights = remember { mutableStateMapOf<Int, Float>() }
    Column(Modifier.fillMaxSize()) {
        if (searchOpen || searchFraction > 0.001f) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .collapseWithSearchFraction(searchFraction)
                    .height(56.dp),
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    shape = RoundedCornerShape(22.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        focusedBorderColor = Color.Transparent,
                        unfocusedBorderColor = Color.Transparent,
                    ),
                    placeholder = { Text("搜索片名", style = MaterialTheme.typography.bodyMedium) },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    trailingIcon = { ClearPanelSearchButton(query) { onQueryChange("") } },
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = 12.dp, end = 12.dp, top = 2.dp, bottom = 2.dp)
                        .focusRequester(searchFocusRequester)
                        .testTag("播放列表搜索框"),
                )
            }
        }
        Box(Modifier.fillMaxWidth().weight(1f)) {
            if (rows.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        "没有匹配的视频",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize().nestedScroll(searchScrollConnection).testTag("playlist_list"),
                    // 右侧留出滚动条那 4dp + 4dp 空隙，行才不会压在条上
                    contentPadding = PaddingValues(start = 8.dp, end = 12.dp, top = 2.dp, bottom = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(PlaylistRowSpacing),
                ) {
                    // key 用 uri：删行后同一个槽位换的是另一支视频，没有 key 的话行状态（缩略图、
                    // 拖动态）会留在原位；有了 key 才能让 `animateItem` 把「谁走了、谁补上来」算对
                    items(rows, key = { it.value.uri.toString() }) { entry ->
                        val index = entry.index
                        val item = entry.value
                        val dragging = draggingIndex == index
                        Box(
                            Modifier
                                // 删除/重排时让整列自己滑过去、被删的那行淡出收拢，而不是瞬间塌掉。
                                // 关掉「行进入视口就淡入」：滚动时每滚进一行都播一次 fadeIn，是滑动卡顿的主因；
                                // 保留 fadeOut（删行淡出）与 placement（重排让位）。
                                .animateItem(fadeInSpec = null)
                                .fillMaxWidth()
                                .onGloballyPositioned { coordinates ->
                                    rowHeights[index] = coordinates.size.height.toFloat()
                                }
                                // 只有被抬起的那一行才加渲染层/置顶，其余行走默认绘制（用户反馈播放列表滑动卡顿）
                                .then(if (dragging) Modifier.zIndex(1f).graphicsLayer { translationY = dragOffset } else Modifier)
                                .clip(MaterialTheme.shapes.medium)
                                .background(
                                    if (dragging) {
                                        MaterialTheme.colorScheme.surfaceContainerHigh
                                    } else if (item.isCurrent) {
                                        MaterialTheme.colorScheme.surfaceContainerHighest
                                    } else {
                                        Color.Transparent
                                    },
                                )
                                // 当前项的标记之「竖条」：左缘 4dp 主色。用 drawBehind 画而不是塞一个
                                // `fillMaxHeight()` 的子 Box —— 列表项拿到的是**无限高**约束，
                                // `fillMaxHeight()` 算出来是 0（实测这条竖条一直没画出来，只剩底色与
                                // SemiBold 两笔）。画在自己身上，高度就是行高，也没有 z 序问题。
                                .drawBehind {
                                    if (item.isCurrent) {
                                        drawRect(
                                            color = currentMarkerColor,
                                            size = Size(4.dp.toPx(), size.height),
                                        )
                                    }
                                }
                                .clickable(enabled = !item.isCurrent) { playlist.onSelect(index) }
                                // 长按抬起 → 跟手 → 松手落到最近的那一行；点击仍然由上面的 clickable 管
                                .pointerInput(index, playlist.items.size) {
                                    detectDragGesturesAfterLongPress(
                                        onDragStart = {
                                            draggingIndex = index
                                            dragOffset = 0f
                                        },
                                        onDragCancel = {
                                            draggingIndex = null
                                            dragOffset = 0f
                                        },
                                        onDragEnd = {
                                            val from = draggingIndex
                                            val offset = dragOffset
                                            draggingIndex = null
                                            dragOffset = 0f
                                            if (from != null) {
                                                val heights = playlist.items.indices.map { rowHeights[it] ?: rowHeightPx }
                                                val target = playlistDropIndex(from, offset, heights)
                                                if (target != from) playlist.onMove(from, target)
                                            }
                                        },
                                        onDrag = { change, amount ->
                                            change.consume()
                                            dragOffset += amount.y
                                        },
                                    )
                                },
                        ) {
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(start = 10.dp, end = 2.dp, top = 8.dp, bottom = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                // 该行的有效进度：当前这一支读播放头（重播就从 0 起算），其余读记录
                                val rowProgressMs = if (item.isCurrent) currentPositionMs else item.progressMs
                                PlaylistThumbnail(
                                    item = item,
                                    progressMs = rowProgressMs,
                                    completed = watchedCompleted(rowProgressMs, item.durationMs),
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (item.isCurrent) FontWeight.SemiBold else FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        // 乙方案一行一条：两行标题会把 56dp 的行撑到 76dp，
                                        // 一屏直接少掉一整行（用户 2026-11-07「片名 2 行」指的是
                                        // 原来的两行版式，压缩行的收益优先）
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    playlistMetaText(item, currentPositionMs)?.let { meta ->
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            text = meta,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            // 320dp×200% 放不下「0:31/16:08 · 1.2GB」时给省略号：
                                            // 默认 Clip 会留下一个悬空的「·」，读起来像漏字
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                // 只剩一支时不给删除键：删完队列就空了，播放器会停在「无媒体项」上
                                if (playlist.items.size > 1) {
                                    IconButton(
                                        onClick = { playlist.onRemove(index) },
                                        modifier = Modifier.size(36.dp),
                                    ) {
                                        Icon(
                                            Icons.Outlined.Close,
                                            contentDescription = "从播放列表移除",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            PlaylistScrollRail(
                state = listState,
                itemCount = rows.size,
                modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(PlaylistScrollRailWidth),
            )
        }
    }
}

/**
 * 右侧常驻细滚动条（4dp）：一屏只有五行时，「这是 178 支里的哪一段」全靠它。
 *
 * 拇指高度按可见行数占全量比例算（最小 24dp，太短就点不着也看不清），位置按首行下标线代；
 * 不足一屏时整条不画。
 */
@Composable
private fun PlaylistScrollRail(state: LazyListState, itemCount: Int, modifier: Modifier = Modifier) {
    // 只在绘制期读滚动状态：组合期读 state.layoutInfo / firstVisibleItemIndex 会让滚动条随每一帧
    // 滚动重组（播放列表滑动卡顿的每帧来源之一）。drawBehind 里的快照读只触发 invalidateDraw。
    val trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f)
    val thumbColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
    BoxWithConstraints(modifier) {
        Box(
            Modifier
                .fillMaxHeight()
                .width(PlaylistScrollRailWidth)
                .drawBehind {
                    val info = state.layoutInfo
                    val visible = info.visibleItemsInfo.size
                    if (visible == 0 || itemCount <= visible) return@drawBehind
                    val trackPx = size.height
                    val thumbPx = (trackPx * (visible.toFloat() / itemCount.toFloat()))
                        .coerceAtLeast(PlaylistScrollRailMinThumb.toPx())
                    val maxFirst = (itemCount - visible).coerceAtLeast(1).toFloat()
                    val progress = (state.firstVisibleItemIndex.toFloat() / maxFirst).coerceIn(0f, 1f)
                    val radius = androidx.compose.ui.geometry.CornerRadius(size.width / 2f)
                    drawRoundRect(color = trackColor, size = size, cornerRadius = radius)
                    drawRoundRect(
                        color = thumbColor,
                        topLeft = androidx.compose.ui.geometry.Offset(0f, (trackPx - thumbPx) * progress),
                        size = androidx.compose.ui.geometry.Size(size.width, thumbPx),
                        cornerRadius = radius,
                    )
                },
        )
    }
}

/**
 * 倍速页：小弹窗内的「大号当前值 + −/＋ 圆钮 + 横向刻度尺」。
 *
 * 2026-12-10 用户拍板：去掉原来的 M3 Slider 与 11 枚预设胶囊，改成一条可拖拽的横向刻度尺；
 * 面板本体是小弹窗（见 [PlayerPanelCard] 的 compact 模式），标题栏里的重置图标由 [PlayerSpeedHeader] 画。
 *
 * 参考实现这一页还有「跳过静音」开关，我们不搬：`skipSilenceEnabled` 不在
 * `androidx.media3.common.Player` 接口上（只有 `ExoPlayer` 有），而本页拿的是
 * 跨进程的 `MediaController`，够不到这个开关。
 */
@Composable
private fun PlayerSpeedContent(speed: Float, onSpeedChange: (Float) -> Unit) {
    fun setSpeed(value: Float) {
        onSpeedChange(snapSpeed(value))
    }

    Column(
        Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // 大号当前值 + 两侧圆形步进键
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PlayerSpeedStepButton(
                icon = Icons.Outlined.Remove,
                contentDescription = "减慢",
                enabled = speed > PlayerSpeedMin,
                onClick = { setSpeed(speed - PlayerSpeedStep) },
            )
            Text(
                text = speedText(speed),
                // 等宽数字：拖动时数值宽度不跳（等价 font-variant-numeric: tabular-nums）
                style = MaterialTheme.typography.headlineMedium.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
            PlayerSpeedStepButton(
                icon = Icons.Outlined.Add,
                contentDescription = "加快",
                enabled = speed < PlayerSpeedMax,
                onClick = { setSpeed(speed + PlayerSpeedStep) },
            )
        }
        PlayerSpeedRuler(speed = speed, onSpeedChange = { setSpeed(it) })
    }
}

/** 速度小弹窗的标题栏：左「播放速度」，右「重置为 1.0×」与「关闭」。 */
@Composable
private fun PlayerSpeedHeader(onReset: () -> Unit, onClose: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "播放速度",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onReset, modifier = Modifier.size(PlayerPanelHeaderActionSize)) {
            Icon(
                Icons.Filled.RestartAlt,
                contentDescription = "重置为 1.0×",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp),
            )
        }
        IconButton(onClick = onClose, modifier = Modifier.size(PlayerPanelHeaderActionSize)) {
            Icon(
                Icons.Outlined.Close,
                contentDescription = "关闭",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

/**
 * 播放速度横向刻度尺：0.1×~8.0× 线性映射，小刻度每 0.5、大刻度每 1.0，数字只标 0.1/2/4/6/8；
 * 当前值处一根 2dp 竖线 + 上方气泡显示数值。整条可横向拖拽，走 [onSpeedChange] 实时改速度。
 *
 * 用 Canvas + TextMeasurer 直接量字定位，避免标签宽度未知时靠估算偏移（窄屏/大字阶会错位）。
 */
@Composable
private fun PlayerSpeedRuler(speed: Float, onSpeedChange: (Float) -> Unit) {
    val railColor = MaterialTheme.colorScheme.primaryContainer
    val latestSpeed by rememberUpdatedState(speed)
    val latestOnChange by rememberUpdatedState(onSpeedChange)
    val primary = MaterialTheme.colorScheme.primary
    val tickColor = MaterialTheme.colorScheme.onSurfaceVariant
    val onPrimary = MaterialTheme.colorScheme.onPrimary
    val textMeasurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelMedium.copy(color = tickColor)
    val bubbleStyle = MaterialTheme.typography.labelLarge.copy(
        color = onPrimary,
        fontWeight = FontWeight.SemiBold,
    )
    val labels = listOf(0.1f to "0.1", 2f to "2", 4f to "4", 6f to "6", 8f to "8")

    Canvas(
        Modifier
            .fillMaxWidth()
            .height(96.dp)
            // 点击定位：点哪跳哪（0.1~8.0 线性映射）。
            .pointerInput(Unit) {
                detectTapGestures { position ->
                    val w = size.width.toFloat()
                    if (w > 0f) {
                        val fraction = (position.x / w).coerceIn(0f, 1f)
                        latestOnChange(
                            PlayerSpeedMin + fraction * (PlayerSpeedMax - PlayerSpeedMin),
                        )
                    }
                }
            }
            // 拖动按**增量**累加：早先按绝对位置换算，手指一落就跳到落点（真机反馈「闪现到手指处」）。
            .pointerInput(Unit) {
                var accumulated = 0f
                detectHorizontalDragGestures(
                    onDragStart = { accumulated = latestSpeed },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        val w = size.width.toFloat()
                        if (w > 0f) {
                            accumulated = (
                                accumulated +
                                    dragAmount / w * (PlayerSpeedMax - PlayerSpeedMin)
                            ).coerceIn(PlayerSpeedMin, PlayerSpeedMax)
                            latestOnChange(accumulated)
                        }
                    },
                )
            },
    ) {
        val railY = size.height * 0.55f

        fun xOf(value: Float): Float =
            (value - PlayerSpeedMin) / (PlayerSpeedMax - PlayerSpeedMin) * size.width

        // 轨道
        drawLine(
            color = railColor,
            start = Offset(0f, railY),
            end = Offset(size.width, railY),
            strokeWidth = 3.dp.toPx(),
        )
        // 刻度：小刻度每 0.5，整数处为大刻度；起点 0.1 补一个短刻度
        drawLine(
            color = tickColor.copy(alpha = 0.4f),
            start = Offset(xOf(PlayerSpeedMin), railY - 4.dp.toPx()),
            end = Offset(xOf(PlayerSpeedMin), railY + 4.dp.toPx()),
            strokeWidth = 1.dp.toPx(),
        )
        var tick = 0.5f
        while (tick <= PlayerSpeedMax + 0.001f) {
            val x = xOf(tick)
            val isLarge = abs(tick - tick.roundToInt()) < 0.001f
            val half = if (isLarge) 10.dp.toPx() else 6.dp.toPx()
            drawLine(
                color = if (isLarge) primary.copy(alpha = 0.7f) else tickColor.copy(alpha = 0.4f),
                start = Offset(x, railY - half),
                end = Offset(x, railY + half),
                strokeWidth = 1.dp.toPx(),
            )
            tick += 0.5f
        }
        // 数字标签
        labels.forEach { (value, label) ->
            val layout = textMeasurer.measure(label, labelStyle)
            val left = (xOf(value) - layout.size.width / 2f)
                .coerceIn(0f, size.width - layout.size.width)
            drawText(layout, topLeft = Offset(left, railY + 14.dp.toPx()))
        }
        // 当前值：竖线 + 气泡
        val cx = xOf(speed.coerceIn(PlayerSpeedMin, PlayerSpeedMax))
        drawLine(
            color = primary,
            start = Offset(cx, railY - 6.dp.toPx()),
            end = Offset(cx, railY + 10.dp.toPx()),
            strokeWidth = 2.dp.toPx(),
        )
        val bubble = textMeasurer.measure(speedText(speed), bubbleStyle)
        val padH = 9.dp.toPx()
        val padV = 3.dp.toPx()
        val bubbleW = bubble.size.width + padH * 2
        val bubbleH = bubble.size.height + padV * 2
        val bubbleLeft = (cx - bubbleW / 2f).coerceIn(0f, size.width - bubbleW)
        val bubbleTop = railY - 18.dp.toPx() - bubbleH
        drawRoundRect(
            color = primary,
            topLeft = Offset(bubbleLeft, bubbleTop),
            size = Size(bubbleW, bubbleH),
            cornerRadius = CornerRadius(bubbleH / 2f),
        )
        drawText(bubble, topLeft = Offset(bubbleLeft + padH, bubbleTop + padV))
    }
}

/** 步进键：44dp 圆底 + 22dp 图标（参考实现 `SpeedStepButton`）。 */
@Composable
private fun PlayerSpeedStepButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .size(44.dp)
            .clip(RoundedCornerShape(percent = 50))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
    ) {
        Icon(
            icon,
            contentDescription = contentDescription,
            tint = if (enabled) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
            },
            modifier = Modifier.size(22.dp),
        )
    }
}

/** `1.0×` / `2.6×` —— 固定 1 位小数（数值已在入口吸附到 0.1×）。 */
private fun speedText(speed: Float): String =
    String.format(java.util.Locale.US, "%.1f×", (speed * 10).roundToInt() / 10f)
