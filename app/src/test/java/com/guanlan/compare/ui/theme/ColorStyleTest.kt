package com.guanlan.compare.ui.theme

import androidx.compose.material3.ColorScheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import com.guanlan.compare.ui.glass.ToolbarGlassMode

/**
 * 取色三项（莫奈取色 / 色彩风格 / 色彩空间）的机器判据。
 *
 * 这一组的共同危害是「**控件点了没反应**」：参数加了、界面画了，但生成函数没接上，
 * 于是用户切换风格/规范时界面纹丝不动，而所有出图门照样绿。
 * 所以判据全部落在「**不同入参必须产出不同色值**」上，而不是「函数存在」。
 */
class ColorStyleTest {

    private fun scheme(
        style: ColorStyle = ColorStyle.DEFAULT,
        spec: ColorSpecVersion = ColorSpecVersion.DEFAULT,
        mode: ThemeMode = ThemeMode.LIGHT,
    ): ColorScheme = colorSchemeFor(
        seed = ToneSeed.PURPLE.seedColor(),
        themeMode = mode,
        systemDark = false,
        style = style,
        specVersion = spec,
    )

    /** 两个颜色是否有**肉眼可辨**的差异（逐通道最大差 ≥ 8/255，约 3%）。 */
    private fun visiblyDifferent(a: androidx.compose.ui.graphics.Color, b: androidx.compose.ui.graphics.Color): Boolean {
        val dr = abs((a.red - b.red) * 255).toInt()
        val dg = abs((a.green - b.green) * 255).toInt()
        val db = abs((a.blue - b.blue) * 255).toInt()
        return maxOf(dr, dg, db) >= 8
    }

    /**
     * 色彩风格 = `PaletteStyle` **精选 8 种**（2026-09-25 从全集 9 种收敛）。
     *
     * 历史：`material-kolor 2.0.0` 时代（`docs/plans/2026-09-19-theme-color-style.md` §二）
     * 因「9 种里 6 种的 `primary` 逐位相同」而否决本功能；`3-a` 重测后一度只留 5 种，
     * 界面改横排胶囊后改为全集 9 种，随后又因下述实测收敛到 8 种。
     *
     * **删的是 `Content`**：实测它与 `Fidelity` 的差异**只落在 `tertiary` 族**
     * （浅色 3 项、深色 4 项），其余 24 个色位逐位相同；而项目里 `tertiary` 只用 1 处、
     * `tertiaryContainer` 用 0 处 → 两个胶囊都是「点了没反应」。保留 `Fidelity`
     * （参考实现 NeriPlayer 同样只放它）。
     *
     * 需要澄清的实测事实（**不是**接线坏了）：6 种彩色风格的主色生成结果逐位相同，
     * 差异只在 `secondary`/`tertiary`。这条守卫只保证**不打折扣地提供所选组合**，
     * 不假装它们差异很大——见 [specVersionAppliesToGenerationAsMeasured]。
     */
    @Test
    fun colorStyleHasAllNinePaletteStyles() {
        assertEquals(
            "色彩风格应为精选 8 种：PaletteStyle 全集去掉与 Fidelity 实测无可见差异的 Content",
            listOf(
                "TONAL_SPOT", "VIBRANT", "EXPRESSIVE", "FIDELITY",
                "NEUTRAL", "RAINBOW", "FRUIT_SALAD", "MONOCHROME",
            ),
            ColorStyle.entries.map { it.name },
        )
    }

    /** 色彩空间**只能是两版**；多一版就意味着多一套没人验证过的色值。 */
    @Test
    fun colorSpecHasExactlyTwoVersions() {
        assertEquals(
            listOf("SPEC_2021", "SPEC_2025"),
            ColorSpecVersion.entries.map { it.name },
        )
    }

    /**
     * 风格必须**真的改变主色**：`Monochrome` 是去彩色的，与 `TonalSpot` 的紫必然悬殊。
     * 反向实验：把 `colorSchemeFor` 里的 `style` 写死成 `ColorStyle.DEFAULT`，本门必红。
     */
    @Test
    fun styleChangesPrimary() {
        val tonal = scheme(style = ColorStyle.TONAL_SPOT).primary
        val mono = scheme(style = ColorStyle.MONOCHROME).primary
        assertTrue(
            "单色风格的 primary 必须与标准风格显著不同（否则风格切换无可见效果）",
            visiblyDifferent(tonal, mono),
        )
        // 单色 = 无彩色：三通道必须相等
        assertTrue(
            "单色风格的 primary 三通道应相等（去彩色），实际 $mono",
            mono.red == mono.green && mono.green == mono.blue,
        )
    }

