package com.guanlan.compare.navigation
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.MutableFloatState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp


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
     * 跟手段推进幅度上限（屏宽比例）：**1.0**。
     *
     * 2026-09-16 用户确认：「从右边直线滑到左边，能把整个顶层划出去，然后把整个底层
     * 显示出来」——即跟手全程 = 整屏宽。用户同时给了参照：「一次自然滑动大概能出现多少
     * 底层内容比例参考图案 2」= 18%（约 259/1440），那是**一次自然滑动**落点，不是上限。
     */
    const val GESTURE_SHIFT_SCREENS = 1f

    /**
     * 底层平移系数：**0.25**。
     *
     * 实测拟合（用用户给的图1/图2 两帧做两点拟合，再拿视频 12 个采样点交叉验证）：
     * 顶层位移 `p·W`、底层位移 `0.25·(p·W − W)`，拟合误差 0.5~1.2px（@1440 宽），
     * 视频交叉验证误差 2.7~3.7px（@540 宽）。
     *
     * 物理含义：两层**同向向右**，底层速度是顶层的 1/4 —— 这就是用户描述的
     * 「叠加显示、同步向右移动」。🚫 **不是反向**（反向是 2026-09-15 那版，方向错了）；
     * 也不是同速（同速是 2026-09-16 上午那版，用户说「方向还是不对」）。
     *
     * p=1 时底层位移归 0 → 顶层正好完全划出去、底层正好完全显示，与用户描述一致。
     */
    const val BACKGROUND_PARALLAX_FACTOR = 0.25f

    /**
     * 底层暗化最大值：**0.5**（纯黑遮罩）。
     *
     * 实测：图1 底层露出区亮度 / 图3 同内容亮度 = 0.552，图2 = 0.593；
     * 拟合 `alpha = 0.5·(1 − p)`（误差 0.002/0.007）：p=0.101→0.450（实测 0.448）、
     * p=0.180→0.410（实测 0.407）。RGB 三通道比值完全相同（0.552/0.553/0.552）
     * → 是**纯黑**遮罩，不是带色叠加。
     */
    const val BACKGROUND_SCRIM_MAX = com.guanlan.compare.ui.theme.Scrim.Modal

    /**
     * 提交段（松手后补完）时长（ms）：**450**（= AOSP `POST_COMMIT_DURATION`）。
     *
     * 2026-09-16 从 900 改回：900 那次是按用户录屏实测的**行程**量出来的，但当时顶层只走
     * 53.7%→100%；现在模型已改成顶层**从 0 走到整屏**（`foregroundShiftPx`），同样的时长
     * 等于速度减半，用户报「线性动画太久了」。
     *
     * 450 的依据：用户同一段录屏里**跟手**滑满一屏约 Δ2.2px/帧 @60fps ≈ 450ms ——
     * 松手补完与跟手同速，手感才连续。也与 AOSP 该常量一致。
     */
    const val FLING_DURATION_MS = 450L

    /**
     * 提交滑出前等工作区重新出帧的上限。表面重绑会让解码器 flush 并从关键帧重解，
     * 真机抽帧实测这段黑帧约 80~150ms；超上限照常滑出（宁可露一次黑，也不把手势卡死）。
     */
    const val SURFACE_WARM_TIMEOUT_MS = 250L

    /** 取消段时长（ms） */
    const val CANCEL_DURATION_MS = 240L

    /**
     * 点击进入子页/播放页的时长（ms）：**420**。
     *
     * ⚠ 2026-09-16 用户「进入播放页的动画太快了」：原取参考实现同文件淡入淡出的
     * `tween(340)`，实测偏快（340ms 里还要前段重地走完，肉眼只剩一瞬）。加长到 420ms，
     * 并配 [enterInterpolator] 的减速曲线（前快后慢），结束更稳。
     *
     * 参考实现 `LyraVoid/FolkPatch` 的 `NavTransitions.kt` 里，非底栏路由的进入用
     * `slideInHorizontally(initialOffsetX = { it })`，未指定 animationSpec → 走 Compose
     * 默认 spring（无固定时长）；同文件的淡入淡出分支显式用 `tween(340)`，取该值。
     */
    const val ENTER_DURATION_MS = 420L

    /** 一屏宽（[foregroundShiftPx] 在 p=1 时的系数，写在常量里避免魔数散落） */
    private const val SHIFT_ONE_SCREEN = 1f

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
     * 离场页（顶层）向右推进的位移（px）= 屏宽 × [GESTURE_SHIFT_SCREENS] × 跟手进度。
     * 线性（直接用 clamped progress），🚫 不用 [slideFraction]——见其注释。
     */
    fun foregroundShiftPx(progress: Float, pageWidthPx: Float): Float =
        GESTURE_SHIFT_SCREENS * pageWidthPx * clamp(progress)

    /**
     * 提交段终点（px）= 整屏宽 —— 与跟手到 p=1 的位移**相等**（跟手上限本就是整屏）。
     */
    fun flingTargetPx(pageWidthPx: Float): Float = SHIFT_ONE_SCREEN * pageWidthPx

    /**
     * 提交段（松手后飞出）的插值曲线：**线性**。
     *
     * ⚠ 2026-09-16 用户「松手时返回动画慢一点结束」定案。原来用
     * `PathInterpolator(0.05f, 0.7f, 0.1f, 1f)`（系统 Emphasized 系）——它极度前段重：
     * 真机日志实测 900ms 的行程里，**前 90ms 就走完 0.06→0.62**，剩下 800ms 只在
     * 0.62→1.00 之间爬。观感就是「一松手页面瞬间飞走、然后拖着不动」，
     * 用户读成「结束得太快」。改线性后位移均摊到整段，结束点才真的落到 900ms。
     * 与跟手段的线性口径一致（用户此前也要求过跟手线性，见 [slideFraction] 注释）。
     */
    fun commitInterpolator(): android.animation.TimeInterpolator = LinearTimeInterpolator

    /**
     * 线性插值器，**纯 Kotlin 实现**。
     *
     * ⚠ 不用 `android.view.animation.LinearInterpolator`：它的 `getInterpolation` 在
     * 普通 JVM 单测里是 not-mocked（抛 RuntimeException），门就只能退化成「判源码字符串」。
     * 自实现只是 `return input`，能让 `commitPhaseIsLinear` 真的量到数值。
     */
    private object LinearTimeInterpolator : android.animation.TimeInterpolator {
        override fun getInterpolation(input: Float): Float = input
    }

    /** 取消段（手势取消滑回）的插值曲线，同源。 */
    fun cancelInterpolator(): android.view.animation.Interpolator =
        android.view.animation.PathInterpolator(0.2f, 0f, 0f, 1f)

    /**
     * 点击进入的插值曲线（减速落入）。
     *
     * 参考实现 `LyraVoid/FolkPatch` 的 `NavTransitions.kt` 用 `slideInHorizontally` 的
     * **默认 spring** 做进入（阻尼无回弹、快速减速），这里取同形曲线。
     * 与 [cancelInterpolator] 形状相同但不是同一语义——分开命名，避免以后调一个动到另一个。
     */
    fun enterInterpolator(): android.view.animation.Interpolator =
        android.view.animation.PathInterpolator(0.2f, 0f, 0f, 1f)

    /**
     * 合成进度 = 跟手进度 + 提交段补完量。
     *
     * 手势中：fling=0 → 返回跟手进度；提交段：progress 停在释放点、fling 从 0 补到 1
     * → 返回 0→1 的连续值。暗化与底层位移都该吃**这个**值，而不是单独吃 fling
     * （吃 fling 会让暗化从释放点重新从 0 开始 → 到底时底层又变暗回去）。
     */
    fun mergedProgress(progress: Float, fling: Float): Float =
        clamp(progress) + clamp01(fling) * (1f - clamp(progress))

    /**
     * **打断交接**：新手势按下时，把上一发（跟手或提交）的视觉进度折算成新一段的起点。
     *
     * 打断语义取自 AOSP PredictiveBack：手指落到哪、页面就从哪继续，被打断的页面
     * **不回到 identity**。`progress` 是**手势位移比例**，而提交段已把位移推到整屏
     * （`fling` 补完量），所以起点必须取**合成进度**；只留 progress 会让已飞走的页面
     * 被新手指一按就拽回，成为可见跳变。
     */
    fun interruptStart(progress: Float, fling: Float): Float = mergedProgress(progress, fling)

    /**
     * 把新手势的原始 progress 映射到「从 [start] 续上的行程」。
     *
     * `start = 0`（静止态）时退化为恒等映射——这正是绝大多数情况，保证常规手势的手感不变。
     * `start > 0` 时新手指只需滑完剩下的 `1 − start` 行程即可到达终态。
     */
    fun applyGestureProgress(start: Float, rawProgress: Float): Float {
        val s = clamp(start)
        return s + (1f - s) * clamp(rawProgress)
    }

    /**
     * 底层暗化：`[BACKGROUND_SCRIM_MAX] × (1 − 合成进度)` —— 跟手越深越亮，到底（p=1）完全不暗。
     *
     * ⚠ 入参用 [mergedProgress] 的合成值（跟手进度 + fling 补完量），不是单独的 fling。
     * 用户描述：「暗色也是一个道理，也是从右往左逐渐地就亮了起来」——划到底（合成进度=1）
     * 时底层完全不暗。
     */
    fun backgroundScrimAlpha(progress: Float): Float =
        BACKGROUND_SCRIM_MAX * (1f - clamp(progress))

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
     * 底层（被露出的那一页）的位移（px）：**同向向右**，速度是顶层的 [BACKGROUND_PARALLAX_FACTOR]。
     *
     * `= 0.25 ×（顶层位移 − 屏宽）`。p=0 → −0.25W（在屏幕左侧外）；p=1 → 0（正好归位）。
     *
     * ⚠ 入参必须是**顶层当前的实际位移**（含 fling 补完量），不是裸 progress：
     * 传 progress 会让松手补完段脱节（顶层飞到 W、底层还按旧速度算）→ 末帧露白。
     */
    fun backgroundShiftPx(foregroundShiftPx: Float, pageWidthPx: Float): Float =
        BACKGROUND_PARALLAX_FACTOR * (foregroundShiftPx - pageWidthPx)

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

