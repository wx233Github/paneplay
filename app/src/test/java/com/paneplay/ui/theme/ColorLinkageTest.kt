package com.paneplay.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * **完全联动**门（Q1=A，2026-09-25）：整套色阶必须由种子生成 —— 背景/卡片/次级文字都要跟着
 * 色调与莫奈取色变。
 *
 * 为什么必须单独守这一条：旧结构是「项目自有中性色阶 + 只覆盖强调色」，用户实测的后果是
 * **开启莫奈取色只变主色、背景与组标题纹丝不动**。而那种退化**不会让任何既有门变红**
 * （强调色门照样绿、对比度门照样绿、出图也照常出），只有本门能抓住。
 */
class ColorLinkageTest {
    private fun scheme(
        seed: Color = ToneSeed.PURPLE.seedColor(),
        mode: ThemeMode = ThemeMode.LIGHT,
        style: ColorStyle = ColorStyle.DEFAULT,
        spec: ColorSpecVersion = ColorSpecVersion.DEFAULT,
    ): ColorScheme = colorSchemeFor(seed, mode, systemDark = false, style = style, specVersion = spec)

    private fun channelDiff(a: Color, b: Color): Int = listOf(
        abs((a.red - b.red) * 255), abs((a.green - b.green) * 255), abs((a.blue - b.blue) * 255),
    ).max().toInt()

    /**
     * ① **背景必须跟随种子色相**——这是「联动」最直接的判据。
     *
     * 反例守卫：旧实现（中性色走固定 base）下本门必红，因为四套 base 与种子无关，
     * 换种子后 `background` 逐位相同。
     */
    @Test
    fun backgroundFollowsSeedHue() {
        val backgrounds = ToneSeed.entries.map { scheme(seed = it.seedColor()).background }
        assertTrue(
            "不同色调必须产生不同背景（联动的核心判据）；实际只有 ${backgrounds.distinct().size} 种",
            backgrounds.distinct().size >= 6,
        )
    }

    /** ② 卡片色与次级文字色也必须跟随种子（组标题用的是 `onSurfaceVariant`）。 */
    @Test
    fun cardAndSecondaryTextFollowSeed() {
        val purple = scheme(seed = ToneSeed.PURPLE.seedColor())
        val blue = scheme(seed = ToneSeed.BLUE.seedColor())
        assertTrue(
            "卡片色 surfaceContainerHigh 必须跟随种子",
            channelDiff(purple.surfaceContainerHigh, blue.surfaceContainerHigh) >= 4,
        )
        assertTrue(
            "次级文字 onSurfaceVariant 必须跟随种子（组标题/副标题都用它）",
            channelDiff(purple.onSurfaceVariant, blue.onSurfaceVariant) >= 4,
        )
        assertTrue(
            "描边 outline 必须跟随种子（控件轮廓）",
            channelDiff(purple.outline, blue.outline) >= 4,
        )
    }

    /**
     * ③ 莫奈取色的等价判据：**换种子（= 换壁纸色）后整套色阶都变**。
     *
     * 莫奈取色在实现上就是「把种子换成壁纸主色」，所以这条等价于「开莫奈取色后界面整体变」。
     * 随机取一个壁纸色模拟（不与任何 ToneSeed 相同）。
     */
    @Test
    fun monetSeedChangeAffectsWholeScheme() {
        val wallpaper = Color(0xFF3E6B4F) // 模拟壁纸主色
        val a = scheme(seed = wallpaper)
        val b = scheme(seed = ToneSeed.PURPLE.seedColor())
        listOf(
            "background" to (a.background to b.background),
            "surface" to (a.surface to b.surface),
            "surfaceContainerHigh" to (a.surfaceContainerHigh to b.surfaceContainerHigh),
            "onSurfaceVariant" to (a.onSurfaceVariant to b.onSurfaceVariant),
            "primary" to (a.primary to b.primary),
        ).forEach { (name, pair) ->
            assertTrue("莫奈换种子后 $name 必须变（否则「取色只变主色」缺陷会复发）", channelDiff(pair.first, pair.second) >= 4)
        }
    }

