package com.guanlan.compare.feature.compare

object VideoZoomPolicy {
    fun clampScale(scale: Float): Float = scale.coerceIn(1f, 4f)

    /**
     * 本次位移是否由缩放层消费（不消费就交给外层整页滚动）。
     *
     * 判据：**两指在手**（捏合、双指平移）**或已放大**（单指平移画面）才消费；未放大时的单指一律让给
     * 整页滚动。三轮真机报障都落在这一行：
     * ① 两指不抢占 → 外层 `verticalScroll` 先吃掉位移，捏合永远等不到完整的第二指（「双指缩放触发不了」）；
     * ② 未放大也让单指消费 → 整页滚不动，用户「只能从屏幕边缘滑动」；
     * ③ 已放大仍让单指滚页面 → 放大后挪不动画面、看不到局部（2026-10-02 用户报障）。
     *
     * ②与③都靠 [scale] 区分，缺一不可：只看两指会把③判坏，只看 scale 会把②判坏。
     * 已放大时想滚整页：双击复位（像素检视页的 `doubleTapZoomResetEnabled`），或在画面框外拖动。
     */
    fun shouldConsumeGesture(pressedPointers: Int, scale: Float): Boolean =
        pressedPointers >= 2 || scale > 1f
}
