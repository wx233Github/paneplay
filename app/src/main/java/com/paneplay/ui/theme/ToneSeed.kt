package com.paneplay.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import com.materialkolor.dynamicColorScheme

/**
 * 色调（= 种子色）。**这是全站配色的唯一来源**：整套主题的强调色由它生成，
 * 不再手写一份 hex 表（旧 `AppPalette` 已删）。
 *
 * **为什么用种子色而不是手写色板**：手写只能给出「主色 + 容器色」这一小组，
 * 而 Material 的颜色系统需要的是同一色相下的一整条明度阶梯（`primary` / `onPrimary` /
 * `primaryContainer` / `onPrimaryContainer` 等，且明暗两套）。种子色 + HCT 生成能给出
 * **保证对比度**的全套，用户自选任意色也不会出现「白字压浅底」这类不可读组合。
 *
 * 本枚举只管**色相**；生成算法（风格）与规范版本（色彩空间）分别由 [ColorStyle] 与
 * [ColorSpecVersion] 给出，两者都是 [colorSchemeFor] 的入参。莫奈取色开启时种子改由
 * 系统壁纸给出（见 `MonetColor.kt`），本枚举随之置灰；但 [ColorStyle]**继续生效**
 * （壁纸色只是换个种子，风格算法照样套得上， 不要置灰它）。
 *
 * 取值是**种子**不是最终色：屏幕上的主色由生成器在该色相下取标准明度档
 * （浅色约 tone 40、深色约 tone 80）。例如种子里「黄」显示出来是 `#795900`。
 */
enum class ToneSeed(
    val label: String,
    val hex: Long
) {
    PURPLE("紫", 0xFF6750A4),
    BLUE("蓝", 0xFF0061A4),
    TEAL("青绿", 0xFF00897B),
    GREEN("绿", 0xFF146C2E),
    YELLOW("黄", 0xFFFBC02D),
    ORANGE("橙", 0xFF8B5000),
    ROSE("玫红", 0xFF984061),
    MAGENTA("洋红", 0xFFC425A8),
    INDIGO("靛蓝", 0xFF4F639D);

    companion object {
        /** 存储值非法（老存档、改名、手改偏好）时的回落项—— 不要改成抛异常。 */
        val DEFAULT = PURPLE

        fun fromStoredValue(value: String?): ToneSeed =
            entries.firstOrNull { it.name == value } ?: DEFAULT
    }
}

/**
 * 本项目的**唯一取色点**：种子色 + 明暗档 + 风格 + 色彩空间 → 整套 `ColorScheme`。
 *
 * **整套色阶（含中性色/背景/卡片/组标题）都由生成器给出**，而不是「项目自有中性色阶 +
 * 只覆盖强调色」——后者会让背景不跟随色调与莫奈取色（用户实测「莫奈取色只变主色、
 * 背景不变」，Q1=A 完全联动修的就是这一条）。可行性已实测：8 种子 × 4 档位下，
 * 生成器色阶满足全部硬约束（数据见 `Theme.kt` 顶部注释）。
 *
 * 生成器给不出的两项由项目补齐：**奶油档暖化**（生成器不认「奶油」，
 * 实测与浅色档逐位相同）与**半透明 `scrim`**。
 *
 * 奶油档与 AMOLED 档的明暗**只由档位决定**（奶油=浅色、AMOLED=深色），与 `SYSTEM` 跟随系统
 * 区分开——这是 [ThemeMode.resolveDark] 的既有语义，这里照用不另判。
 *
 * 纯函数、不做动画：配色过渡交给 `PanePlayTheme`，这里保持能被普通 JVM 单测直接断言
 * （`ThemeSurfaceVariantTest` 就是这么测的）。
 */
fun colorSchemeFor(
    seed: Color,
    themeMode: ThemeMode,
    systemDark: Boolean,
    style: ColorStyle = ColorStyle.DEFAULT,
    specVersion: ColorSpecVersion = ColorSpecVersion.DEFAULT,
): ColorScheme {
    // 一次生成实测：SPEC_2021 ~1.9ms、SPEC_2025 ~7.3ms（本机 VPS，手机上同量级）。
    // 组合期做这 7ms 就是一帧卡顿，表现为「切色彩空间时卡一下、重复点同一档不卡」。
    // 缓存 + 后台预热另一套（见 PanePlayTheme）后，切换命中缓存 ~0ms。
    val key = SchemeCacheKey(seed.value, themeMode, systemDark, style, specVersion)
    synchronized(schemeCache) { schemeCache[key] }?.let { return it }
    val built = buildColorScheme(seed, themeMode, systemDark, style, specVersion)
    synchronized(schemeCache) { schemeCache[key] = built }
    return built
}

