package com.guanlan.compare.feature.home

import com.guanlan.compare.functionBody
import com.guanlan.compare.stripComments
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 首页外壳与视频库的**接线**门（源码级）。
 *
 * 为什么需要它：`BottomBarGlassModeTest` 只能证明「档位参数与 `barGlassRecorder` 自身是对的」，
 * 证不了**外壳真的用它** —— 把 `barGlassRecorder(bottomBarStyle, barBackdrop)` 摘掉、或把
 * `rememberBarBackdrop` 换成常量，编译照样通过、档位门照样绿，而用户看到的是「选了玻璃没效果」
 * （面板档就因为这个成因连报两轮）。同一思路见 `BrightnessWiringTest` / `UndoTipMotionWiringTest`。
 *
 * 每条判据都能区分两态（反向实验见各 message）。
 */
class HomeShellWiringTest {
    private val home = File("src/main/java/com/guanlan/compare/feature/home/HomeScreen.kt").readText()
    private val library = File("src/main/java/com/guanlan/compare/feature/home/VideoLibraryTab.kt").readText()
    private val main = File("src/main/java/com/guanlan/compare/MainActivity.kt").readText()
    private val export = File("src/main/java/com/guanlan/compare/MainActivityExport.kt").readText()
    private val query = File("src/main/java/com/guanlan/compare/media/library/VideoLibraryQuery.kt").readText()
    private val manifest = File("src/main/AndroidManifest.xml").readText()
    private val tree = File("src/main/java/com/guanlan/compare/feature/home/FolderTreeList.kt").readText()

    /**
     * 文件夹过渡的接线：进度驱动位移、两套返回互斥、落地复核出发地。
     *
     * 三件都是编译器管不到的：位移写成常量照样编译、两套 handler 同时启用照样编译、
     * 落地时无条件置 null 照样编译（而它会关掉用户刚点开的另一个目录）。
     */
    @Test
    fun folderTransitionIsDrivenByProgressAndKeepsTheTwoBackPathsExclusive() {
        val code = stripComments(library)

        assertTrue(
            "页面切换用**淡**过渡（照参考实现的标准过渡）：不做整屏位移/视差，\n" +
                "位移只在预测返回手势里按进度体现",
            code.contains("alpha = folderProgress.floatValue") &&
                !code.contains("translationX = (1f - folderProgress.floatValue)") &&
                !code.contains("translationX = -folderProgress.floatValue"),
        )
        assertTrue(
            "预测返回与普通返回必须互斥（同一发返回被两处处理会退两层）",
            code.contains("PredictiveBackHandler(enabled = canExitFolder && predictiveBackEnabled && pageActive)") &&
                code.contains("BackHandler(enabled = canExitFolder && !predictiveBackEnabled && pageActive)"),
        )
        // ⚠ 必须判在**函数体内**：`openedFolderPath == departure` 这句话在预测返回的取消分支里
        // 也有一份（`if (openedFolderPath == departure) animateFolder(1f)`），整文件判会被它满足 ——
        // 实测：把 `animateFolder` 里两处落地复核都删掉，整文件断言照样绿。这正是「整文件判会被
        // 同名代码满足」的实例，故收紧到函数体（`functionBody` 会显式拒绝表达式体）。
        assertTrue(
            "补间跑完必须复核出发地，否则会把期间新开的目录关掉",
            functionBody(code, "animateFolder").contains("openedFolderPath == departure"),
        )
        assertTrue(
            "减动效必须 snap（不能只是 duration=0，那会留一帧中间态）",
            code.contains("if (reduceMotion)"),
        )
    }

    @Test
    fun bottomBarGlassIsStyleDrivenAndOnlyInTheGlassTiers() {
        assertTrue(
            "外壳必须把**档位**翻译给录制层（写死 true 会让默认档也每帧录整个内容区）：" +
                "实测缺 `barGlassRecorder(bottomBarStyle, barBackdrop)`",
            home.contains("barGlassRecorder(bottomBarStyle, barBackdrop)"),
        )
        assertTrue(
            "采样源必须按档位建（默认档返回 null = 不录）：实测缺 `rememberBarBackdrop(bottomBarStyle)`",
            home.contains("rememberBarBackdrop(bottomBarStyle)"),
        )
        assertTrue(
            "两档底栏不得同时组合（默认档把胶囊也画出来就是两条底栏叠在一起）",
            // 停靠档底栏只有**根层一处**（`!floatingBar` 分支），与胶囊档互斥
            home.contains("if (!floatingBar) {") &&
                home.contains("Spacer(Modifier.height(BottomBarHeight).navigationBarsPadding())") &&
                home.contains("if (floatingBar && barBackdrop != null)"),
        )
    }

    @Test
    fun floatingTierReservesSpaceForTheOverlayBar() {
        assertTrue(
            "悬浮底栏不占布局位，内容必须补出它遮住的那一段（缺了最后一行永远点不到）：" +
                "实测 `FloatingBarReserve` 出现 " +
                Regex("FloatingBarReserve").findAll(home).count() + " 处",
            home.contains("val contentBottomInset = if (floatingBar) FloatingBarReserve else 0.dp"),
        )
        assertTrue(
            "留白高度必须由胶囊高度算出（写死数字会在胶囊改高后错位）；" +
                "定义已移到共用件 ui/glass/GlassBar.kt（设置页也要用同一份）",
            File("src/main/java/com/guanlan/compare/ui/glass/GlassBar.kt").readText()
                .contains("internal val FloatingBarReserve: Dp = BottomBarHeight + 32.dp"),
        )
        assertTrue(
            "两个 tab 都要拿到预留（漏一个，那个 tab 的最后一项就被底栏盖住点不到）",
            home.contains("bottomInset = contentBottomInset"),
        )
        assertFalse(
            "预留**不得**加在容器外层 padding 上：那样滚动区在半空被截断，底栏底下只剩页面背景，" +
                "玻璃看着就是不透明浅色板（真机报障「胶囊底栏/选择栏透不出下层内容」）。本条防的就是这个回退。",
            stripComments(home).contains("padding(bottom = FloatingBarReserve)"),
        )
        assertTrue(
            "视频库的两类滚动容器都要把预留加进 contentPadding（不是容器外层）：" +
                "实测缺 `libraryContentPadding(bottomInset)`",
            library.contains("libraryContentPadding(bottomInset)"),
        )
        assertTrue(
            "历史页的播放记录列表也要拿到预留（它同样从底栏底下穿过去，且左右间距与收藏页同源）；" +
                "会话列表现在住在弹层里（弹层盖住底栏，不需要预留）",
            home.contains("val pagePadding = libraryContentPadding(bottomInset)") &&
                home.contains("contentPadding = pagePadding,"),
        )
    }

    @Test
    fun tabScrollStateSurvivesSwitching() {
        assertTrue(
            "两个 tab 各自的 saveable 状态必须托管（分支销毁会连注册一起摘掉，切回来滚动位置归零）。" +
                "⑩ 起 tab 内容是 Crossfade 的一层，托管键是**该层的参数**（tab）而不是 activeTab —— " +
                "所以判「每层都按自己的键托管」，不写死变量名（写死会被正确重构挡红）",
            home.contains("targetState = activeTab,") && home.contains("SaveableStateProvider(tab)"),
        )
    }

    @Test
    fun librarySettingsArePersistedAndReadBack() {
        for (writer in listOf("setViewMode", "setContentMode", "setSort", "setIndexHidden", "setIgnoreNoMedia")) {
            assertTrue("视频库设置必须落盘（缺 $writer）", main.contains(writer))
        }
        for (reader in listOf("prefs.viewMode()", "prefs.contentMode()", "prefs.sort()", "prefs.indexHidden()", "prefs.ignoreNoMedia()")) {
            assertTrue("视频库设置必须读回（缺 $reader）", main.contains(reader))
        }
        assertTrue(
            "底栏档位必须读回存档（只写不读等于每次启动都回默认档）",
            main.contains("BottomBarStyle.fromStoredValue("),
        )
        assertTrue(
            "两个隐藏目录开关改档位后都必须重新查库（只改开关不重查会出现「开关开着、列表没变」）",
            main.contains("persistLibraryIndexHidden(value)") &&
                main.contains("persistLibraryIgnoreNoMedia(value)") &&
                main.contains("refreshLibrary()"),
        )
    }

    @Test
    fun libraryListGoesThroughTheSharedQueryObject() {
        assertTrue(
            "列表排序必须走 `VideoLibraryQuery.sort`（各处自己写比较器会与纯函数门判的口径漂移）",
            library.contains("VideoLibraryQuery.sort("),
        )
        assertTrue(
            "文件夹模式必须走 `VideoLibraryQuery.groupByFolder`（同一条理由）",
            library.contains("VideoLibraryQuery.groupByFolder("),
        )
        assertTrue(
            "视频库缩略图必须走系统 `loadThumbnail` 那一份（几百条行走跨进程抓帧会把列表拖死）",
            library.contains("loadLibraryThumbnail("),
        )
    }

    @Test
    fun thumbnailAttributionSumsBothCaches() {
        assertTrue(
            "内存归因必须把两类缩略图缓存求和：只报一类会让另一类的增长在 `thumb=` 读数里完全隐形。" +
                "实测：$export",
            export.contains("feature.home.ThumbnailCache.byteCount()") &&
                export.contains("media.library.LibraryThumbnailCache.byteCount()"),
        )
    }

    /**
     * 选择栏：**取代**底栏、且与底栏**共用同一档位**。
     *
     * 两条都是编译管不住的：把选择栏改成叠在底栏上面（两套底栏同框）、或给它单独读一个档位，
     * 代码都编译得过、行为门也只看得见「选择栏出现了」。
     */
    @Test
    fun selectionDockReplacesTheBottomBarAndSharesItsStyle() {
        val calls = Regex("SelectionDock\\(").findAll(home).map { it.range.first }.toList()
        assertTrue(
            "选择栏必须在两个档位分支里各出现一次（MD3 在 Scaffold 的 bottomBar 槽、胶囊档在根 Box 浮层）" +
                "—— 实测 ${calls.size} 处",
            calls.size == 2,
        )
        calls.forEach { at ->
            val callSite = home.substring(at, (at + 260).coerceAtMost(home.length))
            assertTrue(
                "选择栏必须与底栏共用同一个档位（两处档位不同，切进/切出选择态会看到两种材质闪一下）。" +
                    "实测调用点：$callSite",
                callSite.contains("style = bottomBarStyle"),
            )
        }
        assertTrue(
            "选择态必须与底栏**互斥**（两套底栏同框会同时出现 tab 项与选择胶囊）。" +
                "⑩ 起两处都是 `Crossfade(targetState = selecting)` 的 if/else 两分支 —— 互斥没变，" +
                "变的是分支条件读**该层的参数** selectingNow（写死 `if (selecting) {` 会被正确重构挡红）",
            Regex("targetState = selecting,").findAll(home).count() == 2 &&
                Regex("if \\(selectingNow\\) \\{").findAll(home).count() == 2,
        )
    }

    /** 选择上限与搜索过滤都必须走各自唯一的那份实现。 */
    @Test
    fun selectionLimitAndSearchReuseTheirSingleSource() {
        assertTrue(
            "选择上限必须复用 `VideoSelection.limitForComparison`：另写一个常量会让上限与对比页各走一份，" +
                "改一处另处静默失效",
            home.contains("VideoSelection.limitForComparison("),
        )
        assertTrue(
            "搜索必须走 `VideoLibraryQuery.search`（各处自己写子串匹配，与纯函数门判的口径会漂移）",
            library.contains("VideoLibraryQuery.search("),
        )
    }

