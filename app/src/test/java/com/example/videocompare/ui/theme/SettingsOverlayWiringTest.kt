package com.example.videocompare.ui.theme

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 设置页承接层的形状门（源码级）。
 *
 * 本次改造把设置从「两个宿主各自弹 Dialog」改成「MainActivity 顶层整屏覆盖层」，
 * 这条链路里有两个**编译期管不到**的收尾，必须机器判：
 *
 * ① 覆盖层的关闭回调必须走 `closeSettings()` 而不是 `settingsOpen = false`——
 *    后者会跳过「关页后恢复播放」那一步，表现为「进设置前在播、出来就停了」；
 * ② 覆盖层块必须写在项目库 `Box` 之外（与它平级），否则会被塞进那个 Box 的布局里
 *    （Box 是「常驻底层」的那个，缩进对不上就是层级搞错）。
 */
class SettingsOverlayWiringTest {
    private val main get() = File("src/main/java/com/example/videocompare/MainActivity.kt").readText()

    @Test
    fun overlayCloseGoesThroughCloseSettings() {
        val src = main
        assertTrue("覆盖层的 onDismiss 必须走 closeSettings()", src.contains("onDismiss = { closeSettings() },"))
        assertTrue("打开设置必须走 openSettings()（它负责暂停与记忆播放意图）", src.contains("onOpenSettings = ::openSettings"))
        assertTrue("不得直接把开关写 false 当关闭：会跳过恢复播放", !src.contains("onDismiss = { settingsOpen = false }"))
        assertTrue("handleBack 必须调 closeSettings", src.contains("private fun closeSettings()"))
    }

    /**
     * 预测返回进度的**成对**约束（两条一起才安全，各自单用都出过真机故障）：
     *
     * ① `openSettings()` 必须清零——上一次关闭若还在退场动画里，覆盖层是被复用的、
     *    `onDispose` 不触发，progress 停在 1 会把整页平移出屏，用户点不到顶栏的 ×；
     * ② 复位必须在覆盖层 `DisposableEffect.onDispose` 里——放到 `closeSettings()`
     *    同拍复位会在淡出期间恢复 identity，表现为「退出设置页时闪一下设置页画面」。
     */
    @Test
    fun predictiveProgressResetIsPaired() {
        val src = main
        assertTrue(
            "openSettings() 必须把预测返回进度清零（否则退场动画期间重开设置会点不到 ×）",
            Regex("private fun openSettings\\(\\)\\s*\\{[^}]*settingsPredictiveProgress\\.floatValue = 0f", RegexOption.DOT_MATCHES_ALL)
                .containsMatchIn(src),
        )
        assertTrue(
            "复位必须在覆盖层 DisposableEffect.onDispose 里（不得放进 closeSettings：会闪一下旧画面）",
            src.contains("onDispose {") && Regex("onDispose \\{[^}]*settingsPredictiveProgress", RegexOption.DOT_MATCHES_ALL)
                .containsMatchIn(src),
        )
        // ③ 重开时必须**作废**还在跑的关页补间：否则那一发动画下一帧把 progress 顶回 1
        //    （页面飞走），末尾还会执行它捕获的 `closeSettings()` 把刚开的设置关掉
        //    ——「返回后立刻点设置偶尔没反应」的机理。
        assertTrue(
            "openSettings() 必须 cancel 掉在跑的关页补间并 +1 代际号",
            Regex(
                "private fun openSettings\\(\\)[^}]*settingsSettleGeneration\\+\\+[^}]*settingsSettle\\?\\.cancel\\(\\)",
                RegexOption.DOT_MATCHES_ALL,
            ).containsMatchIn(src),
        )
    }

