package com.guanlan.compare.feature.player

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import com.guanlan.compare.ui.gesture.VideoZoomPolicy

/**
 * 播放页的缩放态 —— 手势层与画面层共用的**唯一一份**。
 *
 * ## 为什么必须是一个引用型 holder，而不是两个 `Float`/`Offset` 形参
 *
 * 手势层原先拿的是 `rememberUpdatedState(zoomScale)` 装的**快照**（一个普通数据类），而
 * 「当前是否处于缩放态」这个判据被**同一帧里的另一枚 pointerInput**（单指拖动）读：
 * 快照滞后一拍，放大后的单指位移就会被判成亮度/音量，而不是平移画面。
 * 真机两次报障（「放大后无法平移」「松手后像断触」）都落在这一拍上。
 *
 * 用 holder 之后两边读到的都是**当下值**，不存在快照窗口。
 *
 * ## 为什么平移限位由手势层自己夹（用它的 `size`）
 *
 * 原先限位依赖宿主经 `onSizeChanged` 上报的 `paneSize`：那是个**跨层复制的尺寸**，
 * 上报晚一拍或被漏掉时 `clampOffset(boxWidth = 0)` 会把平移余量算成 0 —— 症状恰好是
 * 「放大看得见、就是拖不动」，与「没接线」在界面上无法区分。手势层自己的 `size`
 * 就是要判断的那个盒子，不需要第二份。
 *
 * 判据本身仍在纯函数 [VideoZoomPolicy] 里（`clampScale`/`clampOffset`/`isZoomed`），此处只做持有与转发。
 */
internal class PlayerZoomState(initialScale: Float = 1f) {
    var scale by mutableStateOf(VideoZoomPolicy.clampScale(initialScale))
        private set

    var offset by mutableStateOf(Offset.Zero)
        private set

    /** 本次手势是否处在缩放态（供手势分派判优先级：缩放态禁用其他单指手势）。 */
    fun isZoomed(): Boolean = VideoZoomPolicy.isZoomed(scale, offset)

    /**
     * 按**增量**更新（缩放与平移同时到达时先算新缩放、再按新缩放夹平移）。
     *
     * `clampOffset` 在 `scale <= 1f` 时返回 `Offset.Zero`，故「捏回原大小」自动居中，
     * 不会留下残余位移。
     */
    fun applyGesture(zoomChange: Float, panChange: Offset, boxWidth: Float, boxHeight: Float) {
        val next = VideoZoomPolicy.clampScale(scale * zoomChange)
        scale = next
        offset = VideoZoomPolicy.clampOffset(
            offset = offset + panChange,
            boxWidth = boxWidth,
            boxHeight = boxHeight,
            scale = next,
        )
    }

    /** 双击复位（回 1.0x 并居中）。 */
    fun reset() {
        scale = 1f
        offset = Offset.Zero
    }
}
