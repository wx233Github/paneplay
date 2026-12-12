package com.paneplay.ui.theme

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.materialkolor.ktx.animateColorScheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 中性色阶**整套由生成器给出**（Q1=A 完全联动，2026-09-25）。
 *
 * 为什么推翻了旧结构「项目自有中性色阶 + 生成式强调色」：实测（8 种子 × 4 档位）表明
 * 生成器给的整套中性色阶**已满足全部硬约束**——卡片与底色差 116~135/255（门槛 12）、
 * `onSurfaceVariant` 对底色 7.2~16.4:1（门槛 4.5）、`outline` 3.9:1（门槛 3）、
 * AMOLED 底恰为纯黑且边框差 49~83/255（门槛 8）、容器色阶天然单调、`surface == background`。
 *
 * 而旧结构只把强调色交给生成器，后果是**背景/卡片/组标题不跟随色调与莫奈取色**
 * （用户实测「莫奈取色只变主色、背景不变」）——这正是本次修的核心缺陷。
 * 不要退回「四套手写 base + 只覆盖强调色」：那会让联动失效。
 *
 * 生成器仍给不出的两项由下面的**项目修补**补齐（ 不要删）：
 * ① **奶油档**：生成器只认「浅色/深色」，不知道「奶油」——实测浅色与奶油在生成器下
 *    **逐位相同**（四档 distinct 只有 3），必须叠加 [warmCreamNeutrals]；
 * ② **`scrim`**：生成器给**不透明纯黑**，而遮罩（弹窗/底部弹层）必须半透明，
 * 不透明黑会把底下内容全盖住、失去层次。
 *
 * 项目原有几条被真机报障修出来的约束（AMOLED 边框可辨、`outline` 与 `highest` 拉开、
 * `surface == background` 防顶栏色带）仍由 `ThemeSurfaceVariantTest` / `ThemeContrastTest`
 * 逐条守着——**换实现载体不等于放宽判据**。
 */

/**
 * 奶油档暖化增量（刻度 = 1/255；实测 8 种子全通过既有约束的可用值）。
 *
 * 这个值**不能小**：`0.030` 只把蓝压掉一点，紫种子下得 `#FDF7F7`（**G − B = 0**），
 * 观感是**淡粉白而非奶油**——用户据此报「奶油颜色改回来」。`0.080` 下紫种子底色
 * `#FDF7EB`、卡片 `#ECE6DA`（G − B = 12），与旧手写奶油 `#FAF8F5`/`#EAE4DA` 观感一致。
 */
internal const val CreamWarmDelta = 0.080f

/** 遮罩色：半透明黑。生成器给不透明黑，弹窗/底部弹层会失去「底下还能看见」的层次。 */
internal val ProjectScrim = Color(0x6B000000)

/**
 * 主题色过渡时长（对齐参考实现 NeriPlayer 的 `ThemeColorTransitionDurationMs = 420`）。
 *
 * 为什么需要过渡：换色调/开莫奈/切风格都是**整屏几十个色位同时变**，瞬间跳变观感很生硬；
 * 420ms 的缓动让人眼能跟上「颜色在变」这件事本身。
 * 不要再加长（>600ms 会显得拖沓、且设置页连续点选时出现排队感）。
 */
internal const val ColorTransitionDurationMs = 420

/**
 * 两套色阶之间是否**跨越了明暗档**（浅色系 ↔ 深色系）。
 *
 * 用途：决定换色时走渐变还是瞬时（见 `PanePlayTheme` 里的 `animateColorScheme`）。
 * 判据 = 背景**相对亮度**差是否超过 [LightnessTierThreshold]。
 *
 * 为什么用背景亮度而不是比较 `themeMode` 枚举：色阶生成器给的值才是屏幕真实亮度，
 * 而且这个函数只拿到两套 `ColorScheme`（拿不到 themeMode）。实测四档背景亮度：
 * 浅色 0.946 / 奶油 0.934 / 深色 0.0065 / 纯黑 0.000——同档内最大差 0.033、
 * 跨档最小差 0.88，阈值取 0.2 时有 26 倍安全余量（不会因主题微调而误判）。
 */
internal fun crossesLightnessTier(from: ColorScheme, to: ColorScheme): Boolean =
    kotlin.math.abs(from.background.luminance() - to.background.luminance()) > LightnessTierThreshold

/** 相对亮度差阈值（见 [crossesLightnessTier]；实测余量 26 倍， 不要凭感觉调小）。 */
internal const val LightnessTierThreshold = 0.2f

