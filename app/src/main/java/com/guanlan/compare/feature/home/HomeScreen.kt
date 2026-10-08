package com.guanlan.compare.feature.home

import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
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
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import com.guanlan.compare.ui.theme.BarPillScaleSpec
import com.guanlan.compare.ui.theme.BarPillSelectedScale
import com.guanlan.compare.ui.theme.BarPillSlideDistance
import com.guanlan.compare.ui.theme.BarPillSlideSpec
import com.guanlan.compare.ui.theme.BarSelectedColorSpec
import com.guanlan.compare.ui.theme.rememberContentShiftSpec
import com.guanlan.compare.ui.theme.rememberContentSwitchSpec
import com.guanlan.compare.ui.theme.rememberReducedMotion
import com.guanlan.compare.ui.theme.CollapsingBarSpec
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.guanlan.compare.feature.compare.UndoPlaceholderSlot
import com.guanlan.compare.feature.compare.WorkspaceLayout
import com.guanlan.compare.media.VideoThumbnailReader
import com.guanlan.compare.media.library.LibraryVideo
import com.guanlan.compare.selection.VideoSelection
import com.guanlan.compare.session.ComparisonSession
import com.guanlan.compare.session.FavoriteKind
import com.guanlan.compare.session.favoriteKeyOf
import com.guanlan.compare.session.FavoriteItem
import com.guanlan.compare.session.RecentVideo
import com.guanlan.compare.session.SessionPresentation
import com.guanlan.compare.ui.glass.BottomBarHeight
import com.guanlan.compare.ui.glass.BottomBarStyle
import com.guanlan.compare.ui.glass.GlassCapsuleBar
import com.guanlan.compare.ui.glass.barGlassRecorder
import com.guanlan.compare.ui.glass.rememberBarBackdrop
import com.guanlan.compare.ui.videoinfo.VideoInfoSheet
import com.guanlan.compare.ui.theme.ChoicePillGroup
import com.guanlan.compare.ui.theme.TopLevelSnackbarHost
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
    /** 设置整屏页由 MainActivity 顶层覆盖层渲染；本页只把入口接到同一个开关。 */
    onOpenSettings: () -> Unit,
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
    // 底栏"上一项"：只为算滑入方向（见 CapsuleBarItem 的 slideFrom）
    var previousTab by remember { mutableStateOf(activeTab) }
    val tabStateHolder = rememberSaveableStateHolder()
    // 只有玻璃档建采样源：默认档建了不画，也照样每帧录整个内容区（同「默认档不挂录制层」的开销纪律）
    val barBackdrop = rememberBarBackdrop(bottomBarStyle)
    val floatingBar = bottomBarStyle.isGlass
    // 悬浮档不占布局位，把它遮住的高度交给各 tab 的**滚动容器 contentPadding**（不是容器外层 padding）
    val contentBottomInset = if (floatingBar) FloatingBarReserve else 0.dp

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
    val scope = rememberCoroutineScope()

    val toggleSelection: (LibraryVideo) -> Unit = { video ->
        val uri = video.uri.toString()
        when {
            uri in selectedUris -> selectedUris = selectedUris - uri
            // 上限提示回**顶层 Snackbar**（用户拍板方案二 c）：内联那套塞在读数格里会被挤成一撮
            // 小字、不注意看不到（真机图二）。选择态下 Snackbar 整体上移（见 bottomOffset），
            // 所以不会盖住「开始」/ ✕。上限数字仍从同一个真源算，不在文案里写死「4」。
            exceedsSelectionLimit(selectedUris, uri) -> scope.launch {
                snackbarHostState.showSnackbar(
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
            activeTab = tab
            // 切 tab 清掉选择与搜索：选择栏只在视频库页有意义，带着一串看不见的选中项切到
            // 「最近播放」再切回来，用户会以为是自己记错了。
            leaveSelection()
            closeSearch()
        }
    }

    LaunchedEffect(statusMessage) {
        statusMessage?.let {
            snackbarHostState.showSnackbar(it)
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
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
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
                                snackbarHostState.showSnackbar(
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

                    HomeTopBarMode.NORMAL -> HomeTopBar(title = activeTab.label) {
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
                if (!floatingBar) {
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
                        )
                    }                    }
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
                Box(Modifier.fillMaxSize()) {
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
                            val shift = if (targetState.ordinal >= initialState.ordinal) 1 else -1
                            (slideInHorizontally(contentShift) { w -> shift * w / 14 } +
                                fadeIn(contentFade))
                                .togetherWith(fadeOut(contentFade))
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
                            )

                            HomeTab.FAVORITES -> FavoritesTab(
                                items = favorites,
                                videos = library.videos,
                                callbacks = favoriteCallbacks,
                                bottomInset = contentBottomInset,
                                predictiveBackEnabled = predictiveBackEnabled,
                            )
                        }
                    }}
                }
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
                GlassCapsuleBar(
                    style = bottomBarStyle,
                    backdrop = barBackdrop,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                    ) {
                    HomeTab.entries.forEach { tab ->
                        CapsuleBarItem(
                            icon = tab.icon,
                            label = tab.bottomBarLabel,
                            selected = tab == activeTab,
                            onClick = { switchTab(tab) },
                            slideFrom = barSlideDirection,
                        )
                    }
                    // 与停靠档同一个第 4 项：设置是动作，永不选中
                    CapsuleBarItem(
                        icon = Icons.Default.Settings,
                        label = "设置",
                        selected = false,
                        onClick = onOpenSettings,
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
            bottomOffset = if (selecting || floatingBar) BottomBarHeight + 24.dp else 24.dp,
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
private val FloatingBarReserve = BottomBarHeight + 32.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeTopBar(
    title: String,
    actions: @Composable RowScope.() -> Unit,
) {
    TopAppBar(
        // 必须 `maxLines = 1`：200% 字阶下两字标题会折成两行，把整条顶栏撑高到 ~150dp
        // （离线出图实测，见 `HomeRenderTest.homeListFont200Narrow`），动作图标也被挤到中间。
        title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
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
) {
    NavigationBar {
        HomeTab.entries.forEach { tab ->
            NavigationBarItem(
                selected = tab == activeTab,
                onClick = { onTabChange(tab) },
                icon = { Icon(tab.icon, null) },
                label = { Text(tab.bottomBarLabel, maxLines = 1) },
            )
        }
        // 第 4 项是**动作**不是目的地：点它开顶层设置覆盖层。所以 `selected` 恒 false，
        // 也**不进 `HomeTab`**（设置是覆盖层不是页面，进了会让「进程被杀后恢复」多出一种非法态）。
        NavigationBarItem(
            selected = false,
            onClick = onOpenSettings,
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
) {
    val reducedMotion = rememberReducedMotion()
    val labelColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
        else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = if (reducedMotion) snap() else BarSelectedColorSpec,
        label = "barItemLabelColor",
    )
    val pillColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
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
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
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

/** 历史播放页的两个子列表（顶部胶囊组切换）。 */
private enum class HistorySection { VIDEOS, SESSIONS }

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
) {
    var section by rememberSaveable { mutableStateOf(HistorySection.VIDEOS) }
    val sectionStates = rememberSaveableStateHolder()
    // 两个列表的滚动状态提到这一层：段切换器要靠它判「正在滑动」从而收起
    val videoListState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
    val sessionListState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }

    // 向下滚（内容上移）→ 收起；向上滚或停下 → 展开。
    // 用 nestedScroll 的**方向**而不是 `isScrollInProgress`：后者分不出方向，收起后会一直贴着不动。
    var collapsed by remember { mutableStateOf(false) }
    val collapseOnScroll = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput) {
                    if (available.y < -1f) collapsed = true
                    else if (available.y > 1f) collapsed = false
                }
                return Offset.Zero
            }
        }
    }
    // 减动效一律 snap（项目禁令：不许用 EnterTransition.None，那会让过渡永不结束）
    val reducedMotion = rememberReducedMotion()
    val shift by animateDpAsState(
        targetValue = if (collapsed) -SectionSwitcherHeight else 0.dp,
        animationSpec = if (reducedMotion) snap() else CollapsingBarSpec,
        label = "historySectionSwitcherCollapse",
    )
    val layout = WorkspaceLayout.forWidth(LocalConfiguration.current.screenWidthDp)
    // 悬浮底栏的预留落在 contentPadding 上：内容能从底栏底下穿过，否则底栏只采样到页面背景
    val pagePadding = if (layout == WorkspaceLayout.MOBILE) {
        PaddingValues(start = 12.dp, top = 4.dp, end = 12.dp, bottom = 18.dp + bottomInset)
    } else {
        PaddingValues(start = 32.dp, top = 4.dp, end = 32.dp, bottom = 26.dp + bottomInset)
    }
    // 横屏内容限宽居中，消除右侧大片空缺（与视频库同一手法）
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.Center) {
        Column(
            Modifier.fillMaxHeight()
                .width((LocalConfiguration.current.screenWidthDp - 32).dp.coerceAtMost(640.dp)),
        ) {
            // 段切换器：**居中**、滑动时收起（用户要求）。玻璃**已撤** —— 它在录制层子树内部采样
            // 同一个 backdrop 会自采样（见 SectionSwitcher 的说明），改走普通 M3 表面
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(SectionSwitcherHeight)
                    .clipToBounds(),
                contentAlignment = Alignment.Center,
            ) {
                SectionSwitcher(
                    section = section,
                    onSectionChange = { section = it },
                    modifier = Modifier.offset(y = shift),
                )
            }
            sectionStates.SaveableStateProvider(section) {
                // nestedScroll 挂在**滚动容器的祖先**上：列表会把滚动分派上来，这里只读方向
                Column(Modifier.fillMaxSize().nestedScroll(collapseOnScroll)) {
                when (section) {
                    HistorySection.VIDEOS -> HistoryVideoList(
                        videos = recentVideos,
                        library = libraryVideos,
                        onOpen = onOpenRecentVideo,
                        onRemove = onRemoveRecentVideo,
                        listState = videoListState,
                        contentPadding = pagePadding,
                    )

                    HistorySection.SESSIONS -> SessionList(
                        sessions = sessions,
                        onRestoreRecentSession = onRestoreRecentSession,
                        onRequestSessionDelete = onRequestSessionDelete,
                        pendingSessionDeleteIds = pendingSessionDeleteIds,
                        onUndoSessionDelete = onUndoSessionDelete,
                        onRenameSession = onRenameSession,
                        listState = sessionListState,
                        contentPadding = pagePadding,
                    )
                }
                }
            }
        }
    }
}

