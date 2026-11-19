package com.guanlan.compare.ui.glass

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop

/**
 * 底栏观感档位。**缺省 [MD3]**（用户口径：底栏默认用 md3 样式，可切换成胶囊玻璃）。
 *
 * 三档不是一个维度的递进，而是**两种布局形态**：
 * - [MD3] = 不透明 `NavigationBar`，不挂任何录制层、零额外开销；
 * - [FROSTED_CAPSULE] / [LIQUID_CAPSULE] = 悬浮胶囊（同一种形态，两种玻璃观感）。
 *
 * 两档胶囊的差异与面板/滑块条同源：**做在大面积可见的表面色上**，而不是只拉开模糊量级
 * （面板档连调两轮模糊都被真机报「两档没区别」，见 `docs/rules-ui.md`）。
 *
 * 按枚举 `name` 持久化（键 `bottom_bar_style`）：改枚举名会让老设置静默回落 [DEFAULT]。
 */
enum class BottomBarStyle(val label: String) {
    MD3("默认"),
    FROSTED_CAPSULE("毛玻璃"),
    LIQUID_CAPSULE("液态玻璃"),
    ;

    /** 是否要玻璃（= 是否要建采样源、是否要付录制开销）。**唯一判据**，调用方不要各自判 `!= MD3`。 */
    val isGlass: Boolean get() = this != MD3

    companion object {
        val DEFAULT = MD3

        fun fromStoredValue(raw: String?): BottomBarStyle = entries.firstOrNull { it.name == raw } ?: DEFAULT
    }
}

/**
 * 胶囊高度（dp）：照参考库 `LiquidBottomTabs`（64dp）。**玻璃几何的真源**，
 * 门 `BottomBarGlassModeTest` 由它算出「折射带必须严格小于半高」。
 */
/**
 * 底栏高度。**必须等于 M3 `NavigationBar` 的真实高度（80dp）** —— 由
 * `BottomBarHeightTest` 用真实组件量出来钉住（不是钉一个写死的数：M3 改规范这里会红）。
 *
 * 为什么必须一致：凡是"要跟底栏一样高"的地方都引用它 —— 底栏让位时的占位板、选择栏、
 * 玻璃胶囊、页面底部预留、提示抬高量。曾经这里是 **64dp** 而 M3 真底栏是 **80dp** ✗，
 * 于是同一个错账引发四处 16dp 跳动：切设置页内容跳、设置页最后一行被压、
 * 换底栏档跳、进选择态跳（用户逐条报到）。
 */
internal val BottomBarHeight: Dp = 80.dp

/**
 * 贴底提示的统一抬高量（有悬浮底栏时用）。
 *
 * **口径**：只要悬浮底栏在场，所有贴底提示统一抬这么多（选择态再多抬一个选择栏高度）。
 * 宿主逐个用它避让 —— 这条挡的是「提示被底栏压住」这一类反复出现的缺陷
 * （真机先后报过：收藏后的提示、选择上限提示、设置页的「开始记录」）。
 * 底栏是**画在内容之上**的覆盖层，所以不能只靠「内容区的 padding」避开它。
 */
internal val BottomTipLift: Dp = BottomBarHeight + 24.dp

/**
 * 贴底提示的抬高量：**一律** [BottomTipLift]（不分底栏档、不分页）。
 *
 * 为什么不分档：提示宿主 `TopLevelSnackbarHost` 是 **Popup（独立窗口）**，锚在**窗口底部**，
 * **不在** Scaffold 的内容区里 —— 所以"停靠档内容本来就在底栏之上、只要 24dp"这个假设不成立 ✗。
 * 曾经按档分过（玻璃 88 / 停靠 24），后果就是停靠档的收藏提示**正好压在底栏上**（用户报障），
 * 且与设置页（88）**高度不一致**。选择态的选择栏与底栏同高，故也不需要另加。
 */
internal fun bottomTipOffset(): Dp = BottomTipLift

