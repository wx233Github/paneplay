package com.paneplay.ui.glass

import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.dp

/**
 * 顶栏玻璃的一组可调参数（九个维度）。
 *
 * ## 为什么从「逐档常量」改成「一组可调值」
 * [ToolbarGlassMode] 是逐档常量枚举：改一次观感就要改代码、重装、再看截图。2026-11-15 对
 * InstallerX-Revived 的截图做像素对比时，差距全在参数上（对方条带平均饱和度 1.0、我们 13.2；
 * 高频残留 3.31 vs 4.89），靠「改代码 → 出包 → 看截图」的循环对不出来，于是先做成运行时可变，
 * 由调试面板在真机上实时拖，调定后写回 [Companion.Default]。
 *
 * ## 为什么是九维
 * 主流毛玻璃（iOS 26 Liquid Glass / Windows Acrylic / macOS vibrancy / 网页 `backdrop-filter`）都在这几个量上取不同值：
 * 模糊半径、白纱不透明度、模糊后的亮度与对比、饱和度、边缘折射的带宽与强度、内高光、内暗边。
 * 库 `io.github.kyant0:backdrop` 能直接给的就这九个（内高光/内暗边走 `drawBackdrop` 的
 * `highlight` / `innerShadow` 具名参数）；**噪点与色散库没有**，要自己写 shader，本轮不做。
 *
 * ## 各参数的边界（超出即失去意义，不是审美偏好）
 * - [blurDp]：0 = 不模糊（等同于关掉玻璃）；> 30dp 采样偏移过大，滚动时边缘会拖出残影。
 * - [veilAlpha]：0 = 只剩模糊，浅色视频上的标题对比不足；> 0.85 = 看不出下面还在滚。
 * - [brightness]：加在模糊结果上的亮度偏移（-0.2~0.2），> 0.2 会洗成一片白。
 * - [contrast]：模糊结果的对比（0.6~1.6），< 0.6 会把内容压成灰板。
 * - [saturation]：1 = 保持原色；0 = 全灰（InstallerX 观感）；> 2 会明显偏色。
 * - [lensBandDp]/[lensAmountDp]：边缘折射的带宽与位移。**必须严格小于元素半高**，
 *   顶栏 64dp 的半高是 32dp，故默认 0（不折射）；> 24dp 会把整条带子拉糊。
 * - [rimAlpha]：顶部内高光（一条亮边），**0 = 不画**；0.05~0.3 之间可读；> 0.4 像贴了塑料膜。
 * - [innerShadowAlpha]：底沿内暗边，**0 = 不画**；0.04~0.12 让带子有厚度；> 0.2 变成一条灰线。
 * - [fadeFraction]：页头高度里用来渐隐的比例。0 = 硬边（下沿一条线，2026-11-15 用户报障）；
 *   0.6 以上标题背后的底板被削掉，字会压在没糊的内容上。
 */