    /**
     * 色彩空间必须**真的改变生成结果**。
     *
     * 判据用 `primaryContainer` 而不是 `primary`：实测 `primary` 两版只差 1/255
     * （`#6750A4` → `#6750A5`），而 `primaryContainer` 从 `#E9DDFF` 变为 `#BBA2FD`（差 46/255）——
     * 用 `primary` 当判据会得到一个「几乎恒真」的弱门，截图证明不了接线。
     */
    @Test
    fun specVersionChangesGeneration() {
        val old = scheme(spec = ColorSpecVersion.SPEC_2021).primaryContainer
        val new = scheme(spec = ColorSpecVersion.SPEC_2025).primaryContainer
        assertTrue(
            "2021 与 2025 的 primaryContainer 必须可辨不同（实测 #E9DDFF vs #BBA2FD）",
            visiblyDifferent(old, new),
        )
    }

    /**
     * 色彩空间**确实作用于生成**——但只有部分风格对规范敏感，这是实测事实、不是接线问题。
     *
     * 实测（种子 = 紫 `#6750A4`，浅色档，9 种风格全量重测）：
     * - **`primaryContainer` 会变的（3 种）**：`TonalSpot` `#E9DDFF`→`#BBA2FD`、`Vibrant` 同、
     *   `Expressive` `#E9DDFF`→`#CAB6FF`
     * - **`primaryContainer` 两版逐位相同的（6 种）**：`Fidelity`/`Content`（`#6750A4`）、
     *   `Neutral`/`Rainbow`/`FruitSalad`（`#E9DDFF`）、`Monochrome`（`#432B7E`）
     *
     * 但「`primaryContainer` 相同」**不等于**「整条色阶相同」——实测 `Neutral` 虽然
     * `primary`/`primaryContainer` 两版一致，`secondary`/`tertiary` **仍会变**。
     * 所以两组分别用**不同判据**， 不要统一成「四色位全同」：
     * 敏感组守 `primaryContainer` 可辨，不敏感组只守 `primary` + `primaryContainer` 两色位相同。
     *
     * 机制：不敏感这几族的算法不按「规范里的明度阶梯表」取主色（`Monochrome` 直接去彩色、
     * `Fidelity`/`Content` 贴近源色相），规范版本改的是那张表，故主色不受影响；
     * 而 `secondary`/`tertiary` 走的是另一套派生规则，可能仍受规范影响。
     * 这是 `material-color-utilities` 的既有行为，**不是本项目漏传参数**。
     */
    @Test
    fun specVersionAppliesToGenerationAsMeasured() {
        val containerSensitive = listOf(
            ColorStyle.TONAL_SPOT, ColorStyle.VIBRANT, ColorStyle.EXPRESSIVE,
        )
        val containerInsensitive = listOf(
            ColorStyle.FIDELITY, ColorStyle.NEUTRAL,
            ColorStyle.RAINBOW, ColorStyle.FRUIT_SALAD, ColorStyle.MONOCHROME,
        )

        containerSensitive.forEach { style ->
            val old = scheme(style = style, spec = ColorSpecVersion.SPEC_2021)
            val new = scheme(style = style, spec = ColorSpecVersion.SPEC_2025)
            assertTrue(
                "风格 ${style.name} 的 primaryContainer 对色彩空间敏感，两版必须可辨不同" +
                    "（否则色彩空间没接上生成函数）",
                visiblyDifferent(old.primaryContainer, new.primaryContainer),
            )
        }
        containerInsensitive.forEach { style ->
            val old = scheme(style = style, spec = ColorSpecVersion.SPEC_2021)
            val new = scheme(style = style, spec = ColorSpecVersion.SPEC_2025)
            // 只守主色两色位：Neutral 的 secondary/tertiary 实测仍会随规范变
            assertEquals(
                "风格 ${style.name} 的 primary/primaryContainer 实测对色彩空间不敏感；" +
                    "若此处变红说明 material-kolor 行为已变（不含 secondary/tertiary——" +
                    "实测 Neutral 那两个色位仍会变，故不在判据内）",
                listOf(old.primary, old.primaryContainer),
                listOf(new.primary, new.primaryContainer),
            )
        }
    }

