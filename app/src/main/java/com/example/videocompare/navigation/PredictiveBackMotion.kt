package com.example.videocompare.navigation

import kotlin.math.min

/**
 * 返回预测动效参数单一真源。
 *
 * 数值全部取自 AOSP 系统跨 Activity 预测返回（Android 14/15）：
 * `frameworks/base/libs/WindowManager/Shell/src/com/android/wm/shell/back/`
 * - `CrossActivityBackAnimation.kt`：MAX_SCALE=0.9、displayBoundsMargin=8dp、
 *   enteringStartOffset=96dp、POST_COMMIT_DURATION=450ms、离场页 alpha 前 20% 清零（1−lp·5）、
 *   scrim 浅色 0.2/深色 0.8（手势期恒定，提交后随 linearProgress 淡出）
 * - `DefaultCrossActivityBackAnimation.kt`：离场页手势目标 = 居中缩到 0.9、右缘贴屏幕右缘 − 8dp
 *   （整段手势页不滑出屏幕，只露出 ~5% 边条，"底层露出的画面"由此天然变少）
 * - `BackGestureInterpolator`：跟手曲线 PathInterpolator(0.1, 0.1, 0, 1)
 * - 圆角 = 设备窗口圆角（ScreenDecorationsUtils.getWindowCornerRadius；应用侧经
 *   `WindowInsets.getRoundedCorner` 取真实值，取不到回退本常量）
 * - 阴影：AOSP 未给离场页加显式阴影（窗口自带的 elevation 不可复刻）——不用
 *
 * 两段式（手势段/提交段分离）：换页（composition 拆卸、PlayerView 释放）发生在
 * 提交段 alpha 已清零之后，拆卸过程不可见——落地闪帧的机理消除。
 *
 * 纯 Kotlin 计算，便于 JVM 单测锁死端点与单调性（不引入 Compose 依赖）。
 */
object PredictiveBackMotion {

    /** 离场页圆角回退值（dp）：真实值 = 设备窗口圆角（调用方经 WindowInsets 读取） */
    const val CORNER_RADIUS_DP = 32f

    /**
     * 手势段推进幅度：**整整一屏宽**（2026-09-15 用户定案）。
     *
     * 模型 = 「两层同向推进、速度相同、首尾相接」：
     * 顶层 `x = W·p`（p=1 时正好整屏出屏）、底层 `x = W·(p−1)`（p=1 时正好占满全屏）。
     * 跟手到底的那一刻，顶层刚好完全走掉、底层刚好完全出现——这是用户要的「刚好」。
     */
    const val SHIFT_SCREENS = 1f

    /** 提交段时长（ms）：AOSP POST_COMMIT_DURATION */
    const val FLING_DURATION_MS = 450L

    /**
     * 提交滑出前等工作区重新出帧的上限。表面重绑会让解码器 flush 并从关键帧重解，
     * 真机抽帧实测这段黑帧约 80~150ms；超上限照常滑出（宁可露一次黑，也不把手势卡死）。
     */
    const val SURFACE_WARM_TIMEOUT_MS = 250L

    /** 取消段时长（ms） */
    const val CANCEL_DURATION_MS = 240L

    /** 底层暗化（手势期恒定）：AOSP 浅色 0.2 / 深色 0.8；本应用取中间观感 */
    const val SCRIM_ALPHA = 0.35f

    private fun clamp(progress: Float): Float =
        progress.takeIf { !it.isNaN() }?.coerceIn(0f, 1f) ?: 0f

    /**
     * 跟手曲线：系统 `BackGestureInterpolator` = PathInterpolator(0.1, 0.1, 0, 1)。
     *
     * ⚠ 2026-09-15 用户要求「线性幅度增大一些」后，位移**不再**走这条曲线——
     * 它前段快后段缓，在 25% 屏宽这样的大位移下会读成「先猛冲再拖住」。
     * 2026-09-15 起**位移一律直接用 clamped progress**（线性），本函数已无调用点，
     * 保留是因为它的曲线求值仍是「手感对照」的参考实现。
     */
    fun slideFraction(progress: Float): Float = BackGestureCurve.transform(clamp(progress))

    /**
     * 离场页缩放：**恒 1.0**（2026-09-15 用户定案：返回动画不再缩放）。
     * 保留函数是因为四个离场页都调它——删掉会让「不缩放」变成各自删一行，
     * 下次想加回缩放就找不到收口处。
     */
    fun foregroundScale(progress: Float): Float = 1f

    /**
     * 离场页（顶层）向右推进的位移（px）= 屏宽 × 跟手进度。
     * 线性（直接用 clamped progress），🚫 不用 [slideFraction]——见其注释。
     */
    fun foregroundShiftPx(progress: Float, pageWidthPx: Float): Float =
        SHIFT_SCREENS * pageWidthPx * clamp(progress)

