package com.paneplay.playback

/**
 * 逻辑位置回写循环的间隔（唯一判据）。
 *
 * 原先这段判断写在 `MainActivity.startPositionUpdates` 里，其中「设置页打开」一项读的是
 * `ui.theme.SettingsVisibility` 这个**全局可变单例**——由设置页内容槽组合时置真、`onDispose` 复位。
 * 于是「组合了设置页」这个动作会改掉另一个 module 的调度频率，而这条契约只写在注释里：
 * 首页为了预热设置页，必须只组一帧就撤（留着就会被降频，见 `HomeScreen` 的说明）。
 *
 * 现在判据只认调用方传进来的布尔量（都是 `MainActivity` 自己的 state），设置页不再写全局量。
 */
object PositionPollPolicy {
    /** 常态：50ms 一轮，tile 上的时间显示才有 0.05s 精度。 */
    const val ACTIVE_MS = 50L

    /** 降频：面板/设置页挡住大半屏幕、或转场补间进行中，250ms 精度够用且少一半以上重组。 */
    const val THROTTLED_MS = 250L

    fun intervalMs(controlDrawerOpen: Boolean, predictiveFlipOn: Boolean, settingsOpen: Boolean): Long =
        if (controlDrawerOpen || predictiveFlipOn || settingsOpen) THROTTLED_MS else ACTIVE_MS
}
