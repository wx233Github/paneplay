package com.example.videocompare.navigation

/**
 * 返回预测「翻页」动效参数单一真源。
 *
 * 对齐系统级预测返回的层次（Android 12+ back-to-home / Material 预测返回）：
 * - **离场的当前页**才是被操作的对象：向右滑出 + 圆角 + 轻微缩小 + 阴影；
 * - **底下的父页**静止不动（不缩放、不加圆角、无视差），只负责被露出来。
 * 早期版本把缩放/视差做在父页上，既不像系统动效，也让父页每帧重算变换。
 *
 * 纯 Kotlin 计算，便于 JVM 单测锁死端点与单调性（不引入 Compose 依赖）。
 */
object PredictiveBackMotion {

    /** 离场页圆角半径（dp），与系统 back-to-home 的 28dp 对齐 */
    const val CORNER_RADIUS_DP = 28f

    /** 离场页最大缩小量（1 → 0.94） */
    private const val SHRINK = 0.06f

    /** 离场页阴影强度（dp），滑到最远时最浓 */
    private const val SHADOW_DP = 12f

    private fun clamp(progress: Float): Float =
        progress.takeIf { !it.isNaN() }?.coerceIn(0f, 1f) ?: 0f

    /**
     * 跟手缓动：二次 ease-out（`p(2-p)`）。
     * 拖动过半就走完 75% 行程，收尾变慢 → 手指与画面不脱节（线性跟手是"生硬"主因）。
     */
    fun slideFraction(progress: Float): Float {
        val p = clamp(progress)
        return p * (2f - p)
    }

    /** 离场页滑出位移（px）：结束时整页离屏 */
    fun foregroundSlidePx(progress: Float, pageWidthPx: Float): Float =
        slideFraction(progress) * pageWidthPx

    /** 离场页缩放：0 → 1.0，1 → 0.94 */
    fun foregroundScale(progress: Float): Float = 1f - SHRINK * clamp(progress)

    /** 离场页圆角（dp）：随手势长出来，静止时为 0（不影响正常渲染路径） */
    fun foregroundCornerRadiusDp(progress: Float): Float = CORNER_RADIUS_DP * clamp(progress)

    /** 离场页阴影（dp） */
    fun foregroundShadowDp(progress: Float): Float = SHADOW_DP * clamp(progress)
}
