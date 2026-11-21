package com.guanlan.compare.feature.compare

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import com.guanlan.compare.ui.glass.PanelGlassMode

/**
 * 面板玻璃**各档参数**的门（纯逻辑，无需设备/渲染）。
 *
 * ## 为什么需要它（2026-09-26 真机缺陷的直接防线）
 * 面板的 `panelGlass` 最初把 `blur`/`lens` 写成了**常量**而非按 `mode` 取：
 * 于是「毛玻璃」档也在做折射，且「毛玻璃」与「液态玻璃」两档外观完全相同
 * ——用户真机报「跟随工具栏时液态玻璃没有效果」。
 *
 * 这类缺陷**编译得过、跑得动、离线出图也看不出来**（离线环境没有真折射，
 * `PanelGlassTest` 只能验「玻璃生效/采样不错位」，验不出「两档是否真的不同」）。
 * 故必须有一道**直接比较两档参数**的门。
 *
 * 判据取自需求（档位语义），不取自实现：
 * - 「毛玻璃」的语义是**只模糊、不折射** ⇒ 折射带必须为 0；
 * - 「液态玻璃」的语义是**边缘真折射** ⇒ 折射带必须 > 0；
 * - 两档必须真的不同 ⇒ 不得「blur 与 band 都相等」。
 */
class PanelGlassModeTest {

    @Test
    fun frostedModeDoesNotRefract() {
        assertEquals(
            "「毛玻璃」档的折射带必须为 0（lens 不参与）——语义是只模糊不折射",
            0.dp,
            PanelGlassMode.FROSTED.refractionBand,
        )
        assertEquals(
            "「毛玻璃」档的折射位移必须为 0（amount 跟随 band）",
            0.dp,
            PanelGlassMode.FROSTED.refractionAmount,
        )
    }

    @Test
    fun liquidModeRefracts() {
        assertTrue(
            "「液态玻璃」档必须真的折射（band > 0），否则这一档与毛玻璃无法区分",
            PanelGlassMode.LIQUID.refractionBand > 0.dp,
        )
        assertEquals(
            "本项目既有约定：depthEffect 的位移 = 2 × band（同胶囊档 12/24）",
            PanelGlassMode.LIQUID.refractionBand * 2,
            PanelGlassMode.LIQUID.refractionAmount,
        )
    }

    /**
     * **两档必须在「大面积可见」的维度上区分开**——判据落在**表面色**上，不是模糊量级。
     *
     * ## 为什么不能用模糊量级当判据（2026-09-26 真机连报两轮「两档没区别」）
     * 面板约 **85% 面积是卡片**，卡片只透出约 33% 的光。模糊差异在卡片上被打到三成：
     * 实测 16px 尺度上「毛玻璃残留 0.15 / 液态 0.73」（差 0.58），透过卡片只剩 **0.19**；
     * 差异明显的分组间隙只有 8dp 宽，肉眼抓不住。**往模糊上继续加码是无效方向**。
     *
     * 表面色覆盖**整个面板**（卡片外层），是唯一能大范围改变观感的旋钮 ⇒ 判据放这里。
     * 门槛取 **20 个百分点**：实测两档 55% : 30%（差 25 点）肉眼明确可分；
     * 而曾被报「没区别」的那一版两档表面色**完全相同**（差 0 点）——本门当时会直接变红。
     */
    @Test
    fun modesDifferInLargeAreaVisibility() {
        val frosted = PanelGlassMode.FROSTED.surfaceAlpha
        val liquid = PanelGlassMode.LIQUID.surfaceAlpha
        assertTrue(
            "两档表面色差距不足 20 个百分点（毛玻璃 $frosted / 液态 $liquid）：" +
                "面板 85% 面积是卡片、只透 33% 的光，模糊差异在那里被打到三成、肉眼分不出；" +
                "表面色是唯一大面积可见的旋钮，两档必须在这里拉开",
            kotlin.math.abs(frosted - liquid) >= 0.20f,
        )
        assertTrue(
            "毛玻璃必须比液态玻璃**更实**（雾 vs 透）：毛玻璃 $frosted 应 > 液态 $liquid",
            frosted > liquid,
        )
    }

