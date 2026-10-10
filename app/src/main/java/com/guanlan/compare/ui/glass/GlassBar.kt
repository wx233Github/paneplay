package com.guanlan.compare.ui.glass

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
 * ⚠ 按枚举 `name` 持久化（键 `bottom_bar_style`）：改枚举名会让老设置静默回落 [DEFAULT]。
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
internal val BottomBarHeight: Dp = 64.dp

/**
 * 贴底提示的统一抬高量（有悬浮底栏时用）。
 *
 * **口径**：只要悬浮底栏在场，所有贴底提示统一抬这么多（选择态再多抬一个选择栏高度）。
 * 宿主逐个用它避让 —— 这条挡的是「提示被底栏压住」这一类反复出现的缺陷
 * （真机先后报过：收藏后的提示、选择上限提示、设置页的「开始记录」）。
 * ⚠ 底栏是**画在内容之上**的覆盖层，所以不能只靠「内容区的 padding」避开它。
 */
internal val BottomTipLift: Dp = BottomBarHeight + 24.dp

/**
 * 贴底提示的抬高量。**唯一判据**：玻璃（悬浮）档抬 [BottomTipLift]，
 * MD3 停靠档只留 24dp（那时底栏在 Scaffold 底槽里、内容本来就在它上面）。
 *
 * ⚠ 首页与设置页**必须都走它** —— 两处各写各的条件就出现过「设置页提示比收藏提示高出一截」
 * （设置页曾无条件抬 BottomTipLift ✗）。
 */
internal fun bottomTipOffset(style: BottomBarStyle, selecting: Boolean = false): Dp =
    if (style.isGlass || selecting) BottomTipLift else 24.dp

/**
 * 折射作用带（dp）= 高度的 25%（同胶囊工具栏 12/48、滑块条 10/40）。
 *
 * 🚫 不得照抄别处的绝对值：折射/模糊的观感正比于**占元素高度的比例**，
 * 同一个 12dp 搬到 64dp 的胶囊上只占 19%，会退化成一条发丝。
 */
internal val BottomBarRefractionBand: Dp = BottomBarHeight / 4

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
    if (style.isGlass) rememberLayerBackdrop() else null

/**
 * 内容区采样源：玻璃档挂录制层，默认档（`backdrop == null`）原样返回同一个 Modifier 实例。
 *
 * ⚠ 只能挂在**内容区**（列表/页面主体），不能挂在底栏自己身上：采样源与玻璃件互为父子会自采样。
 * 判据与实现都收在共用原语 [paneGlassRecorder] 里，本函数只负责把档位翻译成参数。
 */
internal fun Modifier.barGlassRecorder(style: BottomBarStyle, backdrop: LayerBackdrop?): Modifier =
    paneGlassRecorder(style.isGlass, backdrop)

/**
 * 胶囊玻璃底栏（底栏与悬浮选择栏共用）。
 *
 * ⚠ **只在玻璃档调用**：`style.isGlass == false` 时调用方应走 M3 `NavigationBar`，
 * 本函数会画出全零参数（等于只剩阴影的半透明条），那是误用。
 *
 * ⚠ 形状必须是 `CornerBasedShape`（胶囊用的是 `RoundedCornerShape`），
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
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier = modifier
            .height(BottomBarHeight)
            .glassSurface(
                spec = style.spec,
                backdrop = backdrop,
                shape = RoundedCornerShape(percent = 50),
                surfaceColor = surfaceColor,
            )
            .padding(contentPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceEvenly,
        content = content,
    )
}
