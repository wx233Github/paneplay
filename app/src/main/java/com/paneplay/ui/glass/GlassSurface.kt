package com.paneplay.ui.glass

import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.unit.Dp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.colorControls
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow

/*
 * 玻璃的**共用原语**：参数组 + 画法 + 采样源录制开关。
 *
 * 为什么单独一份（原在 `feature/compare/LiquidGlass.kt` 内）：底栏胶囊与悬浮选择栏在
 * `feature/home`，视频区录制层在 `feature/compare`。这两个是平行的 feature 包，
 * 共用件放任何一边都会造出 peer feature 横向依赖；放 `ui/glass/` 则两边都只依赖下层。
 *
 * 画法只此一份：`vibrancy() → blur() → lens() → 阴影 → 表面色` 的顺序是库的观感约定，
 * 多一份实现迟早漂移（各档参数仍由各自枚举逐档提供，本文件不定义任何档位数值）。
 */

/** 玻璃表面色不透明度。
 *
 * **必须足够低才像玻璃**：0.72 实测（真机截图取像素）会把下层画面**洗成一片奶白**——
 * 视频里的圆形图案被压到几乎看不见（胶囊内 (238,228,205) vs 胶囊外圆点 (246,195,142)），
 * 观感就是「盖了层白色遮罩」而不是玻璃。
 * 参考库的标准组件（`LiquidBottomTabs`）同类表面色也只取 0.4，这里对齐。
 *
 * 不透明度的**下限**由可读性定：再低（<0.3）会让浅色视频上的图标/文字对比不足。 */
internal const val GlassSurfaceAlpha = 0.40f

/**
 * 一档玻璃在**某个具体尺寸元素**上的取值组。
 *
 * ## 为什么新档位用参数组，而不是像 [ToolbarGlassMode] / [PanelGlassMode] 那样逐个扩展属性
 * 新档位要覆盖**多种尺寸**的元素（滑块条外壳约 40dp、顶层 Snackbar 48dp），
 * 逐个写 `xxxBlurRadius` / `xxxRefractionBand` / `xxxSurfaceAlpha` 会膨胀成 6~8 个属性，
 * 而**漏掉任何一档的逐档取**正是真机缺陷的成因（见 [Modifier.panelGlass] 的注释）。
 *
 * 既有两个枚举**保持原样不动**：胶囊与面板的取值已被真机验证，重构它们只有风险没有收益。
 *
 * ## 硬约束（与 [ToolbarGlassMode.refractionBand] 同一条）
 * `band` 必须**严格小于元素半高**。库的着色器是 `if (-sd >= refractionHeight) return 原样;`，
 * `refractionHeight` 是「距边缘多少像素内做折射」的**作用带宽度**、不是透镜厚度；
 * 一旦 ≥ 半高，整个元素都落在折射带内、边缘采样被推到元素之外，
 * 观感变成「整片被拉糊」= 毛玻璃。门 `SliderGlassModeTest` 由
 * **常量与元素高度算出**判定，改坏任一边都变红。
 */
internal data class GlassSpec(
    /** 模糊半径（dp）：0 = 这一档不模糊。 */
    val blur: Dp,
    /** 折射作用带（dp）：0 = 这一档不折射。必须严格小于元素半高。 */
    val band: Dp,
    /** 表面色不透明度：0 = 不画表面色（默认档）。 */
    val surfaceAlpha: Float,
) {
    /** 最大采样位移（dp）：沿用库 `amount = 2 × band` 约定（同胶囊 12/24）。 */
    val amount: Dp get() = band * 2
}

/**
 * 影子：**用库默认 [Shadow]**（radius 24dp / Black 0.1），不自己编。
 *
 * 参考的 `LiquidBottomTabs` / 官方 Glass Bottom Sheet 均未显式传 shadow ⇒ 走默认值，本项目对齐。
 * 自编过一版 `radius 8dp / alpha 0.16`，悬浮感不足、与参考观感不一致。
 */
internal val GlassShadow = Shadow()

/**
 * 逐路格内的小录制层：**只服务该格的音量条**（单一消费者 ⇒ 一个布尔足够）。
 *
 * 为什么逐路音量条不能复用页面级的 [Modifier.toolbarGlassLayer]：它在**录制容器内部**（格内浮层），
 * 采样外层那个 layer 会采到自己上一帧的画面（自反馈拖影），故必须在格内另起一层小的、只录视频内容。
 * 挂载条件 = 「这一格的音量条正开着」且档位要玻璃 ⇒ 关着时零开销。
 */
internal fun Modifier.paneGlassRecorder(enabled: Boolean, backdrop: LayerBackdrop?): Modifier =
    // `backdrop == null` = 这一档根本没有采样源实例（默认档不建），与 enabled=false 同义。
    // 两个信号都判：调用方常有「档位 + 局部开关」两重条件，任一条不成立都不该付录制开销。
    if (enabled && backdrop != null) this.layerBackdrop(backdrop) else this

/**
 * 玻璃面（新档位通用）：按 [spec] 画模糊（+ 液态档折射）+ 高光 + 阴影 + 半透明表面色。
 *
 * 与 [Modifier.panelGlass] / [Modifier.toolbarGlass] 的关系：那两个的取值来自各自枚举的逐属性扩展
 * （已真机验证、**保持原样不动**），本函数取 [GlassSpec]（新档位的参数组）。
 * 三者的画法必须一致：`vibrancy()` → `blur()` → `lens()` → [GlassShadow] → 表面色。
 *
 * `lens()` 的 band/amount 在默认档与毛玻璃档都必须为 0：库在两者任一 ≤ 0 时直接 return，
 * 正好表达「这一档不折射」。
 *
 * `shape` 只收 [CornerBasedShape]：库的折射只支持圆角矩形，传 `RectangleShape` 会在
 * **挂载时**抛 `UnsupportedOperationException: Only RoundedRectangularShape or CornerBasedShape
 * is supported in lens effects`（2026-11-12 真机启动即崩的根因）。用类型收窄而不是门，
 * 因为这条约束编译器就能守：要直角就传 `RoundedCornerShape(0.dp)`。
 */
