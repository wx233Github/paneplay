package com.guanlan.compare.feature.home

import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import kotlin.math.abs
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ripple
import com.guanlan.compare.ui.AppDropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.animation.core.snap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import com.guanlan.compare.ui.glass.FloatingBarReserve
import com.guanlan.compare.ui.theme.BarPillScaleSpec
import com.guanlan.compare.ui.theme.BarPillSelectedScale
import com.guanlan.compare.ui.theme.BarPillSlideDistance
import com.guanlan.compare.ui.theme.BarPillSlideSpec
import com.guanlan.compare.ui.theme.BarSelectedColorSpec
import com.guanlan.compare.ui.theme.rememberBarContentSwap
import com.guanlan.compare.ui.theme.rememberContentSwitchSlideSpec
import com.guanlan.compare.ui.theme.rememberContentSwitchSpec
import com.guanlan.compare.ui.theme.destinationPagerSpec
import com.guanlan.compare.ui.theme.rememberReducedMotion
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.guanlan.compare.feature.compare.UndoPlaceholderSlot
import com.guanlan.compare.media.library.loadLibraryThumbnail
import com.guanlan.compare.media.library.LibraryVideo
import com.guanlan.compare.media.library.VideoDeleteNotice
import com.guanlan.compare.selection.VideoSelection
import com.guanlan.compare.session.ComparisonSession
import com.guanlan.compare.session.FavoriteKind
import com.guanlan.compare.session.favoriteKeyOf
import com.guanlan.compare.session.FavoriteItem
import com.guanlan.compare.session.RecentVideo
import com.guanlan.compare.ui.glass.BottomBarHeight
import com.guanlan.compare.ui.glass.BottomBarStyle
import com.guanlan.compare.ui.glass.GlassCapsuleBar
import com.guanlan.compare.ui.glass.barGlassRecorder
import com.guanlan.compare.ui.glass.rememberBarBackdrop
import com.guanlan.compare.feature.compare.ToolbarGlassMode
import com.guanlan.compare.feature.compare.TopBarGlassHeight
import com.guanlan.compare.feature.compare.rememberTopBarBackdrop
import com.guanlan.compare.feature.compare.topBarGlassRecorder
import com.guanlan.compare.ui.glass.glassSurface
import androidx.compose.ui.graphics.RectangleShape
import com.guanlan.compare.ui.theme.settleBarPill
import com.guanlan.compare.ui.theme.showActionReplacing
import com.guanlan.compare.ui.theme.showReplacing
import com.guanlan.compare.ui.videoinfo.VideoInfoSheet
import com.guanlan.compare.ui.theme.TopLevelSnackbarHost
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.guanlan.compare.navigation.PredictivePageBackHost
import com.guanlan.compare.navigation.PredictivePageBackHostState
import com.guanlan.compare.navigation.rememberPredictivePageBackHostState

