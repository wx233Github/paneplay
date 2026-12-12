package com.paneplay.feature.home

import com.paneplay.media.library.LibraryVideo
import com.paneplay.media.library.VideoSort

/**
 * 视频库的视图态：**宿主（MainActivity）持有，[HomeScreen] 只渲染、不自持状态**。
 *
 * 为什么把「数据 + 4 个持久化设置 + 权限态」装进一个不可变值传：视频库的参数逐个当形参传，
 * `HomeScreen` 的签名会膨胀到二十多项（`CompareScreen` 已有这个教训）。宿主侧仍逐个持久化，
 * 只是过边界时打成一包。
 *
 * 默认值只服务构造方便（`LibraryUiState(permissionGranted = true, videos = list)` 这种写法），
 * 「缺省该显示什么」的真源是 [LibraryViewMode.DEFAULT]/[LibraryContentMode.DEFAULT]/[VideoSort.DEFAULT]。
 */
data class LibraryUiState(
    /** 是否能读到视频（**全量与部分授权都算 true**）。false 时列表位置显示授权引导，不用空列表反推权限态。 */
    val permissionGranted: Boolean = false,
    /**
     * 是否只拿到**部分**授权（Android 14+ 用户选了「选择照片和视频…」）。
     *
     * 此时列表照常显示（MediaStore 会返回被选中的那些），只是顶部多一条「改为全部可见」的出口 ——
     * 判成未授权会让用户以为坏了：明明给了权限却只看到授权引导。
     */
    val partialAccess: Boolean = false,
    /** 已取到的视频（宿主查询结果的原样；本页只做排序/搜索/分组的**展示层**加工）。 */
    val videos: List<LibraryVideo> = emptyList(),
    /**
     * 是否**正在查**（首帧还没拿到结果）。
     *
     * 为什么必须与「空表」分开：列表初值就是空表、查询跨帧返回，只看 `videos.isEmpty()`
     * 会把「还没查」画成「设备上没有视频」——真机观感就是「进 App 先闪一下空态」。
     * 界面据此显示骨架（见 `VideoLibraryTab` 的 `LibrarySkeleton`）。
     */
    val loading: Boolean = false,
    /**
     * 是否**正在重查**（手上已有列表时点「刷新」、或翻了「隐藏文件/目录」这类会重查的开关）。
     *
     * 与 [loading] 分工：[loading] 只表示「首帧还没拿到结果 → 画骨架」；本项表示「列表已经在屏上、
     * 正在后台重查」，界面据此在顶栏出一枚转圈。刷新入口在 ⋮ 菜单里，点完菜单就关了 ——
     * 反馈放在菜单里等于没有，故挂在顶栏常驻可见。首帧骨架期**不算**刷新（骨架本身就是反馈）。
     */
    val refreshing: Boolean = false,
    /**
     * 列表内容的**版本号**：每次重查**真的换了内容**才 +1。
     *
     * 界面拿它当「该给新增行亮一下了」的触发信号（与 [addedUris] 同一拍下发）。
     * 为什么不用「刷新结束」当信号：内容没变的重查也会亮；也不能用 [videos] 的实例身份 ——
     * 探测补帧率这类局部更新同样会换列表实例。
     */
    val contentRevision: Int = 0,
    /**
     * **还没被看见**的新增视频 URI（空 = 没有待播的新增）。
     *
     * 只服务「新增行亮一下」（方案 D）：整块内容的透明度**不再动**，反馈落在真正变了的那几行上。
     * 冷启动播种那份与首查结果的差集不算新增 —— 那时全屏都是「新的」，全亮一遍就是又闪一屏。
     *
     * 它是**待办信号**，不是"本次查询的差集"：宿主在**没有新增**的重查里**不清空**它，
     * 只有界面真的把这几行亮过（`LibraryCallbacks.onNewRowsShown`）才清。
     * 早先按"每次查询覆盖"下发时，一次紧接着的空重查就能在列表页第一次组合之前把它抹掉，
     * 冷启动于是永远不亮（真机 2026-11-02 报障，二次修复仍未解决）。
     */
    val addedUris: Set<String> = emptySet(),
    val viewMode: LibraryViewMode = LibraryViewMode.DEFAULT,
    /**
     * **文件夹**的布局，与 [viewMode]（视频的布局）各一个键。
     *
     * 参考实现的快捷设置里布局就是两套；合成一个键就没法表达「文件夹用列表、视频用网格」。
     */
    val folderViewMode: LibraryViewMode = LibraryViewMode.DEFAULT,
    val contentMode: LibraryContentMode = LibraryContentMode.DEFAULT,
    val sort: VideoSort = VideoSort.DEFAULT,
    /**
     * 行内显示哪几项（缺省见 [LibraryDisplayField.DEFAULT]：缩略图 + 时长 + 大小 + 日期，
     * 与重构前的行长相一致）。
     */
    val displayFields: Set<LibraryDisplayField> = LibraryDisplayField.DEFAULT,
    /** 副标题排版（临时 A/B 项，见 [LibrarySubtitleStyle]；真机定稿后删掉另一档）。 */
    val subtitleStyle: LibrarySubtitleStyle = LibrarySubtitleStyle.DEFAULT,
    /**
     * URI 字符串 → 最近播放位置（毫秒）。只为 [LibraryDisplayField.PROGRESS] 那一项服务。
     *
     * 由宿主从**最近播放记录**里取好（与历史页同一份数据），本页不自己查库 ——
     * 列表可能有几百行，逐行查一次存储会把滚动拖垮。
     */
    val recentPositions: Map<String, Long> = emptyMap(),
    /** 「显示范围」白名单（空 = 不限制）。过滤发生在宿主装配本值之前（见 [LibraryScope]）。 */
    val scopeIncluded: Set<String> = emptySet(),
    /** 「管理文件夹」黑名单（含子孙）。排除优先于白名单。 */
    val scopeExcluded: Set<String> = emptySet(),
    /**
     * 是否**包含**隐藏项（`.` 开头的目录与文件）。**缺省 true = 默认显示**
     * （2026-11-17 用户反转语义：界面开关叫「隐藏文件/目录」，打开 = 隐藏 = 这里为 false）。
     *
     * 界面上的 `Switch` 取反显示（`checked = !indexHidden`）；数据层保持正向含义，
     * 使查询与扫描不必在两处做反义推理。
     */
    val indexHidden: Boolean = true,
    /**
     * 「忽略 .nomedia 目录」开关（**缺省关 = 不忽略**，对齐 only_player 的
     * `shouldIgnoreNoMediaFiles = false`）。
     *
     * 与 [indexHidden] **彼此独立**：合成一条开关时用户没法「只忽略 .nomedia、但仍显示点目录」。
     */
    val ignoreNoMedia: Boolean = false,
    /**
     * 是否已授予「所有文件访问」（`MANAGE_EXTERNAL_STORAGE`）。
     *
     * 它是隐藏目录里的视频能不能出现的前提：没有它时 MediaStore 看不到那些行、文件系统扫描也
     * 没权限下钻。2026-11-17 起提示条已删，出口在顶栏溢出菜单（「授予「所有文件访问」…」）。
     */
    val allFilesAccess: Boolean = false,
)