    /**
     * 最近播放：**写得进、读得回**，且重读不落在合成线程上。
     *
     * 编译管不住的三态：建了 store 但没人 record（永远空）／record 了但首页没喂给 `HomeScreen`
     * （写了看不见）／重读写成合成期直接 `loadAll()`（返回首页那一帧卡主线程）。
     */
    @Test
    fun recentPlaybackIsPersistedReloadedAndFedToTheHomeScreen() {
        assertTrue("最近播放必须有持久化实例", main.contains("RecentVideoStore(this)"))
        assertTrue(
            "开始对比必须记最近播放（只记单视频播放的话，刚做完对比那几支不会出现在最近播放里）",
            main.contains("recordRecentVideos(videos)"),
        )
        assertTrue(
            "多条必须一次写盘：逐条 `record` 是「全量读 + clear + 全量写」×N，落在进入对比页那一帧",
            main.contains("recentVideoStore.recordAll("),
        )
        assertTrue(
            "重读必须由 revision 触发的 IO 协程做（`LaunchedEffect(recentRevision)`），" +
                "不能在合成期直接 loadAll —— 会话列表早年就是这么踩到 223ms 主线程卡顿的",
            main.contains("LaunchedEffect(recentRevision)"),
        )
        assertTrue("取到的最近播放必须真的喂给 HomeScreen（写了不喂等于没写）", main.contains("recentVideos = homeRecentVideos"))
        assertTrue(
            "历史播放的视频栏空表时必须自己画空态（两栏并列，什么都不画就是一片空白页）",
            File("src/main/java/com/guanlan/compare/feature/home/HistoryVideoList.kt").readText()
                .contains("EmptyStateHint("),
        )
    }

    /**
     * 「隐藏文件/目录」读数行里的条数必须来自**本次查询结果**。
     *
     * 编译管不住的三态：写死 `0`／漏掉这行赋值（默认值本来就是 0）／数错集合。三种都会让读数行
     * **永远**说「系统媒体库没有返回」—— 那等于把「开关坏了」伪装成「系统不支持」，
     * 比没有读数行更糟（用户会据此直接放弃）。
     */
    @Test
    fun hiddenIndexCountComesFromTheQueryResultNotAConstant() {
        assertTrue(
            "读数必须数隐藏分支的行（`fromHiddenDir` 由查询侧标记），不能写死或数全部视频",
            main.contains("hiddenVideosFound = libraryVideos.count { it.fromHiddenDir }"),
        )
    }

    /**
     * 「所有文件访问」这条链路的**接线**门（阶段 12，用户明确要求照参考实现申请重权限）。
     *
     * 编译管不住的六态，每条都对应一个「用户看不出为什么没生效」的症状：
     * ① 声明了权限但没人查 → 扫描恒不跑，列表一行不多（最像「开关坏了」）；
     * ② 扫描不按权限门控 → 没授权时白等几秒只拿到空目录；
     * ③ 结果不与 MediaStore 合流 → 同一文件出现两次；
     * ④ 查询回到主线程 → 几万次 stat 直接 ANR；
     * ⑤ 只在冷启动查一次 → 用户去系统设置给完权限回来，界面毫无变化；
     * ⑥ 界面没有「去授权」出口 → 开关仍然看起来是坏的。
     */
    @Test
    fun allFilesAccessIsDeclaredCheckedAndOfferedToTheUser() {
        assertTrue(
            "manifest 必须声明 MANAGE_EXTERNAL_STORAGE：没有它，API 30+ 上遍历卷根只会得到空目录",
            manifest.contains("android.permission.MANAGE_EXTERNAL_STORAGE"),
        )
        assertTrue(
            "这是受限权限：必须写 tools:ignore=\"ScopedStorage\" 并留下引入缘由（否则后人会当它是顺手加的）",
            manifest.contains("tools:ignore=\"ScopedStorage\"") &&
                manifest.contains("所有文件访问"),
        )
        assertTrue(
            "扫描必须权限门控（没授权就别跑）",
            query.contains("if (AllFilesAccess.isGranted(context))"),
        )
        assertTrue(
            "「隐藏文件/目录」开关必须**传进扫描**：不传就永远只扫可见目录，开关形同虚设",
            query.contains("VolumeScanner.scan(context, ignoreNoMedia, indexHidden)"),
        )
        assertTrue(
            "扫描结果必须与 MediaStore 行合流去重（直接相加会让同一文件出现两次）",
            query.contains("mergeFilesystem(merged, scanned)"),
        )
        assertTrue(
            "查询必须离开主线程：一次全量遍历是几万次 stat，在点击回调里同步跑就是 ANR",
            functionBody(main, "refreshLibrary").contains("withContext(Dispatchers.IO)"),
        )
        assertTrue(
            "异步结果必须核对代际：期间用户可能又点了刷新、或翻了「隐藏文件/目录」开关",
            functionBody(main, "refreshLibrary").contains("if (generation != libraryQueryGeneration"),
        )
        assertTrue(
            "授权在系统设置里给、没有 onActivityResult：必须在 onResume 重查并重扫，" +
                "否则用户会看到「给了权限但列表没变化」",
            // ⚠ 必须判**函数体内的调用**：只判 `main.contains("syncAllFilesAccess()")` 会被
            // 那句 `private fun syncAllFilesAccess() {` 的定义本身命中 —— 「定义了却没人调用」
            // 正好是这条要防的那一态（反向实验证实过：摘掉 onResume 里的调用，旧写法照样绿）。
            functionBody(main, "onResume").contains("syncAllFilesAccess()") &&
                main.contains("private fun syncAllFilesAccess()"),
        )
        assertTrue(
            "界面必须给出「去授权」出口（隐藏目录的前提权限，缺了它开关看起来永远是坏的）",
            library.contains("onRequestAllFilesAccess") &&
                library.contains("去授权") &&
                main.contains("onRequestAllFilesAccess = ::requestAllFilesAccess"),
        )
    }

    /**
     * 冷启动播种（真机报障「进 App 先闪一下空态」的修法）必须**整条接上**：
     * ① 在冷启动路径上读缓存（不是定义了没人调）；② 查询成功后才写回；③ 手上没有数据时
     * `loading` 才为真；④ 界面真的据它分支。
     *
     * 只判 ①② 会漏掉最要命的那一态：宿主给了 `loading`、界面却没用它 —— 编译照样过，
     * 而用户看到的还是空态闪一下。
     */
    @Test
    fun coldStartSeedsTheLibraryFromCacheAndTheSkeletonIsActuallyWired() {
        assertTrue(
            "冷启动必须真的读缓存播种（判 onCreate 体内的调用：只 contains 会被别处的定义命中）",
            functionBody(main, "onCreate").contains("libraryVideoCache.load()"),
        )
        assertTrue(
            "查询成功才写回缓存（写在失败/被取代的分支里会把坏结果固化）",
            functionBody(main, "refreshLibrary").contains("libraryVideoCache.save(rows)"),
        )
        assertTrue(
            "只有一条都没有时才亮骨架：缓存播种出列表之后再闪骨架是倒退",
            functionBody(main, "refreshLibrary").contains("if (libraryVideos.isEmpty()) libraryLoading = true"),
        )
        assertTrue("状态要过边界", main.contains("loading = libraryLoading,"))
        assertTrue(
            "界面必须真的据 loading 分支：宿主给了、界面没用 = 空态照旧闪（本条就是防这一态）",
            library.contains("state.loading && state.videos.isEmpty()"),
        )
    }

    /**
     * 滚动位置**必须由调用方交给容器**（`state = listState` / `state = gridState`），
     * 不能留在容器内部自己 `remember`。
     *
     * 为什么要源码门：状态「在容器里」时一切编译通过、功能测试也全绿，只有「离开组合再回来」
     * 这一条时序会露馅，而它正是真机报障「从文件夹返回回到顶部」的成因。
     * 行为门（`HomeShellTest.folderOverviewKeepsItsScrollPositionAfterVisitingAFolder`）也会红，
     * 本条的作用是**把范围钉死在两个内容容器上**，防止有人在别处又写一份内部 `remember`。
     *
     * 同类清点（全仓 10 个 Lazy 容器，逐条归类）：
     * · 已处理 4：`VideoGridOrList` 列表/网格、`FolderOverview` 列表/网格 —— 状态由 `VideoLibraryTab` 持有；
     * · 已排除 5：`LibrarySkeleton` 列表/网格（占位骨架，无内容可滚）、`HistoryVideoList` 与 `SessionList`
     *   的 `LazyColumn`（历史页两栏，位置由 `SaveableStateProvider(section)` 托管）、`FavoritesTab` 的
     *   `LazyColumn`（在 tab 内，位置由 `SaveableStateProvider(activeTab)` 托管）；
     * · 已排除 1：`ToolbarEditorDialog` 的网格（弹层关闭即销毁，重开回顶部是预期）。
     */
    @Test
    fun contentLazyContainersTakeTheirScrollStateFromTheCaller() {
        assertTrue(
            "VideoGridOrList 的列表与网格都必须用调用方给的状态（内部 remember = 回顶部）",
            functionBody(library, "VideoGridOrList").contains("state = listState") &&
                functionBody(library, "VideoGridOrList").contains("state = gridState"),
        )
        assertTrue(
            "FolderOverview 同理：它离开组合时总览位置不能丢",
            functionBody(library, "FolderOverview").contains("state = listState") &&
                functionBody(library, "FolderOverview").contains("state = gridState"),
        )
    }

    /**
     * 「点一下视频行干什么」的判定**只能有一份实现**（真机回归 32）。
     *
     * 树形那条路曾经自己写了一份 `onClick = { onOpenVideo(row.video) }`、漏了 `selecting`，
     * 表现是「已长按选中一个，再点第二个视频就直接播了」。源码扫描在这里是合适的判据：
     * 编译器管不到「谁复制了这份判定」，只有扫描能钉住「两个渲染器都走共用函数」。
     */
    @Test
    fun theRowClickVerdictHasExactlyOneImplementation() {
        assertTrue(
            "列表/网格必须走共用判定 libraryRowClick",
            stripComments(library).contains("libraryRowClick(selecting,"),
        )
        assertTrue(
            "树形必须走共用判定 libraryRowClick",
            stripComments(tree).contains("libraryRowClick(selecting,"),
        )
        assertFalse(
            "树形不得再自己写 onClick = { onOpenVideo(...) } —— 那份实现漏了 selecting，32 就是这么坏的",
            stripComments(tree).contains("onClick = { onOpenVideo("),
        )
    }

    /**
     * ⓘ 不可用时必须**真的变灰**（真机 33：只写 `enabled = false` 而 tint 恒定 → 功能禁用了、外观没变）。
     *
     * 这条只能源码扫描：显式 `tint` 会盖掉 `IconButton` 的禁用内容色，而「看起来灰了没有」
     * 机器判不出（可以判像素，但代价远高于收益，且颜色随主题变）。
     */
    @Test
    fun theInfoButtonActuallyLooksDisabledWhenDisabled() {
        val code = stripComments(home)
        assertTrue(
            "ⓘ 的 tint 必须按可用状态给灰度（if (infoEnabled) … else … copy(alpha = 0.38f)）",
            code.contains("val infoEnabled = selectedVideos.size == 1") &&
                code.contains("if (infoEnabled)") &&
                code.contains("copy(alpha = 0.38f)"),
        )
    }