    /** ④ 四档底色必须互不相同（旧结构靠手写值凑出 4 种；新结构必须自己成立）。 */
    @Test
    fun fourModesHaveDistinctBackgrounds() {
        val bgs = listOf(ThemeMode.LIGHT, ThemeMode.CREAM, ThemeMode.DARK, ThemeMode.AMOLED)
            .map { scheme(mode = it).background }
        assertEquals("四档底色必须互不相同（含奶油档暖化生效）", 4, bgs.distinct().size)
    }

    /**
     * ⑤ 奶油档判据是**相对更暖**（比浅色档暖），不是绝对的 `R ≥ G ≥ B`。
     *
     * 为什么必须相对：底色既然跟随种子色相，蓝种子的底色必然偏蓝（`R < B`），
     * 绝对暖白与「联动」本质冲突——旧的绝对判据在联动实现下**永远不可能**对所有种子成立。
     */
    @Test
    fun creamIsWarmerThanLightForEverySeed() {
        ToneSeed.entries.forEach { tone ->
            val light = scheme(seed = tone.seedColor(), mode = ThemeMode.LIGHT).background
            val cream = scheme(seed = tone.seedColor(), mode = ThemeMode.CREAM).background
            val lightWarm = light.red - light.blue
            val creamWarm = cream.red - cream.blue
            assertTrue(
                "${tone.label}：奶油档应比浅色档更暖，实际 light=${lightWarm * 255} cream=${creamWarm * 255}",
                creamWarm - lightWarm >= 4f / 255f,
            )
            assertNotEquals("${tone.label}：奶油档底色不得与浅色档相同", light, cream)
        }
    }

    /** ⑥ 奶油暖化**只动中性色**：强调色与 error 不得被色温污染（它们有语义）。 */
    @Test
    fun creamWarmthDoesNotTouchAccentOrError() {
        ToneSeed.entries.forEach { tone ->
            val light = scheme(seed = tone.seedColor(), mode = ThemeMode.LIGHT)
            val cream = scheme(seed = tone.seedColor(), mode = ThemeMode.CREAM)
            assertEquals("${tone.label}：奶油档不得改 primary", light.primary, cream.primary)
            assertEquals("${tone.label}：奶油档不得改 secondary", light.secondary, cream.secondary)
            assertEquals("${tone.label}：奶油档不得改 error（语义色）", light.error, cream.error)
            assertEquals("${tone.label}：奶油档不得改 onError", light.onError, cream.onError)
        }
    }

    /**
     * ⑥-b 奶油算法必须是**只压蓝通道**：R、G 与浅色档**逐位相同**，只有 B 变小。
     *
     * 为什么用「与浅色档逐位比对」而不是比较 R−G 之类的绝对值：
     * 底色的 R−G 由**种子色相**决定（橙种子天然 R>G，橙卡片实测 R−G=15 但 G−B=30，
     * 是暖黄橙而非粉），拿绝对值当判据会把正常色相误判成「粉」。
     * 奶油的黄味来自「蓝被压下去」，所以**算法形状**才是该锁的东西：
     * `red/green` 不变 + `blue` 变小，同时 `G − B ≥ 2/255`（确实压出了黄味）。
     *
     * 两种错法都会让本门变红：
     * - 「抬 R + 压 G + 压 B」→ `red`/`green` 与浅色档不同（真机报的粉色形态）；
     * - `d=0.030` 的过小增量 → `G − B` 不足 2/255（上一次报的淡粉白形态）。
     */
    @Test
    fun creamWarmsByLoweringBlueOnly() {
        ToneSeed.entries.forEach { tone ->
            val light = scheme(seed = tone.seedColor(), mode = ThemeMode.LIGHT)
            val cream = scheme(seed = tone.seedColor(), mode = ThemeMode.CREAM)
            assertEquals(
                "${tone.label}：奶油不得改动 R 通道（黄味靠压蓝，抬 R 会变粉）",
                light.background.red, cream.background.red,
            )
            assertEquals(
                "${tone.label}：奶油不得改动 G 通道（压 G 会与 R 拉开、变粉）",
                light.background.green, cream.background.green,
            )
            assertTrue(
                "${tone.label}：奶油的 B 必须比浅色档更低（否则没有暖化），" +
                    "light=${light.background.blue} cream=${cream.background.blue}",
                cream.background.blue < light.background.blue,
            )
            val g = cream.background.green * 255
            val b = cream.background.blue * 255
            assertTrue(
                "${tone.label}：奶油底色黄味不足（G − B ≥ 2/255），实际 G−B=${g - b}",
                g - b >= 2f,
            )
        }
    }