/**
 * 悬浮胶囊底栏的**自身高度**（用户 2026-11-11 要求「上下间距太大、观感偏肥大」）。
 *
 * 与 [BottomBarHeight] 分开的理由：`BottomBarHeight` 必须等于 M3 `NavigationBar` 的真高（80dp，
 * 由 `BottomBarHeightTest` 钉住）—— 那是**停靠档**与「要与底栏同高」的占位/选择栏用的。
 * 悬浮胶囊不是官方组件，没有「必须 80dp」的约束，观感上 64dp + 上下 8dp = 80dp 的视觉带
 * 刚好与停靠档同重，而圆角胶囊在 80dp 时会显得又胖又占地方（真机反馈）。
 */
internal val CapsuleBarHeight: Dp = 64.dp

/**
 * **悬浮档内容区要预留的高度**（胶囊高 + 32dp）。
 *
 * 玻璃/悬浮档的底栏**不占布局位**（浮在内容之上），所以凡是「滚到底还要能看见最后一条」的
 * 滚动内容都必须留出它 —— 首页三个 tab 的列表用它，**设置页的滚动内容也要用它**
 * （用户报「玻璃栏时滑到底，最后一条被胶囊压住」）。
 */
internal val FloatingBarReserve: Dp = CapsuleBarHeight + 32.dp

/**
 * 折射作用带（dp）= 高度的 25%（同胶囊工具栏 12/48、滑块条 10/40）。
 *
 * 不得照抄别处的绝对值：折射/模糊的观感正比于**占元素高度的比例**，
 * 同一个 12dp 搬到 64dp 的胶囊上只占 19%，会退化成一条发丝。
 */
internal val BottomBarRefractionBand: Dp = CapsuleBarHeight / 4

/**
 * 各档取值组。**逐档取，不得写成常量**：`panelGlass` 曾把 blur/lens 写成常量 ⇒
 * 毛玻璃档也折射、两档外观完全相同，真机报「选了液态玻璃没效果」。
 *
 * 语义（与滑块条/面板三档一致）：毛玻璃 = 只模糊、更实；液态 = 边缘真折射 + 轻模糊、更透。
 */
internal val BottomBarStyle.spec: GlassSpec
    get() = when (this) {
        // 默认档走 M3 NavigationBar，不调 glassSurface；这里给全零值只为让门能判「默认档不带任何效果」
        BottomBarStyle.MD3 -> GlassSpec(blur = 0.dp, band = 0.dp, surfaceAlpha = 0f)
        BottomBarStyle.FROSTED_CAPSULE -> GlassSpec(blur = 8.dp, band = 0.dp, surfaceAlpha = 0.55f)
        BottomBarStyle.LIQUID_CAPSULE -> GlassSpec(blur = 2.dp, band = BottomBarRefractionBand, surfaceAlpha = 0.30f)
    }

/**
 * 建采样源。**只有玻璃档才建实例**，默认档返回 null。
 *
 * 为什么把"建不建"收在这里：`rememberLayerBackdrop()` 一挂上就每帧录整个内容区，
 * 默认档建了不用也是白付（与「默认档不挂录制层」是同一条开销纪律）。
 */
@Composable
internal fun rememberBarBackdrop(style: BottomBarStyle): LayerBackdrop? =
    if (!style.isGlass) {
        null
    } else {
        // 读数：切 tab 后如果这个 id 没变，说明采样层**没有重建**——正是「底栏残留上一个 tab」的候选根因
        // （真机 2026-10-28 确认残留「一直在」）。真机诊断用，不参与逻辑。
        rememberLayerBackdrop().also { bd ->
            androidx.compose.runtime.LaunchedEffect(bd) {
                com.guanlan.compare.diagnostics.RuntimeLog.log(
                    "glass:backdrop-created id=${System.identityHashCode(bd)}",
                )
            }
        }
    }