/** 段切换器所占高度（胶囊本身 + 上下留白），也是收起时的位移距离。 */
private val SectionSwitcherHeight = 64.dp + 12.dp

/**
 * 历史页的段切换器：**居中**的胶囊（普通 M3 表面）。
 *
 * 为什么不直接复用 `SelectionDock`：那个是「已选视频」的载体（带 ✕ 与开始键），语义完全不同。
 * ⚠ **不要给它加玻璃**：本组件位于内容区 `.barGlassRecorder` 的**子树内部**，而玻璃两件套
 * 「采样源挂 `layerBackdrop`、玻璃件用 `drawBackdrop` 采样」**不能互为父子**（同层录制会自采样，
 * 见 `docs/rules-ui.md` 玻璃节）—— 真机走 AGSL 直接崩，Robolectric 不走所以门全绿。
 */
@Composable
private fun SectionSwitcher(
    section: HistorySection,
    onSectionChange: (HistorySection) -> Unit,
    modifier: Modifier = Modifier,
) {
    val content: @Composable RowScope.() -> Unit = {
        // 全应用统一的选择器：裸排胶囊、**内容宽而非均分整排**（均分像分段控件，很重）
        ChoicePillGroup(distribute = false, itemMinWidth = 88.dp) {
            ChoicePill(
                // 刻意不叫「视频」：底栏那个 tab 就叫「视频」，同屏两个同名控件会让人分不清点哪个
                label = "播放记录",
                selected = section == HistorySection.VIDEOS,
                onClick = { onSectionChange(HistorySection.VIDEOS) },
            )
            ChoicePill(
                label = "对比会话",
                selected = section == HistorySection.SESSIONS,
                onClick = { onSectionChange(HistorySection.SESSIONS) },
            )
        }
    }
    // ⚠ 这里**不能**用与底栏同一个 `backdrop` 做玻璃：本组件位于内容区的 `.barGlassRecorder`
    // 子树**内部**，而玻璃两件套「采样源挂 layerBackdrop、玻璃件用 drawBackdrop」**不能互为父子**
    // （同层录制会自采样，见 docs/rules-ui.md 玻璃节）—— 真机走 AGSL 直接崩（Robolectric 不走，所以门全绿）。
    // 段切换器是**内容层控件**，玻璃由底栏承载，它自己走普通 M3 表面。
    run {
        Surface(
            modifier = modifier.height(BottomBarHeight),
            shape = RoundedCornerShape(percent = 50),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 3.dp,
        ) {
            // ⚠ 不要 fillMaxSize：那会把胶囊撑满整宽、内容贴左，外层的 Center 就白设了
            // （真机要求居中；门 `theHistorySectionSwitcherIsCentered` 量几何盯着这一点）
            Row(
                Modifier.padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                content = content,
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
                modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ProjectThumbnail(session)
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
                        "${session.activeVideoCount} 路 · ${session.markers.size} 个标记 · ${SessionPresentation.lastOpenedAt(session.updatedAtMs)}",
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
private fun ProjectThumbnail(session: ComparisonSession) {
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
        Modifier.size(thumbnailSize.first, thumbnailSize.second).clip(MaterialTheme.shapes.medium).background(Brush.linearGradient(colors)),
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