/**
 * 常驻首页外壳：**顶栏（按 tab 换内容）+ 内容区 + 底栏（三档观感）**。
 *
 * ## 为什么是本页承担外壳
 * 项目「不上 NavHost」——底层页必须常驻组合，播放器表面才能全程不搬迁（`AGENTS.md` §3）。
 * 于是「底层是谁」这件事只能由这个 Composable 内部决定：底栏切 tab 是**页内状态**，
 * 不进 [com.guanlan.compare.navigation.AppDestination]，播放/检查页仍照旧盖在它上面。
 *
 * ## 两个 tab 的滚动位置
 * `when (activeTab)` 会让离开的分支整棵销毁，而 `rememberLazyListState` 的 saveable 注册
 * **随销毁一起被摘掉**（`rememberSaveable` 不会为「将来可能回来的分支」留值）。
 * 故用 [rememberSaveableStateHolder] 逐个 tab 托管：切回来时滚动位置等 saveable 状态还在。
 *
 * ## 底栏两档的容器不同（不是同一套布局换皮）
 * - [BottomBarStyle.MD3]：走 `Scaffold` 的 `bottomBar` 槽（M3 `NavigationBar`，**docked**、
 *   占位、内容不穿底、系统栏内边距由 M3 自己吃）；
 * - 两档胶囊：走根 `Box` 的 `Alignment.BottomCenter` 浮层（**悬浮**、内容从它下面穿过去）。
 *   玻璃要有东西可采样，内容就必须延伸到它下面 —— 若也放进 `bottomBar` 槽，内容会被推上去，
 *   胶囊背后是一片底色，玻璃等于空转。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    sessions: List<ComparisonSession>,
    onRestoreRecentSession: (ComparisonSession) -> Unit,
    /**
     * 行菜单点「删除」：**只请求**，宿主先让该行进入 3.5 秒行内撤销占位，到点才真正落地。
     * 本页不再有确认弹窗——撤销入口就是那一行原位收成的矮条。
     */
    onRequestSessionDelete: (ComparisonSession) -> Unit,
    /** 该行已进入撤销占位、尚未落地（宿主暂存态的原样）；窗口内行**留在原位**且不可点 */
    pendingSessionDeleteIds: Set<String>,
    /** 行内矮条「撤销」：恢复到原样，不触发删除落地 */
    onUndoSessionDelete: (ComparisonSession) -> Unit,
    onRenameSession: (ComparisonSession, String) -> Unit,
    statusMessage: String?,
    onDismissStatus: () -> Unit,
    /** 设置整屏页由 MainActivity 渲染；本页把入口接到同一个开关。 */
    onOpenSettings: () -> Unit,
    /**
     * 设置页是否开着。开着时：底栏第 4 项显示选中态、点其它 tab 先关设置，
     * 内容区渲染 [settingsContent] 而不是 tab 内容。
     *
     * 默认 `false` 是有语义的（没开），不是"忘了传也没事"—— 宿主必须传真实值，
     * 否则点 tab 不会关掉设置、设置页会留在屏上。
     */
    settingsOpen: Boolean = false,
    /**
     * 设置**二级页**（某一组）的预测返回宿主状态，由宿主创建。
     *
     * 底栏要跟它**同进度**淡出：二级页盖住的正是底栏该在的位置，两者必须用同一条进度，
     * 否则退场时「页面还没滑完、底栏先弹回来」。不可给默认值：漏传必须编译失败。
     */
    settingsSubPageHost: com.guanlan.compare.navigation.PredictivePageBackHostState,
    /**
     * 设置**二级页**是否开着（与 [settingsSubPageHost] 同一个真相：宿主在 `SettingsScreen` 的
     * `currentGroup` 变化时下发）。
     *
     * 为什么布尔量与进度都要：进度管**画**（`graphicsLayer` 的 alpha，绘制期读，不重组），
     * 布尔量管**命中测试**（进度到 0 之后底栏节点必须真的离开组合，否则那一条会变成死区：
     * 看着没有底栏、点上去却命中底栏）。不可给默认值：漏传必须编译失败。
     */
    settingsSubPageOpen: Boolean,
    /**
     * 顶栏用哪一档玻璃（2026-11-15 起由 MainActivity 的「顶栏模糊」单开关决定）。
     *
     * 默认档 = 不挂采样层、不透明外壳（零开销）；`FROSTED` = 采样模糊 + 固定软边，
     * 内容顶部让出 [TopBarGlassHeight] 从它下面穿过去。不可给默认值：漏传必须编译失败。
     */
    topBarGlassMode: com.guanlan.compare.feature.compare.ToolbarGlassMode,
    /**
     * 顶栏玻璃的四个可调参数（模糊/白纱/饱和度/底边渐隐）。
     *
     * 为什么与 [topBarGlassMode] 分开：档位管「开不开玻璃」（关 = 不挂采样层、零开销），
     * 这组数管「开的时候长什么样」。2026-11-15 起这组数在真机上实时可调（长按页头标题），
     * 见 `TopBarGlassTuning`。不可给默认值：漏传必须编译失败。
     */
    topBarTuning: com.guanlan.compare.ui.glass.TopBarGlassTuning,
    onTopBarTuningChange: (com.guanlan.compare.ui.glass.TopBarGlassTuning) -> Unit,
    onCloseSettings: () -> Unit = {},
    /**
     * 设置页内容，由宿主注入（它持有那几十个偏好回调）。
     *
     * 为什么是**内容槽**而不是顶层覆盖层：用户要求"设置像其它底栏项一样转过去"，
     * 而覆盖层要么盖住底栏、要么让出一个栏高后从缝里透出首页内容（真机图一）。
     * 渲进内容区后底栏天然共存、没有缝。
     */
    /**
     * 首页是否是当前**前台目的地**（宿主按 `appDestination` 判定）。
     * 用途只有一处：库页/收藏页的下钻返回处理器**只在首页前台时激活** —— 官方口径
     * （Navigation and the back stack / 预测返回）要求如此，否则「从播放页回来」那一下
     * 会被当成一次返回提交（真机报障：子文件夹里播放完返回退到顶级文件夹）。
     */
    pageActive: Boolean = true,
    /**
     * 设置页内容。**入参是首页的提示宿主 state** —— 设置页不再自建宿主（见下方 `TopLevelSnackbarHost`），
     * 否则同一个 88dp 落在两个不同的父容器上、两页提示高度会差一个底栏（用户报障）。
     */
    settingsContent: @Composable (androidx.compose.material3.SnackbarHostState) -> Unit = {},
    /** 视频库取数态与 4 个持久化设置（宿主持有）。 */
    library: LibraryUiState,
    /** 视频库顶栏动作的全部回调。不可给默认值：漏传必须编译失败 */
    libraryCallbacks: LibraryCallbacks,
    /** 底栏观感。不可给默认值：漏传必须编译失败 */
    bottomBarStyle: BottomBarStyle,
    /** 长按选够 ≥2 路后点「开始」：把所选交给宿主开对比（宿主负责 `loadVideos`）。 */
    onStartComparison: (List<LibraryVideo>) -> Unit,
    /** 最近播放的视频（宿主持有；空表时「最近播放」页上半区整块不画）。 */
    recentVideos: List<RecentVideo>,
    /** 从历史里移除一条（行尾 ⋮ 的动作）。宿主写盘后靠自己的 revision 触发重读。 */
    onRemoveRecentVideo: (RecentVideo) -> Unit,
    /** 点最近播放条里的一支：宿主开单视频播放页（阶段 6 接线）。 */
    onOpenRecentVideo: (RecentVideo) -> Unit,
    /** 收藏项（宿主持有）。 */
    favorites: List<FavoriteItem>,
    /** 收藏页的全部回调。不可给默认值：漏传必须编译失败 */
    favoriteCallbacks: FavoriteCallbacks,
    /** 选择态顶栏点「收藏」：把当前选中的视频加入收藏（宿主持有 store）。 */
    onFavoriteVideos: (List<LibraryVideo>) -> Unit,
    /**
     * 选择态 ⋮ →「删除」：交给宿主起**系统确认弹窗**并落地。
     *
     * 本页不碰 ContentResolver：删真实文件要权限确认（API 30+ 的 `createDeleteRequest`），
     * 那是 Activity 级动作。不可给默认值：漏传必须编译失败。
     */
    onDeleteVideos: (List<LibraryVideo>) -> Unit,
    /**
     * 「已删除 N 个视频 · 撤销」这条提示的载荷：**撤销窗口开着**时非空，窗口一过（或用户撤销）
     * 宿主把它置空 —— 本页按 `token` 重启效果器，提示随之收起。
     *
     * 删除是乐观移除（行在确认那一刻就消失了），所以这条提示是用户唯一的"还能反悔"入口。
     */
    videoDeleteNotice: VideoDeleteNotice?,
    /** 提示上的「撤销」：窗口内不碰文件，宿主把行按原位插回。 */
    onUndoVideoDelete: () -> Unit,
    /**
     * 选择态 ⋮ →「重命名」确认后的**新基名（不含扩展名）**，扩展名由宿主拼回去。
     *
     * 不可给默认值：漏传必须编译失败。
     */
    onRenameVideo: (LibraryVideo, String) -> Unit,
    /**
     * 是否启用预测返回（设置项）。文件夹下钻的退出手势要用它：开 = 走 `PredictiveBackHandler`、
     * 关 = 走普通 `BackHandler`（两者必须互斥，否则同一发返回退两层）。
     */
    predictiveBackEnabled: Boolean,
    /**
     * 「显示范围 / 管理文件夹」整页请求（null = 没开）。
     *
     * 数据与回调仍由宿主（`MainActivity`）持有——本页只负责**把它作为设置页之上的一层**渲染，
     * 这样它的底页（设置页）、压暗、离场变换与底栏采样都在同一个容器里。
     * 不可给默认值：漏传必须编译失败（漏传的表现是"点了范围页没反应"）。
     */
    folderScope: FolderScopeRequest?,
    /** 范围页关闭（手势提交 / 顶栏 ← 播完）。 */
    onDismissFolderScope: () -> Unit,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    var activeTab by rememberSaveable { mutableStateOf(HomeTab.DEFAULT) }
    // 页面级目的地（设置 / 全部会话）开着时切 tab：**内容不参与动画**。
    // 那些页面是整窗不透明页、盖着内容区，用户在页面上点底栏时看的是"页面退场"；
    // 底下 tab 再滑一次会与页面退场同时半透明 → 观感是"收藏页闪一下"（用户 2026-10-19 报）。
    // 用普通可变字段而不是 State：它在 `transitionSpec`（非 @Composable、在组合之外）里读写，
    // 不参与重组，也不会在组合期写 State。
    val tabSwitchGate = remember { TabSwitchGate() }
    // 底栏"上一项"：只为算滑入方向（见 CapsuleBarItem 的 slideFrom）
    var previousDestination by remember { mutableStateOf(HomeDestination.of(activeTab)) }
    val tabStateHolder = rememberSaveableStateHolder()
    // 只有玻璃档建采样源：默认档建了不画，也照样每帧录整个内容区（同「默认档不挂录制层」的开销纪律）
    // 采样层必须**跟着 tab 重建**：读数实证（2026-10-28）全程只有一次 `glass:backdrop-created`，
    // 切 tab 不重建 → 底栏一直残留上一个 tab 的画面（真机确认「一直在」）。
    // `key()` 只能用在**组合体内**（不能塞进 Modifier 链），这里正是合法位置。
    // 采样层必须跟着**内容身份**重建。只按 `activeTab` 不够：切到「设置」时 `activeTab` 不变、
    // 变的是 `settingsOpen`（真机 2026-10-28 明确指出「只有切到设置页不重建」）。
    val freshBarBackdrop = androidx.compose.runtime.key(activeTab, settingsOpen) {
        rememberBarBackdrop(bottomBarStyle)
    }
    // 重建那一帧，新采样层还**没有像素**（内容还没画过）—— 底栏玻璃会空一下，就是用户报的
    // 「选中态取消/选中 dock 会闪一下」。用户 2026-11-12 选「用上一次的 backdrop 顶一帧」：
    // 新层建好后下一帧无缝接管，旧层只多活这一帧。
    var previousBarBackdrop by remember {
        mutableStateOf<com.kyant.backdrop.backdrops.LayerBackdrop?>(null)
    }
    LaunchedEffect(freshBarBackdrop) { previousBarBackdrop = freshBarBackdrop }
    val barBackdrop = previousBarBackdrop ?: freshBarBackdrop
    val floatingBar = bottomBarStyle.isGlass

    // 搜索与选择态都住在**外壳**：顶栏（搜索栏 / 「已选择 N」）与底栏（选择栏取代底栏）
    // 都要读它们，放进视频库页里就得往上传两层。
    var searchActive by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    // 收藏页的「新建收藏夹」入口在**顶栏 ＋**（不再占列表首行），对话框状态得住在宿主这里
    var newFavoriteFolderOpen by rememberSaveable { mutableStateOf(false) }
    // 收藏夹下钻是**页面层**（与设置二级页同一套宿主过渡），所以"在第几层"由首页持有：
    // 以前存在 FavoritesTab 里，且同层的 drillProgress 是普通 remember，切 tab 回来进度归零、
    // 夹内那层透明度 0 → 整页发白（用户 2026-10-31 报障）。
    var favoriteTrail by rememberSaveable { mutableStateOf<List<Long>>(emptyList()) }
    // 存 URI 而不是 `LibraryVideo`：刷新（换排序档、开关隐藏目录）会换掉整个列表对象，
    // 存对象会让选中态在刷新后静默丢失，存 URI 才能在新列表里重新对上。
    var selectedUris by rememberSaveable { mutableStateOf<List<String>>(emptyList()) }

    var showAllSessions by rememberSaveable { mutableStateOf(false) }
    /**
     * 底栏是否被**整窗页**盖住（设置二级页 / 全部会话 / 收藏夹内页 / 显示范围）。
     *
     * 被盖住时底栏不画，**也不再预留它的高度**：用户 2026-11-12 报「设置子页已经看不到 dock 了，
     * 滑到底还是有空白」。占位槽与两处 `bottomInset` 必须一起收，只收一处会让内容在推进/退出时跳。
     */
    val dockBlocked = settingsSubPageOpen || showAllSessions ||
        favoriteTrail.isNotEmpty() || folderScope != null
    // 底栏被盖住时这两处一起收 0：只收一处会让内容在推进/退出时跳一行
    // 悬浮档不占布局位，把它遮住的高度交给各 tab 的**滚动容器 contentPadding**（不是容器外层 padding）
    val contentBottomInset = if (dockBlocked) 0.dp else if (floatingBar) FloatingBarReserve else 0.dp
    /**
     * **页面级目的地**的底部预留：它们画在底栏**下面**（底栏是根层最后画的），
     * 所以停靠档也要留出底栏高度，否则最后一条会被底栏压住点不到。
     */
    val pageBottomInset = if (dockBlocked) 0.dp else if (floatingBar) FloatingBarReserve else BottomBarHeight

    val selectedVideos = remember(selectedUris, library.videos) {
        selectedUris.mapNotNull { uri -> library.videos.firstOrNull { it.uri.toString() == uri } }
    }
    val selecting = activeTab == HomeTab.VIDEOS && selectedVideos.isNotEmpty()
    // 视频信息面板显示哪一条（null = 没开）。只在**恰好选中 1 个**时才有值 ——
    // 多选时「这条视频的信息」指代不明。
    var infoTarget by remember { mutableStateOf<LibraryVideo?>(null) }
    // 选择态 ⋮ 菜单开着没；以及「正在改名的那个视频」（null = 对话框没开）
    var selectionMenuOpen by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<LibraryVideo?>(null) }
    // 删除确认框的待删清单（空 = 不显示）。走应用内 M3 确认框，不再把确认甩给系统那张脸。
    var deleteTargets by remember { mutableStateOf<List<LibraryVideo>>(emptyList()) }
    // 「全部会话」不是弹窗（用户报：Dialog 像盖了一层、状态栏被压暗）——页面在历史 tab 内渲染，
    // 这里只收它的可见性，用来让顶栏让位（页面自带 ← + 标题）。
    // 「全部会话」的开/关（`rememberSaveable`：从对比页返回仍停在那一页）
    val scope = rememberCoroutineScope()

    val toggleSelection: (LibraryVideo) -> Unit = { video ->
        val uri = video.uri.toString()
        when {
            uri in selectedUris -> selectedUris = selectedUris - uri
            // 上限提示回**顶层 Snackbar**（用户拍板方案二 c）：内联那套塞在读数格里会被挤成一撮
            // 小字、不注意看不到（真机图二）。选择态下 Snackbar 整体上移（见 bottomOffset），
            // 所以不会盖住「开始」/ ✕。上限数字仍从同一个真源算，不在文案里写死「4」。
            exceedsSelectionLimit(selectedUris, uri) -> scope.launch {
                snackbarHostState.showReplacing(
                    "最多同时对比 ${VideoSelection.limitForComparison(selectedUris + uri).size} 路视频",
                )
            }
            else -> selectedUris = selectedUris + uri
        }
    }
    // 退出选择态 / 切 tab / 退出搜索都走这里，三处判据（清什么）只写一次
    val leaveSelection: () -> Unit = { selectedUris = emptyList() }

    // 顶栏 ★ 的状态：这批**是否全部已收藏**（决定实心/空心，以及点它是加入还是取消）
    val favoriteVideoKeys = remember(favorites) {
        favorites.filter { it.kind == FavoriteKind.VIDEO }.map { it.targetKey }.toSet()
    }
    val allSelectedAreFavorited = selectedVideos.isNotEmpty() &&
        selectedVideos.all { favoriteKeyOf(it) in favoriteVideoKeys }
    val closeSearch: () -> Unit = { searchActive = false; searchQuery = "" }

    // 顶栏玻璃的临时调参面板（长按页头标题呼出）。
    // 为什么住在首页而不是设置页：它不是用户设置项，是「对观感用的标尺」——
    // 调定后四个数写回 `TopBarGlassTuning.Default`，本状态与本面板一起删。
    var tuningSheetOpen by remember { mutableStateOf(false) }

    // 首页的两个临时态共用**一条**返回分派，优先级写在条件里：
    // ① 搜索态：返回 = 清词关框（不是退出 App，真机报障第 8 条）；
    // ② 选择态**优先**：选择态下底栏已被选择栏取代，而顶栏原本在搜索态下会继续渲染搜索框
    //    （「已选择 N」与退出 ✕ 被它顶掉）→ 选择态在界面上"隐形"、无处可退。
    // 不写成两条 BackHandler 靠注册顺序决定谁先收到：那是隐式规则，将来加第三个临时态没人记得。
    // 设置页开着时禁用：设置是目的地、不是首页的临时态，它的选择/搜索在进入时就已清空，
    // 此时接管只会表现为「按了没反应」——返回交给下面那条通用分派（系统 → 回桌面）。
    BackHandler(enabled = (selecting || searchActive) && !settingsOpen) {
        when {
            selecting -> leaveSelection()
            else -> closeSearch()
        }
    }
    // 打开设置 = 底栏第 4 个目的地。 必须先清掉已开的页面级目的地：
    // 那些页盖在内容区之上，不清就轮到「点了设置、界面不变」。
    // 与 `switchTab` 同一条约定：切目的地先离开已开的页面。
    val openSettings: () -> Unit = {
        if (showAllSessions) showAllSessions = false
        if (favoriteTrail.isNotEmpty()) favoriteTrail = emptyList()
        onOpenSettings()
    }
    // C1 仪器化的两个状态位（口径见 switchTab 内注释）。声明在 switchTab 之前：lambda 要读写它们。
    var tabSwitchAtNs by remember { mutableStateOf(0L) }
    var tabSwitchRetargeted by remember { mutableStateOf(false) }
    // 外层 Box 的 onGloballyPositioned 用它去重：同一目的地重复布局不重复打行。
    var laidOutDestination by remember { mutableStateOf<HomeDestination?>(null) }
    val switchTab: (HomeTab) -> Unit = { tab ->
        // C1 仪器化（2026-11-16 用户报「tab 连按两次，第二次明显更快」）：switchTab 记起点，
        // 目标页**首次布局**时打 `glass:tab=… switchMs=… retargeted=…`（见外层 Box 的 onGloballyPositioned）。
        // `retargeted=` 的口径：上一次切换还没等到它的首次布局就又切了一次 —— 真重定向。
        // 「从层级页返回走 snap」是设计行为，日志里看 snap 分支标记，不计入这条。
        tabSwitchRetargeted = tabSwitchAtNs != 0L
        tabSwitchAtNs = android.os.SystemClock.elapsedRealtimeNanos()
        // 页面级目的地（全部会话 / 收藏夹）开着时切 tab 必须**同时收起它**：否则底下的 tab 换了、
        // 整页还盖着，用户看到的就是「只有药丸动、界面不变」（真机 2026-10-28 报障同款）。
        // 「是不是从层级页返回」必须在清标记**之前**取：清完再判恒为 false（旧代码就这么失灵的）。
        val wasOverlayOpen = showAllSessions || favoriteTrail.isNotEmpty()
        if (showAllSessions) showAllSessions = false
        if (favoriteTrail.isNotEmpty()) favoriteTrail = emptyList()
        // 「设置也是一项」：用户点了别的 tab（或从设置点回它原来那一项，此时 `tab == activeTab`）
        // 都要先离开设置。`tab != activeTab` 单独判会漏掉后者 —— 点了没反应。
        if (tab != activeTab || settingsOpen) {
            val wasSettings = settingsOpen
            // 只有「从层级页切回另一个 tab」才让内容直接到位（只留页面退场那一段动效）。
            // 设置不算层级页：它与 tab 共用同一台 AnimatedContent，进出它一律带动画
            // （用户 2026-11-15 报「切到/切出设置页直接没有动画」）。
            tabSwitchGate.snapForDestination =
                if (wasOverlayOpen && tab != activeTab) HomeDestination.of(tab) else null
            if (tab != activeTab) {
                activeTab = tab
                // 切 tab 清掉选择与搜索：选择栏只在视频库页有意义，带着一串看不见的选中项切到
                // 「最近播放」再切回来，用户会以为是自己记错了。
                leaveSelection()
                closeSearch()
                newFavoriteFolderOpen = false
            }
            // 设置只是一项目的地：离开它是"转到另一项"，动效由同一台 AnimatedContent 走
            if (wasSettings) onCloseSettings()
        }
    }

    // 设置首页**不**自己拦返回：它是内容区里的一项，停在分组列表按返回必须交给系统
    // （回桌面、播 back-to-home 动画），与视频库/历史/收藏三个 tab 一致。真机 2026-10-28 报过
    // 「设置首页无法直接返回桌面」——那是当时根层有一枚 `BackHandler(settingsOpen)` 吃掉了返回。
    // 设置**二级页**的返回由 `SettingsScreen` 内部的宿主接管，不经过这里。

    // 当前夹被删掉（或被移动）时退回上一级：不兜这一下会停在一条不存在的夹里、看着空列表以为是空的
    LaunchedEffect(favorites) {
        val deepest = favoriteTrail.lastOrNull() ?: return@LaunchedEffect
        if (favorites.none { it.id == deepest && it.kind == FavoriteKind.FOLDER }) {
            favoriteTrail = favoriteTrail.dropLast(1)
        }
    }

    LaunchedEffect(statusMessage) {
        statusMessage?.let {
            snackbarHostState.showReplacing(it)
            onDismissStatus()
        }
    }

    // 「已删除 N 个视频 · 撤销」：撤销窗口开着就一直挂着（Indefinite），宿主置空时本效果器被
    // 重启 → `showActionReplacing` 的协程被取消，提示自己收起。撤不撤销由宿主决定，这里只报意图。
    LaunchedEffect(videoDeleteNotice?.token) {
        val notice = videoDeleteNotice ?: return@LaunchedEffect
        val result = snackbarHostState.showActionReplacing(
            message = "已删除 ${notice.count} 个视频",
            actionLabel = "撤销",
        )
        if (result == SnackbarResult.ActionPerformed) onUndoVideoDelete()
    }

    Box(Modifier.fillMaxSize()) {
        // 内容区目的地：三个 tab + 设置。
        // 设置**不进** [HomeTab]（它是底栏第 4 项，由宿主的 `settingsOpen` 单一决定），
        // 但它与三个 tab 共用**同一台** `AnimatedContent`：两页同拍整屏横移、同一条曲线、
        // 同一套方向感。这就是用户 2026-11-14 要的「设置要像其它底栏项一样转过去」——
        // 以前它是覆盖层（整页滑过**静止**的底页），位移曲线其实完全一致，
        // 差的就是"两页同动"这件事，读起来才是「切设置更快一点」。
        val destination = if (settingsOpen) HomeDestination.SETTINGS else HomeDestination.of(activeTab)
        // 顶栏三形态（「选择态优先于搜索态」的口径不变，只是收成一处判定）⑩-3
        val topBarMode = when {
            selecting -> HomeTopBarMode.SELECTION
            searchActive && (activeTab == HomeTab.VIDEOS || activeTab == HomeTab.FAVORITES) ->
                HomeTopBarMode.SEARCH
            else -> HomeTopBarMode.NORMAL
        }
        // 停靠档底栏（含选择栏）：**唯一实现**，两处调用（Scaffold 底栏槽 / 页面级目的地的根层）
        val dockedBarSlot: @Composable () -> Unit = {
            // 🚫 不再用 Crossfade：它交叠的是**两个不同的外壳**（选择栏 ↔ 导航栏），
            // 玻璃胶囊的投影只能跟着 alpha 从 0 涨上来 —— 用户 2026-11-13 报的「切选中态四周阴影闪一下」。
            // 相邻两个状态下外壳本来就同位同尺寸，直接换读起来是一次状态切换，没有可闪的东西。
            if (selecting) {
                SelectionDock(
                    style = bottomBarStyle,
                    backdrop = barBackdrop,
                    selected = selectedVideos,
                    onRemove = toggleSelection,
                    onStart = { onStartComparison(selectedVideos) },
                )
            } else {
                HomeDockedNavigationBar(
                    // 选中态由 `destination` 决定：设置也是其中一项
                    destination = destination,
                    onTabChange = switchTab,
                    onSettings = {
                        // 再点一次 = 回到进来时那一项（与返回键同一条路，不硬编码"回视频库"）
                        if (!settingsOpen) openSettings()
                    },
                )
            }
        }

        // ── 页面级目的地：**按列表渲染**，底页 = 内容区（tab / 设置）─────────────────
        // 底页、层间压暗、前景离场变换必须由**同一个容器、同一个进度对象**驱动：分成三处写时
        // 任何一处都会错一半（真机 2026-10-28：页面飞走了底页是空底、底页有压暗却不动、
        // 前景只到"底栏上方"就结束）。详见 `PredictivePageBackHost`。
        //
        // 采样层（玻璃底栏用）必须包住**所有页面层**：底栏要采"当前屏幕上最上面那一页"。
        // 之前它只包 Scaffold 内容区，三个覆盖页都在它外面 → 底栏透出被盖住的 tab 内容
        // （真机 2026-10-28：停在「管理文件夹」时底栏里是历史播放的缩略图）。
        // 底栏本身必须在采样层**外面**：在里层会采到自己上一帧（自反馈拖影，见 GlassSurface 的注释）。
        // 覆盖页的宿主状态提到采样层**外面**：底栏画在采样层外，它要读这些进度
        // （`progressForSibling()`）才能与页面同进度淡出。
        val folderScopeHost = rememberPredictivePageBackHostState()
        val sessionsHost = rememberPredictivePageBackHostState()
        val favoriteFolderHost = rememberPredictivePageBackHostState()
        Box(Modifier.fillMaxSize().barGlassRecorder(bottomBarStyle, barBackdrop)) {
            // 退场期间 favoriteTrail 已清空，容器还要把这一页滑出去：留最后一次当快照，否则退场画空白
            var lastFavoriteTrail by remember { mutableStateOf<List<Long>>(emptyList()) }
            LaunchedEffect(favoriteTrail) {
                if (favoriteTrail.isNotEmpty()) lastFavoriteTrail = favoriteTrail
            }
            val favoriteTrailToRender = favoriteTrail.ifEmpty { lastFavoriteTrail }
            // 退场期间 `folderScope` 已被置空（宿主同拍关设置），但容器还要把这一页滑出去：
            // 留最后一次的请求当快照，否则退场画的是空白（硬切）。
            var lastFolderScope by remember { mutableStateOf<FolderScopeRequest?>(null) }
            LaunchedEffect(folderScope) {
                if (folderScope != null) lastFolderScope = folderScope
            }
            val scopeToRender = folderScope ?: lastFolderScope
            // 层级（自顶向下）：显示范围 → 全部会话 → 收藏夹内页；底页 = 内容区。
            // 以前这里是四层**嵌套**的调用，而设置是最内层那一个 —— 摘它得同时改三层
            // `backdrop` 闭包（上一版就撞在这堵墙上、整块回退）。改成列表后增删一层只改一项，
            // 底页也永远只有一处（`HomePageLayers` 的 `base`）。
            // 整窗页（全部会话）的页头带子要铺到屏幕顶，那一层拿不到 Scaffold 的 insets，
    // 所以在宿主这一层自己读一次状态栏高度。
    val hostStatusBarInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val overlayLayers = listOf(
                HomeOverlayLayer(
                    active = folderScope != null,
                    state = folderScopeHost,
                    name = "folder-scope",
                    onDismiss = onDismissFolderScope,
                    content = { closeAnimated ->
                        scopeToRender?.let { request ->
                            FolderScopePage(
                                kind = request.kind,
                                videos = request.videos,
                                selected = request.selected,
                                onSelectionChange = request.onSelectionChange,
                                contentBottomInset = pageBottomInset,
                                onCloseAnimated = closeAnimated,
                                // 页内提示走首页自己的提示宿主：不另建一个，也不会有两条提示叠着
                                onHint = { message -> scope.launch { snackbarHostState.showReplacing(message) } },
                            )
                        }
                    },
                ),
                HomeOverlayLayer(
                    active = showAllSessions,
                    state = sessionsHost,
                    name = "all-sessions",
                    onDismiss = { showAllSessions = false },
                    content = { closeAnimated ->
                        // 不判 showAllSessions：容器按 active/shown 决定画不画，
                        // 自己再判一次会让退场补间期间画成空白
                        SessionListSheet(
                            sessions = sessions,
                            onRestoreRecentSession = { session ->
                                showAllSessions = false
                                onRestoreRecentSession(session)
                            },
                            onRequestSessionDelete = onRequestSessionDelete,
                            pendingSessionDeleteIds = pendingSessionDeleteIds,
                            onUndoSessionDelete = onUndoSessionDelete,
                            onRenameSession = onRenameSession,
                            onCloseAnimated = closeAnimated,
                            bottomInset = pageBottomInset,
                            topBarGlassMode = topBarGlassMode,
                            topBarTuning = topBarTuning,
                            statusBarInset = hostStatusBarInset,
                        )
                    },
                ),
                HomeOverlayLayer(
                    active = favoriteTrail.isNotEmpty(),
                    state = favoriteFolderHost,
                    name = "favorite-folder",
                    onDismiss = { favoriteTrail = favoriteTrail.dropLast(1) },
                    content = { closeAnimated ->
                        // 与 FavoritesTab 根级同一份数据、同一份回调：页面层只负责
                        // 「整页滑入 + 自带标题栏」，列表与对话框不复制一套
                        val levelId = favoriteTrailToRender.lastOrNull()
                        FavoritesFolderPage(
                            title = favorites.firstOrNull { it.id == levelId }?.title.orEmpty(),
                            items = favorites,
                            videos = library.videos,
                            callbacks = favoriteCallbacks,
                            bottomInset = pageBottomInset,
                            searchQuery = searchQuery,
                            newFolderDialogOpen = newFavoriteFolderOpen,
                            onNewFolderDialogOpenChange = { newFavoriteFolderOpen = it },
                            levelId = levelId,
                            // 深一层：再压一层进栈（一层页面内只换内容，不重播滑动）
                            onOpenFolder = { id -> favoriteTrail = favoriteTrail + id },
                            // 面包屑回上一级：空栈 = 回根级，交给宿主播退场
                            onJumpToLevel = { target ->
                                favoriteTrail =
                                    if (target == null) emptyList() else favoriteTrail.dropLast(1)
                            },
                            onCloseAnimated = closeAnimated,
                        )
                    },
                ),
            )
            HomePageLayers(
                layers = overlayLayers,
                predictiveEnabled = predictiveBackEnabled,
            ) {
                Scaffold(
                    containerColor = MaterialTheme.colorScheme.background,
                    // 顶栏**不走 Scaffold 槽**：槽会占位，槽高一变就牵动内容区
                    // （2026-11-03 逐帧实测：退出选择态那一帧整页下移 64dp、下一帧弹回 = 用户说的「闪一下」）。
                    // 三种形态都画在内容层里同一条 64dp 带内（见下方 `HomeTopBar`），几何恒定。
                    topBar = {},
                    bottomBar = {
                        // 停靠档底栏**永远只画在根层**（见下方 `if (!floatingBar)` 那段），这里只留等高占位。
                        // 为什么不能在两处各画一次：页面级目的地开关时节点会在「Scaffold 槽」与「根层」之间
                        // 迁移 —— 旧节点被销毁、新节点重建，且与整窗页 180ms 的淡出不同步，真机表现是
                        // 「从设置页切到别的底栏项，底栏先消失、淡出完又突然出现」（用户 2026-10-18 报障）。
                        // 槽必须留出与真底栏**完全等高**的空间：M3 `NavigationBar` 自带导航栏 inset，
                        // 占位板必须带同一个，否则内容区高度差一个手势条、切页面时内容跟着跳。
                        // 底栏被整窗页盖住时**不再占位**（否则设置子页底部永远留着 80dp 空白）
                        if (!floatingBar && !dockBlocked) {
                            Spacer(Modifier.height(BottomBarHeight).navigationBarsPadding())
                        }
                    },
                ) { insets ->
                    // 2026-11-16：外层**不再让出状态栏**，只让底边（底栏/手势条）。
                    // 为什么：玻璃带以前画在这层 `padding(insets)` 之内、又被下面的
                    // `clipToBounds()` 裁住 → 模糊只存在于状态栏以下，状态栏那一带是不透明底色，
                    // 两者相邻就是用户说的「顶栏上下两条分割线」的**上线**（实测 Δ−16.8，y≈152）。
                    // 改成整窗画之后玻璃一直铺到屏幕顶，上线消失；顺带把设置栈从「内容盒」放回整窗，
                    // 二级页返回的滑入尺度才是整屏（用户 2026-11-15 报「像应用内的返回动画」）。
                    // 底边仍在这里让：那是停靠底栏/手势条的位置，页面内容不该钻到它下面。
                    Box(
                        Modifier
                            .fillMaxSize()
                            .padding(bottom = insets.calculateBottomPadding())
                            // C1 仪器化：switchMs 的终点 = 新目的地的内容第一次参与布局。
                            // 这层 Box 在目的地变化（pager 换页、内容重组）后的第一次布局回调
                            // 就是终点；按目的地去重，一次切换只打一行，与 `glass:backdrop-created` 可配对。
                            .onGloballyPositioned {
                                if (laidOutDestination != destination) {
                                    laidOutDestination = destination
                                    val switchMs =
                                        if (tabSwitchAtNs == 0L) -1L
                                        else (android.os.SystemClock.elapsedRealtimeNanos() - tabSwitchAtNs) / 1_000_000
                                    com.guanlan.compare.diagnostics.RuntimeLog.log(
                                        "glass:tab=$destination switchMs=$switchMs retargeted=${tabSwitchRetargeted}",
                                    )
                                    tabSwitchAtNs = 0L
                                    tabSwitchRetargeted = false
                                }
                            },
                    ) {
                        // 设置页**空闲预热**：用户 2026-11-14 报「切到设置还是慢」，实测设置页是在转场的
                        // 第一帧里才第一次组合（首帧已走到 53% 处）。TAB 页有 `tabStateHolder` 复用它自己在
                        // 上一次留下的状态，设置页没有这一步，于是它的首帧要独吞整棵设置树的组合成本。
                        // 做法：进首页后先把它组合一帧再撤掉 —— JIT、类加载、首次分配都留在这一帧。
                        // 为什么不留着：`SettingsVisibility.isOpen` 会被置 true，位置轮询会**永久**降频到
                        // 250ms，且隐藏副本与可见页各跑一份副作用。
                        // 为什么用 `SideEffect` 撤：它在本次组合**提交后**执行，撤得确定；换成
                        // `LaunchedEffect` + `withFrameNanos` 不保证那一帧真的组过就撤（顺序无保证）。
                        var settingsPrewarmed by remember { mutableStateOf(false) }
                        if (!settingsPrewarmed && !settingsOpen) {
                            // 0 尺寸：组合与布局都会发生（要预热的就是这段），但不占位、不绘制、不吃触摸
                            Box(Modifier.size(0.dp)) { settingsContent(snackbarHostState) }
                            SideEffect { settingsPrewarmed = true }
                        }
                        // 顶栏玻璃调参面板（Dialog，独立窗口，不占内容布局）。
                        // 关闭时把九个数写一条运行日志：`glass:tuning …` 就是定稿输入，省得靠截图读。
                        if (tuningSheetOpen) {
                            TopBarGlassTuningSheet(
                                tuning = topBarTuning,
                                onChange = onTopBarTuningChange,
                                onClose = {
                                    tuningSheetOpen = false
                                    com.guanlan.compare.diagnostics.RuntimeLog.log(
                                        "glass:tuning blur=${topBarTuning.blurDp} " +
                                            "veil=${topBarTuning.veilAlpha} " +
                                            "bri=${topBarTuning.brightness} " +
                                            "con=${topBarTuning.contrast} " +
                                            "sat=${topBarTuning.saturation} " +
                                            "lens=${topBarTuning.lensBandDp}/${topBarTuning.lensAmountDp} " +
                                            "rim=${topBarTuning.rimAlpha} " +
                                            "inner=${topBarTuning.innerShadowAlpha} " +
                                            "fade=${topBarTuning.fadeFraction}",
                                    )
                                },
                            )
                        }
                        // 第 0 层 = 内容区：三个 tab 与设置**共用这一台** `HorizontalPager`（用户 2026-11-17 定：
                        // 「底栏连按换成 pager」）。为什么不是 `AnimatedContent`：那是**固定时长**的整屏位移，
                        // 转场中途再改目标时 Compose 从当前进度起步、时长不变 —— 剩余距离越短速度越快，
                        // 读起来就是「连按两次第二次更快」（用户 2026-11-17 报）。pager 的滚动位置是连续量，
                        // 重新定目标时从**当前 scroll 偏移**续跑，时长按剩余页距算 → 速度恒定。
                        // 页序 = `HomeDestination.entries`（设置是第 4 页），与底栏选中块同一套方向感。
                        // 每个 tab 各自的顶栏带子滚动深度。**必须放在 pager 之外**：
                        // pager 的页在切走后会被销毁（beyondViewportPageCount 默认 0），若把深度
                        // remember 在页内，切回时归零 → 玻璃带不淡入 → 视频标题不被模糊
                        // （用户 2026-11-18 报「视频库顶栏模糊对视频标题无效，只有设置子页可模糊」）。
                        val tabTopBarScrollPx = remember {
                            androidx.compose.runtime.mutableStateMapOf<HomeTab, Float>()
                        }
                        // 视频库内容的「是否已滚离顶部」，由 VideoLibraryTab 用滚动状态（canScrollBackward）
                        // 实测上报，放在 pager 外按 tab 记账。像素累计值（tabTopBarScrollPx）只在手指拖动时更新，
                        // 惯性甩动与程序化滚动都不经过它 —— 快速上滑后两者会脱节，带子偶尔闪没（用户 2026-11-19 报）。
                        // 视频库这一档改用真实状态驱动，其它 tab 仍用像素累计。
                        val tabScrolledFromTop = remember {
                            androidx.compose.runtime.mutableStateMapOf<HomeTab, Boolean>()
                        }
                        val pagerState = rememberPagerState(initialPage = destination.ordinal) {
                            HomeDestination.entries.size
                        }
                        val reducedMotion = rememberReducedMotion()
                        // 目的地变了才动：设置进出、三个 tab 互切都走这一条。
                        // 转场中途再改目标 → 本 effect 被取消（协程取消即取消动画），从当前偏移续跑。
                        LaunchedEffect(destination) {
                            val targetPage = destination.ordinal
                            val remainingPages =
                                targetPage - (pagerState.currentPage + pagerState.currentPageOffsetFraction)
                            if (abs(remainingPages) < 0.01f) return@LaunchedEffect
                            if (tabSwitchGate.snapForDestination == destination) {
                                // 层级页正在退场：直接到位，不滑（口径同改造前的 snap 分支）
                                pagerState.scrollToPage(targetPage)
                            } else {
                                // 用**连续滚动**而不是 `animateScrollToPage`：后者在页距 ≥3 时内部走
                                // 「snap 到目标相邻页再短滑一格」的启发式（Foundation 的
                                // MaxPagesForAnimateScroll = 3）。两端 tab 互切（视频↔设置页距 3）时
                                // 中间页从不滑过，用户只看到目标旁那一页（用户 2026-11-18 报）。
                                // animateScrollBy 没有页数上限，位移按剩余页距换算成像素。
                                val pagePx = (
                                    pagerState.layoutInfo.pageSize +
                                        pagerState.layoutInfo.pageSpacing
                                    ).toFloat()
                                pagerState.animateScrollBy(
                                    value = remainingPages * pagePx,
                                    animationSpec = destinationPagerSpec(
                                        remainingPages = abs(remainingPages),
                                        reducedMotion = reducedMotion,
                                    ),
                                )
                            }
                        }
                        HorizontalPager(
                            state = pagerState,
                            modifier = Modifier.fillMaxSize().clipToBounds(),
                            // 不跟手横滑：内容区里有横向滚动的行与手势区，抢方向会误切 tab。
                            // 切 tab 的唯一入口仍是底栏（与改造前一致）。
                            userScrollEnabled = false,
                            key = { page -> HomeDestination.entries[page] },
                        ) { page ->
                            val dest = HomeDestination.entries[page]
                            when (dest) {
                                // 设置整窗：自带标题栏（页头在这里**不画** —— 两层标题叠在一屏
                                // 就是用户说的「顶栏 ui 问题很大」）+ 自带二级页宿主（在 `settingsContent` 内部）。
                                // 不透明底：与 tab 页同理，两层同时在场时不能让下层内容透出来。
                                HomeDestination.SETTINGS -> Surface(
                                    Modifier.fillMaxSize(),
                                    color = MaterialTheme.colorScheme.background,
                                ) {
                                    settingsContent(snackbarHostState)
                                }

                                else -> {
                                    // 能到这里的一定是三个 tab（设置已在上支；映射表就是 `HomeDestination.tab`）
                                    val tab = requireNotNull(dest.tab) { "设置不是 tab" }
                                    // ★ 不透明底：三个 tab 页自己都没有底色，两层同时在场时
                                    // 下面那一页的行会从上面那页的空隙里**透出来**（真机 2026-11-01：
                                    // 切到「收藏」途中，行间露出历史播放的片名与「找不到该文件 · 14 小时前」，
                                    // 整屏像两页叠影）。同型先例见 `VideoLibraryTab` 的「不透明底」注释。
                                    // 必须画在**页面包装层**：一处覆盖三个 tab，别让每页各写一遍。
                                    Column(
                                        Modifier.fillMaxSize()
                                            .background(MaterialTheme.colorScheme.background),
                                    ) {
                                        // 页头带子要盖到屏幕顶（玻璃通栏），状态栏那一截高度只有这里拿得到
                                        val statusBarInset = insets.calculateTopPadding()
                                        // 「乙 滚动感知」：静止在顶部时页头没有带子，内容滚到它下面才淡入。
                                        // 滚动深度按 tab 记在 pager 外的稳定 map 里（tabTopBarScrollPx）：
                                        // 列表状态是 rememberSaveable，切回会还原滚动位置，深度也必须一起还原，
                                        // 否则切换后玻璃带不淡入（用户 2026-11-18 报「顶栏模糊被 tab 切走后消失」）。
                                        val topBarScrollPx = tabTopBarScrollPx[tab] ?: 0f
                                        // 视频库这一档用「实测是否滚离顶部」驱动（惯性/程序化滚动也覆盖），
                                        // 其它 tab 继续用像素累计值。
                                        val bandScrolled = if (tab == HomeTab.VIDEOS) {
                                            tabScrolledFromTop[tab] ?: false
                                        } else {
                                            topBarScrollPx > 8f
                                        }
                                        val topBarSurfaceAlpha by animateFloatAsState(
                                            // 模态条（选择/搜索）画在同一条玻璃带上：模态期间
                                            // 带子必须常显，否则字浮在原始内容上、退出时又突然出现一次带子。
                                            targetValue = if (bandScrolled || topBarMode != HomeTopBarMode.NORMAL) 1f else 0f,
                                            animationSpec = tween(TopBarContentFadeMs),
                                            label = "topBarSurfaceAlpha",
                                        )
                                        val topBarScrollConnection = remember(tab) {
                                            object : NestedScrollConnection {
                                                override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                                                    // 手指上拖 = 内容上移（available.y < 0）→ 累计滚动深度；往回拖按反方向回收
                                                    val current = tabTopBarScrollPx[tab] ?: 0f
                                                    tabTopBarScrollPx[tab] = (current - available.y).coerceAtLeast(0f)
                                                    return Offset.Zero
                                                }
                                            }
                                        }
                                        val topBarBackdrop = rememberTopBarBackdrop(topBarGlassMode)
                                        // 顶栏带子里换内容（标题 / 动作组）的规格：与「内容换场」共用同一组时长，
                                        // 不另抄一份；减动效时它们本身是 snap。
                                        val titleSwitchSpec = rememberContentSwitchSpec()
                                        val titleSlideSpec = rememberContentSwitchSlideSpec()
                                        Box(Modifier.fillMaxSize()) {
                                            Box(
                                                Modifier
                                                    .fillMaxSize()
                                                    .nestedScroll(topBarScrollConnection)
                                                    .topBarGlassRecorder(topBarGlassMode, topBarBackdrop)
                                                    // 被采样的内容层必须自己不透明，模糊后的层才能压住下面的原文字。
                                                    // 页面底色原先画在外层 Column（录制层之外、不被采样），本层只剩透明底 +
                                                    // 缩略图/文字，模糊结果大半透明盖不住清晰文字 —— 用户报的
                                                    // 「顶栏模糊对视频标题无效」就是这一条。补一层不透明底色进录制层。
                                                    .background(MaterialTheme.colorScheme.background),
                                            ) {
                                                tabStateHolder.SaveableStateProvider(tab) {
                                                    // 页头是叠层，页面顶部要自己让出那一份高度（三个 tab 的
                                                    // `libraryContentPadding` 从这条 local 读）。
                                                    // 含状态栏：整窗画之后第一行要从玻璃带**下沿**开始，
                                                    // 不能钻到状态栏底下（那里现在压着玻璃）。
                                                    CompositionLocalProvider(
                                                        LocalTopBarInset provides (TopBarGlassHeight + statusBarInset),
                                                    ) {
                                                        when (tab) {
                                                            HomeTab.VIDEOS -> VideoLibraryTab(
                                                                state = library,
                                                                callbacks = libraryCallbacks,
                                                                searchQuery = searchQuery,
                                                                searchActive = searchActive,
                                                                predictiveBackEnabled = predictiveBackEnabled,
                                                                pageActive = pageActive,
                                                                selectedUris = selectedUris.toSet(),
                                                                onToggleSelect = toggleSelection,
                                                                lastPlayedUri = lastPlayedUri(recentVideos),
                                                                bottomInset = contentBottomInset,
                                                                onScrolledFromTop = { scrolled ->
                                                                    tabScrolledFromTop[HomeTab.VIDEOS] = scrolled
                                                                },
                                                            )

                                                            HomeTab.RECENT -> HistoryTab(
                                                                recentVideos = recentVideos,
                                                                libraryVideos = library.videos,
                                                                onOpenRecentVideo = onOpenRecentVideo,
                                                                onRemoveRecentVideo = onRemoveRecentVideo,
                                                                sessions = sessions,
                                                                onRestoreRecentSession = onRestoreRecentSession,
                                                                onRequestSessionDelete = onRequestSessionDelete,
                                                                pendingSessionDeleteIds = pendingSessionDeleteIds,
                                                                onUndoSessionDelete = onUndoSessionDelete,
                                                                onRenameSession = onRenameSession,
                                                                bottomInset = contentBottomInset,
                                                                onOpenAll = { showAllSessions = true },
                                                                favorites = favorites,
                                                                onFavoriteVideos = onFavoriteVideos,
                                                            )

                                                            HomeTab.FAVORITES -> FavoritesTab(
                                                                items = favorites,
                                                                videos = library.videos,
                                                                callbacks = favoriteCallbacks,
                                                                bottomInset = contentBottomInset,
                                                                searchQuery = searchQuery,
                                                                newFolderDialogOpen = newFavoriteFolderOpen,
                                                                onNewFolderDialogOpenChange = { newFavoriteFolderOpen = it },

                                                                levelId = null,
                                                                // 点开收藏夹 = 把这一层压进页面栈（整页滑入，与设置二级页同款）
                                                                onOpenFolder = { id -> favoriteTrail = listOf(id) },
                                                                onJumpToLevel = {},
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                            // 顶栏：**一条** 64dp 玻璃带，三形态在同一条带子里换内容。
                                            // 形态之间不再有第二条 `TopAppBar`（以前选择/搜索态是叠在上面的一层，
                                            // 用户 2026-11-14 报的「选中态太顶部还是覆盖状态」就是那层叠影）。
                                            // 「页头无条件在场」不变：带子恒定占 64dp、只淡入底板，
                                            // 任何状态切换都不改内容区高度（2026-11-03 的免闪约束）。
                                            Box(
                                                Modifier
                                                    .fillMaxWidth()
                                                    // 整条带子 = 状态栏 + 64dp：玻璃一直铺到屏幕顶，
                                                    // 状态栏上下不再有「玻璃 / 底色」的交界（用户要的 InstallerX 效果）。
                                                    .height(TopBarGlassHeight + statusBarInset)
                                                    // 吃掉落在页头上的点击：内容在它下面，不吞会穿到下面那一行
                                                    .clickable(
                                                        interactionSource = remember { MutableInteractionSource() },
                                                        indication = null,
                                                        onClick = {},
                                                    ),
                                            ) {
                                                // **只淡入底板**，标题与动作常显：静止时页头背后是纯底色，
                                                // 底板画出来只是一条多余横条（用户 2026-11-12 拍板的乙方案）；
                                                // 但整条一起淡会把标题也抹掉 —— 那不是「没有带子」，是「没有页头」。
                                                // 软边遮罩与玻璃**分层**：玻璃降为子节点，遮罩挂在外层。
                                                //
                                                // 以前两者挂在同一条修饰符链上（`glassSurface(...).then(graphicsLayer{Offscreen}.drawWithContent{…})`），
                                                // 结果是 `DstIn` 乘的是一张空图 —— 修饰符链里外层先画，`graphicsLayer(Offscreen)`
                                                // 的离屏缓冲里只有 `drawWithContent` 自己那个矩形，`drawContent()` 里并没有玻璃。
                                                // 于是「底边渐隐」从来没生效过，滑块拖了也没反应（用户 2026-11-15「下分割线怎么调都在」）。
                                                // 现在玻璃是**子节点**：离屏层里先画出真正的玻璃，再乘渐变，软边才成立。
                                                Box(
                                                    Modifier
                                                        .matchParentSize()
                                                        .graphicsLayer {
                                                            alpha = topBarSurfaceAlpha
                                                            compositingStrategy = CompositingStrategy.Offscreen
                                                        }
                                                        .drawWithContent {
                                                            drawContent()
                                                            drawRect(
                                                                brush = Brush.verticalGradient(
                                                                    0f to Color.Black,
                                                                    1f - topBarTuning.fadeFraction to Color.Black,
                                                                    1f to Color.Transparent,
                                                                ),
                                                                blendMode = BlendMode.DstIn,
                                                            )
                                                        },
                                                ) {
                                                    Box(
                                                        Modifier
                                                            .matchParentSize()
                                                            .then(
                                                                if (topBarBackdrop != null) {
                                                                    Modifier.glassSurface(
                                                                        // 九个维度全来自运行时状态（长按标题可调），
                                                                        // 不再是逐档常量：顶栏的观感只能对着真机截图调。
                                                                        spec = topBarTuning.spec,
                                                                        backdrop = topBarBackdrop,
                                                                        shape = RoundedCornerShape(0.dp),
                                                                        surfaceColor = MaterialTheme.colorScheme.background,
                                                                        // 见 `GlassSurface.kt` 的 `saturation`：`vibrancy()` 是提饱和，
                                                                        // 而顶栏要的是近灰的雾面（InstallerX 观感 = 饱和度 0）。
                                                                        saturation = topBarTuning.saturation,
                                                                        brightness = topBarTuning.brightness,
                                                                        contrast = topBarTuning.contrast,
                                                                        lensAmount = topBarTuning.lensAmountDp.dp,
                                                                        rimAlpha = topBarTuning.rimAlpha,
                                                                        innerShadowAlpha = topBarTuning.innerShadowAlpha,
                                                                        // 通栏页头不画投影：投影在页头下沿会形成一道硬边，看着就是
                                                                        // 一条「分隔线」—— 用户在 2026-11-12 选的是 B（不加线也不加影）。
                                                                        drawShadow = false,
                                                                    )
                                                                } else {
                                                                    Modifier.background(MaterialTheme.colorScheme.background)
                                                                },
                                                            ),
                                                    )
                                                }
                                                HomeTopBar(
                                                    // 压到状态栏下面：整条带子含了状态栏那一截，
                                                    // 这里再让一次会多出一条空白（页面内容整体下移一个状态栏高）。
                                                    modifier = Modifier.padding(top = statusBarInset),
                                                    // 玻璃已经铺到屏幕顶，`TopAppBar` 自己不再吃任何窗口 inset
                                                    windowInsets = WindowInsets(0, 0, 0, 0),
                                                    // 这条带子叠在内容之上：M3 默认刷 `surface`，会把下面的玻璃整片盖住
                                                    containerColor = Color.Transparent,
                                                    // 退出选择 = 顶栏**最左**（用户 2026-10 定：与返回位对齐）；
                                                    // 原位置改成 ⋮，里面放"对这批选中项做的事"（删除 / 重命名）。
                                                    navigationIcon = {
                                                        // 退出键要**自己展开**，不能 if 瞬时插入：它占 48dp，
                                                        // 一帧之内出现会把标题起点当场推右一截（用户 2026-11-16
                                                        // 「标题与选中态过渡不丝滑」的四处失同步之一）。
                                                        SelectionExitButton(
                                                            visible = topBarMode == HomeTopBarMode.SELECTION,
                                                            onClick = leaveSelection,
                                                        )
                                                    },
                                                    title = {
                                                        // 同一条带子里换内容要有过渡：瞬时替换读起来像「界面跳了一下」
                                                        // （用户 2026-11-15 反馈「标题切换过于生硬，选中态出现也一样」）。
                                                        // 用一个 [AnimatedContent] 而不是给每个 Text 加动画：淡入淡出 + 1/16 屏宽横移，
                                                        // 新旧内容在同一位置交叉，高度由 `SizeTransform` 过渡，列表不会被顶一下。
                                                        AnimatedContent(
                                                            targetState = topBarMode,
                                                            // 长按标题 = 打开顶栏玻璃调参面板（临时入口，
                                                            // 定稿后连这个修饰符一起删）。
                                                            modifier = Modifier.pointerInput(Unit) {
                                                                detectTapGestures(
                                                                    onLongPress = { tuningSheetOpen = true },
                                                                )
                                                            },
                                                            transitionSpec = {
                                                                val fade = titleSwitchSpec
                                                                val slide = titleSlideSpec
                                                                (
                                                                    fadeIn(fade) +
                                                                        slideInHorizontally(slide) { it / 6 }
                                                                    ).togetherWith(
                                                                    fadeOut(fade) +
                                                                        slideOutHorizontally(slide) { -it / 6 },
                                                                )
                                                            },
                                                            label = "homeTitleSwitch",
                                                        ) { mode ->
                                                            when (mode) {
                                                                HomeTopBarMode.NORMAL -> Text(
                                                                    tab.label,
                                                                    maxLines = 1,
                                                                    overflow = TextOverflow.Ellipsis,
                                                                )

                                                                HomeTopBarMode.SELECTION -> Text(
                                                                    "已选择 ${selectedVideos.size}",
                                                                    maxLines = 1,
                                                                    overflow = TextOverflow.Ellipsis,
                                                                )

                                                                // 搜索框正好落在标题位置：只有它自己在变（另起一行会让列表整体下移一格）
                                                                HomeTopBarMode.SEARCH -> HomeSearchField(
                                                                    query = searchQuery,
                                                                    onQueryChange = { searchQuery = it },
                                                                )
                                                            }
                                                        }
                                                    },
                                                    actions = {
                                                        // 动作组同样要过渡：选择态/搜索态的按钮是「另一套控件」，
                                                        // 瞬切会让右下角忽然多出三个图标（用户 2026-11-15 反馈同一条）。
                                                        // 只做淡入淡出、不做横移：横移会让按钮在手指还没松开时挪位置。
                                                        AnimatedContent(
                                                            targetState = topBarMode,
                                                            transitionSpec = {
                                                                val spec = titleSwitchSpec
                                                                fadeIn(spec).togetherWith(fadeOut(spec))
                                                            },
                                                            label = "homeActionsSwitch",
                                                        ) { mode ->
                                                        // ⚠ 必须在 `Row` 里：`AnimatedContent` 自己是个 `Box`，
                                                        // 直接把多个 `IconButton` 放进去会全部叠在同一位置
                                                        // （点击只落到最后画的那个，其余按钮永远点不到）。
                                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                                        when (mode) {
                                                            HomeTopBarMode.NORMAL -> when (tab) {
                                                                HomeTab.VIDEOS -> LibraryTopBarActions(
                                                                    state = library,
                                                                    callbacks = libraryCallbacks,
                                                                    onSearch = { searchActive = true },
                                                                )
                                                                // 收藏页两枚：搜索（与库页同一位置、同一图标）+ 新建收藏夹。
                                                                // 新建原本是列表首行那张卡，卡片底色与页面只差 1.03:1、边界看不出来（用户 2026-10-30 报）。
                                                                HomeTab.FAVORITES -> {
                                                                    IconButton(onClick = { searchActive = true }) {
                                                                        Icon(
                                                                            Icons.Default.Search,
                                                                            "搜索收藏",
                                                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                                        )
                                                                    }
                                                                    IconButton(onClick = { newFavoriteFolderOpen = true }) {
                                                                        Icon(
                                                                            Icons.Default.Add,
                                                                            "新建收藏夹",
                                                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                                        )
                                                                    }
                                                                }
                                                                // 历史页没有刷新/搜索动作，顶栏保持空（设置键在底栏）
                                                                HomeTab.RECENT -> Unit
                                                            }

                                                            // 选择态**优先于**搜索态：底栏这时已被选择栏取代，顶栏若还渲染搜索框就是「一屏两套状态」，
                                                            // 而且选择态的「已选择 N」与退出 ✕ 会被搜索框顶掉、无处可退。
                                                            HomeTopBarMode.SELECTION -> {
                                                                // 选择态里排序/视图/搜索都无处生效（点一下会切选中态），顶栏只留「对这批选中项做的事」+ 出口。
                                                                // 收藏动作不退出选择态：用户可以接着点「开始」开对比（参考实现也是"多选态里加入收藏"）。
                                                                // 不可用时**只置灰不隐藏**（行内控件不得随值出现/消失，见 rules-ui）。
                                                                // 这里必须**自己按可用状态给灰度**：显式 tint 会盖掉 `IconButton` 的禁用内容色，
                                                                // 只写 `enabled = false` 而 tint 恒定的结果是「功能禁用了、外观没变」（真机 33 报的就是这个）。
                                                                val infoEnabled = selectedVideos.size == 1
                                                                IconButton(
                                                                    onClick = { infoTarget = selectedVideos.singleOrNull() },
                                                                    enabled = infoEnabled,
                                                                ) {
                                                                    Icon(
                                                                        Icons.Default.Info,
                                                                        "视频信息",
                                                                        tint = if (infoEnabled) {
                                                                            MaterialTheme.colorScheme.onSurfaceVariant
                                                                        } else {
                                                                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
                                                                        },
                                                                    )
                                                                }
                                                                // ★ 反映状态并可反向取消：全已收藏 → 实心，再点 = 取消收藏；否则空心、点 = 加入。
                                                                // 两类动作**都退出选择态**（用户拍板：收藏完要把控件收起来）。
                                                                IconButton(onClick = {
                                                                    val count = selectedVideos.size
                                                                    if (allSelectedAreFavorited) {
                                                                        favoriteCallbacks.onDelete(
                                                                            favorites.filter {
                                                                                it.kind == FavoriteKind.VIDEO &&
                                                                                    it.targetKey in selectedVideos.map { v -> favoriteKeyOf(v) }
                                                                            }.map { it.id }.toSet(),
                                                                        )
                                                                    } else {
                                                                        onFavoriteVideos(selectedVideos)
                                                                    }
                                                                    leaveSelection()
                                                                    scope.launch {
                                                                        snackbarHostState.showReplacing(
                                                                            if (allSelectedAreFavorited) "已取消收藏 $count 个视频" else "已收藏 $count 个视频",
                                                                        )
                                                                    }
                                                                }) {
                                                                    Icon(
                                                                        if (allSelectedAreFavorited) Icons.Default.Star else Icons.Default.StarBorder,
                                                                        if (allSelectedAreFavorited) "取消收藏" else "收藏",
                                                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                                    )
                                                                }
                                                                // ⋮：对选中项的批量动作。 部分授权（只给了部分视频的读权限）时
                                                                // 两项都置灰——删/改名都会抛 SecurityException，而且用户看不到是哪条权限不够。
                                                                val partialAccess = library.partialAccess
                                                                Box {
                                                                    IconButton(onClick = { selectionMenuOpen = true }) {
                                                                        Icon(
                                                                            Icons.Default.MoreVert,
                                                                            "更多操作",
                                                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                                        )
                                                                    }
                                                                    // 走共用件（全项目唯一菜单外壳：圆角/宽度/贴边距统一）
                                                                    AppDropdownMenu(
                                                                        expanded = selectionMenuOpen,
                                                                        onDismissRequest = { selectionMenuOpen = false },
                                                                    ) {
                                                                        DropdownMenuItem(
                                                                            text = { Text("删除 ${selectedVideos.size} 个项目") },
                                                                            enabled = !partialAccess,
                                                                            onClick = {
                                                                                selectionMenuOpen = false
                                                                                // 先走应用内的 M3 确认框（用户 2026-10-30 定）：
                                                                                // 选中态等确认之后再清，取消就什么都别动
                                                                                deleteTargets = selectedVideos
                                                                            },
                                                                        )
                                                                        DropdownMenuItem(
                                                                            text = { Text("重命名") },
                                                                            enabled = !partialAccess && selectedVideos.size == 1,
                                                                            onClick = {
                                                                                selectionMenuOpen = false
                                                                                renameTarget = selectedVideos.singleOrNull()
                                                                            },
                                                                        )
                                                                        if (partialAccess) {
                                                                            // 置灰之后总得有条出路：这一行本身可点，直接去授权。
                                                                            HorizontalDivider()
                                                                            DropdownMenuItem(
                                                                                text = {
                                                                                    Text(
                                                                                        "当前只授权了部分视频，无法修改",
                                                                                        style = MaterialTheme.typography.bodySmall,
                                                                                    )
                                                                                },
                                                                                onClick = {
                                                                                    selectionMenuOpen = false
                                                                                    libraryCallbacks.onRequestPermission()
                                                                                },
                                                                            )
                                                                        }
                                                                    }
                                                                }
                                                            }

                                                            HomeTopBarMode.SEARCH -> IconButton(onClick = closeSearch) {
                                                                Icon(
                                                                    Icons.Default.Close,
                                                                    "退出搜索",
                                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                                )
                                                            }
                                                        }
                                                        }
                                                        }
                                                    },
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        // 停靠档底栏：**全应用唯一的一份**，恒定画在根层（页面级目的地之上，否则被整窗页盖住）。
        // 不再按 `pageLevelOpen` 在两处之间二选一：那样切页面会让底栏节点被销毁重建，
        // 且与整窗页 180ms 淡出不同步 → 真机「底栏闪烁」（用户 2026-10-18 报障）。
        // 必须显式贴底：Scaffold 的底栏槽会自动贴底，根 Box **不会** ——
        // 少了这一句底栏会摆到屏幕**最上面**并压住状态栏（用户报障，真机图 1255）。
        // 底栏与「盖住它的那一页」共用一个进度：0 = 页面就位（底栏该在这一页下面，完全隐藏），
        // 1 = 页面完全离场（完全显示）。四个覆盖页 + 设置二级页；设置**首页**不在内（它是底栏目的地，
        // 底栏照常显示）。进度在 `graphicsLayer` 里读 → 只失效绘制，不重组（底页有 PlayerView 兄弟树）。
        val dockHidingHosts = listOf(
            settingsSubPageHost, sessionsHost, favoriteFolderHost, folderScopeHost,
        )
        val dockProgress: () -> Float = { dockHidingHosts.minOf { it.progressForSibling() } }
        if (!floatingBar) {
            DockLayer(blocked = dockBlocked, progress = dockProgress) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                    dockedBarSlot()
                }
            }
        }

        // 胶囊档的悬浮底栏（或选择栏）：画在 Scaffold 之上（根 Box 的最后一层），内容从它下面穿过去
        if (floatingBar && barBackdrop != null) {
            // 选中块滑入的方向：按**目的地**序号比较新项与上一项（设置是第 4 项，一起算）
            val barSlideDirection =
                if (destination.ordinal >= previousDestination.ordinal) 1f else -1f
            LaunchedEffect(destination) { previousDestination = destination }
            val dockModifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                // 悬浮胶囊已经降到 64dp，上下 8dp 让整条视觉带 = 80dp，与停靠档同重
                // （用户 2026-11-11：「上下间距太大、观感偏肥大」）
                .padding(horizontal = 16.dp, vertical = 8.dp)

            // `Modifier.align` 按**最近的 BoxScope** 解析：包了 Crossfade 之后，
            // 把 dockModifier 挂到里面的 SelectionDock/GlassCapsuleBar 上会变成「在 Crossfade
            // 自己的包裹盒里对齐」= 失效，于是被根 Box 放到左上（真机截图：底栏压到顶栏上）。
            // 对齐必须挂在 **Crossfade 本身**（它才是根 Box 的直接子节点）。
            DockLayer(blocked = dockBlocked, progress = dockProgress) {
            // 同上：切选中态直接换，不做交叠（交叠会让胶囊投影从 0 涨上来 = 闪一下）
            Box(modifier = dockModifier) {
            // 壳不动、只换内容（用户 2026-11-15）：玻璃档的导航栏与选择栏**本来共用同一个外壳**
            // （`GlassCapsuleBar`：64dp 胶囊 + 采样模糊）。以前两个分支各 new 一次，切选中态时外壳节点
            // 被销毁重建 —— 投影与材质只能靠「不做交叠」藏拙。提到外面以后外壳是同一个节点，
            // 换的只是里面那一行，于是可以给它一次短促的淡 + 4dp 上移，而不是瞬切。
            // MD3 停靠档不在此列：那边是 `NavigationBar` 与胶囊 `Surface` 两种外壳（见 `dockedBarSlot`）。
            val pillCount = HomeTab.entries.size + 1   // 3 个 tab + 设置
            // 药丸位置 = 当前目的地。`destination` 与底栏项**同序**（3 个 tab 按枚举序 + 设置末位），
            // 所以换 tab 与开设置走的是同一条推导 —— 不会再出现"药丸在设置那项、亮的却是 tab"。
            val pillTarget = destination.ordinal.toFloat()
            val pillIndex = remember { Animatable(pillTarget) }
            val pillScope = rememberCoroutineScope()
            val pillReducedMotion = rememberReducedMotion()
            LaunchedEffect(pillTarget) {
                settleBarPill(pillIndex, pillTarget, pillReducedMotion)
            }
            // 底栏换内容的两段时钟：旧内容先退 80ms、新内容再进 80ms（不重叠）。
            // 重叠时四个 tab 标签与视频 chip 会在同一个 64dp 里同时在场 → 「标题闪一下」。
            val barSwap = rememberBarContentSwap()
            // 药丸的显隐跟**它自己那一行**的时钟：退的时候与 tab 行同拍退（不带 delay），
            // 进的时候等 tab 行开始进场再进（`inFade` 自带 delay）。以前靠宽度归零隐去药丸，
            // 节点会随状态进出组合 → 退出选择态时一块 `secondaryContainer` 色的圆角块会在
            // 淡入中的 tab 标签底下瞬现（用户 2026-11-17 报「标题还是会闪一下」）。
            val pillAlpha by animateFloatAsState(
                targetValue = if (selecting) 0f else 1f,
                animationSpec = if (selecting) barSwap.outFade else barSwap.inFade,
                label = "barPillAlpha",
            )
            GlassCapsuleBar(
                style = bottomBarStyle,
                backdrop = barBackdrop,
                pillFraction = { (pillIndex.value + 0.5f) / pillCount },
                // 选择态没有「当前目的地」：不画药丸。宽度恒为 1/项数（几何不跳），
                // 显隐只走 `pillAlpha` —— 宽度归零会让节点离场，正是「闪一下」的成因。
                pillWidthFraction = 1f / pillCount,
                pillAlpha = pillAlpha,
                // 拖动切 tab 只在浏览态接管：选择态里横拖是要滚已选胶囊的（内容里有横滑）。
                modifier = Modifier.pointerInput(pillCount, selecting) {
                    if (!selecting) {
                        detectHorizontalDragGestures(
                            onDragEnd = {
                                val landed = pillIndex.value.roundToInt().coerceIn(0, pillCount - 1)
                                pillScope.launch { settleBarPill(pillIndex, landed.toFloat(), pillReducedMotion) }
                                // 落到第 4 项 = 设置；已在设置页时再落到它 = 回原 tab（与点击同一条路）
                                if (landed == HomeTab.entries.size) {
                                    if (!settingsOpen) openSettings()
                                } else HomeTab.entries.getOrNull(landed)?.let(switchTab)
                            },
                            onDragCancel = {
                                pillScope.launch { settleBarPill(pillIndex, pillTarget, pillReducedMotion) }
                            },
                        ) { _, dragAmount ->
                            val itemPx = size.width.toFloat() / pillCount
                            if (itemPx > 0f) {
                                pillScope.launch {
                                    pillIndex.snapTo(
                                        (pillIndex.value + dragAmount / itemPx)
                                            .coerceIn(0f, pillCount - 1f),
                                    )
                                }
                            }
                        }
                    }
                },
                // 内容边距 6dp：64dp 里给文字与图标留 6+6，胶囊圆角是 50%，
                // 再大就会把「历史」这类三字标签挤到药丸边上
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
            ) {
                AnimatedContent(
                    targetState = selecting,
                    // 只淡不位移（用户 2026-11-17 第 4 次报「选择态底栏标题闪一下」）：
                    // 两段串行已保证不叠字，残留的是 slideInVertically 让新标题在头 80ms 逐帧上移约 3~4dp，
                    // 人眼把「凭空刚出现」的文字的任何位移读成抖一下。按 Motion.kt「同级切换只淡不位移」政策去掉纵向位移。
                    transitionSpec = {
                        fadeIn(barSwap.inFade).togetherWith(fadeOut(barSwap.outFade))
                    },
                    modifier = Modifier.fillMaxSize(),
                    label = "barContentSwitch",
                ) { inSelection ->
                    Row(
                        Modifier.fillMaxSize(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        if (inSelection) {
                            SelectionDockContent(
                                selected = selectedVideos,
                                onRemove = toggleSelection,
                                onStart = { onStartComparison(selectedVideos) },
                            )
                        } else {
                            HomeTab.entries.forEach { tab ->
                                CapsuleBarItem(
                                    showOwnPill = false,
                                    icon = tab.icon,
                                    label = tab.bottomBarLabel,
                                    // 选中态与药丸**同一个真源**（`destination`）：设置开着时 tab 一律不选中
                                    selected = destination.tab == tab,
                                    onClick = { switchTab(tab) },
                                    slideFrom = barSlideDirection,
                                )
                            }
                            // 与停靠档同一个第 4 项：设置是目的地，所以也吃选中态
                            CapsuleBarItem(
                                showOwnPill = false,
                                icon = Icons.Default.Settings,
                                label = "设置",
                                selected = destination == HomeDestination.SETTINGS,
                                onClick = {
                                    // 再点一次 = 回到进来时那一项（与返回键同一条路）
                                    if (!settingsOpen) openSettings()
                                },
                            )
                        }
                    }
                }
            }
            }
            }
        }

        // UI-21：窗口级顶层通知，浮在弹窗之上（基准 z-index 40）
        infoTarget?.let { target ->
            VideoInfoSheet(video = target, onDismiss = { infoTarget = null })
        }

        // 改名对话框：扩展名不让改（写成 `.mp` 就打不开了），重名/非法字符就地红字拦住。
        renameTarget?.let { target ->
            RenameVideoDialog(
                video = target,
                // 同目录下**其它**文件的名字：重名判据只跟同一个目录比
                siblingNames = library.videos
                    .filter { it.folderPath == target.folderPath && it.uri != target.uri }
                    .map { it.displayName },
                onDismiss = { renameTarget = null },
                onConfirm = { newBaseName ->
                    renameTarget = null
                    onRenameVideo(target, newBaseName)
                },
            )
        }

        // 删除确认框：确认之后才发起删除，并顺手退出选择态（列表刷新后选中项已经不存在）
        if (deleteTargets.isNotEmpty()) {
            DeleteVideosDialog(
                videos = deleteTargets,
                onDismiss = { deleteTargets = emptyList() },
                onConfirm = {
                    val targets = deleteTargets
                    deleteTargets = emptyList()
                    leaveSelection()
                    onDeleteVideos(targets)
                },
            )
        }

        // 方案二 c：选择态时把顶层提示整体抬到**选择栏之上**（栏高 + 上下留白），
        // 免得它压住「开始」/ ✕；非选择态维持原来的 24dp。
        TopLevelSnackbarHost(
            snackbarHostState,
            // 悬浮档的底栏是**浮在内容之上**的，不占布局位：只看 `selecting` 会让
            // 非选择态的提示重新压回底栏上（真机图一：收藏后已退出选择态，提示又挡住底栏）。
            // 与设置页同一个常量：只要悬浮底栏在场就抬（选择态再多抬选择栏高度）
            // 与设置页共用同一个判据函数（不要各写各的条件 —— 两处不一致过一次）
            bottomOffset = com.guanlan.compare.ui.glass.bottomTipOffset(),
        )
    }
}

/**
 * 选择上限**唯一真源是 [VideoSelection.limitForComparison]**（`take(4)`），这里不写死数字：
 * 上限将来放开（比如 6 路）只改那一处，选择栏、上限提示与对比页同拍跟着变。
 */
private fun exceedsSelectionLimit(current: List<String>, candidate: String): Boolean =
    VideoSelection.limitForComparison(current + candidate).size <= current.size

/**
 * 悬浮底栏遮住的高度 = 胶囊高度 + 上下各 12dp 外边距 + 8dp 余量。
 *
 * 它必须加进各 tab **滚动容器的 `contentPadding`**，不得加在容器外层 padding：外层做法会把滚动区
 * 在半空截断，底栏底下只剩页面背景，玻璃看着就是不透明浅色板（真机报障「透不出下层内容」）。
 * 系统栏那一份内边距已由 `Scaffold` 的 `contentWindowInsets` 处理，这里**不再叠加**。
 */
// 预留量已移入 `ui/glass/GlassBar.kt`（设置页也要用同一份，见那里的说明）

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeTopBar(
    /**
     * 外层修饰符。首页把整条带子画到屏幕顶之后，状态栏那一截**不归 `TopAppBar` 让**
     * （`windowInsets` 传的是 0，让了会多一条空白），改由调用方用 `padding(top = 状态栏高)`
     * 把整条 `TopAppBar` 压到状态栏下面。
     */
    modifier: Modifier = Modifier,
    /**
     * 标题位。收 `@Composable` 槽而不是 `String`：搜索态要把输入框放进**标题那一格**
     * （另起一行会让列表整体下移一格），三种形态因此共用同一条带子、同一份几何。
     */
    title: @Composable () -> Unit,
    /**
     * 左侧导航位（选择态放"退出选择"的 ✕）。
     *
     * 为什么要有这个槽：退出键原先挤在右侧动作区的最后一位，用户要求**把它挪到最左**
     * （与系统页面的返回位对齐），原位置改放 ⋮ 菜单 —— 右侧从此只放"对选中项做的事"。
     */
    navigationIcon: @Composable (() -> Unit)? = null,
    /**
     * 顶栏自己吃掉多少窗口 inset。
     *
     * 挂在 `Scaffold(topBar)` 槽里时用默认值（状态栏那一条由它自己让）；搬进页面里时
     * 传 `WindowInsets(0)` —— 那时内容区已经被 Scaffold 的 `insets` 让出状态栏，
     * 再让一次就会多出一条空白（页面内容整体下移一个状态栏高）。
     */
    windowInsets: WindowInsets = TopAppBarDefaults.windowInsets,
    /**
     * 容器色。默认跟随 M3（`surface`）；**叠在内容之上的页头必须传 `Color.Transparent`**：
     * `TopAppBar` 默认会刷一层不透明容器色，把下面那层玻璃底板整片盖住 —— 2026-11-13 真机
     * 「顶栏没有模糊」就是这条，录屏里顶栏带 112 帧恒为纯背景色 `(246,247,253)`。
     */
    containerColor: Color = TopAppBarDefaults.topAppBarColors().containerColor,
    actions: @Composable RowScope.() -> Unit,
) {
    TopAppBar(
        modifier = modifier,
        colors = TopAppBarDefaults.topAppBarColors(containerColor = containerColor),
        windowInsets = windowInsets,
        navigationIcon = { navigationIcon?.invoke() },
        title = title,
        actions = actions,
    )
}

/**
 * 首页内容区的**目的地**：三个 tab + 设置。
 *
 * 设置为什么也在这条链上：它是底栏的一项，用户点它和点 tab 是同一类动作
 * （"转到这一页"）。以前它是叠在内容区之上的一层覆盖页，于是
 * ①底栏要同时判 `settingsOpen` 与 `activeTab` 两处才不会亮两项；
 * ②进场动效与 tab 切换不同源（tab = 两页同动整屏横移，设置 = 整页滑过静止底页），
 * 用户 2026-11-14 的原话就是「切到设置页面还是感觉前端快一点啊，底部tab不是统一的吗」。
 * 并进来之后两者用的是**同一个** `AnimatedContent`，底栏读的也是这同一个枚举。
 *
 * `SETTINGS.tab == null`：设置没有对应的 tab 内容（它由宿主的 `settingsContent` 提供），
 * 所以 `tab` 是"这一项对应哪一页 tab 内容"，不是"底栏第几项"（顺序由 ordinal 决定）。
 */

private enum class HomeDestination(val tab: HomeTab?) {
    VIDEOS(HomeTab.VIDEOS),
    RECENT(HomeTab.RECENT),
    FAVORITES(HomeTab.FAVORITES),
    SETTINGS(null),
    ;

    companion object {
        fun of(tab: HomeTab): HomeDestination = when (tab) {
            HomeTab.VIDEOS -> VIDEOS
            HomeTab.RECENT -> RECENT
            HomeTab.FAVORITES -> FAVORITES
        }
    }
}

/**
 * 一层"页面级目的地"（盖在内容区之上的整页）：收藏夹、全部会话、显示范围列表。
 *
 * 用**数据**而不是嵌套 Composable 表达层级：原来四层 `PredictivePageBackHost` 是一层套一层
 * 写死的，想摘掉最内层（设置页）就要同时改外面三层的 `backdrop` 闭包 —— 上一版正是撞在这
 * 堵墙上整块回退。列表化之后加/删一层只改一处，底页永远只有一份。
 */
private class HomeOverlayLayer(
    /** 这一层是否就位（打开）。退场期间宿主自己还要把页面滑出去，这里只管"在不在"。 */
    val active: Boolean,
    /** 与底栏共用的进度对象：底栏要按它的进度淡出（见 `dockProgress`）。 */
    val state: PredictivePageBackHostState,
    /** 运行时日志与门用的稳定名字。 */
    val name: String,
    val onDismiss: () -> Unit,
    val content: @Composable (closeAnimated: () -> Unit) -> Unit,
)

/**
 * 把 [layers]（**自顶向下**阅读顺序）依次套成 `PredictivePageBackHost` 链，最内层是 [base]。
 */
@Composable
private fun HomePageLayers(
    layers: List<HomeOverlayLayer>,
    predictiveEnabled: Boolean,
    base: @Composable () -> Unit,
) {
    HomePageLayer(layers, index = 0, predictiveEnabled = predictiveEnabled, base = base)
}

/**
 * [HomePageLayers] 的一层递归：`index` 处的那一层包住 `index + 1`（越界 = 画底页 [base]）。
 *
 * 必须是顶层递归函数、不能写成 `var content: @Composable () -> Unit` 的循环拼接：
 * 后者在组合期每帧重建一串闭包，且 `Compose` 无法判断这些闭包的身份，
 * 会让 `PredictivePageBackHost` 的状态在无关重组时被重置。
 */
@Composable
private fun HomePageLayer(
    layers: List<HomeOverlayLayer>,
    index: Int,
    predictiveEnabled: Boolean,
    base: @Composable () -> Unit,
) {
    val layer = layers.getOrNull(index)
    if (layer == null) {
        base()
        return
    }
    PredictivePageBackHost(
        active = layer.active,
        predictiveEnabled = predictiveEnabled,
        onDismiss = layer.onDismiss,
        name = layer.name,
        state = layer.state,
        backdrop = { HomePageLayer(layers, index + 1, predictiveEnabled, base) },
        content = layer.content,
    )
}

/**
 * 搜索态的**标题格内容**：输入框占标题位，不带自己的外壳。
 *
 * 为什么把输入框放进顶栏而不是列表上方另起一行：多一行会让列表整体下移一格，
 * 进出搜索时内容跳一次；放进顶栏时搜索栏正好落在标题原本的位置，只有它自己在变。
 * 排序/视图/文件夹三个切换键在搜索时收起 —— 搜索是「找那一支片」，此时切分组方式反而干扰。
 *
 * 它**不再是**一条 `TopAppBar`：搜索态与浏览态/选择态共用同一条带子，
 * 两套外壳叠着正是用户 2026-11-14 报的「选中态太顶部还是覆盖状态」。
 */
@Composable
private fun HomeSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
) {
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    // 点搜索键就该直接能打字（真机报障「点击搜索按键要直接拉起输入法」）：
    // 光把输入框画出来不够，得主动 requestFocus 再 show 一次软键盘
    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
        keyboard?.show()
    }
    TextField(
        value = query,
        onValueChange = onQueryChange,
        placeholder = { Text("搜索视频名或文件夹") },
        singleLine = true,
        // 顶栏里再画一条下划线会把标题位切两截；容器与指示线都透明，只剩文字与占位符
        colors = TextFieldDefaults.colors(
            focusedContainerColor = Color.Transparent,
            unfocusedContainerColor = Color.Transparent,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
        ),
        modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
    )
}

/** MD3 档底栏：标准 `NavigationBar`（docked、占位、系统栏内边距自带）。 */
@Composable
private fun HomeDockedNavigationBar(
    /** 当前目的地（设置也在其中）：选中态**唯一真源**，不由各调用点各推一遍。 */
    destination: HomeDestination,
    onTabChange: (HomeTab) -> Unit,
    /** 第 4 项「设置」：转到设置页；已在设置页时 = 回到原 tab（语义由调用方给）。 */
    onSettings: () -> Unit,
) {
    NavigationBar {
        HomeTab.entries.forEach { tab ->
            NavigationBarItem(
                selected = destination.tab == tab,
                onClick = { onTabChange(tab) },
                icon = { Icon(tab.icon, null) },
                label = { Text(tab.bottomBarLabel, maxLines = 1) },
            )
        }
        // 第 4 项：设置现在是**目的地**（"转到这一页"、会整页转场），所以它有自己的选中态。
        // 它仍**不进 `HomeTab`**：设置由宿主的 `settingsOpen` 单一决定，
        // 进了枚举会让「进程被杀后恢复」多出一种非法态。
        NavigationBarItem(
            selected = destination == HomeDestination.SETTINGS,
            onClick = onSettings,
            icon = { Icon(Icons.Default.Settings, null) },
            label = { Text("设置", maxLines = 1) },
        )
    }
}

/**
 * 胶囊档底栏的一项（tab 与「设置」动作共用同一个实现）。
 *
 * 必须放在 [GlassCapsuleBar] 的 RowScope 里（靠 `weight` 均分）。
 * 收 `icon`/`label` 而不是 `HomeTab`：设置那项不是 tab，写成两个渲染函数就会有两套样式。
 */
@Composable
private fun RowScope.CapsuleBarItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    /**
     * 选中块**从哪一侧滑进来**：+1 = 新项在旧项右边（于是从左边滑入），-1 反之。
     *
     * 为什么不做"量出整排坐标再画一颗共用药丸"：那要把每个 item 的位置收上来协调，
     * 两处胶囊底栏（停靠/悬浮）都要改；按方向就地滑入在观感上同样是"药丸从旧项滑到新项"，
     * 却只要每个 item 自己一个 `Animatable`。
     */
    slideFrom: Float = 1f,
    /**
     * 是否由**本项自己**画选中底片。
     *
     * 玻璃档改成**整条栏一枚共享药丸**（能跟手拖动、松手弹簧落位，照参考 `FloatingBottomBar`）
     * 之后，各项自己的底片必须让位 —— 否则同屏两块。M3 `NavigationBar` 档不受影响（它不走这里）。
     */
    showOwnPill: Boolean = true,
) {
    val reducedMotion = rememberReducedMotion()
    val labelColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
        else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = if (reducedMotion) snap() else BarSelectedColorSpec,
        label = "barItemLabelColor",
    )
    val pillColor by animateColorAsState(
        targetValue = if (selected && showOwnPill) MaterialTheme.colorScheme.primaryContainer
        else Color.Transparent,
        animationSpec = if (reducedMotion) snap() else BarSelectedColorSpec,
        label = "barItemPillColor",
    )
    val pillScale by animateFloatAsState(
        targetValue = if (selected) BarPillSelectedScale else 1f,
        animationSpec = if (reducedMotion) snap() else BarPillScaleSpec,
        label = "barItemPillScale",
    )
    val pillOffset = remember { Animatable(0f) }
    val slidePx = with(LocalDensity.current) { BarPillSlideDistance.toPx() }
    LaunchedEffect(selected) {
        if (selected && !reducedMotion) {
            pillOffset.snapTo(slideFrom * slidePx)
            pillOffset.animateTo(0f, BarPillSlideSpec)
        } else {
            pillOffset.snapTo(0f)
        }
    }
    Row(
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .graphicsLayer {
                translationX = pillOffset.value
                scaleX = pillScale
                scaleY = pillScale
            }
            .clip(RoundedCornerShape(percent = 50))
            .background(pillColor)
            // 用 `selectable(role = Role.Tab)` 而不是 `clickable`：两档底栏的项要是**同一类语义**，
            // 无障碍才会都读成「标签页」；门也才能只按 Role=Tab 取项，不被顶栏同名标题串到。
            // `indication = null`：选中反馈由**共享药丸的移动**承担，再叠一层 M3 ripple 会出现
            // 「先冒出一个灰色方块、再切过去」（用户报障；各项底片已让位，ripple 直接画在透明底上）。
            .selectable(
                selected = selected,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Tab,
                onClick = onClick,
            )
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(icon, null, tint = labelColor, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(6.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            color = labelColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}


/**
 * 「历史播放」页（原「项目库」首页）。
 *
 * 用户口径：页内两个子列表**并列**、顶部胶囊组切换、**都用列表排列**
 * （改前是「上半区横滚卡片 + 下半区会话列表」）。
 *
 * 两个子列表各自保留滚动位置：`SaveableStateProvider(section)` 托管 —— 切走再切回来不该回到顶部
 * （与主页面 tab 托管同一手法）。
 */
@Composable
private fun HistoryTab(
    recentVideos: List<RecentVideo>,
    /** 只有体积/分辨率要查它 —— `RecentVideo` 不存这两项。 */
    libraryVideos: List<LibraryVideo>,
    onRemoveRecentVideo: (RecentVideo) -> Unit,
    onOpenRecentVideo: (RecentVideo) -> Unit,
    sessions: List<ComparisonSession>,
    onRestoreRecentSession: (ComparisonSession) -> Unit,
    onRequestSessionDelete: (ComparisonSession) -> Unit,
    pendingSessionDeleteIds: Set<String>,
    onUndoSessionDelete: (ComparisonSession) -> Unit,
    onRenameSession: (ComparisonSession, String) -> Unit,
    // 原先这里收 `style`/`backdrop` 让段切换器也做玻璃 —— **已撤**：它在录制层子树内部
    // 采样同一个 backdrop，违反「两件套不能互为父子」（真机 AGSL 崩）。段切换器改走普通 M3 表面。
    bottomInset: Dp = 0.dp,
    /** 「全部」入口：开完整会话列表（页面本体在**根层整窗**渲染，见 HomeScreen）。 */
    onOpenAll: () -> Unit,
    /** 收藏列表：只用来判每条播放记录是否已收藏（用户 2026-11-17 要求 ⋮ 里可收藏）。 */
    favorites: List<FavoriteItem>,
    /** ⋮ 里点「收藏」：走宿主既有的加收藏入口（写盘 + 刷新）。 */
    onFavoriteVideos: (List<LibraryVideo>) -> Unit,
) {
    // **F 方案**（2026-10 用户拍板）：顶部一排横向会话卡 + 下面播放记录长列表。
    // 会话是进入对比流程的**唯一入口**，所以它常驻第一屏、不随列表滚走。
    // 段切换器与它那套滑动收起机制**整块撤除**（顺带消掉了"两栏行语法不一致"的根源）。
    val videoListState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
    // `rememberSaveable`：从「全部会话」点进对比页、返回时要**回到这一页**（用户要求 3-乙）。
    // 它住在历史 tab 内，而 tab 内容外面套着 `SaveableStateProvider(tab)`，故能跨页保住。
    // 左右间距**与收藏页同一来源**（用户要求统一）：页自己再写一套 12/32 两档会与它分叉
    // 顶部让位由上面那条常驻的会话横条自己做（见 `SessionsStrip`）：列表不再让第二次，
    // 否则「对比会话」与播放记录之间会空出一整条 64dp（用户 2026-11-12 报障）
    val pagePadding = libraryContentPadding(bottomInset, topInset = 0.dp)
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.Center) {
        Column(
            Modifier.fillMaxHeight()
                // 与收藏页**同宽**：不再自己套一层 `(屏宽−32).dp`（那样左右各多缩 16dp，
                // 用户报「历史页的左右间距和收藏页不一致」就是这一层）。
                .fillMaxWidth(),
        ) {
            SessionsStrip(
                sessions = sessions,
                onRestore = onRestoreRecentSession,
                onOpenAll = onOpenAll,
            )
            HistoryVideoList(
                videos = recentVideos,
                library = libraryVideos,
                onOpen = onOpenRecentVideo,
                onRemove = onRemoveRecentVideo,
                favoriteKeys = remember(favorites) {
                    favorites.filter { it.kind == FavoriteKind.VIDEO }
                        .map { it.targetKey }
                        .toSet()
                },
                onFavorite = { lv -> onFavoriteVideos(listOf(lv)) },
                listState = videoListState,
                contentPadding = pagePadding,
            )
        }
    }
    // 「全部」：完整会话列表（重命名/删除/撤销都在这里，与旧版同一套行）—— 会话是唯一入口，
    // 不能只留横条上的最近几张，否则早先的会话就没有管理入口了。
}

/** 横条最多露几张会话卡（再多就靠「全部」）。 */
private const val MaxStripSessions = 3

/**
 * 会话横条（F 方案）：横向可滑的会话卡 + 一张「全部」。
 *
 * 为什么不做成"最近 3 个"就完事：会话是进入对比流程的唯一入口，
 * 早先的会话必须有管理入口（重命名/删除/撤销）—— 所以尾部那张「全部」是功能，不是装饰。
 */
@Composable
private fun SessionsStrip(
    sessions: List<ComparisonSession>,
    onRestore: (ComparisonSession) -> Unit,
    onOpenAll: () -> Unit,
) {
    // 空表**不提前返回**：没有「全部」入口的话，会话空态提示就永远到不了
    //（门 emptySessionSectionDrawsItsOwnHint 走的就是「点全部 → 看到还没有对比会话」这条路）。
    // 顶部固定块自己让出玻璃条高度：它不在列表里，不会从页头底下穿过去。
    Column(Modifier.padding(top = LocalTopBarInset.current)) {
        Row(
            // top 归零：页面本身已经有 8dp 顶部内边距，这里再叠一层会让「对比会话」比
            // 「视频」tab 的首条内容低一倍（用户报「会话对比标题离主标题过远」）
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "对比会话",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            // 「全部」从卡片挪到这里：横条上两张卡就占满一屏宽，卡片式入口会被挤到屏外看不见
            //（真机图）；文字链接永远可见，空表时也在（会话空态才有入口可到）。
            TextButton(onClick = onOpenAll) { Text("全部") }
        }
        androidx.compose.foundation.lazy.LazyRow(
            contentPadding = PaddingValues(horizontal = LibraryContentHorizontalPadding),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(sessions.size.coerceAtMost(MaxStripSessions)) { index ->
                val session = sessions[index]
                SessionCard(session = session, onClick = { onRestore(session) })
            }
        }
        Text(
            "播放记录",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 2.dp),
        )
    }
}

@Composable
private fun SessionCard(session: ComparisonSession, onClick: () -> Unit) {
    // 按下涟漪**只压在缩略图上**（P2，用户 2026-10-31 定）：卡片的文字区不参与按下反馈的形状，
    // 12dp 圆角的涟漪就啃不到「N 路 · 时间」那一行；整张卡的热区不变
    val pressInteraction = remember { MutableInteractionSource() }
    Column(
        modifier = Modifier
            .width(156.dp)
            .combinedClickable(
                interactionSource = pressInteraction,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            ),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        // 复用完整列表那一套会话缩略图（同一份缓存），横条上的卡才有"画面"认得出是哪次对比
        ProjectThumbnail(
            session,
            Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(MaterialTheme.shapes.medium)
                .indication(pressInteraction, ripple()),
        )
            Text(
                session.name,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                // 时间口径与播放记录**同一套**（用户要求）：上来就写年月日读不出「多久以前」
                "${session.activeVideoCount} 路 · ${relativePlayedAt(System.currentTimeMillis(), session.updatedAtMs)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
    }
}

/** 会话子列表（旧首页整块搬来：`ProjectRow` / 缩略图缓存 / 撤销占位条原样）。 */
@Composable
private fun SessionList(
    sessions: List<ComparisonSession>,
    onRestoreRecentSession: (ComparisonSession) -> Unit,
    onRequestSessionDelete: (ComparisonSession) -> Unit,
    pendingSessionDeleteIds: Set<String>,
    onUndoSessionDelete: (ComparisonSession) -> Unit,
    onRenameSession: (ComparisonSession, String) -> Unit,
    /** 与视频那条同一理由：段切换器要靠它判「正在滑动」。 */
    listState: LazyListState,
    contentPadding: PaddingValues,
) {
    val sortedSessions = remember(sessions) { sessions.sortedByDescending { it.updatedAtMs } }
    if (sortedSessions.isEmpty()) {
        EmptyStateHint(
            title = "还没有对比会话",
            subtitle = "在「视频」里长按选中 2~4 路，点开始就能建立一次对比",
        )
        return
    }
    LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = contentPadding) {
        items(sortedSessions.size, key = { sortedSessions[it].id }) { index ->
            val session = sortedSessions[index]
            Box(Modifier.animateItem()) {
                ProjectRow(
                    session,
                    // 占位期行数、行序、行高都不变：列表数据从未改动（落地要等窗口走满），
                    // 变的只是这一行的渲染形态——原行淡出、矮条叠在同一槽位里。
                    pendingDelete = session.id in pendingSessionDeleteIds,
                    onOpen = { onRestoreRecentSession(session) },
                    onRequestDelete = { onRequestSessionDelete(session) },
                    onUndoDelete = { onUndoSessionDelete(session) },
                    onRename = { name -> onRenameSession(session, name) },
                )
            }
        }
    }
}

/** 「全部会话」整页：完整列表与管理动作（复用 [SessionList] 那一套行）。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SessionListSheet(
    sessions: List<ComparisonSession>,
    onRestoreRecentSession: (ComparisonSession) -> Unit,
    onRequestSessionDelete: (ComparisonSession) -> Unit,
    pendingSessionDeleteIds: Set<String>,
    onUndoSessionDelete: (ComparisonSession) -> Unit,
    onRenameSession: (ComparisonSession, String) -> Unit,
    /** 顶栏 ←：宿主播完滑出再关（直接置空会丢掉离场动画）。 */
    onCloseAnimated: () -> Unit,
    /** 内容区底部内边距：与收藏页/视频页同一份间距真源。 */
    bottomInset: androidx.compose.ui.unit.Dp,
    /** 顶栏玻璃档位与参数：本页整窗画，页头带子必须与首页同一条件（用户报「这页没有模糊」）。 */
    topBarGlassMode: ToolbarGlassMode,
    topBarTuning: com.guanlan.compare.ui.glass.TopBarGlassTuning,
    /** 状态栏高度：带子铺到屏幕顶端，页头内容由带子自己让出这一截。 */
    statusBarInset: androidx.compose.ui.unit.Dp,
) {
    // **同一窗口内的页面**（用户报：用 Dialog 时"像盖了一层弹窗"、状态栏被压暗）→ 不建新窗口。
    // 返回手势、离场变换、底页压暗全部由外层 `PredictivePageBackHost` 承担；
    // 本页**不注册** BackHandler/PredictiveBackHandler，也不套 `predictivePageBack`。
    androidx.compose.material3.Surface(
        Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        // 采样层挂在列表上、带子画在它上面：列表从玻璃底下穿过去才有东西可糊。
        // 少了这一层，带子采样到的是一片空白 —— 用户报的「这页顶栏没有模糊」就是这个形态。
        val bandBackdrop = rememberTopBarBackdrop(topBarGlassMode)
        // 滚动门控：静止在顶部时不画玻璃带，滚下去才淡入。此前这一页未传 surfaceAlpha、
        // 默认常显，等于每帧都做一次离屏 + 模糊；这里与首页/设置补成同一套「乙 滚动感知」。
        val sessionListState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
        val sessionTopBarAlpha by animateFloatAsState(
            targetValue = if (sessionListState.canScrollBackward) 1f else 0f,
            animationSpec = tween(TopBarContentFadeMs),
        )
        Box(Modifier.fillMaxSize()) {
            Box(
                Modifier
                    .fillMaxSize()
                    .topBarGlassRecorder(topBarGlassMode, bandBackdrop),
            ) {
                CompositionLocalProvider(
                    LocalTopBarInset provides (TopBarGlassHeight + statusBarInset),
                ) {
                    SessionList(
                        sessions = sessions,
                        onRestoreRecentSession = onRestoreRecentSession,
                        onRequestSessionDelete = onRequestSessionDelete,
                        pendingSessionDeleteIds = pendingSessionDeleteIds,
                        onUndoSessionDelete = onUndoSessionDelete,
                        onRenameSession = onRenameSession,
                        listState = sessionListState,
                        contentPadding = libraryContentPadding(bottomInset),
                    )
                }
            }
            com.guanlan.compare.ui.glass.PageTopBarBand(
                mode = topBarGlassMode,
                backdrop = bandBackdrop,
                tuning = topBarTuning,
                statusBarInset = statusBarInset,
                surfaceAlpha = sessionTopBarAlpha,
            ) { barModifier ->
                HomeTopBar(
                    modifier = barModifier,
                    title = { Text("全部会话") },
                    navigationIcon = {
                        IconButton(onClick = onCloseAnimated) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "返回",
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    },
                    // 玻璃已铺到屏幕顶，窗口 inset 由带子给，`TopAppBar` 自己不再吃
                    windowInsets = WindowInsets(0, 0, 0, 0),
                    containerColor = Color.Transparent,
                    actions = {},
                )
            }
        }
    }
}

@Composable
@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
private fun ProjectRow(
    session: ComparisonSession,
    /** 已进入撤销占位：本行收成矮条，且整行不可点（打开 / ⋮ 菜单 / 改名一并关掉） */
    pendingDelete: Boolean,
    onOpen: () -> Unit,
    onRequestDelete: () -> Unit,
    onUndoDelete: () -> Unit,
    onRename: (String) -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    var renameVisible by remember { mutableStateOf(false) }
    var name by remember(session.id, session.name) { mutableStateOf(session.name) }
    // 行内撤销占位槽位：高度恒 48dp，删除时原行只原地平移+淡出、矮条叠进同一槽位，上下行逐像素不动。
    // 删除**不再有确认弹窗**（`deleteVisible` 已删）：点「删除」只请求，撤销入口就是这一行原位收成的矮条。
    UndoPlaceholderSlot(
        deleted = pendingDelete,
        placeholderText = "已删除会话",
        onUndo = onUndoDelete,
    ) { interactable ->
        Column(
            // 长按不再兼开菜单（用户 2026-10-31：按长不保留）——行尾 ⋮ 是唯一入口，
            // 与视频库/历史/收藏三页同一个手势，整行点击仍然直接打开会话
            Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).clickable(
                enabled = interactable,
                onClick = onOpen,
            ),
        ) {
            Row(
                // 横向留白**只由滚动区的 libraryContentPadding(16dp) 提供**：行内再加一层就会
                // 变成 28dp，比同页顶栏标题多缩 12dp（用户 2026-10-31：列表和标题不在一条线上）
                modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // 缩略图尺寸与收藏页/视频页同一份真源（用户要求对齐）
                val (sessionThumbWidth, sessionThumbHeight) = rememberThumbnailSize()
                ProjectThumbnail(session, Modifier.size(sessionThumbWidth, sessionThumbHeight))
                Column(Modifier.weight(1f)) {
                    Text(
                        session.name,
                        // 行内强调位用 titleSmall（14sp/Medium），不给正文打 Bold
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        // 「路数」= **活跃路数**（总槽数减已删除槽）：删除不压缩 videoUris，
                        // 直接显示 videoUris.size 会让删掉一路后项目页路数不变（用户报障）。
                        // 隐藏是临时态、不入档，故不计入。
                        "${session.activeVideoCount} 路 · ${session.markers.size} 个标记 · ${relativePlayedAt(System.currentTimeMillis(), session.updatedAtMs)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                // 行尾 ⋮：原来这里是一枚纯装饰的 ▶（点了没反应，重命名/删除只能靠长按开弹层）。
                // 现在与其它三个列表页同一入口：点开共用下拉菜单，整行点击仍是打开会话。
                Box {
                    // 占位期（等撤销窗口走满）连 ⋮ 一起置灰：改名/删除不能对一条等着落地的行生效
                    IconButton(enabled = interactable, onClick = { menuExpanded = true }) {
                        Icon(
                            Icons.Default.MoreVert,
                            "更多操作",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    AppDropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                        DropdownMenuItem(
                            text = { Text("重命名") },
                            onClick = {
                                menuExpanded = false
                                renameVisible = true
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("删除") },
                            onClick = {
                                menuExpanded = false
                                onRequestDelete()
                            },
                        )
                    }
                }
            }
        }
    }
    if (renameVisible) {
        AlertDialog(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            onDismissRequest = { renameVisible = false },
            title = { Text("重命名会话") },
            text = { OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true) },
            confirmButton = { TextButton(onClick = { onRename(name); renameVisible = false }) { Text("保存") } },
            dismissButton = { TextButton(onClick = { renameVisible = false }) { Text("取消") } },
        )
    }
}

/** 进程级缩略图缓存：返回首页不重读 MediaStore（键 = 首个视频 URI，换源自动换键） */
/**
 * 首页缩略图缓存。提成具名 object 是为了让诊断心跳能读到它的占用
 * （原来是个文件私有 val，内存归因读数看不到它，只能靠猜）。
 *
 * 视频库那份缩略图缓存是**另一个** object（`LibraryThumbnailCache`，走系统 `loadThumbnail`），
 * 内存归因要把两者求和（见 `MainActivityExport.memoryAttributionLine`）。
 */
internal object ThumbnailCache : android.util.LruCache<String, android.graphics.Bitmap>(64) {
    fun byteCount(): Long {
        var total = 0L
        for (key in snapshot().keys) total += get(key)?.allocationByteCount?.toLong() ?: 0L
        return total
    }
}

private val thumbnailCache = ThumbnailCache

@Composable
private fun ProjectThumbnail(session: ComparisonSession, modifier: Modifier? = null) {
    val context = LocalContext.current
    val cacheKey = session.videoUris.firstOrNull().orEmpty()
    // 读不到就画占位，不给「重试」入口（用户 2026-11-15 拍板，理由同视频库那处）。
    val thumbnail by produceState<android.graphics.Bitmap?>(
        initialValue = thumbnailCache.get(cacheKey),
        session.id,
    ) {
        if (value == null && cacheKey.isNotEmpty()) {
            // 2026-11-17：**不再直连 `VideoThumbnailReader`**。原先这一行自己走抓帧档，而视频库/历史页
            // 走的是 `loadLibraryThumbnail` 的三档链 —— 同一支片子在这里是「抓帧档的 512 宽某一亮帧」，
            // 在视频库是「系统档的 256 宽近首帧」，于是用户看到「同视频不同分辨率缩略图不一样，
            // 都不在一个画面上的」。取帧时刻、尺寸、缓存三件事只能有一个归属，就是那条链。
            value = withContext(Dispatchers.IO) {
                loadLibraryThumbnail(context, Uri.parse(cacheKey))
            }?.also { thumbnailCache.put(cacheKey, it) }
        }
    }
    val colors = if (session.videoUris.size > 2) {
        listOf(Color(0xFFC6874D), Color(0xFF4B2819), Color(0xFFE8C58B))
    } else {
        listOf(Color(0xFF6F968C), Color(0xFF1A2A2B), Color(0xFFA9AA7C))
    }
    val thumbnailSize = if (LocalConfiguration.current.screenWidthDp >= 600) 86.dp to 52.dp else 68.dp to 46.dp
    Box(
        (modifier ?: Modifier.size(thumbnailSize.first, thumbnailSize.second))
            .clip(MaterialTheme.shapes.medium)
            .background(Brush.linearGradient(colors)),
        contentAlignment = Alignment.Center,
    ) {
        // `thumbnail` 是 produceState 的值：同一帧内它可能从 null 变成非空，
        // 用 `!!` 会在重组竞态下崩在组合里（这里是首页列表，路径很短）。
        val thumbnailBitmap = thumbnail
        if (thumbnailBitmap != null) {
            Image(
                bitmap = thumbnailBitmap.asImageBitmap(),
                contentDescription = "会话视频缩略图",
                modifier = Modifier.fillMaxSize(),
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
            )
        } else {
            Icon(
                Icons.Default.History,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(30.dp),
            )
        }
    }
}

/** 顶栏三形态：普通态在页面里，选择/搜索态盖在它上面（两者都是 `when` 分派，不再做交叉淡化）。 */
private enum class HomeTopBarMode { SELECTION, SEARCH, NORMAL }

/**
 * 「下一次 tab 切换要不要跳过动画」的一次性开关。
 *
 * 为什么不是 `mutableStateOf`：它只在 [HomeScreen] 的 `transitionSpec`（非 @Composable、
 * 在组合之外执行）里读写，用 State 会在组合期写状态；用普通字段既无副作用也不会引发重组。
 */
/**
 * 页头内容（标题 / 动作组 / 退出键 / 底板）共用的淡入淡出时长。
 *
 * 四处必须同一个数：以前 ✕ 是 0ms、标题与动作 180ms、底板 120ms —— 同一条带子上四套时间轴，
 * 观感就是「各走各的」（用户 2026-11-16 报「标题与选中态过渡不丝滑」）。
 */
private const val TopBarContentFadeMs = 180

/**
 * 选择态的退出键（自己展开 / 收起，时长同页头其余内容）。
 *
 * 单独抽成顶层 composable 是必须的：`navigationIcon` 的 lambda 处在页面 `Column` 的作用域里，
 * 就地写 `AnimatedVisibility` 会被解析成 `ColumnScope` 那个重载并报 DSL_SCOPE_VIOLATION。
 */
@Composable
private fun SelectionExitButton(visible: Boolean, onClick: () -> Unit) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(TopBarContentFadeMs)) + expandHorizontally(tween(TopBarContentFadeMs)),
        exit = fadeOut(tween(TopBarContentFadeMs)) + shrinkHorizontally(tween(TopBarContentFadeMs)),
    ) {
        IconButton(onClick = onClick) {
            Icon(
                Icons.Default.Close,
                "退出选择",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private class TabSwitchGate {
    /**
     * 哪一次切换要直接到位（从层级页切回某个 tab 时用；其余为 null = 正常滑入）。
     *
     * 按**目标目的地**记而不是「下一次」布尔：`AnimatedContent` 在过渡期间每次重组都会重新求值
     * `transitionSpec`，布尔读一次就被清掉、后续求值退回滑入（实测）。按目的地记则整段过渡内稳定，
     * 下一次切换时被重新赋值（无层级页打开 → null）。
     *
     * 类型必须是 [HomeDestination] 而不是 `HomeTab?`：设置也是目的地且 `tab == null`，
     * 用 `HomeTab?` 时「进设置」与「没有标记」都读成 null → `null == null` 恒成立 →
     * 进出设置永远走零动画（用户 2026-11-15 报「切到设置直接没有动画」）。
     */
    var snapForDestination: HomeDestination? = null
}

/**
 * 底栏与「盖住它的那一页」同一条进度显隐（用户 2026-11-11 拍板：二级页不显示 dock）。
 *
 * 两件事必须分开做，缺一件都不对：
 * - **画**：`graphicsLayer` 里读 [progress]（绘制期读，只失效绘制，不重组整页 —— 底页有 PlayerView 兄弟树）。
 * - **命中**：进度归零后整层**离开组合**。`graphicsLayer` 的 alpha 只影响绘制、**不影响命中测试**，
 *   留着 alpha=0 的节点会得到一条「看不见却能点」的死区（那一条正好压在页面底部内容上）。
 *   所以被挡住时要在**组合期**读一次进度来决定留不留节点：重组只发生在这小块、且只在页面进出那一段。
 */
@Composable
private fun DockLayer(
    blocked: Boolean,
    progress: () -> Float,
    content: @Composable BoxScope.() -> Unit,
) {
    val visibility = if (blocked) progress() else 1f
    if (visibility <= 0.01f) return
    Box(
        Modifier.fillMaxSize().graphicsLayer {
            val value = progress()
            alpha = value
            translationY = (1f - value) * 16.dp.toPx()
        },
        content = content,
    )
}

// 「软边」的渐隐比例已从常量搬到 `TopBarGlassTuning.fadeFraction`（真机可调）：
// 固定 1/4（16dp）实测在 64dp 处仍读得出一条横线，而这条线只能靠「渐变从多高开始」来消。
