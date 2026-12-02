package com.paneplay.navigation

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import com.paneplay.hasSnippet

/**
 * 覆盖页预测返回的**结构门**：只剩一份实现，且该实现在宿主里。
 *
 * 挡的是 2026-10-27/28 反复出现的那一类退化：三页各写一套处理器/变换/压暗，
 * 单看每一处都"接线正确"，真机上却是「同一发返回、三页三个观感」。
 * 这类门只能判源码结构（Compose 手势无法在 JVM 单测里真滑）；像素由
 * `PredictivePageBackHostRenderTest`（testDebug）量。
 */
class PredictiveBackCoverageTest {

    private fun strip(path: String): String =
        File("src/main/java/com/paneplay/$path").readText().lineSequence()
            .filterNot { it.trimStart().startsWith("//") || it.trimStart().startsWith("*") }
            .joinToString("\n")

    /** 取某个函数体（从 `fun x(` 起到下一个同缩进的 `}`）。 */
    private fun bodyOf(source: String, signature: String): String {
        val start = source.indexOf(signature)
        assertTrue("找不到函数：$signature", start >= 0)
        val end = source.indexOf("\n    }\n", start)
        return if (end < 0) source.substring(start) else source.substring(start, end + 5)
    }

    @Test
    fun overlayPagesDoNotRegisterTheirOwnBackHandlers() {
        listOf(
            "ui/theme/SettingsDialog.kt",
            "feature/home/HomeScreen.kt",
            "feature/home/FolderScopeSheet.kt",
        ).forEach { path ->
            val src = strip(path)
            assertFalse(
                "$path 不许自己注册预测返回：手势、压暗、变换统一由 PredictivePageBackHost 承担",
                src.hasSnippet("PredictiveBackHandler("),
            )
        }
        listOf("ui/theme/SettingsDialog.kt", "feature/home/FolderScopeSheet.kt").forEach { path ->
            assertFalse(
                "$path 不许自己注册普通返回（预测开着/关着都被宿主接管）",
                strip(path).hasSnippet("BackHandler("),
            )
        }
    }

    @Test
    fun overlayPagesDoNotTransformThemselves() {
        listOf(
            "ui/theme/SettingsDialog.kt",
            "feature/home/FolderScopeSheet.kt",
        ).forEach { path ->
            val src = strip(path)
            assertFalse(
                "$path 不许再自己套预测返回变换（位移/圆角/压暗），否则又会和别的页不一样",
                src.hasSnippet("foregroundShiftPx(") || src.hasSnippet("backgroundScrimAlpha("),
            )
        }
        val home = strip("feature/home/HomeScreen.kt")
        assertFalse(
            "全部会话页不许再自己挂 predictivePageBack / 全局压暗",
            home.hasSnippet("predictivePageBack") || home.hasSnippet("OverlayBackScrim"),
        )
    }

    @Test
    fun everyOverlayPageGoesThroughTheHost() {
        assertTrue(
            "设置二级页必须走宿主（底页 = 设置首页）",
            strip("ui/theme/SettingsDialog.kt").hasSnippet("PredictivePageBackHost("),
        )
        val home = strip("feature/home/HomeScreen.kt")
        assertTrue("全部会话必须走宿主", home.hasSnippet("name = \"all-sessions\""))
        assertTrue("显示范围/管理文件夹必须走宿主", home.hasSnippet("name = \"folder-scope\""))
        assertTrue(
            "范围页必须在「全部会话」宿主之外（层级：tab → 设置 → 全部会话 → 范围页）",
            home.indexOf("name = \"folder-scope\"") < home.indexOf("name = \"all-sessions\""),
        )
        // 采样层必须包住所有页面层：玻璃底栏要采到"最上面那一页"
        val recordIndex = home.indexOf("barGlassRecorder(bottomBarStyle, barBackdrop)")
        assertTrue("底栏采样层必须包住页面层", recordIndex >= 0)
        assertTrue(
            "采样层必须在页面容器上（早于第一个宿主），而不是挂在 Scaffold 内容区",
            recordIndex < home.indexOf("name = \"folder-scope\""),
        )
    }

