package com.paneplay.feature.home

import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.SdStorage
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.paneplay.diagnostics.RuntimeLog
import com.paneplay.media.library.LibraryFolder
import com.paneplay.media.library.LibraryFolderPath
import com.paneplay.media.library.LibraryThumbnailCache
import com.paneplay.media.library.LibraryVideo
import com.paneplay.media.library.VideoLibraryQuery
import com.paneplay.media.library.VideoSort
import com.paneplay.media.library.loadLibraryFrameRate
import com.paneplay.media.library.loadLibraryThumbnail
import com.paneplay.navigation.PredictiveBackMotion
import com.paneplay.ui.AppDropdownMenu
import com.paneplay.ui.format.DisplayFormat
import com.paneplay.ui.gesture.blockPointerFallThrough
import com.paneplay.ui.theme.DrillScrimMaxAlpha
import com.paneplay.ui.theme.ListRowSubtitleFileTextStyle
import com.paneplay.ui.theme.ListRowSubtitleTechTextStyle
import com.paneplay.ui.theme.ListRowSubtitleTextStyle
import com.paneplay.ui.theme.ListRowTitleTextStyle
import com.paneplay.ui.theme.NewChipAutoHideMs
import com.paneplay.ui.theme.NewRowFlashHoldProgress
import com.paneplay.ui.theme.NewRowHighlightTimeoutMs
import com.paneplay.ui.theme.PanePlaySwitch
import com.paneplay.ui.theme.newRowFlash
import com.paneplay.ui.theme.rememberContentSwitchSpec
import com.paneplay.ui.theme.rememberReducedMotion
import com.paneplay.ui.theme.rememberSkeletonHandoffFadeSpec
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/**
 * 视频库顶栏动作（列表/网格、平铺/文件夹、排序、溢出菜单）。
 *
 * 抽成独立 composable 而不是塞在 `HomeScreen` 里：`HomeScreen` 是**外壳**（tab + 底栏 +
 * 顶栏槽位），视频库的动作属于视频库这一页；外壳只负责「哪个 tab 用哪套动作」。
 *
 * 溢出菜单里放三样低频项：导入…（SAF 多选，保留的兼容入口）、刷新、**隐藏文件/目录**开关。
 * 「隐藏文件/目录」不做成设置页一行：它是**看这一页时才会想起来调**的开关（与排序同级），
 * 放设置页要退出首页才能改。
 */