    /** 收藏页与历史播放的行**不得画分割线**（用户真机要求；两页原来都在行尾画了一条 1dp）。 */
    @Test
    fun favoritesAndHistoryRowsDrawNoDividers() {
        val favorites = File("src/main/java/com/guanlan/compare/feature/home/FavoritesTab.kt").readText()
        val history = File("src/main/java/com/guanlan/compare/feature/home/HistoryVideoList.kt").readText()
        assertFalse("收藏页行内不得出现分割线", stripComments(favorites).contains("outlineVariant"))
        assertFalse("历史播放行内不得出现分割线", stripComments(history).contains("outlineVariant"))
    }

    /** 顶栏「显示方式」的图标必须**联动生效布局**（列表 ↔ 网格），树形下走列表图标。 */
    @Test
    fun theDisplayModeKeyIconFollowsTheEffectiveLayout() {
        val code = stripComments(library)
        assertTrue(
            "图标必须由 resolvedViewMode 决定（不许写死一枚图标）",
            code.contains("when (resolvedViewMode(state.contentMode, state.viewMode))") &&
                code.contains("LibraryViewMode.LIST -> Icons.AutoMirrored.Filled.ViewList") &&
                code.contains("LibraryViewMode.GRID -> Icons.Default.GridView"),
        )
    }

    /** 历史行的缩略图必须**与视频页同尺寸**（用户要求）：不许自己写死一套尺寸。 */
    @Test
    fun historyRowThumbnailSharesTheLibraryThumbnailSize() {
        val history = File("src/main/java/com/guanlan/compare/feature/home/HistoryVideoList.kt").readText()
        val code = stripComments(history)
        assertTrue("必须用与视频页同一个尺寸来源 rememberThumbnailSize()", code.contains("rememberThumbnailSize()"))
        assertFalse(
            "不许再写死尺寸（原来是 72×40，比库页小一圈，真机反馈就是这样发现的）",
            code.contains("width = 72.dp"),
        )
    }

    /** 历史页段切换器**不得共用底栏的录制层**（同层自采样会崩），且收起逻辑必须挂在滚动链上。 */
            /** 34：两个入口搬进设置页后，库页 ⋮ **不许**再有它们，且面板必须由 MainActivity 托管。 */
    @Test
    fun scopeAndFolderEntriesLiveInSettingsAndTheirSheetsAreHostedByTheActivity() {
        val libraryCode = stripComments(library)
        assertFalse("库页 ⋮ 不得再有「显示范围…」", libraryCode.contains("显示范围…"))
        assertFalse("库页 ⋮ 不得再有「管理文件夹…」", libraryCode.contains("管理文件夹…"))
        assertFalse("库页也不得再持有目录白/黑名单面板", libraryCode.contains("FolderScopePage("))
        val mainCode = stripComments(main)
        assertTrue(
            "面板本体由 MainActivity 托管（与「编辑工具栏」同一先例：ui/theme 不反向依赖 feature/home）",
            mainCode.contains("FolderScopePage("),
        )
        assertTrue(
            "设置页两个入口的回调要接上（分别开白名单/黑名单面板）",
            mainCode.contains("onOpenScope = { folderScopeSheet = FolderScopeKind.INCLUDED }") &&
                mainCode.contains("onManageFolders = { folderScopeSheet = FolderScopeKind.EXCLUDED }"),
        )
    }

    /**
     * 35：文件夹**内容层必须不透明** —— 否则两层同时在场时，底下总览的文字会透过来
     * （真机图三：文件夹名与视频名叠在一起，看起来像列表错乱）。
     *
     * 为什么只能源码判：这是「画上去有没有盖住」，语义树看不出来 —— 被盖住的节点在树里照样
     * `exists`，而 `assertIsDisplayed()` **不判遮挡**，照样通过。退档判据是人看出图。
     */
    @Test
    fun theFolderContentLayerPaintsAnOpaqueBackground() {
        val code = stripComments(library)
        val start = code.indexOf("if (opened != null) {")
        assertTrue("找不到文件夹内容层的组合处（判据要落在被判的那段代码里）", start >= 0)
        val window = code.substring(start, minOf(start + 700, code.length))
        assertTrue(
            "内容层必须垫一层不透明底再做位移（缺 background 就会看到底下总览透出来）",
            window.contains("background(MaterialTheme.colorScheme.background)"),
        )
    }

    /**
     * ⑩ 动画补齐：同级内容切换（tab / 停靠底栏 / 悬浮底栏 / 浏览模式三档）都走**同一枚规格**，
     * 且减动效时必须瞬时（`snap()`），树形增删减动效时**整条不挂**。
     *
     * 为什么是源码扫描：这几处是「接线有没有接上」——编译器管不到（忘了包 Crossfade 照样编译通过，
     * 只是切换时硬跳）；而「运动规格只能来自 `Motion.kt`」这条项目纪律也只有扫描能钉住。
     */
    @Test
    fun contentSwitchesUseTheSharedFadeSpecAndRespectReducedMotion() {
        val code = stripComments(home)
        val lib = stripComments(library)
        val motion = File("src/main/java/com/guanlan/compare/ui/theme/Motion.kt").readText()
        val motionCode = stripComments(motion)
        val tree = File("src/main/java/com/guanlan/compare/feature/home/FolderTreeList.kt").readText()
        val treeCode = stripComments(tree)

        assertTrue(
            "tab 内容切换要带方向感：走 `AnimatedContent` + `rememberContentShiftSpec`\n" +
                "（`Crossfade` 表达不了方向；方向由 tab 序号决定，与底栏选中块的滑入同源）",
            code.contains("AnimatedContent(") && code.contains("rememberContentShiftSpec()") &&
                motionCode.contains("internal val ContentShiftSpec") &&
                motionCode.contains("if (rememberReducedMotion()) snap() else ContentShiftSpec"),
        )
        assertTrue(
            "同级内容切换的规格只能在 Motion.kt 里定义（运动唯一真源）",
            motionCode.contains("internal val ContentSwitchFadeSpec") &&
                motionCode.contains("internal fun rememberContentSwitchSpec()"),
        )
        assertTrue(
            "减动效必须瞬时 snap（不许 EnterTransition.None：零动画下过渡永不结束）",
            motionCode.contains("if (rememberReducedMotion()) snap() else ContentSwitchFadeSpec"),
        )
        assertEquals("底栏三 tab 切换要包 Crossfade", 1, Regex("label = \"homeTabContent\"").findAll(code).count())
        assertEquals("停靠底栏 ↔ 选择栏要包 Crossfade", 1, Regex("label = \"homeDockedBar\"").findAll(code).count())
        assertEquals("悬浮底栏 ↔ 选择栏要包 Crossfade", 1, Regex("label = \"homeFloatingBar\"").findAll(code).count())
        assertEquals(
            "浏览模式三档切换要包 Crossfade",
            1,
            Regex("label = \"libraryContentMode\"").findAll(lib).count(),
        )
        assertEquals("顶栏三形态切换要包 Crossfade", 1, Regex("label = \"homeTopBar\"").findAll(code).count())
        assertEquals(
            "六处（tab / 顶栏 / 停靠底栏 / 悬浮底栏 / 浏览模式 / 页面级目的地共用一份 pageFade）" +
                "都要用同一枚减动效感知规格",
            6,
            // 按**调用**计数而不是按 `animationSpec = ` 前缀：tab 那处规格必须在组合期取好
            // 再交给 `AnimatedContent` 的 `transitionSpec`（那个 lambda 不是 @Composable）。
            Regex("rememberContentSwitchSpec\\(\\)").findAll(code + lib).count(),
        )
        assertTrue(
            "树形展开/折叠要挂 animateItem，且减动效时整条不挂",
            treeCode.contains("if (reducedMotion) Modifier else Modifier.animateItem()"),
        )
    }

    /**
     * 历史页「上次播放的那一条」用**主题强调色**（用户要求）—— 颜色机器判不出（语义树不含文字颜色），
     * 所以这里钉两件事：哪一条走纯函数 `lastPlayedUri`、以及片名颜色必须按 `highlighted` 分支。
     */
    @Test
    fun theLastPlayedRowIsTintedOnTheVideoPage() {
        val history = stripComments(
            File("src/main/java/com/guanlan/compare/feature/home/HistoryVideoList.kt").readText(),
        )
        val library = stripComments(
            File("src/main/java/com/guanlan/compare/feature/home/VideoLibraryTab.kt").readText(),
        )
        assertTrue(
            "「上次播放」必须走纯函数 lastPlayedUri（写 first() 会在排序口径变化时指错人）",
            history.contains("fun lastPlayedUri("),
        )
        assertTrue(
            "强调色标在**视频页**那一条上（2026-10 用户纠正：不是历史页）",
            library.contains("highlighted = video.uri.toString() == lastPlayedUri") &&
                stripComments(home).contains("lastPlayedUri = lastPlayedUri(recentVideos)") &&
                library.contains("MaterialTheme.colorScheme.primary"),
        )
        assertFalse("历史页不再标强调色（判据已搬到视频页）", history.contains("highlighted"))
    }

    /** #2：库刷新那一帧列表为空，不得据此清掉下钻态（真机：子文件夹播放完返回退到文件夹首页）。 */
    @Test
    fun theDrillDownSurvivesALibraryRefresh() {
        assertTrue(
            "清下钻态**只在用户自己切走浏览模式时**发生：刷新（列表空/暂时缺该目录）一律不动它",
            stripComments(
                File("src/main/java/com/guanlan/compare/feature/home/VideoLibraryTab.kt").readText(),
            ).contains("LaunchedEffect(state.contentMode) {"),
        )
    }

    /** #3：只要底栏在场（含悬浮档）提示就要抬高，不能只看选择态。 */
    @Test
    fun theTipLiftsForTheFloatingBarToo() {
        assertTrue(
            "悬浮档底栏浮在内容之上、不占布局位：只看 selecting 会让普通浏览时的提示重新压住底栏" +
                "（现由共用判据 bottomTipOffset(style, selecting) 承担，两页共用）",
            stripComments(home).contains("ui.glass.bottomTipOffset()"),
        )
    }

    /**
     * ⑩-5 收藏页下钻：形状必须与库页文件夹下钻**一致**（两条返回通路互斥 + 两层同时在场 + 夹内层铺底）。
     *
     * 为什么源码扫描：这几件都是「接线」——编译器管不到（比如忘了注册普通 BackHandler，
     * 关掉返回预测后按返回就完全没反应），而「两处形状一致」更是只有比对源码才判得出。
     */
    @Test
    fun favoritesDrillDownMirrorsTheLibraryFolderDrillDown() {
        val fav = stripComments(
            File("src/main/java/com/guanlan/compare/feature/home/FavoritesTab.kt").readText(),
        )
        val lib = stripComments(library)
        assertTrue(
            "预测返回通路必须按 canExitFolder && predictiveBackEnabled && pageActive 开",
            fav.contains("PredictiveBackHandler(enabled = canExitFolder && predictiveBackEnabled && pageActive)"),
        )
        assertTrue(
            "普通返回只在**关掉**返回预测时注册（两条通路互斥）",
            fav.contains("BackHandler(enabled = canExitFolder && !predictiveBackEnabled && pageActive)"),
        )
        assertTrue(
            "库页也是同一对通路（两处形状必须一致，否则观感不同）",
            lib.contains("PredictiveBackHandler(enabled = canExitFolder && predictiveBackEnabled && pageActive)") &&
                lib.contains("BackHandler(enabled = canExitFolder && !predictiveBackEnabled && pageActive)"),
        )
        assertTrue(
            "收藏页与库页同一套**淡**过渡（都不做整屏位移）",
            fav.contains("alpha = drillProgress.floatValue") &&
                !fav.contains("BACKGROUND_PARALLAX_FACTOR") &&
                !fav.contains("(1f - drillProgress.floatValue)"),
        )
        assertTrue(
            "夹内层必须铺不透明底（35 的教训：两层同时在场时没底会看到下层文字透过来）",
            fav.contains(".background(MaterialTheme.colorScheme.background)"),
        )
    }

