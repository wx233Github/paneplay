package com.guanlan.compare.feature.compare

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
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
 * 控制面板玻璃各档的表面色不透明度。**这是两档最主要的可见差异所在**。
 *
 * ## 为什么差异不能只做在「模糊量级」上（2026-09-26 真机连报两轮「两档没区别」）
 * 面板约 **85% 面积是卡片**，卡片只透出约 33% 的光（面板 0.40 × 卡面 0.45）。
 * 模糊差异在卡片上跟着被打到三成：实测 16px 尺度上「毛玻璃残留 0.15 / 液态 0.73」（差 0.58），
 * 透过卡片后只剩 **0.19**；差异明显的分组间隙只有 8dp 宽，肉眼抓不住。
 * ⇒ **模糊量级在这套结构里不是有效维度**，两轮把差距从 2.0× 拉到 2.5× 都白调。
 *
 * ## 按档取整体通透度（大面积、直接可见）
 * 表面色覆盖**整个面板**（卡片外层），是唯一能大范围改变观感的旋钮：
 * - `FROSTED` **0.55**：雾。整体更实、视频只剩色块晃动 ⇒ 强化「磨砂玻璃罩住」的观感。
 * - `LIQUID` **0.30**：透。视频清晰可见、配合轻模糊与边缘透镜 ⇒ 强化「一块玻璃片浮在上面」。
 *
 * 两档透出率 **45% : 70%**（差 25 个百分点），与模糊差异叠加，大面积可辨。
 *
 * ## ⚠ 可读性不靠这个值
 * 卡上文字由**光晕**托底（见 `Type.kt` 的 `withTextHalo`），光晕自己就是文字的直接底色
 * ⇒ 表面色怎么调都不影响文字对比度。故这里可以放心按观感取，不必为可读性让步。
 * （这也是 2026-09-26 那个「玻璃感 vs 可读性无解」被解开的直接收益。）
 */
internal val PanelGlassMode.surfaceAlpha: Float
    get() = when (this) {
        PanelGlassMode.OFF -> 0f
        PanelGlassMode.FROSTED -> 0.55f
        PanelGlassMode.LIQUID -> 0.30f
    }

/**
 * 玻璃档下、面板内卡片底色的不透明度。**按设备是否支持 `RenderEffect` 分档**。
 *
 * ## 为什么卡片不能是实色
 * 初值 0.80（纯数学门反推）。真机截图证实：面板表面 0.50 × 卡面 0.80 ⇒ **视频只剩 10% 透出**，
 * 肉眼就是实色，玻璃白做（用户 2026-09-26：「根本看不出多少效果」）。
 *
 * ## 为什么不能简单调低
 * 卡面 alpha 越低，卡上文字的可读性越依赖「下层被模糊散开」这一托底。而库的 `blur` 在
 * **API < 31 直接 return**（`isRenderEffectSupported()`），本项目 `minSdk 29` ⇒ 29~30 上
 * 卡面就是**没有模糊的半透明色块**。实测纯数学合成：0.45 时 `AMOLED/黄 · 白帧` 的 `outline`
 * 只有 **1.92:1**、`onSurfaceVariant` 4.13:1（门槛 3.0 / 4.5）——真的读不动。
 *
 * ## 分档（本函数）
 * ## 单档 0.42（不再按设备能力分档，2026-09-26 简化）
 * 面板本身已把下层视频模糊（[blurRadius] 按档取值），卡面**只做一层半透明填色**，
 * 故「有没有卡面模糊」这条分档依据已不存在——模糊全部由面板提供，卡面透明度按**纯合成**取一个值即可。
 * 取 **0.45**（用户 2026-09-26 拍板）。两个约束把它夹在中间：
 * - **不能更低**：`FoldSection` 的分区靠**卡片边界**（`docs/design-log.md` 明确拍板过），
 *   0.32 时卡面与面板底的亮度差实测只剩 **5/255** ⇒「时间对齐/播放与显示/视频标识」
 *   三行的卡片边界看不出来，分组语义崩了（用户真机报「分组看不见」）；
 * - **不能更高**：越高越不透，玻璃感越弱。
 * 0.45 时该差值回到 8/255（实色下是 17/255），边界可辨且玻璃明显。
 * 文字可读性由**光晕**托底（见 `Type.kt` 的 `withTextHalo`），不占这个旋钮。
 */
