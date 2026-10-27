package com.guanlan.compare.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer

/**
 * 覆盖页（设置页 / 全部会话 / 显示范围）预测返回时，**下层页面**的补位与压暗。
 *
 * 为什么需要这一份共享状态：设置页二级页的返回是**双层**效果 —— 前景飞走的同时，
 * 底层首页从左侧补位、并被压暗；而设置页根层、「全部会话」、「显示范围」这三页的下层
 * 分属不同宿主（首页 tab 内容 / 设置页），进度状态若只留在页面内部，下层就永远不知道要动。
 *
 * 层号约定（越大越靠上）：
 * - 0 = 首页 tab 内容
 * - 1 = 设置页（整窗）
 * - 2 = 「全部会话」页（整窗）
 * - 3 = 「显示范围 / 管理文件夹」（在 `MainActivity` 根 Box 里、设置页之上）
 *
 * 各页只手写自己的层号，宿主按「当前层号 > 本层号」决定要不要对自己做补位/压暗。
 */
object OverlayBackBackdrop {
    /** 跟手进度（0..1），由正在返回的那一页写入。 */
    val progress = mutableFloatStateOf(0f)

    /** 提交段补完量（0..1），与 [progress] 合成后用。 */
    val fling = mutableFloatStateOf(0f)

    /** 正在返回的页面所在层；0 表示没有正在进行的预测返回。 */
    val depth = mutableIntStateOf(0)

    /** 手势开始：记下自己的层号（0 之外的最小值保证下层立即开始补位）。 */
    fun begin(layer: Int) {
        depth.intValue = layer
        progress.floatValue = 0f
        fling.floatValue = 0f
    }

    /** 手势结束（提交或取消都走这里，补间结束后清空）。 */
    fun end() {
        depth.intValue = 0
        progress.floatValue = 0f
        fling.floatValue = 0f
    }

    /** 合成进度：跟手 + 提交补完。 */
    fun combined(): Float = PredictiveBackMotion.mergedProgress(
        progress.floatValue,
        fling.floatValue,
    )
}

/**
 * 下层补位：当有更靠上的层正在返回时，本层从左侧滑入（`backgroundShiftPx`）。
 *
 * @param layer 本层号；`depth > layer` 时才动。
 */
fun Modifier.overlayBackBackdrop(layer: Int): Modifier = graphicsLayer {
    if (OverlayBackBackdrop.depth.intValue > layer) {
        val p = OverlayBackBackdrop.combined()
        val shift = PredictiveBackMotion.foregroundShiftPx(p, size.width)
        translationX = PredictiveBackMotion.backgroundShiftPx(shift, size.width)
    } else {
        translationX = 0f
    }
}

/** 下层压暗：有更靠上的层正在返回时叠一层黑罩（`backgroundScrimAlpha`）。 */
@Composable
fun OverlayBackScrim(layer: Int) {
    if (OverlayBackBackdrop.depth.intValue <= layer) return
    val p = OverlayBackBackdrop.combined()
    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = PredictiveBackMotion.backgroundScrimAlpha(p) }
            .background(Color.Black),
    )
}
