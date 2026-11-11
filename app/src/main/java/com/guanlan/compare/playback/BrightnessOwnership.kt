package com.guanlan.compare.playback

/**
 * 窗口亮度「跟随系统」的哨兵值（与 `WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE` 同值）。
 *
 * 写回窗口时用它表示「不要再管亮度」，而不是写 0 —— 0 是**全黑**，写进去屏幕就灭了。
 */
internal const val BrightnessFollowSystem = -1f

/**
 * 进入视频页时该用的亮度。
 *
 * 规则（用户 2026-11-07 定「进页接管、退页还原」）：
 * - 「记住亮度」开着且存档里有有效值时，沿用存档（否则这个开关毫无意义）；
 * - 其余情况沿用窗口当前值 —— 用户刚在别处调过亮度，不该被进页这一拍改掉。
 *
 * 存档为 0 或负数表示「没存过」：0 是合法的全黑，不能当有效存档，故判据取 `> 0f`。
 */
internal fun brightnessOnEnteringVideoPage(remember: Boolean, stored: Float, current: Float): Float =
    if (remember && stored > 0f) stored else current

/**
 * 离开视频页时要写回窗口的亮度。
 *
 * 一律还原成进入前的值（`BrightnessFollowSystem` 即「跟随系统」）。**不要**在这里改成
 * 「保持当前亮度」：窗口是 Activity 级的，保持就等于把这一支视频的亮度泄漏给首页、库、
 * 对比页——那正是用户 2026-11-07 报的缺陷。想跨页保持请走「记住亮度」这条显式开关。
 */
internal fun brightnessOnLeavingVideoPage(snapshot: Float): Float =
    if (snapshot > 0f) snapshot else BrightnessFollowSystem