@Immutable
data class TopBarGlassTuning(
    // 2026-11-18 用户报「模糊对字体无效果」：带子下滚过的文字在 5dp 下仍清晰可读，
    // 调到 20dp 让文字明显糊掉（仍是库建议的 <30dp 上限内，滚动拖影可接受）。
    val blurDp: Float = 20f,
    val veilAlpha: Float = 0.05f,
    val brightness: Float = 0f,
    val contrast: Float = 1.00f,
    val saturation: Float = 1.00f,
    val lensBandDp: Float = 8f,
    val lensAmountDp: Float = 5f,
    val rimAlpha: Float = 0f,
    val innerShadowAlpha: Float = 0f,
    val fadeFraction: Float = 0.14f,
) {
    /** 交给 [Modifier.glassSurface] 的参数组。折射强度另行传 [lensAmountDp]（[GlassSpec.amount] 是 `band × 2` 的库约定）。 */
    internal val spec: GlassSpec
        get() = GlassSpec(blur = blurDp.dp, band = lensBandDp.dp, surfaceAlpha = veilAlpha)

    companion object {
        /**
         * 定稿值（`20dp / 5% / 0% / 100% / 100% / 8+5dp / 0% / 0% / 14%`）。
         * 2026-12-10 晚：折射改为 8+5dp（此前被迁移清零）。模糊**暂保持 20dp**——用户要求 8dp，
         * 但 8dp 会撞 `TopBarGlassWiringTest` 的「≥12dp 才糊得掉文字」门（该门来自 2026-11-18
         * 「模糊对字体无效果」的报障），取值待用户拍板后再动。
         * 2026-12-10 用户实报「整窗页顶栏比页面背景亮 8~10/255」：整窗页带子 surfaceAlpha 恒 1，
         * 本档原 contrast=1.10 又把接近白(≈245)的背景推过 255。故本档降为 contrast=1.00、
         * saturation=1.00、fadeFraction=0.14（fade 加大让底边更早化开），brightness 维持 0。
         * 旧装机存档仍会覆盖这组新默认，故 [com.paneplay.MainActivity] 读档前做一次性版本迁移。
         * 模糊由 2026-11-17 的 5dp 上调到 20dp（2026-11-18 用户报「模糊对字体无效果」，要求带子下文字明显糊）；
         * 折射 8+20dp 已于 2026-11-17 废为 0（带子贴屏幕顶，折射只在下沿、看着像画反）。
         * 面板拖出更合适的数就改这里，并删掉 `TopBarGlassTuningSheet` 与那条长按入口
         * （面板不进正式设置：它不是用户要调的东西，是给对观感用的临时标尺）。
         *
         * 两个 `0%` 是**真的不画**：`glassSurface` 的 `rimAlpha` / `innerShadowAlpha` 用 `null` 表达
         * 「走库默认」、`0f` 表达「明确不画」，这里传的是 0f。库的 `InnerShadow.Default` radius 24dp
         * 会在通栏页头底沿压出一道黑边，正是「顶栏有下分割线」的真因。
         */
        val Default = TopBarGlassTuning()

        /**
         * 主流毛玻璃的几套参数，面板里一键切换（2026-11-16 用户要求「去网上找几套主流参数做成可切换方案」）。
         *
         * 数值来源与折算：
         * - **iOS 26 Liquid Glass**：`liquidglass.shayxo.dev` 的实测参数表 —— Regular 档 tint α 0.10、
         *   in-shader blur 10dp、body saturation 1.18、specular 0.55、inner shadow 0.07、软边取带宽里侧 1/4；
         *   Clear 档 tint α 0.04、blur 4dp、saturation 1.05、specular 0.70、inner shadow 0.05
         *   （Apple 原话「permanently more transparent」）。渐隐按「软边 = 带宽 1/4」取 0.25。
         * - **Windows Acrylic**：微软 Fluent 的语义是「tint 0.6 + 提饱和 + 去色噪声 + 亮度混合」，
         *   我们把 tint 落成白纱 0.60、提饱和 1.25、亮度 +0.02、对比 1.06；噪声无对应维度（见类注释）。
         * - **macOS 侧栏 vibrancy**：系统材质偏「薄 + 高饱和」，落成 blur 24dp / 白纱 0.30 / 饱和 1.35。
         * - **CSS 社区常用**（`backdrop-filter: blur(16px) saturate(180%)` + 0.58 白填充 +
         *   `brightness(1.06) contrast(1.04)`）：blur 16dp / 白纱 0.58 / 饱和 1.80 / 亮度 0.05 / 对比 1.04。
         *
         * 内高光与内暗边一律给小的正值：顶栏是横贯全宽的直边，没有圆角靠「边缘折射」表达厚度，
         * 只有这两条线能让它读成一块玻璃而不是一块半透明色块。
         */
        val Presets: List<TopBarGlassPreset> = listOf(
            TopBarGlassPreset("现行", Default),
            TopBarGlassPreset(
                "iOS 常规",
                TopBarGlassTuning(
                    blurDp = 10f,
                    veilAlpha = 0.10f,
                    saturation = 1.18f,
                    rimAlpha = 0.55f,
                    innerShadowAlpha = 0.07f,
                    fadeFraction = 0.25f,
                ),
            ),
            TopBarGlassPreset(
                "iOS 通透",
                TopBarGlassTuning(
                    blurDp = 4f,
                    veilAlpha = 0.04f,
                    saturation = 1.05f,
                    rimAlpha = 0.70f,
                    innerShadowAlpha = 0.05f,
                    fadeFraction = 0.25f,
                ),
            ),
            TopBarGlassPreset(
                "Acrylic",
                TopBarGlassTuning(
                    blurDp = 30f,
                    veilAlpha = 0.60f,
                    brightness = 0.02f,
                    contrast = 1.06f,
                    saturation = 1.25f,
                    rimAlpha = 0.18f,
                    innerShadowAlpha = 0.10f,
                    fadeFraction = 0.45f,
                ),
            ),
            TopBarGlassPreset(
                "macOS",
                TopBarGlassTuning(
                    blurDp = 24f,
                    veilAlpha = 0.30f,
                    contrast = 1.04f,
                    saturation = 1.35f,
                    rimAlpha = 0.35f,
                    innerShadowAlpha = 0.08f,
                    fadeFraction = 0.40f,
                ),
            ),
            TopBarGlassPreset(
                "CSS 常用",
                TopBarGlassTuning(
                    blurDp = 16f,
                    veilAlpha = 0.58f,
                    brightness = 0.05f,
                    contrast = 1.04f,
                    saturation = 1.80f,
                    rimAlpha = 0.22f,
                    innerShadowAlpha = 0.06f,
                    fadeFraction = 0.35f,
                ),
            ),
        )
    }
}

/** 一套命名的毛玻璃参数，面板里做成可点的胶囊。 */
@Immutable
data class TopBarGlassPreset(
    val label: String,
    val tuning: TopBarGlassTuning,
)
