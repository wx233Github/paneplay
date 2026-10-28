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
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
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
import com.guanlan.compare.ui.theme.rememberContentShiftSpec
import com.guanlan.compare.ui.theme.rememberContentSwitchSpec
import com.guanlan.compare.ui.theme.rememberReducedMotion
import com.guanlan.compare.ui.theme.rememberRefreshIndicatorFadeSpec
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.guanlan.compare.feature.compare.UndoPlaceholderSlot
import com.guanlan.compare.media.VideoThumbnailReader
import com.guanlan.compare.media.library.LibraryVideo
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
import com.guanlan.compare.ui.theme.showReplacing
import com.guanlan.compare.ui.videoinfo.VideoInfoSheet
import com.guanlan.compare.ui.theme.TopLevelSnackbarHost
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.guanlan.compare.navigation.predictivePageBack
import com.guanlan.compare.navigation.overlayBackBackdrop
import androidx.compose.ui.layout.onGloballyPositioned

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
     * 是否启用预测返回（设置项）。文件夹下钻的退出手势要用它：开 = 走 `PredictiveBackHandler`、
     * 关 = 走普通 `BackHandler`（两者必须互斥，否则同一发返回退两层）。
     */
    predictiveBackEnabled: Boolean,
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
    // ⚠ 采样层必须**跟着 tab 重建**：读数实证（2026-10-28）全程只有一次 `glass:backdrop-created`，
    // 切 tab 不重建 → 底栏一直残留上一个 tab 的画面（真机确认「一直在」）。
    // `key()` 只能用在**组合体内**（不能塞进 Modifier 链），这里正是合法位置。
    // ⚠ 采样层必须跟着**内容身份**重建。只按 `activeTab` 不够：切到「设置」时 `activeTab` 不变、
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
    // 退出选择态 / 切 tab / 退出搜索 都走这里，三处判据（清什么）只写一次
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
    // 🚫 不写成两条 BackHandler 靠注册顺序决定谁先收到：那是隐式规则，将来加第三个临时态没人记得。
    BackHandler(enabled = selecting || searchActive) {
        when {
            selecting -> leaveSelection()
            else -> closeSearch()
        }
    }
    val switchTab: (HomeTab) -> Unit = { tab ->
        if (tab != activeTab) {
            // 从页面级目的地切回来时，内容直接到位（只留页面退场那一段动效）
            tabSwitchGate.snapForTab = if (settingsOpen || showAllSessions) tab else null
            activeTab = tab
            // 切 tab 清掉选择与搜索：选择栏只在视频库页有意义，带着一串看不见的选中项切到
            // 「最近播放」再切回来，用户会以为是自己记错了。
            leaveSelection()
            closeSearch()
        }
    }

    LaunchedEffect(statusMessage) {
        statusMessage?.let {
            snackbarHostState.showReplacing(it)
            onDismissStatus()
        }
    }

    Box(Modifier.fillMaxSize()) {
        // 顶栏三形态（「选择态优先于搜索态」的口径不变，只是收成一处判定）⑩-3
        val topBarMode = when {
            selecting -> HomeTopBarMode.SELECTION
            activeTab == HomeTab.VIDEOS && searchActive -> HomeTopBarMode.SEARCH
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
                        onOpenSettings = onOpenSettings,
                        settingsOpen = settingsOpen,
                        onCloseSettings = onCloseSettings,
                    )
                }
            }
        }

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            topBar = topBar@{
                // 设置是底栏的目的地之一：它开着时顶栏交给设置页自己 —— 首页那条
                // 「视频 + 搜索/列表/⋮」不许留在画面上（真机图 28091 就是它压在「设置」标题上方）。
                // 设置 / 全部会话是**根层整窗页**：它们自己盖住顶栏，
                // 所以这里**不做让位**（让位会让内容区高度突变 → 进页面时 UI 跳动，用户报障）。
                // ⑩-3：三形态之间淡入淡出。`Crossfade` 只能吃一个 targetState，
                // 所以条件先收成枚举，这里按枚举分派。
                Crossfade(
                    targetState = topBarMode,
                    animationSpec = rememberContentSwitchSpec(),
                    label = "homeTopBar",
                ) { mode ->
                when (mode) {
                    // 选择态**优先于**搜索态：底栏这时已被选择栏取代，顶栏若还渲染搜索框就是「一屏两套状态」，
                    // 而且选择态的「已选择 N」与退出 ✕ 会被搜索框顶掉、无处可退。
                    HomeTopBarMode.SELECTION -> HomeTopBar(title = "已选择 ${selectedVideos.size}") {
                        // 选择态里排序/视图/搜索都无处生效（点一下会切选中态），顶栏只留「对这批选中项做的事」+ 出口。
                        // 收藏动作不退出选择态：用户可以接着点「开始」开对比（参考实现也是"多选态里加入收藏"）。
                        // 不可用时**只置灰不隐藏**（行内控件不得随值出现/消失，见 rules-ui）。
                        // ⚠ 这里必须**自己按可用状态给灰度**：显式 tint 会盖掉 `IconButton` 的禁用内容色，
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
                        IconButton(onClick = leaveSelection) {
                            Icon(Icons.Default.Close, "退出选择", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }

                    HomeTopBarMode.SEARCH -> HomeSearchTopBar(
                        query = searchQuery,
                        onQueryChange = { searchQuery = it },
                        onClose = closeSearch,
                    )

                    HomeTopBarMode.NORMAL -> HomeTopBar(
                        title = activeTab.label,
                        // 只有视频库会重查（收藏/历史没有刷新动作）
                        refreshing = activeTab == HomeTab.VIDEOS && library.refreshing,
                    ) {
                        // 设置键**始终直挂顶栏**（三个 tab 都一样）：设置是最高频的出口，
                        // 收进溢出菜单会让「从首页进设置」多一次点击（也有既有门盯着这个入口）。
                        if (activeTab == HomeTab.VIDEOS) {
                            LibraryTopBarActions(
                                state = library,
                                callbacks = libraryCallbacks,
                                onSearch = { searchActive = true },
                            )
                        }
                    }
                }
                }

            },
            bottomBar = {
                // 停靠档底栏**永远只画在根层**（见下方 `if (!floatingBar)` 那段），这里只留等高占位。
                // 为什么不能在两处各画一次：页面级目的地开关时节点会在「Scaffold 槽」与「根层」之间
                // 迁移 —— 旧节点被销毁、新节点重建，且与整窗页 180ms 的淡出不同步，真机表现是
                // 「从设置页切到别的底栏项，底栏先消失、淡出完又突然出现」（用户 2026-10-18 报障）。
                // ⚠ 槽必须留出与真底栏**完全等高**的空间：M3 `NavigationBar` 自带导航栏 inset，
                // 占位板必须带同一个，否则内容区高度差一个手势条、切页面时内容跟着跳。
                if (!floatingBar) {
                    Spacer(Modifier.height(BottomBarHeight).navigationBarsPadding())
                }
            },
        ) { insets ->
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(insets)
                    // 采样源挂在**内容区**（底栏的兄弟节点）：挂到底栏自己身上会自采样
                    .barGlassRecorder(bottomBarStyle, barBackdrop),
            ) {
                // 读数：切 tab 的时间点，与 `glass:backdrop-created` 配对就能判断采样层是否重建
                androidx.compose.runtime.LaunchedEffect(activeTab) {
                    com.guanlan.compare.diagnostics.RuntimeLog.log("glass:tab=$activeTab")
                }
                // 第 0 层 = 首页 tab 内容：上层覆盖页正在返回时从左侧补位，并被压暗
                Box(
                    Modifier.fillMaxSize().overlayBackBackdrop(0).then(
                        Modifier.onGloballyPositioned { coords ->
                            com.guanlan.compare.navigation.logLayerGeometry(
                                "layer0",
                                coords.size.width,
                                coords.size.height,
                            )
                        },
                    ),
                ) {
                    // 设置是底栏的目的地之一：开着时内容区给它，底栏照常显示
                    //（`if/else` 而不是叠加：两者不共存，也没有"半透明叠着"的中间态）
                    // ⚠ 规格必须在**组合期**取好再交给 `transitionSpec`：那个 lambda 不是 @Composable，
                    // 在里面调 rememberXxxSpec() 会编译不过（这里踩过）。
                    val contentFade = rememberContentSwitchSpec()
                    val contentShift = rememberContentShiftSpec()
                    AnimatedContent(
                        targetState = activeTab,
                        modifier = Modifier.fillMaxSize(),
                        transitionSpec = {
                            // 方向感：往右切时新页从右侧滑入、往左切从左侧滑入。
                            // 方向与底栏选中块的滑入同源（都由 tab 序号决定），两处读起来是一件事。
                            // ⚠ 标记必须在这里**读并清**，不能靠 `LaunchedEffect(activeTab)` 复位：
                            // 那个 effect 比 AnimatedContent 先组合、先跑，会在本 lambda 读到之前
                            // 就把标记清掉（实测：加了复位后动画又回来了）。
                            // ⚠ 判据**不消耗**标记：`AnimatedContent` 在过渡期间每次重组都会重新调用本
                            // lambda 并采用最后返回值 —— 「读一次即清」会让后续调用退回滑入（实测：第一次
                            // snap=true、之后两次 false，动画照旧）。故按「目标 tab」记，下一次切换时自然被覆盖。
                            val snapThisSwitch = tabSwitchGate.snapForTab == targetState
                            if (snapThisSwitch) {
                                // 页面级目的地正在退场：内容直接到位，两段动效不同跑
                                fadeIn(snap()) togetherWith fadeOut(snap())
                            } else {
                                val shift = if (targetState.ordinal >= initialState.ordinal) 1 else -1
                                (slideInHorizontally(contentShift) { w -> shift * w / 14 } +
                                    fadeIn(contentFade))
                                    .togetherWith(fadeOut(contentFade))
                            }
                        },
                        label = "homeTabContent",
                    ) { tab ->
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
                                predictiveBackEnabled = predictiveBackEnabled,
                                pageActive = pageActive,
                            )
                        }
                    }}
                }
            }
        }

        // 页面级目的地进出的规格：与 tab 切换**同一套**（滑 1/14 屏宽 + 淡）。
        // ⚠ 必须在组合期取好再交给 `enter`/`exit` —— 那两个参数不是 @Composable，
        // 在里面调 `rememberXxxSpec()` 编译不过（同一坑见上面 tab 的 `transitionSpec`）。
        val pageFade = rememberContentSwitchSpec()
        val pageShift = rememberContentShiftSpec()

        // ── 页面级目的地：**根层整窗页** ─────────────────────────────────────────────
        // 为什么必须在根层：它们的**表面**要铺满整个窗口（含状态栏与导航栏那两条），否则预测返回的
        // 缩放/位移带不动那两条 —— 对比页就是这么做的（表面整窗 + 内容按 `systemBars` 自己内缩）。
        // 留在 Scaffold 内容区里会被 `.padding(insets)` 收进来，表面只到状态栏下沿/导航栏上沿（用户报障）。
        // 顺带：整窗页自己盖住顶栏 → 首页**不需要**顶栏让位 → 进页面时没有高度突变（修「UI 跳动」）。
        // 层 0（tab 内容）在被上层覆盖页返回时压暗：放在设置页之前 = 画在 tab 内容之上、设置页之下
        com.guanlan.compare.navigation.OverlayBackScrim(layer = 0)
        androidx.compose.animation.AnimatedVisibility(
            visible = settingsOpen,
            // 从右侧滑入 1/14 屏宽 + 淡入；退场原路向右滑出 —— 与底栏 tab 切换同一套观感。
            // 设置是底栏最后一项，方向恒为「从右进、向右出」，不随来源 tab 变（用户 2026-10-19 拍板）。
            enter = androidx.compose.animation.slideInHorizontally(pageShift) { it / 14 } +
                androidx.compose.animation.fadeIn(pageFade),
            exit = androidx.compose.animation.slideOutHorizontally(pageShift) { it / 14 } +
                androidx.compose.animation.fadeOut(pageFade),
            label = "settingsPage",
        ) {
            androidx.compose.material3.Surface(
                // 第 1 层 = 设置页整窗：更上层的「全部会话/显示范围」返回时它也补位
                Modifier.fillMaxSize().overlayBackBackdrop(1),
                color = MaterialTheme.colorScheme.background,
            ) {
                settingsContent(snackbarHostState)
            }
        }
        // 设置页在被更上层的「全部会话/显示范围」返回时压暗
        com.guanlan.compare.navigation.OverlayBackScrim(layer = 1)
        androidx.compose.animation.AnimatedVisibility(
            visible = showAllSessions,
            // 与设置页同一套进出（同族页面动效必须一致，用户 2026-10-19 拍板「一起改」）
            enter = androidx.compose.animation.slideInHorizontally(pageShift) { it / 14 } +
                androidx.compose.animation.fadeIn(pageFade),
            exit = androidx.compose.animation.slideOutHorizontally(pageShift) { it / 14 } +
                androidx.compose.animation.fadeOut(pageFade),
            label = "allSessionsPage",
        ) {
            androidx.compose.material3.Surface(
                Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background,
            ) {
                SessionListSheet(
                    active = showAllSessions,
                    predictiveBackEnabled = predictiveBackEnabled,
                    backdropLayer = if (settingsOpen) 1 else 0,
                    sessions = sessions,
                    onRestoreRecentSession = {
                        showAllSessions = false
                        onRestoreRecentSession(it)
                    },
                    onRequestSessionDelete = onRequestSessionDelete,
                    pendingSessionDeleteIds = pendingSessionDeleteIds,
                    onUndoSessionDelete = onUndoSessionDelete,
                    onRenameSession = onRenameSession,
                    onDismiss = { showAllSessions = false },
                    bottomInset = pageBottomInset,
                )
            }
        }
        // 停靠档底栏：**全应用唯一的一份**，恒定画在根层（页面级目的地之上，否则被整窗页盖住）。
        // 不再按 `pageLevelOpen` 在两处之间二选一：那样切页面会让底栏节点被销毁重建，
        // 且与整窗页 180ms 淡出不同步 → 真机「底栏闪烁」（用户 2026-10-18 报障）。
        // ⚠ 必须显式贴底：Scaffold 的底栏槽会自动贴底，根 Box **不会** ——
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
            // ⚠ `Modifier.align` 按**最近的 BoxScope** 解析：包了 Crossfade 之后，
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
                        onClick = { if (settingsOpen) onCloseSettings() else onOpenSettings() },
                    )
                }
            }            }
        }

        // UI-21：窗口级顶层通知，浮在弹窗之上（基准 z-index 40）
        infoTarget?.let { target ->
            VideoInfoSheet(video = target, onDismiss = { infoTarget = null })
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
 * ⚠ 它必须加进各 tab **滚动容器的 `contentPadding`**，不得加在容器外层 padding：外层做法会把滚动区
 * 在半空截断，底栏底下只剩页面背景，玻璃看着就是不透明浅色板（真机报障「透不出下层内容」）。
 * 系统栏那一份内边距已由 `Scaffold` 的 `contentWindowInsets` 处理，这里**不再叠加**。
 */
// 预留量已移入 `ui/glass/GlassBar.kt`（设置页也要用同一份，见那里的说明）

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeTopBar(
    title: String,
    /**
     * 刷新中：标题后面挂一枚转圈。
     *
     * 为什么挂在**标题槽**而不是动作区：动作区是右对齐的，插一枚图标会把搜索/显示方式/⋮
     * 整体推走一格（就是项目里反复修的「UI 跳动」）；标题是左对齐的，转圈出现在它右边，
     * 不动任何既有控件的位置。
     */
    refreshing: Boolean = false,
    actions: @Composable RowScope.() -> Unit,
) {
    TopAppBar(
        // 必须 `maxLines = 1`：200% 字阶下两字标题会折成两行，把整条顶栏撑高到 ~150dp
        // （离线出图实测，见 `HomeRenderTest.homeListFont200Narrow`），动作图标也被挤到中间。
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    title,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    // fill = false：标题按内容宽占位、挤不下时才缩，转圈永远留在可见区
                    modifier = Modifier.weight(1f, fill = false),
                )
                AnimatedVisibility(
                    visible = refreshing,
                    enter = fadeIn(rememberRefreshIndicatorFadeSpec()),
                    exit = fadeOut(rememberRefreshIndicatorFadeSpec()),
                ) {
                    CircularProgressIndicator(
                        Modifier
                            .padding(start = 8.dp)
                            // 18dp：比动作图标（24dp）小一档、又比 16dp 在 200% 字阶下更看得出来
                            .size(18.dp)
                            .semantics { contentDescription = "正在刷新" },
                        color = MaterialTheme.colorScheme.primary,
                        strokeWidth = 2.dp,
                    )
                }
            }
        },
        actions = actions,
    )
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
    onCloseSettings: () -> Unit,
) {
    NavigationBar {
        HomeTab.entries.forEach { tab ->
            NavigationBarItem(
                selected = !settingsOpen && tab == activeTab,
                onClick = {
                    if (settingsOpen) onCloseSettings()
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
            onClick = { if (settingsOpen) onCloseSettings() else onOpenSettings() },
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
            // ⚠ `indication = null`：选中反馈由**共享药丸的移动**承担，再叠一层 M3 ripple 会出现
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
    // ⚠ 空表**不提前返回**：没有「全部」入口的话，会话空态提示就永远到不了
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
            contentPadding = PaddingValues(horizontal = 12.dp),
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
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        // 照 F 稿：卡片**没有背景**（只留圆角缩略图 + 下面两行无底文字）
        color = Color.Transparent,
        modifier = Modifier.width(156.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            // 复用完整列表那一套会话缩略图（同一份缓存），横条上的卡才有"画面"认得出是哪次对比
            ProjectThumbnail(session, Modifier.fillMaxWidth().aspectRatio(16f / 9f))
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

/** 「全部会话」弹层：完整列表与管理动作（复用 [SessionList] 那一套行）。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SessionListSheet(
    /** 「返回预测」开关：开启时返回走跟手预览，关闭时退回普通返回。 */
    predictiveBackEnabled: Boolean,
    /** 这一页的**底页**层号：设置页开着时是 1，否则是首页内容 0。 */
    backdropLayer: Int,
    sessions: List<ComparisonSession>,
    onRestoreRecentSession: (ComparisonSession) -> Unit,
    onRequestSessionDelete: (ComparisonSession) -> Unit,
    pendingSessionDeleteIds: Set<String>,
    onUndoSessionDelete: (ComparisonSession) -> Unit,
    onRenameSession: (ComparisonSession, String) -> Unit,
    onDismiss: () -> Unit,
    /** 内容区底部内边距：与收藏页/视频页同一份间距真源。 */
    bottomInset: androidx.compose.ui.unit.Dp,
    /** 是否**活跃**：退场动画期间仍组合着，此时返回处理器必须让位。 */
    active: Boolean = true,
) {
    // **独立界面**（用户要求：不再是底部弹层）：整页 + 顶栏「← + 全部会话」，
    // 返回键与 ← 都能回。入场走内容切换的标准过渡（与其它页面一致）。
    // 开了「返回预测」时由下面的 PredictiveBackHandler 接管：它是整页覆盖层，语义与库页下钻同级。
    // 两条按开关互斥——同时 enabled 会处理两次（一次预览、一次直接关）。
    BackHandler(enabled = active && !predictiveBackEnabled) { onDismiss() }

    // 跟手预览：**只做淡 + 轻微缩小**，不做水平位移 —— 同级内容是标准过渡（`rules-ui`），
    // 这一页的进入也是淡入，位移会与系统「整窗后退」方向对不上。
    val backProgress = remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    val backFling = remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    val backMotion = com.guanlan.compare.navigation.PredictiveBackMotion
    val backDeviceCorner = com.guanlan.compare.navigation.rememberDeviceCornerRadiusDp()
    var backCommitAnimating by remember { androidx.compose.runtime.mutableStateOf(false) }
    PredictiveBackHandler(enabled = active && predictiveBackEnabled) { events ->
        if (backCommitAnimating) {
            events.collect { }
            return@PredictiveBackHandler
        }
        // 告诉下层：第 2 层（「全部会话」）正在返回；底页由调用方给（设置页开着是 1，否则 0）
        com.guanlan.compare.navigation.OverlayBackBackdrop.begin(
            2, backdropLayer, backProgress, backFling,
        )
        // 打断起步：从当前实际位移续上（与其它页面同一纪律）
        val from0 = backMotion.interruptStart(backProgress.floatValue, backFling.floatValue)
        backFling.floatValue = 0f
        backProgress.floatValue = from0
        try {
            events.collect {
                backProgress.floatValue = backMotion.applyGestureProgress(from0, it.progress)
                com.guanlan.compare.navigation.logGestureProgress(
                    "sessions", backProgress.floatValue,
                )
            }
            backCommitAnimating = true
            com.guanlan.compare.navigation.animatePredictiveBack(backProgress, backFling, 1f) {
                backCommitAnimating = false
                com.guanlan.compare.navigation.OverlayBackBackdrop.end()
                onDismiss()
            }
        } catch (e: java.util.concurrent.CancellationException) {
            com.guanlan.compare.navigation.animatePredictiveBack(backProgress, backFling, 0f) {
                backCommitAnimating = false
                com.guanlan.compare.navigation.OverlayBackBackdrop.end()
            }
        }
    }
    // **同一窗口内的页面**（用户报：用 Dialog 时"像盖了一层弹窗"、状态栏被压暗）→ 不建新窗口
    androidx.compose.material3.Surface(
        // 与设置页同一套离场变换（位移 + 缩 0.9 + 设备圆角），见 `predictivePageBack`
        Modifier.fillMaxSize()
            .overlayBackBackdrop(2)
            .predictivePageBack(backProgress, backFling, backDeviceCorner),
        color = MaterialTheme.colorScheme.background,
    ) {
            Column(Modifier.fillMaxSize().navigationBarsPadding()) {
                androidx.compose.material3.TopAppBar(
                    // 该页现在是**根层整窗页**：窗口 inset 由它自己吃（默认值）；
                    // 归零是"宿主已吃过一次"时的修法，那时它在内容区里（用户报标题下移）。
                    title = { Text("全部会话") },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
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
    /** 已进入撤销占位：本行收成矮条，且整行不可点（打开 / 长按菜单 / 改名一并关掉） */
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
            Modifier.fillMaxWidth().combinedClickable(
                enabled = interactable,
                onClick = onOpen,
                onLongClick = { menuExpanded = true },
            ),
        ) {
            Row(
                // 左右 12dp 与收藏页的行**同一份**（列表本身的 libraryContentPadding 也是 12dp，
                // 两处相加才等于收藏页的 24dp；少了这一层就会比收藏页各少 12dp —— 用户报过）
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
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
                Icon(Icons.Default.PlayArrow, "打开会话", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            }
        }
    }
    if (menuExpanded) {
        ModalBottomSheet(onDismissRequest = { menuExpanded = false }) {
            Text("会话操作", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(24.dp, 8.dp))
            TextButton(onClick = { menuExpanded = false; renameVisible = true }, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) { Text("重命名", modifier = Modifier.fillMaxWidth()) }
            TextButton(onClick = { menuExpanded = false; onRequestDelete() }, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) { Text("删除", modifier = Modifier.fillMaxWidth()) }
            Spacer(Modifier.height(24.dp))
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
 * ⚠ 视频库那份缩略图缓存是**另一个** object（`LibraryThumbnailCache`，走系统 `loadThumbnail`），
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

/** 顶栏三形态。收成枚举是因为 `Crossfade` 只能吃一个 targetState（⑩-3）。 */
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
