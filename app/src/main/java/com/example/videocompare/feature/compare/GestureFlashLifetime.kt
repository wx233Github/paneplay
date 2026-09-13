package com.example.videocompare.feature.compare

/**
 * 手势提示（音量/亮度百分比、进退秒数）的生命周期。
 *
 * 语义（用户拍板 + 调研一致）：**手势进行中保持常显、手势结束后延时收起**。
 * 用「拖动中每帧重开计时」来近似这个语义是错的——手指按住不动就不再刷新，
 * 计时反倒在手指还按着时先到，提示会莫名其妙消失（真机报障）。
 *
 * 本类把「什么时候该收回」抽成纯逻辑：手势期间 [showDuringGesture] 不设截止时间，
 * 只有 [endGesture]（抬手）或 [showOnce]（双击这类一次性结果）才起计时。
 * 抽成纯逻辑是为了让单测直接测生产代码，而不是在测试里复制一份模式。
 */
class GestureFlashLifetime(
    /** 拖动类（音量/亮度/横滑）结束后的保留时长——调研带 1.5~2s，取 1.5s。 */
    private val sustainedMs: Long = 1_500L,
    /** 一次性提示（双击进退）的时长——调研带 450~800ms，取 700ms。 */
    private val transientMs: Long = 700L,
) {
    var text: String? = null
        private set

    /** null = 不回收（手势还在进行中）。 */
    var deadlineMs: Long? = null
        private set

    /** 手势进行中的刷新：换文案但**不起计时**。 */
    fun showDuringGesture(value: String) {
        text = value
        deadlineMs = null
    }

    /** 一次性提示（双击进退）：立刻起短计时。 */
    fun showOnce(value: String, nowMs: Long) {
        text = value
        deadlineMs = nowMs + transientMs
    }

    /** 手势结束（抬手/取消）：开始收尾计时。手势期间没显示过则什么都不做。 */
    fun endGesture(nowMs: Long) {
        if (text != null) deadlineMs = nowMs + sustainedMs
    }

    /** 到点则清空；返回是否发生了清空。 */
    fun tick(nowMs: Long): Boolean {
        val deadline = deadlineMs ?: return false
        if (nowMs < deadline) return false
        text = null
        deadlineMs = null
        return true
    }

    /** 待机时长（毫秒）——供 Compose 侧决定 `delay` 多久。null 表示无限等。 */
    fun remainingDelayMs(nowMs: Long): Long? =
        deadlineMs?.let { (it - nowMs).coerceAtLeast(0L) }
}
