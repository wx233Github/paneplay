package com.guanlan.compare.feature.compare

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import com.guanlan.compare.ui.theme.ColorStyle
import com.guanlan.compare.ui.theme.ColorSpecVersion
import com.guanlan.compare.ui.theme.ThemeMode
import com.guanlan.compare.ui.theme.ToneSeed
import com.guanlan.compare.ui.theme.PanelTextHaloAlpha
import com.guanlan.compare.ui.theme.colorSchemeFor
import org.junit.Assert.assertTrue
import org.junit.Test
import com.guanlan.compare.ui.glass.PanelGlassMode

/**
 * 玻璃面板上「卡片半透明」的可读性门（**纯数学，不看图**）。
 *
 * ## 为什么必须有这道门（B 方案特有的风险）
 * 面板外壳玻璃采样到的背景**已经包含卡面自己**（录制源把整块面板内容录进 layer），
 * 卡面再以半透明叠上去 ⇒ 卡上像素 = `视频 × (1-a_面板) × (1-a_卡) + 卡面色 × a_卡 + …`
 * 的**两层合成**。于是卡上正文色（`onSurfaceVariant` 等）对底色的对比度**随视频内容浮动**：
 * 浅色视频帧是最坏工况，卡上文字的对比度会塌陷。
 *
 * 这一项**算得出来、看不出来**（同 `ThemeContrastTest` 的理由），且离线出图也覆盖不了：
 * 真机上的最坏背景由视频内容决定，出图只能验一个抽样点。
 *
 * 故：判据取「**最坏背景**（纯白 / 纯黑视频帧）× **全部 8 个种子** × **4 档主题**」，
 * 并要求`onSurface`/`onSurfaceVariant` ≥4.5:1、`outline` ≥3:1。
 *
 * `panelCardAlpha` **不是自由参数**：本门按「面板表面色 → 卡面填色 → 文字光晕」三层合成反推，
 * 改小就红。卡面**不做自己的模糊**（面板已模糊过下层，卡面再糊是双层模糊 ⇒ 泛白）。
 * 文字可读性由**光晕**托底（WCAG G17），故本门算的合成就是真机的真实合成。
 */
class PanelGlassReadabilityTest {

    /** 最坏背景：视频帧的极端取值（纯白最亮 / 纯黑最暗），两者都要过。 */
    private val worstBackgrounds = listOf(
        "白帧" to Color(0xFFFFFFFF),
        "黑帧" to Color(0xFF000000),
    )

    private fun channel(v: Float): Double {
        val x = v.toDouble()
        return if (x <= 0.03928) x / 12.92 else Math.pow((x + 0.055) / 1.055, 2.4)
    }

    private fun luminance(c: Color): Double =
        0.2126 * channel(c.red) + 0.7152 * channel(c.green) + 0.0722 * channel(c.blue)

    private fun contrast(a: Color, b: Color): Double {
        val la = luminance(a)
        val lb = luminance(b)
        return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }

    /**
     * 文字**实际落在**的底色。`source-over`：`out = src * a + dst * (1 - a)`，自下而上三层：
     * ① 视频帧 → ② 玻璃表面色（面板）→ ③ 卡面填色 → ④ **文字光晕**。
     *
     * 第 ④ 层是本门的关键，也是 2026-09-26 那次「玻璃感 vs 可读性无解」的解法：
     * 光晕是画在文字背后的一层实色，**它自己就是文字的直接底色** ⇒ 可读性由
     * 「前景色 × 光晕色」决定，与卡面透明度、视频内容**无关**（WCAG Technique G17
     * "provide a halo around the text"）。所以卡面可以一直透下去，不必为了文字去加实它。
     *
     * 反过来说：**不建这一层，本门算的就不是文字的真实底色**，门会假绿或假红。
     * 光晕是不透明度的合成（[PanelTextHaloAlpha]），故用同一条 `blend` 叠上去。
     */
    private fun composedCard(
        s: ColorScheme,
        videoFrame: Color,
        panelAlpha: Float,
        cardAlpha: Float,
    ): Color {
        val glass = blend(s.surfaceContainerLowest, videoFrame, panelAlpha)
        val card = blend(s.surfaceContainer, glass, cardAlpha)
        return blend(s.surfaceContainerLowest, card, PanelTextHaloAlpha)
    }

