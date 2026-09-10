package com.example.videocompare.navigation

/**
 * 返回预测动效参数单一真源 —— **纯位移翻页模型**。
 *
 * 为什么不用 AOSP 跨 Activity 返回的「缩到 0.9 + 淡出」：本应用工作区可能是
 * SurfaceView（HDR/DV 路；真机日志实锤 `pv:video-N factory surfaceClass=SurfaceView`×4），
 * 而 SurfaceView 内容由 SurfaceFlinger 独立合成：**祖先的 alpha 与裁剪都不作用于它**，
 * 只有位置/尺寸随视图矩阵变化。于是淡出藏不住画面、圆角裁不到视频，落地拆表面就是闪帧。
 * 对 TextureView 与 SurfaceView 同时成立的变换只有位移 → 离场页整页滑出屏幕（翻页）。
 *
 * 仍取自 AOSP 的部分（`wm/shell/back/`）：跟手曲线 `BackGestureInterpolator`
 * = PathInterpolator(0.1, 0.1, 0, 1)、提交段时长 POST_COMMIT_DURATION=450ms、
 * 取消段 240ms。换页（composition 拆卸、PlayerView 释放）发生在离场页**完全出屏之后**，
 * 拆卸过程不可见。
 *
 * 纯 Kotlin 计算，便于 JVM 单测锁死端点与单调性（不引入 Compose 依赖）。
 */
object PredictiveBackMotion {

    /** 出屏余量（dp）：整页滑出屏幕外，SurfaceView 表面随视图一起离场后再换页 */
    const val OFFSCREEN_MARGIN_DP = 24f

    /** 提交段时长（ms）：AOSP POST_COMMIT_DURATION */
    const val FLING_DURATION_MS = 450L

    /** 取消段时长（ms） */
    const val CANCEL_DURATION_MS = 240L

    /** 底层暗化（手势期恒定，提交段淡出）：AOSP 浅色 0.2 / 深色 0.8，本应用取中间观感 */
    const val SCRIM_ALPHA = 0.35f

    /** 底层视差幅度（页宽比例，负值=向左让位） */
    const val PARALLAX_FRACTION = -0.03f

    private fun clamp(progress: Float): Float =
        progress.takeIf { !it.isNaN() }?.coerceIn(0f, 1f) ?: 0f

    /**
     * 跟手曲线：系统 `BackGestureInterpolator` = PathInterpolator(0.1, 0.1, 0, 1)。
     * 前段快后段缓，手指一动页面就跟走。
     */
    fun slideFraction(progress: Float): Float = BackGestureCurve.transform(clamp(progress))

    /**
     * 离场页位移（px）：0 → 页宽 + 24dp（完全出屏）。
     * 手势段跟手滑到 [progress] 处，提交段由调用方把 progress 补到 1 → 整页滑走。
     */
    fun closingShiftPx(progress: Float, pageWidthPx: Float, densityPxPerDp: Float): Float =
        slideFraction(progress) * (pageWidthPx + OFFSCREEN_MARGIN_DP * densityPxPerDp)

    /** 底层视差（页宽比例）：手势开始即 −3%，随滑动滑回 0（提交段补到 1 时自然归位，不突跳） */
    fun backgroundParallaxFraction(progress: Float): Float =
        PARALLAX_FRACTION * (1f - slideFraction(progress))

    /** 底层暗化：手势期恒定 [SCRIM_ALPHA]，提交段随 fling 淡出（AOSP maxScrimAlpha·(1−lp)） */
    fun backgroundScrimAlpha(fling: Float): Float = SCRIM_ALPHA * (1f - clamp(fling))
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