    /**
     * ⑥-c 奶油**卡片也必须是暖色**，且与底色同源（只压蓝）。
     *
     * 为什么单独一条：真机「一点都不像奶油」的主因其实是**卡片色**——旧手写奶油卡片是
     * `#EAE4DA`（暖米），只暖底色的实现会让卡片偏成种子色相（错法下 `#FBE2DD`，一眼是粉）。
     * 卡片是页面上面积最大的表面，它不暖 → 整页没有奶油感。
     */
    @Test
    fun creamCardsAreWarmToo() {
        ToneSeed.entries.forEach { tone ->
            val light = scheme(seed = tone.seedColor(), mode = ThemeMode.LIGHT).surfaceContainerHigh
            val card = scheme(seed = tone.seedColor(), mode = ThemeMode.CREAM).surfaceContainerHigh
            assertEquals(
                "${tone.label}：奶油卡片不得改动 R 通道",
                light.red, card.red,
            )
            assertEquals(
                "${tone.label}：奶油卡片不得改动 G 通道",
                light.green, card.green,
            )
            assertTrue(
                "${tone.label}：奶油卡片的 B 必须更低，light=${light.blue} cream=${card.blue}",
                card.blue < light.blue,
            )
            val g = card.green * 255
            val b = card.blue * 255
            assertTrue(
                "${tone.label}：奶油卡片黄味不足（G − B ≥ 2/255），实际 G−B=${g - b}",
                g - b >= 2f,
            )
        }
    }

    /**
     * ⑥-d 奶油暖化幅度要够（不能退回 `d=0.030` 那一档）。
     *
     * 判据用「与浅色档的暖差」下界：实测 `d=0.080` 时全 8 种子暖差 ≥17/255。
     */
    @Test
    fun creamWarmthIsSubstantial() {
        ToneSeed.entries.forEach { tone ->
            val light = scheme(seed = tone.seedColor(), mode = ThemeMode.LIGHT).background
            val cream = scheme(seed = tone.seedColor(), mode = ThemeMode.CREAM).background
            val warmDelta = (cream.red - cream.blue) - (light.red - light.blue)
            assertTrue(
                "${tone.label}：奶油暖化幅度过小（${warmDelta * 255}/255），" +
                    "会把奶油做得看不出来；实测 d=0.080 时应在 17/255 以上",
                warmDelta * 255f >= 10f,
            )
        }
    }

    /**
     * ⑦ `scrim` 必须**半透明**：生成器给不透明纯黑，会把底下内容全盖住。
     * （弹窗/底部弹层的「底下还能看见」全靠它。）
     */
    @Test
    fun scrimStaysTranslucent() {
        ThemeMode.entries.forEach { mode ->
            val s = scheme(mode = mode)
            assertTrue("$mode 的 scrim 必须半透明，实际 alpha=${s.scrim.alpha}", s.scrim.alpha < 1f)
        }
    }

    /** ⑧ 色彩风格必须改变整套色阶（不只是主色）——这是「风格」对界面有真实影响的判据。 */
    @Test
    fun styleChangesWholeSchemeNotJustPrimary() {
        val tonal = scheme(style = ColorStyle.TONAL_SPOT)
        val mono = scheme(style = ColorStyle.MONOCHROME)
        assertTrue("风格必须改变背景", channelDiff(tonal.background, mono.background) >= 4)
        assertTrue("风格必须改变卡片色", channelDiff(tonal.surfaceContainerHigh, mono.surfaceContainerHigh) >= 4)
    }

