package com.guanlan.compare.settings

import android.content.Context
import android.content.SharedPreferences
import androidx.test.core.app.ApplicationProvider
import com.guanlan.compare.ui.theme.ColorSpecVersion
import com.guanlan.compare.ui.theme.ColorStyle
import com.guanlan.compare.ui.theme.ToneSeed
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * [SettingsPreferences] 的行为门：默认值与老实现一致、写入能读回、且**键名不变**。
 *
 * 键名断言是这枚门的重点：老存档里这些键已经存在，重构若把键名改了，用户升级后
 * 全部设置会静默回到默认（本项目反复踩过的坑）。所以这里直接对底层 SharedPreferences
 * 断言原始键名，而不是只看「模块自己读写一致」——后者用改名后的键也能自洽通过。
 */
@RunWith(RobolectricTestRunner::class)
class SettingsPreferencesTest {

    private lateinit var raw: SharedPreferences
    private lateinit var prefs: SettingsPreferences

    @Before
    fun setUp() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        raw = ctx.getSharedPreferences("settings_prefs_under_test", Context.MODE_PRIVATE)
        raw.edit().clear().commit()
        prefs = SettingsPreferences(raw)
    }

    @Test
    fun defaultsMatchPreviousBehaviour() {
        assertFalse(prefs.resumeLastState())
        assertFalse(prefs.predictiveBack())
        assertEquals(ToneSeed.fromStoredValue(null), prefs.toneSeed())
        assertNull(prefs.customSeed())
        assertTrue(prefs.tonePalette().isEmpty())
        assertFalse(prefs.dynamicColor())
        assertEquals(ColorStyle.fromStoredValue(null), prefs.colorStyle())
        assertEquals(ColorSpecVersion.fromStoredValue(null), prefs.colorSpecVersion())
        // 长按倍速缺省 = 2.0×（与 MainActivity.DEFAULT_HOLD_SPEED 一致）
        assertEquals(2.0f, prefs.holdSpeed(), 0.0f)
    }

    @Test
    fun writesRoundTrip() {
        prefs.setResumeLastState(true)
        prefs.setPredictiveBack(true)
        val seed = prefs.toneSeed()
        prefs.setToneSeed(seed)
        prefs.setCustomSeed(0x11223344)
        prefs.setTonePalette(listOf(0xFF0000, 0x00FF00))
        prefs.setDynamicColor(true)
        val style = prefs.colorStyle()
        prefs.setColorStyle(style)
        val spec = prefs.colorSpecVersion()
        prefs.setColorSpecVersion(spec)
        prefs.setHoldSpeed(3.5f)

        assertTrue(prefs.resumeLastState())
        assertTrue(prefs.predictiveBack())
        assertEquals(seed, prefs.toneSeed())
        assertEquals(0x11223344, prefs.customSeed())
        assertEquals(listOf(0xFF0000, 0x00FF00), prefs.tonePalette())
        assertTrue(prefs.dynamicColor())
        assertEquals(style, prefs.colorStyle())
        assertEquals(spec, prefs.colorSpecVersion())
        assertEquals(3.5f, prefs.holdSpeed(), 0.0f)
    }

    @Test
    fun keepsOriginalStorageKeys() {
        prefs.setResumeLastState(true)
        prefs.setPredictiveBack(true)
        prefs.setTonePalette(listOf(0xABCDEF))
        prefs.setDynamicColor(true)
        prefs.setHoldSpeed(1.25f)

        // 键名必须与重构前一致（老存档才能继续读到）
        assertTrue(raw.contains("resume_last_state"))
        assertTrue(raw.contains("predictive_back"))
        assertTrue(raw.contains("tone_palette"))
        assertTrue(raw.contains("dynamic_color"))
        assertTrue(raw.contains("hold_speed"))
        assertEquals(1.25f, raw.getFloat("hold_speed", 0f), 0.0f)
    }

    @Test
    fun toneSeedAndCustomSeedAreMutuallyExclusive() {
        prefs.setCustomSeed(0x01020304)
        prefs.setToneSeed(prefs.toneSeed())
        // 选固定色调会清掉自定义色
        assertNull(prefs.customSeed())
    }
}
