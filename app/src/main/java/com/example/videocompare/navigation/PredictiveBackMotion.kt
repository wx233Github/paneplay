package com.example.videocompare.navigation

/**
 * 返回预测「翻页」动效参数单一真源。
 *
 * 观感来自三件事，缺一件就变成生硬平移：
 * 1. 跟手曲线非线性（起手快、收尾稳，对应 AndroidX Emphasized）；
 * 2. 底层前一页从 0.9 缩放 + 半透明随手势回正（层次推进）；
 * 3. 滑出页左缘一道阴影落在露出的前一页上（边缘衔接）。
 *
 * 纯 Kotlin 计算，便于 JVM 单测锁死端点与单调性（不引入 Compose 依赖）。
 */
object PredictiveBackMotion {

    private fun clamp(progress: Float): Float =
        progress.takeIf { !it.isNaN() }?.coerceIn(0f, 1f) ?: 0f

    /**
     * 跟手缓动：二次 ease-out（`p(2-p)`）。
     * 拖动一半时页面已走出 75% 行程，收尾段变慢 → 手指与画面不再脱节。
     */
    fun slideFraction(progress: Float): Float {
        val p = clamp(progress)
        return p * (2f - p)
    }

    /** 底层前一页缩放：0 → 0.9，1 → 1.0 */
    fun backgroundScale(progress: Float): Float = 0.9f + 0.1f * clamp(progress)

    /** 底层前一页不透明度：0 → 0.75，1 → 1.0（配合缩放做「由远及近」） */
    fun backgroundAlpha(progress: Float): Float = 0.75f + 0.25f * clamp(progress)

    /** 底层前一页视差位移（px）：起始左偏 8% 页宽，随手势滑回 0，与顶层同向 */
    fun backgroundParallaxPx(progress: Float, pageWidthPx: Float): Float =
        (slideFraction(progress) - 1f) * 0.08f * pageWidthPx

    /** 顶层当前页滑出位移（px） */
    fun foregroundSlidePx(progress: Float, pageWidthPx: Float): Float =
        slideFraction(progress) * pageWidthPx

    /** 顶层当前页不透明度：滑到最远淡出到 0.15，避免「突然消失」 */
    fun foregroundAlpha(progress: Float): Float = 1f - 0.85f * clamp(progress)

    /** 滑出页左缘阴影强度：中段最浓，手势结束时归零（页面已离场） */
    fun edgeShadowAlpha(progress: Float): Float = 0.3f * kotlin.math.sin(clamp(progress) * Math.PI.toFloat())
}
