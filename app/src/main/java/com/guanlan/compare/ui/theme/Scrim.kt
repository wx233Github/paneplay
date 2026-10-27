package com.guanlan.compare.ui.theme

/**
 * 模态遮罩（黑罩）的强度真源。
 *
 * 为什么要有这个常量：同一件事原来散在两处、取值还不同 ——
 * - 预测返回的底层压暗：`PredictiveBackMotion.BACKGROUND_SCRIM_MAX = 0.5`；
 * - 显示方式 / 视频信息面板：`Dialog` 没设 dim，吃系统默认 `android:backgroundDimAmount = 0.6`
 *   （真机截图实测：面板底色 244、面板外背景 100 → 反推 0.59）。
 *
 * [Modal] 取 **0.32**，与 Material 3 的 scrim 口径一致（`ModalBottomSheet` 的 scrim = 32% 黑），
 * 也是这两个场景都能用的同一档：返回手势拖到底时按公式淡到 0，面板则是整段停留。
 */
object Scrim {
    /** 模态遮罩强度（0..1）：预测返回的层间压暗与面板遮罩共用。 */
    const val Modal: Float = 0.32f
}