    /**
     * ⑪ 设置入口搬到底栏：**第 4 项是动作、不是 tab**，顶栏齿轮撤除。
     *
     * 为什么用源码扫描：这几件编译器都管不到 —— 忘了撤齿轮只会多一个重复入口；
     * 把设置写成可选中项，会在「进程被杀后恢复」时多出一种非法状态（设置是覆盖层不是页面）。
     */
    @Test
    fun settingsLivesInTheBottomBarAsAFourthActionItemNotATab() {
        val code = stripComments(home)
        assertEquals(
            "设置图标只能出现在两种底栏各一处（顶栏齿轮必须已撤）",
            2,
            Regex("Icons\\.Default\\.Settings").findAll(code).count(),
        )
        assertTrue(
            "停靠档要加第 4 项（`NavigationBarItem` + 「设置」label）",
            code.contains("label = { Text(\"设置\", maxLines = 1) }"),
        )
        assertTrue(
            "胶囊档必须走与 tab 同一个项实现（`CapsuleBarItem`），另写一个就会有两套样式",
            code.contains("icon = Icons.Default.Settings") && code.contains("CapsuleBarItem("),
        )
        assertFalse(
            "设置项不得参与选中态（它是动作不是目的地，选中它等于让「设置」变成一个页面）",
            code.contains("selected = tab == activeTab,") && code.contains("onClick = onOpenSettings,") &&
                Regex("CapsuleBarItem\\([^)]*selected = tab == activeTab[^)]*onClick = onOpenSettings").containsMatchIn(code),
        )
    }

    /**
     * ⑪ 底栏标签必须 **≤2 字**。
     *
     * 依据是一次真实出图：320dp × 200% 字阶下，四项底栏里 4 个字的「历史播放」被**截断**
     * （`home-list-320-font200.png` 实测只显示到「历史播」）。页标题空间够，仍用完整 label ——
     * 所以底栏读的是 `bottomBarLabel`，两者必须分开。
     */
    @Test
    fun bottomBarLabelsStayWithinTwoCharactersSoTheyFitAtTheLargestFontScale() {
        HomeTab.entries.forEach { tab ->
            assertTrue(
                "底栏标签必须 ≤2 字（320dp×200% 下更长的会被截断，出图实测）：" +
                    "${tab.name} → 「${tab.bottomBarLabel}」",
                tab.bottomBarLabel.length <= 2,
            )
        }
        assertTrue(
            "页标题仍要用完整 label（「历史播放」不该被短标签顶掉）",
            HomeTab.RECENT.label == "历史播放" && HomeTab.RECENT.bottomBarLabel == "历史",
        )
    }

    /**
     * 悬浮底栏的对齐必须挂在 **Crossfade 本身**上（真机回归：底栏整体上移、压到顶栏上）。
     *
     * `Modifier.align` 是按**最近的 BoxScope** 解析的。⑩ 把底栏包进 `Crossfade` 之后，
     * 再把 `dockModifier`（含 `.align(Alignment.BottomCenter)`）挂到里面的 SelectionDock /
     * GlassCapsuleBar 上，就变成「在 Crossfade 自己的包裹盒里对齐」= 失效 ——
     * 根 Box 于是按默认把这一层放到左上角。
     */
    @Test
    fun theFloatingBarAlignsThroughTheCrossfadeNotItsInnerChild() {
        val code = stripComments(home)
        assertTrue(
            "dockModifier 必须接在 Crossfade 上（紧跟 label = \"homeFloatingBar\"）",
            code.contains("label = \"homeFloatingBar\",") &&
                Regex("homeFloatingBar\",\\s*modifier = dockModifier,").containsMatchIn(code),
        )
    }

    /**
     * #1 点击不穿透：文件夹模式与收藏页的**上层**都要挂上拦截修饰符。
     *
     * 为什么这条只能源码扫：实际触发点是「上层标题行里没有可点子节点的那块」，
     * 它能否命中下层文件夹行取决于当时的排序与行高 —— 390dp 的离线装置复现不出稳定重叠。
     * 实测把拦截去掉后，按坐标点空白的行为门**照样绿**（不判别），所以那枚行为门已删。
     * 能机器判的只有「两处都挂了」；「点标题不会跳进别的文件夹」只能真机人工核，
     * 判据：在任一文件夹/收藏夹里点标题那一行，页面必须原地不动。
     */
    @Test
    fun bothDrillDownLayersBlockPointerFallThrough() {
        listOf("VideoLibraryTab.kt", "FavoritesTab.kt").forEach { name ->
            val code = stripComments(
                File("src/main/java/com/guanlan/compare/feature/home/$name").readText(),
            )
            assertTrue(
                "$name 的上层必须挂 blockPointerFallThrough()：两层同时在场时，上层空白处的点击\n" +
                    "会穿给下层的文件夹行（真机图一→图二：点标题进了另一个文件夹）",
                code.contains(".blockPointerFallThrough()"),
            )
        }
    }

    /**
     * 底栏按键动画三档（用户 2026-10 要求"都做"）：颜色过渡 + 选中块滑入 + 轻微放大。
     *
     * 为什么源码扫：`animateColorAsState`/`Animatable` 的接线编译器管不到（漏接只是"没动画"，
     * 不会编译失败），而规格必须留在 Motion.kt（运动唯一真源）且减动效要能瞬切。
     */
    @Test
    fun theBottomBarItemAnimatesColorSlideAndScale() {
        val code = stripComments(home)
        val motionCode = stripComments(
            File("src/main/java/com/guanlan/compare/ui/theme/Motion.kt").readText(),
        )
        assertTrue(
            "选中块的颜色必须走 animateColorAsState（硬切是旧形态：底片啪一下换上）",
            code.contains("animateColorAsState(") && code.contains("BarSelectedColorSpec"),
        )
        assertTrue(
            "选中块要「从旧项那一侧滑进来」：Animatable + BarPillSlideSpec + slideFrom",
            code.contains("Animatable(0f)") && code.contains("BarPillSlideSpec") &&
                code.contains("slideFrom = barSlideDirection"),
        )
        assertTrue(
            "轻微放大走 animateFloatAsState + BarPillScaleSpec",
            code.contains("animateFloatAsState(") && code.contains("BarPillScaleSpec"),
        )
        assertTrue(
            "规格只能在 Motion.kt 里定义，且减动效要能瞬时 snap（三档都不例外）",
            motionCode.contains("internal val BarSelectedColorSpec") &&
                motionCode.contains("internal val BarPillSlideSpec") &&
                motionCode.contains("internal val BarPillScaleSpec") &&
                motionCode.contains("BarPillSelectedScale"),
        )
    }

    /**
     * 设置改成「底栏目的地」的呈现（用户 2026-10：要像其它底栏项一样转过去，而不是独立界面）。
     *
     * 三件编译器管不到的事：① 覆盖层要给底栏**让出一个栏高**（不然整页把底栏盖死，
     * 看起来还是"独立界面"）；② 第 4 项要显示选中态；③ 点其它 tab 要**先关设置**，
     * 否则页面换在覆盖层底下、用户看不到任何变化。
     */
    @Test
    fun settingsPresentsAsABottomBarDestination() {
        val code = stripComments(home)
        val activity = stripComments(
            File("src/main/java/com/guanlan/compare/MainActivity.kt").readText(),
        )
        assertTrue(
            "设置页要作为**内容区的目的地**渲染（不是顶层覆盖层）：覆盖层要么盖住底栏、" +
                "要么让出栏高后从缝里透出首页内容（真机图一）。实测 settingsContent 出现 " +
                Regex("settingsContent").findAll(code).count() + " 处",
            // 设置页**只许在根层整窗渲染一处**：内容区那份必须已经删掉
            // （曾经两份并存：内容区那份硬出现、根层那份淡入 → 布局不同 → 切过去跳一下）
            (code.split("settingsContent(").size - 1) == 1 &&
                activity.contains("settingsContent = {"),
        )
        assertTrue(
            "底栏第 4 项要按 settingsOpen 显示选中态（两档底栏各一处）",
            Regex("selected = settingsOpen").findAll(code).count() == 2,
        )
        assertTrue(
            "点设置项要能切换：开着就关（否则没有可见的退出方式，× 已撤）",
            Regex("if \\(settingsOpen\\) onCloseSettings\\(\\) else onOpenSettings\\(\\)").findAll(code).count() == 2,
        )
        assertTrue(
            "点其它 tab 要先关设置（两档底栏各一处）",
            Regex("if \\(settingsOpen\\) onCloseSettings\\(\\)").findAll(code).count() == 4,
        )
        assertTrue(
            "首页设置页不再有「关闭设置」的 ×（退出走底栏 tab 或系统返回）",
            !stripComments(
                File("src/main/java/com/guanlan/compare/ui/theme/SettingsDialog.kt").readText(),
            ).contains("关闭设置"),
        )
    }

    /**
     * 历史页是 **F 方案**（用户 2026-10 拍板）：顶部一组会话横条 + 下面播放记录长列表。
     *
     * 为什么这几条要机器判：段切换器与它那套"滑动收起"整块撤除后，
     * 最容易的回归是"会话又被藏起来"——而会话是**进入对比流程的唯一入口**，
     * 它必须常驻第一屏且留出「全部」（早先的会话还得能重命名/删除/撤销）。
     */
    @Test
    fun theHistoryPageIsAStripOverThePlaybackList() {
        val code = stripComments(home)
        assertTrue("会话横条要在最上（SessionsStrip）", code.contains("SessionsStrip("))
        assertTrue(
            "「对比会话」小节标题右侧必须有「全部」入口（文字链接，永远可见；" +
                "卡片式入口会被两张卡挤到屏外——真机图二）",
            code.contains("TextButton(onClick = onOpenAll)"),
        )
        assertTrue("下面要是播放记录长列表", code.contains("HistoryVideoList("))
        assertFalse(
            "段切换器与它那套收起机制整块撤除（F 方案的前提）",
            code.contains("SectionSwitcher") || code.contains("HistorySection"),
        )
        assertTrue(
            "「全部」开的完整列表要复用同一套会话行（含重命名/删除/撤销），不另写一套",
            code.contains("SessionList(") && code.contains("SessionListSheet("),
        )
    }

    /**
     * **整页覆盖层必须自己注册 `BackHandler`**（用户报过两次「返回直接回桌面」）。
     *
     * 为什么只能源码扫：漏注册的后果是「系统返回落到 Activity 默认处理 → 回桌面」，
     * 而这种页面在离线装置里点不到真实返回分发；能机器判的只有「这个文件里有没有注册」。
     * 清点范围 = 全仓「整页覆盖层」共 4 处：贴底面板外壳、媒体信息页、范围页、
     * 设置页二级页（后者由 SettingsDialog 统一注册）。新增整页覆盖层时把路径加进下面的表。
     */
    @Test
    fun everyFullScreenOverlayRegistersBackHandler() {
        val overlays = listOf(
            "ui/glass/BottomPanel.kt",
            "ui/videoinfo/VideoInfoSheet.kt",
            "feature/home/FolderScopeSheet.kt",
            "ui/theme/SettingsDialog.kt",
        )
        overlays.forEach { rel ->
            val src = stripComments(File("src/main/java/com/guanlan/compare/$rel").readText())
            assertTrue(
                "$rel 是整页/窗口级覆盖层，必须注册 BackHandler：" +
                    "不注册时系统返回会落到 Activity 默认处理 → 直接回桌面（真机报过两次）",
                src.contains("BackHandler("),
            )
        }
    }