    private fun blend(top: Color, bottom: Color, alpha: Float): Color = Color(
        red = top.red * alpha + bottom.red * (1f - alpha),
        green = top.green * alpha + bottom.green * (1f - alpha),
        blue = top.blue * alpha + bottom.blue * (1f - alpha),
        alpha = 1f,
    )

    private fun schemes(): List<Pair<String, ColorScheme>> = buildList {
        ThemeMode.entries.filter { it != ThemeMode.SYSTEM }.forEach { mode ->
            ToneSeed.entries.forEach { tone ->
                add(
                    "$mode/${tone.label}" to colorSchemeFor(
                        seed = Color(tone.hex),
                        themeMode = mode,
                        systemDark = false,
                        style = ColorStyle.DEFAULT,
                        specVersion = ColorSpecVersion.DEFAULT,
                    ),
                )
            }
        }
    }

    /** 全组合里的最坏对比度（返回比值 + 该组合的描述，便于失败时定位）。 */
    private fun worstContrast(fgOf: (ColorScheme) -> Color): Triple<Double, String, Color> {
        var worst = Double.MAX_VALUE
        var where = ""
        var bg = Color.Black
        schemes().forEach { (name, s) ->
            worstBackgrounds.forEach { (frameName, frame) ->
                // 门按**最不利档位**断言：两档表面色不同，取更实的那档（毛玻璃 0.55 ⇒
                // 卡面越实可读性越好？不是——表面色越实 ⇒ 下层视频越被压掉 ⇒ 卡上底色越稳定、
                // 对比度越接近实色卡；越透的那档（液态 0.30）底色随视频浮动最大 ⇒ 用它在最坏帧上判。
                // 但光晕（composedCard 第四层）已让可读性与表面色无关，故两档结果一致。
                // 这里仍遍历两档，是为了让「档位表新增档位忘记列入」时能被发现。
                for (pa in listOf(PanelGlassMode.FROSTED.surfaceAlpha, PanelGlassMode.LIQUID.surfaceAlpha)) {
                val card = composedCard(s, frame, pa, panelCardAlpha)
                val ratio = contrast(fgOf(s), card)
                if (ratio < worst) {
                    worst = ratio
                    where = "$name · $frameName"
                    bg = card
                }
                }
            }
        }
        return Triple(worst, where, bg)
    }

    /**
     * 门：卡上文字在**最坏视频帧 × 全部主题**下仍达标。
     *
     * ## 本门成立的前提是「光晕已挂」
     * 判据建在 [composedCard] 的第四层（光晕）上。若哪天把 `PanelCardMaterial` 里的
     * `withTextHalo` 摘掉，卡上文字的真实底色就会退回「三层半透明合成」——
     * 那种情形本门**不再成立**（实测：卡面得加到 0.70+ 才达标，玻璃感全无）。
     * 这条注释就是那个因果的记录：**改实现前先确认门还在描述真实合成**。
     */
    @Test
    fun bodyTextOnTranslucentCardStaysLegible() {
        val (ratio, where, bg) = worstContrast { it.onSurface }
        assertTrue(
            "onSurface 在最坏工况（$where，卡上底色 ${hex(bg)}）只有 %.2f:1，低于 4.5".format(ratio),
            ratio >= 4.5,
        )
    }

    @Test
    fun secondaryTextOnTranslucentCardStaysLegible() {
        val (ratio, where, bg) = worstContrast { it.onSurfaceVariant }
        assertTrue(
            "onSurfaceVariant 在最坏工况（$where，卡上底色 ${hex(bg)}）只有 %.2f:1，低于 4.5".format(ratio),
            ratio >= 4.5,
        )
    }

    /** 卡片上的 `Switch` 关态描边 / 滑杆轨道要看得见边界。 */
    @Test
    fun outlineOnTranslucentCardStaysVisible() {
        val (ratio, where, bg) = worstContrast { it.outline }
        assertTrue(
            "outline 在最坏工况（$where，卡上底色 ${hex(bg)}）只有 %.2f:1，低于 3.0".format(ratio),
            ratio >= 3.0,
        )
    }

    private fun hex(c: Color): String = "#%02X%02X%02X".format(
        (c.red * 255).toInt(),
        (c.green * 255).toInt(),
        (c.blue * 255).toInt(),
    )
}
