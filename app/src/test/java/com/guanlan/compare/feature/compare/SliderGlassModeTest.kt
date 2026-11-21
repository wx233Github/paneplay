package com.guanlan.compare.feature.compare

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import com.guanlan.compare.ui.glass.SliderGlassMode

/**
 * 滑块条（音量条 / 亮度条）各档参数的门（纯逻辑，无需设备/渲染）。
 *
 * ## 为什么需要它
 * 本档要覆盖三个落点（工具栏全局音量 / 工具栏屏幕亮度 / 逐路·裁剪档内嵌音量），
 * 全部走共用件 `PopoverSliderBar`。参数写错的表现与面板档同源：
 * **两档取值相同 ⇒ 用户报「选了液态玻璃没效果」**（面板档已真实发生过一次，
 * 见 `PanelGlassModeTest` 的注释），而这类缺陷编译得过、离线出图也看不出来。
 *
 * 判据取自需求（档位语义与几何必然），不取自实现：
 * - 「毛玻璃」= 只模糊不折射 ⇒ 折射带必须为 0；
 * - 「液态玻璃」= 边缘真折射 ⇒ 折射带必须 > 0，且 `amount = 2 × band`（库约定）；
 * - **折射带必须严格小于外壳半高**（库着色器 `if (-sd >= refractionHeight) return 原样;`，
 *   作用带 ≥ 半高时整条都落在带内、边缘采样被推到元素之外 ⇒ 「整片被拉糊」）。
 */
class SliderGlassModeTest {

    @Test
    fun frostedModeDoesNotRefract() {
        assertEquals(
            "「毛玻璃」档的折射带必须为 0（lens 不参与）——语义是只模糊不折射",
            0.dp,
            SliderGlassMode.FROSTED.spec.band,
        )
        assertEquals(
            "「毛玻璃」档的折射位移必须为 0（amount 跟随 band）",
            0.dp,
            SliderGlassMode.FROSTED.spec.amount,
        )
    }

    @Test
    fun liquidModeRefracts() {
        assertTrue(
            "「液态玻璃」档必须真的折射（band > 0），否则这一档与毛玻璃无法区分",
            SliderGlassMode.LIQUID.spec.band > 0.dp,
        )
        assertEquals(
            "本项目既有约定：折射位移 = 2 × band（同胶囊档 12/24、面板档 40/80）",
            SliderGlassMode.LIQUID.spec.band * 2,
            SliderGlassMode.LIQUID.spec.amount,
        )
    }

    /**
     * **几何门**：折射作用带必须严格小于外壳半高，且按高度比例取值。
     *
     * 这条**不能**靠「看代码里写了多少」判——必须由 [SliderShellHeight] 与 [SliderRefractionBand]
     * 算出，改坏任一边都变红（胶囊档曾取 24dp = 半高 24dp，真机报「这不是毛玻璃吗」）。
     * 比例取 25%（同胶囊 12/48）：作用带的观感正比于「占元素高度的比例」而非绝对值，
     * 故外壳改高时这条门会要求作用带同步跟上。
     */
    @Test
    fun refractionBandStaysInsideSliderShell() {
        val halfHeight = SliderShellHeight / 2
        listOf(SliderGlassMode.DEFAULT, SliderGlassMode.FROSTED).forEach { mode ->
            assertEquals(
                "$mode 不应折射（band 必须为 0，否则会误加透镜）",
                0.dp,
                mode.spec.band,
            )
        }
        assertTrue(
            "滑块条折射带 ${SliderRefractionBand} 必须严格小于外壳半高 $halfHeight：" +
                "作用带 ≥ 半高时整条都落在带内、边缘采样被推到元素之外，观感是「整片被拉糊」= 毛玻璃",
            SliderRefractionBand < halfHeight,
        )
        assertEquals(
            "折射带必须按外壳高度定比例（25%，同胶囊 12/48），不能照抄别处的绝对值",
            SliderShellHeight.value / 4f,
            SliderRefractionBand.value,
            0.01f,
        )
    }