    /**
     * **下钻返回处理器只在首页是前台目的地时激活**（官方口径：返回处理器的作用域必须绑当前目的地）。
     *
     * 这条挡的是用户报过两次的「子文件夹里播放完返回，退到顶级文件夹」：日志读数是
     * `drill: 'X' -> 'null'` 且当时 `mode` 仍是 FOLDER —— 说明清除来自一次**不该发生的返回提交**。
     * 库页与收藏页各有一个预测返回 + 一个普通返回，四处都必须带 `pageActive`。
     */
    @Test
    fun drillBackHandlersAreScopedToTheActiveDestination() {
        listOf(
            "feature/home/VideoLibraryTab.kt",
            "feature/home/FavoritesTab.kt",
        ).forEach { rel ->
            val src = stripComments(File("src/main/java/com/guanlan/compare/$rel").readText())
            listOf(
                "PredictiveBackHandler(enabled = canExitFolder && predictiveBackEnabled && pageActive)",
                "BackHandler(enabled = canExitFolder && !predictiveBackEnabled && pageActive)",
            ).forEach { expect ->
                assertTrue(
                    "$rel 的返回处理器必须绑 pageActive（缺了它，从播放页回来的那一下会被" +
                        "当成一次返回提交，把下钻态清掉）。期望片段：$expect",
                    src.contains(expect),
                )
            }
        }
        val activity = stripComments(File("src/main/java/com/guanlan/compare/MainActivity.kt").readText())
        assertTrue(
            "宿主必须按 appDestination 传真实值（否则 pageActive 恒为默认值 = 门形同虚设）",
            activity.contains("pageActive = appDestination == AppDestination.PROJECTS"),
        )
    }

    /**
     * **贴底提示必须避让悬浮底栏**（这一类用户报过多次：收藏提示、选择上限提示、
     * 设置页「开始记录」）。口径收敛到一处常量 `BottomTipLift`：只要悬浮底栏在场，
     * 所有贴底提示都抬它（底栏是**画在内容之上**的覆盖层，光靠内容区 padding 避不开）。
     */
    @Test
    fun bottomTipsLiftAboveTheFloatingBar() {
        val bar = File("src/main/java/com/guanlan/compare/ui/glass/GlassBar.kt").readText()
        assertTrue(
            "抬高量与判据必须是**一处**：BottomTipLift + bottomTipOffset(style, selecting)",
            bar.contains("internal val BottomTipLift: Dp = BottomBarHeight + 24.dp") &&
                bar.contains("internal fun bottomTipOffset(): Dp = BottomTipLift"),
        )
        listOf(
            "feature/home/HomeScreen.kt",
            "ui/theme/SettingsDialog.kt",
        ).forEach { rel ->
            val src = stripComments(File("src/main/java/com/guanlan/compare/$rel").readText())
            val ok = if (rel.contains("SettingsDialog")) {
                // 设置页**已经没有自己的宿主**了（宿主唯一在首页，见 allBottomTipsUseTheSameHost）：
                // 这里判"确实没长出新宿主"，避免又出现两处父容器不同、差一个底栏的老问题。
                !src.contains("TopLevelSnackbarHost(")
            } else {
                src.contains("ui.glass.bottomTipOffset()")
            }
            assertTrue("$rel 的贴底提示必须走共用的 bottomTipOffset 判据（两处不一致过一次）", ok)
        }
    }

    /** 底栏支持**横向拖动切换 tab**（参考实现 FloatingBottomBar 的核心交互之一）。 */
    @Test
    fun capsuleBarSupportsHorizontalDragToSwitchTabs() {
        val src = stripComments(home)
        assertTrue(
            "胶囊底栏必须接横向拖动、越阈值切到相邻 tab",
            // 现在是**共享药丸**：跟手 snapTo + 松手 spring 落位 + 落到哪项切哪项
            src.contains("pillIndex.snapTo(") &&
                src.contains("settleBarPill(pillIndex, landed.toFloat(), pillReducedMotion)") &&
                src.contains("HomeTab.entries.getOrNull(landed)?.let(switchTab)"),
        )
    }

    /** 「全部会话」必须是**同一窗口内的页面**，不是 Dialog 弹窗（用户报：像盖了一层、状态栏被压暗）。 */
    @Test
    fun allSessionsIsASameWindowPageNotADialog() {
        val src = stripComments(home)
        assertTrue(
            "「全部会话」不许用 Dialog（它自带暗罩、会压暗状态栏，且切页后仍叠在上面）",
            !src.contains("androidx.compose.ui.window.Dialog("),
        )
        assertTrue(
            "点会话必须**先关本页再跳**（否则要按返回才露出对比页）",
            src.contains("showAllSessions = false") && src.contains("onRestoreRecentSession(it)"),
        )
        assertTrue(
            "该页在**根层整窗**渲染（自己盖住顶栏），所以首页**不需要**顶栏让位 —— " +
                "让位会让内容区高度突变、进页面时 UI 跳动（用户报障）",
            src.contains("label = \"allSessionsPage\"") &&
                !src.contains("if (settingsOpen || allSessionsVisible) return@topBar") &&
                !src.contains("if (settingsOpen || showAllSessions) return@topBar"),
        )
    }

    /** 「全部会话」的时间、缩略图尺寸、左右间距都必须与收藏页/顶部会话卡**同源**。 */
    @Test
    fun allSessionsReusesTheSharedTimeThumbnailAndPaddingSources() {
        val src = stripComments(home)
        assertTrue(
            "行内时间要用相对时间 relativePlayedAt（与顶部会话卡一致）",
            src.contains("relativePlayedAt(System.currentTimeMillis(), session.updatedAtMs)") &&
                !src.contains("SessionPresentation.lastOpenedAt(session.updatedAtMs)"),
        )
        assertTrue(
            "缩略图尺寸要用 rememberThumbnailSize()（收藏页/视频页同一份真源）",
            src.contains("val (sessionThumbWidth, sessionThumbHeight) = rememberThumbnailSize()"),
        )
        assertTrue(
            "左右间距要用 libraryContentPadding(bottomInset)（同一份间距真源）",
            src.contains("contentPadding = libraryContentPadding(bottomInset)"),
        )
    }

    /** 显示方式面板：内部间距照参考、且「显示内容」不再用带描边的 `FilterChip`。 */
    @Test
    fun displayPanelMatchesTheReferenceSpacingAndHasNoOutlinedChips() {
        val panel = stripComments(
            File("src/main/java/com/guanlan/compare/feature/home/DisplayModeSheet.kt").readText(),
        )
        assertTrue(
            "内部间距：节间 14dp（spacedBy 6 + top 8）、标题→选项 10dp（照参考 SectionSpacing=14dp）",
            panel.contains("Column(Modifier.padding(top = 8.dp))") &&
                panel.contains("modifier = Modifier.fillMaxWidth().padding(top = 10.dp),"),
        )
        assertTrue(
            "「显示内容」不许用 M3 FilterChip（未选中默认带描边），要自绘实心块",
            !panel.contains("FilterChip(") && panel.contains("private fun DisplayFieldChip("),
        )
    }

    /** **面板内容铺到卡片边**：卡片只有外边距 16dp，内容区不许再叠水平内边距。 */
    @Test
    fun panelContentGoesEdgeToEdgeInsideTheCard() {
        val panel = stripComments(
            File("src/main/java/com/guanlan/compare/ui/glass/BottomPanel.kt").readText(),
        )
        assertTrue(
            "内容区不许再叠水平内边距（叠了每边 = 16 外边距 + 内边距，内容被收窄；" +
                "参考 AppDialog 只有外边距）",
            !panel.contains("padding(horizontal = 20.dp)"),
        )
    }

    /** 面板更紧凑的两处**只作用于显示方式面板**：共用件的默认值不能被改。 */
    @Test
    fun compactPanelSpacingIsScopedToTheDisplaySheet() {
        val pill = stripComments(
            File("src/main/java/com/guanlan/compare/ui/theme/ChoicePill.kt").readText(),
        )
        assertTrue(
            "共用件 ChoiceBlockGroup 的默认槽高必须保持 44dp（改它会连带其它页面）",
            pill.contains("itemMinHeight: Dp = 44.dp,") &&
                pill.contains(".heightIn(min = itemMinHeight)"),
        )
        val sheet = stripComments(
            File("src/main/java/com/guanlan/compare/feature/home/DisplayModeSheet.kt").readText(),
        )
        assertTrue(
            "只有显示方式面板传 40dp + 小节标题用 titleSmall（14sp，照参考的 subtitle）",
            sheet.contains("itemMinHeight = 40.dp,") &&
                sheet.contains("style = MaterialTheme.typography.titleSmall,"),
        )
    }

    /** **所有贴底提示必须同一个宿主**（首页与设置页）：宿主不同 → 宽度/形状/位置都不一样。 */
    @Test
    fun allBottomTipsUseTheSameHost() {
        val settings = stripComments(
            File("src/main/java/com/guanlan/compare/ui/theme/SettingsDialog.kt").readText(),
        )
        assertTrue(
            "设置页**不许自建宿主**（它就是第二个宿主 → 同一个抬高量落在另一个父容器上，" +
                "两页高度差一个底栏；用户报障）",
            !settings.contains("TopLevelSnackbarHost(") &&
                !settings.contains("SnackbarHostState()"),
        )
        val home = stripComments(
            File("src/main/java/com/guanlan/compare/feature/home/HomeScreen.kt").readText(),
        )
        assertTrue("提示宿主由首页收，且它要收一个 state 入参", home.contains("TopLevelSnackbarHost("))
    }

    /** **设置页不吃窗口 inset**：宿主首页 Scaffold 的内容区已经吃过一次（否则标题整体下移一个状态栏）。 */
    @Test
    fun settingsPageTakesNoWindowInsets() {
        val settings = stripComments(
            File("src/main/java/com/guanlan/compare/ui/theme/SettingsDialog.kt").readText(),
        )
        assertTrue(
            "设置页是**根层整窗页**：窗口 inset 必须由它自己吃（不许再归零 —— 归零是「宿主已吃过」的修法，" +
                "那时它被收在内容区里、表面只到状态栏下沿/导航栏上沿，预测返回带不动那两条）",
            !settings.contains("contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),") &&
                !settings.contains("windowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),"),
        )
    }

    /** **MD3 档选择栏必须抬到手势条之上**（`navigationBarsPadding` 要放在 `height` 之前）。 */
    @Test
    fun selectionDockClearsTheNavigationBar() {
        val dock = stripComments(
            File("src/main/java/com/guanlan/compare/feature/home/SelectionDock.kt").readText(),
        )
        assertTrue(
            "选择栏 MD3 档必须 navigationBarsPadding().height(BottomBarHeight)（顺序不能反，" +
                "反了会把 64dp 内容再压一次）",
            dock.contains("modifier.navigationBarsPadding().height(BottomBarHeight)"),
        )
    }