internal const val panelCardAlpha = 0.45f

/**
 * 面板玻璃各档的模糊半径（dp）。
 *
 * ## 两档必须差得**看得出来**（2026-09-26 真机缺陷：选了液态玻璃和毛玻璃一个样）
 * 上一版给 `FROSTED 8 / LIQUID 4`——这 4dp 的差距在小尺寸胶囊上是 2:1，在整块面板上
 * **人眼分不出来**，于是观感完全由「折射带」承载；而折射带只占面板高度的百分之几
 * （见 [refractionBand]），结果两档看起来一样。
 *
 * 现取 **10 : 2（5 倍）**，两档对应两种**材质取向**而非同效果的两种强度：
 * - `FROSTED` **10dp**：目标观感是「**能隐约看到大色块在动**」（用户 2026-09-26 拍板）。
 *   曾取 16dp——实测在 390dp 屏上模糊半径 32px、平均掉约 64px 的一切，视频只剩色彩倾向、
 *   形状全失，与「默认档」在「能否看出后面有视频」这一维度上没有区别，语义塌了。
 * - `LIQUID` **4dp**：官方 Glass Bottom Sheet 取值，细节保留，靠边缘折射出彩。
 *
 * ⚠ **两档的差距是判据不是装饰**。已连续被真机报「两档一样」两轮，值依次是：
 * `8 / 4`（2.0×，且叠了相同取值的卡面模糊把差距淹没）→ `10 / 4`（2.5×，**仍被报「没区别」**）。
 * 根因：**2.5× 的倍数是虚的，人眼看的是绝对差**——`10-4 = 6dp` 的绝对差在整块面板上不够。
 * 现在改成**质性差别**：毛玻璃＝**糊**（10dp，细节不可读）、液态玻璃＝**清**（2dp，细节可见、
 * 靠边缘透镜出彩）。倍数 5×，绝对差 8dp。这比继续调倍数更靠得住：两者不再是「同一种效果的强弱」。
 *
 * 门 `PanelGlassModeTest.frostedBlurIsVisiblyStrongerThanLiquid` 守 ≥2.5×（下限，不是目标）。
 */
internal val PanelGlassMode.blurRadius: Dp
    get() = when (this) {
        PanelGlassMode.OFF -> 0.dp
        PanelGlassMode.FROSTED -> 10.dp
        PanelGlassMode.LIQUID -> 2.dp
    }

/**
 * 面板玻璃液态档的折射作用带（dp）。
 *
 * ## ⚠ 只有**顶边**会真的出现折射带——几何必然，不是参数问题
 * 手机竖屏下面板是个贴满两侧与底部的 bottom sheet：
 * ```
 *   面板      x 0~390,  y 287~844      ← 左/右/底 三边 = 屏幕边缘
 *   录制层(视频) x 12~378, y 64~844
 * ```
 * 折射带要「折射」，必须能从**元素边界之外**采到内容。面板左/右/底三边之外是屏幕外，
 * 采样不到任何东西 ⇒ 那三边画不出折射；只有顶边外侧还有视频区（y 64~287）⇒ 只有顶边有带。
 *
 * **要让另外三边也折射，唯一办法是让面板不再贴满屏**（左右各留 [Spacing.page] 等边距）。
 * 在那之前，下面这些参数只影响顶边那一条。见 `docs/plans/2026-09-26-control-panel-glass.md`「十一」。
 *
 * ## 为什么是 40dp 而不是照抄官方的 16dp
 * 折射带的效果**正比于它占元素高度的比例**，而不是它的绝对值。胶囊 48dp 用 12dp = 25%，
 * 一眼可见；面板高 400~500dp，官方 Glass Bottom Sheet 的 16dp 只占 **3%~4%**，
 * 退化成顶边一条头发丝。Apple 亦明确「larger sizes … **more pronounced** lensing and
 * refraction effects」：大尺寸就该配更大的带。
 *
 * 取 **40dp**（在 400~500dp 面板上占 8%~10%）。门 `PanelGlassModeTest` 守
 * 「≥ 胶囊档 12dp 的 3 倍」，防止再退回「看不见的细线」。
 */
internal val PanelRefractionBand = 40.dp

