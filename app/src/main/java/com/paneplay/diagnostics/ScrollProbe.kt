package com.paneplay.diagnostics

import android.os.Build
import android.os.SystemClock
import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.Composable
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
 * 每次手指按下/抬起记一行，输出「按下时刷新率 / 最大纵向位移 / 页面滚动值变化 / 手势用时 / 触摸阈值」，
 * 并给出判定：
 * - `LOST`：位移超过 touchSlop 但滚动值没变 —— 输入被吞（手势仲裁/嵌套滚动抢走）；
 * - `ok`：页面确实滚了 —— 那么在「要多滑几次才动」的场景里就说明是帧/调频问题。
 *
 * 仅在「诊断 → 运行日志」开关打开时落盘（走 [RuntimeLog]），日常无开销。
 */
@Composable
fun rememberScrollProbe(tag: String, scrollState: ScrollState): Modifier {
    val view = LocalView.current
    val touchSlop = LocalViewConfiguration.current.touchSlop
    return Modifier.pointerInput(tag, scrollState, touchSlop) {
        var downAt = 0L
        var downY = 0f
        var maxDy = 0f
        var startScroll = 0
        var hz = 0f
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull() ?: continue
                when (event.type) {
                    PointerEventType.Press -> {
                        downAt = SystemClock.uptimeMillis()
                        downY = change.position.y
                        maxDy = 0f
                        startScroll = scrollState.value
                        hz = if (Build.VERSION.SDK_INT >= 30) view.display?.refreshRate ?: 0f else 0f
                    }
                    PointerEventType.Move -> {
                        maxDy = maxOf(maxDy, abs(change.position.y - downY))
                    }
                    PointerEventType.Release -> {
                        if (downAt != 0L) {
                            val scrolled = scrollState.value - startScroll
                            val dur = SystemClock.uptimeMillis() - downAt
                            val slopPx = touchSlop.roundToInt()
                            val lost = maxDy > touchSlop && scrolled == 0
                            RuntimeLog.log(
                                "probe:scroll[$tag] hz=${hz.roundToInt()} move=${maxDy.roundToInt()}px " +
                                    "scroll=${scrolled}px dur=${dur}ms slop=${slopPx}px " +
                                    if (lost) "LOST" else "ok",
                            )
                            downAt = 0L
                        }
                    }
                }
            }
        }
    }
}