    /**
     * ⑨ 跨明暗档换色必须走**瞬时**，不得走渐变——否则整屏在过渡中途糊成一团灰。
     *
     * 这是 2026-09-25 真机报障「动画效果不对」的根因，机理：
     * `animateColorScheme` 用 `Color.VectorConverter` **逐通道**插值，`background` 与
     * `onBackground` 是**各自独立**插值的。浅色档下背景亮（`#FDF7FF`，亮度 0.95）、
     * 正文暗（`#1D1B20`，0.014）；深色档正好**互换**。两条插值线在半路**交叉**，
     * 交叉点 = 正文与背景同色。实测 420ms 中途：
     *   浅→深正文对比度最低 **1.10:1**（卡片/次级文字 **1.03:1**）
     *   浅→纯黑最低 **1.25:1**
     * 正文门槛是 4.5:1——用户看到的就是「先糊掉再变清」。
     *
     * 而同档内换色（紫→蓝/黄/单色）背景亮度几乎不动，全程 ≥16:1，渐变是安全的——
     * 所以修法是「分档处理」，**不是**把动画整个删掉（删了就没有渐变手感了）。
     */
    @Test
    fun crossTierColorChangeSnapsInsteadOfGradient() {
        val light = scheme(mode = ThemeMode.LIGHT)
        val cream = scheme(mode = ThemeMode.CREAM)
        val dark = scheme(mode = ThemeMode.DARK)
        val amoled = scheme(mode = ThemeMode.AMOLED)

        // 跨档必须判定为「跨档」（要 snap）
        listOf(light to dark, light to amoled, cream to dark, cream to amoled, dark to light).forEach { (a, b) ->
            assertTrue(
                "跨明暗档（背景亮度 %.3f → %.3f）必须判定为跨档，否则会走渐变糊成一团".format(
                    a.background.luminance(), b.background.luminance()
                ),
                crossesLightnessTier(a, b),
            )
        }
        // 同档内不得误判（要 tween）
        listOf(light to cream, dark to amoled).forEach { (a, b) ->
            assertFalse(
                "同明暗档内（背景亮度 %.3f → %.3f）不得判定为跨档，否则会失去渐变手感".format(
                    a.background.luminance(), b.background.luminance()
                ),
                crossesLightnessTier(a, b),
            )
        }
    }

    /**
     * ⑨-b 用**真实插值**复现旧缺陷，证明「跨档走渐变」确实会破对比度门槛。
     *
     * 这条是上一门的**反向证据**：直接按 `animateColorScheme` 的逐通道线性插值算出
     * 中途的正文对比度，断言它低于门槛——即「必须 snap」这个结论是有实测支撑的，
     * 不是拍脑袋。若将来 material-kolor 改成在感知空间插值（不再交叉），本门会变红，
     * 提示可以重新评估「跨档也做渐变」。
     */
    @Test
    fun naiveGradientAcrossTiersWouldBreakContrast() {
        val light = scheme(mode = ThemeMode.LIGHT)
        val dark = scheme(mode = ThemeMode.DARK)
        var worst = 99.0
        for (i in 0..20) {
            val t = i / 20f
            val bg = lerpColor(light.background, dark.background, t)
            val on = lerpColor(light.onBackground, dark.onBackground, t)
            val r = contrastRatio(bg, on)
            if (r < worst) worst = r
        }
        assertTrue(
            "逐通道插值跨明暗档时正文最差对比度必须确实破门槛（实测 1.10:1）；" +
                "实际 %.2f:1 —— 若不再破门槛，说明可以重新评估「跨档也做渐变」".format(worst),
            worst < 4.5,
        )
    }

    private fun lerpColor(a: androidx.compose.ui.graphics.Color, b: androidx.compose.ui.graphics.Color, t: Float) =
        androidx.compose.ui.graphics.Color(
            red = a.red + (b.red - a.red) * t,
            green = a.green + (b.green - a.green) * t,
            blue = a.blue + (b.blue - a.blue) * t,
        )

    /** WCAG 对比度（正文门槛 4.5:1）。 */
    private fun contrastRatio(a: androidx.compose.ui.graphics.Color, b: androidx.compose.ui.graphics.Color): Double {
        val la = a.luminance().toDouble()
        val lb = b.luminance().toDouble()
        val hi = maxOf(la, lb)
        val lo = minOf(la, lb)
        return (hi + 0.05) / (lo + 0.05)
    }
}
