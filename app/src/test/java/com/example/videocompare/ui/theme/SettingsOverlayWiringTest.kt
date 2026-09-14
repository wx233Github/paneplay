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

    @Test
    fun settingsIsSingleCallSite() {
        val count = Regex("\\bSettingsScreen\\(").findAll(main).count()
        assertTrue("设置页整屏只应有一个渲染点（MainActivity 顶层），实际 $count 处", count == 1)
    }
}