@Composable
internal fun LibraryTopBarActions(
    state: LibraryUiState,
    callbacks: LibraryCallbacks,
    onSearch: () -> Unit,
) {
    var overflowOpen by remember { mutableStateOf(false) }
    var displaySheetOpen by remember { mutableStateOf(false) }

    // 搜索放**最左**：它是这一页最高频的动作，排在一排切换键前面才不用先数图标找它。
    IconButton(onClick = onSearch) {
        Icon(Icons.Default.Search, "搜索视频", tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }

    // 「显示方式」一个入口收掉原来的三枚（视图切换 / 内容模式切换 / 排序菜单）。
    // 图标**联动当前实际布局**（用户要求）：列表 ↔ 网格；树形目录实际就是列表，所以显示列表图标。
    IconButton(onClick = { displaySheetOpen = true }) {
        Icon(
            when (resolvedViewMode(state.contentMode, state.viewMode)) {
                LibraryViewMode.LIST -> Icons.AutoMirrored.Filled.ViewList
                LibraryViewMode.GRID -> Icons.Default.GridView
            },
            "显示方式",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    if (displaySheetOpen) {
        DisplayModeSheet(
            state = state,
            callbacks = callbacks,
            onDismiss = { displaySheetOpen = false },
        )
    }
    Box {
        IconButton(onClick = { overflowOpen = true }) {
            Icon(Icons.Default.MoreVert, "更多", tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        AppDropdownMenu(expanded = overflowOpen, onDismissRequest = { overflowOpen = false }) {
            DropdownMenuItem(
                text = { Text("导入视频…") },
                onClick = { overflowOpen = false; callbacks.onImport() },
            )
            // 两个开关**彼此独立**（2026-10-07 拆开）：合成一条时用户没法表达
            // 「只忽略 .nomedia、但仍隐藏点目录」这一档。
            // Switch 走 trailingIcon 的 M3 标准写法：onCheckedChange = null 让整行统一处理点击，
            // 否则开关本体与行会各接一份回调，点边缘与点开关行为不一致。
            //
            // 2026-11-17 用户反转语义：**默认显示**隐藏项，开关打开表示「隐藏」。
            // 数据层的 `indexHidden` 仍保持正向含义（是否**包含**隐藏项），只在显示这一侧取反：
            // `checked = !state.indexHidden`；点击一律翻转 `indexHidden`（两个方向都是翻转）。
            DropdownMenuItem(
                text = { Text("隐藏文件/目录") },
                onClick = { callbacks.onIndexHiddenChange(!state.indexHidden) },
                trailingIcon = {
                    PanePlaySwitch(checked = !state.indexHidden, onCheckedChange = null)
                },
            )
            DropdownMenuItem(
                text = { Text("忽略 .nomedia 目录") },
                onClick = { callbacks.onIgnoreNoMediaChange(!state.ignoreNoMedia) },
                trailingIcon = {
                    PanePlaySwitch(checked = state.ignoreNoMedia, onCheckedChange = null)
                },
            )
            // 「所有文件访问」入口已迁到设置 → 媒体库组（LibrarySection 的末条），此处不再重复放。
        }
    }
}

/**
 * 视频库页内容：权限态 → 空态 → 排序/分组后的列表。
 *
 * 文件夹下钻态（[openedFolderPath]）存在本页而不是宿主：它是一次浏览的**临时位置**，
 * 退出首页再进来应当回到顶层（不做持久化），且与 `contentMode` 一起失效。
 */
@Composable
internal fun VideoLibraryTab(
    state: LibraryUiState,
    callbacks: LibraryCallbacks,
    /** 搜索关键词（宿主持有，空串 = 不过滤）。 */
    searchQuery: String,
    /** 搜索态（搜索框是否开着）。系统返回的优先级要用：搜索优先于「退出文件夹下钻」。 */
    searchActive: Boolean,
    /**
     * 是否启用预测返回（设置项）。关掉时文件夹下钻退回普通 `BackHandler` ——
     * 两者**互斥**，同时挂着会让同一发返回被处理两次。
     */
    predictiveBackEnabled: Boolean,
    /** 已选中的行 URI（宿主持有）。**非空即选择态** —— 不另设一个布尔量，两处会不同步。 */
    selectedUris: Set<String>,
    onToggleSelect: (LibraryVideo) -> Unit,
    /** 上一支播放的视频 URI（宿主从最近播放记录里取好传进来）；标记的那条片名用主题强调色。 */
    lastPlayedUri: String? = null,
    modifier: Modifier = Modifier,
    /**
     * 悬浮底栏（胶囊底栏 / 选择栏）遮住的高度，由宿主按档位算好传进来。
     *
     * 只能落到**滚动容器的 contentPadding** 上，不能加在容器外层：加在外层等于把滚动区在半空截断，
     * 底栏下方只剩页面背景可采样，玻璃看起来就是一块不透明浅色板（真机报障「透不出下层内容」）。
     */
    bottomInset: Dp = 0.dp,
    /**
     * 首页当前是否是**前台目的地**。
     *
     * 为什么必须绑它：官方文档（《Navigation and the back stack》+ 预测返回）要求
     * **返回处理器只在对应目的地处于前台时才激活**。不绑的话，从播放页回来的那一下
     * 会被当成一次「返回提交」，把 `openedFolderPath` 清成 null —— 这正是用户报的
     * 「子文件夹里播放完返回，退到顶级文件夹」（日志读数：清除时 mode 仍是 FOLDER）。
     */
    pageActive: Boolean = true,
    /**
     * 内容是否已滚离顶部（用真实滚动状态 canScrollBackward 实测），供宿主顶栏玻璃按实际位置显隐。
     *
     * 为什么单独上报：宿主里的像素累计只在**手指拖动**（NestedScroll onPreScroll）时更新，惯性甩动、
     * 程序化滚动（自动定位）都不经过它，累计值会与实际滚动位置脱节 —— 快速上滑后带子偶尔闪没。
     */
    onScrolledFromTop: (Boolean) -> Unit = {},
) {
    var openedFolderPath by rememberSaveable { mutableStateOf<String?>(null) }

    /**
     * 文件夹下钻的过渡进度：**1 = 文件夹内容完全就位、0 = 总览**。
     *
     * 与 `openedFolderPath` 分开是有意的：路径是「在哪一层」的事实，进度是「动画走到哪」的表现。
     * 混成一个量会让「返回键按下」与「动画跑完」两件事互相顶。
     */
    val folderProgress = remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    val folderFling = remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    val folderScope = rememberCoroutineScope()
    val folderJob = remember { androidx.compose.runtime.mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val reduceMotion = com.paneplay.ui.theme.rememberReducedMotion()

    /**
     * 跑一发进出补间。[target] 1 = 进文件夹、0 = 退回总览。
     *
     * 三条纪律（设置页二级页付过学费）：
     * ① **可被新手势打断**：先 cancel 掉在跑的那一发，否则「拖到一半松手」会被上一发补齐顶飞；
     * ② **落地复核**：补间跑 400ms+，期间用户可能已经点了别的目录（`openedFolderPath` 变了），
     *    无条件置 null 会把新开的那个关掉 —— 记住出发地再比一次；
     * ③ **减动效一律 `snap`**：不是 `duration = 0` 也不是不跑动画（前者会留下一帧中间态）。
     */
    fun animateFolder(target: Float) {
        folderJob.value?.cancel()
        val departure = openedFolderPath
        if (reduceMotion) {
            folderProgress.floatValue = target
            folderFling.floatValue = 0f
            if (target == 0f && openedFolderPath == departure) openedFolderPath = null
            return
        }
        folderJob.value = folderScope.launch {
            val start = folderProgress.floatValue
            val spec = androidx.compose.animation.core.tween<Float>(
                durationMillis = if (target > start) {
                    com.paneplay.navigation.PredictiveBackMotion.ENTER_DURATION_MS.toInt()
                } else {
                    com.paneplay.navigation.PredictiveBackMotion.CANCEL_DURATION_MS.toInt()
                },
                easing = androidx.compose.animation.core.LinearEasing,
            )
            // `Animatable` 而不是 `animateFloatAsState`：只有前者能被 cancel 掉、从而支持打断
            androidx.compose.animation.core.Animatable(start).animateTo(target, spec) {
                folderProgress.floatValue = value
            }
            if (target == 0f && openedFolderPath == departure) openedFolderPath = null
        }
    }

    // 滚动位置必须由**本页**持有，不能留在容器里：平铺总览与文件夹内容是同一层的两个分支，
    // 谁离开组合谁整棵销毁，而容器内部的 `rememberLazyListState` 是 `rememberSaveable` ——
    // 没人托管就随销毁一起被摘掉注册，回来即顶部（真机报障「从文件夹返回回到顶部」的成因）。
    val overviewListState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
    val overviewGridState = rememberSaveable(saver = LazyGridState.Saver) { LazyGridState() }
    val folderOverviewListState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
    val folderOverviewGridState = rememberSaveable(saver = LazyGridState.Saver) { LazyGridState() }
    // 打开视频前记下的滚动位置（竖屏）：从播放页返回时原样还原，避免「点开的那支跑到别处」
    // （竖横列数不同 + 状态栏 inset 64↔104 变，按 index 重锚会落到不同行）。
    var preOpenListIndex by rememberSaveable { mutableStateOf(-1) }
    var preOpenListOffset by rememberSaveable { mutableStateOf(0) }
    var preOpenGridIndex by rememberSaveable { mutableStateOf(-1) }
    var preOpenGridOffset by rememberSaveable { mutableStateOf(0) }
    val capturePreOpenScroll: () -> Unit = {
        preOpenListIndex = overviewListState.firstVisibleItemIndex
        preOpenListOffset = overviewListState.firstVisibleItemScrollOffset
        preOpenGridIndex = overviewGridState.firstVisibleItemIndex
        preOpenGridOffset = overviewGridState.firstVisibleItemScrollOffset
    }
    // 旋转（如从全屏播放返回）会让整窗按新宽度重排，像素级滚动偏移随之改变，列表看起来「跳位置」。
    // 数据没有重查，这里把首个可见项钉回索引顶部，返回时位置稳定（用户 2026-11-23）。
    val libraryOrientation = LocalConfiguration.current.orientation
    var lastLibraryOrientation by remember { mutableStateOf(libraryOrientation) }
    LaunchedEffect(libraryOrientation) {
        if (libraryOrientation != lastLibraryOrientation) {
            lastLibraryOrientation = libraryOrientation
            // 转屏只重排布局，不应重置滚动：**先**取转屏前首可见项（此刻布局还没按新宽度重排），
            // 等两帧让新布局落定后再按 index + 像素偏移锚回，否则 scrollToItem 会被同帧重排覆盖
            // （用户 2026-11-23 报横屏返回视频库位置仍变）。
            val listIndex = overviewListState.firstVisibleItemIndex
            val listOffset = overviewListState.firstVisibleItemScrollOffset
            val gridIndex = overviewGridState.firstVisibleItemIndex
            val gridOffset = overviewGridState.firstVisibleItemScrollOffset
            val folderListIndex = folderOverviewListState.firstVisibleItemIndex
            val folderListOffset = folderOverviewListState.firstVisibleItemScrollOffset
            val folderGridIndex = folderOverviewGridState.firstVisibleItemIndex
            val folderGridOffset = folderOverviewGridState.firstVisibleItemScrollOffset
            if (com.paneplay.BuildConfig.DEBUG) {
                com.paneplay.diagnostics.RuntimeLog.log(
                    "lib:anchor list=$listIndex/$listOffset grid=$gridIndex/$gridOffset " +
                        "folderList=$folderListIndex/$folderListOffset folderGrid=$folderGridIndex/$folderGridOffset",
                )
            }
            // 从播放页返回（转屏回竖屏）时，把「点开前」的滚动位置原样还原：
            // 竖横列数不同会让同一 index 落到不同行、状态栏 inset 还会 64↔104 变，必须按点开前的
            // 首可见项 index + 像素偏移回填，才能让「点开的那支」回到原来的位置（用户 2026-11-26）。
            if (libraryOrientation == android.content.res.Configuration.ORIENTATION_PORTRAIT &&
                preOpenGridIndex >= 0
            ) {
                androidx.compose.runtime.withFrameNanos {}
                androidx.compose.runtime.withFrameNanos {}
                runCatching { overviewGridState.scrollToItem(preOpenGridIndex, preOpenGridOffset) }
                runCatching { overviewListState.scrollToItem(preOpenListIndex, preOpenListOffset) }
            }
        }
    }

    // 把「内容是否已滚离顶部」上报宿主：四台滚动容器任一能向后滚即算滚离。
    // 用真实滚动状态而不是像素累计，惯性甩动/程序化滚动都能覆盖（修「快速上滑偶尔模糊消失」）。
    LaunchedEffect(overviewListState, overviewGridState, folderOverviewListState, folderOverviewGridState) {
        snapshotFlow {
            overviewListState.canScrollBackward ||
                overviewGridState.canScrollBackward ||
                folderOverviewListState.canScrollBackward ||
                folderOverviewGridState.canScrollBackward
        }.distinctUntilChanged().collect { onScrolledFromTop(it) }
    }
    // 文件夹**内容**按下钻路径分别托管（进 A 滚到中间 → 回总览 → 再进 A，位置还在）。
    // 托管器必须住在本页：放进 `FolderContent` 就是每次重建，等于没托管。
    val folderContentStates = rememberSaveableStateHolder()

    // 文件夹下钻态下系统返回 = **退回文件夹总览**，不是退出 App（真机报障：在文件夹里按返回直接回桌面）。
    // 判据抽在 `libraryBackAction`（纯函数，优先级表由门逐条判）：搜索态优先级高于它。
    // 出文件夹的**唯一出口**：只是把目标进度改到 0，真正清 `openedFolderPath` 由补间跑完时落地复核。
    val exitFolder: () -> Unit = {
        animateFolder(0f)
    }
    val canExitFolder = libraryBackAction(openedFolderPath, searchActive) == LibraryBackAction.EXIT_FOLDER

    // 预测返回与普通返回**互斥**（同一发返回被两处处理会退两层）
    PredictiveBackHandler(enabled = canExitFolder && predictiveBackEnabled && pageActive) { events ->
        folderJob.value?.cancel()
        val departure = openedFolderPath
        // 手势 progress 从 0→1 表示「正在离开」；我们的进度是 1→0，所以取**离开行程**再镜像回来，
        // 这样能直接复用 PredictiveBackMotion 那套续接/曲线数学，而不是另写一份相反的映射。
        val fromExit = com.paneplay.navigation.PredictiveBackMotion.interruptStart(
            1f - folderProgress.floatValue,
            folderFling.floatValue,
        )
        folderFling.floatValue = 0f
        folderProgress.floatValue = 1f - fromExit
        try {
            events.collect { info ->
                folderProgress.floatValue = 1f - com.paneplay.navigation.PredictiveBackMotion
                    .applyGestureProgress(fromExit, info.progress)
            }
            // 提交：跑完剩余行程再落地复核
            animateFolder(0f)
        } catch (e: kotlinx.coroutines.CancellationException) {
            // 手势取消 → 滑回内容就位那一态
            if (openedFolderPath == departure) animateFolder(1f)
        }
    }
    BackHandler(enabled = canExitFolder && !predictiveBackEnabled && pageActive) { exitFolder() }

    // 切回平铺（或在文件夹模式下刷新后该文件夹已不存在）时要退出下钻态：
    // 停在一个不存在的路径上会显示空列表，且顶部面包屑还写着那个文件夹名。
    // **只在用户自己切走浏览模式时清**（用户 2026-10 要求）。
    // 原先还按"这个目录不在列表里"清 —— 从播放页返回会触发一次库刷新，
    // 刷新期间列表可能为空、或暂时缺这个目录，于是下钻态被误清成总览
    // （真机报障：子文件夹里播放完返回，退到了文件夹首页）。刷新一律不动下钻态；
    // 目录真的没了就显示该目录的空态（面包屑还在，用户按返回即可）。
    LaunchedEffect(state.contentMode) {
        if (state.contentMode != LibraryContentMode.FOLDER) openedFolderPath = null
    }

    if (!state.permissionGranted) {
        LibraryNotice(
            icon = Icons.Default.Movie,
            title = "需要读取视频的权限",
            subtitle = "授权后这里会列出设备上的全部视频。PanePlay 只读视频本身，不联网、不上传。",
            actionLabel = "授予权限",
            onAction = callbacks.onRequestPermission,
            modifier = modifier,
        )
        return
    }

    // 树形目录的展开态。存成**换行分隔的串**再派生集合：`rememberSaveable` 只吃 Bundle 装得下的
    // 基本类型，`Set<String>` 得自己写 Saver；路径里不可能出现换行，用串最省事且不丢状态。
    var expandedTreeCsv by rememberSaveable { mutableStateOf("") }
    val expandedTreePaths = remember(expandedTreeCsv) {
        expandedTreeCsv.split('\n').filter { it.isNotEmpty() }.toSet()
    }

    // 骨架 → 内容的**交接淡入**标记：骨架期在下面那条早退之前置位，故这条 remember 在两种
    // 状态里都活着；内容首次组合时读一次即定格。用普通数组而不是 `mutableStateOf`：它只在
    // 组合里写一次、读一次，写成 State 会在骨架期白多触发一轮重组。
    val skeletonSeen = remember { booleanArrayOf(false) }

    // 第三态：**还没查完**（查询跨帧返回）。少了它，空表会被画成下面那句「还没有找到视频」——
    // 那句话等于告诉用户「设备上没有视频」，而真相是「还没查」。
    // 有缓存播种时这条不生效（`videos` 非空，直接走列表）；它兜的是**首次安装**那一档。
    if (state.loading && state.videos.isEmpty()) {
        skeletonSeen[0] = true
        LibrarySkeleton(viewMode = state.viewMode, bottomInset = bottomInset, modifier = modifier)
        return
    }

    if (state.videos.isEmpty()) {
        LibraryNotice(
            icon = Icons.Default.Movie,
            title = "还没有找到视频",
            subtitle = "设备媒体库里暂时没有视频。也可以直接从系统选择文件导入。",
            actionLabel = "导入视频…",
            onAction = callbacks.onImport,
            modifier = modifier,
        )
        return
    }

    // 目录白/黑名单在**最前面**过一遍：后面所有形态（平铺/文件夹/树形、总览条数、文件夹内容）
    // 都从这一份派生，过滤只写一处才不会出现「列表过滤了、文件夹格子里的条数没过滤」。
    // 放在 UI 层而不是宿主：`state.videos` 保持**全量**，勾选面板才拿得到被排除的目录
    // （拿过滤后的列表会让面板形成死角：排除掉的目录看不见、也就点不回来）。
    val base = remember(state.videos, state.scopeIncluded, state.scopeExcluded) {
        LibraryScope.filter(state.videos, state.scopeIncluded, state.scopeExcluded)
    }
    // 隐藏文件/目录开关走「显示层即时过滤」：查询恒含隐藏项，切开关只切这里、不再重查库（用户 2026-11-25）。
    val scoped = remember(base, state.indexHidden) {
        if (state.indexHidden) base else base.filter { !it.fromHiddenDir }
    }
    val sorted = remember(scoped, state.sort) { VideoLibraryQuery.sort(scoped, state.sort) }
    // 搜索排在**排序之后、分组之前**：先筛命中项再分组，文件夹模式下每个格子里的条数才与
    // 点进去看到的一致（先分组再筛会把「文件夹里有 20 个、命中 0 个」的格子也画出来，
    // 点进去是空的）。
    //
    // 匹配文件夹名**只在文件夹总览那一层**：平铺列表里看不到文件夹名，命中会显得无缘无故
    // （出图实测：搜「影」把 `Movies/电影/Interstellar…` 也搜了出来）；进了某个文件夹之后
    // 组内每一行都同属那个文件夹，再按文件夹名匹配等于不过滤。
    val matchFolderName = state.contentMode == LibraryContentMode.FOLDER && openedFolderPath == null
    val visible = remember(sorted, searchQuery, matchFolderName) {
        VideoLibraryQuery.search(sorted, searchQuery, matchFolderName = matchFolderName)
    }

    // 进了文件夹之后，过滤基准是「该文件夹的全部视频」而不是搜索结果：
    // 用户是**按文件夹名**搜进来的，文件名一个都不命中 → `visible` 为空 → 早退成
    // 「没有匹配的视频」，而我下面那段「文件夹内容不过滤」根本没机会执行（真机报障第 8 条复现的真因）。
    val scopedEmpty = if (openedFolderPath != null) {
        sorted.none { it.folderPath == openedFolderPath }
    } else {
        visible.isEmpty()
    }
    if (scopedEmpty) {
        // 「搜不到」与「库里没有」是两回事：前者给关键词提示，后者给导入入口。
        // 不在这里放按钮 —— 退出搜索的 ✕ 就在顶栏那条搜索栏上。
        LibraryNotice(
            icon = Icons.Default.Search,
            title = "没有匹配的视频",
            subtitle = "换个关键词试试：按文件名的子串匹配；文件夹列表里也会匹配文件夹名。",
            modifier = modifier,
        )
        return
    }

    val selecting = selectedUris.isNotEmpty()

    // 骨架 → 内容的**交接**：只在「刚离开骨架」那一拍把内容从 0 淡上来（160ms）。
    // 首帧就有缓存播种的那一档不播 —— 那正是用户报的「进 App 列表闪一下」，播它等于把问题换个地方。
    val fromSkeleton = remember { skeletonSeen[0] }
    val handoffAlpha = remember { Animatable(if (fromSkeleton) 0f else 1f) }
    val handoffFadeSpec = rememberSkeletonHandoffFadeSpec()
    LaunchedEffect(Unit) {
        if (fromSkeleton) handoffAlpha.animateTo(1f, handoffFadeSpec)
    }

    // 刷新带来的**新增行高亮**：只给真正新来的那几行上色（方案 D）。
    // 整层透明度这一版**不动** —— 用户两次报的「闪一下」就是整层被拉下去又拉回来，那条路已调到极限。
    //
    // 触发键是**待播集合本身**（`state.addedUris`），不是"版本号变化"：
    // 宿主只在真有新增时覆盖它、并且只有这里调了 `onNewRowsShown()` 才清空 ——
    // 于是"查询早于列表页第一次组合"这类时序不会再把信号吃掉（真机 2026-11-02 两次报障）。
    //
    // 高亮**不靠动画**（2026-11-02 第三次报障后改）：新增行**保持着色**，直到用户自己滚动列表。
    // 一次性闪光要求用户恰好在那一秒看屏幕 —— 真机上三次都被读成「有新增却看不见」。
    val addedUris = state.addedUris
    // 用户**自己**滚到哪：只受手势滚动影响。换数据时 LazyColumn 按 key 锚定会挪位置，
    // 那不是用户的选择；把它也记进来会让「本来就在顶部」这一档判错（15:53 录屏的现场）。
    var listAtTop by remember { mutableStateOf(true) }
    var gridAtTop by remember { mutableStateOf(true) }
    // 我们自己发起的定位滚动不是"用户滚动"：期间既不改上面两个标记，也不消费高亮。
    var autoScrolling by remember { mutableStateOf(false) }
    // 中段新增的「N 个新视频」胶囊专用：与行高亮（3 秒自动收起）解耦，独立保存待跳集合，
    // 用户不点就不会自己消失。只有新的 addedUris 到来时覆盖。
    var pendingNewUris by remember { mutableStateOf<Set<String>>(emptySet()) }
    // 点胶囊跳过去之后，新增行仍需**保持高亮**（用户 2026-11-19 报「点胶囊把高亮取消掉了」）。
    // 宿主在「按下」时就清掉 `state.addedUris`（触碰即消费的既有策略），胶囊点击本身也是一次按下；
    // 故另存一份「刚跳过去的那批 URI」，与 `state.addedUris` 并集参与行着色，用户再滚动/按下或 3 秒后清掉。
    var jumpedNewUris by remember { mutableStateOf<Set<String>>(emptySet()) }
    val newChipScope = rememberCoroutineScope()
    LaunchedEffect(addedUris) {
        if (addedUris.isNotEmpty()) {
            pendingNewUris = addedUris
            jumpedNewUris = emptySet()
        }
    }
    // 胶囊按时间自动收起（用户 2026-12-12）：一直挂着会挡住列表顶部，而用户往往已经看见了新增行。
    // 只有新的 addedUris 到来才重新计时（上面的 LaunchedEffect 会换 key 重启本效果）。
    LaunchedEffect(pendingNewUris) {
        if (pendingNewUris.isEmpty()) return@LaunchedEffect
        delay(NewChipAutoHideMs)
        pendingNewUris = emptySet()
    }
    val currentAddedUris = rememberUpdatedState(addedUris)
    LaunchedEffect(overviewListState, overviewGridState) {
        launch {
            snapshotFlow {
                Triple(
                    overviewListState.isScrollInProgress,
                    overviewListState.firstVisibleItemIndex,
                    overviewListState.firstVisibleItemScrollOffset,
                )
            }.collect { (scrolling, index, offset) ->
                if (!scrolling || autoScrolling) return@collect
                listAtTop = index == 0 && offset == 0
                if (jumpedNewUris.isNotEmpty()) jumpedNewUris = emptySet()
                if (currentAddedUris.value.isNotEmpty()) callbacks.onNewRowsShown()
            }
        }
        launch {
            snapshotFlow {
                Triple(
                    overviewGridState.isScrollInProgress,
                    overviewGridState.firstVisibleItemIndex,
                    overviewGridState.firstVisibleItemScrollOffset,
                )
            }.collect { (scrolling, index, offset) ->
                if (!scrolling || autoScrolling) return@collect
                gridAtTop = index == 0 && offset == 0
                if (jumpedNewUris.isNotEmpty()) jumpedNewUris = emptySet()
                if (currentAddedUris.value.isNotEmpty()) callbacks.onNewRowsShown()
            }
        }
    }
    LaunchedEffect(addedUris) {
        if (addedUris.isEmpty()) return@LaunchedEffect
        // 「新增」要落在**真正被画出来的那份列表**上：范围过滤与搜索都会改变下标，
        // 拿 `state.videos` 算出来的 index 去滚会滚到不相干的位置。
        // 文件夹总览画的是文件夹格子、文件夹内容由 `FolderContent` 自己托管滚动 —— 这两档不参与，
        // 也因此**不消费**这次新增：回到平铺列表时再亮一次。
        if (openedFolderPath != null || state.contentMode != LibraryContentMode.FLAT) return@LaunchedEffect
        val firstNew = visible.indexOfFirst { it.uri.toString() in addedUris }
        // 新增的那几个被范围过滤/搜索挡在外面：没有行可亮，亮一次也看不见 —— 同样不消费
        if (!shouldFlashNewRows(addedUris, firstNew)) return@LaunchedEffect
        RuntimeLog.log("lib:flash n=${addedUris.size} first=$firstNew")
        // 定位（用户 2026-11-02 三次界定）：**本来就在顶部 → 一定对齐到新增行**；停在中段 → 不抢位置。
        // "在不在顶部"必须用**用户手势**留下的记录（`listAtTop` / `gridAtTop`），
        // 不能现读 `layoutInfo`：本 effect 跑在新数据已经落位之后，那时按 key 锚定的结果是
        // 「新增行露半截、首项 offset 为负」，现读会判成"不在顶部、且在屏上、不用滚" —— 真机上就是
        // 「刷新后新行只露下半截，得手动划上去」（15:53 / 20:24 两次录屏同一个形态）。
        val gridShowing = state.viewMode == LibraryViewMode.GRID
        val wasAtTop = if (gridShowing) gridAtTop else listAtTop
        repeat(2) { withFrameNanos { } }
        // 自动滚动只在「用户本来就在顶部」时发生：此时新增行插在列表最前，对齐到它不打断浏览。
        // 停在中段时**不抢位置** —— 后台同步进来的新视频会把用户的列表猛地拽走（用户 2026-11-19 问）。
        // 中段新增改为顶部「N 个新视频」胶囊，点了才跳（见下方 pendingNewUris）。
        if (wasAtTop) {
            autoScrolling = true
            try {
                if (gridShowing) {
                    overviewGridState.animateScrollToItem(firstNew, scrollOffset = 0)
                } else {
                    overviewListState.animateScrollToItem(firstNew, scrollOffset = 0)
                }
            } finally {
                autoScrolling = false
            }
        }
    }

    // 着色的收起（用户 2026-11-03 拍板）：**有别的操作**（按下即算：点行、点顶栏、开始滑）或**满 3 秒**。
    // 之前只认「用户滚动」，于是打开后什么都不做就一直泛着底色，看着像选中态。
    LaunchedEffect(addedUris) {
        if (addedUris.isEmpty()) return@LaunchedEffect
        delay(NewRowHighlightTimeoutMs)
        if (currentAddedUris.value.isNotEmpty()) callbacks.onNewRowsShown()
    }
    val dismissHighlightOnPress = Modifier.pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                if (event.type == PointerEventType.Press) {
                    if (currentAddedUris.value.isNotEmpty()) callbacks.onNewRowsShown()
                    if (jumpedNewUris.isNotEmpty()) jumpedNewUris = emptySet()
                }
            }
        }
    }

    // 行着色用的「新增集合」：宿主信号（state.addedUris）＋ 胶囊跳转后保留的那批（jumpedNewUris）。
    val effectiveNewUris = if (jumpedNewUris.isEmpty()) addedUris else addedUris + jumpedNewUris

    // 下拉刷新（用户 2026-11-02 拍板：去掉 ⋮ 里的「刷新」，改成在顶部往下拉、松手才刷、反向退回则取消）。
    // `gestureRefresh` 区分「用户手势触发的刷新」与「进入页面/授权回来时的自动重查」：
    // 后者不该把下拉指示器点亮（那会看起来像列表在自己动）。
    var gestureRefresh by remember { mutableStateOf(false) }
    val pullState = rememberPullToRefreshState()
    LaunchedEffect(state.refreshing) {
        if (!state.refreshing) gestureRefresh = false
    }
    LibraryContentFrame(modifier) {
        PullToRefreshBox(
            isRefreshing = gestureRefresh && state.refreshing,
            onRefresh = {
                gestureRefresh = true
                callbacks.onRefresh()
            },
            modifier = Modifier.fillMaxSize(),
            state = pullState,
            // 下拉刷新指示器默认贴在整页最顶（屏幕顶），会被 64dp 玻璃顶栏盖住 → 「刷新动画看不见」。
            // 顶栏是覆盖层、不占布局高度，故把指示器整体下移一个顶栏高（含状态栏），落到带子下沿之下。
            // 用 `Indicator`（不是 `IndicatorBox`）：`IndicatorBox` 需要自备 content，静止时仍会画出
            // 一圈带投影的空容器（真机 2026-11-19 报「下拉刷新显示有问题」，列表中间悬着一个圆环）；
            // `Indicator` 才是 PullToRefreshBox 的默认指示器，静止时隐藏、下拉时随距离滑出。
            indicator = {
                PullToRefreshDefaults.Indicator(
                    state = pullState,
                    isRefreshing = gestureRefresh && state.refreshing,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = LocalTopBarInset.current),
                )
            },
        ) {
            // 顶部提示条改成**覆盖层**：列表占满整页、从它和玻璃顶栏底下穿过去 —— 提示条把列表
            // 顶下去时，列表的首行永远滚不到玻璃带下方，顶栏看起来像「模糊没生效」。
            // 首行改由 `contentPadding.top` 让开这一条带（覆盖层高度自己不改布局）。
            // 2026-11-17：隐藏项默认显示，「查到 N 个隐藏视频」那条读数已删（用户要求去掉）；
            // 顶部提示条只剩「部分授权」这一条，「所有文件访问」的出口移到顶栏溢出菜单。
            val hasTopBanner = state.partialAccess
            val density = LocalDensity.current
            // 提示条高度取实测值：文案会换行、字阶会放大，写死常量迟早对不上；
            // 提示条不在场时不必清零，`hasTopBanner` 为假就不参与计算。
            var bannerHeightPx by remember { mutableStateOf(0) }
            val contentTopInset = LocalTopBarInset.current +
                with(density) { if (hasTopBanner) bannerHeightPx.toDp() else 0.dp }
            // 诊断（用户 2026-11-23）：横屏播放返回后列表下移，静态判断不出是「顶部内边距变了」还是
            // 「列表滚动位置还原错位」。进入本页时把当前 inset 与首项索引/偏移打一条，真机抓
            // `adb logcat -s RuntimeLog` 里的 `lib:inset` 即可对比横竖屏两次进入的差值。
            val topInsetDp = LocalTopBarInset.current
            LaunchedEffect(topInsetDp) {
                if (com.paneplay.BuildConfig.DEBUG) {
                    RuntimeLog.log(
                        "lib:inset top=${topInsetDp.value} mode=${state.contentMode} " +
                            "first=${overviewListState.firstVisibleItemIndex} " +
                            "off=${overviewListState.firstVisibleItemScrollOffset}",
                    )
                }
            }
            Box(
                Modifier
                    .fillMaxSize()
                    .then(dismissHighlightOnPress)
                    // 交接淡入只改这一层的透明度：子级（LazyColumn 的滚动位置、行状态）不受影响。
                    // 刷新后的反馈走**行级高亮**（`newRowFlash`），不再动这一层 —— 整层淡就是用户报的「闪」。
                    .graphicsLayer { alpha = handoffAlpha.value },
            ) {
                Crossfade(
                    targetState = state.contentMode,
                    animationSpec = rememberContentSwitchSpec(),
                    label = "libraryContentMode",
                ) { contentMode ->
                    when (contentMode) {
                        LibraryContentMode.FLAT -> VideoGridOrList(
                            videos = visible,
                            viewMode = state.viewMode,
                            selecting = selecting,
                            selectedUris = selectedUris,
                            fields = state.displayFields,
                            subtitleStyle = state.subtitleStyle,
                            recentPositions = state.recentPositions,
                            onOpenVideo = { video -> capturePreOpenScroll(); callbacks.onOpenVideo(video, visible) },
                            onToggleSelect = onToggleSelect,
                            listState = overviewListState,
                            gridState = overviewGridState,
                            bottomInset = bottomInset,
                            topInset = contentTopInset,
                            modifier = Modifier.fillMaxSize(),
                            lastPlayedUri = lastPlayedUri,
                            newUris = effectiveNewUris,
                            newRowFlashAlpha = { NewRowFlashHoldProgress },
                        )

                        LibraryContentMode.FOLDER -> {
                            val opened = openedFolderPath
                            // 两层**同时在场**：总览在底、文件夹内容叠在上面按 `folderProgress` 位移。
                            // 写成 if/else 互斥的话，退场那一发里被清掉的那层立刻消失 —— 观感是「内容先没了、
                            // 总览才回来」（设置页二级页「首页层必须无条件渲染」是同一个坑）。
                            // 位移用 `graphicsLayer` 里的 `size.width`（图层自身宽度），不另存 paneSize：
                            // 存副本会在漏报/晚报时算成 0，这是本项目已经踩过一次的坑。
                            Box(Modifier.fillMaxSize()) {
                                // 推入式（2026-10 用户反馈"不丝滑"后改）：**旧层不动**，只按进度压一层暗化。
                                // 旧做法是旧层也按视差位移 —— 两层都在动会让眼睛找不到"谁在动"，读起来像抖。
                                Box(Modifier.fillMaxSize()) {
                                    FolderOverview(
                                        videos = visible,
                                        lastPlayedUri = lastPlayedUri,
                                        // 文件夹总览跟着**文件夹布局**走（与视频那套是两个键）
                                        viewMode = state.folderViewMode,
                                        onOpenFolder = { path ->
                                            openedFolderPath = path
                                            animateFolder(1f)
                                        },
                                        listState = folderOverviewListState,
                                        gridState = folderOverviewGridState,
                                        bottomInset = bottomInset,
                                        topInset = contentTopInset,
                                        sort = state.sort,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                    // 暗化：新层压上来时旧层变暗，层次就出来了（旧层自己不动）
                                    Box(
                                        Modifier
                                            .fillMaxSize()
                                            .background(
                                                Color.Black.copy(
                                                    alpha = DrillScrimMaxAlpha * folderProgress.floatValue,
                                                ),
                                            ),
                                    )
                                }
                                if (opened != null) {
                                    Box(
                                        Modifier
                                            .fillMaxSize()
                                            // 上层在场时把它变成**指针命中点**：两层同时在场，
                                            // 上层空白处（标题行右侧、列表下方）否则会把点击穿给下层总览，
                                            // 命中那个坐标上恰好存在的文件夹行 —— 真机图一→图二就是这么来的。
                                            .blockPointerFallThrough()
                                            // **不透明底**：内容层必须盖住底下的总览。
                                            // 少了它，两层同时在场时总览的文字会**透过来**
                                            // （真机图三：文件夹名与视频名叠在一起，像列表错乱）。
                                            // 两层同时在场是刻意的（退场那一发里被清掉的那层不能立刻消失），
                                            // 所以覆盖必须靠这一层的底，而不是靠"只画一层"。
                                            .background(MaterialTheme.colorScheme.background)
                                            // 参考实现（only_player）的页面切换是**标准过渡**（淡），
                                            // 不做整屏位移/视差 —— 位移只在预测返回的手势里按进度体现。
                                            .graphicsLayer {
                                                alpha = folderProgress.floatValue
                                            },
                                    ) {
                                        FolderContent(
                                            stateHolder = folderContentStates,
                                            folderPath = opened,
                                            state = state,
                                            sorted = sorted,
                                            selecting = selecting,
                                            selectedUris = selectedUris,
                                            callbacks = callbacks,
                                            onToggleSelect = onToggleSelect,
                                            onBack = exitFolder,
                                            modifier = Modifier.fillMaxSize(),
                                            bottomInset = bottomInset,
                                            lastPlayedUri = lastPlayedUri,
                                            newUris = effectiveNewUris,
                                            newRowFlashAlpha = { NewRowFlashHoldProgress },
                                        )
                                    }
                                }
                            }
                        }

                        LibraryContentMode.FOLDER_TREE -> {
                            val tree = remember(visible) { LibraryFolderTree.build(visible) }
                            val rows = remember(tree, expandedTreePaths) {
                                LibraryFolderTree.visibleRows(tree, expandedTreePaths)
                            }
                            // 树形里「眼前这一批」＝展开后依次排出的视频行（文件夹行不参与）：
                            // 点开一支，上一支/下一支就是它上下的邻居，而不是最近看过的另一支。
                            val treeOpenableVideos = remember(rows) {
                                rows.mapNotNull { (it as? TreeRow.Video)?.video }
                            }
                            // 最近一次点的是折叠还是展开：折叠会把整棵子树从 `rows` 里删掉，
                            // 那一帧不能挂逐行位移动画（会和下面的锚点定位互相拉扯）。
                            var collapsingFrame by remember { mutableStateOf(false) }
                            FolderTreeList(
                                rows = rows,
                                listState = overviewListState,
                                selecting = selecting,
                                selectedUris = selectedUris,
                                fields = state.displayFields,
                                subtitleStyle = state.subtitleStyle,
                                onToggleFolder = { path ->
                                    // 折叠时把子孙的展开态一并丢掉：留着的话再次展开父目录，
                                    // 深处的子目录会「自己又开着」，看起来像状态错乱。
                                    val collapsing = path in expandedTreePaths
                                    val next = if (collapsing) {
                                        expandedTreePaths.filterNot { it == path || it.startsWith("$path/") }.toSet()
                                    } else {
                                        expandedTreePaths + path
                                    }
                                    // 子树增删后 LazyColumn 只能按索引补偿 —— 视觉上整个列表上移。
                                    // 先按**新 rows**（纯函数，不改状态）取一个视口内的存活锚点，
                                    // 再改展开态，最后请求定位：`requestScrollToItem` 不挂起，
                                    // 与 rows 的更新落在同一帧、下一测量生效，不会先闪一帧旧位置。
                                    val nextRows = LibraryFolderTree.visibleRows(tree, next)
                                    // 先锚被点的目录行（位置完全不动）；它不在视口里时退回「锚顶部存活行」。
                                    val anchor = treeFolderAnchor(
                                        oldRows = rows,
                                        newRows = nextRows,
                                        folderPath = path,
                                        visibleOffsetOf = { oldIndex ->
                                            overviewListState.layoutInfo.visibleItemsInfo
                                                .firstOrNull { it.index == oldIndex }?.offset
                                        },
                                    ) ?: treeScrollAnchor(
                                        oldRows = rows,
                                        newRows = nextRows,
                                        visibleIndexes = overviewListState.layoutInfo.visibleItemsInfo.map { it.index },
                                        firstVisibleIndex = overviewListState.firstVisibleItemIndex,
                                        firstVisibleScrollOffset = overviewListState.firstVisibleItemScrollOffset,
                                    )
                                    collapsingFrame = collapsing
                                    expandedTreeCsv = next.sorted().joinToString("\n")
                                    anchor?.let { (index, offset) ->
                                        overviewListState.requestScrollToItem(index, offset)
                                    }
                                },
                                onOpenVideo = { video -> callbacks.onOpenVideo(video, treeOpenableVideos) },
                                onToggleSelect = onToggleSelect,
                                bottomInset = bottomInset,
                                topInset = contentTopInset,
                                collapsingFrame = collapsingFrame,
                                modifier = Modifier.fillMaxSize(),
                                newUris = effectiveNewUris,
                                newRowFlashAlpha = { NewRowFlashHoldProgress },
                            )
                        }
                    }
                }
                // 提示条叠在列表之上（同层 Box 的后一个子级画在上面）：自带不透明底 ——
                // 两条 Surface 自身的 `vertical = 6.dp` 是透明的，少了底，滚过的行会从那两道缝里透出来。
                // 覆盖层高度只喂给 `contentPadding.top`，不参与布局，列表才能滚到玻璃顶栏底下。
                if (hasTopBanner) {
                    Column(
                        Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .padding(top = LocalTopBarInset.current)
                            .background(MaterialTheme.colorScheme.background)
                            // 实测高度不含上面那层 top padding（onSizeChanged 在链内层），
                            // 故它加 `LocalTopBarInset` 正好是覆盖层占掉的整条带。
                            .onSizeChanged { bannerHeightPx = it.height },
                    ) {
                        if (state.partialAccess) {
                            PartialAccessBanner(onRequestFull = callbacks.onRequestPermission)
                        }
                    }
                }
                // 中段新增：只在「不在顶部 + 平铺模式 + 未下钻文件夹」时出现，点它才滚到新增行。
                // 后台同步进新视频不再抢滚动位置（用户 2026-11-19 定：只高亮 + 顶部胶囊，点了才跳）。
                val newChipAtTop = if (state.viewMode == LibraryViewMode.GRID) gridAtTop else listAtTop
                if (pendingNewUris.isNotEmpty() &&
                    !newChipAtTop &&
                    state.contentMode == LibraryContentMode.FLAT &&
                    openedFolderPath == null
                ) {
                    Surface(
                        onClick = {
                            val target = pendingNewUris
                            pendingNewUris = emptySet()
                            // 不再消费宿主高亮：改为本地保留这批 URI，跳过去后仍保持着色（用户 2026-11-19）。
                            jumpedNewUris = target
                            newChipScope.launch {
                                delay(NewRowHighlightTimeoutMs)
                                if (jumpedNewUris == target) jumpedNewUris = emptySet()
                            }
                            val firstNew = visible.indexOfFirst { it.uri.toString() in target }
                            if (firstNew >= 0) {
                                val gridShowing = state.viewMode == LibraryViewMode.GRID
                                newChipScope.launch {
                                    autoScrolling = true
                                    try {
                                        if (gridShowing) {
                                            overviewGridState.animateScrollToItem(firstNew, scrollOffset = 0)
                                        } else {
                                            overviewListState.animateScrollToItem(firstNew, scrollOffset = 0)
                                        }
                                    } finally {
                                        autoScrolling = false
                                    }
                                }
                            }
                        },
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = LocalTopBarInset.current + 12.dp),
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        tonalElevation = 3.dp,
                    ) {
                        Text(
                            text = "${pendingNewUris.size} 个新视频 · 点此查看",
                            style = ListRowTitleTextStyle,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }
                }
            }
        }
    }
}

/**
 * 列表/网格的**横屏限宽**容器：与旧首页同一条口径（定宽 `min(屏宽 - 32dp, 640dp)`、水平居中）。
 *
 * 只在 ≥600dp 生效：手机上不限宽本来就没问题，硬限宽反而会把 12dp 的内容内边距顶成 28dp。
 * 判据来自离线出图 —— 不限宽时横屏右侧空出一大片（缩略图是固定尺寸、文件名又短）。
 *
 * 未授权/空态两个提示**不进这个容器**：它们自己就是居中的，套一层限宽只会多一层无效果的盒子。
 */
@Composable
internal fun LibraryContentFrame(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val widthDp = LocalConfiguration.current.screenWidthDp
    // 两档**必须同构**（都是「居中 Box 里再套一个定宽 Box」）。原先手机档是裸 Box、大屏档是 Row{Box}：
    // 横屏播放把宽度推过 600dp 时整棵内容子树换父容器 → 列表的 LazyListState 被丢弃 →
    // 返回竖屏后列表回到顶部（真机报障「横屏播放返回不要回到顶部」）。
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .fillMaxHeight()
                .width(if (widthDp < 600) widthDp.dp else (widthDp - 32).dp.coerceAtMost(640.dp)),
            content = content,
        )
    }
}

/** 列表与网格的唯一分流点。两档的 `contentPadding` 与间距一致，切换时行位不跳。 */
@Composable
private fun VideoGridOrList(
    videos: List<LibraryVideo>,
    viewMode: LibraryViewMode,
    selecting: Boolean,
    selectedUris: Set<String>,
    /** 行内显示项。 */
    fields: Set<LibraryDisplayField>,
    /** 副标题排版（临时 A/B，见 [LibrarySubtitleStyle]）。 */
    subtitleStyle: LibrarySubtitleStyle,
    /** URI → 最近播放位置（宿主从最近播放记录里取好传进来；查不到 = 没看过）。 */
    recentPositions: Map<String, Long>,
    onOpenVideo: (LibraryVideo) -> Unit,
    onToggleSelect: (LibraryVideo) -> Unit,
    /**
     * 滚动位置由**调用方**持有。为什么不能留在这里：总览与文件夹内容是同一层的两个分支，
     * 分支一走整棵销毁，而 `rememberLazyListState` 内部是 `rememberSaveable` —— 没人托管时它的
     * 注册随销毁一起被摘掉，回来就是顶部（真机报障「从文件夹返回回到顶部」的成因）。
     */
    listState: LazyListState,
    gridState: LazyGridState,
    modifier: Modifier = Modifier,
    bottomInset: Dp = 0.dp,
    /** 见 [libraryContentPadding]：调用方有顶部固定块时传 `0.dp`。 */
    topInset: Dp = LocalTopBarInset.current,
    lastPlayedUri: String?,
    /** 本次重查里**新增**的视频 URI：行级高亮只标这些（空集 = 一个都不标）。 */
    newUris: Set<String>,
    /** 新增行高亮的进度（1 → 0）。在**绘制期**读，600ms 里不触发任何重组。 */
    newRowFlashAlpha: () -> Float,
) {
    // 「点一下干什么」的判定**只有一份实现**（`libraryRowClick`），列表/网格与树形共用：
    // 曾经树形自己写了一份、漏了选择态判断，真机表现是「已选中一个，再点第二个就直接播了」（32）。
    val rowClick: (LibraryVideo) -> Unit = { video ->
        libraryRowClick(selecting, video, onOpenVideo, onToggleSelect)
    }
    // 增删行时让**新增那一行**自己淡入、其余行滑开让位（用户 2026-10-18 要求：刷新后新增的视频
    // 不该"硬插入"）。与树形同一口径（`FolderTreeList`）：减动效时不挂 —— 常驻的位移动画会让
    // 首帧测量与增删都多跑一段。
    // `Modifier.animateItem()` 是 `LazyItemScope` 的成员扩展，**只能在 item lambda 里取**；
    // 在列表外面先算好会编译不过（Unresolved reference）。
    val reducedMotion = rememberReducedMotion()
    when (viewMode) {
        LibraryViewMode.LIST -> LazyColumn(
            state = listState,
            modifier = modifier.fillMaxSize(),
            contentPadding = libraryContentPadding(bottomInset, topInset),
        ) {
            // 用 count 版 items（成员函数）而不是 `lazy.items(list)` 扩展：
            // 同一文件里 list 与 grid 的 `items` 扩展同名，各导一次会读成歧义。
            items(videos.size, key = { videos[it].uri.toString() }) { index ->
                val video = videos[index]
                Box(if (reducedMotion) Modifier else Modifier.animateItem()) {
                    LibraryVideoRow(
                        video = video,
                        selected = video.uri.toString() in selectedUris,
                        fields = fields,
                        subtitleStyle = subtitleStyle,
                        progressMs = recentPositions[video.uri.toString()],
                        highlighted = video.uri.toString() == lastPlayedUri,
                        flash = if (video.uri.toString() in newUris) newRowFlashAlpha else null,
                        onClick = { rowClick(video) },
                        onLongClick = { onToggleSelect(video) },
                    )
                }
            }
        }

        LibraryViewMode.GRID -> LazyVerticalGrid(
            state = gridState,
            // 自适应而非固定列数：固定列数在窄屏会把每格挤到 80dp 以下，缩略图与文件名一起糊
            // （与 `ToolbarEditorDialog` 的网格同一取舍）。
            columns = GridCells.Adaptive(150.dp),
            modifier = modifier.fillMaxSize(),
            contentPadding = libraryContentPadding(bottomInset, topInset),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(videos.size, key = { videos[it].uri.toString() }) { index ->
                val video = videos[index]
                Box(if (reducedMotion) Modifier else Modifier.animateItem()) {
                    LibraryVideoTile(
                        video = video,
                        selected = video.uri.toString() in selectedUris,
                        highlighted = video.uri.toString() == lastPlayedUri,
                        fields = fields,
                        subtitleStyle = subtitleStyle,
                        progressMs = recentPositions[video.uri.toString()],
                        flash = if (video.uri.toString() in newUris) newRowFlashAlpha else null,
                        onClick = { rowClick(video) },
                        onLongClick = { onToggleSelect(video) },
                    )
                }
            }
        }
    }
}

/** 骨架画几行/几格：铺满一屏即可 —— 它不代表真实条数，多画无用。 */
private const val LibrarySkeletonCount = 8

/**
 * 「还没查完」的第三态：**骨架灰块**。形状跟着当前视图走（列表出灰条、网格出灰块），
 * 免得加载完从「一行行灰块」跳成网格。
 *
 * 为什么必须有这一态：列表初值是空表而查询跨帧返回，直接画空表就是先告诉用户
 * 「还没有找到视频」（＝设备上没有视频），内容再冒出来。参考实现靠缓存消掉这个窗口
 * （marlboro-advance/mpvEx 用上次结果播种、Kindness-Kismet/only_player 以 Room 为真源），
 * 本页兜的是**缓存没命中**——也就是首次安装——那一档。
 *
 * **刻意不做呼吸动画**：窗口只有几百毫秒，动起来反而抢注意力；运动实现也只在 `ui/theme/Motion.kt`。
 */
@Composable
private fun LibrarySkeleton(
    viewMode: LibraryViewMode,
    bottomInset: Dp = 0.dp,
    modifier: Modifier = Modifier,
) {
    val block = MaterialTheme.colorScheme.surfaceContainerHighest
    val blockShape = MaterialTheme.shapes.medium
    val barShape = MaterialTheme.shapes.small
    LibraryContentFrame(modifier) {
        when (viewMode) {
            LibraryViewMode.LIST -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                // 与真实列表同一份内边距：加载完内容不会整体位移
                contentPadding = libraryContentPadding(bottomInset),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(count = LibrarySkeletonCount) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier
                                .size(width = 64.dp, height = 40.dp)
                                .clip(blockShape)
                                .background(block),
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(Modifier.fillMaxWidth(0.7f).height(12.dp).clip(barShape).background(block))
                            Box(Modifier.fillMaxWidth(0.4f).height(10.dp).clip(barShape).background(block))
                        }
                    }
                }
            }

            LibraryViewMode.GRID -> LazyVerticalGrid(
                // 与真实网格同一套列规则与间距，否则加载完会重排
                columns = GridCells.Adaptive(150.dp),
                modifier = Modifier.fillMaxSize(),
                contentPadding = libraryContentPadding(bottomInset),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(count = LibrarySkeletonCount) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(blockShape).background(block))
                        Box(Modifier.fillMaxWidth(0.8f).height(12.dp).clip(barShape).background(block))
                    }
                }
            }
        }
    }
}