// 注：`Color.luminance()` 复用 `PaletteSwatch.kt` 里的既有实现（同包 internal）。
// 不要在这里再定义一份——重载冲突会让编译失败（曾踩过）。

/**
 * 奶油档暖化：只饰**中性色**， 不动强调色与 `error`（语义色不该被色温污染）。
 *
 * 算法：**只扣 B 通道 `delta`**，R 与 G **都不动**。
 *
 * 为什么只扣 B（2026-09-25 真机报障修正）：奶油的「黄」= **R ≈ G > B**——黄味全来自
 * 「蓝被压下去」，不需要碰 R 和 G。 曾一度写成「抬 R + 压 G + 压 B」的「米黄化」，
 * 那是把 **R 与 G 拉开**，出来的是**粉／鲑鱼色**（紫种子底色 `#FFF3EE`、卡片 `#FBE2DD`，
 * 卡片 R−G = 25），真机一眼就看出「一点都不像奶油」。正确配方下卡片为 `#ECE6DA`
 * （R−G = 6、G−B = 12），与旧手写奶油 `#EAE4DA` **逐通道只差 2/2/0**。
 *
 * 必须**固定施加**，不能写成「够暖就跳过」：偏暖的种子（黄/橙）会因此与浅色档
 * 生成同一个底色、档位分不出来（实测该策略下 8/8 种子全部撞色）。
 *
 * 增量**不能小**：`d=0.030` 时 G−B 只有 0（紫种子 `#FDF7F7`，观感淡粉），
 * 这正是用户上一次报「奶油不像」的原因；`d=0.080` 才有 `G−B ≥ 12` 的明确黄味。
 *
 * 向旧奶油锚点插值这条路径**已证伪**：实测 `outline` 掉到 1.96~2.59、
 * `onSurfaceVariant` 掉到 2.91~3.67，双双破项目对比度门槛，故不采用。
 */
internal fun ColorScheme.warmCreamNeutrals(delta: Float = CreamWarmDelta): ColorScheme {
    // 只压蓝：黄味 = R≈G > B。 不要给 R/G 加系数——那会把 R 与 G 拉开成粉色。
    fun warm(c: Color): Color = Color(
        red = c.red,
        green = c.green,
        blue = (c.blue - delta).coerceAtLeast(0f),
        alpha = c.alpha,
    )

    return copy(
        background = warm(background),
        surface = warm(surface),
        surfaceDim = warm(surfaceDim),
        surfaceBright = warm(surfaceBright),
        surfaceContainer = warm(surfaceContainer),
        surfaceContainerHigh = warm(surfaceContainerHigh),
        surfaceContainerHighest = warm(surfaceContainerHighest),
        surfaceContainerLow = warm(surfaceContainerLow),
        surfaceContainerLowest = warm(surfaceContainerLowest),
        surfaceVariant = warm(surfaceVariant),
        onSurfaceVariant = warm(onSurfaceVariant),
        outline = warm(outline),
        outlineVariant = warm(outlineVariant),
    )
}

/**
 * AMOLED 档修补：把**中性容器阶梯压向纯黑**，只改亮度、保留种子色相。
 *
 * 为什么必须由项目补（2026-09-25 真机报障「AMOLED 没效果了」的根因）：
 * `material-kolor` 生成器的 `isAmoled = true` **只改 `background`/`surface`/`onSurface`
 * 三个色位**，其余 7 个（`surfaceDim`/`surfaceBright`/`surfaceContainerLowest/Low/
 * (Container)/High/Highest`）**与 DARK 逐位完全相同**。于是「整屏交给生成器」后，
 * AMOLED 只剩下页面底是黑的，**卡片/分段底色仍是深灰**，观感与深色档几乎没差别。
 * （实测：`surfaceContainerHigh` DARK=`#2B292F`、AMOLED=`#2B292F`，差 0/255。）
 *
 * 做法：把这些色位按原亮度**等比压暗**到目标区间——保留各自的色相与相对层次
 * （`Lowest` 最暗、`Highest` 最亮），只是整体下移到黑附近。
 * 旧的基线实现是**写死一组纯灰**（`#0A0A0A`/`#141414`/`#1C1C1C`），能过门但丢失
 * 色相、与「整套色阶由种子生成」的完全联动方向相悖，故改为压暗而非写死。
 *
 * 这是**项目修补**，与 [warmCreamNeutrals] 同性质：生成器给不出的部分由项目补齐。
 * 不要因为「生成器已经支持 isAmoled」就把这个函数删掉——它的存在正是因为
 * 生成器的 isAmoled 覆盖不全（实测只覆盖 3 个色位）。
 */