/**
 * 页面级预测返回的**统一离场变换**：水平位移 + 缩到 0.9 + 设备真实圆角裁剪。
 *
 * 三处整页（设置页根层、设置页二级页、设置页里的「显示范围 / 管理文件夹」、「全部会话」页）
 * 必须用同一份 —— 曾出现「一处淡出、一处位移」两种观感，用户直接指出
 * 「返回效果和设置页的不一样」。
 *
 * 入参用 [MutableFloatState] 而不是 Float：`graphicsLayer` 的 block 在绘制阶段读值，
 * 传 Float 会让 Modifier 地址随每帧变化（每帧重装 layer）。
 */
fun Modifier.predictivePageBack(
    progress: MutableFloatState,
    fling: MutableFloatState,
    deviceCornerDp: Float,
): Modifier = graphicsLayer {
    val p = PredictiveBackMotion.mergedProgress(progress.floatValue, fling.floatValue)
    if (p > 0f) {
        val shift = PredictiveBackMotion.foregroundShiftPx(p, size.width)
        val f = fling.floatValue
        translationX = shift + f * (PredictiveBackMotion.flingTargetPx(size.width) - shift)
        scaleX = PredictiveBackMotion.foregroundScale(p)
        scaleY = PredictiveBackMotion.foregroundScale(p)
        shape = RoundedCornerShape(
            PredictiveBackMotion.foregroundCornerRadiusDp(p, deviceCornerDp).dp,
        )
        clip = true
    }
}

