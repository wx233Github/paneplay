package com.guanlan.compare.feature.home

import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import com.guanlan.compare.ui.glass.FloatingBarReserve
import com.guanlan.compare.ui.theme.BarPillScaleSpec
import com.guanlan.compare.ui.theme.BarPillSelectedScale
import com.guanlan.compare.ui.theme.BarPillSlideDistance
import com.guanlan.compare.ui.theme.BarPillSlideSpec
import com.guanlan.compare.ui.theme.BarSelectedColorSpec
import com.guanlan.compare.ui.theme.rememberContentSwitchSpec
import com.guanlan.compare.ui.theme.rememberDestinationSlideSpec
import com.guanlan.compare.ui.theme.rememberReducedMotion
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import com.guanlan.compare.media.VideoThumbnailReader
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
import com.guanlan.compare.navigation.PredictivePageKind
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
    var previousTab by remember { mutableStateOf(activeTab) }
    val tabStateHolder = rememberSaveableStateHolder()
    // 只有玻璃档建采样源：默认档建了不画，也照样每帧录整个内容区（同「默认档不挂录制层」的开销纪律）
    // 采样层必须**跟着 tab 重建**：读数实证（2026-10-28）全程只有一次 `glass:backdrop-created`，
    // 切 tab 不重建 → 底栏一直残留上一个 tab 的画面（真机确认「一直在」）。
    // `key()` 只能用在**组合体内**（不能塞进 Modifier 链），这里正是合法位置。
    // 采样层必须跟着**内容身份**重建。只按 `activeTab` 不够：切到「设置」时 `activeTab` 不变、
    // 变的是 `settingsOpen`（真机 2026-10-28 明确指出「只有切到设置页不重建」）。
    val barBackdrop = androidx.compose.runtime.key(activeTab, settingsOpen) {
        rememberBarBackdrop(bottomBarStyle)
    }
    val floatingBar = bottomBarStyle.isGlass
    // 悬浮档不占布局位，把它遮住的高度交给各 tab 的**滚动容器 contentPadding**（不是容器外层 padding）
    val contentBottomInset = if (floatingBar) FloatingBarReserve else 0.dp
    /**
     * **页面级目的地**的底部预留：它们画在底栏**下面**（底栏是根层最后画的），
     * 所以停靠档也要留出底栏高度，否则最后一条会被底栏压住点不到。
     */
    val pageBottomInset = if (floatingBar) FloatingBarReserve else BottomBarHeight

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
    var showAllSessions by rememberSaveable { mutableStateOf(false) }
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

    // 首页的两个临时态共用**一条**返回分派，优先级写在条件里：
    // ① 搜索态：返回 = 清词关框（不是退出 App，真机报障第 8 条）；
    // ② 选择态**优先**：选择态下底栏已被选择栏取代，而顶栏原本在搜索态下会继续渲染搜索框
    //    （「已选择 N」与退出 ✕ 被它顶掉）→ 选择态在界面上"隐形"、无处可退。
    // 不写成两条 BackHandler 靠注册顺序决定谁先收到：那是隐式规则，将来加第三个临时态没人记得。
    // 设置页开着时让位：设置首页那一层现在**不拦截**返回（按返回回桌面），
    // 首页的临时态（选择/搜索）藏在设置页后面，此时接管只会表现为「按了没反应」。
    BackHandler(enabled = (selecting || searchActive) && !settingsOpen) {
        when {
            selecting -> leaveSelection()
            else -> closeSearch()
        }
    }
    // 打开设置 = 底栏第 4 个目的地。 必须先清掉已开的页面级目的地：
    // 设置页在宿主链里是**最内层**（它的底页就是 tab 内容），收藏夹/全部会话开着时它会被整页盖住，
    // 用户看到的就是「只有药丸动、界面不变」。与 `switchTab` 同一条约定：切目的地先离开已开的页面。
    val openSettings: () -> Unit = {
        if (showAllSessions) showAllSessions = false
        if (favoriteTrail.isNotEmpty()) favoriteTrail = emptyList()
        onOpenSettings()
    }
    val switchTab: (HomeTab) -> Unit = { tab ->
        // 页面级目的地（全部会话）开着时切 tab 必须**同时收起它**：否则底下的 tab 换了、
        // 整页还盖着，用户看到的就是「只有药丸动、界面不变」（真机 2026-10-28 报障同款）。
        // 设置页那条由宿主回调收起（它持有 settingsOpen）。
        if (showAllSessions) showAllSessions = false
        // 收藏夹页面同理：tab 一换，整页盖着的收藏夹必须一起收起，否则「只有药丸动、界面不变」
        if (favoriteTrail.isNotEmpty()) favoriteTrail = emptyList()
        if (tab != activeTab) {
            // 从页面级目的地切回来时，内容直接到位（只留页面退场那一段动效）
            tabSwitchGate.snapForTab = if (settingsOpen || showAllSessions) tab else null
            activeTab = tab
            // 切 tab 清掉选择与搜索：选择栏只在视频库页有意义，带着一串看不见的选中项切到
            // 「最近播放」再切回来，用户会以为是自己记错了。
            leaveSelection()
            closeSearch()
            newFavoriteFolderOpen = false
        }
    }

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
        // 顶栏三形态（「选择态优先于搜索态」的口径不变，只是收成一处判定）⑩-3
        val topBarMode = when {
            selecting -> HomeTopBarMode.SELECTION
            searchActive && (activeTab == HomeTab.VIDEOS || activeTab == HomeTab.FAVORITES) ->
                HomeTopBarMode.SEARCH
            else -> HomeTopBarMode.NORMAL
        }
        // 停靠档底栏（含选择栏）：**唯一实现**，两处调用（Scaffold 底栏槽 / 页面级目的地的根层）
        val dockedBarSlot: @Composable () -> Unit = {
            Crossfade(
                targetState = selecting,
                animationSpec = rememberContentSwitchSpec(),
                label = "homeDockedBar",
            ) { selectingNow ->
                if (selectingNow) {
                    SelectionDock(
                        style = bottomBarStyle,
                        backdrop = barBackdrop,
                        selected = selectedVideos,
                        onRemove = toggleSelection,
                        onStart = { onStartComparison(selectedVideos) },
                    )
                } else {
                    HomeDockedNavigationBar(
                        activeTab = activeTab,
                        onTabChange = switchTab,
                        onOpenSettings = openSettings,
                        settingsOpen = settingsOpen,
                        onLeaveOverlays = {
                            if (settingsOpen) onCloseSettings()
                        },
                    )
                }
            }
        }

        // ── 页面级目的地：**由容器统一接管** ─────────────────────────────────────────
        // 底页、层间压暗、前景离场变换必须由**同一个容器、同一个进度对象**驱动：分成三处写时
        // 任何一处都会错一半（真机 2026-10-28：页面飞走了底页是空底、底页有压暗却不动、
        // 前景只到"底栏上方"就结束）。详见 `PredictivePageBackHost`。
        // 层级：Scaffold（tab 内容）→ 设置页 → 全部会话 → 显示范围/管理文件夹。
        //
        // 采样层（玻璃底栏用）必须包住**所有页面层**：底栏要采"当前屏幕上最上面那一页"。
        // 之前它只包 Scaffold 内容区，三个覆盖页都在它外面 → 底栏透出被盖住的 tab 内容
        // （真机 2026-10-28：停在「管理文件夹」时底栏里是历史播放的缩略图）。
        // 底栏本身必须在采样层**外面**：在里层会采到自己上一帧（自反馈拖影，见 GlassSurface 的注释）。
        Box(Modifier.fillMaxSize().barGlassRecorder(bottomBarStyle, barBackdrop)) {
            val folderScopeHost = rememberPredictivePageBackHostState()
            val sessionsHost = rememberPredictivePageBackHostState()
            val favoriteFolderHost = rememberPredictivePageBackHostState()
            val settingsHost = rememberPredictivePageBackHostState()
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
            PredictivePageBackHost(
                active = folderScope != null,
                predictiveEnabled = predictiveBackEnabled,
                onDismiss = onDismissFolderScope,
                name = "folder-scope",
                state = folderScopeHost,
                backdrop = {
                    PredictivePageBackHost(
                        active = showAllSessions,
                        predictiveEnabled = predictiveBackEnabled,
                        onDismiss = { showAllSessions = false },
                        name = "all-sessions",
                        state = sessionsHost,
                        backdrop = {
                            PredictivePageBackHost(
                                active = favoriteTrail.isNotEmpty(),
                                predictiveEnabled = predictiveBackEnabled,
                                onDismiss = { favoriteTrail = favoriteTrail.dropLast(1) },
                                name = "favorite-folder",
                                state = favoriteFolderHost,
                                backdrop = {
                            // ── 设置首页 = 底栏第 4 个目的地 ─────────────────────────────────
                            // 它并进宿主不是为了接管返回（返回仍回桌面，见 PredictivePageKind.Destination），
                            // 而是为了拿到与另外四个层级页**同一套**进出动效：整屏滑 + 底页补位 + 层间压暗。
                            // 之前它是唯一用 `AnimatedVisibility` + `it / 14` + 淡的页（真机上「几乎没动」），
                            // 那套 1/14 规格就是"底栏 tab 切换快得像瞬间换完"的同款病根。
                            PredictivePageBackHost(
                                active = settingsOpen,
                                predictiveEnabled = predictiveBackEnabled,
                                onDismiss = onCloseSettings,
                                name = "settings",
                                kind = PredictivePageKind.Destination,
                                state = settingsHost,
                                backdrop = {
                            Scaffold(
                                containerColor = MaterialTheme.colorScheme.background,
                                // 顶栏**不走 Scaffold 槽**：槽会占位，槽高一变就牵动内容区
                                // （2026-11-03 逐帧实测：退出选择态那一帧整页下移 64dp、下一帧弹回 = 用户说的「闪一下」）。
                                // 现在三种形态都画在内容层里：普通态那份随页面滑，选择/搜索那份盖在它上面（见下方 `modalTopBar`），
                                // 几何恒定，没有任何一边会因为顶栏换人而重新测量。
                                topBar = {},
                                bottomBar = {
                                    // 停靠档底栏**永远只画在根层**（见下方 `if (!floatingBar)` 那段），这里只留等高占位。
                                    // 为什么不能在两处各画一次：页面级目的地开关时节点会在「Scaffold 槽」与「根层」之间
                                    // 迁移 —— 旧节点被销毁、新节点重建，且与整窗页 180ms 的淡出不同步，真机表现是
                                    // 「从设置页切到别的底栏项，底栏先消失、淡出完又突然出现」（用户 2026-10-18 报障）。
                                    // 槽必须留出与真底栏**完全等高**的空间：M3 `NavigationBar` 自带导航栏 inset，
                                    // 占位板必须带同一个，否则内容区高度差一个手势条、切页面时内容跟着跳。
                                    if (!floatingBar) {
                                        Spacer(Modifier.height(BottomBarHeight).navigationBarsPadding())
                                    }
                                },
                            ) { insets ->
                                Box(
                                    Modifier
                                        .fillMaxSize()
                                        .padding(insets),
                                ) {
                                    // 读数：切 tab 的时间点，与 `glass:backdrop-created` 配对就能判断采样层是否重建
                                    androidx.compose.runtime.LaunchedEffect(activeTab) {
                                        com.guanlan.compare.diagnostics.RuntimeLog.log("glass:tab=$activeTab")
                                    }
                                    // 第 0 层 = 首页 tab 内容：覆盖页的底页就是它
                                    Box(Modifier.fillMaxSize()) {
                                        // 设置是底栏的目的地之一：开着时内容区给它，底栏照常显示
                                        //（`if/else` 而不是叠加：两者不共存，也没有"半透明叠着"的中间态）
                                        // 规格必须在**组合期**取好再交给 `transitionSpec`：那个 lambda 不是 @Composable，
                                        // 在里面调 rememberXxxSpec() 会编译不过（这里踩过）。
                                        // tab 内容切换 = **整页横移**（见 DestinationSlideSpec）：
                                        // 新页整屏滑入、旧页整屏左推。整屏位移必须裁边，
                                        // 否则滑入中的页面会画到内容区之外（顶栏/底栏那圈 inset 上）。
                                        val tabSlide = rememberDestinationSlideSpec()
                                        AnimatedContent(
                                            targetState = activeTab,
                                            modifier = Modifier.fillMaxSize().clipToBounds(),
                                            transitionSpec = {
                                                // 方向感：往右切时新页从右侧滑入、往左切从左侧滑入。
                                                // 方向与底栏选中块的滑入同源（都由 tab 序号决定），两处读起来是一件事。
                                                // 标记必须在这里**读并清**，不能靠 `LaunchedEffect(activeTab)` 复位：
                                                // 那个 effect 比 AnimatedContent 先组合、先跑，会在本 lambda 读到之前
                                                // 就把标记清掉（实测：加了复位后动画又回来了）。
                                                // 判据**不消耗**标记：`AnimatedContent` 在过渡期间每次重组都会重新调用本
                                                // lambda 并采用最后返回值 —— 「读一次即清」会让后续调用退回滑入（实测：第一次
                                                // snap=true、之后两次 false，动画照旧）。故按「目标 tab」记，下一次切换时自然被覆盖。
                                                val snapThisSwitch = tabSwitchGate.snapForTab == targetState
                                                if (snapThisSwitch) {
                                                    // 页面级目的地正在退场：内容直接到位，两段动效不同跑
                                                    fadeIn(snap()) togetherWith fadeOut(snap())
                                                } else {
                                                    // 方向感：往右切时新页从右侧整屏滑入、往左切从左侧滑入；
                                                    // 旧页反向**也退整屏** —— 两层一起走整屏才读成「换了一页」
                                                    // （只退 1/4 读起来是「换内容」，用户 2026-11-01 要求改成整屏推出）。
                                                    // 两层都**不淡化也不压暗**：旧页半透明会透出窗口底色，在真机上读成
                                                    // 「幽灵/发白」（用户 2026-11-01 报障）；新页淡着进来则读不到"整块在移动"。
                                                    val shift = if (targetState.ordinal >= initialState.ordinal) 1 else -1
                                                    slideInHorizontally(tabSlide) { w -> shift * w }
                                                        .togetherWith(
                                                            slideOutHorizontally(tabSlide) { w -> -shift * w },
                                                        )
                                                }
                                            },
                                            label = "homeTabContent",
                                        ) { tab ->
                                        // ★ 不透明底：三个 tab 页自己都没有底色，两层同时在场时
                                        // 下面那一页的行会从上面那页的空隙里**透出来**（真机 2026-11-01：
                                        // 切到「收藏」途中，行间露出历史播放的片名与「找不到该文件 · 14 小时前」，
                                        // 整屏像两页叠影）。同型先例见 `VideoLibraryTab` 的「不透明底」注释。
                                        // 必须画在**页面包装层**：一处覆盖三个 tab，别让每页各写一遍。
                                        Column(
                                            Modifier.fillMaxSize()
                                                .background(MaterialTheme.colorScheme.background),
                                        ) {
                                        // 顶栏随页面一起滑（用户 2026-11-02 拍板乙）：每个 tab 各带一份，
                                        // 切 tab 时标题与动作跟内容同拍整屏横移 —— 与设置页那种整窗页同形。
                                        // 选择态/搜索态的顶栏仍留在 Scaffold 槽里：它们是跨 tab 的模态状态，
                                        // 不属于某一页，跟着页面滑反而会在切换中短暂消失。
                                        // 页面顶栏**无条件在场**（模态顶栏改成盖在它上面，不再占位）：
                                        // 一旦按形态增删它，内容区高度就会变 —— 真机逐帧实测就是
                                        // 「退出选择那一帧整页下移 64dp、下一帧弹回」（用户说的「闪一下」）。
                                        HomeTabTopBar(
                                            tab = tab,
                                            library = library,
                                            callbacks = libraryCallbacks,
                                            onSearch = { searchActive = true },
                                            onNewFolder = { newFavoriteFolderOpen = true },
                                        )
                                        Box(Modifier.weight(1f)) {
                                        tabStateHolder.SaveableStateProvider(tab) {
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
                                        }}}
                                        }
                                    }
                                    // 模态顶栏（选择 / 搜索）：只**盖住**页面顶栏，不参与测量。
                                    // 它是跨 tab 的模态状态，不属于任何一页，所以不随页面横移。
                                    if (topBarMode != HomeTopBarMode.NORMAL) {
                                        Box(
                                            Modifier
                                                .align(alignment = androidx.compose.ui.Alignment.TopStart)
                                                .fillMaxWidth()
                                                .background(MaterialTheme.colorScheme.background),
                                        ) {
                                        // 模态顶栏按枚举分派。它盖在页面顶栏之上、**不占位**，
                                        // 所以进出选择/搜索态都不会改内容区高度（2026-11-03 逐帧实测过没有位移）。
                                        when (topBarMode) {
                                            // 选择态**优先于**搜索态：底栏这时已被选择栏取代，顶栏若还渲染搜索框就是「一屏两套状态」，
                                            // 而且选择态的「已选择 N」与退出 ✕ 会被搜索框顶掉、无处可退。
                                            HomeTopBarMode.SELECTION -> HomeTopBar(
                                                title = "已选择 ${selectedVideos.size}",
                                                // 已在内容层里：状态栏那段由 Scaffold 的 insets 让过，这里再让一次会多一条空白
                                                windowInsets = WindowInsets(0, 0, 0, 0),
                                                // 退出选择 = 顶栏**最左**（用户 2026-10 定：与返回位对齐）；
                                                // 原位置改成 ⋮，里面放"对这批选中项做的事"（删除 / 重命名）。
                                                navigationIcon = {
                                                    IconButton(onClick = leaveSelection) {
                                                        Icon(
                                                            Icons.Default.Close,
                                                            "退出选择",
                                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        )
                                                    }
                                                },
                                            ) {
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

                                            HomeTopBarMode.SEARCH -> HomeSearchTopBar(
                                                query = searchQuery,
                                                onQueryChange = { searchQuery = it },
                                                onClose = closeSearch,
                                            )

                                            // 普通态的顶栏已搬进页面（随 tab 整屏横移，见下面的 HomeTabTopBar）；
                                            // 这里只留跨 tab 的模态态：选择态与搜索态。
                                            HomeTopBarMode.NORMAL -> Unit
                                        }

                                        }
                                    }
                                }
                                }
                                },
                                content = {
                                    androidx.compose.material3.Surface(
                                        // 设置页整窗：更上层的「显示范围」返回时它也补位
                                        Modifier.fillMaxSize(),
                                        color = MaterialTheme.colorScheme.background,
                                    ) {
                                        settingsContent(snackbarHostState)
                                    }
                                },
                            )
                                },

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
                            )
                        },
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
                            )
                        },
                    )
                },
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
            )
        }
        // 停靠档底栏：**全应用唯一的一份**，恒定画在根层（页面级目的地之上，否则被整窗页盖住）。
        // 不再按 `pageLevelOpen` 在两处之间二选一：那样切页面会让底栏节点被销毁重建，
        // 且与整窗页 180ms 淡出不同步 → 真机「底栏闪烁」（用户 2026-10-18 报障）。
        // 必须显式贴底：Scaffold 的底栏槽会自动贴底，根 Box **不会** ——
        // 少了这一句底栏会摆到屏幕**最上面**并压住状态栏（用户报障，真机图 1255）。
        if (!floatingBar) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                dockedBarSlot()
            }
        }

        // 胶囊档的悬浮底栏（或选择栏）：画在 Scaffold 之上（根 Box 的最后一层），内容从它下面穿过去
        if (floatingBar && barBackdrop != null) {
            // 选中块滑入的方向：按 tab 序号比较新项与上一项（设置那项永不选中，不参与）
            val barSlideDirection = if (activeTab.ordinal >= previousTab.ordinal) 1f else -1f
            LaunchedEffect(activeTab) { previousTab = activeTab }
            val dockModifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
            // `Modifier.align` 按**最近的 BoxScope** 解析：包了 Crossfade 之后，
            // 把 dockModifier 挂到里面的 SelectionDock/GlassCapsuleBar 上会变成「在 Crossfade
            // 自己的包裹盒里对齐」= 失效，于是被根 Box 放到左上（真机截图：底栏压到顶栏上）。
            // 对齐必须挂在 **Crossfade 本身**（它才是根 Box 的直接子节点）。
            Crossfade(
                targetState = selecting,
                animationSpec = rememberContentSwitchSpec(),
                label = "homeFloatingBar",
                modifier = dockModifier,
            ) { selectingNow ->
            if (selectingNow) {
                SelectionDock(
                    style = bottomBarStyle,
                    backdrop = barBackdrop,
                    selected = selectedVideos,
                    onRemove = toggleSelection,
                    onStart = { onStartComparison(selectedVideos) },
                                    )
            } else {
                // ★ **共享药丸**（照参考 `FloatingBottomBar`）：一枚块**跟手移动**、松手**弹簧落位**。
                // 为什么不是各项自画底片：那样只能做"从某侧滑入"、没法跟手 —— 参考实现是一枚共享块。
                val pillCount = HomeTab.entries.size + 1   // 3 个 tab + 设置
                val pillTarget =
                    if (settingsOpen) HomeTab.entries.size.toFloat() else activeTab.ordinal.toFloat()
                val pillIndex = remember { Animatable(pillTarget) }
                val pillScope = rememberCoroutineScope()
                val pillReducedMotion = rememberReducedMotion()
                LaunchedEffect(pillTarget) {
                    settleBarPill(pillIndex, pillTarget, pillReducedMotion)
                }
                GlassCapsuleBar(
                    style = bottomBarStyle,
                    backdrop = barBackdrop,
                    pillFraction = { (pillIndex.value + 0.5f) / pillCount },
                    pillWidthFraction = 1f / pillCount,
                    // 拖动 = 药丸**跟手**移动（snapTo，不能用弹簧，否则拖不动）；
                    // 松手 = 落到最近一项 + 弹簧落位 + 真的切过去（落到设置那项就开设置）。
                    modifier = Modifier.pointerInput(pillCount) {
                        detectHorizontalDragGestures(
                            onDragEnd = {
                                val landed = pillIndex.value.roundToInt().coerceIn(0, pillCount - 1)
                                pillScope.launch { settleBarPill(pillIndex, landed.toFloat(), pillReducedMotion) }
                                if (landed == HomeTab.entries.size) onOpenSettings()
                                else HomeTab.entries.getOrNull(landed)?.let(switchTab)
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
                    },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                    ) {
                    HomeTab.entries.forEach { tab ->
                        CapsuleBarItem(
                            showOwnPill = false,
                            icon = tab.icon,
                            label = tab.bottomBarLabel,
                            // 设置页是当前目的地时，tab 不得同时显示选中（否则底栏亮两项）
                            selected = !settingsOpen && tab == activeTab,
                            onClick = {
                                if (settingsOpen) onCloseSettings()
                                switchTab(tab)
                            },
                            slideFrom = barSlideDirection,
                        )
                    }
                    // 与停靠档同一个第 4 项：设置是动作，永不选中
                    CapsuleBarItem(
                        showOwnPill = false,
                        icon = Icons.Default.Settings,
                        label = "设置",
                        // 设置改成底栏目的地后**要显示选中态**（它是"转到这一页"，不再是纯动作）
                        selected = settingsOpen,
                        onClick = {
                            if (settingsOpen) onCloseSettings() else openSettings()
                        },
                    )
                }
            }            }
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
    title: String,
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
    actions: @Composable RowScope.() -> Unit,
) {
    TopAppBar(
        windowInsets = windowInsets,
        navigationIcon = { navigationIcon?.invoke() },
        // 必须 `maxLines = 1`：200% 字阶下两字标题会折成两行，把整条顶栏撑高到 ~150dp
        // （离线出图实测，见 `HomeRenderTest.homeListFont200Narrow`），动作图标也被挤到中间。
        title = {
            Text(
                title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        actions = actions,
    )
}

/**
 * 单个 tab 的顶栏（普通态）：标题 = tab 名，右侧是该页的动作。
 *
 * 它画在**页面里**而不是 `Scaffold(topBar)` 槽里：这样切 tab 时标题与动作跟内容同拍整屏横移，
 * 与设置页那种整窗页同形（用户 2026-11-02 拍板乙）。选择态/搜索态是跨 tab 的模态状态，留在槽里。
 *
 * 不画刷新转圈：刷新入口已改成下拉（顶栏转圈与下拉指示器会同时转，读起来像两件事）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeTabTopBar(
    tab: HomeTab,
    library: LibraryUiState,
    callbacks: LibraryCallbacks,
    onSearch: () -> Unit,
    onNewFolder: () -> Unit,
) {
    HomeTopBar(title = tab.label, windowInsets = WindowInsets(0, 0, 0, 0)) {
        when (tab) {
            HomeTab.VIDEOS -> LibraryTopBarActions(state = library, callbacks = callbacks, onSearch = onSearch)
            // 收藏页两枚：搜索（与库页同一位置、同一图标）+ 新建收藏夹。
            // 新建原本是列表首行那张卡，卡片底色与页面只差 1.03:1、边界看不出来（用户 2026-10-30 报）。
            HomeTab.FAVORITES -> {
                IconButton(onClick = onSearch) {
                    Icon(Icons.Default.Search, "搜索收藏", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = onNewFolder) {
                    Icon(Icons.Default.Add, "新建收藏夹", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            // 历史页没有刷新/搜索动作，顶栏保持空（设置键在底栏）
            HomeTab.RECENT -> Unit
        }
    }
}

/**
 * 搜索态的顶栏：标题槽换成输入框，动作只留一个 ✕。
 *
 * 为什么把输入框放进顶栏而不是列表上方另起一行：多一行会让列表整体下移一格，
 * 进出搜索时内容跳一次；放进顶栏时搜索栏正好落在标题原本的位置，只有它自己在变。
 * 排序/视图/文件夹三个切换键在搜索时收起 —— 搜索是「找那一支片」，此时切分组方式反而干扰。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeSearchTopBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onClose: () -> Unit,
) {
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    // 点搜索键就该直接能打字（真机报障「点击搜索按键要直接拉起输入法」）：
    // 光把输入框画出来不够，得主动 requestFocus 再 show 一次软键盘
    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
        keyboard?.show()
    }
    TopAppBar(
        // 内容层已经被 Scaffold 的 insets 让过状态栏，这里再让一次就会多出一条空白
        windowInsets = WindowInsets(0, 0, 0, 0),
        title = {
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
        },
        actions = {
            IconButton(onClick = onClose) {
                Icon(Icons.Default.Close, "退出搜索", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
    )
}

/** MD3 档底栏：标准 `NavigationBar`（docked、占位、系统栏内边距自带）。 */
@Composable
private fun HomeDockedNavigationBar(
    activeTab: HomeTab,
    onTabChange: (HomeTab) -> Unit,
    onOpenSettings: () -> Unit,
    settingsOpen: Boolean,
    /** 收起页面级目的地（设置页）。切 tab / 点设置都先走这里。 */
    onLeaveOverlays: () -> Unit,
) {
    NavigationBar {
        HomeTab.entries.forEach { tab ->
            NavigationBarItem(
                selected = !settingsOpen && tab == activeTab,
                onClick = {
                    onLeaveOverlays()
                    onTabChange(tab)
                },
                icon = { Icon(tab.icon, null) },
                label = { Text(tab.bottomBarLabel, maxLines = 1) },
            )
        }
        // 第 4 项是**动作**不是目的地：点它开顶层设置覆盖层。所以 `selected` 恒 false，
        // 也**不进 `HomeTab`**（设置是覆盖层不是页面，进了会让「进程被杀后恢复」多出一种非法态）。
        NavigationBarItem(
            selected = settingsOpen,
            onClick = {
                onLeaveOverlays()
                if (!settingsOpen) onOpenSettings()
            },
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
) {
    // **F 方案**（2026-10 用户拍板）：顶部一排横向会话卡 + 下面播放记录长列表。
    // 会话是进入对比流程的**唯一入口**，所以它常驻第一屏、不随列表滚走。
    // 段切换器与它那套滑动收起机制**整块撤除**（顺带消掉了"两栏行语法不一致"的根源）。
    val videoListState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
    // `rememberSaveable`：从「全部会话」点进对比页、返回时要**回到这一页**（用户要求 3-乙）。
    // 它住在历史 tab 内，而 tab 内容外面套着 `SaveableStateProvider(tab)`，故能跨页保住。
    // 左右间距**与收藏页同一来源**（用户要求统一）：页自己再写一套 12/32 两档会与它分叉
    val pagePadding = libraryContentPadding(bottomInset)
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
    Column {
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
) {
    // **同一窗口内的页面**（用户报：用 Dialog 时"像盖了一层弹窗"、状态栏被压暗）→ 不建新窗口。
    // 返回手势、离场变换、底页压暗全部由外层 `PredictivePageBackHost` 承担；
    // 本页**不注册** BackHandler/PredictiveBackHandler，也不套 `predictivePageBack`。
    androidx.compose.material3.Surface(
        Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
            Column(Modifier.fillMaxSize().navigationBarsPadding()) {
                androidx.compose.material3.TopAppBar(
                    // 该页是**整窗页**：窗口 inset 由它自己吃（默认值）。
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
                )
        SessionList(
            sessions = sessions,
            onRestoreRecentSession = onRestoreRecentSession,
            onRequestSessionDelete = onRequestSessionDelete,
            pendingSessionDeleteIds = pendingSessionDeleteIds,
            onUndoSessionDelete = onUndoSessionDelete,
            onRenameSession = onRenameSession,
            listState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() },
            contentPadding = libraryContentPadding(bottomInset),
        )
            }
        }}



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
    val thumbnail by produceState<android.graphics.Bitmap?>(initialValue = thumbnailCache.get(cacheKey), session.id) {
        if (value == null && cacheKey.isNotEmpty()) {
            value = withContext(Dispatchers.IO) { VideoThumbnailReader.read(context, Uri.parse(cacheKey)) }
                ?.also { thumbnailCache.put(cacheKey, it) }
        }
    }
    val colors = if (session.videoUris.size > 2) {
        listOf(Color(0xFFC6874D), Color(0xFF4B2819), Color(0xFFE8C58B))
    } else {
        listOf(Color(0xFF6F968C), Color(0xFF1A2A2B), Color(0xFFA9AA7C))
    }
    val thumbnailSize = if (LocalConfiguration.current.screenWidthDp >= 600) 86.dp to 52.dp else 68.dp to 46.dp
    Box(
        (modifier ?: Modifier.size(thumbnailSize.first, thumbnailSize.second)).clip(MaterialTheme.shapes.medium).background(Brush.linearGradient(colors)),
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
            Icon(Icons.Default.History, null, tint = Color.White, modifier = Modifier.size(30.dp))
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
private class TabSwitchGate {
    /**
     * 哪一次 tab 切换要直接到位（从页面级目的地切回来时用；其余为 null = 正常滑入）。
     *
     * 按**目标 tab** 记而不是「下一次」布尔：`AnimatedContent` 在过渡期间每次重组都会重新求值
     * `transitionSpec`，布尔读一次就被清掉、后续求值退回滑入（实测）。按 tab 记则整段过渡内稳定，
     * 下一次切 tab 时被重新赋值（无页面打开 → null）。
     */
    var snapForTab: HomeTab? = null
}
