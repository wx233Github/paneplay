package com.paneplay.ui.glass

import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs
import com.paneplay.hasSnippet

/**
 * 底栏（胶囊玻璃档）参数与接线门。纯逻辑，无需设备与渲染。
 *
 * 判据全部照 [com.paneplay.ui.glass.SliderGlassModeTest] 的四条（那是同一个"固定高度元素
 * 分两档"的问题）：逐档取参 / 折射带严格小于半高且按高度定比例 / 两档表面色差 ≥20 个百分点 /
 * 两档模糊差 ≥2.5×。为什么必须逐条守：**两档取值相同 ⇒ 用户报「选了液态玻璃没效果」**，
 * 而这类缺陷编译得过、离线出图也看不出来（面板档已真实发生过一次）。
 *
 * 底栏还多一条独有判据：**默认档（MD3）必须完全不挂录制层**——挂着就每帧录整个内容区。
 */
class BottomBarGlassModeTest {

    @Test
    fun defaultStyleHasNoEffects() {
        assertEquals("默认档走 M3 NavigationBar，不带模糊", 0.dp, BottomBarStyle.MD3.spec.blur)
        assertEquals("默认档不折射", 0.dp, BottomBarStyle.MD3.spec.band)
        assertEquals("默认档不画表面色", 0f, BottomBarStyle.MD3.spec.surfaceAlpha, 0f)
        assertFalse("默认档必须是 isGlass=false（连采样源都不建）", BottomBarStyle.MD3.isGlass)
        assertTrue(
            "两档胶囊都必须是 isGlass=true",
            BottomBarStyle.FROSTED_CAPSULE.isGlass && BottomBarStyle.LIQUID_CAPSULE.isGlass,
        )
    }

    @Test
    fun frostedCapsuleDoesNotRefract() {
        assertEquals(
            "「毛玻璃」档的折射带必须为 0 —— 语义是只模糊不折射",
            0.dp,
            BottomBarStyle.FROSTED_CAPSULE.spec.band,
        )
        assertEquals(
            "「毛玻璃」档的折射位移必须为 0（amount 跟随 band）",
            0.dp,
            BottomBarStyle.FROSTED_CAPSULE.spec.amount,
        )
    }

    @Test
    fun liquidCapsuleRefracts() {
        assertTrue(
            "「液态玻璃」档必须真的折射（band > 0），否则这一档与毛玻璃无法区分",
            BottomBarStyle.LIQUID_CAPSULE.spec.band > 0.dp,
        )
        assertEquals(
            "本项目既有约定：折射位移 = 2 × band（同胶囊 12/24、面板 40/80、滑块条 10/20）",
            BottomBarStyle.LIQUID_CAPSULE.spec.band * 2,
            BottomBarStyle.LIQUID_CAPSULE.spec.amount,
        )
    }

    /**
     * **几何门**：折射带必须严格小于胶囊半高，且按高度比例取值。
     *
     * 判据由 [BottomBarHeight] 与 [BottomBarRefractionBand] **算出**，不写死数值：
     * 胶囊改高时这条会要求折射带同步跟上，不会出现「代码改了、门还守旧值」。
     * 库的着色器是 `if (-sd >= refractionHeight) return 原样;` —— 作用带 ≥ 半高时整条都落在带内、
     * 边缘采样被推到元素之外，观感是「整片被拉糊」= 毛玻璃（胶囊档曾取 24dp = 半高而真机报障）。
     */
    @Test
    fun refractionBandStaysInsideTheCapsule() {
        val halfHeight = CapsuleBarHeight / 2
        assertTrue(
            "折射带 $BottomBarRefractionBand 必须严格小于胶囊半高 $halfHeight",
            BottomBarRefractionBand < halfHeight,
        )
        assertEquals(
            "折射带必须按胶囊高度定比例（25%，同工具栏 12/48、滑块条 10/40），不能照抄别处的绝对值",
            CapsuleBarHeight.value / 4f,
            BottomBarRefractionBand.value,
            0.01f,
        )
    }