    @Test
    fun hostOwnsBackdropParallaxScrimAndForeground() {
        val host = strip("navigation/PredictivePageBackHost.kt")
        assertTrue("底页必须补位", host.hasSnippet("backgroundShiftPx("))
        assertTrue("底页必须压暗", host.hasSnippet("backgroundScrimAlpha("))
        assertTrue("前景必须位移", host.hasSnippet("foregroundShiftPx("))
        assertTrue("打断必须从当前位移续上", host.hasSnippet("interruptStart("))
        assertTrue("手势进度必须走统一映射", host.hasSnippet("applyGestureProgress("))
        assertTrue(
            "两条返回通路必须按开关互斥（同时 enabled 会处理两次），且都只在宿主激活时登记；" +
                "2026-11-15 起宿主只有「压层级页」一种形态（设置已是内容区目的地，不再走宿主）",
            host.hasSnippet("enabled = active && predictiveEnabled") &&
                host.hasSnippet("enabled = active && !predictiveEnabled") &&
                !host.hasSnippet("consumesBack"),
        )
        assertTrue("提交期间必须吞掉新手势", host.hasSnippet("state.commitAnimating"))
        assertTrue("顶栏 ← 必须走同一条滑出补间", host.hasSnippet("fun animateOut()"))
        // 顺序即优先级：`OnBackPressedDispatcher` 后注册的优先，Compose 按组合顺序注册。
        // 处理器写在 backdrop/content 之前 = 嵌在底页里的那一层反排到本页之后注册 → 手势被
        // 看不见的底页吃掉（真机 2026-10-29「第一次没反应，第二次才轮到自己」）。
        // 行为面由 `BackPriorityTest`（两层宿主真实派发）守，这里锁住源码顺序不许回退。
        val contentLine = host.indexOf("content { state.animateOut() }")
        val predictiveLine = host.indexOf("PredictiveBackHandler(")
        val plainLine = host.indexOf("BackHandler(enabled = active && !predictiveEnabled)")
        assertTrue(
            "返回处理器必须写在层栈之后（顺序即优先级）：content@$contentLine predictive@$predictiveLine plain@$plainLine",
            contentLine in 1 until predictiveLine && contentLine < plainLine,
        )
        // 但「写在后面」只解决同一拍组合：真正决定优先级的是**注册时刻**
        // （activity-compose 1.10 字节码：两个 helper 都在 `DisposableEffect(dispatcher, lifecycleOwner)`
        // 里 `addCallback`，只注册一次；`enabled` 变化只翻 `isEnabled`、不重排队列）。
        // 设置页整页在 `AnimatedVisibility(visible = settingsOpen)` 里、打开设置时才组合，
        // 它内部二级页宿主因此注册得比常驻的显示范围页更晚 → 永久压在最上面（真机第一次没反应的真正原因）。
        // 修法：只在「active 变真」时 +1 激活代次，并用它包住这一组处理器（remove + add = 登顶）；
        // active 变假不重建，守住「常驻组合、只翻 enabled」纪律。
        val epochDecl = host.indexOf("var activationEpoch by remember { mutableIntStateOf(0) }")
        val epochBump = host.indexOf("activationEpoch++")
        val activeBranch = host.indexOf("LaunchedEffect(active) {")
        val shownBranch = host.indexOf("} else if (state.shown) {")
        val keyLine = host.indexOf("key(activationEpoch)")
        assertTrue(
            "激活代次必须在 active 变真时 +1，不在退场分支里重建：" +
                "decl@$epochDecl bump@$epochBump activeBranch@$activeBranch shownBranch@$shownBranch",
            epochDecl in 1 until epochBump && epochBump in activeBranch until shownBranch,
        )
        assertTrue(
            "两条返回处理器必须被 key(activationEpoch) 包住（成为页面即重新登记 = 登顶）：key@$keyLine predictive@$predictiveLine plain@$plainLine",
            keyLine in 1 until predictiveLine && keyLine < plainLine,
        )
        // 外部把 active 置空（切底栏项 / 关设置连带收范围页）时也必须**播完**退场再收，
        // 否则那两条路径是硬切。收法统一是**页面过渡**（1/14 + 淡，与底栏切页同族）。
        // 2026-11-15：设置不再是宿主页（它成了内容区的一个目的地，整屏横移由内容区的
        // `destinationPagerSpec()` 负责），宿主里那套「底栏目的地」分支随之撤除，
        // 因此这里同时钉住「宿主不再有第二形态」——`consumesBack` / `kind` 不许复活。
        assertTrue(
            "外部置空必须播完退场再收（shown/exiting + 页面过渡补间），且宿主只剩一种收法",
            host.hasSnippet("internal var shown by mutableStateOf(false)") &&
                host.hasSnippet("internal var exiting by mutableStateOf(false)") &&
                host.hasSnippet("} else if (state.shown) {") &&
                host.hasSnippet("durationMs = PredictiveBackMotion.PAGE_TRANSITION_MS") &&
                !host.hasSnippet("consumesBack") &&
                !host.hasSnippet("PredictivePageKind"),
        )
        assertTrue(
            "底页补位与压暗只在**手势/提交段**生效",
            host.hasSnippet("if (state.shown && !state.entering && !state.exiting && p > 0f)"),
        )
        // 前景只在 shown 时组合：常驻组合等于每次进首页都白建一遍列表页
        assertTrue(
            "前景必须按 shown 条件组合",
            Regex("if \\(state\\.shown\\) \\{\\s*\\n\\s*Box\\(").containsMatchIn(host),
        )
        assertTrue(
            "外部置空时调用方要用快照续画（否则退场画的是空白）",
            strip("feature/home/HomeScreen.kt").hasSnippet("val scopeToRender = folderScope ?: lastFolderScope"),
        )
    }