private val Float.dp: Dp get() = Dp(this)

/**
 * 预测返回的补间：提交跑 [FLING_DURATION_MS]、取消跑 [CANCEL_DURATION_MS]，曲线与其它页同一真源。
 *
 * 收进这里是为了让「设置页根层 / 全部会话页 / 显示范围页」三处**只有一份实现** ——
 * 各写一份时曲线或时长很容易漂移（历史上就出现过两处曲线不同导致观感不一致）。
 */
fun animatePredictiveBack(
    progress: MutableFloatState,
    fling: MutableFloatState,
    target: Float,
    /** 进场补间：走 [PredictiveBackMotion.ENTER_DURATION_MS] + `enterInterpolator()`（与设置页二级页进场同源）。 */
    entering: Boolean = false,
    onDone: () -> Unit = {},
) {
    val from = progress.floatValue
    val duration = when {
        entering -> PredictiveBackMotion.ENTER_DURATION_MS
        target >= 1f -> PredictiveBackMotion.FLING_DURATION_MS
        else -> PredictiveBackMotion.CANCEL_DURATION_MS
    }
    val anim = android.animation.ValueAnimator.ofFloat(from, target).apply {
        this.duration = duration
        interpolator = when {
            entering -> PredictiveBackMotion.enterInterpolator()
            target >= 1f -> PredictiveBackMotion.commitInterpolator()
            else -> PredictiveBackMotion.cancelInterpolator()
        }
        addUpdateListener {
            progress.floatValue = it.animatedValue as Float
            fling.floatValue = if (target >= 1f) it.animatedFraction else 0f
        }
        addListener(object : android.animation.AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: android.animation.Animator) {
                fling.floatValue = 0f
                progress.floatValue = target
                onDone()
            }
        })
    }
    anim.start()
}