private data class SchemeCacheKey(
    val seed: ULong,
    val themeMode: ThemeMode,
    val systemDark: Boolean,
    val style: ColorStyle,
    val specVersion: ColorSpecVersion,
)

/** 有界缓存：设置项组合数很少（种子×档位×风格×规范），16 条足够覆盖来回切换。 */
private val schemeCache = object : LinkedHashMap<SchemeCacheKey, ColorScheme>(16, 0.75f, true) {
    override fun removeEldestEntry(
        eldest: MutableMap.MutableEntry<SchemeCacheKey, ColorScheme>,
    ): Boolean = size > 16
}

private fun buildColorScheme(
    seed: Color,
    themeMode: ThemeMode,
    systemDark: Boolean,
    style: ColorStyle,
    specVersion: ColorSpecVersion,
): ColorScheme {
    val dark = themeMode.resolveDark(systemDark)
    // 唯一生成调用：整套色阶（强调色 + 中性色）一次算出， 不要拆成多次再各取一半色，
    // 那样 primary 与 surface 会来自不同规范的色阶、对比度配对不再成立。
    val generated = generatedScheme(
        seed = seed,
        dark = dark,
        // AMOLED 开启生成器的 isAmoled。 它**只覆盖 background/surface/onSurface**
        // 三个色位，其余中性容器与 DARK 逐位相同——补全由下面的 amoledCrushedNeutrals 负责。
        amoled = themeMode == ThemeMode.AMOLED,
        style = style,
        specVersion = specVersion,
    )
    // 奶油档：生成器只认浅色/深色，必须叠加暖化，否则与浅色档逐位相同
    val themed = if (themeMode == ThemeMode.CREAM) generated.warmCreamNeutrals() else generated
    // AMOLED 档：生成器的 isAmoled 覆盖不全（只 3 个色位），卡片/分段底色仍是深灰，
    // 必须由项目把中性容器阶梯压向黑，否则 AMOLED 与深色档肉眼无差别（真机报障）。
    val darkened = if (themeMode == ThemeMode.AMOLED) themed.amoledCrushedNeutrals() else themed
    // scrim 生成器给不透明黑，遮罩必须半透明
    return darkened.copy(scrim = ProjectScrim)
}

/**
 * 生成器的**唯一调用点**：风格与色彩空间在此合流（用户确认的 `3-b`：
 * 色彩空间同时作用于风格生成）。
 *
 * `style` 与 `specVersion` 是**同一次生成**的两个入参， 不要拆成两次调用再各取一半色——
 * 那样 `primary` 与 `surface` 会来自不同规范的色阶，对比度配对不再成立。
 */
private fun generatedScheme(
    seed: Color,
    dark: Boolean,
    amoled: Boolean,
    style: ColorStyle,
    specVersion: ColorSpecVersion,
): ColorScheme = dynamicColorScheme(
    primary = seed,
    isDark = dark,
    isAmoled = amoled,
    style = style.paletteStyle,
    specVersion = specVersion.specVersion,
)

/** 种子色（补上不透明的 alpha 通道）→ 生成器的入参颜色。 */
fun ToneSeed.seedColor(): Color = Color(0xFF000000L or hex)

/**
 * 用户在自定义色板里挑的任意色（`0xRRGGBB`）→ 生成器的入参颜色。
 * 不要让它在组合期抛异常：非法输入按 [ToneSeed.DEFAULT] 处理（老存档/坏值兜底）。
 */
fun customSeedColor(argb: Int?): Color =
    if (argb == null) ToneSeed.DEFAULT.seedColor() else Color(0xFF000000L or (argb.toLong() and 0xFFFFFF))

/** 种子色在指定明暗档下的**实际主色**（色点行显示用：用户选的是种子，屏幕上生效的是这个）。 */
fun ToneSeed.primaryColor(
    dark: Boolean,
    style: ColorStyle = ColorStyle.DEFAULT,
    specVersion: ColorSpecVersion = ColorSpecVersion.DEFAULT,
): Color = primaryColorFor(seedColor(), dark, style, specVersion)

/**
 * 任意种子色在指定明暗档下的实际主色（自定义色点、莫奈色点用）。
 *
 * 必须带上 [style] / [specVersion]：色点展示的是「**这套设置下屏幕会变成什么样**」，
 * 用户改风格或色彩空间后色点不跟着变，就成了误导（等于让用户对着旧值挑）。
 * 不要图省事固定 `ColorStyle.DEFAULT`。
 */
fun primaryColorFor(
    seed: Color,
    dark: Boolean,
    style: ColorStyle = ColorStyle.DEFAULT,
    specVersion: ColorSpecVersion = ColorSpecVersion.DEFAULT,
): Color = generatedScheme(seed, dark, amoled = false, style, specVersion).primary