    /** 「全部会话」的开/关状态要能跨「去对比页 → 返回」保住（回来仍停在那一页）。 */
    @Test
    fun allSessionsSurvivesNavigation() {
        val src = stripComments(home)
        assertTrue(
            "showAllSessions 必须用 rememberSaveable（remember 会在返回时被重建 → 落回历史页）",
            src.contains("var showAllSessions by rememberSaveable { mutableStateOf(false) }"),
        )
    }

    /** **贴底提示在两档底栏下抬高量必须相同**（Popup 锚窗口底，不分档）。 */
    @Test
    fun tipsAreLiftedTheSameInEveryBarTier() {
        val bar = stripComments(
            File("src/main/java/com/guanlan/compare/ui/glass/GlassBar.kt").readText(),
        )
        assertTrue(
            "抬高量必须与底栏档无关（曾经按档分：玻璃 88 / 停靠 24 → 停靠档提示正好压在底栏上）",
            bar.contains("internal fun bottomTipOffset(): Dp = BottomTipLift"),
        )
    }

    /** **面板没有拖拽把手**（那是底部弹层时代的遗留，本面板是居中卡片、点外/返回关闭）。 */
    @Test
    fun panelsHaveNoDragHandle() {
        val panel = stripComments(
            File("src/main/java/com/guanlan/compare/ui/glass/BottomPanel.kt").readText(),
        )
        assertTrue(
            "面板里不许再有 32×4dp 的「把手」",
            !panel.contains("size(width = 32.dp, height = 4.dp)"),
        )
        assertTrue("标题必须可空（视频信息面板不显示标题）", panel.contains("title: String?,"))
    }

    /** **视频信息里文件名只出现两次**（大标题 + 路径）。 */
    @Test
    fun videoInfoNameAppearsOnlyTwice() {
        val info = stripComments(
            File("src/main/java/com/guanlan/compare/ui/videoinfo/VideoInfoSheet.kt").readText(),
        )
        assertTrue(
            "不许再列「文件名」行（与大标题重复）；也不许再显示「视频信息」标题",
            !info.contains("\"文件名\" to video.displayName") && info.contains("title = null,"),
        )
    }

    /** 「显示内容」标签**自适应换行**：不写死每行几个。 */
    @Test
    fun displayFieldChipsWrapAdaptively() {
        val sheet = stripComments(
            File("src/main/java/com/guanlan/compare/feature/home/DisplayModeSheet.kt").readText(),
        )
        assertTrue("不许写死 maxItemsInEachRow（按标签实际宽度自适应）", !sheet.contains("maxItemsInEachRow"))
    }

    /** **设置页滚动内容也要给悬浮底栏留预留**（否则滑到底最后一条被胶囊压住）。 */
    @Test
    fun settingsContentReservesTheFloatingBar() {
        val settings = stripComments(
            File("src/main/java/com/guanlan/compare/ui/theme/SettingsDialog.kt").readText(),
        )
        assertTrue(
            "设置页滚动容器必须 .padding(bottom = contentBottomInset)",
            settings.contains(".padding(bottom = contentBottomInset)"),
        )
        val activity = stripComments(File("src/main/java/com/guanlan/compare/MainActivity.kt").readText())
        assertTrue(
            "宿主必须按底栏档传真实的预留量（玻璃档 = FloatingBarReserve，停靠档 0）",
            activity.contains("contentBottomInset = if (bottomBarStyle.isGlass)") &&
                activity.contains("FloatingBarReserve"),
        )
    }

    /** 历史页表头**不再自带 top 内边距**（页面已有 8dp，再叠一倍就比「视频」tab 低）。 */
    @Test
    fun historyHeaderStartsWithTheSameTopInsetAsOtherTabs() {
        val src = stripComments(home)
        assertTrue(
            "「对比会话」表头不许再写 top = 8.dp（否则比「视频」tab 首条内容低一倍）",
            !src.contains("Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 8.dp),"),
        )
    }

    /** **底栏共享药丸**（照参考 `FloatingBottomBar`）：一枚块在整条栏里跟手移动、松手弹簧落位。 */
    @Test
    fun bottomBarPillIsSharedAndFollowsTheFinger() {
        val src = stripComments(home)
        assertTrue(
            "药丸必须由整条栏画（pillFraction/pillWidthFraction），且两处调用点都让位",
            src.contains("pillFraction = { (pillIndex.value + 0.5f) / pillCount }") &&
                src.contains("pillWidthFraction = 1f / pillCount") &&
                (src.split("showOwnPill = false,").size - 1) == 2,
        )
        assertTrue(
            "拖动中必须 snapTo（弹簧会拖不动）；落位与外部切 tab 才走 BarPillSpring",
            src.contains("pillIndex.snapTo(") &&
                src.contains("settleBarPill(pillIndex, pillTarget, pillReducedMotion)") &&
                src.contains("settleBarPill(pillIndex, landed.toFloat(), pillReducedMotion)"),
        )
        val bar = stripComments(
            File("src/main/java/com/guanlan/compare/ui/glass/GlassBar.kt").readText(),
        )
        assertTrue(
            "药丸必须画在内容之下且不改布局（drawBehind）",
            bar.contains("BarPillIndicator(") && bar.contains("pillFraction: (() -> Float)? = null"),
        )
        assertTrue(
            "弹簧规格必须在 Motion.kt（规格唯一真源）",
            File("src/main/java/com/guanlan/compare/ui/theme/Motion.kt").readText()
                .contains("internal val BarPillSpring = spring<Float>(dampingRatio = 1f, stiffness = 300f)"),
        )
    }

    /** **全应用只有一处贴底提示宿主**（首页那处）：设置页靠首页把 state 传进来。 */
    @Test
    fun tipsRenderFromASingleHost() {
        // 对比工作台是**另一个整屏页面**（与首页不同屏），它自己的宿主不算分叉；
        // 要守的是「首页与设置页共用同一个宿主」。
        val homeSrc = stripComments(
            File("src/main/java/com/guanlan/compare/feature/home/HomeScreen.kt").readText(),
        )
        val settings = stripComments(
            File("src/main/java/com/guanlan/compare/ui/theme/SettingsDialog.kt").readText(),
        )
        assertEquals("首页必须恰好一处宿主", 1, homeSrc.split("TopLevelSnackbarHost(").size - 1)
        assertEquals(
            "设置页必须**零处**宿主（它收首页传进来的 state）",
            0,
            settings.split("TopLevelSnackbarHost(").size - 1,
        )
        assertTrue(
            "设置页必须收首页传进来的 state（形参声明在 SettingsScreen）",
            settings.contains("snackbarHostState: androidx.compose.material3.SnackbarHostState,"),
        )
    }

    /** **发新提示前先顶掉旧的**（M3 默认是排队：上一条走完才轮到下一条）。 */
    @Test
    fun tipsReplaceInsteadOfQueueing() {
        val snackbar = stripComments(
            File("src/main/java/com/guanlan/compare/ui/theme/TopLevelSnackbar.kt").readText(),
        )
        assertTrue(
            "helper 必须先把当前那条 dismiss 掉",
            snackbar.contains("internal suspend fun androidx.compose.material3.SnackbarHostState.showReplacing(") &&
                snackbar.contains("currentSnackbarData?.dismiss()"),
        )
        val main = File("src/main/java/com/guanlan/compare").walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .map { stripComments(it.readText()) }.toList()
        val raw = main.sumOf { src -> src.split("showSnackbar(").size - 1 }
        assertEquals(
            "`showSnackbar(` 只许出现在 helper 内部（业务侧一律走 showReplacing）",
            1,
            raw,
        )
    }

    /** 显示方式面板**自适应高度**：内容装得下就贴着内容收，不写死高度。 */
    @Test
    fun displayPanelWrapsItsContent() {
        val sheet = stripComments(
            File("src/main/java/com/guanlan/compare/feature/home/DisplayModeSheet.kt").readText(),
        )
        assertTrue(
            "不许再传 fixedHeight（写死高度会出现「内容全显示完了、下面空白还能滚」）",
            !sheet.contains("fixedHeight =") && sheet.contains("maxHeight ="),
        )
        val panel = stripComments(
            File("src/main/java/com/guanlan/compare/ui/glass/BottomPanel.kt").readText(),
        )
        assertTrue(
            "BottomPanel 的自适应档要能收上限（heightIn(max = maxHeight ?: …)）",
            panel.contains("Modifier.heightIn(max = maxHeight ?: 560.dp)"),
        )
        assertTrue(
            "内容区的滚动视口**不许写死高度**（写死会把面板传进来的上限架空 → 内容被截在视口外）",
            !panel.contains("Modifier.heightIn(max = 480.dp)") &&
                panel.contains("Modifier.heightIn(max = maxHeight ?: 480.dp)"),
        )
        assertTrue(
            "内容超出时必须给**底部渐隐**提示可滚（判据 canScrollForward）",
            panel.contains("scrollState.canScrollForward") &&
                panel.contains("Brush.verticalGradient"),
        )
    }

    /** 「全部会话」：顶栏不吃窗口 inset + 进出有淡入淡出。 */
    @Test
    fun allSessionsPageAlignsAndFades() {
        val src = stripComments(home)
        assertTrue(
            "该页现在是根层整窗页：顶栏用默认窗口 inset（不再归零）",
            !src.contains("windowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),"),
        )
        assertTrue(
            "进出与 tab 同一套：滑 1/14 屏宽 + 淡（用户 2026-10-19 拍板；原先只有淡入，观感是「直接淡出来」）",
            src.contains("slideInHorizontally(pageShift) { it / 14 }") &&
                src.contains("fadeIn(pageFade)"),
        )
        assertTrue(
            "退场期返回处理器必须让位，且与预测返回**按开关互斥**" +
                "（否则按返回打到正在离场的页面上，或一次手势被处理两次）",
            src.contains("BackHandler(enabled = active && !predictiveBackEnabled) { onDismiss() }"),
        )
        assertTrue(
            "底栏项不许带 ripple（反馈由共享药丸的移动承担）",
            src.contains("indication = null,"),
        )
    }

    /** 药丸画在**独立绘制节点**上（挂在玻璃表面同一节点会被着色层缓存 → 只会闪）。 */
    @Test
    fun barPillDrawsInItsOwnNode() {
        val bar = stripComments(
            File("src/main/java/com/guanlan/compare/ui/glass/GlassBar.kt").readText(),
        )
        assertTrue(
            "GlassCapsuleBar 必须把药丸交给 BarPillIndicator（独立节点），而不是自己 drawBehind",
            bar.contains("BarPillIndicator(") && !bar.contains("drawRoundRect("),
        )
    }