internal val PanelGlassMode.refractionBand: Dp
    get() = when (this) {
        PanelGlassMode.OFF, PanelGlassMode.FROSTED -> 0.dp
        PanelGlassMode.LIQUID -> PanelRefractionBand
    }

/** 最大采样位移（dp），沿用参考库 `amount = 2 × band` 约定。 */
internal val PanelGlassMode.refractionAmount: Dp
    get() = refractionBand * 2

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
 * 面板玻璃是否启用。**面板只有「不使用 / 跟随所选档位」两种状态，不单独设档位**。
 *
 * 理由：三档枚举描述的是玻璃**材质**（不折射 / 模糊 / 折射），面板与工具栏用的是同一套材质；
 * 给面板再存一份三档会多出一个「工具栏毛玻璃 + 面板液态玻璃」的组合，
 * 而这个组合没有任何语义价值（同屏只可能出现其中一块玻璃）。
 *
 * 与 [ToolbarGlassMode] 同为 public：经 `SettingsDialog` 的 public 参数面向外暴露。
 *
 * ## 为什么不「跟随工具栏」（2026-09-26 用户拍板）
 * 面板与工具栏是两处独立外观，用户要分别调（「面板不要跟随工具栏，改成独立设置」）。
 * 改回「跟随」前先想清楚：面板面积是胶囊的 8 倍以上，两处的最优档位本来就未必相同。
 */
enum class PanelGlassMode(val label: String) {
    /** 默认：不挂录制层、不画玻璃，零开销。**缺省值**（档名与工具栏统一，用户 2026-09-26 要求）。 */
    OFF("默认"),

    /** 毛玻璃：只模糊、**不折射**（同工具栏 `FROSTED` 语义）。 */
    FROSTED("毛玻璃"),

    /** 液态玻璃：边缘真折射 + 轻模糊 + 高光（同工具栏 `LIQUID` 语义）。 */
    LIQUID("液态玻璃"),
    ;

    /** 该档是否需要「采样 + 绘制玻璃」。默认档为 false ⇒ 连录制层都不挂。 */
    val isGlass: Boolean get() = this != OFF

    companion object {
        /** 存档读回：未知/缺失一律回落 [OFF]（旧存档没有这个键）。
         *
         * ⚠ 旧值 `FOLLOW_TOOLBAR`（2026-09-26 当天曾发布过）不再认识 ⇒ 静默回落 `OFF`，
         * 不迁移到具体档位：迁移就等于帮用户做了「面板用哪个档」的选择。
         */
        fun fromStoredValue(value: String?): PanelGlassMode =
            entries.firstOrNull { it.name == value } ?: OFF
    }
}

/**
 * 一档玻璃在**某个具体尺寸元素**上的取值组。
 *
 * ## 为什么新档位用参数组，而不是像 [ToolbarGlassMode] / [PanelGlassMode] 那样逐个扩展属性
 * 新档位要覆盖**多种尺寸**的元素（滑块条外壳约 40dp、顶层 Snackbar 48dp），
 * 逐个写 `xxxBlurRadius` / `xxxRefractionBand` / `xxxSurfaceAlpha` 会膨胀成 6~8 个属性，
 * 而**漏掉任何一档的逐档取**正是真机缺陷的成因（见 [Modifier.panelGlass] 的注释）。
 *
 * ⚠ 既有两个枚举**保持原样不动**：胶囊与面板的取值已被真机验证，重构它们只有风险没有收益。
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
 * 滑块条外壳高度（dp）：`PopoverSliderBar` 的行高，**玻璃几何的真源**。
 *
 * 门 `SliderGlassModeTest` 用它算出「折射带必须小于半高」；`PopoverSliderBar` 也读它，
 * 两者同源 ⇒ 改高这条门会自动跟着变，不会出现「代码改了、门还在守旧值」。
 */
internal val SliderShellHeight = 40.dp

/**
 * 滑块条液态档的折射作用带（dp）。
 *
 * 取 **10dp**：外壳 40dp ⇒ 半高 20dp，10dp 占 25%——与工具栏胶囊（48dp 用 12dp = 25%）
 * **同比例**。作用带的效果正比于「占元素高度的比例」而非绝对值，故按比例对齐，不照抄绝对值。
 * 上限由半高 20dp 卡死（≥20dp 整条被拉糊）。
 */
