package com.paneplay.diagnostics

import android.os.Build
import android.os.SystemClock
import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalViewConfiguration
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 滚动诊断探针：**只记录、不消费**任何指针事件，不影响原有滚动与点击。
 *
 * 每次手指按下/抬起记一行，输出「按下时刷新率 / 带符号纵位移 / 页面滚动值变化 / 手势用时 /
 * 触摸阈值 / 按下时还能不能上下滚」，并给出判定：
 * - `LOST`：位移超过 touchSlop、页面没滚，**且这个方向本来还能滚** —— 输入被吞（手势仲裁/嵌套滚动抢走）；
 * - `EDGE`：页面没滚，但那个方向已经到头（按下时 canScroll=false）—— 到边后的正常现象，不算丢手势；
 * - `ok`：页面确实滚了 —— 那么在「要多滑几次才动」的场景里就说明是帧/调频问题。
 *
 * 附加读数（定位「谁把这次拖拽吃了」）：
 * - `cN`：本次手势里被**子节点消费掉**的 Move 事件数（Final 阶段观察）—— 大于 0 说明有子控件抢了拖拽；
 * - `ip`：本次手势期间滚动状态有没有进过 `isScrollInProgress` —— false 说明滚动根本没被启动；
 * - `id`：按下时 `scrollState` 的实例标识 —— 同一手势内前后不一致说明状态被重建（会被重置为 0）。
 *
 * `dy` 为负表示手指上移（期望内容上滚、scroll 变大），为正表示手指下移。
 *
 * 仅在「诊断 → 运行日志」开关打开时落盘（走 [RuntimeLog]），日常无开销。
 */
private class ScrollProbeStats {
    var finalConsumed = 0
}

@Composable
fun rememberScrollProbe(tag: String, scrollState: ScrollState): Modifier {
    val view = LocalView.current
    val touchSlop = LocalViewConfiguration.current.touchSlop
    val stats = remember(tag) { ScrollProbeStats() }
    return Modifier
        .pointerInput(tag, scrollState, touchSlop) {
            var downAt = 0L
            var downY = 0f
            var lastY = 0f
            var downX = 0f
            var lastX = 0f
            var moves = 0
            var startScroll = 0
            var hz = 0f
            var canForward = false
            var canBackward = false
            var sawProgress = false
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.firstOrNull() ?: continue
                    when (event.type) {
                        PointerEventType.Press -> {
                            downAt = SystemClock.uptimeMillis()
                            downY = change.position.y
                            lastY = downY
                            downX = change.position.x
                            lastX = downX
                            moves = 0
                            sawProgress = false
                            stats.finalConsumed = 0
                            startScroll = scrollState.value
                            canForward = scrollState.canScrollForward
                            canBackward = scrollState.canScrollBackward
                            hz = if (Build.VERSION.SDK_INT >= 30) view.display?.refreshRate ?: 0f else 0f
                        }
                        PointerEventType.Move -> {
                            lastY = change.position.y
                            lastX = change.position.x
                            moves++
                            if (scrollState.isScrollInProgress) sawProgress = true
                        }
                        PointerEventType.Release -> {
                            if (downAt != 0L) {
                                val dy = lastY - downY
                                val dx = lastX - downX
                                val scrolled = scrollState.value - startScroll
                                val dur = SystemClock.uptimeMillis() - downAt
                                val slopPx = touchSlop.roundToInt()
                                val wantedUp = dy < 0
                                // 手指上移期望继续往下滚（需要 canScrollForward），下移期望往回滚。
                                val edgeBlocked = if (wantedUp) !canForward else !canBackward
                                val verdict = when {
                                    abs(dy) <= touchSlop -> "ok"
                                    scrolled != 0 -> "ok"
                                    edgeBlocked -> "EDGE"
                                    else -> "LOST"
                                }
                                RuntimeLog.log(
                                    "probe:scroll[$tag] hz=${hz.roundToInt()} dy=${dy.roundToInt()}px " +
                                        "dx=${dx.roundToInt()}px at=(${downX.roundToInt()},${downY.roundToInt()}) " +
                                        "moves=$moves scroll=${scrolled}px dur=${dur}ms slop=${slopPx}px " +
                                        "fwd=$canForward back=$canBackward cN=${stats.finalConsumed} " +
                                        "ip=$sawProgress id=${System.identityHashCode(scrollState)} $verdict",
                                )
                                downAt = 0L
                            }
                        }
                    }
                }
            }
        }
        // 旁路：在 Final 阶段数「已经被消费掉的 Move」，判断这次拖拽是否被子节点抢走。
        .pointerInput(tag, scrollState) {
            awaitPointerEventScope {
                while (true) {
                    val ev = awaitPointerEvent(PointerEventPass.Final)
                    if (ev.type == PointerEventType.Move && ev.changes.any { it.isConsumed }) {
                        stats.finalConsumed++
                    }
                }
            }
        }
}