    /**
     * 提交段终点（px）= 整屏宽：离场页正好完全出屏，不再额外多飞。
     *
     * ⚠ 与 `foregroundShiftPx(1f, W)` 相等是**有意的**：提交段只是把 progress 补到 1，
     * 位移公式不变。原来这里额外加 96dp（AOSP 的 enteringStartOffset），
     * 会让「顶层刚走完、底层刚好补满」那一刻被破坏（顶层多飞出 96dp 才停）。
     */
    fun flingTargetPx(pageWidthPx: Float): Float = SHIFT_SCREENS * pageWidthPx

    /**
     * 提交段（松手后飞出）的插值曲线：与工作区离场用的同一条。
     *
     * 单一真源的意义：设置页/二级页/检查页/工作区**四个离场页**共用它，
     * 各写一份时会出现「设置页飞出比播放页利落/拖沓」这类对不上的观感。
     * 取值来自 Page 级实装的 `PathInterpolator(0.05f, 0.7f, 0.1f, 1f)`。
     */
    fun commitInterpolator(): android.view.animation.Interpolator =
        android.view.animation.PathInterpolator(0.05f, 0.7f, 0.1f, 1f)

    /** 取消段（手势取消滑回）的插值曲线，同源。 */
    fun cancelInterpolator(): android.view.animation.Interpolator =
        android.view.animation.PathInterpolator(0.2f, 0f, 0f, 1f)

    /** 底层暗化：手势期恒定 [SCRIM_ALPHA]，提交段随 fling 淡出（AOSP maxScrimAlpha·(1−lp)） */
    fun backgroundScrimAlpha(fling: Float): Float = SCRIM_ALPHA * (1f - clamp01(fling))

    /**
     * 圆角：AOSP 在手势一开始就设满设备圆角（不随进度渐长），静止时无圆角。
     *
     * [maxRadiusDp] 传设备真实窗口圆角（`WindowInsets.getRoundedCorner`，API 31+），
     * 取不到时回退 [CORNER_RADIUS_DP]。**设置页也必须走这一条**——它是「返回预测」
     * 的第二个离场页，圆角口径不一致时两个页面的观感会对不上。
     */
    fun foregroundCornerRadiusDp(progress: Float, maxRadiusDp: Float = CORNER_RADIUS_DP): Float =
        if (clamp(progress) > 0f) maxRadiusDp else 0f

    /**
     * 底层（被露出的那一页）的位移（px）= 屏宽 ×（进度 − 1）：从屏幕左侧滑入补位。
     *
     * p=0 → −W（完全在屏外左侧，被顶层完全遮住）；p=1 → 0（正好占满全屏）。
     * 与 [foregroundShiftPx] **速度相同、方向相同、首尾相接**——顶层右缘与底层右缘
     * 始终相差一个屏宽，所以两层之间永远没有空隙、也不会露白。
     */
    fun backgroundShiftPx(progress: Float, pageWidthPx: Float): Float =
        pageWidthPx * (clamp(progress) - 1f)

    private fun clamp01(v: Float): Float = v.takeIf { !it.isNaN() }?.coerceIn(0f, 1f) ?: 0f
}

/** 三次贝塞尔曲线求值（等价 android.view.animation.PathInterpolator 的二分实现） */
private object BackGestureCurve {
    private const val X1 = 0.1f
    private const val Y1 = 0.1f
    private const val X2 = 0f
    private const val Y2 = 1f

    fun transform(x: Float): Float {
        if (x <= 0f) return 0f
        if (x >= 1f) return 1f
        var low = 0f
        var high = 1f
        var t = x
        repeat(16) {
            t = (low + high) / 2f
            val sample = bezier(t, X1, X2)
            if (sample < x) low = t else high = t
        }
        return bezier(t, Y1, Y2)
    }

    private fun bezier(t: Float, a: Float, b: Float): Float {
        val u = 1f - t
        return 3f * u * u * t * a + 3f * u * t * t * b + t * t * t
    }
}

/**
 * 设备真实窗口圆角（dp）：AOSP 的离场页圆角取设备圆角，不是固定常量。
 * API 31+ 经 `WindowInsets.getRoundedCorner` 读取，取不到回退 [PredictiveBackMotion.CORNER_RADIUS_DP]。
 *
 * 抽成共享函数是因为「返回预测」现在有**三个**离场页（工作区、检查页、设置页/设置二级页）：
 * 各写一份时圆角口径会漂移，观感上就是「设置页飞出去比播放页方」。
 */
@androidx.compose.runtime.Composable
fun rememberDeviceCornerRadiusDp(): Float {
    val view = androidx.compose.ui.platform.LocalView.current
    val density = androidx.compose.ui.platform.LocalDensity.current
    return androidx.compose.runtime.remember(view) {
        if (android.os.Build.VERSION.SDK_INT >= 31) {
            view.rootWindowInsets
                ?.getRoundedCorner(android.view.RoundedCorner.POSITION_TOP_LEFT)
                ?.radius?.let { with(density) { it.toDp() } }?.value
                ?: PredictiveBackMotion.CORNER_RADIUS_DP
        } else {
            PredictiveBackMotion.CORNER_RADIUS_DP
        }
    }
}