/**
 * 文件夹**内容**（下钻后那一层）。
 *
 * 为什么单独成函数：滚动位置要**按下钻路径托管** —— 状态留在 [VideoGridOrList] 里会跟分支一起
 * 销毁，回头再进同一个文件夹就回到顶部。托管器由 [VideoLibraryTab] 持有（它活在会离场的那一层
 * 之上），传进来而不是在这里 `remember`，否则每次重建都是空的。
 */
@Composable
private fun FolderContent(
    stateHolder: SaveableStateHolder,
    folderPath: String,
    state: LibraryUiState,
    sorted: List<LibraryVideo>,
    selecting: Boolean,
    selectedUris: Set<String>,
    callbacks: LibraryCallbacks,
    onToggleSelect: (LibraryVideo) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    bottomInset: Dp = 0.dp,
    lastPlayedUri: String?,
    /** 见 [VideoGridOrList]：新增行高亮整套参数由 [VideoLibraryTab] 一并透传。 */
    newUris: Set<String>,
    newRowFlashAlpha: () -> Float,
) {
    stateHolder.SaveableStateProvider(folderPath) {
        val listState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
        val gridState = rememberSaveable(saver = LazyGridState.Saver) { LazyGridState() }
        // 文件夹**内容**用未过滤的 `state.videos`：搜索是「找文件夹」那一层的事，进了文件夹就不该
        // 再拿关键词过滤它的内容 —— 否则「按文件夹名命中 → 点进去提示没有匹配的视频」自相矛盾
        // （真机报障第 8 条）。用已排序的 `sorted`：文件夹内容也要跟随用户选的排序。
        val folderVideos = sorted.filter { it.folderPath == folderPath }
        Column(modifier) {
            // 面包屑是**固定头部**：它自己让出页头高度，下面的列表不再让第二次
            FolderBreadcrumb(
                folderPath = folderPath,
                videoCount = folderVideos.size,
                onBack = onBack,
                modifier = Modifier.padding(top = LocalTopBarInset.current),
            )
            VideoGridOrList(
                videos = folderVideos,
                viewMode = state.folderViewMode,
                selecting = selecting,
                selectedUris = selectedUris,
                fields = state.displayFields,
                subtitleStyle = state.subtitleStyle,
                recentPositions = state.recentPositions,
                onOpenVideo = { video -> callbacks.onOpenVideo(video, folderVideos) },
                onToggleSelect = onToggleSelect,
                listState = listState,
                gridState = gridState,
                bottomInset = bottomInset,
                // 让位已由面包屑那条负责（两层都让就是多空一整条）
                topInset = 0.dp,
                modifier = Modifier.weight(1f),
                lastPlayedUri = lastPlayedUri,
                newUris = newUris,
                newRowFlashAlpha = newRowFlashAlpha,
            )
        }
    }
}