    @Test
    fun settingsRootDoesNotSwallowBack() {
        val settings = strip("ui/theme/SettingsDialog.kt")
        assertFalse(
            "设置首页不再有「关页」处理器：按返回应当直接回桌面（真机 2026-10-28）",
            settings.hasSnippet("onCloseSettings"),
        )
        val main = strip("MainActivity.kt")
        assertFalse(
            "宿主那条「设置开着就关设置」的兜底 BackHandler 必须删掉，否则回不到桌面",
            main.hasSnippet("BackHandler(enabled = settingsOpen"),
        )
        assertFalse(
            "设置页的遗留预测返回状态（无写入方）必须清干净",
            main.hasSnippet("settingsPredictiveProgress") || main.hasSnippet("settleSettingsPredictive"),
        )
    }

    @Test
    fun folderScopeClosesTogetherWithSettings() {
        val main = strip("MainActivity.kt")
        val body = bodyOf(main, "private fun closeSettings()")
        assertTrue(
            "关设置必须一并收起范围页：少了这一句，点底栏其它项时界面不变（真机 2026-10-28）",
            body.hasSnippet("folderScopeSheet = null"),
        )
        val home = strip("feature/home/HomeScreen.kt")
        assertTrue(
            "切 tab 必须收起「全部会话」整页（否则只有药丸动、界面不变）",
            home.hasSnippet("if (showAllSessions) showAllSessions = false"),
        )
    }

    @Test
    fun legacyGlobalBackdropRegistryIsGone() {
        assertFalse(
            "全局 depth/层号注册表已退役：它让三页各写各的层号，压暗与页面进度脱钩",
            File("src/main/java/com/paneplay/navigation/OverlayBackBackdrop.kt").exists(),
        )
        val host = strip("navigation/PredictivePageBackHost.kt")
        assertFalse("宿主管的页不许再回头读全局层号", host.hasSnippet("OverlayBackBackdrop"))
    }
}
