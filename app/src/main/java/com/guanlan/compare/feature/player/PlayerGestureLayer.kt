package com.guanlan.compare.feature.player

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalViewConfiguration
import com.guanlan.compare.playback.GestureSettings
import com.guanlan.compare.playback.GestureZonePolicy
import com.guanlan.compare.ui.gesture.VideoZoomPolicy
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 手势的落地动作（全部由宿主提供）。
 *
 * 为什么打成一包：一次手势层要往外发 11 种动作，逐个当形参传会让 `PlayerScreen` 的签名
 * 与调用点都读不出「这条是哪一类」。装包后调用点按名字给，缺哪个编译器会说。
 */
internal data class PlayerGestureTargets(
    val onBrightnessChange: (Float) -> Unit,
    val onVolumeChange: (Int) -> Unit,
    val onSeekTo: (Long) -> Unit,
    val onTogglePlay: () -> Unit,
    val onHoldStart: () -> Unit,
    val onHoldEnd: () -> Unit,
    /** 手势进行中的读数（音量/亮度/跳幅）：跟着手势走，抬手才收 */
    val onFlashDuringGesture: (String) -> Unit,
    /** 一次性提示（双击、复位）：立刻起短计时 */
    val onFlashOnce: (String) -> Unit,
    val onGestureEnd: () -> Unit,
    val onTap: () -> Unit,
)

/**
 * 播放页手势层：**双指缩放/平移、竖滑左亮度/右音量、横滑进退、双击分区进退/中央播放暂停、长按倍速**，
 * 与工作区那套同口径（灵敏度、起始值累加、缩放态优先）。
 *
 * ## 三条纪律（都是工作区踩过的坑，原样搬过来）
 * ① 竖滑作用在左半还是右半，判据取**手势起点**：拖动中按当前位置重判会让「音量」中途变「亮度」；
 * ② 变化量从**起始值 + 累计比例**算，不从「当前值 + 本帧增量」算（小增量会被取整吞掉，上滑不动）；
 * ③ 长按收尾**另挂**一个 `pointerInput` 等抬手（`onLongPress` 之后不会再有回调），
 *    并配 `try/finally` 兜底 —— 持按中控件离组会取消手势协程，漏发会让速度与静音**永久**残留。
 */
