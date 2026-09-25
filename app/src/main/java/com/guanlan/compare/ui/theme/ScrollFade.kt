package com.guanlan.compare.ui.theme

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** 渐隐带默认宽度（与原实现一致，各调用点可覆盖）。 */
internal val ScrollFadeWidth = 28.dp

/**
 * 滚动边缘渐隐：**以 `DstOut` 擦除内容**，而不是叠一层底色。
 *
 * 原先用 `Modifier.background(Brush(Transparent → 底色))` 有两个真实缺陷（真机截图取像素确认）：
 * 1. 玻璃态下等于**叠第二层表面色**（0.40 叠加 0.40 → 0.64），在胶囊右端拉出一条更白的竖带；
 * 2. 渐变末端（最外层）是满 alpha 的底色，越过它就没这层叠加 → 出现**硬台阶**，
 *    观感是「图标被竖向截断」，而不是渐渐淡出。
 *
 * `DstOut` 是真正把内容擦成透明、露出下层（卡片或玻璃底色），渐变末端无台阶。
 * ⚠ 擦除量只取决于渐变的 alpha，所以掩码色**必须用 `Color.Black`**，不能用主题底色——
 * 用底色时，若下层本身带 alpha，擦除会跟着变浅、渐隐失效。
 *
 * ⚠ 必须与内容处在**同一个离屏图层**里才生效（见 [ScrollFadeBox] 与 `CompareScreen` 工具栏的
 * `CompositingStrategy.Offscreen`）：否则 `DstOut` 会连带擦掉容器自己的底色。
 */
internal fun Modifier.scrollFadeMask(brush: Brush): Modifier =
    this.drawBehind { drawRect(brush = brush, blendMode = BlendMode.DstOut) }

/**
 * 横向滚动容器 + **左右两侧**边缘渐隐：内容放不下时，两侧各渐隐一条，
 * 提示「这个方向还有内容」。两侧都按 [ScrollState] 实时判断——滑到尽头那一侧自动消失，
 * 所以它不会骗人（滚到头还留个渐隐条会让人以为还能滑）。
 *
 * **为什么左右都要**：只做右侧时，滑到中间状态左侧同样有内容被硬切一半，
 * 观感是「第一个胶囊被截断」而不是「还能往左滑」（真机报障口径）。
 *
 * ⚠ `content` 收到的是**要挂到可滚动内容自身**的 Modifier（已含 `fillMaxWidth` +
 * `horizontalScroll`），调用侧只需把它交给内部的 `Row`/`ChoiceBlockGroup` 等容器；
 * 🚫 不要在外层再包一层 `horizontalScroll`（嵌套滚动会让渐隐判断失效）。
 *
 * ⚠ 渐隐带用**固定高度**（`fadeHeight`）而不是 `fillMaxHeight`：本组件常被放进
 * `verticalScroll` 的容器里（约束 `maxHeight = Infinity`），`fillMaxHeight` 会取到无限高
 * 而把整段撑开——工具栏那处踩过同类坑（见 `CompareScreen` 渐隐层注释）。
 */
@Composable
internal fun ScrollFadeBox(
    scrollState: ScrollState,
    modifier: Modifier = Modifier,
    fadeWidth: Dp = ScrollFadeWidth,
    fadeHeight: Dp = 44.dp,
    content: @Composable (Modifier) -> Unit,
) {
    Box(
        modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen },
    ) {
        content(Modifier.fillMaxWidth().horizontalScroll(scrollState))
        if (scrollState.canScrollForward) {
            Box(
                Modifier
                    .align(Alignment.CenterEnd)
                    .width(fadeWidth)
                    .height(fadeHeight)
                    .scrollFadeMask(Brush.horizontalGradient(listOf(Color.Transparent, Color.Black))),
            )
        }
        if (scrollState.canScrollBackward) {
            Box(
                Modifier
                    .align(Alignment.CenterStart)
                    .width(fadeWidth)
                    .height(fadeHeight)
                    .scrollFadeMask(Brush.horizontalGradient(listOf(Color.Black, Color.Transparent))),
            )
        }
    }
}