    /**
     * **两档必须在「大面积可见」的维度上区分开**——判据落在表面色上（同面板结论）。
     *
     * 滑块条整条都画表面色，是唯一覆盖全元素的旋钮；而模糊差异在「一条 3dp 细轨道 + 40dp 行高」
     * 的小件上会被明显摊薄。门槛 20 个百分点与面板档同源（实测 55% : 30% 肉眼明确可分）。
     */
    @Test
    fun modesDifferInLargeAreaVisibility() {
        val frosted = SliderGlassMode.FROSTED.spec.surfaceAlpha
        val liquid = SliderGlassMode.LIQUID.spec.surfaceAlpha
        assertTrue(
            "两档表面色差距不足 20 个百分点（毛玻璃 $frosted / 液态 $liquid）：" +
                "表面色是唯一大面积可见的旋钮，两档必须在这里拉开",
            abs(frosted - liquid) >= 0.20f,
        )
        assertTrue(
            "毛玻璃必须比液态玻璃**更实**（雾 vs 透）：毛玻璃 $frosted 应 > 液态 $liquid",
            frosted > liquid,
        )
    }

    /** 阈值 2.5× 从面板档的真机缺陷反推（8/4 = 2.0× 被报「两档没区别」），不锁死当前值。 */
    @Test
    fun frostedBlurIsVisiblyStrongerThanLiquid() {
        val frosted = SliderGlassMode.FROSTED.spec.blur
        val liquid = SliderGlassMode.LIQUID.spec.blur
        assertTrue(
            "两档模糊差距不足 2.5×（毛玻璃 $frosted / 液态 $liquid）：2.0× 那一版已被真机报「两档一样」",
            frosted.value >= liquid.value * 2.5f,
        )
    }

    /** 逐档取参数（不得写成常量）：两档至少要在模糊与折射带上有一处不同。 */
    @Test
    fun frostedAndLiquidDifferInAppearance() {
        val sameBlur = SliderGlassMode.FROSTED.spec.blur == SliderGlassMode.LIQUID.spec.blur
        val sameBand = SliderGlassMode.FROSTED.spec.band == SliderGlassMode.LIQUID.spec.band
        assertTrue(
            "毛玻璃与液态玻璃两档参数完全相同 ⇒ 两档外观必然一样，用户会报「选了液态玻璃没效果」",
            !(sameBlur && sameBand),
        )
        assertNotEquals(
            "两档的折射带必须不同（一档 0、一档 >0）",
            SliderGlassMode.FROSTED.spec.band,
            SliderGlassMode.LIQUID.spec.band,
        )
    }

    /** 默认档不能带任何效果，否则等于默认档也在白付绘制开销。 */
    @Test
    fun defaultModeHasNoEffects() {
        assertEquals(0.dp, SliderGlassMode.DEFAULT.spec.blur)
        assertEquals(0.dp, SliderGlassMode.DEFAULT.spec.band)
        assertEquals(0.dp, SliderGlassMode.DEFAULT.spec.amount)
        assertEquals(0f, SliderGlassMode.DEFAULT.spec.surfaceAlpha, 0f)
        assertTrue("默认档必须是 isGlass=false（连录制层都不挂）", !SliderGlassMode.DEFAULT.isGlass)
        assertTrue(
            "毛玻璃与液态玻璃都必须是 isGlass=true",
            SliderGlassMode.FROSTED.isGlass && SliderGlassMode.LIQUID.isGlass,
        )
    }

    /** 旧存档没有这个键：未知值必须静默回落默认档，不得崩。 */
    @Test
    fun unknownStoredValueFallsBackToDefault() {
        assertEquals(SliderGlassMode.DEFAULT, SliderGlassMode.fromStoredValue(null))
        assertEquals(SliderGlassMode.DEFAULT, SliderGlassMode.fromStoredValue(""))
        assertEquals(SliderGlassMode.DEFAULT, SliderGlassMode.fromStoredValue("garbage"))
        assertEquals(SliderGlassMode.LIQUID, SliderGlassMode.fromStoredValue("LIQUID"))
        assertEquals(SliderGlassMode.FROSTED, SliderGlassMode.fromStoredValue("FROSTED"))
    }
}