@Composable
internal fun PlayerGestureLayer(
    gestures: GestureSettings,
    brightness: Float,
    volumePercent: Int,
    positionMs: Long,
    durationMs: Long,
    /** 缩放态：与画面层共用的唯一一份（见 [PlayerZoomState] 的 KDoc —— 快照会滞后一拍）。 */
    zoom: PlayerZoomState,
    isPlaying: Boolean,
    holdSpeed: Float,
    targets: PlayerGestureTargets,
    modifier: Modifier = Modifier,
) {
    // 手势协程可能被取消（长按中控件离组），读外部状态一律经 rememberUpdatedState
    val latest by rememberUpdatedState(
        PlayerGestureSnapshot(
            gestures = gestures,
            brightness = brightness,
            volumePercent = volumePercent,
            positionMs = positionMs,
            durationMs = durationMs,
            isPlaying = isPlaying,
            holdSpeed = holdSpeed,
        ),
    )
    val latestTargets by rememberUpdatedState(targets)
    val touchSlop = LocalViewConfiguration.current.touchSlop
    var holdActive by remember { mutableStateOf(false) }
    // 「当前是否多指」：多指（捏合/双指平移）时单指手势一律不认，让给缩放层。
    // 只写不消费；值不变时 Compose 不通知，故每帧写不会引起重组风暴。
    var multiTouchActive by remember { mutableStateOf(false) }

    Box(
        modifier
            /**
             * 双指缩放与平移：**自建手势，不用 `Modifier.transformable`**。
             *
             * 为什么不能用 transformable（真机第 11/13 条报障的根因）：它的取消条件是
             * `event.changes.fastAny { it.isConsumed }`，而本层那枚单指拖动（竖滑亮度/音量、横滑进退）
             * 在越过 slop 之后会 consume —— 于是**单指只要先动过一拍，整个捏合当场被判 canceled**：
             * 表现为「双指缩放时灵时不灵、放大后单指平移纹丝不动」，而双击复位照常能用
             * （它与单指通道不冲突）。自建版本不读 `isConsumed`（`calculateZoom`/`calculatePan`
             * 只看坐标），谁消费由 `VideoZoomPolicy.shouldConsumeGesture` 说了算：
             * 两指在手或已放大才 consume，未放大的单指一律让给别人。
             *
             * 这与工作区 `CompareScreen` 的缩放层是**同一份判据**（那边真机验过），不另立第二套。
             */
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    var changed = false
                    do {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.count { it.pressed }
                        if (latest.gestures.pinchZoomEnabled &&
                            VideoZoomPolicy.shouldConsumeGesture(pressed, zoom.scale)
                        ) {
                            zoom.applyGesture(
                                zoomChange = event.calculateZoom(),
                                panChange = event.calculatePan(),
                                // 限位用**本层自己的** size（不再依赖宿主上报的尺寸副本）
                                boxWidth = size.width.toFloat(),
                                boxHeight = size.height.toFloat(),
                            )
                            if (zoom.scale > 1f) {
                                // 读数：捏合时显示当前倍数。它同时是这条链路的**现场证据** ——
                                // 「捏合时没有倍数读数」= 事件压根没到这一层，与「缩放到上限了」一眼可分。
                                latestTargets.onFlashDuringGesture(
                                    "缩放 ${(zoom.scale * 10).roundToInt() / 10f}x",
                                )
                                changed = true
                            }
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                    // 收尾必须归位提示的生命周期：捏合走的不是拖动通道，不会有人替它发 onGestureEnd，
                    // 漏了这一步倍数读数会永久挂在画面上（倍速胶囊踩过同一个坑）
                    if (changed) latestTargets.onGestureEnd()
                }
            }
            .pointerInput(Unit) {
                // 观察层：维护「是否多指」，并在多指时**抢在 Main 遍之前把位移消费掉**。
                //
                // 只写标志是不够的：`detectDragGestures` 一旦越过 slop 就已经在消费位移，
                // 而它的取消判据同样是「被别人的 consume 掉」。故这里必须真的 consume，
                // 单指拖动才会在第二根手指落下的那一拍立刻取消 —— 否则捏合期间画面还在跑亮/音量。
                awaitPointerEventScope {
                    while (true) {
                        // ⚠ 走 Initial 遍：Main 遍里本层的拖动回调可能先于观察者执行，
                        // 那样「多指」会晚一拍被识别 → 捏合的第一段位移被当成单指（真机报障第 13 条）
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val multi = event.changes.count { it.pressed } > 1
                        if (multi != multiTouchActive) multiTouchActive = multi
                        if (multi) {
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    }
                }
            }
            .pointerInput(Unit) {
                var verticalAxis: Boolean? = null
                var startPoint = Offset.Zero
                var accumulatedFraction = 0f
                var startBrightness = 0f
                var startVolume = 0
                var pendingSeekMs = 0L
                detectDragGestures(
                    onDragStart = { offset ->
                        startPoint = offset
                        verticalAxis = null
                        accumulatedFraction = 0f
                        pendingSeekMs = 0L
                        startBrightness = latest.brightness
                        startVolume = latest.volumePercent
                    },
                    onDragEnd = {
                        // 横滑的进退**抬手才提交**：拖动中每帧提交就是每帧一次真实 seek
                        if (pendingSeekMs != 0L) {
                            latestTargets.onSeekTo(
                                PlayerGesturePolicy.seekTargetMs(
                                    positionMs = latest.positionMs,
                                    action = if (pendingSeekMs < 0) {
                                        PlayerDoubleTapAction.SEEK_BACKWARD
                                    } else {
                                        PlayerDoubleTapAction.SEEK_FORWARD
                                    },
                                    // 把累计跳幅当作「一次自定义步长」：夹取与双击共用同一条判据
                                    stepMs = abs(pendingSeekMs),
                                    durationMs = latest.durationMs,
                                ),
                            )
                        }
                        latestTargets.onGestureEnd()
                    },
                    onDragCancel = { latestTargets.onGestureEnd() },
                ) { change, dragAmount ->
                    // 多指时一律不认单指手势（捏合/双指平移归缩放层）
                    if (multiTouchActive) return@detectDragGestures
                    // 缩放态同样不认：此时单指是**平移画面**（交给上面那枚自建缩放层），
                    // 在这里消费掉就会「放大后拖不动」（真机报障第 13 条）
                    if (zoom.isZoomed()) return@detectDragGestures
                    if (verticalAxis == null) {
                        val dx = abs(change.position.x - startPoint.x)
                        val dy = abs(change.position.y - startPoint.y)
                        // 位移太小还判不出方向：不锁、也不动作（touchSlop 由父层保证）
                        if (dx < touchSlop && dy < touchSlop) return@detectDragGestures
                        verticalAxis = dy > dx
                    }
                    change.consume()
                    if (verticalAxis == true) {
                        // 基准用**短边**：竖屏 16:9 画面用 height 会让灵敏度随布局变形
                        val basis = minOf(size.width, size.height).toFloat() *
                            PlayerGesturePolicy.VERTICAL_FULL_SWEEP
                        if (basis <= 0f) return@detectDragGestures
                        // 上滑增大：屏幕 y 向下为正，故取负
                        accumulatedFraction += -dragAmount.y / basis
                        when (PlayerGesturePolicy.verticalSide(startPoint.x, size.width.toFloat())) {
                            PlayerGestureSide.BRIGHTNESS -> if (latest.gestures.brightnessEnabled) {
                                val next = PlayerGesturePolicy.brightnessAfter(startBrightness, accumulatedFraction)
                                latestTargets.onBrightnessChange(next)
                                latestTargets.onFlashDuringGesture("亮度 ${(next * 100).roundToInt()}%")
                            }

                            PlayerGestureSide.VOLUME -> if (latest.gestures.volumeEnabled) {
                                val next = PlayerGesturePolicy.volumePercentAfter(startVolume, accumulatedFraction)
                                latestTargets.onVolumeChange(next)
                                latestTargets.onFlashDuringGesture("音量 $next%")
                            }
                        }
                    } else if (latest.gestures.seekEnabled && size.width > 0) {
                        pendingSeekMs += PlayerGesturePolicy.swipeSeekMs(dragAmount.x, size.width.toFloat())
                        val seconds = pendingSeekMs / 1000L
                        latestTargets.onFlashDuringGesture(if (seconds >= 0) "+${seconds}s" else "${seconds}s")
                    }
                }
            }
            // 只做一件事：实时维护「当前是否多指」，供长按与双击判定缩放态之上的优先级。
            // 不消费事件、不参与动作分派。
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { latestTargets.onTap() },                    onDoubleTap = { offset ->
                        val zoomed = zoom.isZoomed()
                        val action = PlayerGesturePolicy.doubleTapAction(
                            zone = GestureZonePolicy.zoneOf(offset.x, size.width.toFloat()),
                            zoomed = zoomed,
                            gestures = latest.gestures,
                        )
                        when (action) {
                            PlayerDoubleTapAction.RESET_ZOOM -> {
                                zoom.reset()
                                latestTargets.onFlashOnce("已复位")
                            }

                            PlayerDoubleTapAction.TOGGLE_PLAY -> latestTargets.onTogglePlay()

                            PlayerDoubleTapAction.SEEK_BACKWARD, PlayerDoubleTapAction.SEEK_FORWARD -> {
                                latestTargets.onSeekTo(
                                    PlayerGesturePolicy.seekTargetMs(
                                        positionMs = latest.positionMs,
                                        action = action,
                                        stepMs = latest.gestures.doubleTapSeekMs,
                                        durationMs = latest.durationMs,
                                    ),
                                )
                                PlayerGesturePolicy.doubleTapFlash(action, latest.gestures.doubleTapSeekMs)
                                    ?.let(latestTargets.onFlashOnce)
                            }

                            // 该分区开关关着：不动作（但事件已被 consume，不会掉给系统）
                            PlayerDoubleTapAction.NONE -> Unit
                        }
                    },
                    onLongPress = { _ ->
                        if (PlayerGesturePolicy.shouldEnterHold(latest.isPlaying, zoom.isZoomed())) {
                            holdActive = true
                            latestTargets.onHoldStart()
                            latestTargets.onFlashDuringGesture(PlayerGesturePolicy.holdFlash(latest.holdSpeed))
                        }
                    },
                )
            }
            .pointerInput(holdActive) {
                if (!holdActive) return@pointerInput
                // 长按收尾：`onLongPress` 触发后不会再有回调，必须另挂一个 pointerInput 等抬手。
                // try/finally 是最后一道兜底：连事件流都断了（协程被取消）也要把 hold-end 发出去，
                // 否则速度永久停在 holdSpeed、音频永久静音。
                var holdEndSent = false
                try {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            if (event.changes.all { !it.pressed }) break
                        }
                    }
                } finally {
                    if (!holdEndSent) {
                        holdEndSent = true
                        holdActive = false
                        latestTargets.onHoldEnd()
                    }
                }
            },
    )
}

/** 手势层一次读取的运行时快照（打成一包，避免 9 个 rememberUpdatedState 各自一份）。 */
private data class PlayerGestureSnapshot(
    val gestures: GestureSettings,
    val brightness: Float,
    val volumePercent: Int,
    val positionMs: Long,
    val durationMs: Long,
    val isPlaying: Boolean,
    val holdSpeed: Float,
)
