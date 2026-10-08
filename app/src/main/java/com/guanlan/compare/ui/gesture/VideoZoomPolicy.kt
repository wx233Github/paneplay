package com.guanlan.compare.feature.compare

import androidx.compose.ui.geometry.Offset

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
     * 已放大时想滚整页：双击复位（2026-10-02 起**所有页面通用**），或在画面框外拖动。
     */
    fun shouldConsumeGesture(pressedPointers: Int, scale: Float): Boolean =
        pressedPointers >= 2 || scale > 1f

    /**
     * 当前是否处在**缩放态**（已放大，或残留平移）。手势分派只认这一个判据：
     * 缩放态下禁用其他手势（长按变速、横滑进退、竖滑音量/亮度、双击分区进退/播放），
     * 双击＝清除缩放（回 1.0x 并居中）。2026-10-02 用户拍板。
     */
    fun isZoomed(scale: Float, offset: Offset): Boolean = scale > 1f || offset != Offset.Zero

    /**
     * 平移限位：放大后的平移必须让画面**始终盖住帧盒**，不允许把画面拖出框外（露出底色）。
     *
     * 换算依据 `graphicsLayer` 的语义：先按 `transformOrigin`（默认**中心**）缩放，再按父坐标平移，
     * 所以四个方向的可移动余量都是**溢出的一半** = `(scale − 1) × 边长 / 2`；未放大（scale ≤ 1）余量为 0
     * （顺带把「捏回 1x」时的残留偏移一起归零）。
     *
     * 为什么现在才加：放大后单指平移是 2026-10-02 才修好并真机验过的行为，此前没人拖到过边界
     * （用户拍板「放大后能把画面拖出框外，要加限位」）。
     */
    fun clampOffset(offset: Offset, boxWidth: Float, boxHeight: Float, scale: Float): Offset {
        val overflow = (scale - 1f).coerceAtLeast(0f)
        val maxX = overflow * boxWidth.coerceAtLeast(0f) / 2f
        val maxY = overflow * boxHeight.coerceAtLeast(0f) / 2f
        return Offset(offset.x.coerceIn(-maxX, maxX), offset.y.coerceIn(-maxY, maxY))
    }
}
