package com.guanlan.compare.feature.player

import com.guanlan.compare.playback.GestureSettings
import com.guanlan.compare.playback.GestureZone
import kotlin.math.roundToInt

/** 竖滑的作用对象：**左半屏亮度、右半屏音量**（用户口径「竖滑左亮度右音量」）。 */
enum class PlayerGestureSide { BRIGHTNESS, VOLUME }

/** 双击要做什么。 */
enum class PlayerDoubleTapAction {
    /** 缩放态下的双击：清缩放（全项目统一口径，2026-10-02 用户拍板）。 */
    RESET_ZOOM,
    TOGGLE_PLAY,
    SEEK_BACKWARD,
    SEEK_FORWARD,

    /** 该分区对应的开关关着：不动作，但**仍消费掉这发双击**（不能掉给系统）。 */
    NONE,
}

/**
 * 播放页手势的**纯逻辑**（门 `PlayerGesturePolicyTest` 直接判，不依赖设备与 Compose）。
 *
 * 为什么值得单独抽：手势是「看不清的 bug」高发区 —— 每一项都能编译、都能跑，
 * 错的是**边界与优先级**（左半还是右半、从起始值累加还是从当前值、缩放态与双击谁优先）。
 * 这些用源码门与端到端门都不好判，抽成纯函数后一条断言一个坑。
 *
 * 灵敏度口径与工作区**同源**（`GESTURE_VERTICAL_FULL_SWEEP = 0.8`）：
 * 同一个手势在两页有不同灵敏度会是「这一页滑一点就满、那一页滑不动」。
 */
object PlayerGesturePolicy {

    /** 竖滑满「短边 × 本系数」= 100% 变化量（与工作区同值）。 */
    const val VERTICAL_FULL_SWEEP = 0.8f

    /**
     * 亮度下限：**不给 0**。
     *
     * 退到 0 会让窗口全黑，用户找不到任何可点的东西把自己救回来（工作区同一条）。
     */
    const val MIN_BRIGHTNESS = 0.01f

    /** 横滑满屏宽对应的跳幅（与工作区同值，120 秒）。 */
    const val SWIPE_SEEK_FULL_WIDTH_MS = 120_000L

    /**
     * 竖滑作用在左半屏还是右半屏。
     *
     * 判据取**手势起点**，不能在拖动中按当前位置重判：手指从右半滑到左半时，
     * 「音量」会中途变成「亮度」（工作区同一条，注释里记着这个坑）。
     */
    fun verticalSide(startX: Float, width: Float): PlayerGestureSide =
        if (width > 0f && startX > width / 2f) PlayerGestureSide.VOLUME else PlayerGestureSide.BRIGHTNESS

    /**
     * 亮度：**从起始值 + 累计比例**算，不是「当前值 + 本帧增量」。
     *
     * 为什么：本帧增量通常是 0.001 量级，`coerceIn` 之前先经历一次「当前值 + 增量」的写法
     * 本身没问题，但工作区那边的实测坑是「从当前 Int 百分比 + 本帧位移重算」——
     * 正的小增量被取整吞掉，上滑就不动。这里统一用累计比例，天然没有那个问题。
     */
    fun brightnessAfter(startBrightness: Float, accumulatedFraction: Float): Float =
        (startBrightness + accumulatedFraction).coerceIn(MIN_BRIGHTNESS, 1f)

    /** 音量：从起始百分比 + 累计比例，取整并夹在 0~100。 */
    fun volumePercentAfter(startPercent: Int, accumulatedFraction: Float): Int =
        (startPercent + accumulatedFraction * 100f).roundToInt().coerceIn(0, 100)

    /** 横滑累计跳幅（毫秒）：位移占比 × 满屏跳幅。负值=后退。 */
    fun swipeSeekMs(dragAmountX: Float, widthPx: Float): Long =
        if (widthPx <= 0f) 0L else ((dragAmountX / widthPx) * SWIPE_SEEK_FULL_WIDTH_MS).toLong()

    /**
     * 双击做什么。
     *
     * **缩放态优先于一切**：放大看局部时按分区进退，会把用户刚放大的位置一把清掉再跳 10 秒
     * （`VideoZoomPolicy.isZoomed` 是全局唯一判据，工作区那套同源）。
     */
    fun doubleTapAction(
        zone: GestureZone,
        zoomed: Boolean,
        gestures: GestureSettings,
    ): PlayerDoubleTapAction = when {
        zoomed -> PlayerDoubleTapAction.RESET_ZOOM
        zone == GestureZone.LEFT && gestures.doubleTapSeekEnabled -> PlayerDoubleTapAction.SEEK_BACKWARD
        zone == GestureZone.RIGHT && gestures.doubleTapSeekEnabled -> PlayerDoubleTapAction.SEEK_FORWARD
        zone == GestureZone.CENTER && gestures.doubleTapPlayEnabled -> PlayerDoubleTapAction.TOGGLE_PLAY
        else -> PlayerDoubleTapAction.NONE
    }

    /**
     * 双击进退的目标位置：夹在 [0, duration]。
     *
     * 夹取必须在这里做：交给播放器自己夹的话，`position=0` 上再退 10 秒会得到负数，
     * 部分设备会给一个「从头播」的假成功，进度条与真实位置就对不上了。
     */
    fun seekTargetMs(
        positionMs: Long,
        action: PlayerDoubleTapAction,
        stepMs: Long,
        durationMs: Long,
    ): Long {
        val raw = when (action) {
            PlayerDoubleTapAction.SEEK_BACKWARD -> positionMs - stepMs
            PlayerDoubleTapAction.SEEK_FORWARD -> positionMs + stepMs
            else -> positionMs
        }
        val upper = durationMs.coerceAtLeast(0L)
        return raw.coerceIn(0L, upper)
    }

    /** 双击后的提示文案（工作区的 `◂◂ 10 秒` / `10 秒 ▸▸` 同款）。 */
    fun doubleTapFlash(action: PlayerDoubleTapAction, stepMs: Long): String? = when (action) {
        PlayerDoubleTapAction.SEEK_BACKWARD -> "◂◂ ${stepMs / 1000} 秒"
        PlayerDoubleTapAction.SEEK_FORWARD -> "${stepMs / 1000} 秒 ▸▸"
        else -> null
    }

    /**
     * 长按变速**只在播放态进入**。
     *
     * 暂停态进入等于「什么都没发生但界面显示倍速播放中」——工作区那条规则的原话：
     * 暂停态无效果，只会留一个假的「倍速播放中」徽章。
     */
    fun shouldEnterHold(isPlaying: Boolean, zoomed: Boolean): Boolean = isPlaying && !zoomed

    /** 长按期间的提示文案。 */
    fun holdFlash(speed: Float): String = "倍速播放中 ${SPEED_FORMAT.format(speed)}x"

    private val SPEED_FORMAT = java.text.DecimalFormat("0.##")
}
