package com.guanlan.compare.playback

import android.content.Context

/**
 * 视频表面手势开关（参考主流播放器的手势清单，设置页可收纳分组里逐项开关）。
 *
 * 单位语义：时长类用毫秒，与项目其余地方一致（内部存 ms、界面显示秒）。
 */
data class GestureSettings(
    /** 竖滑调音量（右半屏 → 该路音量） */
    val volumeEnabled: Boolean = true,
    /** 竖滑调亮度（左半屏 → 屏幕亮度）。默认**关**（用户拍板：亮度是全局显示设置，
     *  误触代价比音量高，要用的自己开）。 */
    val brightnessEnabled: Boolean = false,
    /** 亮度跨会话保持（默认关：亮度是运行时工具，不写偏好） */
    val rememberBrightness: Boolean = false,
    /** 横滑控制进度 */
    val seekEnabled: Boolean = true,
    /** 双指缩放 */
    val pinchZoomEnabled: Boolean = true,
    /**
     * 双击复位捏合缩放（回 1.0x 并居中）。默认**关**：工作区里双击已被进退/播放暂停占用；
     * 只有把两者都关掉、双击空闲的页面才打开它（见 `InspectionPage` 的 `InspectionGestureSettings`）。
     * 不复用 `doubleTapSeekEnabled` 反推，避免「关了进退就顺带获得复位」这种看不见的耦合。
     */
    val doubleTapZoomResetEnabled: Boolean = false,
    /** 双击左/右侧快退/快进 */
    val doubleTapSeekEnabled: Boolean = true,
    /** 双击跳幅（秒） */
    val doubleTapSeekMs: Long = 10_000L,
    /** 双击中央播放/暂停 */
    val doubleTapPlayEnabled: Boolean = true,
) {
    companion object {
        const val PREF_KEY_VOLUME = "gesture_volume"
        const val PREF_KEY_BRIGHTNESS = "gesture_brightness"
        const val PREF_KEY_REMEMBER_BRIGHTNESS = "gesture_remember_brightness"
        const val PREF_KEY_SEEK = "gesture_seek"
        const val PREF_KEY_PINCH = "gesture_pinch"
        const val PREF_KEY_DOUBLE_SEEK = "gesture_double_seek"
        const val PREF_KEY_DOUBLE_SEEK_MS = "gesture_double_seek_ms"
        const val PREF_KEY_DOUBLE_PLAY = "gesture_double_play"

        /**
         * 双击跳幅档位（秒）：NewPipe `seek_duration_default_value` 同款
         * （5/10/15/20/25/30，默认 10）。VLC 默认 10、mpv 10、CloudStream 10 亦同。
         */
        val doubleTapSeekOptionsSec = listOf(5, 10, 15, 20, 25, 30)

        /**
         * 读偏好。调用方传 Activity 自己的 `getPreferences(MODE_PRIVATE)` 实例——
         * 项目其余偏好（解码方式/主题/长按速度）都走这一个库，新增一份文件会分叉。
         */
        fun load(
            get: (String, Boolean) -> Boolean,
            getLong: (String, Long) -> Long,
            defaults: GestureSettings = GestureSettings(),
        ): GestureSettings = GestureSettings(
            volumeEnabled = get(PREF_KEY_VOLUME, defaults.volumeEnabled),
            brightnessEnabled = get(PREF_KEY_BRIGHTNESS, defaults.brightnessEnabled),
            rememberBrightness = get(PREF_KEY_REMEMBER_BRIGHTNESS, defaults.rememberBrightness),
            seekEnabled = get(PREF_KEY_SEEK, defaults.seekEnabled),
            pinchZoomEnabled = get(PREF_KEY_PINCH, defaults.pinchZoomEnabled),
            doubleTapSeekEnabled = get(PREF_KEY_DOUBLE_SEEK, defaults.doubleTapSeekEnabled),
            doubleTapSeekMs = getLong(PREF_KEY_DOUBLE_SEEK_MS, defaults.doubleTapSeekMs),
            doubleTapPlayEnabled = get(PREF_KEY_DOUBLE_PLAY, defaults.doubleTapPlayEnabled),
        )
    }
}

/** 双击落点分区。 */
enum class GestureZone { LEFT, CENTER, RIGHT }

/**
 * 双击分区判定（纯逻辑，可单测）：左 1/3 快退、中 1/3 播放暂停、右 1/3 快进。
 *
 * 三分而非二分，是因为参考清单里「双击左右边缘进退」与「双击中央播放/暂停」是两条独立开关，
 * 必须能分别命中。边界用 `width/3` 均分。
 */
object GestureZonePolicy {
    fun zoneOf(x: Float, width: Float): GestureZone {
        if (width <= 0f) return GestureZone.CENTER
        val third = width / 3f
        return when {
            x < third -> GestureZone.LEFT
            x < third * 2f -> GestureZone.CENTER
            else -> GestureZone.RIGHT
        }
    }
}
