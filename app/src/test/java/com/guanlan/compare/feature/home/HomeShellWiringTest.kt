package com.guanlan.compare.feature.home

import com.guanlan.compare.functionBody
import com.guanlan.compare.stripComments
import com.guanlan.compare.ui.theme.destinationSwitchDurationMs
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
        // 必须判在**函数体内**：`openedFolderPath == departure` 这句话在预测返回的取消分支里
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
            home.contains("val contentBottomInset = if (dockBlocked) 0.dp else if (floatingBar) FloatingBarReserve else 0.dp"),
        )
        assertTrue(
            "留白高度必须由**胶囊高度**算出（写死数字会在胶囊改高后错位）；" +
                "定义已移到共用件 ui/glass/GlassBar.kt（设置页也要用同一份）",
            File("src/main/java/com/guanlan/compare/ui/glass/GlassBar.kt").readText()
                .contains("internal val FloatingBarReserve: Dp = CapsuleBarHeight + 32.dp"),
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
            home.contains("val pagePadding = libraryContentPadding(bottomInset, topInset = 0.dp)") &&
                home.contains("contentPadding = pagePadding,"),
        )
    }

    @Test
    fun tabScrollStateSurvivesSwitching() {
        assertTrue(
            "两个 tab 各自的 saveable 状态必须托管（分支销毁会连注册一起摘掉，切回来滚动位置归零）。" +
                "⑩ 起 tab 内容是 Crossfade 的一层，托管键是**该层的参数**（tab）而不是 activeTab —— " +
                "所以判「每层都按自己的键托管」，不写死变量名（写死会被正确重构挡红）",
            home.contains("state = pagerState,") && home.contains("SaveableStateProvider(tab)"),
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
    fun thumbnailAttributionUsesUnifiedCache() {
        assertTrue(
            "缩略图缓存已统一为 LibraryThumbnailCache 一份，内存归因只报它；旧的 " +
                "feature.home.ThumbnailCache 已删除，不得再出现。" +
                "实测：$export",
            export.contains("media.library.LibraryThumbnailCache.byteCount()") &&
                !export.contains("feature.home.ThumbnailCache.byteCount()"),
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
        // 两个档位两种做法（2026-11-15）：
        // - MD3 停靠档：`NavigationBar` 与胶囊 `Surface` 是两种外壳，按 `if (selecting)` 直接换；
        // - 胶囊档：外壳 `GlassCapsuleBar` 常驻，里面那行用 `AnimatedContent` 换（`SelectionDockContent`），
        //   外壳不再销毁重建 → 投影与材质不参与动画。
        assertEquals(
            "MD3 停靠档靠 if (selecting) 换外壳，选择栏只应出现这一处",
            1,
            Regex("SelectionDock\\(").findAll(home).count(),
        )
        assertEquals(
            "胶囊档的选择态内容必须画在同一个 `GlassCapsuleBar` 里（不是第二个外壳）",
            1,
            Regex("SelectionDockContent\\(").findAll(home).count(),
        )
        assertEquals(
            "胶囊档换内容走 `targetState = selecting`",
            1,
            Regex("targetState = selecting,").findAll(home).count(),
        )
        assertEquals(
            "MD3 档仍按 `if (selecting)` 直接换（不许交叉淡化：交叠两个外壳会让投影从 0 涨上来）",
            1,
            Regex("if \\(selecting\\) \\{").findAll(home).count(),
        )
        assertTrue(
            "选择栏与底栏必须共用同一个档位（两处档位不同，切进/切出会看到两种材质闪一下）",
            home.split("style = bottomBarStyle,").size - 1 >= 2,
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
            // 必须判**函数体内的调用**：只判 `main.contains("syncAllFilesAccess()")` 会被
            // 那句 `private fun syncAllFilesAccess() {` 的定义本身命中 —— 「定义了却没人调用」
            // 正好是这条要防的那一态（反向实验证实过：摘掉 onResume 里的调用，旧写法照样绿）。
            functionBody(main, "onResume").contains("syncAllFilesAccess()") &&
                main.contains("private fun syncAllFilesAccess()"),
        )
        // 2026-11-17：常驻提示条已删（用户要求去掉「查到 N 个隐藏视频」），
        // 「所有文件访问」的出口迁到顶栏溢出菜单。三条判据缺一不可：
        // ① 菜单里真有这一项；② 它只在未授权时出现；③ 点击真的回调宿主。
        assertTrue(
            "未授权时顶栏溢出菜单必须给出授权入口（隐藏目录的前提权限，缺了它开关看起来永远是坏的）",
            library.contains("授予「所有文件访问」…"),
        )
        assertTrue(
            "入口必须挂在「未授权」分支上：已授权还显示，就是一个点了没反应的菜单项",
            library.contains("if (!state.allFilesAccess) {"),
        )
        assertTrue(
            "菜单项必须真的回调宿主（不是只有文案）",
            library.contains("callbacks.onRequestAllFilesAccess()"),
        )
        assertTrue(
            "宿主必须把回调接上（否则点了没反应）",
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
            "只在「一条都没有、且还没成功加载过」时亮骨架：缓存播种出列表之后再闪骨架是倒退；" +
                "把列表删空（乐观移除后库里真的空了）也不算首屏，同样不该再闪骨架",
            functionBody(main, "refreshLibrary")
                .contains("if (libraryVideos.isEmpty() && !libraryLoaded) libraryLoading = true"),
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
        val homeCode = stripComments(home)
        assertTrue(
            "范围页由**首页的容器**渲染（它是设置页之上的一层，必须与底页同宿主）；" +
                "`ui/theme` 只负责设置页自己，不反向依赖 feature/home",
            homeCode.contains("FolderScopePage(") && !mainCode.contains("FolderScopePage("),
        )
        assertTrue(
            "宿主（MainActivity）必须把范围页的数据与回调打成请求交给首页",
            mainCode.contains("FolderScopeRequest(") && mainCode.contains("onDismissFolderScope = {"),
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
            "tab 内容切换要带方向感：走 `HorizontalPager` + `destinationPagerSpec`\n" +
                "（`Crossfade` 表达不了方向；方向由目的地序号决定，与底栏选中块的滑入同源。\n" +
                "2026-11-17 用户定「底栏连按换成 pager」：固定时长的 AnimatedContent 在转场中途改目标时\n" +
                "从当前进度起步、时长不变 → 剩余距离越短越快，读成「连按两次第二次更快」）",
            code.contains("HorizontalPager(") && code.contains("destinationPagerSpec(") &&
                motionCode.contains("internal fun destinationPagerSpec(") &&
                motionCode.contains("if (reducedMotion) {"),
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
        assertEquals(
            "内容区只能有一台 pager（三 tab + 设置共用）",
            1,
            Regex("HorizontalPager\\(").findAll(code).count(),
        )
        // 底栏 ↔ 选择栏**不做交叠**：交叠的是两个不同的外壳，胶囊投影只能跟着 alpha 从 0 涨上来
        // = 用户 2026-11-13 报的「四周阴影闪一下」。相邻两态同位同尺寸，直接换。
        assertEquals("底栏换场不许再做 Crossfade", 0, Regex("label = \"homeDockedBar\"").findAll(code).count())
        assertEquals("悬浮底栏换场不许再做 Crossfade", 0, Regex("label = \"homeFloatingBar\"").findAll(code).count())
        // 2026-11-15 起反过来：外壳（`GlassCapsuleBar`）常驻，里面那行用 `AnimatedContent` 换 ——
        // 外壳不再销毁重建，投影与材质不参与动画，所以可以给它一次短促的淡 + 上移。
        assertTrue(
            "悬浮底栏的导航行与选择行必须换在**同一个外壳**里（`barContentSwitch`），" +
                "不许再按 `if (selecting)` 各建一个外壳（那样投影只能靠不做交叠藏）",
            code.contains("label = \"barContentSwitch\"") &&
                // 胶囊档只许有一个外壳：`GlassCapsuleBar(` 全文件一处，换的只是它里面的内容
                Regex("GlassCapsuleBar\\(").findAll(code).count() == 1,
        )
        assertEquals(
            "浏览模式三档切换要包 Crossfade",
            1,
            Regex("label = \"libraryContentMode\"").findAll(lib).count(),
        )
        // 顶栏三形态**不许**用 `Crossfade` 跨普通态切：普通态画在页面里、选择/搜索态画在 Scaffold 槽里，
        // 淡出那 180ms 里两层同时在场 → 页面被顶下去再弹回来（用户 2026-11-02 报「取消选中后标题下移又恢复」）。
        assertEquals("顶栏三形态不许再包 Crossfade（跨层切换必须瞬时）", 0, Regex("label = \"homeTopBar\"").findAll(code).count())
        // 2026-11-15 起：三种形态在**同一条**带子里换内容 —— 根治用户报的「选中态太顶部、还是覆盖状态」。
        // 判据从「不许跨层淡入淡出」升级成「只许有一条外壳」：外壳是一处声明 + 两处调用
        // （tab 分支一条；全部会话页的带子槽复用同一件，标题/返回键是它自己的槽位参数）。
        // 选择/搜索态若再叠一层，`modalTopBar` 那两条 assertFalse 会先红。
        assertEquals(
            "顶栏只许有一条外壳（`HomeTopBar`：一处声明 + tab 分支与全部会话页各一处调用）：" +
                "多一条就是把选择/搜索态又叠在页面之上",
            3,
            Regex("HomeTopBar\\(").findAll(code).count(),
        )
        assertFalse(
            "模态顶栏那层覆盖 AnimatedContent 必须已删除（它就是「覆盖状态」的成因）",
            code.contains("label = \"modalTopBar\"") || code.contains("if (mode != HomeTopBarMode.NORMAL)"),
        )
        assertEquals(
            "剩下的淡入淡出（浏览模式三档）仍走那枚减动效感知的共用规格；" +
                "tab 走自己的整页横移规格、页面级目的地走宿主的整屏滑（见下一条门）",
            // 停靠底栏换场 2026-11-14 退出 Crossfade（交叠两个外壳 → 投影从 0 涨上来 = 闪）。
            // 2026-11-16 起共 2 处，全部只从这里取规格、不另抄时长：
            // ①浏览模式三档（视频库）；②页头标题槽（普通/选择/搜索三态换内容）。
            // 悬浮底栏内容槽改用 `rememberBarContentSwap()`：它要的是「先退后进」的串行两段，
            // 不是这枚「同时进同时出」的 180ms 规格（见 `theBottomBarSwapsItsContentOneAfterTheOther`）。
            2,
            // 按**调用**计数而不是按 `animationSpec = ` 前缀：这些规格必须在组合期取好
            // 再交给 `AnimatedContent` 的 `transitionSpec`（那个 lambda 不是 @Composable）。
            Regex("rememberContentSwitchSpec\\(\\)").findAll(code + lib).count(),
        )
        assertTrue(
            "树形展开/折叠要挂 animateItem，且减动效时整条不挂",
            treeCode.contains("if (reducedMotion) Modifier else Modifier.animateItem()"),
        )
    }

    /**
     * 底栏「换内容」（tab 行 ↔ 选择行）必须**串行**：旧内容退完，新内容才进。
     *
     * 挡的是 2026-11-16 用户报的「选择态底栏出现的视频标题会闪一下」：进出同时跑时，
     * 四个 tab 标签与视频 chip 挤在同一个 64dp 里同时在场、还各自反向移 4dp —— 画面就是叠字抖一下。
     * 串行之后任何时刻只有一行字，代价只是总时长从 180ms 变成 160ms。
     */
    @Test
    fun theBottomBarSwapsItsContentOneAfterTheOther() {
        val code = stripComments(home)
        val motionCode = stripComments(File("src/main/java/com/guanlan/compare/ui/theme/Motion.kt").readText())
        assertTrue(
            "两段各 80ms，且只在 Motion.kt 里定（运动唯一真源）",
            motionCode.contains("internal const val BarContentSwapMs = 80"),
        )
        assertEquals(
            "进场淡入与出场淡出必须**同时起跑**（纯交叉淡入淡出，任何 delay 都不许有）：\n" +
                "任一 delay 都会让交接帧的**总不透明度**掉一截（旧行淡到一半、新行还没起），人眼即读成闪一下\n" +
                "（用户 2026-11-18 第 5 次报）。交叠本身不会重演停靠档的投影闪（外壳/采样恒定）",
            0,
            Regex("delayMillis").findAll(motionCode).count(),
        )
        assertTrue(
            "规格都从同一处取，不许在 HomeScreen 里另写 tween",
            code.contains("val barSwap = rememberBarContentSwap()") &&
                !code.contains("tween(BarContentSwapMs"),
        )
        assertTrue(
            "换内容只做淡入淡出（同一 64dp 内凭空出现的新标题不做任何位移）",
            code.contains("fadeIn(barSwap.inFade).togetherWith(fadeOut(barSwap.outFade))"),
        )
        assertFalse(
            "🚫 换内容不要纵向位移：slideIn/OutVertically 会把刚出现的标题逐帧上移 3~4dp，读成抖一下",
            code.contains("slideInVertically(barSwap.inSlide)") ||
                code.contains("slideOutVertically(barSwap.outSlide)"),
        )
        assertFalse(
            "🚫 别再用那枚「同时进同时出」的 180ms 共用规格：它就是叠字的来源",
            code.contains("barContentFade") || code.contains("barContentSlide"),
        )
    }

    /**
     * 底栏 tab 切换 = **整页横移、两层都不淡化**（2026-10-31 定形态，2026-11-01 去掉旧页淡化；
     * 2026-11-17 用户定「底栏连按换成 pager」—— 位移机制由 `AnimatedContent` 换成 `HorizontalPager`）。
     *
     * 为什么必须落成门：
     * ① 改前是「位移 1/14 屏宽（约 26px）+ 交叉淡化」——屏幕上几乎看不出在动，读成「瞬间换完」，
     *   把时长从 180 调到 240 也读不出来（用户在稿页上试三档都嫌快）。差别在**位移量**；
     * ② 旧页「压暗」曾被写成 `fadeOut(targetAlpha = 0.55f)`，半透明旧页透出窗口底色，
     *   真机上读成幽灵/发白。两处都只有"看着不对"，没有编译错也没有崩溃，故只能靠源码门守住；
     * ③ pager 改造后新增一条：**不许把固定总时长的写法带回来**（`DestinationSlideDurationMs`
     *   直接当总时长用，就又回到「连按两次第二次更快」）。
     */
    @Test
    fun tabSwitchingMovesWholePagesWithoutFading() {
        val code = stripComments(home)
        val motionCode = stripComments(File("src/main/java/com/guanlan/compare/ui/theme/Motion.kt").readText())
        val hostCode = stripComments(
            File("src/main/java/com/guanlan/compare/navigation/PredictivePageBackHost.kt").readText(),
        )
        val backMotionCode = stripComments(
            File("src/main/java/com/guanlan/compare/navigation/PredictiveBackMotion.kt").readText(),
        )
        assertTrue(
            "位移必须由 pager 的整页滚动完成（`HorizontalPager` + `animateScrollBy` 连续滚动）：\n" +
                "`animateScrollToPage` 在页距 ≥3 时内部「snap 到相邻页再短滑一格」（Foundation 的\n" +
                "MaxPagesForAnimateScroll=3），两端 tab 互切时中间页从不滑过 —— 用户 2026-11-18 报\n" +
                "「中途只出现目标附近一个 tab 的画面，不完整」；连续滚动没有页数上限。\n" +
                "`AnimatedContent` 的固定时长是「连按两次第二次更快」的病根（用户 2026-11-17 定换 pager）",
            code.contains("HorizontalPager(") &&
                code.contains("pagerState.animateScrollBy(") &&
                !code.contains("label = \"homeTabContent\""),
        )
        assertFalse(
            "位移回到 1/14 屏宽就又是「瞬间换完」",
            code.contains("shift * w / 14"),
        )
        assertFalse(
            "旧页退场不许叠淡化：半透明旧页会透出窗口底色，真机上读成幽灵/发白",
            code.contains("fadeOut(tabFade") || code.contains("TabSwitchExitAlpha"),
        )
        assertTrue(
            "整屏位移必须裁边，否则滑入中的页面会画到顶栏/底栏那圈 inset 上",
            code.contains("Modifier.fillMaxSize().clipToBounds()"),
        )
        assertTrue(
            "时长与曲线只能在 Motion.kt 里定（运动唯一真源）：`100×页距+100` + 标准曲线 `cubic-bezier(.4,0,.2,1)`。\n" +
                "照抄 Only Player `RootNavigationState.animateTo`，不让跨页数线性变慢（用户 2026-11-17 报「边上 tab 很慢」）",
            motionCode.contains("internal const val DestinationSlideBaseMs = 100") &&
                motionCode.contains("CubicBezierEasing(0.4f, 0f, 0.2f, 1f)") &&
                motionCode.contains("DestinationSlideBaseMs * pageDistance + DestinationSlideBaseMs"),
        )
        assertTrue(
            "页距必须 `coerceAtLeast(2)`（相邻页也按 2 页算，压平 1→2 突变），不是按剩余页数线性叠加：\n" +
                "线性叠加会让视频↔设置跨 3 页变 1200ms，正是用户报的「两个边上 tab 很慢」",
            motionCode.contains("abs(remainingPages).roundToInt().coerceAtLeast(2)"),
        )
        // 值门（能区分两态）：相邻/跨 2 页都 300ms、跨 3 页 400ms；旧的线性写法跨 3 页会是 1200ms。
        assertEquals(300, destinationSwitchDurationMs(1f))
        assertEquals(300, destinationSwitchDurationMs(2f))
        assertEquals(400, destinationSwitchDurationMs(3f))
        assertEquals(300, destinationSwitchDurationMs(0f))
        assertTrue(
            "设置与 tab 必须用**同一个**规格函数（不是两处各抄一份数字）：\n" +
                "设置是内容区的一个目的地，进出场由 `destinationPagerSpec()` 一并提供",
            code.contains("destinationPagerSpec(") &&
                !hostCode.contains("destinationInterpolator") &&
                !backMotionCode.contains("PathInterpolator(0.4f, 0f, 0.2f, 1f)"),
        )
        assertFalse(
            "压暗档已随淡化一起去掉，别留在 Motion.kt 里当摆设（留着就会被下一个人当规格用）",
            motionCode.contains("TabSwitchExitAlpha") || motionCode.contains("TabSwitchFadeSpec"),
        )
        assertTrue(
            "减动效一律 snap（纪律同其它规格）",
            motionCode.contains("if (reducedMotion) {") && motionCode.contains("snap()"),
        )
    }

    /**
     * 全部会话页的行尾入口与其它三个列表页**同形**：⋮ + 共用下拉菜单，不再长按开底部弹层。
     *
     * 用户 2026-10-31 拍板「播放图标也统一为更多按钮、长按不保留」。改前的 ▶ 是纯装饰、点了没反应，
     * 重命名/删除只能靠长按 —— 同一件事在四个列表页里有两种手势、两种观感。
     */
    @Test
    fun theSessionRowOffersTheSameOverflowMenuAsOtherLists() {
        val code = stripComments(home)
        val row = code.substringAfter("private fun ProjectRow(").substringBefore("private fun ProjectThumbnail(")
        assertTrue(
            "行尾必须是 ⋮（原来是一枚点了没反应的 ▶）",
            row.contains("Icons.Default.MoreVert") && row.contains("\"更多操作\""),
        )
        assertTrue(
            "菜单必须走共用件 AppDropdownMenu（裸 DropdownMenu 由 allDropdownMenusGoThroughTheSharedComponent 挡）",
            row.contains("AppDropdownMenu(expanded = menuExpanded"),
        )
        assertTrue(
            "重命名与删除两条都要在菜单里",
            row.contains("\"重命名\"") && row.contains("\"删除\""),
        )
        assertFalse("长按开菜单的入口不保留（用户 2026-10-31 拍板）", row.contains("onLongClick"))
        assertFalse(
            "同一件事不能有两套入口/两套观感：底部弹层那份要撤掉",
            code.contains("ModalBottomSheet("),
        )
        assertFalse("播放图标已撤（它不是入口）", code.contains("Icons.Default.PlayArrow"))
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
     * ⑩-5 收藏页下钻：**必须是页面级目的地**（与设置二级页同一套宿主过渡），不再是页内叠两层。
     *
     * 为什么源码扫描：这几件编译器管不到 —— 忘了把 `favoriteTrail` 存进 `rememberSaveable`，
     * 切 tab 回来就是「有标题、内容却是白的」（2026-10-31 真机报障的根因：当时层级存了、
     * 叠层进度没存，进度归零 → 夹内那层透明度 0）；漏了 `levelId = null` 则根级会画成夹内。
     */
    @Test
    fun favoritesDrillDownIsAPageLevelDestination() {
        val fav = stripComments(
            File("src/main/java/com/guanlan/compare/feature/home/FavoritesTab.kt").readText(),
        )
        val code = stripComments(home)
        assertTrue(
            "收藏页自己**不许**再注册返回处理器或维护叠层进度（层级归宿主的页面栈）",
            !fav.contains("PredictiveBackHandler(") &&
                !fav.contains("BackHandler(") &&
                !fav.contains("drillProgress"),
        )
        assertTrue(
            "首页用宿主承载收藏夹页：active 由 favoriteTrail 决定、名字与范围页同族",
            code.contains("name = \"favorite-folder\"") &&
                code.contains("active = favoriteTrail.isNotEmpty()") &&
                code.contains("onDismiss = { favoriteTrail = favoriteTrail.dropLast(1) }"),
        )
        assertTrue(
            "层级必须 rememberSaveable（切 tab / 重建后还在那一层，而不是发白）",
            code.contains("var favoriteTrail by rememberSaveable { mutableStateOf<List<Long>>(emptyList()) }"),
        )
        assertTrue(
            "根级渲染 null 层、点开一层压栈、面包屑回上一级",
            code.contains("levelId = null") &&
                code.contains("onOpenFolder = { id -> favoriteTrail = listOf(id) }") &&
                code.contains("onOpenFolder = { id -> favoriteTrail = favoriteTrail + id }"),
        )
        assertTrue(
            "夹内那一页自带标题栏与返回（整页滑入时标题跟着动 = 乙方案）",
            fav.contains("internal fun FavoritesFolderPage(") &&
                fav.contains("TopAppBar(") &&
                fav.contains("onCloseAnimated"),
        )
        assertTrue(
            "夹内页不许再画页内面包屑：顶栏已有「← + 夹名」，页内多一行就是同一页两个返回入口\n" +
                "（2026-10-31 出图发现：顶栏 ← 与面包屑 ← 上下叠着）",
            !fav.contains("FavoriteBreadcrumb") && !fav.contains("返回上一级"),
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
            "dockModifier 必须接在包裹容器上（`Box(modifier = dockModifier)`）—— 挂到内部的\n" +
                "SelectionDock/GlassCapsuleBar 会变成在包裹盒里对齐，被根 Box 顶到左上（真机截图：底栏压到顶栏上）",
            code.contains("Box(modifier = dockModifier)"),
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
        val lib = stripComments(
            File("src/main/java/com/guanlan/compare/feature/home/VideoLibraryTab.kt").readText(),
        )
        assertTrue(
            "库页文件夹模式的上层必须挂 blockPointerFallThrough()：两层同时在场时，上层空白处的点击\n" +
                "会穿给下层的文件夹行（真机图一→图二：点标题进了另一个文件夹）",
            lib.contains(".blockPointerFallThrough()"),
        )
        val host = stripComments(
            File("src/main/java/com/guanlan/compare/navigation/PredictivePageBackHost.kt").readText(),
        )
        assertTrue(
            "整窗页（设置/全部会话/显示范围/收藏夹）的指针拦截必须收口在宿主里：\n" +
                "页面空白处点下去会穿给同一父容器里下层的 tab 内容（点设置页空白就打开了下面的视频）",
            // 宿主里那条链是多行的（`.fillMaxSize()` / `.onPlaced{}` / `.blockPointerFallThrough()` /
            // `.graphicsLayer{}` 各占一行），所以判「宿主自己挂了拦截」而不是钉某一行的拼写
            host.contains(".blockPointerFallThrough()") &&
                Regex("Modifier\\s*\\n?\\s*\\.fillMaxSize\\(\\)").containsMatchIn(host),
        )
        val fav = stripComments(
            File("src/main/java/com/guanlan/compare/feature/home/FavoritesTab.kt").readText(),
        )
        assertFalse(
            "收藏夹页走宿主，自己不再叠第二层、也不该再挂一份拦截（挂了说明页内又画了层）",
            fav.contains(".blockPointerFallThrough()"),
        )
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
            // 两处，且各有各的理由：① `HomeDestination.SETTINGS` 分支里那份是**真正的**设置页，
            // 它现在与三个 tab 平级、走同一台 `AnimatedContent`；② 那份 0 尺寸的是空闲预热副本
            // （组合一帧即撤，见 `settingsPrewarmed`）—— 它不许再有整窗尺寸，否则又成了「两份设置页」。
            (code.split("settingsContent(").size - 1) == 2 &&
                code.contains("HomeDestination.SETTINGS -> Surface(") &&
                code.contains("Box(Modifier.size(0.dp)) { settingsContent(") &&
                activity.contains("settingsContent = {"),
        )
        assertTrue(
            "底栏第 4 项要按**目的地**显示选中态（两档底栏各一处）：设置也是一个目的地，不是布尔开关叠出来的层",
            Regex("selected = destination == HomeDestination.SETTINGS").findAll(code).count() == 2,
        )
        assertTrue(
            "点设置项就打开设置（已经在设置里则什么都不做）——两档底栏 + 药丸拖动三个出口走同一句",
            Regex("if \\(!settingsOpen\\) openSettings\\(\\)").findAll(code).count() == 3 &&
                code.contains("if (wasSettings) onCloseSettings()"),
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
        // 只有**独立本体**的覆盖层自己注册；页面级目的地（范围页 / 设置二级页 / 全部会话）
        // 一律交 `PredictivePageBackHost`（宿主里那一份注册同时管普通返回与预测返回）
        val overlays = listOf(
            "ui/glass/BottomPanel.kt",
            "ui/videoinfo/VideoInfoSheet.kt",
        )
        overlays.forEach { rel ->
            val src = stripComments(File("src/main/java/com/guanlan/compare/$rel").readText())
            assertTrue(
                "$rel 是整页/窗口级覆盖层，必须注册 BackHandler：" +
                    "不注册时系统返回会落到 Activity 默认处理 → 直接回桌面（真机报过两次）",
                src.contains("BackHandler("),
            )
        }
        listOf(
            "feature/home/FolderScopeSheet.kt",
            "ui/theme/SettingsDialog.kt",
        ).forEach { rel ->
            val src = stripComments(File("src/main/java/com/guanlan/compare/$rel").readText())
            assertFalse(
                "$rel 不许自己注册返回：这一页的返回由容器统一接管（否则一次手势会被处理两次）",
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
        // 收藏夹下钻已搬到宿主的页面栈（不再自己注册返回），所以只剩库页这一处页内下钻
        val src = stripComments(
            File("src/main/java/com/guanlan/compare/feature/home/VideoLibraryTab.kt").readText(),
        )
        listOf(
            "PredictiveBackHandler(enabled = canExitFolder && predictiveBackEnabled && pageActive)",
            "BackHandler(enabled = canExitFolder && !predictiveBackEnabled && pageActive)",
        ).forEach { expect ->
            assertTrue(
                "库页的返回处理器必须绑 pageActive（缺了它，从播放页回来的那一下会被" +
                    "当成一次返回提交，把下钻态清掉）。期望片段：$expect",
                src.contains(expect),
            )
        }
        val fav = stripComments(
            File("src/main/java/com/guanlan/compare/feature/home/FavoritesTab.kt").readText(),
        )
        assertFalse(
            "收藏页不许再自己注册返回处理器（层级与返回都归宿主的页面栈）",
            fav.contains("PredictiveBackHandler(") || fav.contains("BackHandler("),
        )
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
            src.contains("showAllSessions = false") && src.contains("onRestoreRecentSession(session)"),
        )
        assertTrue(
            "该页是**整窗页**（自己盖住顶栏），所以首页**不需要**顶栏让位 —— " +
                "让位会让内容区高度突变、进页面时 UI 跳动（用户报障）",
            src.contains("name = \"all-sessions\"") &&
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
            "宿主必须按底栏档传真实的预留量（玻璃档 = FloatingBarReserve，停靠档 = BottomBarHeight）",
            activity.contains("} else if (bottomBarStyle.isGlass) {") &&
                activity.contains("FloatingBarReserve") &&
                activity.contains("com.guanlan.compare.ui.glass.BottomBarHeight"),
        )
        assertTrue(
            "二级页把底栏藏起来时这份预留必须收成 0（否则子页滑到底还空一整条栏高）",
            activity.contains("contentBottomInset = if (settingsSubPageOpen) {"),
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
                // 选择态隐去药丸走 alpha，宽度不许再按状态归零（归零 = 节点离场 = 闪一下）
                src.contains("pillWidthFraction = 1f / pillCount") &&
                src.contains("pillAlpha = pillAlpha") &&
                src.contains("label = \"barPillAlpha\"") &&
                // 3 个 tab 走一个 forEach 字面量 + 设置项一处 = 2 处，覆盖底栏四项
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
        val pill = stripComments(
            File("src/main/java/com/guanlan/compare/ui/glass/BarPill.kt").readText(),
        )
        assertTrue(
            "药丸节点不许随状态进出组合：宽度归零只跳过绘制，显隐走 alpha（否则文字底下瞬现一块色块）",
            pill.contains("alpha: Float = 1f") &&
                pill.contains("if (paintAlpha <= 0f || widthFraction <= 0f) return@Canvas") &&
                // 组合期的提前 return 只允许留「没有 fraction」这一种
                !pill.contains("if (fraction == null || widthFraction <= 0f) return"),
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
        // 业务侧只许调 helper；helper 里两处（无动作的 showReplacing、带动作的 showActionReplacing）
        // 都各自只调一次 showSnackbar —— 逐文件判，别用总数（新增一个 helper 就会被误判成"业务侧又直调了"）。
        val main = File("src/main/java/com/guanlan/compare").walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .associate { it.name to stripComments(it.readText()) }
        val offenders = main.filterKeys { it != "TopLevelSnackbar.kt" }
            .filterValues { it.contains("showSnackbar(") }
            .keys
        assertTrue(
            "`showSnackbar(` 只许出现在 helper 内部（业务侧一律走 showReplacing / showActionReplacing）：$offenders",
            offenders.isEmpty(),
        )
        assertEquals(
            "helper 自己两处各一次（带动作的那条也必须先 dismiss 再发）",
            2,
            main.getValue("TopLevelSnackbar.kt").split("showSnackbar(").size - 1,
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
            "全部会话与设置二级页**同一套整屏滑**（进场形态只有一种，调用方不再挑 —— 三处动画各写一套正是\n" +
                "用户 2026-10-31 报「收藏夹下钻、全部会话、设置二级页观感不一样」的成因）",
            !src.contains("PredictivePageEnter") &&
                src.contains("name = \"all-sessions\""),
        )
        assertFalse(
            "全部会话不许自己注册返回（宿主里那份同时管普通返回与预测返回，按开关互斥）",
            src.contains("BackHandler(enabled = active"),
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
     * **层级页（全部会话 / 收藏夹 / 显示范围）是根层整窗层；设置则是一个目的地**。
     *
     * 判据：①`all-sessions` 仍在根层的页面栈里（压层级页，返回 = 退回首页）；
     * ②设置**不再是**宿主页（`name = "settings"` 必须消失）：它是与三个 tab 平级的目的地，
     *   走内容区那台 `AnimatedContent`，返回 = 回原 tab（见 `settingsBackTab`）；
     * ③首页顶栏**不再让位**（让位会让内容区高度突变 → 进页面 UI 跳动）；
     * ④停靠档底栏恒在根层、只画一份。
     */
    @Test
    fun pageLevelDestinationsRenderFullWindowAtRoot() {
        val src = stripComments(home)
        assertTrue(
            "全部会话必须是根层整窗层（name = \"all-sessions\"）",
            src.contains("name = \"all-sessions\""),
        )
        assertTrue(
            "设置页必须是**目的地**而不是再压一层宿主页：既不许有 name = \"settings\" 的宿主，" +
                "也不许出现在压层级页的列表里（那样它会盖住底栏、返回语义也变成「退回上一层」）",
            !src.contains("name = \"settings\"") && src.contains("HomeDestination.SETTINGS -> Surface("),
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

    /**
     * **设置页的选择行只有一种形态**（用户 2026-11-12 拍板，原话：
     * 「我要的是当前选中名称显示在功能下面，右边是向右箭头，打开还是时单选圈」）。
     *
     * 挡的是三件各自都编译得过的事：值被放回右端（320dp × 200% 下会把标题挤成省略号）、
     * 右件退回 `▾`（有的转 180°、有的不转，看起来像坏了一半）、选中标记换成对勾（两套语义并存）。
     */
    @Test
    fun theSettingsPagesShareOneSelectionRowGrammar() {
        val settings = stripComments(
            File("src/main/java/com/guanlan/compare/ui/theme/SettingsDialog.kt").readText(),
        )
        assertTrue(
            "选择行必须走共用件（否则锚点/圆角/进场动效又会有第二份实现）",
            settings.contains("private fun <T> SettingsPickerRow(") &&
                settings.contains("AppDropdownMenu(") &&
                settings.contains("DropdownMenuItem("),
        )
        assertTrue(
            "当前值必须做副标题（值不回右端）",
            settings.contains("subtitle = optionLabel(selected)"),
        )
        assertTrue(
            "右件只剩 › 一种（🚫 不许再出现 ▾ 图标）",
            settings.contains("Icons.AutoMirrored.Filled.KeyboardArrowRight") &&
                !settings.contains("Icons.Filled.ArrowDropDown("),
        )
        assertTrue(
            "菜单里的选中一律单选圈",
            settings.contains("RadioButton(selected = isSelected, onClick = null)"),
        )
        assertTrue(
            "解码方式仍必须显示当前值、且不许退回分段选择器",
            settings.contains("options = DecoderMode.entries") &&
                !settings.contains("ChoiceBlock(mode.label, selected = mode == decoderMode"),
        )
        assertTrue(
            "菜单锚点只包箭头：放进整行会从行的左边缘弹出（用户 2026-10-18 报障）",
            !settings.contains("Box(Modifier.fillMaxWidth())") &&
                settings.contains("Box {\n            SettingsRowChevron()"),
        )
    }

    /**
     * 刷新反馈的**接线**：转圈跟着「正在重查」、新增行高亮跟着「内容版本号 + 新增 URI」。
     *
     * 这些都是编译器管不到的：`libraryRefreshing` 置真了却没收、版本号在刷新结束时无条件 +1
     * （内容没变也亮）、高亮挂在 `state.videos` 的实例身份上（探测补帧率也会触发）、
     * 或者「刷新又把整层透明度拉下去」——那正是用户两次报的「闪一下」（方案 D 已撤掉）。
     * 判据落在**行为函数**上：转圈两态与「不推走图标」由 `HomeShellTest` 量，这里只管线接没接。
     */
    @Test
    fun refreshFeedbackIsWiredToTheHostState() {
        val tab = stripComments(library)
        assertTrue(
            "整层淡入那条链必须彻底消失（方案 D：反馈只落在新增行上）",
            !tab.contains("contentAlpha"),
        )
        assertTrue(
            "层间透明度只剩骨架交接那一档，且只在**离开骨架**时淡（`fromSkeleton` 门控）",
            tab.contains("if (fromSkeleton) handoffAlpha.animateTo(1f, handoffFadeSpec)"),
        )
        // 高亮**不再靠动画**（2026-11-02 第三次报障后改）：一次性闪光要求用户恰好在那一秒看屏幕，
        // 真机上三次都被读成「有新增却看不见」。现在是「新增行静态着色，直到用户自己滚动列表」。
        val flashMotion = stripComments(
            File("src/main/java/com/guanlan/compare/ui/theme/Motion.kt").readText(),
        )
        assertTrue(
            "新增行必须静态着色（不是一次性闪光）：看不看得见不能取决于用户是不是正好盯着屏幕",
            tab.contains("newRowFlashAlpha = { NewRowFlashHoldProgress }") &&
                flashMotion.contains("internal const val NewRowFlashHoldProgress = 0.5f") &&
                !tab.contains("rowFlash.animateTo("),
        )
        assertTrue(
            "该不该亮必须走纯函数 `shouldFlashNewRows`（待播集合非空 + 屏上能找到行）",
            tab.contains("if (!shouldFlashNewRows(addedUris, firstNew)) return@LaunchedEffect"),
        )
        // 消费点：用户滚动（两档列表各一条，漏一条就会有一档永远亮着）+ 3 秒兜底 + 按下即收
        // （后两条由 `newRowHighlightIsDismissedByAnyActionOrTimeout` 单独钉）。
        val consumeMarker = "if (currentAddedUris.value.isNotEmpty()) callbacks.onNewRowsShown()"
        assertTrue(
            "用户滚动列表时必须消费掉待播集合（否则着色永远留着、宿主那份也永远清不掉）",
            Regex(Regex.escape(consumeMarker)).findAll(tab).count() >= 2,
        )
        assertTrue(
            "两档列表都要接上消费（只写一档的话切到另一档就不清）",
            tab.contains("overviewListState.firstVisibleItemScrollOffset") &&
                tab.contains("overviewGridState.firstVisibleItemScrollOffset"),
        )
        assertTrue(
            "高亮要真的画到行与格上（漏传就是「参数写了、屏幕上什么都没有」）",
            tab.contains("flash = if (video.uri.toString() in newUris) newRowFlashAlpha else null") &&
                tab.contains("Modifier.newRowFlash(MaterialTheme.colorScheme.primary, flash)"),
        )
        assertTrue(
            "触发键是**待播的新增集合本身**：宿主只在真有新增时覆盖、只有这一层消费后清空，空重查抹不掉",
            tab.contains("LaunchedEffect(addedUris)"),
        )

        // 必须判在 refreshLibrary 的**函数体**里：`libraryRefreshing = false` 在「未授权」
        // 那一支也有一份，整文件判会被它满足 —— 实测把成功路径那句删掉，整文件断言照样绿。
        val refresh = functionBody(stripComments(main), "refreshLibrary")
        assertTrue(
            "刷新开始要亮转圈（列表已在屏上、且这次是真·用户刷新时）：" +
                "删除/撤销后的静默对账传 showIndicator = false，不该在「已经删完了」之后再亮一次转圈",
            refresh.contains("libraryRefreshing = showIndicator && libraryVideos.isNotEmpty()"),
        )
        assertTrue(
            "刷新结束要收转圈（漏了就是一直转）",
            refresh.contains("libraryRefreshing = false"),
        )
        assertTrue(
            "待播的新增只能被「真有新增」的重查覆盖：按每次查询覆盖时，紧跟其后的空重查会在列表页" +
                "第一次组合之前把它抹掉，冷启动于是永远不亮（真机 2026-11-02 两次报障）",
            refresh.contains("if (diff.added.isNotEmpty()) libraryAddedUris = diff.added"),
        )
        assertTrue(
            "清空待播集合只能由界面消费触发",
            stripComments(main).contains("onNewRowsShown = {") &&
                stripComments(main).contains("libraryAddedUris = emptySet()"),
        )
        // `libraryRefreshing = false` 在「未授权」那一支也有一份，`contains` 判不出
        // 「成功路径忘了收」这一态（实测：删掉成功路径那句，整函数断言照样绿）。
        // 故判**位置**：取最后一处（成功路径那句在 `libraryLoaded = true` 之后），
        // 删掉它之后 `lastIndexOf` 落到未授权那处、位置比 `libraryLoaded = true` 靠前 → 红。
        assertTrue(
            "转圈必须在**成功路径**上收（只写在未授权分支 = 刷新完一直转）",
            refresh.lastIndexOf("libraryRefreshing = false") > refresh.indexOf("libraryLoaded = true"),
        )
        assertTrue(
            "版本号只在内容**真的变了**时 +1（无条件 +1 = 内容没变也亮一次）",
            refresh.contains("if (diff.changed) libraryContentRevision++"),
        )
        assertTrue(
            "新增 URI 必须由宿主算好下发（界面拿不到「上一次的列表」，两处各算必然漂）",
            refresh.contains("val diff = diffLibraryRows(previous, rows)") &&
                refresh.contains("libraryAddedUris = diff.added"),
        )
        assertTrue(
            "新增 URI 必须**早于**版本号自增（版本号是界面的触发键，自增那一刻就该读到这份集合）",
            refresh.indexOf("libraryAddedUris = diff.added") < refresh.indexOf("if (diff.changed) libraryContentRevision++"),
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
            " 不得退回「测量菜单位置再补位移」：那套已证伪（真机多推 16dp、两次位置不同）",
            !shared.contains("positionOnScreen") && !shared.contains("menuShiftPx"),
        )
        assertTrue(
            "进场动画只能改**绘制层**（graphicsLayer 的位移）：用 AnimatedVisibility 之类" +
                "会改变「是否参与布局」，首帧 Popup 量到的尺寸就不是最终尺寸 → 位置被重算一次" +
                "（真机 2026-10-20 报「边框跳动」）",
            !shared.contains("AnimatedVisibility") &&
                shared.contains("updateTransition(expandedState") &&
                shared.contains("translationY = -shiftPx"),
        )
        assertTrue(
            "🚫 不许给整层再加**展开方向**的 alpha 淡入（用户 2026-11-10 拍板「新甲」）：容器底与页面底只差 " +
                "12/255，整层淡到 0.6 时卡片本体看不见、投影却先被读到 —— 观感就是「影子先立起来、卡片后" +
                "长出来」，落定那一下影子还会突然变实。卡片必须第一帧就是实色",
            !shared.contains("this.alpha = alpha"),
        )
        assertTrue(
            "整层 alpha 只能来自「展开 snap、收回 exitSpec」那条动画（用户 2026-11-11：「收起按以前的来」）。" +
                "展开若也走 fadeSpec，报障会原样回来；收回若不给淡出，就会变成盯着一条越缩越细的实心卡片",
            shared.contains("this.alpha = layerAlpha") &&
                shared.contains("if (targetState) snap() else exitSpec"),
        )
        assertTrue(
            " 不得再动**缩放**：带阴影的卡片缩放时阴影逐帧重算，边框会闪" +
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
            "切 tab 时必须记下「从层级页（全部会话 / 收藏夹）切回来」这件事（其余切换记为 null = 正常滑入）",
            src.contains(
                "tabSwitchGate.snapForDestination =\n                if (wasOverlayOpen && tab != activeTab) " +
                    "HomeDestination.of(tab) else null",
            ) && src.contains("val wasOverlayOpen = showAllSessions || favoriteTrail.isNotEmpty()"),
        )
        assertTrue(
            "该标记命中目标目的地时 pager 必须**直接到位**（`scrollToPage`，不走动画）：\n" +
                "关页面与切 tab 同帧发生时，内容若也在滑，两层同时半透明 → 底下的页透出来再变实",
            src.contains("if (tabSwitchGate.snapForDestination == destination) {") &&
                src.contains("pagerState.scrollToPage(targetPage)") &&
                src.contains("pagerState.animateScrollBy("),
        )
        assertTrue(
            "标记的类型必须是 `HomeDestination?`：设置也是目的地而它的 `tab` 是 null，" +
                "用 `HomeTab?` 时「进设置」与「没有标记」都读成 null → null == null → 进出设置零动画" +
                "（用户 2026-11-15 报「切到设置直接没有动画」）",
            src.contains("var snapForDestination: HomeDestination? = null") &&
                !src.contains("var snapForTab"),
        )
        assertTrue(
            "判据**不得消耗**标记：`AnimatedContent` 过渡期间每次重组都会重算 transitionSpec 并采用最后一次，" +
                "「读一次即清」会让后续求值退回滑入（实测：第一次 true、之后两次 false，动画照旧）",
            !src.contains("tabSwitchGate.snapForDestination = null"),
        )
        assertTrue(
            "也不能用 `LaunchedEffect(activeTab)` 复位：它比 transitionSpec 先组合、先执行，会提前清掉标记",
            !src.contains("LaunchedEffect(activeTab) { snapTabSwitch = false }"),
        )
    }

    /**
     * 页面级目的地（设置 / 全部会话 / 收藏夹 / 显示范围）**全部**走 `PredictivePageBackHost`：
     * 整屏滑 + 底页补位 + 层间压暗，一套实现四页共用。
     *
     * 2026-11-01 之前设置首页是唯一没进宿主的层级页：`AnimatedVisibility` + `it / 14`（约 77px）
     * + 淡入淡出 200/180ms。在真机上读成「几乎没动、底下页面纹丝不动」，与另外四页「整屏滑走」
     * 明显两套（用户 m05290 报障）。1/14 那套就是「底栏 tab 切换快得像瞬间换完」的同款病根。
     */
    @Test
    fun everyPageLevelDestinationSharesOneHostMotion() {
        val src = stripComments(home)
        assertTrue(
            "设置页与三个 tab **共用同一台内容区 `HorizontalPager`**（`HomeDestination.entries` 的页序）：" +
                "它们是平级目的地，动效必须同源；设置再压一层宿主就又变成「独立界面」",
            src.contains("HomeDestination.SETTINGS -> Surface(") &&
                src.contains("HorizontalPager(") &&
                src.contains("HomeDestination.entries[page]") &&
                !src.contains("name = \"settings\""),
        )
        assertTrue(
            "压层级页只剩三页（全部会话 / 收藏夹 / 显示范围），且都走同一台宿主（一套整屏滑共用）",
            // 一处 `private class HomeOverlayLayer(` 声明 + 三个构造调用
            Regex("HomeOverlayLayer\\(").findAll(src).count() == 4 &&
                src.contains("name = \"all-sessions\"") &&
                src.contains("PredictivePageBackHost("),
        )
        assertTrue(
            "设置**不许**接管系统返回（与三个 tab 一致：停在设置首页按返回＝回桌面）。" +
                "真机 2026-10-28 报过「设置首页无法直接返回桌面」",
            !src.contains("BackHandler(enabled = settingsOpen)") &&
                !src.contains("switchTab(settingsBackTab)"),
        )
        assertTrue(
            "浅位移那套（1/14 + 淡）只留给库页文件夹下钻；设置页不许再出现 `it / 14`",
            !src.contains("it / 14"),
        )
        assertTrue(
            "规格已随宿主迁移：HomeScreen 里不该再有 pageShift / pageFade 这类全局过渡变量",
            !src.contains("rememberContentShiftSpec()") && !src.contains("ContentShiftSpec"),
        )
        assertTrue(
            "全部会话的进出由宿主的整屏滑承担（不再各写一份 AnimatedVisibility）",
            src.contains("name = \"all-sessions\"") &&
                !src.contains("PredictivePageEnter"),
        )
    }

    /**
     * **tab 内容页必须自己有不透明底**（2026-11-01 真机「叠影」根因）。
     *
     * 三个 tab 页都没有底色，`AnimatedContent` 两层同时在场时，下层那一页的行会从上层页的
     * 空隙里透出来：切到「收藏」途中，行间露出历史播放的片名与「找不到该文件 · 14 小时前」，
     * 整屏像两页叠在了一起。删掉 `fadeOut` 只是把"变淡透出"换成"原样透出"，没有触及根因。
     *
     * 必须画在**页面包装层**（一处覆盖三个 tab），不许每页各写一遍 —— 各写一遍必然漏一页。
     */
    @Test
    fun tabContentPagesPaintAnOpaqueBackground() {
        val src = stripComments(home)
        val animated = src.substringAfter("HorizontalPager(")
        val wrap = animated.substringBefore("SaveableStateProvider")
        assertTrue(
            "tab 页面包装层必须铺不透明底（`Box(Modifier.fillMaxSize().background(colorScheme.background))`）",
            wrap.contains(".background(MaterialTheme.colorScheme.background)"),
        )
        assertTrue(
            "底色必须画在 `SaveableStateProvider` **之前**（包住整页），不是在某个 tab 内部",
            animated.indexOf(".background(MaterialTheme.colorScheme.background)") in
                1 until animated.indexOf("SaveableStateProvider"),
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
        // 构建时刻：提交号随提交固定，只认它的话「未提交的两次出包」版本行完全相同 ——
        // 当初加内部版本号就是为了分清装的是哪个包（旧会话 session-ca92f34f 的起因），
        // 所以必须另有一段构建时刻，并出现在版本行上。
        assertTrue(
            "构建时刻必须由**执行阶段**的 generateBuildStamp 写进字符串资源；" +
                "🚫 不许放回 buildConfigField（配置缓存会把它冻在配置阶段，" +
                "2026-11-16 实测 04:57 出的包写着 03:14）",
            gradle.contains("tasks.register(\"generateBuildStamp\")") &&
                gradle.contains("outputs.upToDateWhen { false }") &&
                gradle.contains("providers.gradleProperty(\"buildStamp\")") &&
                gradle.contains("LocalDateTime.now()") &&
                gradle.contains("res.srcDir(File(layout.buildDirectory.get().asFile, \"generated/buildStampRes\"))") &&
                !gradle.contains("buildConfigField(\"String\", \"BUILD_STAMP\""),
        )
        assertTrue(
            "版本行必须把构建时刻拼上去（读 R.string.build_stamp，否则关于页仍看不出装的是哪一个包）",
            settings.contains("stringResource(R.string.build_stamp)") && settings.contains("stampSuffix"),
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
                settings.contains("com.guanlan.compare.ui.MenuMotion.entries") &&
                settings.contains("onSelect = onMenuMotionChange"),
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

    /**
     * **顶栏必须跟页面一起滑**（2026-11-02 用户拍板「乙」）。
     *
     * 之前普通态顶栏挂在 `Scaffold(topBar)` 槽里，切 tab 时只有顶栏与底栏之间那块在动，
     * 标题原地瞬间换字；设置页是整窗页、标题跟着滑 —— 同一块屏幕上两套动作（用户 m06237 报障）。
     *
     * 现在普通态顶栏画在页面里（`HomeTabTopBar`），选择态/搜索态仍留在槽里：
     * 它们是跨 tab 的模态状态，跟着某一页滑会在切换途中消失。
     */
    @Test
    fun tabTopBarSlidesWithItsPage() {
        val src = stripComments(home)
        assertTrue(
            "顶栏必须画在页面里（随页整屏滑），且全文件只有这一条外壳 `HomeTopBar`：" +
                "否则切目的地时标题原地换字、与设置页不同形",
            src.contains("private fun HomeTopBar(") &&
                src.substringAfter("HorizontalPager(").contains("HomeTopBar("),
        )
        // 顶栏不走 Scaffold 的 topBar 槽：槽是**占位**（把内容推下去），槽高一变就牵动内容区 ——
        // 2026-11-03 逐帧实测，退出选择态那一帧整页下移 64dp（= 一个顶栏高）下一帧弹回，就是用户说的「闪一下」。
        assertTrue(
            "顶栏不许再走 Scaffold 的 topBar 槽（槽会占位，槽高一变就把内容区推动一下）",
            src.contains("topBar = {},") && !src.contains("topBar = topBar@{"),
        )
        assertTrue(
            "页面顶栏必须**无条件**在页面里（按形态增删会让内容区高度变一次）",
            src.substringAfter("HorizontalPager(").contains("HomeTopBar(") &&
                !src.contains("if (topBarMode == HomeTopBarMode.NORMAL)"),
        )
        assertTrue(
            "选择/搜索态**不许**再叠第二条顶栏：`modalTopBar` 那层覆盖 AnimatedContent 必须已删除" +
                "（它就是用户说的「选中态还是覆盖状态」）",
            !src.contains("if (mode != HomeTopBarMode.NORMAL)") &&
                !src.contains("label = \"modalTopBar\""),
        )
        assertTrue(
            "带子槽里的顶栏不得再吃一遍状态栏 inset：两处调用（tab 分支、全部会话页带子）" +
                "都画在已经让过状态栏的带子里，`windowInsets` 必须归零（漏一处就双重让位）",
            Regex("windowInsets = WindowInsets\\(0, 0, 0, 0\\)").findAll(src).count() == 2,
        )
    }

    /**
     * **刷新只能走下拉**（2026-11-02 用户拍板）：⋮ 菜单里不再有「刷新」，顶栏不再有转圈。
     *
     * 两处都删干净才算数：只删菜单、留着转圈，用户会看到「自动重查时顶栏在转」而不知道该下拉；
     * 只删转圈、留着菜单，则同一件事有两个入口。
     */
    @Test
    fun refreshingOnlyHappensByPullingDown() {
        val library = stripComments(
            File("src/main/java/com/guanlan/compare/feature/home/VideoLibraryTab.kt").readText(),
        )
        assertFalse(
            "⋮ 菜单里不许再有「刷新」（下拉才是唯一入口）",
            library.contains("Text(\"刷新\")"),
        )
        assertTrue(
            "库页内容必须包在 PullToRefreshBox 里，且指示器只在**手势**触发时亮",
            library.contains("PullToRefreshBox(") &&
                library.contains("isRefreshing = gestureRefresh && state.refreshing") &&
                library.contains("gestureRefresh = true"),
        )
        assertFalse(
            "顶栏不许再画刷新转圈（与下拉指示器会同时转，读起来像两件事）",
            home.contains("refreshing = activeTab == HomeTab.VIDEOS") ||
                home.contains("\"正在刷新\""),
        )
    }

    /**
     * **版本号必须上下两行**（2026-11-02 用户报「版本号文字重叠了」）。
     *
     * 值与标签同处一行时，不带权重的等宽长串会先按自身宽度量走，把 `weight(1f)` 的标签
     * 挤成只剩一个字、值再自己折行。改成上下两行后两者互不争宽。
     */
    /**
     * **着色最多留 3 秒、有别的操作就收**（2026-11-03 用户拍板）。
     *
     * 改前只认「用户滚动」：打开后什么都不做就一直泛着底色，读起来像选中态。
     * 两页（视频库 / 收藏）必须**同一套**收起口径：按下即收（不等动作做完）+ 3 秒兜底。
     */
    @Test
    fun newRowHighlightIsDismissedByAnyActionOrTimeout() {
        val library = stripComments(
            File("src/main/java/com/guanlan/compare/feature/home/VideoLibraryTab.kt").readText(),
        )
        val favorites = stripComments(
            File("src/main/java/com/guanlan/compare/feature/home/FavoritesTab.kt").readText(),
        )
        val motion = stripComments(
            File("src/main/java/com/guanlan/compare/ui/theme/Motion.kt").readText(),
        )
        assertTrue(
            "3 秒收起必须是共享常量（两页各写一个数字迟早漂移）",
            motion.contains("internal const val NewRowHighlightTimeoutMs = 3_000L"),
        )
        listOf("VideoLibraryTab.kt" to library, "FavoritesTab.kt" to favorites).forEach { (name, code) ->
            assertTrue(
                "$name 的着色必须 3 秒后自动收起（delay(NewRowHighlightTimeoutMs)）",
                code.contains("delay(NewRowHighlightTimeoutMs)"),
            )
            assertTrue(
                "$name 的着色必须「有别的操作就收」：按下即收，用 Initial 段只观察不消费",
                code.contains("PointerEventPass.Initial") &&
                    code.contains("event.type == PointerEventType.Press"),
            )
        }
    }

    @Test
    fun versionValueGetsItsOwnLine() {
        val settings = stripComments(
            File("src/main/java/com/guanlan/compare/ui/theme/SettingsDialog.kt").readText(),
        )
        assertTrue(
            "版本行必须是上下两行的专用版式（VersionRow），不再借用 DiagnosticRow",
            settings.contains("private fun VersionRow(") && settings.contains("VersionRow()"),
        )
        assertFalse(
            "版本不许再和标签挤同一行（DiagnosticRow(label = \"版本\") 就是重叠的形态）",
            settings.contains("DiagnosticRow(label = \"版本\")"),
        )
    }

    /**
     * **缩略图进度条只有一份实现**（2026-11-02）：
     * 视频库与历史播放都调 `ThumbnailProgressBar`，谁都不许再内联一个 `LinearProgressIndicator`。
     *
     * 两页原本各写一遍（历史页内联 M3 组件、视频库手搓两层 Box），高度/轨道色/贴边会慢慢走偏 ——
     * 用户提出「播放进度改成缩略图里的进度条」时，两页必须长得一样。
     */
    @Test
    fun watchProgressBarHasOneImplementation() {
        val library = stripComments(
            File("src/main/java/com/guanlan/compare/feature/home/VideoLibraryTab.kt").readText(),
        )
        val history = stripComments(
            File("src/main/java/com/guanlan/compare/feature/home/HistoryVideoList.kt").readText(),
        )
        assertTrue(
            "两页都必须调共用件 ThumbnailProgressBar（高度/颜色只有一处定义）",
            library.contains("ThumbnailProgressBar(") && history.contains("ThumbnailProgressBar("),
        )
        assertFalse(
            "不许在页面里再内联 LinearProgressIndicator（那就等于第二份实现）",
            library.contains("LinearProgressIndicator(") || history.contains("LinearProgressIndicator("),
        )
    }

    /**
     * 底栏要跟「盖住它的那一页」**同一条进度**显隐（用户 2026-11-11 拍板：二级页不显示 dock）。
     *
     * 编译器管不到的三件：①底栏画在根层、页面画在它下面 —— 谁都没义务把它藏起来，于是二级页开着
     * 底栏照样浮在上面；②显隐如果用布尔量 + 自己的 180ms 补间，页面还没退完底栏就先弹回来（错拍）；
     * ③进度挪回 `SettingsScreen` 内部 remember，`HomeScreen` 就只能靠布尔量猜。
     * 行为面（像素 + 触摸）由 `DockFollowsFullScreenPagesTest` 判，这里只钉接线。
     */
    /**
     * 二级页把底栏藏起来之后，设置页不许再留一份底栏高度。
     *
     * 挡的是 2026-11-13 那一版：`dockBlocked` 已经把停靠槽与首页两处 inset 一起收了，
     * 但设置页的 `contentBottomInset` 仍是宿主里写死的「玻璃档 96dp / 停靠档 80dp」，
     * 于是子页滑到底还剩整条栏高的空白（真机录屏实测页尾空 92dp）。
     */
    @Test
    fun theSettingsSubPageStopsReservingTheDockHeight() {
        assertTrue(
            "设置页的底部内边距要跟着 `settingsSubPageOpen` 一起收",
            main.contains("contentBottomInset = if (settingsSubPageOpen) {"),
        )
    }

    @Test
    fun theDockHidesWithThePageThatCoversIt() {
        val homeCode = stripComments(home)
        val settingsCode = stripComments(
            File("src/main/java/com/guanlan/compare/ui/theme/SettingsDialog.kt").readText(),
        )
        val mainCode = stripComments(main)

        assertTrue("底栏必须读页面的离场进度（绘制期）", homeCode.contains("progressForSibling()"))
        assertTrue(
            "四个覆盖页 + 设置二级页都要参与；设置**首页**不参与（它是底栏目的地）",
            homeCode.contains("settingsSubPageHost, sessionsHost, favoriteFolderHost, folderScopeHost"),
        )
        assertTrue("取最小进度：任一页就位就隐藏", homeCode.contains("minOf { it.progressForSibling() }"))
        assertEquals(
            "停靠档与胶囊档必须都套 DockLayer（漏一处就有一个档位不隐藏）",
            2,
            Regex("DockLayer\\(blocked = dockBlocked, progress = dockProgress\\)").findAll(homeCode).count(),
        )
        assertTrue("宿主必须把二级页状态传进首页", mainCode.contains("settingsSubPageHost = settingsSubPageHost"))
        assertTrue("宿主必须把同一个状态传给设置页", mainCode.contains("subPageHost = settingsSubPageHost"))
        assertTrue(
            "设置页的 subPageHost 不可给默认值（漏传必须编译失败）",
            settingsCode.contains("subPageHost: com.guanlan.compare.navigation.PredictivePageBackHostState,"),
        )
        assertFalse(
            "设置页不许再自己 remember 这个状态（那样底栏读不到）",
            settingsCode.contains("rememberPredictivePageBackHostState()"),
        )
    }

    /**
     * 外观页的**首组**不吃 `AppearanceGroupGap`（用户 2026-11-11 报障「标题下面空太大」）。
     *
     * 其它五个子页的首块是卡片（外层 8dp + 段内 12dp），外观页首块是组标题（没有卡片内边距）——
     * 若再叠 20dp 组间距，首行墨迹就比别的子页低一段（出图实测 194px vs 178px）。
     */
    @Test
    fun theAppearancePageStartsWithNoGroupGap() {
        val settingsCode = stripComments(
            File("src/main/java/com/guanlan/compare/ui/theme/SettingsDialog.kt").readText(),
        )
        assertTrue(
            "首组要显式跳过组间距",
            settingsCode.contains("padding(top = if (firstInPage) 0.dp else AppearanceGroupGap)"),
        )
        assertTrue("第一组调用点要传 firstInPage = true", settingsCode.contains("firstInPage = true"))
    }
}