internal val SliderRefractionBand = 10.dp

/**
 * 滑块条（音量条 / 亮度条）观感三档。**音量条与亮度条共用这一档设置**（用户 2026-10-05 拍板）。
 *
 * 三个落点全部走共用件 `PopoverSliderBar`（工具栏全局音量、工具栏屏幕亮度、逐路/裁剪档内嵌音量），
 * 故只有一套参数。
 */
enum class SliderGlassMode(val label: String) {
    /** 近实色底（现状 alpha 0.88）。**不挂录制层**，零额外开销。 */
    DEFAULT("默认"),

    /** 毛玻璃：只模糊、**不折射**。 */
    FROSTED("毛玻璃"),

    /** 液态玻璃：四边真折射 + 轻模糊 + 高光（滑块条四周都是视频，四条边都能折射）。 */
    LIQUID("液态玻璃"),
    ;

    /** 该档是否需要「采样 + 绘制玻璃」。默认档为 false ⇒ 连录制层都不挂。 */
    val isGlass: Boolean get() = this != DEFAULT

    companion object {
        /** 存档读回：未知/缺失一律回落默认档（旧存档没有这个键）。 */
        fun fromStoredValue(value: String?): SliderGlassMode =
            entries.firstOrNull { it.name == value } ?: DEFAULT
    }
}

/** 滑块条各档取值（元素 = [SliderShellHeight] 高的横条）。 */
internal val SliderGlassMode.spec: GlassSpec
    get() = when (this) {
        SliderGlassMode.DEFAULT -> GlassSpec(blur = 0.dp, band = 0.dp, surfaceAlpha = 0f)
        // 两档的**大面积可见**差异放在表面色上（同面板结论）：滑块条整条都画表面色，
        // 而毛玻璃 8dp / 液态 2dp 的模糊差在小件上会被「一条细轨道」摊薄。
        SliderGlassMode.FROSTED -> GlassSpec(blur = 8.dp, band = 0.dp, surfaceAlpha = 0.55f)
        SliderGlassMode.LIQUID -> GlassSpec(blur = 2.dp, band = SliderRefractionBand, surfaceAlpha = 0.30f)
    }

/**
 * 该面板配置是否需要「采样 + 绘制玻璃」。
 *
 * 面板有**自己独立的三档**（不读工具栏档位），故这里只需看自己。
 */
internal fun Modifier.panelGlass(
    mode: PanelGlassMode,
    backdrop: Backdrop,
    shape: Shape,
    surfaceColor: Color,
): Modifier = this.drawBackdrop(
    backdrop = backdrop,
    shape = { shape },
    effects = {
        vibrancy()
        // ⚠ 三档必须**逐档**给参数：写成常量会让「毛玻璃」档也做折射、且两档外观完全相同
        // （2026-09-26 实现过一版，真机报「跟随工具栏时液态玻璃没有效果」——根因就是这里）。
        blur(mode.blurRadius.toPx())
        lens(mode.refractionBand.toPx(), mode.refractionAmount.toPx())
    },
    shadow = { GlassShadow },
    onDrawSurface = { drawRect(surfaceColor.copy(alpha = mode.surfaceAlpha)) },
)

/**
 * 影子：**用库默认 [Shadow]**（radius 24dp / Black 0.1），不自己编。
 *
 * 参考的 `LiquidBottomTabs` / 官方 Glass Bottom Sheet 均未显式传 shadow ⇒ 走默认值，本项目对齐。
 * 自编过一版 `radius 8dp / alpha 0.16`，悬浮感不足、与参考观感不一致。
 */
private val GlassShadow = Shadow()


/**
 * 创建玻璃的采样源，并**一次性把设备支持档位记进运行日志**。
 *
 * 这条日志是为了分开两种**外观完全相同**的成因（真机报「没有玻璃效果」时一眼可判）：
 * - 设备不支持：`runtimeShader=false`（<API 33 无折射）/ `renderEffect=false`（<API 31 连模糊都没有）；
 * - 采样没接上：支持档位都是 true 却仍无效果 ⇒ 下层视频没被录进 layer
 *   （非 SDR 走 `SurfaceView`、独立图层，库作者确认采不到；`pv:` 日志的 `surfaceClass=` 可对照）。
 *
 * **挂载**必须走 [Modifier.toolbarGlassLayer] 的门——录制整个视频区是每帧的离屏渲染开销，
 * 两侧都默认档时不挂才能真正回到零成本。
 */
