package com.paneplay.feature.home


import com.paneplay.functionBody
import com.paneplay.stripComments
import com.paneplay.ui.theme.destinationSwitchDurationMs
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import com.paneplay.hasSnippet


/**
 * 会话、历史、收藏与文件夹下钻。
 *
 * 判据与原 `HomeShellWiringTest` 完全一致（拆分说明见 `docs/plans/2026-12-01-test-gate-inventory.md`）。
 */
class HomeShellWiringSessionsTest : HomeShellWiringSupport() {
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
            code.hasSnippet("alpha = folderProgress.floatValue") &&
                !code.hasSnippet("translationX = (1f - folderProgress.floatValue)") &&
                !code.hasSnippet("translationX = -folderProgress.floatValue"),
        )
        assertTrue(
            "预测返回与普通返回必须互斥（同一发返回被两处处理会退两层）",
            code.hasSnippet("PredictiveBackHandler(enabled = canExitFolder && predictiveBackEnabled && pageActive)") &&
                code.hasSnippet("BackHandler(enabled = canExitFolder && !predictiveBackEnabled && pageActive)"),
        )
        // 必须判在**函数体内**：`openedFolderPath == departure` 这句话在预测返回的取消分支里
        // 也有一份（`if (openedFolderPath == departure) animateFolder(1f)`），整文件判会被它满足 ——
        // 实测：把 `animateFolder` 里两处落地复核都删掉，整文件断言照样绿。这正是「整文件判会被
        // 同名代码满足」的实例，故收紧到函数体（`functionBody` 会显式拒绝表达式体）。
        assertTrue(
            "补间跑完必须复核出发地，否则会把期间新开的目录关掉",
            functionBody(code, "animateFolder").hasSnippet("openedFolderPath == departure"),
        )
        assertTrue(
            "减动效必须 snap（不能只是 duration=0，那会留一帧中间态）",
            code.hasSnippet("if (reduceMotion)"),
        )
    }

    /** 收藏页与历史播放的行**不得画分割线**（用户真机要求；两页原来都在行尾画了一条 1dp）。 */
    @Test
    fun favoritesAndHistoryRowsDrawNoDividers() {
        val favorites = File("src/main/java/com/paneplay/feature/home/FavoritesTab.kt").readText()
        val history = File("src/main/java/com/paneplay/feature/home/HistoryVideoList.kt").readText()
        assertFalse("收藏页行内不得出现分割线", stripComments(favorites).hasSnippet("outlineVariant"))
        assertFalse("历史播放行内不得出现分割线", stripComments(history).hasSnippet("outlineVariant"))
    }

    /** 历史行的缩略图必须**与视频页同尺寸**（用户要求）：不许自己写死一套尺寸。 */
    @Test
    fun historyRowThumbnailSharesTheLibraryThumbnailSize() {
        val history = File("src/main/java/com/paneplay/feature/home/HistoryVideoList.kt").readText()
        val code = stripComments(history)
        assertTrue("必须用与视频页同一个尺寸来源 rememberThumbnailSize()", code.hasSnippet("rememberThumbnailSize()"))
        assertFalse(
            "不许再写死尺寸（原来是 72×40，比库页小一圈，真机反馈就是这样发现的）",
            code.hasSnippet("width = 72.dp"),
        )
    }

    /** #2：库刷新那一帧列表为空，不得据此清掉下钻态（真机：子文件夹播放完返回退到文件夹首页）。 */
    @Test
    fun theDrillDownSurvivesALibraryRefresh() {
        assertTrue(
            "清下钻态**只在用户自己切走浏览模式时**发生：刷新（列表空/暂时缺该目录）一律不动它",
            stripComments(
                File("src/main/java/com/paneplay/feature/home/VideoLibraryTab.kt").readText(),
            ).hasSnippet("LaunchedEffect(state.contentMode) {"),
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
            File("src/main/java/com/paneplay/feature/home/FavoritesTab.kt").readText(),
        )
        val code = stripComments(home)
        assertTrue(
            "收藏页自己**不许**再注册返回处理器或维护叠层进度（层级归宿主的页面栈）",
            !fav.hasSnippet("PredictiveBackHandler(") &&
                !fav.hasSnippet("BackHandler(") &&
                !fav.hasSnippet("drillProgress"),
        )
        assertTrue(
            "首页用宿主承载收藏夹页：active 由 favoriteTrail 决定、名字与范围页同族",
            code.hasSnippet("name = \"favorite-folder\"") &&
                code.hasSnippet("active = favoriteTrail.isNotEmpty()") &&
                code.hasSnippet("onDismiss = { favoriteTrail = favoriteTrail.dropLast(1) }"),
        )
        assertTrue(
            "层级必须 rememberSaveable（切 tab / 重建后还在那一层，而不是发白）",
            code.hasSnippet("var favoriteTrail by rememberSaveable { mutableStateOf<List<Long>>(emptyList()) }"),
        )
        assertTrue(
            "根级渲染 null 层、点开一层压栈、面包屑回上一级",
            code.hasSnippet("levelId = null") &&
                code.hasSnippet("onOpenFolder = { id -> favoriteTrail = listOf(id) }") &&
                code.hasSnippet("onOpenFolder = { id -> favoriteTrail = favoriteTrail + id }"),
        )
        assertTrue(
            "夹内那一页自带标题栏与返回（整页滑入时标题跟着动 = 乙方案）",
            fav.hasSnippet("internal fun FavoritesFolderPage(") &&
                fav.hasSnippet("TopAppBar(") &&
                fav.hasSnippet("onCloseAnimated"),
        )
        assertTrue(
            "夹内页不许再画页内面包屑：顶栏已有「← + 夹名」，页内多一行就是同一页两个返回入口\n" +
                "（2026-10-31 出图发现：顶栏 ← 与面包屑 ← 上下叠着）",
            !fav.hasSnippet("FavoriteBreadcrumb") && !fav.hasSnippet("返回上一级"),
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
            File("src/main/java/com/paneplay/feature/home/VideoLibraryTab.kt").readText(),
        )
        assertTrue(
            "库页文件夹模式的上层必须挂 blockPointerFallThrough()：两层同时在场时，上层空白处的点击\n" +
                "会穿给下层的文件夹行（真机图一→图二：点标题进了另一个文件夹）",
            lib.hasSnippet(".blockPointerFallThrough()"),
        )
        val host = stripComments(
            File("src/main/java/com/paneplay/navigation/PredictivePageBackHost.kt").readText(),
        )
        assertTrue(
            "整窗页（设置/全部会话/显示范围/收藏夹）的指针拦截必须收口在宿主里：\n" +
                "页面空白处点下去会穿给同一父容器里下层的 tab 内容（点设置页空白就打开了下面的视频）",
            // 宿主里那条链是多行的（`.fillMaxSize()` / `.onPlaced{}` / `.blockPointerFallThrough()` /
            // `.graphicsLayer{}` 各占一行），所以判「宿主自己挂了拦截」而不是钉某一行的拼写
            host.hasSnippet(".blockPointerFallThrough()") &&
                Regex("Modifier\\s*\\n?\\s*\\.fillMaxSize\\(\\)").containsMatchIn(host),
        )
        val fav = stripComments(
            File("src/main/java/com/paneplay/feature/home/FavoritesTab.kt").readText(),
        )
        assertFalse(
            "收藏夹页走宿主，自己不再叠第二层、也不该再挂一份拦截（挂了说明页内又画了层）",
            fav.hasSnippet(".blockPointerFallThrough()"),
        )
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
            File("src/main/java/com/paneplay/feature/home/VideoLibraryTab.kt").readText(),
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
            File("src/main/java/com/paneplay/feature/home/FavoritesTab.kt").readText(),
        )
        assertFalse(
            "收藏页不许再自己注册返回处理器（层级与返回都归宿主的页面栈）",
            fav.hasSnippet("PredictiveBackHandler(") || fav.hasSnippet("BackHandler("),
        )
        val activity = stripComments(File("src/main/java/com/paneplay/MainActivity.kt").readText())
        assertTrue(
            "宿主必须按 appDestination 传真实值（否则 pageActive 恒为默认值 = 门形同虚设）",
            activity.hasSnippet("pageActive = appDestination == AppDestination.PROJECTS"),
        )
    }

    /** 「全部会话」必须是**同一窗口内的页面**，不是 Dialog 弹窗（用户报：像盖了一层、状态栏被压暗）。 */
    @Test
    fun allSessionsIsASameWindowPageNotADialog() {
        val src = stripComments(home)
        assertTrue(
            "「全部会话」不许用 Dialog（它自带暗罩、会压暗状态栏，且切页后仍叠在上面）",
            !src.hasSnippet("androidx.compose.ui.window.Dialog("),
        )
        assertTrue(
            "点会话必须**先关本页再跳**（否则要按返回才露出对比页）",
            src.hasSnippet("showAllSessions = false") && src.hasSnippet("onRestoreRecentSession(session)"),
        )
        assertTrue(
            "该页是**整窗页**（自己盖住顶栏），所以首页**不需要**顶栏让位 —— " +
                "让位会让内容区高度突变、进页面时 UI 跳动（用户报障）",
            src.hasSnippet("name = \"all-sessions\"") &&
                !src.hasSnippet("if (settingsOpen || allSessionsVisible) return@topBar") &&
                !src.hasSnippet("if (settingsOpen || showAllSessions) return@topBar"),
        )
    }

    /** 「全部会话」的时间、缩略图尺寸、左右间距都必须与收藏页/顶部会话卡**同源**。 */
    @Test
    fun allSessionsReusesTheSharedTimeThumbnailAndPaddingSources() {
        val src = stripComments(home)
        assertTrue(
            "行内时间要用相对时间 relativePlayedAt（与顶部会话卡一致）",
            src.hasSnippet("relativePlayedAt(System.currentTimeMillis(), session.updatedAtMs)") &&
                !src.hasSnippet("SessionPresentation.lastOpenedAt(session.updatedAtMs)"),
        )
        assertTrue(
            "缩略图尺寸要用 rememberThumbnailSize()（收藏页/视频页同一份真源）",
            src.hasSnippet("val (sessionThumbWidth, sessionThumbHeight) = rememberThumbnailSize()"),
        )
        assertTrue(
            "左右间距要用 libraryContentPadding(bottomInset)（同一份间距真源）",
            src.hasSnippet("contentPadding = libraryContentPadding(bottomInset)"),
        )
    }

    /** 「全部会话」的开/关状态要能跨「去对比页 → 返回」保住（回来仍停在那一页）。 */
    @Test
    fun allSessionsSurvivesNavigation() {
        val src = stripComments(home)
        assertTrue(
            "showAllSessions 必须用 rememberSaveable（remember 会在返回时被重建 → 落回历史页）",
            src.hasSnippet("var showAllSessions by rememberSaveable { mutableStateOf(false) }"),
        )
    }

    /** 历史页表头**不再自带 top 内边距**（页面已有 8dp，再叠一倍就比「视频」tab 低）。 */
    @Test
    fun historyHeaderStartsWithTheSameTopInsetAsOtherTabs() {
        val src = stripComments(home)
        assertTrue(
            "「对比会话」表头不许再写 top = 8.dp（否则比「视频」tab 首条内容低一倍）",
            !src.hasSnippet("Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 8.dp),"),
        )
    }

    /** 「全部会话」：顶栏不吃窗口 inset + 进出有淡入淡出。 */
    @Test
    fun allSessionsPageAlignsAndFades() {
        val src = stripComments(home)
        assertTrue(
            "该页现在是根层整窗页：顶栏用默认窗口 inset（不再归零）",
            !src.hasSnippet("windowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),"),
        )
        assertTrue(
            "全部会话与设置二级页**同一套整屏滑**（进场形态只有一种，调用方不再挑 —— 三处动画各写一套正是\n" +
                "用户 2026-10-31 报「收藏夹下钻、全部会话、设置二级页观感不一样」的成因）",
            !src.hasSnippet("PredictivePageEnter") &&
                src.hasSnippet("name = \"all-sessions\""),
        )
        assertFalse(
            "全部会话不许自己注册返回（宿主里那份同时管普通返回与预测返回，按开关互斥）",
            src.hasSnippet("BackHandler(enabled = active"),
        )
        assertTrue(
            "底栏项不许带 ripple（反馈由共享药丸的移动承担）",
            src.hasSnippet("indication = null,"),
        )
    }
}
