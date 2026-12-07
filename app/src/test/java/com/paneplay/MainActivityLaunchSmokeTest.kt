package com.paneplay

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

/**
 * 启动崩溃门（2026-12-07 真机「打开 App 即闪退」的回归）。
 *
 * 根因：`MainActivity` 的属性初始化器里写了 `by mutableStateOf(settingsPrefs.mainToneEnabled())`。
 * 属性初始化器在 Activity **构造期**执行，早于 `attach()`，那时 baseContext 仍为 null，
 * `settingsPrefs`（`by lazy` → `getPreferences`）会抛 NullPointerException → 打开即闪退。
 *
 * 这类错误现有源码门和基于 `ComponentActivity` 的 UI 测试都抓不到（没有任何用例真正构造
 * `MainActivity`），所以单独落这一枚门。两道判据：
 * 1) 行为：构造一次 `MainActivity` 不抛异常（构造期不得触达 Context）。
 * 2) 源码：`MainActivity.kt` 不得出现「属性初始化器里读 settingsPrefs/getPreferences」，
 *    且持久值须在 onCreate 回填。
 */
@RunWith(RobolectricTestRunner::class)
class MainActivityLaunchSmokeTest {
    @Test
    fun constructingActivityDoesNotCrash() {
        // 不调用 create()/setup()：onCreate 会创建真实 ExoPlayer，不适合 Robolectric。
        // 仅「构造」即可复现「构造期读 Context」这类启动崩溃。
        val activity = MainActivity()
        assertNotNull(activity)
    }

    @Test
    fun mainActivityFieldsMustNotEagerReadContext() {
        val src = stripComments(File("src/main/java/com/paneplay/MainActivity.kt").readText())
        listOf(
            "by mutableStateOf(settingsPrefs",
            "by mutableStateOf(getPreferences",
            "by mutableStateOf(getSharedPreferences",
        ).forEach {
            assertFalse(
                "属性初始化器不得读 Context/settingsPrefs（会在构造期 NPE 导致启动闪退）：$it",
                src.contains(it),
            )
        }
        assertTrue(
            "主色调持久值应在 onCreate 回填：mainTone = settingsPrefs.mainToneEnabled()",
            src.contains("mainTone = settingsPrefs.mainToneEnabled()"),
        )
    }
}