@Composable
internal fun rememberToolbarGlassBackdrop(mode: ToolbarGlassMode): LayerBackdrop {
    val backdrop = rememberLayerBackdrop()
    LaunchedEffect(mode) {
        RuntimeLog.log(
            "glass: mode=$mode sdk=${android.os.Build.VERSION.SDK_INT}" +
                " runtimeShader=${isRuntimeShaderSupported()}" +
                " renderEffect=${isRenderEffectSupported()}" +
                " toolbarAlpha=$GlassSurfaceAlpha" +
                " panelAlphaFrosted=${PanelGlassMode.FROSTED.surfaceAlpha}" +
                " panelAlphaLiquid=${PanelGlassMode.LIQUID.surfaceAlpha}" +
                " panelCardAlpha=${panelCardAlpha}" +
                " toolbarBand=${mode.refractionBand.value}/${mode.refractionAmount.value}" +
                " panelBand=${PanelGlassMode.LIQUID.refractionBand.value}/${PanelGlassMode.LIQUID.refractionAmount.value}" +
                " toolbarBlur=${mode.blurRadius.value}" +
                " panelBlurFrosted=${PanelGlassMode.FROSTED.blurRadius.value}" +
                " panelBlurLiquid=${PanelGlassMode.LIQUID.blurRadius.value}" +
                " sliderAlphaFrosted=${SliderGlassMode.FROSTED.spec.surfaceAlpha}" +
                " sliderAlphaLiquid=${SliderGlassMode.LIQUID.spec.surfaceAlpha}" +
                " sliderBand=${SliderGlassMode.LIQUID.spec.band.value}/${SliderGlassMode.LIQUID.spec.amount.value}",
        )
    }
    return backdrop
}

/**
 * 把视频区容器内容登记为玻璃的采样源。
 *
 * ⚠ **两侧都默认档时必须完全不挂**（不是挂一个惰性实现）：`layerBackdrop` 的实现是
 * 在 `draw()` 里 `recordLayer { drawContent() }`，只要挂着就每帧录一次视频区。
 *
 * ⚠ 判据必须**合流全部玻璃消费方**（工具栏胶囊 / 控制面板 / 滑块条）：任一处单开玻璃时
 * 若漏判、没挂录制层，那一处就会画出采样不到东西的半透明块（不崩，但效果全丢，真机上一眼难归因）。
 * 门 `LiquidGlassToolbarTest.disabledLayerAttachesNothing` 对这个参数**逐路做反向实验**守这条。
 *
 * 参数取**布尔**而不是各档枚举：本函数的职责只是「要不要挂录制层」，
 * 档位到「是否要玻璃」的判定留在调用方（`mode.isGlass`），避免函数里再散落枚举分档。
 */
internal fun Modifier.toolbarGlassLayer(
    toolbarEnabled: Boolean,
    panelEnabled: Boolean,
    sliderEnabled: Boolean,
    backdrop: LayerBackdrop,
): Modifier =
    if (toolbarEnabled || panelEnabled || sliderEnabled) this.layerBackdrop(backdrop) else this

/**
 * 玻璃本体：采样 [backdrop] 并绘制模糊（+ 液态档的折射）+ 高光 + 阴影 + 半透明表面。
 * **工具栏胶囊专用**（面板用 [Modifier.panelGlass]，参数不同）。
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
 * 逐路格内的小录制层：**只服务该格的音量条**（单一消费者 ⇒ 一个布尔足够）。
 *
 * ⚠ 为什么逐路音量条不能复用页面级的 [Modifier.toolbarGlassLayer]：它在**录制容器内部**（格内浮层），
 * 采样外层那个 layer 会采到自己上一帧的画面（自反馈拖影），故必须在格内另起一层小的、只录视频内容。
 * 挂载条件 = 「这一格的音量条正开着」且档位要玻璃 ⇒ 关着时零开销。
 */
internal fun Modifier.paneGlassRecorder(enabled: Boolean, backdrop: LayerBackdrop): Modifier =
    if (enabled) this.layerBackdrop(backdrop) else this