    /**
     * 不敏感族的**存在本身**也要冻结：当前 8 种里恰好 3 种的 `primaryContainer` 会变。
     * 若比例变化（例如升级后变成只有 1 种敏感），界面文案与选项组合需要重新评估。
     */
    @Test
    fun specSensitivitySplitIsThreeOfEight() {
        val changed = ColorStyle.entries.filter { style ->
            val old = scheme(style = style, spec = ColorSpecVersion.SPEC_2021)
            val new = scheme(style = style, spec = ColorSpecVersion.SPEC_2025)
            visiblyDifferent(old.primaryContainer, new.primaryContainer)
        }
        assertEquals(
            "实测 8 种风格里 3 种（TonalSpot/Vibrant/Expressive）的 primaryContainer " +
                "对色彩空间敏感；比例变了要重新评估选项组合",
            listOf(ColorStyle.TONAL_SPOT, ColorStyle.VIBRANT, ColorStyle.EXPRESSIVE),
            changed,
        )
    }

    /**
     * **删除 `Content` 的依据必须仍然成立**：它与 `Fidelity` 的差异只落在 `tertiary` 族。
     *
     * 实测（5 档 × 2 空间 × 8 种子 = 80 组合，逐位比对 28 个色位）：
     * - 有差异的色位**只有** `tertiary` / `tertiaryContainer` / `onTertiaryContainer`
     *   （深色档另加 `onTertiary`）；
     * - `primary` / `secondary` / 全部中性色 / `error` **逐位相同**。
     *
     * 这里直接问上游要 `Content` 的结果（枚举里已无该项）。门的作用是：哪天上游改了算法、
     * 让两者主色真的分道扬镳了，就说明「删 Content」的前提变了、可以重新评估是否放回。
     * 不要因为它变红就把 `Content` 悄悄加回枚举——先重新评估选项组合。
     */
    @Test
    fun contentIsExcludedBecauseItOnlyDiffersInTertiary() {
        val fid = scheme(style = ColorStyle.FIDELITY)
        val con = upstreamLightScheme(com.materialkolor.PaletteStyle.Content)
        // 主色与次级色必须完全相同（这是「点了没反应」的根源）
        assertEquals("Fidelity 与 Content 的 primary 实测逐位相同", fid.primary, con.primary)
        assertEquals(
            "Fidelity 与 Content 的 primaryContainer 实测逐位相同",
            fid.primaryContainer, con.primaryContainer,
        )
        assertEquals("Fidelity 与 Content 的 secondary 实测逐位相同", fid.secondary, con.secondary)
        assertEquals(
            "Fidelity 与 Content 的 background 实测逐位相同",
            fid.background, con.background,
        )
        // 而 tertiary 确实不同——正因如此它们才「在只有 tertiary 的项目里看不出区别」
        assertNotEquals(
            "Fidelity 与 Content 的 tertiary 实测应不同（否则两者完全相同）",
            fid.tertiary, con.tertiary,
        )
    }

    /** 直接向上游要一套浅色色阶（绕过本项目枚举，用于核对被刻意排除的项）。 */
    private fun upstreamLightScheme(style: com.materialkolor.PaletteStyle): ColorScheme =
        com.materialkolor.dynamicColorScheme(
            primary = ToneSeed.PURPLE.seedColor(),
            isDark = false,
            style = style,
            specVersion = ColorSpecVersion.DEFAULT.specVersion,
        )

    /**
     * **不得**为了「让风格差异更大」而自创生成算法或改写上游色值。
     *
     * 允许的取舍只有一种：**按实测删掉摆出来看不出区别的项**（当前删的就是 `Content`，
     * 它与 `Fidelity` 的差异只落在 `tertiary` 族）。除此之外：
     * - 不得自创/改名/改写的映射：留下的每一项都必须与上游 `PaletteStyle` **同名同值**；
     * - 不得为了「差异更大」而改色值——6 种彩色风格的 `primary`/`primaryContainer`
     *   生成结果逐位相同是 `material-kolor` 按 Material 规范实现的**预期行为**，
     *   两个参考实现（FolkPatch、NeriPlayer）都照原样使用。
     *
     * 反向实验：往枚举里补回 `CONTENT`（或任何映射改成别的 PaletteStyle）→ 本门必红。
     */
    @Test
    fun colorStyleDelegatesToUpstreamPaletteStyleUnmodified() {
        val upstream = com.materialkolor.PaletteStyle.entries.map { it.name }.toSet()
        val ours = ColorStyle.entries.map { it.paletteStyle.name }.toSet()
        assertEquals(
            "色彩风格必须一一对应上游 PaletteStyle（不得自创/改名/改写的映射）；" +
                "当前唯一被刻意排除的是 Content（与 Fidelity 实测无可见差异）",
            upstream - setOf("Content"),
            ours,
        )
        // 留存的每一项都必须与上游同名（去掉下划线后大小写不敏感比对，防手写字符串漂移）
        ColorStyle.entries.forEach {
            assertEquals(
                "色彩风格 ${it.name} 的 paletteStyle 必须与上游同名",
                it.name.replace("_", "").lowercase(),
                it.paletteStyle.name.lowercase(),
            )
        }
    }