/**
 * 内容区采样源：玻璃档挂录制层，默认档（`backdrop == null`）原样返回同一个 Modifier 实例。
 *
 * 只能挂在**内容区**（列表/页面主体），不能挂在底栏自己身上：采样源与玻璃件互为父子会自采样。
 * 判据与实现都收在共用原语 [paneGlassRecorder] 里，本函数只负责把档位翻译成参数。
 */
internal fun Modifier.barGlassRecorder(style: BottomBarStyle, backdrop: LayerBackdrop?): Modifier =
    paneGlassRecorder(style.isGlass, backdrop)

/**
 * 胶囊玻璃底栏（底栏与悬浮选择栏共用）。
 *
 * **只在玻璃档调用**：`style.isGlass == false` 时调用方应走 M3 `NavigationBar`，
 * 本函数会画出全零参数（等于只剩阴影的半透明条），那是误用。
 *
 * 形状必须是 `CornerBasedShape`（胶囊用的是 `RoundedCornerShape`），
 * 其余形状会让库的 `lens()` 抛 `UnsupportedOperationException`。
 *
 * @param style 玻璃档位；取 [BottomBarStyle.spec] 逐档参数
 * @param backdrop 采样源，由 [rememberBarBackdrop] 建、挂在内容区
 * @param surfaceColor 表面色（一般传主题的 `surfaceContainer`），其 alpha 由档位参数覆盖
 */
@Composable
internal fun GlassCapsuleBar(
    style: BottomBarStyle,
    backdrop: LayerBackdrop,
    modifier: Modifier = Modifier,
    surfaceColor: Color = MaterialTheme.colorScheme.surfaceContainer,
    contentPadding: PaddingValues = PaddingValues(horizontal = 8.dp),
    /**
     * **共享药丸**：返回选中块中心的位置（0..1，按栏宽比例），由调用方持有动画。
     *
     * 为什么用「比例 + `drawBehind`」而不是再摆一个 `Box`：这样**完全不改布局**
     * （Row 的 `weight` 分配、玻璃表面、内边距一律不动），只在绘制阶段画一枚圆角块，
     * 而且是在**内容之下、表面之上**（`drawBehind` 的语义正是如此）。
     * 传 null = 不要药丸（M3 `NavigationBar` 档自己就有官方选中指示器，不走这里）。
     */
    pillFraction: (() -> Float)? = null,
    /** 药丸宽度占栏宽的比例（= 1/项数）。 */
    pillWidthFraction: Float = 0f,
    /**
     * 药丸的不透明度，由调用方跟着换场时钟给（见 [BarPillIndicator] 的 KDoc）。
     *
     * 显隐必须走这个通道、不要靠把 [pillWidthFraction] 打到 0：宽度归零只是「这一帧不画」，
     * 拿它当开关会让节点随状态进出组合，药丸就会在文字底下瞬现/瞬灭（用户报的「标题闪一下」）。
     */
    pillAlpha: Float = 1f,
    pillColor: Color = MaterialTheme.colorScheme.secondaryContainer,
    content: @Composable RowScope.() -> Unit,
) {
    Box(
        modifier = modifier
            .height(CapsuleBarHeight)
            .glassSurface(
                spec = style.spec,
                backdrop = backdrop,
                shape = RoundedCornerShape(percent = 50),
                surfaceColor = surfaceColor,
            ),
    ) {
        // 药丸画在**独立节点**上（不再挂在玻璃表面那一个节点里）：玻璃档表面是 AGSL 着色器，
        // 同一节点内的绘制会跟那一层一起被缓存 → 药丸逐帧变化不重绘，观感就是"只会闪"（用户报障）。
        BarPillIndicator(
            fraction = pillFraction,
            widthFraction = pillWidthFraction,
            contentPadding = contentPadding,
            color = pillColor,
            alpha = pillAlpha,
        )
        Row(
            Modifier.fillMaxSize().padding(contentPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly,
            content = content,
        )
    }
}
