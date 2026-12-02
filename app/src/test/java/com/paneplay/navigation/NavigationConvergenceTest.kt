package com.paneplay.navigation

import com.paneplay.stripComments
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import com.paneplay.hasSnippet

/**
 * 导航判据收口的门（阶段 9）。
 *
 * ## 为什么这类门是必需的
 * `AppDestination` 是枚举，而全仓**没有一处穷尽 `when`**（都是 if/比较）—— 所以新增一个目的地时
 * 编译器不会提醒任何一处。阶段 6 加 `PLAYER` 时正是靠人工清点 56 处引用，才发现
 * `appDestination != AppDestination.PROJECTS` 这个写法会**静默把播放页也算进比较工作台**。
 *
 * ## 本门锁的是「问哪一类问题用哪个判据」
 * - **覆盖页**（在不在首页之上）→ `isOverlayPage`
 * - **比较工作台**（工作区 + 检查页，共用同一批播放器与同一个会话）→ `isCompareWorkbench`
 * - **具体某一页**（检查页的表面回收、播放页的 PiP 与返回分支）→ 照旧点名枚举，
 *   因为那些判定本来就只对那一页成立，收口反而会把语义弄糊。
 *
 * 判据一律在**剥掉注释**的源码上算（本会话已多次踩到「注释里写着同样的字面量」）。
 */
class NavigationConvergenceTest {

        /**
     * 播放页的**行为**已按既有约定搬到 `MainActivityPlayer.kt`（状态仍留在 MainActivity）。
     * 故判据在这两个文件上合并搜索 —— 只读 MainActivity 会让搬家后的门指向空处
     * （函数找不到 → 假红；`contains` 类断言更糟：会静默变成恒假/恒真）。
     */
private val main = File("src/main/java/com/paneplay/MainActivity.kt").readText() +
        "\n" + File("src/main/java/com/paneplay/MainActivityPlayer.kt").readText()


    /**
     * `!= AppDestination.PROJECTS` 这个写法**必须绝迹**。
     *
     * 它不是「不是首页」，而是「是不是覆盖页」—— 两者在只有一个覆盖页时碰巧等价，
     * 多一个目的地就静默错（阶段 6 的 PLAYER 就是那个多出来的）。
     */
    @Test
    fun theDangerousNotProjectsIdiomIsGone() {
        assertFalse(
            " 不得再写 `!= AppDestination.PROJECTS`：要问「是不是覆盖页」就用 `isOverlayPage`，" +
                "要问「是不是某一页」就直接点名那一页。这个写法在新增目的地时会静默把它算进来",
            stripComments(main).hasSnippet("!= AppDestination.PROJECTS"),
        )
    }

    /** 「首页可见」两处必须走 `isOverlayPage`，不再逐个点名枚举。 */
    @Test
    fun homeVisibilityIsAskedThroughTheOverlayPredicate() {
        val code = stripComments(main)
        assertTrue(
            "顶部提示只在首页可见（覆盖页都盖在它上面）：判据走 `isOverlayPage`",
            code.hasSnippet("statusMessage = if (appDestination.isOverlayPage) null else statusMessage"),
        )
        assertTrue(
            "入场动画复位只在回到「没有任何覆盖页的首页」时做：判据同样走 `isOverlayPage`",
            code.hasSnippet("if (!appDestination.isOverlayPage)"),
        )
    }

    /**
     * 退到后台的存盘判据必须是**比较工作台**。
     *
     * 原先写 `== COMPARE`：在检查页退到后台就不存盘，而检查页用的是同一批播放器与同一个会话
     * （用户从检查页切走再回来，恢复的是更早的快照）。这是阶段 9 审计查出的真缺陷。
     */
    @Test
    fun stopSavesTheWorkbenchSessionAndThePlayerProgress() {
        val code = stripComments(main)
        assertTrue(
            "退到后台必须按**工作台**存会话（`== COMPARE` 会漏掉检查页）",
            code.hasSnippet("if (appDestination.isCompareWorkbench) saveSession()"),
        )
        assertTrue(
            "播放页退到后台同样要存进度：R19 起它会继续在后台播，进程被回收时不存就丢进度",
            code.hasSnippet("if (appDestination == AppDestination.PLAYER) {") &&
                code.hasSnippet("savePlayerProgress("),
        )
        assertEquals(
            "进度回写只能有一份实现（`savePlayerProgress`）",
            1,
            Regex("fun (?:MainActivity\\.)?savePlayerProgress\\(").findAll(code).count(),
        )
        assertEquals(
            "每个调用点都要走它：定义 1 + 退出播放页 1 + 退到后台 1 + 换片落地上一支 1 + 播完记满 1 = 5。" +
                "各调用点自己 new 一个 `RecentVideo` 的话，「存了什么字段」迟早不一致",
            5,
            Regex("savePlayerProgress\\(").findAll(code).count(),
        )
        assertTrue(
            "换片与播完这两条路径也必须落地进度（用户 2026-11-07 报「看完跳到下一支变未看」）",
            code.hasSnippet("host.savePlayerProgress(previous, positionMs, previous.durationMs)") &&
                code.hasSnippet("host.savePlayerProgress(request, durationMs, durationMs)"),
        )
    }

    /** `wasBuiltFromTheWorkbench`：具体页判定仍照旧点名枚举，不得为了「统一」而收口。 */
    @Test
    fun pageSpecificChecksKeepNamingTheirPage() {
        val code = stripComments(main)
        assertTrue(
            "检查页的表面回收只对检查页成立，必须继续点名 INSPECT（收成 isOverlayPage 会把播放页也算进去，误回收表面）",
            code.hasSnippet("if (appDestination == AppDestination.INSPECT)"),
        )
        assertTrue(
            "播放页的 PiP 自动进入只对播放页成立，必须继续点名 PLAYER",
            code.hasSnippet("setAutoEnterEnabled(appDestination == AppDestination.PLAYER)"),
        )
    }
}