    /**
     * **页面级目的地（设置 / 全部会话）必须是根层整窗页**。
     *
     * 判据三件：①两页都在根 Box 层（`settingsPage` / `allSessionsPage` 两处 AnimatedVisibility）；
     * ②首页顶栏**不再让位**（让位会让内容区高度突变 → 进页面 UI 跳动）；
     * ③停靠档底栏在页面打开时画在**根层、页面之上**（否则被整窗页盖住看不见）。
     */
    @Test
    fun pageLevelDestinationsRenderFullWindowAtRoot() {
        val src = stripComments(home)
        assertTrue(
            "两页都必须在根层整窗渲染",
            src.contains("label = \"settingsPage\"") && src.contains("label = \"allSessionsPage\""),
        )
        assertTrue(
            "顶栏不许再为设置/全部会话让位（那是 UI 跳动的来源）",
            !src.contains("if (settingsOpen || showAllSessions) return@topBar") &&
                !src.contains("if (settingsOpen || allSessionsVisible) return@topBar"),
        )
        assertTrue(
            "停靠档底栏必须**恒在根层**、全应用只画一份：按 `pageLevelOpen` 在「Scaffold 槽」与" +
                "「根层」之间二选一，会让节点在切页面时被销毁重建、且与整窗页 180ms 淡出不同步 → " +
                "真机「从设置页切到别的底栏项，底栏先消失再突然出现」（用户 2026-10-18 报障）",
            !src.contains("if (pageLevelOpen && !floatingBar)") &&
                !src.contains("if (pageLevelOpen) {\n                        dockedBarSlot()"),
        )
        assertTrue(
            "底栏槽在页面打开时必须**留出等高 Spacer**（直接空掉会让内容区高度突变一个底栏高 → UI 跳动）",
            src.contains("Spacer(Modifier.height(BottomBarHeight).navigationBarsPadding())"),
        )
        assertTrue(
            "底栏只有一处实现、且只在一处调用（根层）：实测 dockedBarSlot() 出现 " +
                "${src.split("dockedBarSlot()").size - 1} 次",
            (src.split("dockedBarSlot()").size - 1) == 1,
        )
    }

    /** **根层底栏必须显式贴底**：Scaffold 的底栏槽会自动贴底，根 Box 不会。 */
    @Test
    fun rootLevelDockedBarIsBottomAligned() {
        val src = stripComments(home)
        assertTrue(
            "根层的 dockedBarSlot 必须包在 Box(contentAlignment = Alignment.BottomCenter) 里 —— " +
                "少了它底栏会摆到屏幕最上面、压住状态栏（用户报障，真机图 1255）",
            src.contains("contentAlignment = Alignment.BottomCenter) {") &&
                src.contains("dockedBarSlot()"),
        )
    }

    /** **解码方式改成下拉**：平时只显示当前值，点一下才弹选项（不再是分段选择器）。 */
    @Test
    fun decoderModeIsADropdownNotASegmentedControl() {
        val settings = stripComments(
            File("src/main/java/com/guanlan/compare/ui/theme/SettingsDialog.kt").readText(),
        )
        assertTrue(
            "解码方式必须走共用件（AppDropdownMenu + DropdownMenuItem）",
            settings.contains("AppDropdownMenu(") && settings.contains("DropdownMenuItem("),
        )
        assertTrue(
            "不许再用分段选择器渲染解码方式（所有选项摊在明面上 = 用户说的「展开」）",
            !settings.contains("ChoiceBlock(mode.label, selected = mode == decoderMode"),
        )
        assertTrue(
            "行内必须显示**当前值**（否则不知道现在用的是哪个）",
            settings.contains("decoderMode.label"),
        )
        assertTrue(
            "箭头必须是图标、不许再用字符（用户 2026-10-18：「不要用字符 ▾」）",
            settings.contains("Icons.Filled.ArrowDropDown") && !settings.contains("\"▾\""),
        )
        assertTrue(
            "当前项要用单选圈表达（参考图 1262）",
            settings.contains("RadioButton(selected = selected, onClick = null)"),
        )
        assertTrue(
            "菜单锚点必须**只包箭头**：`DropdownMenu` 锚的是父布局节点，放进整行 `fillMaxWidth` 的" +
                "容器里会从**行的左边缘**弹出（用户 2026-10-18 报「出现位置不跟随点击位置」）",
            !settings.contains("Box(Modifier.fillMaxWidth())") &&
                settings.indexOf("AppDropdownMenu(") > settings.indexOf("Icons.Filled.ArrowDropDown"),
        )
    }

    /**
     * 刷新反馈的**接线**：转圈跟着「正在重查」、内容淡入跟着「内容版本号」。
     *
     * 三件都是编译器管不到的：`libraryRefreshing` 置真了却没收、版本号在刷新结束时无条件 +1
     * （内容没变也闪一下）、淡入挂在 `state.videos` 的实例身份上（探测补帧率也会触发）。
     * 判据落在**行为函数**上：转圈两态与「不推走图标」由 `HomeShellTest` 量，这里只管线接没接。
     */
    @Test
    fun refreshFeedbackIsWiredToTheHostState() {
        val tab = stripComments(library)
        assertTrue(
            "内容淡入必须调用 Motion.kt 那枚函数（否则「淡入」只是写了个 Animatable）",
            tab.contains("refreshContentFadeIn(contentAlpha, contentFadeSpec)"),
        )
        assertTrue(
            "淡入必须只改透明度（子级滚动位置/行状态不受影响）",
            tab.contains("alpha = contentAlpha.value"),
        )
        assertTrue(
            "淡入的触发键必须是**内容版本号**，不是 videos 的实例身份",
            tab.contains("LaunchedEffect(state.contentRevision)"),
        )

        // ⚠ 必须判在 refreshLibrary 的**函数体**里：`libraryRefreshing = false` 在「未授权」
        // 那一支也有一份，整文件判会被它满足 —— 实测把成功路径那句删掉，整文件断言照样绿。
        val refresh = functionBody(stripComments(main), "refreshLibrary")
        assertTrue(
            "刷新开始要亮转圈（列表已在屏上时）",
            refresh.contains("libraryRefreshing = libraryVideos.isNotEmpty()"),
        )
        assertTrue(
            "刷新结束要收转圈（漏了就是一直转）",
            refresh.contains("libraryRefreshing = false"),
        )
        // ⚠ `libraryRefreshing = false` 在「未授权」那一支也有一份，`contains` 判不出
        // 「成功路径忘了收」这一态（实测：删掉成功路径那句，整函数断言照样绿）。
        // 故判**位置**：取最后一处（成功路径那句在 `libraryLoaded = true` 之后），
        // 删掉它之后 `lastIndexOf` 落到未授权那处、位置比 `libraryLoaded = true` 靠前 → 红。
        assertTrue(
            "转圈必须在**成功路径**上收（只写在未授权分支 = 刷新完一直转）",
            refresh.lastIndexOf("libraryRefreshing = false") > refresh.indexOf("libraryLoaded = true"),
        )
        assertTrue(
            "版本号只在内容**真的变了**时 +1（无条件 +1 = 内容没变也闪一下）",
            refresh.contains("if (changed) libraryContentRevision++"),
        )
    }

    /** 帧率显示项：懒读必须挂在**行**上（只对可见行）、结果必须进缓存。 */
    @Test
    fun frameRateIsProbedLazilyPerVisibleRowThroughTheCache() {
        val tab = stripComments(library)
        assertTrue(
            "帧率懒读必须在行里触发（LazyColumn 只组合可见行 = 只对可见行付这份代价）",
            tab.contains("loadLibraryFrameRate(context, video.uri, video.filePath)"),
        )
        assertTrue(
            "只在用户开了「帧率」显示项时才读（否则每行都白开一次容器）",
            tab.contains("val wantsFrameRate = LibraryDisplayField.FRAME_RATE in fields"),
        )
        assertTrue(
            "查询必须白拿 CAPTURE_FRAMERATE（能拿到就不用开容器）",
            stripComments(query).contains("add(MediaStore.MediaColumns.CAPTURE_FRAMERATE)"),
        )
    }

    /**
     * 全仓下拉菜单**只走共用件**：观感（16dp 圆角 + 宽度策略）只写一处。
     *
     * 为什么必须有：8 处各写一遍时改观感要改 8 遍 —— 2026-10-18 之前解码方式正是漏了锚点那一条，
     * 其余 7 处各写各的、没人保证一致。
     */
    @Test
    fun allDropdownMenusGoThroughTheSharedComponent() {
        val offenders = File("src/main/java/com/guanlan/compare")
            .walkTopDown()
            .filter { it.isFile && it.extension == "kt" && it.name != "AppDropdownMenu.kt" }
            .filter { file ->
                Regex("(^|[^A-Za-z])DropdownMenu\\(").containsMatchIn(stripComments(file.readText()))
            }
            .map { it.name }
            .toList()
        assertTrue(
            "裸 `DropdownMenu(` 只允许出现在共用件里，实测这些文件还在自己建：$offenders",
            offenders.isEmpty(),
        )
        val shared = stripComments(
            File("src/main/java/com/guanlan/compare/ui/AppDropdownMenu.kt").readText(),
        )
        assertTrue(
            "共用件必须钉住圆角与宽度策略（16dp 圆角 + 随内容自适应 + 窄屏上限）",
            shared.contains("shape = MaterialTheme.shapes.large") &&
                shared.contains("widthIn(min = MinMenuWidth, max = maxWidth)"),
        )
    }

    /**
     * 转圈**最短可见 500ms** 的接线。
     *
     * 两态（快查询要补、慢查询不补）由 `RefreshMotionTest` 量；这里只判「宿主真的用了它，
     * 且延迟后复核代际」—— 少了复核，期间又发起一次刷新时，旧的那次会把新的转圈关掉。
     */
    @Test
    fun refreshIndicatorHoldsForAMinimumVisibleDuration() {
        val body = functionBody(stripComments(main), "refreshLibrary")
        assertTrue(
            "必须按「已用时长」补足最短可见时长，而不是恒 delay(500)（慢库上白等半秒）",
            body.contains("refreshIndicatorRemainingMs("),
        )
        assertTrue(
            "补足时长必须真的延迟，且延迟后**复核代际**再关转圈",
            body.contains("if (holdMs > 0) delay(holdMs)") &&
                body.contains("if (generation == libraryQueryGeneration) libraryRefreshing = false"),
        )
    }

    /** 视频行增删要有动画：新增那一行自己淡入，而不是整块换掉（用户 2026-10-18 报「硬插入」）。 */
    @Test
    fun videoRowsAnimateTheirInsertion() {
        val code = stripComments(library)
        assertTrue(
            "列表与网格的 item 都要挂 `animateItem`（只挂一处的话另一种视图下新增行仍是硬插入）",
            Regex("Modifier\\.animateItem\\(\\)").findAll(code).count() >= 2,
        )
        assertTrue(
            "减动效时不挂（常驻位移动画会让首帧测量与增删多跑一段）",
            code.contains("val reducedMotion = rememberReducedMotion()") &&
                code.contains("if (reducedMotion) Modifier else Modifier.animateItem()"),
        )
    }

