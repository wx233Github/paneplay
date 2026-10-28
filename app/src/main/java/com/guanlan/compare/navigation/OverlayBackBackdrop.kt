package com.guanlan.compare.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableFloatState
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
    /**
     * 正在返回的那一页自己的进度 / 补完状态**对象**（不是快照值）。
     *
     * ⚠ 必须持有对象引用：上一版只存了一份 `mutableFloatStateOf(0f)` 副本，页面把进度写进自己的
     * 状态、从不写这里 → 下层永远读到 0，表现为「底层等顶层走完才动」（显示范围）
     * 与「底层空白、没有压暗」（全部会话）。
     */
    private var pageProgress: MutableFloatState = mutableFloatStateOf(0f)
    private var pageFling: MutableFloatState = mutableFloatStateOf(0f)

    /** 正在返回的页面所在层；0 表示没有正在进行的预测返回。 */
    val depth = mutableIntStateOf(0)

    /**
     * 该页的**底页**层号：只有这一层会被补位/压暗。
     *
     * ⚠ 上一版用「`depth > layer` 就动」，等于让所有下层一起动 —— 显示范围页（3）会把
     * **首页内容（0）**也推走，而玻璃底栏正是采样这一层画的，表现为「返回预测污染了底栏」
     * （真机 2026-10-28）；「全部会话」也因此露出窗口底色（白、无压暗）。现在改为显式声明。
     */
    val backdropLayer = mutableIntStateOf(0)

    /** 手势开始：记下自己的层号与自己那两个状态对象。 */
    fun begin(
        layer: Int,
        backdropLayer: Int,
        progress: MutableFloatState,
        fling: MutableFloatState,
    ) {
        depth.intValue = layer
        this.backdropLayer.intValue = backdropLayer
        pageProgress = progress
        pageFling = fling
        com.guanlan.compare.diagnostics.RuntimeLog.log("back:begin layer=$layer")
    }

    /** 手势结束（提交或取消都走这里，补间结束后清空层号）。 */
    fun end() {
        com.guanlan.compare.diagnostics.RuntimeLog.log("back:end was=${depth.intValue}")
        depth.intValue = 0
        backdropLayer.intValue = 0
    }

    /** 合成进度：跟手 + 提交补完。 */
    fun combined(): Float = PredictiveBackMotion.mergedProgress(
        pageProgress.floatValue,
        pageFling.floatValue,
    )
}

/**
 * 下层补位：当有更靠上的层正在返回时，本层从左侧滑入（`backgroundShiftPx`）。
 *
 * @param layer 本层号；`depth > layer` 时才动。
 */
fun Modifier.overlayBackBackdrop(layer: Int): Modifier = graphicsLayer {
    if (OverlayBackBackdrop.depth.intValue != 0 && OverlayBackBackdrop.backdropLayer.intValue == layer) {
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
    if (OverlayBackBackdrop.depth.intValue == 0) return
    if (OverlayBackBackdrop.backdropLayer.intValue < layer) return
    val p = OverlayBackBackdrop.combined()
    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = PredictiveBackMotion.backgroundScrimAlpha(p) }
            .background(Color.Black),
    )
}

/**
 * 跟手期间的**节流读数**：每 ≥120ms 打一行，用来区分「进度没走」与「进度走了但画面没动」。
 *
 * 为什么要这个：`back:begin/end` 只能证明处理器进了，证明不了「底页是否真的在动」。
 * 真机 2026-10-28 的三个渲染问题（底页空白、玻璃底栏被污染、切 tab 残留）都卡在这一步。
 */
fun logGestureProgress(tag: String, progress: Float) {
    val now = android.os.SystemClock.elapsedRealtime()
    if (now - lastLogAt < 120L) return
    lastLogAt = now
    com.guanlan.compare.diagnostics.RuntimeLog.log(
        "back:$tag p=${"%.2f".format(progress)} depth=${OverlayBackBackdrop.depth.intValue} backdrop=${OverlayBackBackdrop.backdropLayer.intValue}",
    )
}

private var lastLogAt = 0L

/**
 * 层几何读数：只在尺寸**变化**时打一行。
 *
 * 用途：判断被补位的那个盒子到底是「整窗尺寸」还是「被 insets 收窄的内容区」——
 * 若是后者，位移会被父级裁掉，表现为「进度走了但画面不动」（真机 2026-10-28 的「全部会话白色无压暗」）。
 */
private var lastW = -1
private var lastH = -1

fun logLayerGeometry(tag: String, widthPx: Int, heightPx: Int) {
    if (widthPx == lastW && heightPx == lastH) return
    lastW = widthPx
    lastH = heightPx
    com.guanlan.compare.diagnostics.RuntimeLog.log("geom:$tag w=$widthPx h=$heightPx")
}
