package com.paneplay.feature.home

import com.paneplay.functionBody
import com.paneplay.hasSnippet
import com.paneplay.stripComments
import com.paneplay.ui.theme.destinationSwitchDurationMs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 页面与顶栏的动效：横移、淡切、顶栏随页滑、层级页进场。
 *
 * 判据与原 `HomeShellWiringTest` 完全一致（拆分说明见 `docs/plans/2026-12-01-test-gate-inventory.md`）。
 */
class HomeShellWiringMotionTest : HomeShellWiringSupport() {
    @Test
    fun tabScrollStateSurvivesSwitching() {
        assertTrue(
            "两个 tab 各自的 saveable 状态必须托管（分支销毁会连注册一起摘掉，切回来滚动位置归零）。" +
                "⑩ 起 tab 内容是 Crossfade 的一层，托管键是**该层的参数**（tab）而不是 activeTab —— " +
                "所以判「每层都按自己的键托管」，不写死变量名（写死会被正确重构挡红）",
            home.hasSnippet("state = pagerState,") && home.hasSnippet("SaveableStateProvider(tab)"),
        )
    }

    /** 选择上限与搜索过滤都必须走各自唯一的那份实现。 */
    @Test
    fun selectionLimitAndSearchReuseTheirSingleSource() {
        assertTrue(
            "选择上限必须复用 `VideoSelection.limitForComparison`：另写一个常量会让上限与对比页各走一份，" +
                "改一处另处静默失效",
            home.hasSnippet("VideoSelection.limitForComparison("),
        )
        assertTrue(
            "搜索必须走 `VideoLibraryQuery.search`（各处自己写子串匹配，与纯函数门判的口径会漂移）",
            library.hasSnippet("VideoLibraryQuery.search("),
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
        assertTrue("最近播放必须有持久化实例", main.hasSnippet("RecentVideoStore(this)"))
        assertTrue(
            "开始对比必须记最近播放（只记单视频播放的话，刚做完对比那几支不会出现在最近播放里）",
            main.hasSnippet("recordRecentVideos(videos)"),
        )
        assertTrue(
            "多条必须一次写盘：逐条 `record` 是「全量读 + clear + 全量写」×N，落在进入对比页那一帧",
            main.hasSnippet("recentVideoStore.recordAll("),
        )
        assertTrue(
            "重读必须由 revision 触发的 IO 协程做（`LaunchedEffect(recentRevision)`），" +
                "不能在合成期直接 loadAll —— 会话列表早年就是这么踩到 223ms 主线程卡顿的",
            main.hasSnippet("LaunchedEffect(recentRevision)"),
        )
        assertTrue("取到的最近播放必须真的喂给 HomeScreen（写了不喂等于没写）", main.hasSnippet("recentVideos = homeRecentVideos"))
        assertTrue(
            "历史播放的视频栏空表时必须自己画空态（两栏并列，什么都不画就是一片空白页）",
            File("src/main/java/com/paneplay/feature/home/HistoryVideoList.kt").readText()
                .hasSnippet("EmptyStateHint("),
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
            functionBody(library, "VideoGridOrList").hasSnippet("state = listState") &&
                functionBody(library, "VideoGridOrList").hasSnippet("state = gridState"),
        )
        assertTrue(
            "FolderOverview 同理：它离开组合时总览位置不能丢",
            functionBody(library, "FolderOverview").hasSnippet("state = listState") &&
                functionBody(library, "FolderOverview").hasSnippet("state = gridState"),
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
            code.hasSnippet("val infoEnabled = selectedVideos.size == 1") &&
                code.hasSnippet("if (infoEnabled)") &&
                code.hasSnippet("copy(alpha = 0.38f)"),
        )
    }

    /** 顶栏「显示方式」的图标必须**联动生效布局**（列表 ↔ 网格），树形下走列表图标。 */
    @Test
    fun theDisplayModeKeyIconFollowsTheEffectiveLayout() {
        val code = stripComments(library)
        assertTrue(
            "图标必须由 resolvedViewMode 决定（不许写死一枚图标）",
            code.hasSnippet("when (resolvedViewMode(state.contentMode, state.viewMode))") &&
                code.hasSnippet("LibraryViewMode.LIST -> Icons.AutoMirrored.Filled.ViewList") &&
                code.hasSnippet("LibraryViewMode.GRID -> Icons.Default.GridView"),
        )
    }

    /** 历史页段切换器**不得共用底栏的录制层**（同层自采样会崩），且收起逻辑必须挂在滚动链上。 */

    /** 34：两个入口搬进设置页后，库页 ⋮ **不许**再有它们，且面板必须由 MainActivity 托管。 */
    @Test
    fun scopeAndFolderEntriesLiveInSettingsAndTheirSheetsAreHostedByTheActivity() {
        val libraryCode = stripComments(library)
        assertFalse("库页 ⋮ 不得再有「显示范围…」", libraryCode.hasSnippet("显示范围…"))
        assertFalse("库页 ⋮ 不得再有「管理文件夹…」", libraryCode.hasSnippet("管理文件夹…"))
        assertFalse("库页也不得再持有目录白/黑名单面板", libraryCode.hasSnippet("FolderScopePage("))
        val mainCode = stripComments(main)
        val homeCode = stripComments(home)
        assertTrue(
            "范围页由**首页的容器**渲染（它是设置页之上的一层，必须与底页同宿主）；" +
                "`ui/theme` 只负责设置页自己，不反向依赖 feature/home",
            homeCode.hasSnippet("FolderScopePage(") && !mainCode.hasSnippet("FolderScopePage("),
        )
        assertTrue(
            "宿主（MainActivity）必须把范围页的数据与回调打成请求交给首页",
            mainCode.hasSnippet("FolderScopeRequest(") && mainCode.hasSnippet("onDismissFolderScope = {"),
        )
        assertTrue(
            "设置页两个入口的回调要接上（分别开白名单/黑名单面板）",
            mainCode.hasSnippet("onOpenScope = { folderScopeSheet = FolderScopeKind.INCLUDED }") &&
                mainCode.hasSnippet("onManageFolders = { folderScopeSheet = FolderScopeKind.EXCLUDED }"),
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
            window.hasSnippet("background(MaterialTheme.colorScheme.background)"),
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
        val motion = File("src/main/java/com/paneplay/ui/theme/Motion.kt").readText()
        val motionCode = stripComments(motion)
        val tree = File("src/main/java/com/paneplay/feature/home/FolderTreeList.kt").readText()
        val treeCode = stripComments(tree)

        assertTrue(
            "tab 内容切换要带方向感：走 `HorizontalPager` + `destinationPagerSpec`\n" +
                "（`Crossfade` 表达不了方向；方向由目的地序号决定，与底栏选中块的滑入同源。\n" +
                "2026-11-17 用户定「底栏连按换成 pager」：固定时长的 AnimatedContent 在转场中途改目标时\n" +
                "从当前进度起步、时长不变 → 剩余距离越短越快，读成「连按两次第二次更快」）",
            code.hasSnippet("HorizontalPager(") &&
                code.hasSnippet("destinationPagerSpec(") &&
                motionCode.hasSnippet("internal fun destinationPagerSpec(") &&
                motionCode.hasSnippet("if (reducedMotion) {"),
        )
        assertTrue(
            "同级内容切换的规格只能在 Motion.kt 里定义（运动唯一真源）",
            motionCode.hasSnippet("internal val ContentSwitchFadeSpec") &&
                motionCode.hasSnippet("internal fun rememberContentSwitchSpec()"),
        )
        assertTrue(
            "减动效必须瞬时 snap（不许 EnterTransition.None：零动画下过渡永不结束）",
            motionCode.hasSnippet("if (rememberReducedMotion()) snap() else ContentSwitchFadeSpec"),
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
            code.hasSnippet("label = \"barContentSwitch\"") &&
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
            code.hasSnippet("label = \"modalTopBar\"") || code.hasSnippet("if (mode != HomeTopBarMode.NORMAL)"),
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
            treeCode.hasSnippet("if (reducedMotion) Modifier else Modifier.animateItem()"),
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
        val motionCode = stripComments(File("src/main/java/com/paneplay/ui/theme/Motion.kt").readText())
        val hostCode = stripComments(
            File("src/main/java/com/paneplay/navigation/PredictivePageBackHost.kt").readText(),
        )
        val backMotionCode = stripComments(
            File("src/main/java/com/paneplay/navigation/PredictiveBackMotion.kt").readText(),
        )
        assertTrue(
            "位移必须由 pager 的整页滚动完成（`HorizontalPager` + `animateScrollBy` 连续滚动）：\n" +
                "`animateScrollToPage` 在页距 ≥3 时内部「snap 到相邻页再短滑一格」（Foundation 的\n" +
                "MaxPagesForAnimateScroll=3），两端 tab 互切时中间页从不滑过 —— 用户 2026-11-18 报\n" +
                "「中途只出现目标附近一个 tab 的画面，不完整」；连续滚动没有页数上限。\n" +
                "`AnimatedContent` 的固定时长是「连按两次第二次更快」的病根（用户 2026-11-17 定换 pager）",
            code.hasSnippet("HorizontalPager(") &&
                code.hasSnippet("pagerState.animateScrollBy(") &&
                !code.hasSnippet("label = \"homeTabContent\""),
        )
        assertFalse(
            "位移回到 1/14 屏宽就又是「瞬间换完」",
            code.hasSnippet("shift * w / 14"),
        )
        assertFalse(
            "旧页退场不许叠淡化：半透明旧页会透出窗口底色，真机上读成幽灵/发白",
            code.hasSnippet("fadeOut(tabFade") || code.hasSnippet("TabSwitchExitAlpha"),
        )
        assertTrue(
            "整屏位移必须裁边，否则滑入中的页面会画到顶栏/底栏那圈 inset 上",
            code.hasSnippet("Modifier.fillMaxSize().clipToBounds()"),
        )
        assertTrue(
            "时长与曲线只能在 Motion.kt 里定（运动唯一真源）：`100×页距+100` + 标准曲线 `cubic-bezier(.4,0,.2,1)`。\n" +
                "照抄 Only Player `RootNavigationState.animateTo`，不让跨页数线性变慢（用户 2026-11-17 报「边上 tab 很慢」）",
            motionCode.hasSnippet("internal const val DestinationSlideBaseMs = 100") &&
                motionCode.hasSnippet("CubicBezierEasing(0.4f, 0f, 0.2f, 1f)") &&
                motionCode.hasSnippet("DestinationSlideBaseMs * pageDistance + DestinationSlideBaseMs"),
        )
        assertTrue(
            "页距必须 `coerceAtLeast(2)`（相邻页也按 2 页算，压平 1→2 突变），不是按剩余页数线性叠加：\n" +
                "线性叠加会让视频↔设置跨 3 页变 1200ms，正是用户报的「两个边上 tab 很慢」",
            motionCode.hasSnippet("abs(remainingPages).roundToInt().coerceAtLeast(2)"),
        )
        // 值门（能区分两态）：相邻/跨 2 页都 300ms、跨 3 页 400ms；旧的线性写法跨 3 页会是 1200ms。
        assertEquals(300, destinationSwitchDurationMs(1f))
        assertEquals(300, destinationSwitchDurationMs(2f))
        assertEquals(400, destinationSwitchDurationMs(3f))
        assertEquals(300, destinationSwitchDurationMs(0f))
        assertTrue(
            "设置与 tab 必须用**同一个**规格函数（不是两处各抄一份数字）：\n" +
                "设置是内容区的一个目的地，进出场由 `destinationPagerSpec()` 一并提供",
            code.hasSnippet("destinationPagerSpec(") &&
                !hostCode.hasSnippet("destinationInterpolator") &&
                !backMotionCode.hasSnippet("PathInterpolator(0.4f, 0f, 0.2f, 1f)"),
        )
        assertFalse(
            "压暗档已随淡化一起去掉，别留在 Motion.kt 里当摆设（留着就会被下一个人当规格用）",
            motionCode.hasSnippet("TabSwitchExitAlpha") || motionCode.hasSnippet("TabSwitchFadeSpec"),
        )
        assertTrue(
            "减动效一律 snap（纪律同其它规格）",
            motionCode.hasSnippet("if (reducedMotion) {") && motionCode.hasSnippet("snap()"),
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
        assertTrue("会话横条要在最上（SessionsStrip）", code.hasSnippet("SessionsStrip("))
        assertTrue(
            "「对比会话」小节标题右侧必须有「全部」入口（文字链接，永远可见；" +
                "卡片式入口会被两张卡挤到屏外——真机图二）",
            code.hasSnippet("TextButton(onClick = onOpenAll)"),
        )
        assertTrue("下面要是播放记录长列表", code.hasSnippet("HistoryVideoList("))
        assertFalse(
            "段切换器与它那套收起机制整块撤除（F 方案的前提）",
            code.hasSnippet("SectionSwitcher") || code.hasSnippet("HistorySection"),
        )
        assertTrue(
            "「全部」开的完整列表要复用同一套会话行（含重命名/删除/撤销），不另写一套",
            code.hasSnippet("SessionList(") && code.hasSnippet("SessionListSheet("),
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
            val src = stripComments(File("src/main/java/com/paneplay/$rel").readText())
            assertTrue(
                "$rel 是整页/窗口级覆盖层，必须注册 BackHandler：" +
                    "不注册时系统返回会落到 Activity 默认处理 → 直接回桌面（真机报过两次）",
                src.hasSnippet("BackHandler("),
            )
        }
        listOf(
            "feature/home/FolderScopeSheet.kt",
            "ui/theme/SettingsDialog.kt",
        ).forEach { rel ->
            val src = stripComments(File("src/main/java/com/paneplay/$rel").readText())
            assertFalse(
                "$rel 不许自己注册返回：这一页的返回由容器统一接管（否则一次手势会被处理两次）",
                src.hasSnippet("BackHandler("),
            )
        }
    }

    /** **视频信息里文件名只出现两次**（大标题 + 路径）。 */
    @Test
    fun videoInfoNameAppearsOnlyTwice() {
        val info = stripComments(
            File("src/main/java/com/paneplay/ui/videoinfo/VideoInfoSheet.kt").readText(),
        )
        assertTrue(
            "不许再列「文件名」行（与大标题重复）；也不许再显示「视频信息」标题",
            !info.hasSnippet("\"文件名\" to video.displayName") && info.hasSnippet("title = null,"),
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
            src.hasSnippet("name = \"all-sessions\""),
        )
        assertTrue(
            "设置页必须是**目的地**而不是再压一层宿主页：既不许有 name = \"settings\" 的宿主，" +
                "也不许出现在压层级页的列表里（那样它会盖住底栏、返回语义也变成「退回上一层」）",
            !src.hasSnippet("name = \"settings\"") && src.hasSnippet("HomeDestination.SETTINGS -> Surface("),
        )
        assertTrue(
            "顶栏不许再为设置/全部会话让位（那是 UI 跳动的来源）",
            !src.hasSnippet("if (settingsOpen || showAllSessions) return@topBar") &&
                !src.hasSnippet("if (settingsOpen || allSessionsVisible) return@topBar"),
        )
        assertTrue(
            "停靠档底栏必须**恒在根层**、全应用只画一份：按 `pageLevelOpen` 在「Scaffold 槽」与" +
                "「根层」之间二选一，会让节点在切页面时被销毁重建、且与整窗页 180ms 淡出不同步 → " +
                "真机「从设置页切到别的底栏项，底栏先消失再突然出现」（用户 2026-10-18 报障）",
            !src.hasSnippet("if (pageLevelOpen && !floatingBar)") &&
                !src.hasSnippet("if (pageLevelOpen) {\n                        dockedBarSlot()"),
        )
        assertTrue(
            "底栏槽在页面打开时必须**留出等高 Spacer**（直接空掉会让内容区高度突变一个底栏高 → UI 跳动）",
            src.hasSnippet("Spacer(Modifier.height(BottomBarHeight).navigationBarsPadding())"),
        )
        assertTrue(
            "底栏只有一处实现、且只在一处调用（根层）：实测 dockedBarSlot() 出现 " +
                "${src.split("dockedBarSlot()").size - 1} 次",
            (src.split("dockedBarSlot()").size - 1) == 1,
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
            src.hasSnippet(
                "tabSwitchGate.snapForDestination =\n                if (wasOverlayOpen && tab != activeTab) " +
                    "HomeDestination.of(tab) else null",
            ) &&
                src.hasSnippet("val wasOverlayOpen = showAllSessions || favoriteTrail.isNotEmpty()"),
        )
        assertTrue(
            "该标记命中目标目的地时 pager 必须**直接到位**（`scrollToPage`，不走动画）：\n" +
                "关页面与切 tab 同帧发生时，内容若也在滑，两层同时半透明 → 底下的页透出来再变实",
            src.hasSnippet("if (tabSwitchGate.snapForDestination == destination) {") &&
                src.hasSnippet("pagerState.scrollToPage(targetPage)") &&
                src.hasSnippet("pagerState.animateScrollBy("),
        )
        assertTrue(
            "标记的类型必须是 `HomeDestination?`：设置也是目的地而它的 `tab` 是 null，" +
                "用 `HomeTab?` 时「进设置」与「没有标记」都读成 null → null == null → 进出设置零动画" +
                "（用户 2026-11-15 报「切到设置直接没有动画」）",
            src.hasSnippet("var snapForDestination: HomeDestination? = null") &&
                !src.hasSnippet("var snapForTab"),
        )
        assertTrue(
            "判据**不得消耗**标记：`AnimatedContent` 过渡期间每次重组都会重算 transitionSpec 并采用最后一次，" +
                "「读一次即清」会让后续求值退回滑入（实测：第一次 true、之后两次 false，动画照旧）",
            !src.hasSnippet("tabSwitchGate.snapForDestination = null"),
        )
        assertTrue(
            "也不能用 `LaunchedEffect(activeTab)` 复位：它比 transitionSpec 先组合、先执行，会提前清掉标记",
            !src.hasSnippet("LaunchedEffect(activeTab) { snapTabSwitch = false }"),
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
            src.hasSnippet("HomeDestination.SETTINGS -> Surface(") &&
                src.hasSnippet("HorizontalPager(") &&
                src.hasSnippet("HomeDestination.entries[page]") &&
                !src.hasSnippet("name = \"settings\""),
        )
        assertTrue(
            "压层级页只剩三页（全部会话 / 收藏夹 / 显示范围），且都走同一台宿主（一套整屏滑共用）",
            // 一处 `private class HomeOverlayLayer(` 声明 + 三个构造调用
            Regex("HomeOverlayLayer\\(").findAll(src).count() == 4 &&
                src.hasSnippet("name = \"all-sessions\"") &&
                src.hasSnippet("PredictivePageBackHost("),
        )
        assertTrue(
            "设置**不许**接管系统返回（与三个 tab 一致：停在设置首页按返回＝回桌面）。" +
                "真机 2026-10-28 报过「设置首页无法直接返回桌面」",
            !src.hasSnippet("BackHandler(enabled = settingsOpen)") &&
                !src.hasSnippet("switchTab(settingsBackTab)"),
        )
        assertTrue(
            "浅位移那套（1/14 + 淡）只留给库页文件夹下钻；设置页不许再出现 `it / 14`",
            !src.hasSnippet("it / 14"),
        )
        assertTrue(
            "规格已随宿主迁移：HomeScreen 里不该再有 pageShift / pageFade 这类全局过渡变量",
            !src.hasSnippet("rememberContentShiftSpec()") && !src.hasSnippet("ContentShiftSpec"),
        )
        assertTrue(
            "全部会话的进出由宿主的整屏滑承担（不再各写一份 AnimatedVisibility）",
            src.hasSnippet("name = \"all-sessions\"") &&
                !src.hasSnippet("PredictivePageEnter"),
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
            wrap.hasSnippet(".background(MaterialTheme.colorScheme.background)"),
        )
        assertTrue(
            "底色必须画在 `SaveableStateProvider` **之前**（包住整页），不是在某个 tab 内部",
            animated.indexOf(".background(MaterialTheme.colorScheme.background)") in
                1 until animated.indexOf("SaveableStateProvider"),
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
            main.hasSnippet("contentBottomInset = if (settingsSubPageOpen) {"),
        )
    }

    @Test
    fun theDockHidesWithThePageThatCoversIt() {
        val homeCode = stripComments(home)
        val settingsCode = stripComments(
            File("src/main/java/com/paneplay/ui/theme/SettingsDialog.kt").readText(),
        )
        val mainCode = stripComments(main)

        assertTrue("底栏必须读页面的离场进度（绘制期）", homeCode.hasSnippet("progressForSibling()"))
        assertTrue(
            "四个覆盖页 + 设置二级页都要参与；设置**首页**不参与（它是底栏目的地）",
            homeCode.hasSnippet("settingsSubPageHost, sessionsHost, favoriteFolderHost, folderScopeHost"),
        )
        assertTrue("取最小进度：任一页就位就隐藏", homeCode.hasSnippet("minOf { it.progressForSibling() }"))
        assertEquals(
            "停靠档与胶囊档必须都套 DockLayer（漏一处就有一个档位不隐藏）",
            2,
            Regex("DockLayer\\(blocked = dockBlocked, progress = dockProgress\\)").findAll(homeCode).count(),
        )
        assertTrue("宿主必须把二级页状态传进首页", mainCode.hasSnippet("settingsSubPageHost = settingsSubPageHost"))
        assertTrue("宿主必须把同一个状态传给设置页", mainCode.hasSnippet("subPageHost = settingsSubPageHost"))
        val settingsInputsCode = stripComments(
            File("src/main/java/com/paneplay/ui/theme/SettingsInputs.kt").readText(),
        )
        assertTrue(
            "设置页的 subPageHost 不可给默认值（漏传必须编译失败）；2026-12-03 起它在 SettingsHostArgs 里",
            settingsInputsCode.hasSnippet("val subPageHost: com.paneplay.navigation.PredictivePageBackHostState,"),
        )
        assertFalse(
            "设置页不许再自己 remember 这个状态（那样底栏读不到）",
            settingsCode.hasSnippet("rememberPredictivePageBackHostState()"),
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
            File("src/main/java/com/paneplay/ui/theme/SettingsDialog.kt").readText(),
        )
        assertTrue(
            "首组要显式跳过组间距",
            settingsCode.hasSnippet("padding(top = if (firstInPage) 0.dp else AppearanceGroupGap)"),
        )
        assertTrue("第一组调用点要传 firstInPage = true", settingsCode.hasSnippet("firstInPage = true"))
    }
}