/** 视频库顶栏动作的全部回调。装成一包的理由同 [LibraryUiState]（顶栏按钮多、逐个传更乱）。 */
data class LibraryCallbacks(
    val onViewModeChange: (LibraryViewMode) -> Unit,
    /** 文件夹那一套布局（与 [onViewModeChange] 各存各的键）。 */
    val onFolderViewModeChange: (LibraryViewMode) -> Unit,
    val onContentModeChange: (LibraryContentMode) -> Unit,
    val onSortChange: (VideoSort) -> Unit,
    /** 行内显示项（多选，整份替换）。 */
    val onDisplayFieldsChange: (Set<LibraryDisplayField>) -> Unit,
    /** 副标题排版（临时 A/B 项，定稿后删）。 */
    val onSubtitleStyleChange: (LibrarySubtitleStyle) -> Unit,
    /** 「显示范围」白名单（整份替换；空集合 = 恢复「不限范围」）。 */
    val onScopeIncludedChange: (Set<String>) -> Unit,
    /** 「管理文件夹」黑名单（整份替换）。 */
    val onScopeExcludedChange: (Set<String>) -> Unit,
    /** 「隐藏文件/目录」（`.` 开头）开关。 */
    val onIndexHiddenChange: (Boolean) -> Unit,
    /** 「忽略 .nomedia 目录」开关。 */
    val onIgnoreNoMediaChange: (Boolean) -> Unit,
    val onRefresh: () -> Unit,
    /**
     * 界面把「待播的新增」真的亮过了（宿主据此清空它，同一批只亮一次）。
     *
     * 必须由**能画出来的那一层**调用：文件夹总览/文件夹内部画不到视频行时不许消费，
     * 否则回到平铺列表就再也不会亮了。
     */
    val onNewRowsShown: () -> Unit,
    /** 保留的 SAF「导入…」入口（可选目录之外的视频、临时选片直接进对比）。 */
    val onImport: () -> Unit,
    val onRequestPermission: () -> Unit,
    /** 跳系统设置的「所有文件访问」页（隐藏目录/未索引文件的前提权限）。 */
    val onRequestAllFilesAccess: () -> Unit,
    val onOpenVideo: (LibraryVideo, List<LibraryVideo>) -> Unit,
)