internal fun Modifier.glassSurface(
    spec: GlassSpec,
    backdrop: Backdrop,
    shape: CornerBasedShape,
    surfaceColor: Color,
    /**
     * 是否画投影。**通栏页头必须传 `false`**：投影在页头下沿会形成一条硬边，
     * 看上去就是一道「分隔线」—— 而 2026-11-12 用户选的是 B（页头不加任何线/影）。
     */
    drawShadow: Boolean = true,
    /**
     * 模糊后的饱和度。`null` = 走库的 [vibrancy]（既有的三处调用保持原观感）；
     * 传 0~2 之间的值时改用 [colorControls] 压饱和 —— 顶栏要的是「近灰的雾面」，
     * 而 `vibrancy()` 是**提**饱和，方向相反（2026-11-15 与 InstallerX-Revived 的截图对比：
     * 条带平均饱和度 我们 13.2 / 对方 1.0）。
     *
     * 2026-11-16 起走 `colorControls` 而不是 `ColorMatrix.setToSaturation`：反编译确认其形参就是
     * `(brightness, contrast, saturation)`，同一个 effect 能顺带把亮度与对比也带上，不必叠两个 colorFilter。
     */
    saturation: Float? = null,
    /**
     * 模糊后的亮度偏移与对比（默认 0 / 1 = 不改）。三个一起走库的 `colorControls(brightness, contrast, saturation)`
     * —— 反编译确认的形参顺序就是这三个，`translation = (brightness + 0.5 - 0.5 × contrast) × 255`，
     * 故「0 / 1 / 1」是恒等变换。只在顶栏这一处传非默认值，其余三处调用保持 [vibrancy] 的原观感。
     */
    brightness: Float = 0f,
    contrast: Float = 1f,
    /** 折射强度（dp）。`null` = 走 [GlassSpec.amount]（`band × 2` 的库约定）；顶栏要单独调故可覆盖。 */
    lensAmount: Dp? = null,
    /**
     * 顶部内高光不透明度与内暗边不透明度。**`null` = 走库默认；0 = 真不画。**
     * 顶栏是横贯全宽的直边，没有圆角去表达厚度，只有这两条线能让它读成一块玻璃而不是一块半透明色块。
     *
     *为什么是 `Float?` 而不是 `Float = 0f`：此前实现是 `if (x <= 0f) Xxx.Default else Xxx.Default.copy(alpha = x)`，
     * 即**传 0 等于用库默认值**。而库的默认值不是零（`Highlight.Default` alpha 1.0、
     * `InnerShadow.Default` **radius 24dp**、Black alpha 0.15）→ 调参面板写「0% = 不画」、实际画得更重；
     * 内阴影从四边内压 24dp，在通栏页头的底沿就是一条黑边，正是用户报的「顶栏有下分割线」。
     * 又不能直接把默认值改成 0：胶囊栏与滑块外壳三处调用依赖库默认值才有的亮边/内影（真机验证过的观感）。
     * 故用 `null` 表达「没指定，走库默认」，`0f` 表达「明确不画」，两者分开。
     */
    rimAlpha: Float? = null,
    innerShadowAlpha: Float? = null,
    /**
     * 模糊的边界采样模式。默认 [TileMode.Clamp]（库的默认值：边界外取最近像素）。
     *
     * **通栏页头必须传 [TileMode.Decal]**：页头带子的顶边就是采样层的边界，`Clamp` 会把那几行
     * 「贴边像素」反复放大，内容一滚就一明一暗地闪（2026-12-10 录屏逐帧量到 y0~20 单帧差 10~13/255）。
     * `Decal` 让边界外取透明、边缘自然淡出，与官方 `BlurredEdgeTreatment.Unbounded` 等价。
     * 其余玻璃件（胶囊/面板/滑块）保持 Clamp，不动既有观感。
     */
    blurTileMode: TileMode = TileMode.Clamp,
): Modifier = this.drawBackdrop(
    backdrop = backdrop,
    shape = { shape },
    effects = {
        if (saturation == null && brightness == 0f && contrast == 1f) {
            vibrancy()
        } else {
            colorControls(brightness, contrast, saturation ?: 1f)
        }
        blur(spec.blur.toPx(), blurTileMode)
        lens(spec.band.toPx(), (lensAmount ?: spec.amount).toPx())
    },
    // `null` = 没指定 → 库默认（胶囊/滑块外壳依赖它）；`0f` = 明确不画（顶栏调参面板的 0%）。
    highlight = {
        if (rimAlpha == null) Highlight.Default else Highlight.Default.copy(alpha = rimAlpha.coerceIn(0f, 1f))
    },
    shadow = { if (drawShadow) GlassShadow else Shadow(alpha = 0f) },
    innerShadow = {
        if (innerShadowAlpha == null) {
            InnerShadow.Default
        } else {
            InnerShadow.Default.copy(alpha = innerShadowAlpha.coerceIn(0f, 1f))
        }
    },
    onDrawSurface = { drawRect(surfaceColor.copy(alpha = spec.surfaceAlpha)) },
)
