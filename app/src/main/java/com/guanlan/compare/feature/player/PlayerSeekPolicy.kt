package com.guanlan.compare.feature.player

import androidx.compose.ui.geometry.Offset
import com.guanlan.compare.ui.format.DisplayFormat
import kotlin.math.abs

/**
 * 播放页进度条的**纯逻辑**（门 `PlayerSeekPolicyTest` 直接判）。
 *
 * 抽出来的两件事都是「看不清但一定会错」的：**点击与拖动的区分**（规则明写「只在拖动时出预览，
 * 点击直接 seek」）与**预览弹窗的坐标换算**（`Popup` 的 offset 相对直接父布局，
 * 而拿到的布局坐标是窗口坐标 —— 不减父容器原点就会整体偏移）。
 */
object PlayerSeekPolicy {

    /**
     * 位移超过这个毫秒数才算「拖动」。
     *
     * 点击进度条只会产生**一次** `onValueChange`，且值等于落点、位移为 0 ——
     * 于是点击天然不满足阈值、不出预览图（规则原文：点击（无移动）直接 seek）。
     */
    const val PREVIEW_THRESHOLD_MS = 1_000L

    /** 拖动比例 → 目标位置（夹在片长内）。时长未知（≤0）时恒为 0。 */
    fun positionForFraction(fraction: Float, durationMs: Long): Long =
        (fraction.coerceIn(0f, 1f) * durationMs.coerceAtLeast(0L)).toLong()

    /** 位置 → 拖动比例（进度条的值域是 0f~1f）。时长未知时恒为 0，不产生 NaN。 */
    fun fractionFor(positionMs: Long, durationMs: Long): Float =
        if (durationMs <= 0L) 0f else (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)

    /** 相对起点的位移是否已够「拖动」。 */
    fun isDrag(anchorMs: Long, positionMs: Long): Boolean =
        abs(positionMs - anchorMs) >= PREVIEW_THRESHOLD_MS

    /**
     * 时间读数（单行形态，`12:34 / 1:02:03`）：用在**行内联排**的地方（拖动预览弹窗）。
     *
     * 有片长 → 两段；片长读不出（≤0）→ 只给当前位置，**不编造**一个 0:00 的总长
     * （那会让用户以为片子只有几秒）。
     */
    fun timeText(positionMs: Long, durationMs: Long): String {
        val current = positionText(positionMs)
        val total = DisplayFormat.duration(durationMs)
        return if (total == null) current else "$current / $total"
    }

    /**
     * 底栏第一行的「当前位置」。片长未知时也照样给 `0:00` —— 底栏两行是**固定排版**，
     * 少一行会让控件层在播放器还没报时长的那几百毫秒里上下跳一次。
     */
    fun positionText(positionMs: Long): String = DisplayFormat.duration(positionMs) ?: "0:00"

    /**
     * 底栏第一行的「剩余」形态（`-1:02:03`）。片长未知时返回 null（调用方退回 [positionText]）：
     * 没有总长就算不出剩余，编一个 `-0:00` 是假读数。
     */
    fun remainingText(positionMs: Long, durationMs: Long): String? {
        if (durationMs <= 0L) return null
        val remaining = (durationMs - positionMs).coerceAtLeast(0L)
        return "-" + (DisplayFormat.duration(remaining) ?: "0:00")
    }

    /**
     * 预览弹窗在**窗口级 Popup** 里的 offset。
     *
     * `Popup(offset = ...)` 的 offset 相对**直接父布局**，而 `boundsInWindow` / 触摸坐标都是**窗口**坐标。
     * 不减父容器原点的话，弹窗会随父容器的位置整体偏移 —— 工作区那条规则原文：
     * 「Popup offset 相对直接父布局（按窗口绝对坐标传会随 tile 位置整体错位，必须减父容器
     * `boundsInWindow` 原点）」。播放页父容器通常贴窗口左上角（原点 0,0），但 inset 与
     * 分屏下不是 0，所以照减不误。
     *
     * 水平：跟随拇指并**夹在窗口内**（靠边拖时弹窗不能出屏）；垂直：坐在轨道上方 gap 处，
     * 上方放不下（片子在屏幕顶端）时改放轨道下方，仍放不下就贴顶。
     */
    fun previewPopupOffset(
        thumbXInWindow: Float,
        trackTopInWindow: Float,
        trackBottomInWindow: Float,
        parentOriginX: Float,
        parentOriginY: Float,
        popupWidthPx: Float,
        popupHeightPx: Float,
        gapPx: Float,
        windowWidthPx: Float,
    ): Offset {
        val half = popupWidthPx / 2f
        val winX = (thumbXInWindow - half).coerceIn(0f, (windowWidthPx - popupWidthPx).coerceAtLeast(0f))
        val above = trackTopInWindow - popupHeightPx - gapPx
        val winY = if (above >= 0f) above else (trackBottomInWindow + gapPx)
        return Offset(winX - parentOriginX, winY - parentOriginY)
    }
}

/**
 * 进度条**一次拖动**的状态机（纯逻辑，门 `PlayerSeekPolicyTest` 直判）。
 *
 * 把「点击还是拖动」与「什么时候发预览」从 composable 的 lambda 里搬出来，是因为它们是 R17 的
 * 核心判据、却只写在两个回调体里：源码扫描只能证明「参数传了」，证不了点一下就跑出预览图。
 * 状态机可以被逐条断言 —— 点击（只回调一次）不出预览、拖动过阈值才出、抬手必定提交并清零。
 */
internal class PlayerSeekDragSession {

    /** 本次拖动的起点（第一次回调的值）。null = 还没开始。 */
    private var anchorMs: Long? = null

    /** 当前拖动到的位置（null = 没在拖）。 */
    var positionMs: Long? = null
        private set

    /** 是否已构成「拖动」（可以出预览图了）。 */
    var previewActive: Boolean = false
        private set

    /** 是否正在拖动（供渲染层决定要不要显示弹窗）。 */
    val active: Boolean get() = positionMs != null

    /**
     * 收到一次进度变化，返回**是否应发预览**。
     *
     * 点击进度条只会调一次本方法，且值等于落点 → 位移恒为 0 → 不出预览（规则：点击直接 seek）。
     */
    fun onValueChanged(targetMs: Long): Boolean {
        val anchor = anchorMs
        if (anchor == null) {
            anchorMs = targetMs
        } else if (!previewActive && PlayerSeekPolicy.isDrag(anchor, targetMs)) {
            previewActive = true
        }
        positionMs = targetMs
        return previewActive
    }

    /** 抬手：返回要提交的目标（null = 本次没拖动过，不提交），并清零。 */
    fun finish(): Long? {
        val target = positionMs
        reset()
        return target
    }

    /** 手势取消：只清零，不提交。 */
    fun cancel() = reset()

    private fun reset() {
        anchorMs = null
        positionMs = null
        previewActive = false
    }
}
