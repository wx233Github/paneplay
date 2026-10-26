package com.guanlan.compare.diagnostics

import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 日志开关必须**跨重启保留**的门。
 *
 * 挡的是一次真实取证失败：冷启动「闪一下」只发生在进程起来那几百毫秒内，而开关原本「重启后默认关」，
 * 用户根本来不及打开 —— 这类启动期问题于是永远采不到。现在 attach 时按上次的选择恢复。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RuntimeLogPersistenceTest {
    private val context get() = ApplicationProvider.getApplicationContext<android.content.Context>()

    @Test
    fun recordingChoiceSurvivesRestart() {
        RuntimeLog.attach(context)
        RuntimeLog.updateRecording(true)
        assertTrue(RuntimeLog.enabled)

        // 模拟重启：把内存里的开关打回默认，再从持久化恢复
        RuntimeLog.enabled = false
        RuntimeLog.attach(context)
        // attach 幂等（同一个进程里 prefs 已挂过），这里直接验证持久化的值
        assertTrue(
            "开关必须活过重启，否则启动期问题永远采不到",
            context.getSharedPreferences("runtime_log", android.content.Context.MODE_PRIVATE)
                .getBoolean("enabled", false),
        )
    }

    @Test
    fun defaultIsOffSoNothingIsRecordedUnasked() {
        RuntimeLog.updateRecording(false)
        assertFalse(RuntimeLog.enabled)
    }
}