    @Test
    fun modesDifferInLargeAreaVisibility() {
        val frosted = BottomBarStyle.FROSTED_CAPSULE.spec.surfaceAlpha
        val liquid = BottomBarStyle.LIQUID_CAPSULE.spec.surfaceAlpha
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

    @Test
    fun frostedBlurIsVisiblyStrongerThanLiquid() {
        val frosted = BottomBarStyle.FROSTED_CAPSULE.spec.blur
        val liquid = BottomBarStyle.LIQUID_CAPSULE.spec.blur
        assertTrue(
            "两档模糊差距不足 2.5×（毛玻璃 $frosted / 液态 $liquid）：2.0× 那一版已被真机报「两档一样」",
            frosted.value >= liquid.value * 2.5f,
        )
    }

    @Test
    fun theTwoCapsuleTiersDifferInAppearance() {
        val sameBlur = BottomBarStyle.FROSTED_CAPSULE.spec.blur == BottomBarStyle.LIQUID_CAPSULE.spec.blur
        val sameBand = BottomBarStyle.FROSTED_CAPSULE.spec.band == BottomBarStyle.LIQUID_CAPSULE.spec.band
        assertTrue(
            "毛玻璃与液态玻璃两档参数完全相同 ⇒ 外观必然一样，用户会报「选了液态玻璃没效果」",
            !(sameBlur && sameBand),
        )
        assertNotEquals(
            "两档的折射带必须不同（一档 0、一档 >0）",
            BottomBarStyle.FROSTED_CAPSULE.spec.band,
            BottomBarStyle.LIQUID_CAPSULE.spec.band,
        )
    }

    @Test
    fun unknownStoredValueFallsBackToDefault() {
        assertEquals(BottomBarStyle.DEFAULT, BottomBarStyle.fromStoredValue(null))
        assertEquals(BottomBarStyle.DEFAULT, BottomBarStyle.fromStoredValue(""))
        assertEquals(BottomBarStyle.DEFAULT, BottomBarStyle.fromStoredValue("garbage"))
        // 枚举名才是存档形态（改名 = 老设置静默回落，故按 name 断言）
        assertEquals(BottomBarStyle.LIQUID_CAPSULE, BottomBarStyle.fromStoredValue("LIQUID_CAPSULE"))
        assertEquals(BottomBarStyle.FROSTED_CAPSULE, BottomBarStyle.fromStoredValue("FROSTED_CAPSULE"))
        assertEquals(BottomBarStyle.MD3, BottomBarStyle.fromStoredValue("MD3"))
    }

    /**
     * **开销门**：默认档必须原样返回同一个 `Modifier` 实例（不挂录制节点）。
     *
     * `layerBackdrop` 一挂上就每帧 `recordLayer { drawContent() }`，录的是整个内容区；
     * 默认档还挂着，等于白付一份离屏录制。判据用**引用相等**，因为"没挂"的语义就是"同一个对象"。
     */
    @Test
    fun defaultStyleAttachesNoRecorderLayer() {
        assertSame(
            "默认档必须原样返回同一个 Modifier 实例（不挂录制节点）",
            Modifier,
            Modifier.barGlassRecorder(BottomBarStyle.MD3, backdrop = null),
        )
    }

    /**
     * **接线门**：档位翻译必须走共用原语的 `enabled` 参数，不得写死 `true`。
     *
     * 源码扫描只能证明"参数传了"，但它正好覆盖编译器管不到的那一态：
     * `paneGlassRecorder(true, backdrop)` 与 `paneGlassRecorder(style.isGlass, backdrop)` 都能编译，
     * 而前者会让默认档也挂录制层（行为差异只在真机每帧开销上）。
     */
    @Test
    fun recorderIsDrivenByTheStyleNotByAConstant() {
        val src = File("src/main/java/com/paneplay/ui/glass/GlassBar.kt").readText()
        assertTrue(
            "barGlassRecorder 必须把档位翻译成 paneGlassRecorder 的 enabled 参数" +
                "（写死 true 会让默认档也每帧录整个内容区）",
            src.hasSnippet("paneGlassRecorder(style.isGlass, backdrop)"),
        )
    }
}
