package com.guanlan.compare.feature.compare

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.guanlan.compare.diagnostics.RuntimeLog
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.isRenderEffectSupported
import com.kyant.backdrop.isRuntimeShaderSupported
import com.kyant.backdrop.shadow.Shadow

/**
 * 液态玻璃工具栏（`io.github.kyant0:backdrop`）。
 *
 * ## 接线机制（两层，缺一不可）
 * 1. **采样源**：视频区容器挂 [Modifier.layerBackdrop]，把该容器内容录进一个 `GraphicsLayer`。
 * 2. **玻璃件**：工具栏用 [Modifier.drawBackdrop] 采样上面那个 layer，做折射/高光/阴影。
 *
 * 玻璃件**不能**录进自己的采样源（会自采样）；所以工具栏必须是录制容器之外的兄弟节点，
 * 这是 [Modifier.toolbarGlassLayer] 只挂视频区、工具栏浮层另起一层的原因。
 *
 * ## 采样边界（真机验证点，作者已在 issue #98 确认）
 * backdrop 只能捕获参与 Compose 绘制录制的内容。本项目视频表面按内容分流：
 * - SDR → `TextureView`：`view.draw()` 会把内容画进录制 canvas，玻璃**有机会**采到画面；
 * - 非 SDR（HDR/DV）→ `SurfaceView`：内容在**独立图层**，`view.draw()` 只画背景，
 *   玻璃采不到画面（作者原话：`SurfaceView or TextureView that can't be captured by backdrop`）。
 *
 * 采不到时不会出黑块：采样层为空 → [Modifier.drawBackdrop] 画出的 backdrop 是透明的，
 * 玻璃只剩半透明表面色 + 高光 + 阴影，视频直接透过来仍是可读的降级态。
 *
 * ## 版本门槛（库内自判，静默降级，不抛异常）
 * - `lens()`（真折射）需 **API 33+**（AGSL RuntimeShader）；
 * - `blur()` / `vibrancy()` 需 **API 31+**（RenderEffect）；
 * - 本项目 `minSdk 29`：29~30 只留高光/阴影/半透明，31~32 多一层模糊，33+ 才是完整折射。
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
 * 工具栏观感三档。
 *
 * **为什么要有「毛玻璃」这一档**：真机反馈「这不是毛玻璃吗，哪里有液态玻璃效果」——
 * 说明单纯「模糊」也是一种独立观感，混在「玻璃开/关」两态里无法表达。
 */
enum class ToolbarGlassMode(
    /** 设置页显示名。 */
    val label: String,
) {
    /** 不透明外壳（现状）。**不挂录制层**，零额外开销。 */
    DEFAULT("默认"),

    /** 毛玻璃：只模糊、**不折射**（`lens` 不参与）。 */
    FROSTED("毛玻璃"),

    /** 液态玻璃：边缘真折射 + 高光。 */
    LIQUID("液态玻璃"),
    ;

    /** 该档是否需要「采样 + 绘制玻璃」。默认档为 false ⇒ 连录制层都不挂。 */
    val isGlass: Boolean get() = this != DEFAULT

    companion object {
        /** 存档读回：未知/缺失一律回落默认档（旧存档没有这个键，或存的是旧布尔键）。 */
        fun fromStoredValue(value: String?): ToolbarGlassMode =
            entries.firstOrNull { it.name == value } ?: DEFAULT
    }
}

/**
 * 各档的模糊半径（dp）。
 *
 * - `FROSTED` 用 8dp（`LiquidBottomTabs` 的取值）：这一档**卖点就是模糊**，给足；
 * - `LIQUID` 只给 2dp（`LiquidButton` 的取值）：折射边缘才是主角，模糊过头会把透镜糊掉
 *   ——真机「看起来像毛玻璃」的成因之一就是这里曾用 8dp。
 */
internal val ToolbarGlassMode.blurRadius: Dp
    get() = when (this) {
        ToolbarGlassMode.DEFAULT -> 0.dp
        ToolbarGlassMode.FROSTED -> 8.dp
        ToolbarGlassMode.LIQUID -> 2.dp
    }

/**
 * 折射作用带宽度（dp）：**只有距边缘这么宽的范围内做折射**。`DEFAULT`/`FROSTED` 不折射。
 *
 * ⚠ **必须严格小于 `ToolbarCapsuleHeight / 2`（=24dp）**，这是本档的核心几何约束：
 * 库的着色器是 `if (-sd >= refractionHeight) return 原样;`，`refractionHeight` 是
 * **「距边缘多少像素内做折射」**，不是「透镜厚度」。一旦它 ≥ 半高，**整个元素都落在折射带内**、
 * 边缘采样被推到元素之外，观感就是「整片被拉糊」= 毛玻璃，而不是「边缘一圈透镜」。
 *
 * 曾取 24dp（抄 `LiquidBottomTabs`，那是 **64dp** 高的组件，24dp 只占其高度的 37.5%），
 * 搬到我们 **48dp** 的胶囊上恰好 = 半高 24dp → 覆盖整个胶囊、折射感全失。真机报「这不是毛玻璃吗」。
 * 门 `LiquidGlassToolbarTest.refractionBandStaysInsideCapsule` 锁这条不变式。
 *
 * 现在用 12dp：与本项目胶囊**同高**（48dp）的参考组件 `LiquidButton` 正是 `lens(12, 24)`。
 */
internal val ToolbarGlassMode.refractionBand: Dp
    get() = when (this) {
        ToolbarGlassMode.DEFAULT, ToolbarGlassMode.FROSTED -> 0.dp
        ToolbarGlassMode.LIQUID -> 12.dp
    }

/**
 * 最大采样位移（dp）。参考库所有组件都遵循 **`amount = 2 × band`**
 * （`LiquidToggle` 5/10、`LiquidButton` 12/24、playground 归一化同比例），本项目沿用。
 */
