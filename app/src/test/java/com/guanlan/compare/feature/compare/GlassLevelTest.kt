package com.guanlan.compare.feature.compare

import com.guanlan.compare.ui.glass.BottomBarStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import com.guanlan.compare.ui.glass.ToolbarGlassMode
import com.guanlan.compare.ui.glass.PanelGlassMode
import com.guanlan.compare.ui.glass.SliderGlassMode
import com.guanlan.compare.ui.glass.GlassLevel

/**
 * 总档 ↔ 四处档位的映射必须**四路都通**（新增一档时漏一条映射，这里会红）。
 *
 * 这层映射存在的意义：四处原本各是一枚三选一，同一档要在四个枚举里各写一遍；
 * 映射一旦单向，改总档就会出现「底栏变了、工具栏没变」这种半截状态，而且编译得过。
 */
class GlassLevelTest {

    @Test
    fun everySurfaceRoundTripsThroughTheLevel() {
        GlassLevel.entries.forEach { level ->
            assertEquals(level, level.toBottomBarStyle().toGlassLevel())
            assertEquals(level, level.toToolbarGlassMode().toGlassLevel())
            assertEquals(level, level.toPanelGlassMode().toGlassLevel())
            assertEquals(level, level.toSliderGlassMode().toGlassLevel())
        }
    }

    @Test
    fun theDefaultLevelMeansNoGlassAnywhere() {
        assertEquals(BottomBarStyle.MD3, GlassLevel.DEFAULT.toBottomBarStyle())
        assertEquals(ToolbarGlassMode.DEFAULT, GlassLevel.DEFAULT.toToolbarGlassMode())
        // 面板的「默认」在它自己的枚举里叫 OFF（不挂采样层），语义必须对齐 DEFAULT
        assertEquals(PanelGlassMode.OFF, GlassLevel.DEFAULT.toPanelGlassMode())
        assertEquals(SliderGlassMode.DEFAULT, GlassLevel.DEFAULT.toSliderGlassMode())
    }

    @Test
    fun anUnknownStoredValueFallsBackToTheDefaultLevel() {
        assertEquals(GlassLevel.DEFAULT, GlassLevel.fromStoredValue(null))
        assertEquals(GlassLevel.DEFAULT, GlassLevel.fromStoredValue("SOMETHING_NEW"))
        assertEquals(GlassLevel.LIQUID, GlassLevel.fromStoredValue("LIQUID"))
    }

    @Test
    fun fourEqualCornersMigrateToThatLevelWithOverrideOff() {
        val snapshot = migrateGlassLevel(
            toolbar = ToolbarGlassMode.FROSTED,
            panel = PanelGlassMode.FROSTED,
            slider = SliderGlassMode.FROSTED,
            bar = BottomBarStyle.FROSTED_CAPSULE,
            storedLevel = null,
            storedOverride = false,
        )
        assertEquals(GlassLevel.FROSTED, snapshot.level)
        assertFalse("四处一致时不该自动打开覆盖", snapshot.overrideEnabled)
    }

    @Test
    fun mixedCornersKeepTheirValuesBehindAnEnabledOverride() {
        val snapshot = migrateGlassLevel(
            toolbar = ToolbarGlassMode.LIQUID,
            panel = PanelGlassMode.OFF,
            slider = SliderGlassMode.FROSTED,
            bar = BottomBarStyle.MD3,
            storedLevel = null,
            storedOverride = false,
        )
        // 总档取底栏那一级：用户一眼看到的那处档位不会在打开设置页的瞬间变掉
        assertEquals(GlassLevel.DEFAULT, snapshot.level)
        assertTrue("四处不同级必须打开覆盖，否则一进设置页就被总档改掉", snapshot.overrideEnabled)
    }

    @Test
    fun aStoredLevelWinsOverTheFourLegacyKeys() {
        val snapshot = migrateGlassLevel(
            toolbar = ToolbarGlassMode.DEFAULT,
            panel = PanelGlassMode.OFF,
            slider = SliderGlassMode.DEFAULT,
            bar = BottomBarStyle.MD3,
            storedLevel = "LIQUID",
            storedOverride = true,
        )
        assertEquals(GlassLevel.LIQUID, snapshot.level)
        assertTrue(snapshot.overrideEnabled)
    }
}