    /**
     * **模糊半径的差距必须够大才「看得出来」**，不能只断言「不相等」。
     *
     * ## 阈值 2.5× 是从真机缺陷反推的，不是拍的
     * 用户报「毛玻璃和液态玻璃看着没有区别」的两版取值：
     * - **`8 / 4`（2.0×）——被报「没区别」**，故 `≥2×` 的判据抓不住它，不能用；
     * - `16 / 6`（2.67×）——本次修后取值。
     * 阈值必须落在两者之间，取 **2.5×**：既能抓住缺陷版，又不锁死当前值。
     *
     * ## 为什么 8/4 真的看不出来（不只是「差得少」）
     * 那一版卡面**自己也挂 16dp 模糊**（面板已糊过一遍，属双层模糊），
     * 而这层卡面模糊**在两种档位下取值完全相同**⇒ 它在两档里贡献了同样多的糊，
     * 把档位之间 8 vs 4 的差距**淹没**了。所以「删掉卡面模糊」与「拉开档位模糊」
     * 是同一个修复的两半：前者让后者成为唯一变量。
     * 门 `PanelGlassReadabilityTest` 的注释记着这条因果。
     */
    @Test
    fun frostedBlurIsVisiblyStrongerThanLiquid() {
        val frosted = PanelGlassMode.FROSTED.blurRadius
        val liquid = PanelGlassMode.LIQUID.blurRadius
        assertTrue(
            "两档模糊差距不足 2.5×（毛玻璃 $frosted / 液态 $liquid）：8/4（2.0×）那一版" +
                "已被真机报「两档一样」，故判据必须严于 2×",
            frosted.value >= liquid.value * 2.5f,
        )
    }

    @Test
    fun frostedAndLiquidDifferInAppearance() {
        val sameBlur = PanelGlassMode.FROSTED.blurRadius == PanelGlassMode.LIQUID.blurRadius
        val sameBand = PanelGlassMode.FROSTED.refractionBand == PanelGlassMode.LIQUID.refractionBand
        assertTrue(
            "毛玻璃与液态玻璃两档参数完全相同（blur ${PanelGlassMode.FROSTED.blurRadius} / " +
                "band ${PanelGlassMode.FROSTED.refractionBand}）⇒ 两档外观必然一样，" +
                "用户会报「选了液态玻璃没效果」（本缺陷已发生过一次）",
            !(sameBlur && sameBand),
        )
        assertNotEquals(
            "两档的折射带必须不同（一档 0、一档 >0）",
            PanelGlassMode.FROSTED.refractionBand,
            PanelGlassMode.LIQUID.refractionBand,
        )
    }

    /**
     * **折射带必须按「面板高度的比例」够大，不能照抄小尺寸参考的绝对值**。
     *
     * 真机缺陷同源：官方 Glass Bottom Sheet 的 16dp 在 400~500dp 高的面板上只占 3%~4%，
     * 退化成顶边一条头发丝，肉眼看不见。这里断言它**不小于胶囊档的 12dp 的 3 倍**
     * （胶囊 48dp 用 12dp = 25%；面板按 8%~10% 反推约 40dp），
     * 即「面板的带必须远大于胶囊的带」——这是尺寸换算的判据，不是拍值。
     */
    @Test
    fun liquidRefractionBandScalesToPanelSize() {
        assertTrue(
            "面板折射带 ${PanelRefractionBand} 太小：胶囊 48dp 用 12dp（占 25%），" +
                "面板高 400dp+ 时同一绝对值只占 3%，会退化成看不见的细线（真机已报「两档没区别」）",
            PanelRefractionBand >= 12.dp * 3,
        )
    }

    /** 「不使用」档不能带效果，否则等于默认档也在白付绘制开销。 */
    @Test
    fun offModeHasNoEffects() {
        assertEquals(0.dp, PanelGlassMode.OFF.blurRadius)
        assertEquals(0.dp, PanelGlassMode.OFF.refractionBand)
        assertEquals(0.dp, PanelGlassMode.OFF.refractionAmount)
        assertTrue("「不使用」必须是 isGlass=false（不挂录制层）", !PanelGlassMode.OFF.isGlass)
        assertTrue("毛玻璃与液态玻璃都必须是 isGlass=true", PanelGlassMode.FROSTED.isGlass && PanelGlassMode.LIQUID.isGlass)
    }

    /** 旧存档里的 `FOLLOW_TOOLBAR`（当天曾发布过）必须静默回落 `OFF`，不得崩、不得乱迁移。 */
    @Test
    fun unknownStoredValueFallsBackToOff() {
        assertEquals(PanelGlassMode.OFF, PanelGlassMode.fromStoredValue("FOLLOW_TOOLBAR"))
        assertEquals(PanelGlassMode.OFF, PanelGlassMode.fromStoredValue(null))
        assertEquals(PanelGlassMode.OFF, PanelGlassMode.fromStoredValue("garbage"))
        assertEquals(PanelGlassMode.LIQUID, PanelGlassMode.fromStoredValue("LIQUID"))
    }
}