    /**
     * 回项目库三步的**顺序**门（源码级；真机两轮报障都出在这条顺序上）。
     *
     * 正确顺序：`appDestination = PROJECTS` → `applyOrientation()` → `saveSession()`。
     *
     * ① `applyOrientation()` 排在赋值**之前**：它读 `appDestination` 判要不要强制竖屏，
     *    此时还是 COMPARE → 算出普通偏好值 → 等于没转，只能等下一拍 `LaunchedEffect` 补救，
     *    用户看到「返回项目库后还要等一下才竖屏」；
     * ② 排在 `saveSession()` **之后**：存盘是主线程同步写盘（实测约 200ms），
     *    用户看到「先卡 200ms 再转屏」。
     */
    @Test
    fun returnToProjectsOrdersOrientationBetweenDestinationAndSave() {
        val src = main
        // 允许中间夹注释行，所以先按行过滤注释再比对——第一版正则因注释挡在中间而漏数。
        val code = src.lines().filterNot { it.trimStart().startsWith("//") }.joinToString("\n")
        // 契约 = 「落目的地」与「发转向请求」相邻（顺序不能反），且转向**不晚于** saveSession。
        // 中间允许夹收尾工作（pauseAll 等）——转屏只要不排在它后面就行。
        val pairs = Regex(
            "appDestination = AppDestination\\.PROJECTS\\s*\\n\\s*applyOrientation\\(\\)",
        ).findAll(code).count()
        assertTrue("回项目库必须出现「落目的地 → 发转向请求」的相邻连写（实际 $pairs 处）", pairs >= 2)
        assertTrue(
            "转屏不得排在 saveSession() 之后（那会先卡住写盘再转）",
            !Regex("saveSession\\(\\)\\s*\\n\\s*applyOrientation\\(\\)").containsMatchIn(code),
        )
        assertTrue(
            "转屏不得排在 pauseAll() 之后（真机日志：那中间隔 142ms 的多路暂停 + 表面拆除）",
            !Regex("pauseAll\\(\\)\\s*\\n\\s*applyOrientation\\(\\)").containsMatchIn(code),
        )
        // 预测返回提交时**松手即发**转屏请求，不等 450ms 飞出动画跑完（真机日志实测：
        // 等到 onAnimationEnd 才发时，commit→configChange 隔了 604ms = 用户报的「等一下」）。
        assertTrue(
            "提交段（settlePredictiveBack）必须提前发转屏请求",
            Regex(
                "if \\(appDestination == AppDestination\\.COMPARE\\) \\{\\s*\\n\\s*applyOrientation\\(AppDestination\\.PROJECTS\\)",
            ).containsMatchIn(src),
        )
        // 提前发了就要能收回来：手势取消（cancelled）时必须还原方向
        assertTrue(
            "手势取消分支必须还原方向（否则「手势取消了、屏幕却转竖了」）",
            Regex("if \\(cancelled\\)[^}]*applyOrientation\\(\\)", RegexOption.DOT_MATCHES_ALL)
                .containsMatchIn(src),
        )
    }

    /**
     * 二级页必须叠在一个**常驻**的首页层之上。
     *
     * 反例（真机报障「二级页返回先白屏一下」）：只有一层 Scaffold，底下什么都没有——
     * 离场动效把 alpha 推到 0 后露出的是一整屏空底色。修法是分两层：
     * 首页层恒在，二级页整层叠上去做离场动效，动效期间露出的是首页而不是空白。
     * 这个结构编译期查不出（写成 `if (currentGroup == null) SettingsHome(...)` 完全合法），
     * 只能靠本门。
     */
    @Test
    fun subPageFloatsAbovePersistentHomeLayer() {
        val src = File("src/main/java/com/example/videocompare/ui/theme/SettingsDialog.kt").readText()
        // 判据 = 「`SettingsHome` 之前最近的 `if (currentGroup == null) {` 之间没有闭合花括号」。
        // `[^}]*` 不能省：包住首页层的写法官检时中间会夹一层 `SettingsLayer(...) {`，
        // 只匹配紧邻的 `{\s*SettingsHome` 会**放过**那个反例（本门第一版就是假门，实测没红）。
        val guarded = Regex(
            "if \\(currentGroup == null\\) \\{[^}]*SettingsHome",
            RegexOption.DOT_MATCHES_ALL,
        )
        assertTrue(
            "首页层必须无条件渲染（写在 `if (currentGroup == null)` 里时，二级页离场会露出空白底）",
            !guarded.containsMatchIn(src),
        )
        assertTrue(
            "首页层要作为常驻底层调用 SettingsHome（且带 onOpen）",
            Regex("SettingsHome\\(\\s*\\n?\\s*onOpen =").containsMatchIn(src),
        )
        assertTrue(
            "二级页要叠在单独一层上（SettingsLayer + 离场变换 subFlip）",
            Regex("currentGroup\\?\\.let").containsMatchIn(src) && src.contains("modifier = subFlip"),
        )
    }

    @Test
    fun settingsIsSingleCallSite() {
        val count = Regex("\\bSettingsScreen\\(").findAll(main).count()
        assertTrue("设置页整屏只应有一个渲染点（MainActivity 顶层），实际 $count 处", count == 1)
    }
}