internal val ToolbarGlassMode.refractionAmount: Dp
    get() = refractionBand * 2

/**
 * 影子：**用库默认 [Shadow]**（radius 24dp / Black 0.1），不自己编。
 *
 * 参考的 `LiquidBottomTabs` 未显式传 shadow ⇒ 走默认值，本项目对齐。
 * 自编过一版 `radius 8dp / alpha 0.16`，悬浮感不足、与参考观感不一致。
 */
private val GlassShadow = Shadow()

/**
 * 创建工具栏玻璃的采样源，并**一次性把设备支持档位记进运行日志**。
 *
 * 这条日志是为了分开两种**外观完全相同**的成因（真机报「没有玻璃效果」时一眼可判）：
 * - 设备不支持：`runtimeShader=false`（<API 33 无折射）/ `renderEffect=false`（<API 31 连模糊都没有）；
 * - 采样没接上：支持档位都是 true 却仍无效果 ⇒ 下层视频没被录进 layer
 *   （非 SDR 走 `SurfaceView`、独立图层，库作者确认采不到；`pv:` 日志的 `surfaceClass=` 可对照）。
 *
 * **挂载**必须走 [Modifier.toolbarGlassLayer] 的门——录制整个视频区是每帧的离屏渲染开销，
 * 默认档不挂才能真正回到零成本。
 */
@Composable
internal fun rememberToolbarGlassBackdrop(mode: ToolbarGlassMode): LayerBackdrop {
    val backdrop = rememberLayerBackdrop()
    LaunchedEffect(mode) {
        RuntimeLog.log(
            "glass: mode=$mode sdk=${android.os.Build.VERSION.SDK_INT}" +
                " runtimeShader=${isRuntimeShaderSupported()}" +
                " renderEffect=${isRenderEffectSupported()}" +
                " alpha=$GlassSurfaceAlpha" +
                " band=${mode.refractionBand.value}/${mode.refractionAmount.value}" +
                " blur=${mode.blurRadius.value}",
        )
    }
    return backdrop
}

/**
 * 把视频区容器内容登记为玻璃的采样源。
 *
 * ⚠ `mode` 为默认档时**完全不挂**（不是挂一个惰性实现）：`layerBackdrop` 的实现是
 * 在 `draw()` 里 `recordLayer { drawContent() }`，只要挂着就每帧录一次视频区。
 */
internal fun Modifier.toolbarGlassLayer(
    mode: ToolbarGlassMode,
    backdrop: LayerBackdrop,
): Modifier = if (mode.isGlass) this.layerBackdrop(backdrop) else this

/**
 * 玻璃本体：采样 [backdrop] 并绘制模糊（+ 液态档的折射）+ 高光 + 阴影 + 半透明表面。
 *
 * 调用方需保证 `this` 已被 [Modifier.toolbarGlassLayer] 登记过采样源，且**不在**录制容器内部。
 * 形状由库在测量阶段 `clip = true` 施加，内容不会越出圆角，无需调用方再 `clip`。
 *
 * ⚠ `lens()` 的 `band`/`amount` 在**默认档与毛玻璃档都必须为 0**：库在
 * `refractionHeight <= 0f || refractionAmount <= 0f` 时直接 return，正好表达「这一档不折射」。
 */
internal fun Modifier.toolbarGlass(
    mode: ToolbarGlassMode,
    backdrop: Backdrop,
    shape: Shape,
    surfaceColor: Color,
): Modifier = this.drawBackdrop(
    backdrop = backdrop,
    // shape 由调用方在**组合期**读 MaterialTheme.shapes.large 后传入：`shape` 参数是
    // `() -> Shape`，在 lambda 里读 MaterialTheme 属绘制期读取，会破坏 Compose 的读取跟踪。
    // 必须是 CornerBasedShape（RoundedCornerShape 就是）：lens() 只认
    // RoundedRectangularShape / CornerBasedShape，其余会抛 UnsupportedOperationException。
    shape = { shape },
    effects = {
        vibrancy()
        blur(mode.blurRadius.toPx())
        lens(mode.refractionBand.toPx(), mode.refractionAmount.toPx())
    },
    shadow = { GlassShadow },
    onDrawSurface = { drawRect(surfaceColor.copy(alpha = GlassSurfaceAlpha)) },
)

/**
 * 滚动边缘渐隐：**以 DstOut 擦除内容**，而不是叠一层底色。
 *
 * 原先用 `Modifier.background(Brush(Transparent → 胶囊底色))` 有两个真实缺陷（真机截图取像素确认）：
 * 1. 玻璃态下等于**叠第二层表面色**（0.40 叠加 0.40 → 0.64），在胶囊右端拉出一条更白的竖带；
 * 2. 渐变末端（最外层）是满 alpha 的底色，越过它就没这层叠加 → 出现**硬台阶**，
 *    观感是「图标被竖向截断」，而不是渐渐淡出。
 *
 * DstOut 是真正把内容擦成透明、露出下层（玻璃或胶囊底色），渐变末端无台阶。
 * ⚠ 擦除量只取决于渐变的 alpha，所以掩码色**必须用 `Color.Black`**，不能用主题底色——
 * 用胶囊底色时，玻璃态的 alpha 只有 0.40，擦除会跟着变浅、渐隐失效。
 *
 * ⚠ 必须与内容处在**同一个离屏图层**里才生效（见调用点的 `CompositingStrategy.Offscreen`）：
 * 否则 DstOut 会连带擦掉胶囊自己的玻璃背景。
 */
internal fun Modifier.scrollFadeMask(brush: Brush): Modifier =
    this.drawBehind { drawRect(brush = brush, blendMode = BlendMode.DstOut) }