/**
 * 玻璃面（新档位通用）：按 [spec] 画模糊（+ 液态档折射）+ 高光 + 阴影 + 半透明表面色。
 *
 * ⚠ 与 [Modifier.panelGlass] / [Modifier.toolbarGlass] 的关系：那两个的取值来自各自枚举的逐属性扩展
 * （已真机验证、**保持原样不动**），本函数取 [GlassSpec]（新档位的参数组）。
 * 三者的画法必须一致：`vibrancy()` → `blur()` → `lens()` → [GlassShadow] → 表面色。
 *
 * ⚠ `lens()` 的 band/amount 在默认档与毛玻璃档都必须为 0：库在两者任一 ≤ 0 时直接 return，
 * 正好表达「这一档不折射」。
 */
internal fun Modifier.glassSurface(
    spec: GlassSpec,
    backdrop: Backdrop,
    shape: Shape,
    surfaceColor: Color,
): Modifier = this.drawBackdrop(
    backdrop = backdrop,
    shape = { shape },
    effects = {
        vibrancy()
        blur(spec.blur.toPx())
        lens(spec.band.toPx(), spec.amount.toPx())
    },
    shadow = { GlassShadow },
    onDrawSurface = { drawRect(surfaceColor.copy(alpha = spec.surfaceAlpha)) },
)

/**
 * 滑块条（音量条 / 亮度条）外壳：默认档 = 现状实色 Surface（alpha 0.88 + 1dp 描边），
 * 玻璃档 = 不套 Surface、直接画玻璃（Surface 是**实色**壳，透不出下层）。
 *
 * 三个落点（工具栏全局音量 / 工具栏屏幕亮度 / 逐路·裁剪档内嵌音量）共用这一份，
 * 档位切换只在这里分叉，调用点不重复「默认档怎么画」。
 */
@Composable
internal fun SliderGlassShell(
    glassMode: SliderGlassMode,
    backdrop: LayerBackdrop?,
    surfaceColor: Color,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(12.dp),
    content: @Composable () -> Unit,
) {
    val glass = glassMode.isGlass && backdrop != null
    if (!glass) {
        Surface(
            modifier = modifier,
            shape = shape,
            color = surfaceColor.copy(alpha = SliderDefaultSurfaceAlpha),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            content()
        }
    } else {
        // 库在测量阶段自带 clip(shape)，内容不会越出圆角，无需再套 Surface
        Box(modifier.glassSurface(glassMode.spec, backdrop!!, shape, surfaceColor)) {
            content()
        }
    }
}

/** 滑块条默认档（现状）的表面色不透明度：与 `PaneVolumePopover` / 两个工具栏弹层同源。 */
private const val SliderDefaultSurfaceAlpha = 0.88f

/**
 * 滑块条（音量条 / 亮度条）观感档：由 `CompareScreen` 在**工作区入口**提供一次，
 * 格内浮层（[PaneVolumePopover]）就地读取。
 *
 * ⚠ 为什么走 CompositionLocal 而不是逐层传参：它要在 `VideoPane` 与 `CroppedVideoPane`
 * 两条路径的格内浮层处读到，而这两条路径的中间层（`VideoWorkspace` → `SharedComparisonSurface`
 * → 各档 surface）已经各有 20+ 个参数，且都与「显示档位」无关；为只影响视觉的一个档位
 * 再去加宽每一条签名，收益不抵成本（同 `LocalGestureFlashClock` 的取舍）。
 *
 * ⚠ 默认值 `DEFAULT` 是**安全兜底**：直接组合 `VideoPane` 的单测（如 `GestureBrightnessE2ETest`）
 * 不必提供它。生产路径必须真的提供 —— 由源码接线门 `SliderGlassWiringTest` 守。
 */
internal val LocalSliderGlassMode = staticCompositionLocalOf { SliderGlassMode.DEFAULT }

// 滚动边缘渐隐已**统一**到 `com.guanlan.compare.ui.theme.ScrollFade.kt`
// （`scrollFadeMask` + `ScrollFadeBox`），此处不再保留第二份实现。
// 理由：同一机制两处各写一遍，改一处必漏另一处——2026-09-25 盘点时 `SettingsDialog`
// 里就还留着被本文件注释否定的旧 `background(Brush)` 写法。
// 依赖方向也要求如此：`ui/theme` 是通用层，不能反过来 import `feature/compare`。
