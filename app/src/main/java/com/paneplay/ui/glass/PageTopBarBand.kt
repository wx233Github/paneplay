package com.paneplay.ui.glass

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.paneplay.feature.compare.TopBarGlassHeight
import com.paneplay.ui.glass.ToolbarGlassMode

/**
 * 整窗页（「全部会话」、设置首页与设置二级页）的页头带子。
 *
 * ## 为什么整窗页也要一条带子
 *
 * 这三页原先各自用一条 M3 `TopAppBar`：它自己刷不透明容器色、也不在采样层之上，
 * 于是列表滚到它下面时没有任何东西被糊住 —— 用户 2026-11-16 的原话是「全部会话页和设置
 * 二级页顶栏没有模糊」。首页那条带子（`HomeScreen` 里的 `Box(...).glassSurface(...)`）
 * 做了三件事：采样下方已画像素、按 `TopBarGlassTuning` 调玻璃、底边用渐变遮罩化开；
 * 这里把同样的三件事抽成一件共用件，供整窗页使用。
 *
 * ## 与首页那条带子的差别（刻意保留）
 *
 * 首页那条还要跟着列表滚动淡入（`topBarSurfaceAlpha`），本件只做静态玻璃：
 * 整窗页的顶栏一直压在内容上、没有「滚动出白底」的状态。参数面因此小很多。
 *
 * ## 用法（两步，缺一不可）
 *
 * 1. 页面内容挂采样层：`Modifier.topBarGlassRecorder(mode, backdrop)`；
 * 2. 页头顶部放本件，内容用 `content` 槽传入（本件会给它加状态栏高度的上内边距）。
 *
 * 少了第 1 步，玻璃采样到的是一片空白 —— 看起来「模糊没生效」，与当初的报障一模一样。
 *
 * @param statusBarInset 状态栏高度。整窗页自己吃窗口 inset，带子必须从屏幕最顶端铺下来，
 *   否则状态栏那一截与带子之间会出现一条硬边（首页曾因同样的原因出现「上线」）。
 * @param surfaceAlpha 玻璃带的整体不透明度（0=不画）。静止在顶部时设为 0，内容滚到带子下面才淡入 ——
 *   与首页 [HomeScreen] 的 `topBarSurfaceAlpha` 同一套「乙 滚动感知」纪律；不传则常显（1f）。
 *   只作用在玻璃层，不淡化页头文字。
 * @param bar 页头内容。传入的 `Modifier` 已带状态栏上内边距，直接交给 `TopAppBar(modifier = …)`。
 */

/** 通栏带子向上多画的余量：模糊边界挪到屏幕外，顶边不再闪、也不需要遮盖。 */
private val TopBarTopBleed = 3.dp

@Composable
internal fun TopBarGlassLayer(
    backdrop: LayerBackdrop?,
    tuning: TopBarGlassTuning,
    surfaceAlpha: Float,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier
            .graphicsLayer {
                alpha = surfaceAlpha
                compositingStrategy = CompositingStrategy.Offscreen
            }
            .drawWithContent {
                drawContent()
                // 软边渐隐只在玻璃档画：默认档（关模糊）没有 backdrop，若也套这层竖向渐隐，
                // 带子下缘会透出下方内容，看着像「关了模糊仍有一条半透明/发虚的过渡带」（用户 2026-11-23 报）。
                // 默认档保持整条不透明实色。
                if (backdrop != null) {
                    drawRect(
                        brush = Brush.verticalGradient(
                            0f to Color.Black,
                            (1f - tuning.fadeFraction).coerceIn(0f, 1f) to Color.Black,
                            1f to Color.Transparent,
                        ),
                        blendMode = androidx.compose.ui.graphics.BlendMode.DstIn,
                    )
                }
            },
    ) {
        Box(
            Modifier
                .matchParentSize()
                .then(
                    if (backdrop != null) {
                        Modifier.glassSurface(
                            spec = tuning.spec,
                            backdrop = backdrop,
                            shape = RoundedCornerShape(0.dp),
                            surfaceColor = MaterialTheme.colorScheme.background,
                            drawShadow = false,
                            saturation = tuning.saturation,
                            brightness = tuning.brightness,
                            contrast = tuning.contrast,
                            lensAmount = tuning.lensAmountDp.dp,
                            rimAlpha = tuning.rimAlpha,
                            innerShadowAlpha = tuning.innerShadowAlpha,
                        )
                    } else {
                        Modifier.background(MaterialTheme.colorScheme.background)
                    },
                ),
        )
    }
}

@Composable
internal fun PageTopBarBand(
    mode: ToolbarGlassMode,
    backdrop: LayerBackdrop?,
    tuning: TopBarGlassTuning,
    statusBarInset: Dp,
    modifier: Modifier = Modifier,
    surfaceAlpha: Float = 1f,
    bar: @Composable (Modifier) -> Unit,
) {
    // 顶边再往上多画 [TopBarTopBleed]：模糊的采样边界被挪到屏幕外，屏幕上看到的第一行采的是真实像素，
    // 于是既不会「顶点闪烁」，也不需要任何实色/渐变遮盖（那些都会被读成泛白或缝）。
    Box(
        modifier
            .zIndex(1f)
            .offset(y = -TopBarTopBleed)
            .fillMaxWidth()
            .height(TopBarGlassHeight + statusBarInset + TopBarTopBleed),
    ) {
        // 玻璃必须是**遮罩 Box 的子节点**：离屏层里先画出真正的玻璃，再乘 DstIn 竖向渐变，
        // 底边的折射/厚度才被渐隐掉，只剩上边缘那一圈（与首页 `HomeScreen` 一致）。
        // 以前玻璃是**兄弟节点**、遮罩 Box 是空的 —— DstIn 拿渐变乘一张空图，渐变永不生效，
        // 底边折射满强度，于是页看起来「折射跑到下顶点」（用户 2026-11-18 报：全部会话/设置子页
        // 折射在下顶点，与视频库相反）。子节点化后上下观感与视频库一致。
        // 采样保持 Clamp（Decal 会让边缘淡出=透字，2026-12-11 真机否掉）。
        // 顶边那 2~3 行的抖动，用**8dp 竖向渐变**（背景色→透明）盖过去：渐变没有硬边，所以不会出「缝」，
        // 又因为上方是不透明的背景色，也不会透字。
        TopBarGlassLayer(backdrop, tuning, surfaceAlpha, Modifier.matchParentSize())
        Box(
            Modifier
                .fillMaxWidth()
                // 5dp、起始 0.72 不透明度：只压住最上面那一两行的抖动。之前 8dp 全不透明会读成「顶点泛白」。
                .height(5.dp)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            MaterialTheme.colorScheme.background.copy(alpha = 0.72f),
                            MaterialTheme.colorScheme.background.copy(alpha = 0f),
                        ),
                    ),
                ),
        )
        bar(Modifier.padding(top = statusBarInset))
    }
}