/** 文件夹总览：**跟随视图档**（网格档出文件夹格，列表档出文件夹行），否则切档看不到任何变化。 */
@Composable
private fun FolderOverview(
    videos: List<LibraryVideo>,
    viewMode: LibraryViewMode,
    /** 上一支播放的视频 URI：**装它的那个文件夹**名字也用主题强调色（用户要求，不只标那一行）。 */
    lastPlayedUri: String?,
    onOpenFolder: (String) -> Unit,
    /** 同 [VideoGridOrList]：滚动位置由调用方持有，否则从文件夹返回就是顶部。 */
    listState: LazyListState,
    gridState: LazyGridState,
    modifier: Modifier = Modifier,
    bottomInset: Dp = 0.dp,
    /**
     * 顶部让位量，见 [libraryContentPadding]。
     *
     * **三档口径一致**：列表、文件夹总览、树形都由调用方传同一个 `contentTopInset`
     * （玻璃顶栏让位 + 顶部覆盖式提示条高度）。故意不给默认值 —— 漏传就该编译失败，
     * 不许再静默拿 [LocalTopBarInset] 让第二遍（用户 2026-11-12 报的「大段空白」）。
     */
    topInset: Dp,
    /**
     * 文件夹的排序档。
     *
     * 必须与视频那套用**同一个** [VideoSort]（顶栏「显示方式」里只有一个排序入口），
     * 且必须进 `remember` 的 key：漏 key 时排序档变了不会重算，界面纹丝不动 ——
     * 这正是用户 2026-11-17 报的「文件夹模式的排序没效果」的一半成因（另一半是
     * [VideoLibraryQuery.groupByFolder] 里写死按名字排）。
     */
    sort: VideoSort,
) {
    val folders = remember(videos, sort) { VideoLibraryQuery.groupByFolder(videos, sort) }
    when (viewMode) {
        LibraryViewMode.LIST -> LazyColumn(
            state = listState,
            modifier = modifier.fillMaxSize(),
            contentPadding = libraryContentPadding(bottomInset, topInset = topInset),
        ) {
            items(folders.size, key = { folders[it].path }) { index ->
                val folder = folders[index]
                LibraryFolderRow(
                    folder = folder,
                    highlighted = lastPlayedUri != null &&
                        videos.any { video ->
                            video.uri.toString() == lastPlayedUri && video.folderPath == folder.path
                        },
                    onClick = { onOpenFolder(folder.path) },
                )
            }
        }

        LibraryViewMode.GRID -> LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Adaptive(150.dp),
            modifier = modifier.fillMaxSize(),
            contentPadding = libraryContentPadding(bottomInset, topInset = topInset),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(folders.size, key = { folders[it].path }) { index ->
                val folder = folders[index]
                LibraryFolderTile(folder = folder, onClick = { onOpenFolder(folder.path) })
            }
        }
    }
}