internal fun ColorScheme.amoledCrushedNeutrals(): ColorScheme {
    // 各色位的压暗比例。取值贴着既有门调过（实测全 8 种子）：
    //   `outline` 对**最亮容器**（surfaceContainerHighest）必须 ≥3:1 —— 这是最紧的一条；
    //   `onSurfaceVariant` 对最暗底 ≥4.5:1；卡片对底色 ≥12/255；边框对底色 ≥8/255。
    // 不要凭感觉调：把 `outline` 系数调小（如 0.62）实测掉到 2.62:1、破 3:1 门槛。
    fun crush(c: Color, factor: Float): Color {
        val k = factor.coerceIn(0f, 1f)
        return Color(red = c.red * k, green = c.green * k, blue = c.blue * k, alpha = c.alpha)
    }
    // 页面底与 surface 已经是纯黑（生成器给的），不再处理。
    return copy(
        surfaceDim = crush(surfaceDim, 0.18f),
        surfaceBright = crush(surfaceBright, 0.38f),
        surfaceContainerLowest = crush(surfaceContainerLowest, 0.10f),
        surfaceContainerLow = crush(surfaceContainerLow, 0.22f),
        surfaceContainer = crush(surfaceContainer, 0.32f),
        surfaceContainerHigh = crush(surfaceContainerHigh, 0.46f),
        surfaceContainerHighest = crush(surfaceContainerHighest, 0.54f),
        surfaceVariant = crush(surfaceVariant, 0.28f),
        outline = crush(outline, 0.82f),
        outlineVariant = crush(outlineVariant, 0.32f),
    )
}

/** 统一形状比例：small 8 / medium 12 / large 16 / extraLarge 24。 */
private val AppShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

/** 主色调关闭时的中性种子（近灰，配合 [ColorStyle.NEUTRAL] 生成清爽白）。 */
private val NeutralSeedColor = androidx.compose.ui.graphics.Color(0xFF6E6E6E)

/**
 * 「主色调 + 莫奈」两个都关、且为浅色档时的**纯白档**配色（用户 2026-12-09 定：要 #FFFFFF，
 * 不要灰种子经生成器算出来的近白）。深色档与奶油档仍走 [colorSchemeFor]。
 *
 * 只给用户能感知的主色位与中性位，其余容器色阶（surfaceContainer*）交给 M3 默认白阶，
 * 保证卡片/分段底色仍是干净的灰白层次，不出现青绿色偏。
 */
private val NeutralPureWhiteScheme = lightColorScheme(
    primary = Color(0xFF2F2F2F),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE6E6E6),
    onPrimaryContainer = Color(0xFF1A1A1A),
    secondary = Color(0xFF4A4A4A),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE6E6E6),
    onSecondaryContainer = Color(0xFF1A1A1A),
    tertiary = Color(0xFF4A4A4A),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFE6E6E6),
    onTertiaryContainer = Color(0xFF1A1A1A),
    background = Color.White,
    onBackground = Color(0xFF1F1F1F),
    surface = Color.White,
    onSurface = Color(0xFF1F1F1F),
    surfaceVariant = Color(0xFFF2F2F2),
    onSurfaceVariant = Color(0xFF3C4043),
    surfaceDim = Color(0xFFE6E6E6),
    surfaceBright = Color.White,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFFAFAFA),
    surfaceContainer = Color(0xFFF7F7F7),
    surfaceContainerHigh = Color(0xFFF2F2F2),
    surfaceContainerHighest = Color(0xFFE4E4E4),
    inverseSurface = Color(0xFF303030),
    inverseOnSurface = Color(0xFFF5F5F5),
    inversePrimary = Color(0xFFC7C7C7),
    surfaceTint = Color(0xFF2F2F2F),
    outline = Color(0xFFE0E0E0),
    outlineVariant = Color(0xFFECECEC),
    error = Color(0xFFB3261E),
    onError = Color.White,
)

/** 当前配色是否为「主色调 + 莫奈都关」的纯白档（用结构相等判断；纯白档不会叠主色调染色）。 */
internal fun isNeutralPureWhiteScheme(scheme: ColorScheme): Boolean = scheme == NeutralPureWhiteScheme