    /**
     * 色点显示的实时主色必须**跟随风格与色彩空间**。
     *
     * 危害：色点行展示的是「这套设置下屏幕会变成什么样」。若它固定走默认风格，
     * 用户切到「单色」后主色已变黑、色点却仍是紫色 → 用户对着错的值挑色。
     */
    @Test
    fun dotColorFollowsStyleAndSpec() {
        val dflt = ToneSeed.PURPLE.primaryColor(dark = false)
        val mono = ToneSeed.PURPLE.primaryColor(dark = false, style = ColorStyle.MONOCHROME)
        assertTrue("色点主色必须跟随色彩风格", visiblyDifferent(dflt, mono))

        val old = ToneSeed.PURPLE.primaryColor(dark = false, specVersion = ColorSpecVersion.SPEC_2021)
        val new = ToneSeed.PURPLE.primaryColor(dark = false, specVersion = ColorSpecVersion.SPEC_2025)
        assertNotEquals("色点主色必须跟随色彩空间", old, new)
    }

    /** 默认档必须与改造前的固定行为**逐位相同**：否则老用户升级后观感会莫名变化。 */
    @Test
    fun defaultsPreservePreExistingBehavior() {
        val scheme = scheme(style = ColorStyle.DEFAULT, spec = ColorSpecVersion.DEFAULT)
        // 改造前生成器固定用 TonalSpot 且无 specVersion 参数（默认 SPEC_2021），种子取紫
        assertEquals("默认风格必须是 TonalSpot（改造前的固定行为）", "TONAL_SPOT", ColorStyle.DEFAULT.name)
        assertEquals("默认色彩空间必须是 2021（改造前的默认）", "SPEC_2021", ColorSpecVersion.DEFAULT.name)
        // 实测冻结值，防止「一不小心把默认改了」而无人察觉
        assertEquals("#FF6750A4", scheme.primary.toHexArgb())
        assertEquals("#FFE9DDFF", scheme.primaryContainer.toHexArgb())
    }

    /** 非法存档值必须回落默认， 不能抛异常（老存档/手改偏好）。 */
    @Test
    fun invalidStoredValueFallsBackToDefault() {
        assertEquals(ColorStyle.DEFAULT, ColorStyle.fromStoredValue(null))
        assertEquals(ColorStyle.DEFAULT, ColorStyle.fromStoredValue("NOT_A_STYLE"))
        assertEquals(ColorSpecVersion.DEFAULT, ColorSpecVersion.fromStoredValue(null))
        assertEquals(ColorSpecVersion.DEFAULT, ColorSpecVersion.fromStoredValue("NOT_A_SPEC"))
        assertEquals(ColorStyle.MONOCHROME, ColorStyle.fromStoredValue("MONOCHROME"))
        assertEquals(ColorSpecVersion.SPEC_2025, ColorSpecVersion.fromStoredValue("SPEC_2025"))
    }

    /** 每个风格/规范的选项都必须带副标题（界面上靠它自明，空字符串等于没解释）。 */
    @Test
    fun everyOptionHasALabelAndHint() {
        ColorStyle.entries.forEach {
            assertTrue("${it.name} 缺 label", it.label.isNotBlank())
            assertTrue("${it.name} 缺 hint（选项脱离解释无法自明）", it.hint.isNotBlank())
        }
        ColorSpecVersion.entries.forEach {
            assertTrue("${it.name} 缺 label", it.label.isNotBlank())
            assertTrue("${it.name} 缺 hint", it.hint.isNotBlank())
        }
    }

    /**
     * 标签不得在设置页撞名：同屏两个同名选项在字面上无法区分
     * （窄屏大字阶出图实测：「色彩风格」曾用「默认」，与「工具栏观感」的「默认」撞名）。
     */
    @Test
    fun labelsDoNotCollideWithOtherAppearanceOptions() {
        val appearanceLabels = ColorStyle.entries.map { it.label } +
            ColorSpecVersion.entries.map { it.label } +
            com.guanlan.compare.ui.glass.ToolbarGlassMode.entries.map { it.label }
        assertEquals(
            "外观页的选项标签不得重复，实际 $appearanceLabels",
            appearanceLabels.size,
            appearanceLabels.toSet().size,
        )
    }

    private fun androidx.compose.ui.graphics.Color.toHexArgb(): String =
        "#%02X%02X%02X%02X".format(
            (alpha * 255).toInt(), (red * 255).toInt(), (green * 255).toInt(), (blue * 255).toInt(),
        )
}