/** 文件夹下钻态的面包屑：返回键 + 文件夹名 + 条数。 */
@Composable
private fun FolderBreadcrumb(
    folderPath: String,
    videoCount: Int,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier
            .fillMaxWidth()
            // **整行可点 = 返回上一级**（用户 2026-10 要求）：只让 ← 响应的话，
            // 名字那一段（视觉上属于同一个按钮）点了没反应，还容易把点击漏给下层。
            .clickable(onClick = onBack)
            .padding(start = 4.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回文件夹列表", modifier = Modifier.padding(start = 12.dp, end = 4.dp))
        Text(
            LibraryFolderPath.nameOf(folderPath),
            style = ListRowTitleTextStyle,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            "$videoCount 个视频",
            style = ListRowSubtitleTextStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * 列表行（用户给的截图形态）：左缩略图 + 右上角时长角标，右侧名称 + 「体积 · 日期」。
 *
 * 整行可点即播放；行内不再放 ⋮ 菜单（截图里有，但这一版没有行级动作需要挂 —— 缺失的可点区域
 * 比放一个点开是空的菜单更糟）。
 *
 * 选中态**同时走图标与底色两条通道**（缩略图上的勾 + 行底 `primaryContainer`）：
 * 只用颜色表达状态是规则里明令禁止的（色觉差异下读不出「谁被选了」）。
 */
@Composable
@OptIn(ExperimentalFoundationApi::class)
internal fun LibraryVideoRow(
    video: LibraryVideo,
    selected: Boolean,
    fields: Set<LibraryDisplayField>,
    subtitleStyle: LibrarySubtitleStyle,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    /** 左侧缩进（树形目录按层级传；其它形态为 0）。 */
    indent: Dp = 0.dp,
    /** 最近播放位置（宿主从最近播放记录里取好传进来）；null = 没看过。 */
    progressMs: Long? = null,
    /** 是否是「上一支播放的」：片名用主题强调色（项目纪律：强调改颜色，不就地写字重）。 */
    highlighted: Boolean = false,
    /** 「刚刷进来的」高亮时钟（0 → 1，形状见 `newRowFlashAlpha`）；null = 不是新增、什么都不画。 */
    flash: (() -> Float)?,
) {
    val thumbnailSize = rememberThumbnailSize()
    // 帧率：系统索引里通常没有（`CAPTURE_FRAMERATE` 基本只有相机录像才有），只有用户打开
    // 「帧率」显示项时才**对可见行**懒读一次容器头，结果进进程级缓存（同一 URI 只付一次）。
    // 装置与缩略图同一套（`produceState` + IO + 缓存 + LazyColumn 只组合可见行）：
    // 列表页「不得逐项跑 MediaExtractor」的例外**只有这一项**，理由见 `LibraryVideo.frameRate`。
    val wantsFrameRate = LibraryDisplayField.FRAME_RATE in fields
    val context = LocalContext.current
    val frameRate by produceState(
        initialValue = video.frameRate,
        video.uri.toString(),
        wantsFrameRate,
    ) {
        if (value == null && wantsFrameRate) {
            value = loadLibraryFrameRate(context, video.uri, video.filePath)
        }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            // 圆角容器同时承载**选中底色与按下涟漪**：底色圆、涟漪也圆，不可能只圆一半（用户 2026-10-31 定 A 方案）
            .clip(MaterialTheme.shapes.medium)
            .background(
                if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                else androidx.compose.ui.graphics.Color.Transparent,
            )
            // 高亮画在**选中底色之上、内容之下**：两者同时出现时仍读得出"这是刚来的"
            .then(if (flash != null) Modifier.newRowFlash(MaterialTheme.colorScheme.primary, flash) else Modifier)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(start = indent, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (LibraryDisplayField.THUMBNAIL in fields) {
            LibraryVideoThumbnail(
                video = video,
                size = thumbnailSize,
                selected = selected,
                showDuration = LibraryDisplayField.DURATION in fields,
                progressMs = progressMs.takeIf { LibraryDisplayField.PROGRESS in fields },
            )
        }
        Column(Modifier.weight(1f)) {
            Text(
                libraryRowTitle(video, fields),
                style = ListRowTitleTextStyle,
                // 强调只用颜色（字重唯一真源在 Type.kt，不就地写字重）
                color = if (highlighted) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurface,
                // 列表标题最多两行（用户 2026-11-17 要求）：长片名不再一行就被省略号截掉。
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            LibraryRowSubtitle(
                video = video,
                fields = fields,
                style = subtitleStyle,
                frameRate = frameRate,
                resolution = rememberEffectiveResolution(video),
            )
        }
    }
}

/**
 * 行/格的副标题（两套排版共用一枚，见 [LibrarySubtitleStyle]）。
 *
 * - [LibrarySubtitleStyle.GROUPED]（方案 E）：固定两行 —— 第一行技术参数（分辨率 帧率，
 *   正常文字色）、第二行文件信息（大小 日期 路径，浅一档）。每行只占一行，行高不随项数变化。
 * - [LibrarySubtitleStyle.ICON]（方案 H）：一项一枚小图标 + 文字，靠图标分段、项多时自动换行。
 *
 * 两套都不再用 `·` 分隔（用户 2026-12-13：折行后点号像正文的续行）。
 * **字色不发灰**：第二行用 `onSurfaceVariant`（不是 `outline`）—— 后者在灰底白卡下看着像禁用态。
 */
private val GroupedTechFields = setOf(LibraryDisplayField.RESOLUTION, LibraryDisplayField.FRAME_RATE)
private val GroupedFileFields = setOf(LibraryDisplayField.SIZE, LibraryDisplayField.DATE, LibraryDisplayField.PATH)

@Composable
@OptIn(ExperimentalLayoutApi::class)
private fun LibraryRowSubtitle(
    video: LibraryVideo,
    fields: Set<LibraryDisplayField>,
    style: LibrarySubtitleStyle,
    frameRate: Float?,
    resolution: Pair<Int, Int>?,
) {
    val items = libraryRowSubtitleItems(video, fields, frameRate, resolution)
    if (items.isEmpty()) return
    when (style) {
        LibrarySubtitleStyle.GROUPED -> {
            val tech = items.filter { it.field in GroupedTechFields }.map { it.text }
            val file = items.filter { it.field in GroupedFileFields }.map { it.text }
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                if (tech.isNotEmpty()) {
                    Text(
                        tech.joinToString(" "),
                        style = ListRowSubtitleTechTextStyle,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (file.isNotEmpty()) {
                    Text(
                        file.joinToString(" "),
                        style = ListRowSubtitleFileTextStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        LibrarySubtitleStyle.ICON -> FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            items.forEach { item ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        displayFieldIcon(item.field),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(13.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        item.text,
                        style = ListRowSubtitleFileTextStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/** 图标档每一项的图标（无底色、无边框，只有图形本身）。 */
private fun displayFieldIcon(field: LibraryDisplayField): ImageVector = when (field) {
    LibraryDisplayField.SIZE -> Icons.Outlined.SdStorage
    LibraryDisplayField.DATE -> Icons.Outlined.CalendarToday
    LibraryDisplayField.FRAME_RATE -> Icons.Outlined.Speed
    LibraryDisplayField.RESOLUTION -> Icons.Outlined.AspectRatio
    LibraryDisplayField.PATH -> Icons.Outlined.FolderOpen
    else -> Icons.Outlined.Info
}

/** 网格格：缩略图 + 名称两行 + 副标题（同列表行口径；用户 2026-11-17 要求格子里也显示内容信息）。 */
@Composable
@OptIn(ExperimentalFoundationApi::class)
private fun LibraryVideoTile(
    video: LibraryVideo,
    selected: Boolean,
    /** 「最近播放」高亮：与列表行同一着色口径（primary 色标题）。 */
    highlighted: Boolean = false,
    fields: Set<LibraryDisplayField>,
    subtitleStyle: LibrarySubtitleStyle,
    progressMs: Long? = null,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    /** 「刚刷进来的」高亮时钟（0 → 1，形状见 `newRowFlashAlpha`）；null = 不是新增。 */
    flash: (() -> Float)?,
) {
    val thumbnailSize = rememberThumbnailSize()
    // 圆角 + 底色 + 涟漪只挂在**背景层**：`clip(shapes.medium)` 若套在整列上会把标题、副标题
    // 这些文字按圆角矩形切（末行/副标题贴底时被下方两角切掉，用户 2026-11-18 报「圆角应用到了
    // 标题、副标题」）。背景层铺满整格承载点击与涟漪，文字画在其上、不被裁切。
    Box(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .clip(MaterialTheme.shapes.medium)
                .then(if (flash != null) Modifier.newRowFlash(MaterialTheme.colorScheme.primary, flash) else Modifier)
                .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        )
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (LibraryDisplayField.THUMBNAIL in fields) {
                LibraryVideoThumbnail(
                    video = video,
                    size = thumbnailSize,
                    fillWidth = true,
                    selected = selected,
                    showDuration = LibraryDisplayField.DURATION in fields,
                    progressMs = progressMs.takeIf { LibraryDisplayField.PROGRESS in fields },
                )
            }
            Text(
                libraryRowTitle(video, fields),
                style = ListRowTitleTextStyle,
                color = if (highlighted) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            // 网格格补副标题（与列表行同一枚组件、同一份数据口径）。
            LibraryRowSubtitle(
                video = video,
                fields = fields,
                style = subtitleStyle,
                frameRate = null,
                resolution = rememberEffectiveResolution(video),
            )
        }
    }
}

@Composable
private fun LibraryFolderRow(folder: LibraryFolder, highlighted: Boolean = false, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .padding(vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(Icons.Default.Folder, null, tint = MaterialTheme.colorScheme.primary)
        Text(
            folder.name,
            style = ListRowTitleTextStyle,
            // 强调只用颜色（字重唯一真源在 Type.kt）
            color = if (highlighted) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            "${folder.videoCount} 个视频",
            style = ListRowSubtitleTextStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun LibraryFolderTile(folder: LibraryFolder, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(Icons.Default.Folder, null, tint = MaterialTheme.colorScheme.primary)
        Column(Modifier.weight(1f)) {
            Text(
                folder.name,
                style = ListRowTitleTextStyle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                "${folder.videoCount} 个视频",
                style = ListRowSubtitleTextStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * 缩略图 + 右上角时长角标。
 *
 * 缩略图链路见 [loadLibraryThumbnail]（系统媒体库 → 内嵌封面）；两档都取不到时画主题底 + 影片图标，
 * **不画渐变**：渐变在列表里每行颜色不同会看起来像加载失败的花屏。
 *
 * @param progressMs 最近播放位置。>0 时贴底画一条进度条；`null` 或 ≤0 表示没看过，不画。
 *   「播放进度」显示项控制的是**这条进度条**，它不再进副标题文字（2026-11-02 用户拍板）——
 *   网格格原本不画副标题，进度写成文字时在网格下等于失效。
 */
@Composable
internal fun LibraryVideoThumbnail(
    video: LibraryVideo,
    size: Pair<Dp, Dp>,
    fillWidth: Boolean = false,
    selected: Boolean = false,
    /** 角标时长。关掉「视频时长」显示项时为 false。 */
    showDuration: Boolean = true,
    progressMs: Long? = null,
) {
    val context = LocalContext.current
    val cacheKey = video.uri.toString()
    // 时长：MediaStore 没写这一列时补一次兜底读数（用户 2026-11-14 报「有两条录屏没有时长」）
    val durationMs = rememberEffectiveDurationMs(video)
    // 读不到就画占位，**不再给「重试」入口**（用户 2026-11-15 拍板）：出不出图是读取链路的事，
    // 现在那条链路自己会逐档降级（系统缩略图 → 内嵌封面 → 跨进程抓帧），让用户点一个图标去
    // 重跑一条已经跑到底的链路没有意义 —— 上一版那个刷新图标按了也确实没反应。
    val bitmap by produceState<android.graphics.Bitmap?>(
        initialValue = LibraryThumbnailCache.get(cacheKey),
        cacheKey,
    ) {
        // filePath 一定要传：文件系统那一路的行是 `file:` URI，系统 loadThumbnail 必然失败，
        // 内嵌封面那一档要靠它拿到可读路径（见 loadLibraryThumbnail 的 KDoc）。
        if (value == null) value = loadLibraryThumbnail(context, video.uri, video.filePath)
    }
    val shape = MaterialTheme.shapes.small
    Box(
        Modifier
            // 网格格里缩略图撑满格宽（比例由 aspectRatio 锁住，格宽变化时不会拉变形）；
            // 列表行里是固定尺寸，行高才稳定（每行的标题行数不同也不影响）。
            .then(
                if (fillWidth) {
                    Modifier.fillMaxWidth().aspectRatio(size.first / size.second)
                } else {
                    Modifier.size(width = size.first, height = size.second)
                },
            )
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center,
    ) {
        // `bitmap` 是 produceState 的值：同一帧内它可能从 null 变非空，`!!` 会在重组竞态下崩
        val frame = bitmap
        if (frame != null) {
            Image(
                bitmap = frame.asImageBitmap(),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        } else {
            // 左上这一角是「占位」的位置（时长角标在右下、进度条贴底）。
            // 占位只有一种外观（影片图标）：读不到图时它就是那颗图标，不再区分「加载中 / 读完了没图」——
            // 那个区分当初是靠一颗刷新图标表达的，而那颗图标按下去并没有用。
            Icon(
                Icons.Default.Movie,
                null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                // 占位图标贴**左上**：时长角标自 2026-11-07 起挪到右下（与播放列表同一口径），
                // 左下又要让给贴底的播放进度条，只剩左上这一角是空的。
                // 有真实缩略图时这个图标根本不画，故只影响占位态。
                modifier = Modifier.align(Alignment.TopStart).padding(start = 8.dp, top = 6.dp).size(20.dp),
            )
        }
        if (showDuration) {
            DisplayFormat.duration(durationMs)?.let { label ->
                Text(
                    label,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    modifier = Modifier
                        // 右下角、离底 6dp：底下压着 3dp 的播放进度条，贴底会让角标骑在条上
                        // （用户 2026-11-07「把视频库和播放列表的时长角标挪到右下角」）
                        .align(Alignment.BottomEnd)
                        .padding(end = 4.dp, bottom = 6.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.Black.copy(alpha = 0.55f))
                        .padding(horizontal = 4.dp, vertical = 1.dp),
                )
            }
        }
        // 播放进度条贴底：轨道铺满、进度按比例从左往右填。
        // 画在选中蒙版**之前**，蒙版盖住整格时进度条一并被盖住（选中态下读数不重要）。
        thumbnailProgressFraction(progressMs, durationMs)?.let { watched ->
            ThumbnailProgressBar(watched, Modifier.align(Alignment.BottomStart))
        }
        if (selected) {
            // 选中蒙版 + 勾：叠在时长角标**之后**（角标是读数，勾是状态，状态该盖住读数）。
            // 蒙版用 primary 而不是黑色：黑白区分不出「选中」与「看不了」，而且主题色换肤后仍成立。
            Box(
                Modifier.fillMaxSize().background(MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Default.Check,
                    contentDescription = "已选择 ${video.displayName}",
                    tint = Color.White,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
    }
}

/** 缩略图尺寸：大屏（≥600dp）给大一号，两档比例都锁 16:9 之外仍按截图取 3:2 附近的观感。 */
@Composable
internal fun rememberThumbnailSize(): Pair<androidx.compose.ui.unit.Dp, androidx.compose.ui.unit.Dp> =
    if (LocalConfiguration.current.screenWidthDp >= 600) 132.dp to 82.dp else 104.dp to 64.dp

/** 权限态与空态共用的提示版式：图标 + 标题 + 说明 + 一个主按钮。 */
@Composable
private fun LibraryNotice(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: () -> Unit = {},
) {
    Box(modifier.fillMaxSize().padding(horizontal = 24.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(40.dp))
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            // 按钮可选：搜索无结果时出口在顶栏那条搜索栏的 ✕ 上，页内再放一个按钮是重复入口。
            if (actionLabel != null) {
                Button(onClick = onAction, modifier = Modifier.padding(top = 6.dp)) { Text(actionLabel) }
            }
        }
    }
}

/**
 * 「部分授权」提示条（Android 14+ 用户只选了部分视频）。
 *
 * 为什么不是 [LibraryNotice] 那种整屏版式：列表**本来就有内容**（被选中的那些视频），
 * 盖一张整屏引导会把能看的视频全挡掉 —— 用户会以为「给了权限还是什么都没有」。
 * 出口仍然保留：一条可点的「改为全部可见」。
 */
@Composable
private fun PartialAccessBanner(
    onRequestFull: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        // 横向留白与列表内容同一条竖线（16dp）：提示条浮在列表上方，若自己另取一档，
        // 开关一开就会看到「提示条的字比列表的字缩进 8dp」。
        modifier = modifier.fillMaxWidth().padding(horizontal = LibraryContentHorizontalPadding, vertical = 6.dp),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Row(
            Modifier.padding(end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "只显示了你选择的视频",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            // 行内控件不随值出现/消失（规则），这里的出现条件是「整条提示条在不在」，与值无关
            TextButton(onClick = onRequestFull) { Text("改为全部") }
        }
    }
}

/**
 * 同一份内边距 + 悬浮底栏预留。
 *
 * 预留必须落在 [contentPadding] 上而不是容器外层 padding：外层的做法会把滚动区在半空截断，
 * 底栏底下只有页面背景，玻璃就是不透明浅色板；落在 contentPadding 上，内容能从底栏底下穿过，
 * 最后一项也仍能滚到它上方点得到。
 */
@Composable
internal fun libraryContentPadding(
    bottomInset: Dp,
    /**
     * 顶部让位量。有**顶部固定块**（授权横幅 / 隐藏目录读数）的页面传 `0.dp`：那块自己已经让过位，
     * 再让一次就是「页头下 64dp 空 + 横幅 + 列表再空 64dp」—— 用户 2026-11-12 报的「一大段间距」。
     */
    topInset: Dp = LocalTopBarInset.current,
): PaddingValues = PaddingValues(
    start = LibraryContentHorizontalPadding,
    // 顶栏是叠在内容之上的（玻璃条要有东西可采样），所以页头高度要从顶部内边距让出来。
    // 走 CompositionLocal 而不是逐层加形参：这条 padding 有 9 个调用点、散在 5 个内部
    // composable 里，逐层透传会多出十几个纯转手的形参（漏一个的表现是「那一页内容藏进页头」）。
    top = 8.dp + topInset,
    end = LibraryContentHorizontalPadding,
    bottom = 8.dp + bottomInset,
)

/**
 * 顶栏叠层的高度（内容顶部让位用）。默认 0 = 没有叠层（范围页、独立页自用）。
 *
 * 由 `HomeScreen` 在 tab 内容外提供；播放页不读它（那里的顶栏本来就是浮在视频上）。
 */
internal val LocalTopBarInset = androidx.compose.runtime.compositionLocalOf { 0.dp }

/**
 * 列表页的左右留白（四个列表页 + 范围页头部**共用同一条竖线**）。
 *
 * 用户 2026-10 定：统一 16dp（M3 的标准页面边距）。范围页头部的说明/状态/勾选框都压在
 * 这一条线上，改这里就等于四个页面一起改 —— 只改一处才不会出现「头部对齐了、行还差 4dp」。
 */

/**
 * 这次该不该给新增行亮一下（**纯函数**，便于机器判两态）。
 *
 * 判据只有两条：宿主还有**没被看见的**新增（`LibraryUiState.addedUris` 是待办信号，
 * 空重查不会清空它），且这些新增在**当前渲染列表**里能找到行（`firstNewIndex >= 0`）。
 *
 * 早先的判据是「版本号 != 上次看到的版本号」，而"上次看到的"用**当前版本号**初始化 ——
 * 冷启动时缓存先播种、查询后回来，查询若在列表页第一次组合之前落地，那次变化就被当成
 * "早就看过了"，一次都不亮（真机 2026-11-02 两次报障）。改成待办信号后这一类时序问题不再存在。
 *
 * @param addedUris 还没被看见的新增视频 URI（空 = 没有待播）。
 * @param firstNewIndex 第一条新增在渲染列表里的下标；-1 = 当前列表里没有（被范围/搜索挡掉了）。
 */
internal fun shouldFlashNewRows(addedUris: Set<String>, firstNewIndex: Int): Boolean =
    addedUris.isNotEmpty() && firstNewIndex >= 0

internal val LibraryContentHorizontalPadding = 16.dp