/**
 * 卡片页是否走「浅灰打底 + 纯白卡片」（iOS / 多数国产 App 那一派，用户 2026-12-13 定）。
 *
 * 判据取**页面底色的相对亮度**：浅色系（浅色 / 纯白 / 奶油）才交换；
 * 深色与 AMOLED **不交换** —— 那一派在深色下仍是「深底 + 略亮卡片」，
 * 交换会让卡片比页面还暗，等于把层次画反（AMOLED 的页面底必须仍是近纯黑）。
 */
internal fun cardPageSurfaceSwap(scheme: ColorScheme): Boolean = scheme.background.luminance() > 0.5f

@Composable
fun PanePlayTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    toneSeed: ToneSeed = ToneSeed.DEFAULT,
    /** 非 null 时用这个自定义色当种子（仍然只影响强调色，中性色由 [themeMode] 决定）。 */
    customSeed: Int? = null,
    /** 色彩风格（整套配色的生成算法）。莫奈开启时**继续生效**（只是换了种子）。 */
    colorStyle: ColorStyle = ColorStyle.DEFAULT,
    /** 色彩空间（规范版本）。莫奈开启时**仍然生效**。 */
    colorSpecVersion: ColorSpecVersion = ColorSpecVersion.DEFAULT,
    /** 莫奈取色：种子改由系统壁纸给出，[toneSeed] / [customSeed] 随之失效。 */
    dynamicColor: Boolean = false,
    /**
     * 「主色调」总开关。默认开启（=既有彩色观感，不影响老调用点/预览）。
     * 关闭时整站切**中性白**：忽略莫奈/色调/风格，用中性灰种子 + [ColorStyle.NEUTRAL]，
     * 且不再把主色混进背景（对齐 Next Player 的清爽白，用户 2026-12-07 决定缺省关）。
     */
    mainTone: Boolean = true,
    content: @Composable () -> Unit,
) {
    // 全站唯一取色点：业务代码不要自己推导明暗（见 ThemeMode.resolveDark 注释）
    val systemDark = isSystemInDarkTheme()
    val dark = themeMode.resolveDark(systemDark)

    // 莫奈取色：种子来自系统壁纸。**无封面/无素材**，故只能取壁纸（本项目不联网、无图片素材）。
    val monetSeed = if (dynamicColor) rememberMonetSeedColor(LocalContext.current, dark) else null
    // API < 31 取不到壁纸色 —— 回落所选色调， 不要留一个「开关打开但毫无变化」的态。
    // 取色源优先级（2026-12-08 语义 B：只有「主色调 + 莫奈」**两个都关**才中性白）：
    //   1) 莫奈开 → 壁纸种子。此处**不能**再要求 mainTone：两个开关互斥（开莫奈即关主色调），
    //      若仍写成 `mainTone && dynamicColor`，开莫奈必然落到 `!mainTone` 分支变中性灰 ——
    //      表现就是「莫奈开了颜色一点没变」。
    //   2) 主色调关 → 中性灰（色彩风格仍用用户所选：灰种子经算法自然得到中性白）。
    //   3) 自选色 / 固定色调。
    val effectiveMonet = dynamicColor && monetSeed != null

    val effectiveSeed = when {
        effectiveMonet -> monetSeed!!
        !mainTone -> NeutralSeedColor
        customSeed == null -> toneSeed.seedColor()
        else -> customSeedColor(customSeed)
    }

    // 必须 `remember`（2026-09-25 真机报障修正）：`colorSchemeFor` 是**一整条色阶生成**
    // （实测 ~0.8ms/次，SPEC_2025 首次 8ms），而 `ColorScheme` **没有覆写 `equals`**
    // （javap 实测 equals/hashCode 均为 0 个）。不缓存会形成死循环：
    //   每帧新建实例 → `animateColorScheme` 的 transition 按**引用**判定「目标值又变了」
    //   → 动画永不收敛、每帧重置 → 全局持续重组（真机症状：「和色调有关的操作之后一直掉帧」）。
    // 缓存键 = 生成函数的全部入参，任一项变化才重算。
    // 纯白档：主色调与莫奈都关（语义 B）、且为浅色档，才用真 #FFFFFF；奶油档与深色档按原生成。
    val neutralPureWhite = !mainTone && !effectiveMonet && !dark && themeMode != ThemeMode.CREAM
    val cachedColors = remember(
        effectiveSeed,
        themeMode,
        systemDark,
        colorStyle,
        colorSpecVersion,
    ) {
        colorSchemeFor(
            seed = effectiveSeed,
            themeMode = themeMode,
            systemDark = systemDark,
            // 莫奈开启时**不要**把风格回落默认：壁纸色只是换个种子，风格算法照样套得上。
            // （曾一度如此置灰，用户实测「开启莫奈取色时色彩风格用不了」——那是多余限制。）
            style = colorStyle,
            specVersion = colorSpecVersion,
        )
    }
    // 纯白档直接替换整份配色（真 #FFFFFF）；其余沿用生成结果。
    val rawColors = if (neutralPureWhite) NeutralPureWhiteScheme else cachedColors

    // 后台把「另一套色彩空间」也生成好：实测 SPEC_2025 一次 7.3ms，切过去时落在主线程
    // 就是一帧卡顿（用户报「切色彩空间时卡一下，重复点同一档不卡」）。纯函数、可安全并发。
    val otherSpec = if (colorSpecVersion == ColorSpecVersion.SPEC_2025) {
        ColorSpecVersion.SPEC_2021
    } else {
        ColorSpecVersion.SPEC_2025
    }
    LaunchedEffect(effectiveSeed, themeMode, systemDark, colorStyle, otherSpec) {
        withContext(Dispatchers.Default) {
            colorSchemeFor(effectiveSeed, themeMode, systemDark, colorStyle, otherSpec)
        }
    }

    // 颜色过渡：**仅在同一个明暗档内**换色调/开莫奈/切风格时渐变（420ms），
    // 跨明暗档（浅↔深/纯黑）则**瞬时**切换。
    //
    // 为什么跨明暗档必须瞬时（2026-09-25 真机报障「动画效果不对」的根因）：
    // `animateColorScheme` 用 `Color.VectorConverter` **逐通道**插值，而 `background` 与
    // `onBackground` 是**各自独立**插值的。浅色档背景 `#FDF7FF`(亮度 0.95) 与正文
    // `#1D1B20`(亮度 0.014) 相对深色档正好**互换位置**，两条插值线在半路必然**交叉**——
    // 交叉点即「正文与背景同色」。实测 420ms 中途：
    //   浅→深正文对比度最低 **1.10:1** @t=0.5（卡片/次级文字 **1.03:1**）
    //   浅→纯黑最低 **1.25:1**
    //   ——正文门槛是 4.5:1，整屏会先糊成一团灰再变清（用户口径：「动画效果不对」）。
    // 而**同档内**换色（紫→蓝/黄/单色）背景亮度几乎不变，过渡全程 ≥16:1，渐变是安全的。
    //
    // 用 `segment.initialState/targetState` 判定而不是自己存「上一次的档位」状态：
    // 无需额外可变状态，且判据跟着 transition 真正要走的这对起止值走，天然不会漂移。
    //   实测阈值余量极大：同档内最大亮度差 0.033（浅↔奶油），跨档最小 0.88（奶油↔深）——26 倍余量。
    val colors = animateColorScheme(
        colorScheme = rawColors,
        // 这是**带接收者的可组合 lambda**（`this` 即 `Transition.Segment<ColorScheme>`）——
        // 不要写成 `{ segment -> ... }`：那会被解析成 2 参版本、类型推断失败（曾编译报错）。
        animationSpec = {
            if (crossesLightnessTier(initialState, targetState)) {
                // snap = 立即到位，不做插值（避免上面那条「灰糊」区间）
                snap()
            } else {
                tween(durationMillis = ColorTransitionDurationMs, easing = FastOutSlowInEasing)
            }
        },
        label = "colorScheme",
    )

    // 主色调对底层背景着色（用户 2026-11-22 要求「明显一点」）：把 primary 以低比例混进
    // background / surface，让整屏底色带上一点主色倾向。比例压得很低（5% / 4%），正文与对比度
    // 不受影响（文字色不动），仍由 ThemeContrastTest / ThemeSurfaceVariantTest 兜底。
    // 比例固定（2026-12-09 用户删掉「着色强度」滑杆）：不再由用户调，常量即规格。
    val tinted = if (mainTone) {
        colors.copy(
            background = androidx.compose.ui.graphics.lerp(colors.background, colors.primary, 0.05f),
            surface = androidx.compose.ui.graphics.lerp(colors.surface, colors.primary, 0.04f),
        )
    } else {
        colors
    }
    MaterialTheme(
        colorScheme = tinted,
        typography = AppTypography,
        shapes = AppShapes,
        content = content,
    )
}
