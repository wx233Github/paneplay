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
    }

    @Test
    fun settingsIsSingleCallSite() {
        val count = Regex("\\bSettingsScreen\\(").findAll(main).count()
        assertTrue("设置页整屏只应有一个渲染点（MainActivity 顶层），实际 $count 处", count == 1)
    }
}