    /**
     * 下拉菜单的右边距：**只在会贴边时才左移**（用户 2026-10-19 拍板）。
     *
     * 根因：M3 把菜单左边缘对齐触发件、只有溢出才夹紧 —— 「刚好放得下」那一档会右边缘压屏幕边
     * （倍速菜单贴边，而同一套的 ⋮ 菜单因溢出被夹紧反而有边距）。位移量是纯函数 `menuShiftPx`，
     * 两态由 `AppDropdownMenuShiftTest` 机器判；这里只钉「接线」：量锚点 + 量内容宽 + 用位移量。
     * 反向验证：把 `offset` 改回固定 `-MenuEdgeMargin`（恒移）实测变红。
     */
    @Test
    fun dropdownMenusKeepAScreenEdgeMarginOnlyWhenNeeded() {
        val shared = stripComments(
            File("src/main/java/com/guanlan/compare/ui/AppDropdownMenu.kt").readText(),
        )
        assertTrue(
            "菜单必须走**自定义定位器**：位置在布局前算好，不做「先画出来再测量补偿」" +
                "（那种做法会有首帧跳动与「第一次≠第二次」）",
            shared.contains("Popup(") &&
                shared.contains("popupPositionProvider = remember(edgeMarginPx, gapPx)") &&
                shared.contains(": PopupPositionProvider"),
        )
        assertTrue(
            "两侧都必须留 16dp（M3 贴窗口那档是 0，正是「菜单贴边」的来源）",
            shared.contains("startAligned.coerceIn(margin, upper)") &&
                shared.contains("internal val MenuEdgeMargin = 16.dp"),
        )
        assertTrue(
            "候选顺序必须与 M3 一致：start 对齐 → end 对齐 → 贴窗口（只是贴窗口时留边距）",
            shared.contains("val startAligned =") && !shared.contains("val endAligned ="),
        )
        assertTrue(
            "🚫 不得退回「测量菜单位置再补位移」：那套已证伪（真机多推 16dp、两次位置不同）",
            !shared.contains("positionOnScreen") && !shared.contains("menuShiftPx"),
        )
        assertTrue(
            "进场动画只能改**绘制层**（graphicsLayer 的 scale/alpha）：用 AnimatedVisibility 之类" +
                "会改变「是否参与布局」，首帧 Popup 量到的尺寸就不是最终尺寸 → 位置被重算一次" +
                "（真机 2026-10-20 报「边框跳动」）",
            !shared.contains("AnimatedVisibility") &&
                shared.contains("updateTransition(expandedState") &&
                shared.contains("this.alpha = alpha"),
        )
        assertTrue(
            "🚫 不得再动**缩放**：带阴影的卡片缩放时阴影逐帧重算，边框会闪" +
                "（真机 2026-10-20 实测：关掉系统动画就不闪）",
            !shared.contains("scaleX =") && !shared.contains("MenuClosedScale"),
        )
        assertTrue(
            "展开必须是**卡片真长高**（用户选定方案 B）：外层定高盒子把 Popup 撑住、内层卡片高度做动画，" +
                "这样圆角与阴影全程跟着卡片，而窗口尺寸恒定、定位不会被每帧重算",
            shared.contains("SubcomposeLayout") &&
                shared.contains("fullHeightPx * reveal") &&
                shared.contains("internal class MenuPlacement") &&
                !shared.contains("clipRect("),
        )
    }

    /**
     * 从页面级目的地切回 tab 时，**tab 内容不参与动画**（用户 2026-10-19 报「收藏页闪一下」）。
     *
     * 根因：关页面与切 tab 同帧发生，页面退场（滑+淡）与内容进场（滑+淡）同跑，两层同时半透明
     * → 底下的页"透"出来再变实。判据落在**接线**上：切 tab 时置标记、transitionSpec 走 snap、切完复位。
     * 反向验证：把 `snapTabSwitch = settingsOpen || showAllSessions` 删掉实测变红。
     */
    @Test
    fun tabSwitchUnderAPageLevelDestinationDoesNotAnimate() {
        val src = stripComments(home)
        assertTrue(
            "切 tab 时必须记下「从页面级目的地切回来」这件事（其余切换记为 null = 正常滑入）",
            src.contains("tabSwitchGate.snapForTab = if (settingsOpen || showAllSessions) tab else null"),
        )
        assertTrue(
            "该标记命中目标 tab 时 transitionSpec 必须走 snap（不是 EnterTransition.None：零动画下过渡永不结束）",
            src.contains("val snapThisSwitch = tabSwitchGate.snapForTab == targetState") &&
                src.contains("fadeIn(snap()) togetherWith fadeOut(snap())"),
        )
        assertTrue(
            "判据**不得消耗**标记：`AnimatedContent` 过渡期间每次重组都会重算 transitionSpec 并采用最后一次，" +
                "「读一次即清」会让后续求值退回滑入（实测：第一次 true、之后两次 false，动画照旧）",
            !src.contains("tabSwitchGate.snapForTab = null\n                            ") &&
                src.contains("var snapForTab: HomeTab? = null"),
        )
        assertTrue(
            "也不能用 `LaunchedEffect(activeTab)` 复位：它比 transitionSpec 先组合、先执行，会提前清掉标记",
            !src.contains("LaunchedEffect(activeTab) { snapTabSwitch = false }"),
        )
    }

    /**
     * 页面级目的地（设置 / 全部会话）的进出必须与 tab 同一套：**滑 1/14 屏宽 + 淡**。
     *
     * 原来只有 `fadeIn/fadeOut`，观感是「直接淡出来」、没有方向感（用户 2026-10-19 报
     * 「底栏其他页切换到设置页没有平移动画」）。反向验证：把 enter 改回纯 `fadeIn` 实测变红。
     */
    @Test
    fun pageLevelDestinationsSlideInLikeTabs() {
        val src = stripComments(home)
        assertTrue(
            "两个页面都要滑入（只改设置页的话同族两页动效不一致）",
            Regex("slideInHorizontally\\(pageShift\\) \\{ it / 14 \\}").findAll(src).count() == 2,
        )
        assertTrue(
            "退场要原路滑出（否则是「淡出 + 底下内容原地出现」，没有回退的方向感）",
            Regex("slideOutHorizontally\\(pageShift\\) \\{ it / 14 \\}").findAll(src).count() == 2,
        )
        assertTrue(
            "规格必须在组合期取好（`enter`/`exit` 不是 @Composable，里面取会编译不过）",
            src.contains("val pageShift = rememberContentShiftSpec()") &&
                src.contains("val pageFade = rememberContentSwitchSpec()"),
        )
    }

    /**
     * 「关于」里必须显示**内部版本号**（短提交 + 提交时间）。
     *
     * 排障时「你装的是哪个包」只能靠这个答 —— 之前靠包文件时间戳推断，来回确认三轮都没落地
     * （用户明确要求加这一行）。字段必须由构建脚本注入，不是手写死字符串。
     */
    @Test
    fun aboutShowsTheInternalBuildId() {
        val settings = stripComments(
            File("src/main/java/com/guanlan/compare/ui/theme/SettingsDialog.kt").readText(),
        )
        assertTrue(
            "版本行必须拼上 BuildConfig 里的内部版本号",
            settings.contains("BuildConfig.GIT_HASH") && settings.contains("BuildConfig.GIT_TIME"),
        )
        val gradle = File("build.gradle.kts").readText()
        assertTrue(
            "内部版本号必须由构建脚本注入（手写死字符串就失去「区分包」的意义）",
            gradle.contains("buildConfigField(\"String\", \"GIT_HASH\"") &&
                gradle.contains("buildConfigField(\"String\", \"GIT_TIME\""),
        )
    }

    /**
     * 菜单动效档位：设置页可切、宿主下发、全仓 8 处菜单都跟着变。
     *
     * 判据落在这三件编译器管不到的事上：① 宿主真的把档位 provide 给 `LocalMenuMotion`
     * （否则设置改了但菜单不跟着变）；② 设置页那行真的把选择回调出去并写进 prefs；
     * ③ 退场时长 = 展开 × 0.6（用户拍板 3A，防止 920ms 展开配 920ms 收回）。
     */
    @Test
    fun menuMotionIsASettingThatReachesEveryMenu() {
        val main = stripComments(File("src/main/java/com/guanlan/compare/MainActivity.kt").readText())
        val menu = stripComments(
            File("src/main/java/com/guanlan/compare/ui/AppDropdownMenu.kt").readText(),
        )
        assertTrue(
            "菜单必须**直接读** MenuMotionState.current：CompositionLocal 的默认值只求值一次并缓存，" +
                "改了设置菜单拿到的还是旧档位（真机 2026-10-22 报「切换没用」）",
            menu.contains("val motion = MenuMotionState.current") &&
                !menu.contains("LocalMenuMotion.current"),
        )
        assertTrue(
            "高度必须**每次展开只量一次**：动画期间不得写状态（真机 2026-10-23 录屏实测" +
                "「内容每约 280ms 掉一帧」＝写状态→重组→再测量打转，画出空卡片）；" +
                "且**绝不清零**（清零那一帧 Popup 窗口塌成 0 高，连续开关必闪）",
            menu.contains("if (pendingMeasure && h > 0)") &&
                menu.contains("LaunchedEffect(expanded) { if (expanded) pendingMeasure = true }") &&
                // 写入必须包在 pendingMeasure 里（每次展开最多一次），且绝不清零
                menu.contains("pendingMeasure = false") &&
                !menu.contains("fullHeightPx = 0"),
        )
        assertTrue(
            "Popup 不能靠 `currentState/targetState` 决定存活：中途打断时两者同时为 false，" +
                "Popup 会被当场销毁又重建（窗口空白一帧）。必须自己记 keepAlive，等收回动画归零才销毁",
            menu.contains("var keepAlive by remember { mutableStateOf(expanded) }") &&
                menu.contains("reveal <= 0.001f") &&
                !menu.contains("if (!expandedState.currentState && !expandedState.targetState) return"),
        )
        assertTrue(
            "收回时 alpha 不得抢跑：必须跟缩回同一条规格，否则 80ms 就淡没了、看不到高度在缩",
            menu.contains("if (targetState) fadeSpec else exitSpec"),
        )
        assertTrue(
            "宿主必须把档位下发到菜单侧（8 处调用点才不用各自传参）。" +
                "走 MenuMotionState 而不是 CompositionLocalProvider：后者要在主题外再包一层 lambda，" +
                "会撞 SettingsOverlayPlacementTest 的「前缀未闭合块数」判据（那枚门守的是真机报过的" +
                "「项目库页打不开设置」）",
            main.contains("MenuMotionState.current = menuMotion") &&
                main.contains("MenuMotionState.current = chosen"),
        )
        assertTrue(
            "改档必须落盘（否则重启就回落默认）",
            main.contains("MenuMotion.PREF_KEY") && main.contains("putString("),
        )
        val settings = stripComments(
            File("src/main/java/com/guanlan/compare/ui/theme/SettingsDialog.kt").readText(),
        )
        assertTrue(
            "设置页必须能用（那一行存在且有单选圈）",
            settings.contains("菜单动效") &&
                settings.contains("MenuMotion.entries.forEach") &&
                settings.contains("onMenuMotionChange(option)"),
        )
        val motion = stripComments(
            File("src/main/java/com/guanlan/compare/ui/MenuMotion.kt").readText(),
        )
        assertTrue(
            "收回：标准档 0.7×（参考 App 实测），其余 0.6×（用户拍板 3A）",
            motion.contains("(enterMs * 7) / 10") && motion.contains("(enterMs * 6) / 10"),
        )
        assertTrue(
            "档位必须覆盖 4 效果 × 640ms + 标准 420ms + 关闭，且**不再有 920ms**（被 420 替掉）",
            listOf("两段式 · 640ms", "落位 · 640ms", "滑入 · 640ms", "逐项浮现 · 640ms",
                "标准 · 420ms", "关闭（瞬开）").all { motion.contains(it) } &&
                !motion.contains("920"),
        )
        assertTrue(
            "默认档必须是标准 420ms（参考 App 的原样）",
            motion.contains("val DEFAULT = STANDARD_420"),
        )
    }

    /** 「返回预测」独立成卡：不再混在播放器手势那一串开关里（用户 2026-10-18 拍板）。 */
    @Test
    fun predictiveBackLivesInItsOwnCard() {
        val settings = stripComments(
            File("src/main/java/com/guanlan/compare/ui/theme/SettingsDialog.kt").readText(),
        )
        assertFalse(
            "「返回预测」不得再作为 Triple 混进手势开关列表",
            settings.contains("Triple(\"返回预测\""),
        )
        assertTrue(
            "它必须单独渲染成一行只含自己的段（四角全圆的小卡）",
            settings.contains("\"返回预测\",") &&
                settings.indexOf("\"返回预测\",") > settings.indexOf("SettingsSegment(index = 0, count = 1) {"),
        )
    }
}
