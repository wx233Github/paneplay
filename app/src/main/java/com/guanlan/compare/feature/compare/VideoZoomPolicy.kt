package com.guanlan.compare.feature.compare

object VideoZoomPolicy {
    fun clampScale(scale: Float): Float = scale.coerceIn(1f, 4f)

    /**
     * 本次位移是否由缩放层消费（不消费就交给外层整页滚动）。
     *
     * 判据来自「双指缩放触发不了」的根因：两指在手必须**抢占**手势，否则外层 `verticalScroll`
     * 先吃掉位移，捏合永远等到不完整的第二指；已放大（scale > 1）时单指用于平移画面，也不能让页面
     * 跟着滚；**未放大且单指 → 让给页面滚动**（单击/双击/滚动照旧）。
     */
    fun shouldConsumeGesture(pressedPointers: Int, scale: Float): Boolean =
        pressedPointers >= 2 || scale > 1f
}
