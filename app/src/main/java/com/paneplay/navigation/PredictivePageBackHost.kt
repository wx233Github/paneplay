package com.paneplay.navigation

import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import com.paneplay.ui.gesture.blockPointerFallThrough
import java.util.concurrent.CancellationException

/**
 * [PredictivePageBackHost] 的进度与句柄。
 *
 * 句柄**不由调用方直接改进度**：手势、提交、取消、进场全部由宿主内部驱动，
 * 调用方只需要 [animateOut]（顶栏 ← 按钮）。
 */
class PredictivePageBackHostState internal constructor() {
    /** 离场进度：0 = 就位，1 = 完全在右缘之外。 */
    internal val progress = mutableFloatStateOf(1f)

    /**
     * 供**同进度的兄弟层**（底栏）读取：0 = 页面就位（挡住了底栏该在的位置），1 = 页面已完全离场。
     *
     * 只在 `graphicsLayer` / `drawWithContent` 这类**绘制期**读，不要在组合期读（理由见类注释：
     * 组合期读会让底页每帧重组）。写成函数而不是公开属性，是为了让「这是给绘制层用的」一眼可见。
     */
    internal fun progressForSibling(): Float = progress.floatValue

    /** 提交段补完量：只服务底页压暗的收尾（与 [PredictiveBackMotion.mergedProgress] 同语义）。 */
    internal val fling = mutableFloatStateOf(0f)

    /** 是否处于「进场」段（进场不补位、不压暗，改由底页淡出）。 */
    internal var entering by mutableStateOf(false)

    /**
     * 前景是否仍在画（含退场补间期间）。
     *
     * 为什么不能直接用 [active]：外部把可见性置空时（切底栏项、关设置连带收范围页），
     * 数据已经没了、`active` 立刻假 → 直接不画就是**硬切**。这里多留一段把进度补到 1，
     * 退场就与手势提交完全同一条动效。
     */
    internal var shown by mutableStateOf(false)

    /** 是否在播「外部置空」的页面过渡（1/14 滑出 + 淡），与预测返回的离场区分。 */
    internal var exiting by mutableStateOf(false)

    /** 补间代际号：新手势/新补间把它 +1，旧动画的 onEnd 据此作废。 */
    internal var generation = 0

    /** 提交补间进行中：吞掉新手势（连按两次返回 = 退两层，不是取消上一层）。 */
    internal var commitAnimating = false

    internal var animator: android.animation.ValueAnimator? = null

    /** 顶栏 ←：播完与手势提交同一条滑出补间再关页。 */
    internal var closeRequested by mutableStateOf(false)

    fun animateOut() {
        closeRequested = true
    }
}

@Composable
fun rememberPredictivePageBackHostState(): PredictivePageBackHostState =
    remember { PredictivePageBackHostState() }

/**
 * 预测返回的**唯一宿主**：底页、压暗、前景三层收在同一个 Box 里，由同一个进度对象驱动。
 *
 * ## 为什么必须是一个容器
 * 2026-10-28 真机三连：①「全部会话」返回时页面飞走、底页是空底且没有压暗；②「显示范围/管理文件夹」
 * 返回时底页有压暗但**不动**，且顶页只到「底栏上方」就结束（不是整张顶层页）；③玻璃底栏透出的是
 * 底下 tab 的内容而不是当前页。三条都是同一个结构病：**底页与前景分属不同宿主**——
 * 底页被 `.padding(insets)` 收窄、被父级裁剪，前景却在窗口根层；压暗又由另一个全局对象
 * （`OverlayBackBackdrop` 的 depth/层号）驱动，页面自身进度与它脱钩。
 *
 * 本容器把三件事绑成一件：
 * - 底页 `backdrop`：原地补位（`backgroundShiftPx`，只在手势/提交段生效）+ 进场时淡出；
 * - 压暗：`backgroundScrimAlpha(mergedProgress)`，画在底页之上、前景之下；
 * - 前景 `content`：统一离场变换（位移 + 设备圆角裁剪，不缩放）。
 *
 * 进度只在 `graphicsLayer` 的绘制期读，**不在组合期读**——否则每帧重组整个底页
 * （首页 tab 内容里有 PlayerView 的兄弟树，代价极高；`CompareScreen` 的 flip 也守这条）。
 *
 * ## 生命周期
 * [active] 为假时只画底页（前景不画、补位与压暗归零），所以宿主可以**常驻组合**：
 * 底页（首页/设置页）不会因为覆盖页开关而重建，列表滚动位置与播放器表面都不动。
 * [active] 从假到真播进场；从真到假分两种收法：手势/← 已把进度推到 1 的直接收；
 * 被外部置空（切底栏项、关设置连带收范围页）的播一段**页面过渡**（滑 1/14 屏宽 + 淡，
 * 与底栏切页同族），不播预测返回那套（那套要有底页补位与压暗，而这里底页也在同时离开）。
 *
 * ## 调用方要做的
 * 页里**不许再自己注册** `BackHandler`/`PredictiveBackHandler`，也不许再套 `predictivePageBack`；
 * 顶栏 ← 用 [content] 给的 `closeAnimated`，不要直接置 null（否则丢掉滑出）。
 */
@Composable
fun PredictivePageBackHost(
    /** 前景页是否在场（由宿主持有）。 */
    active: Boolean,
    /** 「返回预测」开关：关掉时退回普通返回（两条必须互斥，否则一次返回被处理两次）。 */
    predictiveEnabled: Boolean,
    /** 手势/← 落地后的关闭动作：调用方把自己的可见性置空。 */
    onDismiss: () -> Unit,
    /** 底页（必须与前景在同一容器里，且**只组合这一次**）。 */
    backdrop: @Composable () -> Unit,
    /** 前景页；入参是「播完滑出再关」的关闭动作。 */
    content: @Composable (closeAnimated: () -> Unit) -> Unit,
    /**
     * 是否由本宿主播进场（progress 1→0）。
     *
     * `false` = 调用方自带进场（内容自己播淡入/位移），宿主只负责返回手势与两层；
     * 出图/像素门也用它把进度直接摆到中段，不受进场动画干扰。
     */
    animateEntry: Boolean = true,
    /** 诊断日志里的层名（真机上用它对齐 begin/commit/end 三行读数）。 */
    name: String,
    state: PredictivePageBackHostState = rememberPredictivePageBackHostState(),
) {
    val currentDismiss by rememberUpdatedState(onDismiss)
    val stillActive by rememberUpdatedState(active)
    val deviceCornerDp = rememberDeviceCornerRadiusDp()

    // 激活代次：每次「本页成为页面」+1，用它把下面两个返回处理器重建成一组新的（见文件末尾说明）。
    var activationEpoch by remember { mutableIntStateOf(0) }

    // active 变化：进场 / 复位。复位到 1（屏外）而不是 0——下一次进场必须从屏外滑入，
    // 且复位发生在前景已出屏之后，不会闪回。
    LaunchedEffect(active) {
        if (active) {
            // 成为页面的这一刻重新登记返回处理器（登记即登顶）
            activationEpoch++
            state.shown = true
            state.exiting = false
            state.fling.floatValue = 0f
            if (animateEntry) {
                state.progress.floatValue = 1f
                state.entering = true
                settle(state, target = 0f, entering = true) { state.entering = false }
            } else {
                state.progress.floatValue = 0f
                state.entering = false
            }
        } else if (state.shown) {
            // 退场两条路：手势提交/← 已把进度推到 1 → 直接收（前景早已出屏）；
            // 被外部置空（切底栏项 / 关设置连带收范围页）→ 播页面过渡再收。
            state.entering = false
            if (state.progress.floatValue >= 1f) {
                state.shown = false
                state.fling.floatValue = 0f
            } else {
                // 退场只有一条路：页面过渡（滑 1/14 屏宽 + 淡），底页也在同一拍离开，
                // 补位/压暗没有意义（2026-11-15 起「整屏横移」那套已随设置并入内容区目的地一起撤除）。
                state.exiting = true
                settle(state, target = 1f, durationMs = PredictiveBackMotion.PAGE_TRANSITION_MS) {
                    state.exiting = false
                    state.shown = false
                    state.fling.floatValue = 0f
                    state.progress.floatValue = 1f
                }
            }
        }
    }

    // ← 按钮：走提交同一条补间
    LaunchedEffect(state.closeRequested) {
        if (!state.closeRequested) return@LaunchedEffect
        state.closeRequested = false
        if (!stillActive) return@LaunchedEffect
        settle(state, target = 1f) { if (stillActive) currentDismiss() }
    }

    Box(Modifier.fillMaxSize()) {
        // ── 底页：补位 + 进场淡出 ────────────────────────────────────────────────
        Box(
            Modifier.fillMaxSize().graphicsLayer {
                val p = PredictiveBackMotion.mergedProgress(
                    state.progress.floatValue,
                    state.fling.floatValue,
                )
                if (state.shown && !state.entering && !state.exiting && p > 0f) {
                    // 压层级页：底页只补位一小段（前景整屏滑，底页跟着退一点，读成纵深）
                    val fg = PredictiveBackMotion.foregroundShiftPx(p, size.width)
                    translationX = PredictiveBackMotion.backgroundShiftPx(fg, size.width)
                    alpha = 1f
                } else {
                    translationX = 0f
                    // 进场段底页淡出（参考实现「新页滑入、旧页 fadeOut」）；手势段保持 1，压暗交给 scrim。
                    alpha = if (state.shown && state.entering) p else 1f
                }
            },
        ) { backdrop() }

        // ── 压暗：只在手势/提交段（进场段不压，否则与底页淡出双重变暗）────────────
        if (state.shown && !state.entering && !state.exiting) {
            Box(
                Modifier.fillMaxSize().graphicsLayer {
                    val p = PredictiveBackMotion.mergedProgress(
                        state.progress.floatValue,
                        state.fling.floatValue,
                    )
                    alpha = PredictiveBackMotion.backgroundScrimAlpha(p)
                }.background(Color.Black),
            )
        }

        // ── 前景：统一离场变换 ────────────────────────────────────────────────────
        // 只在 shown 时**组合**：前景页里有 LazyColumn（列表滚动位置）与整页 Surface，
        // 常驻组合等于每次进首页都白建一遍；退场补间期间 shown 仍为真，所以退场画得出来。
        if (state.shown) {
            Box(
                // `blockPointerFallThrough()` 放在这里（而不是各页自己挂）：整窗页里没有可点子节点的
                // 地方（标题行右侧、列表下方空白）点下去会穿给同一父容器里下层的 tab 内容
                // —— 在设置页空白处一点就打开了下面的视频（两层同时在场的老坑，
                // 见 ui/gesture/PointerFallThrough.kt 的注释）。收口在宿主一次覆盖四个页面。
                Modifier
                    .fillMaxSize()
                    .blockPointerFallThrough()
                    .graphicsLayer {
                        val p = PredictiveBackMotion.mergedProgress(
                            state.progress.floatValue,
                            state.fling.floatValue,
                        )
                        if (state.exiting) {
                            // 页面过渡（外部置空）：滑 1/14 屏宽 + 淡，与底栏切页同族
                            translationX = p * size.width / 14f
                            alpha = 1f - p
                        } else if (state.entering) {
                            // 进场一律整屏滑（没有"轻过渡"这种第二形态：那套 1/14 加淡读成「几乎没动」）
                            translationX = p * size.width
                            alpha = 1f
                        } else if (p > 0f) {
                            val shift = PredictiveBackMotion.foregroundShiftPx(p, size.width)
                            translationX = shift + state.fling.floatValue *
                                (PredictiveBackMotion.flingTargetPx(size.width) - shift)
                            shape = RoundedCornerShape(
                                PredictiveBackMotion.foregroundCornerRadiusDp(p, deviceCornerDp).dp,
                            )
                            clip = true
                            alpha = 1f
                        } else {
                            translationX = 0f
                            alpha = 1f
                        }
                    },
            ) {
                // 整窗页必须**吃掉子节点没消费的指针**：页面里没有可点子节点的地方（标题行右侧、
                // 列表下方空白）点下去会穿给同一父容器里下层的 tab 内容 —— 在设置页空白处一点就
                // 打开了下面的视频（两层同时在场的老坑，见 blockPointerFallThrough 的注释）。
                // 收口放在宿主里：四个页面级目的地一次覆盖， 不必各页自己再挂一遍。
                content { state.animateOut() }
            }
        }
    }

    // 返回处理器必须写在层栈**之后**，并且随激活代次重建一组（两条都由 `BackPriorityTest` 的两枚门钉住）。
    //
    // 优先级机制（activity-compose 1.10.0 字节码核实）：两个 helper 都在
    // `DisposableEffect(dispatcher, lifecycleOwner)` 里 `addCallback`，**只注册一次**；
    // `enabled` 变化只翻 `isEnabled`、不重排队列 —— 而 dispatcher 的优先级就是注册先后（后注册的优先）。
    // 所以决定优先级的是「这个宿主是哪一刻第一次组合的」，**不是**它在层栈里的位置：
    // 设置页整页在 `AnimatedVisibility(visible = settingsOpen)` 里、打开设置时才组合，
    // 它内部二级页宿主注册得比常驻的显示范围页更晚 → 永久压在最上面，
    // 第一次滑返回落在被整页盖住的媒体库二级页上（原地播完离场 = 真机「没反应」），第二次才轮到范围页。
    //
    // 故用 `key(activationEpoch)` 在「成为页面」的那一刻把这一组处理器**重建**（remove + add = 登顶）。
    // 只在 active 变真时 +1：active 变假时不重建，守住「常驻组合、只翻 enabled」纪律
    // （条件组合会在手势协程没跑完时 removeCallback，见 `MainActivity.kt` 里 7edecb2 的注释）。
    key(activationEpoch) {
        // 仍然**注册但不启用**（`active` 为假时置灰），不要写成条件组合：
        // 条件组合会在手势协程没跑完时 removeCallback，平台侧接管状态悬空（Activity 层踩过，7edecb2）。
        PredictiveBackHandler(enabled = active && predictiveEnabled) { events ->
            if (state.commitAnimating) {
                // 连按两次返回的意图是退两层，不是取消上一层
                events.collect { }
                return@PredictiveBackHandler
            }
            // 进场途中被返回手势打断：先切回离场口径（否则前景还按进场公式画）
            state.entering = false
            // 打断语义：从页面**当前实际位移**续上，不回到 identity
            val from0 = PredictiveBackMotion.interruptStart(
                state.progress.floatValue,
                state.fling.floatValue,
            )
            state.fling.floatValue = 0f
            state.progress.floatValue = from0
            com.paneplay.diagnostics.RuntimeLog.log("back:$name begin")
            try {
                events.collect {
                    state.progress.floatValue = PredictiveBackMotion.applyGestureProgress(from0, it.progress)
                }
                settle(state, target = 1f) {
                    com.paneplay.diagnostics.RuntimeLog.log("back:$name commit")
                    if (stillActive) currentDismiss()
                }
            } catch (e: CancellationException) {
                settle(state, target = 0f) {}
            }
        }
        // 非预测返回这条路也要留一行读数：真机上「返回打给了谁」只能靠它
        // （日志开关在设置 → 诊断；预测返回那条路另有 begin/commit 两行）。
        BackHandler(enabled = active && !predictiveEnabled) {
            com.paneplay.diagnostics.RuntimeLog.log("back:$name plain")
            // 普通返回 = 无动画（系统返回没给手势预览，用户预期的就是“直接回去”）。
            // 必须先把进度摆到出屏位再关：否则 `active` 变假时进度还在 0，会走「被外部置空」
            // 那条页面过渡（滑 1/14 + 淡出 300ms）——而那期间调用方已经把前景换成了**下一层**的内容，
            // 看到的先是「设置首页闪一下再滑走」。关闭预测返回手势时才复现。
            state.entering = false
            state.progress.floatValue = 1f
            state.fling.floatValue = 0f
            currentDismiss()
        }
    }
}

/**
 * 宿主内部的补间：提交 [PredictiveBackMotion.FLING_DURATION_MS] / 取消 [PredictiveBackMotion.CANCEL_DURATION_MS]
 * / 进场 [PredictiveBackMotion.ENTER_DURATION_MS]，曲线与页面级同一真源。
 *
 * 三条纪律（都踩过）：
 * - 代际号：新补间 +1，旧动画的 `onAnimationEnd` 据它作废；Android 在 cancel 后仍会调 onEnd。
 * - `commitAnimating` 的清零必须排在代际检查**之前**（否则代际不符时永久为真，新手势全被吞）。
 * - 取消/被接管时把 fling 归零（不然 scrim 的 alpha 停在半路，屏幕上留一层黑罩）。
 */
private fun settle(
    state: PredictivePageBackHostState,
    target: Float,
    entering: Boolean = false,
    /** 页面过渡用它压短（与底栏切页同族），预测返回不传、走默认的提交/取消时长。 */
    durationMs: Long? = null,
    /** 显式指定曲线（底栏目的地的整屏滑出复用进场曲线）；null 时按下面的分支取。 */
    interpolator: android.animation.TimeInterpolator? = null,
    onDone: () -> Unit,
) {
    val from = state.progress.floatValue
    state.generation++
    val generation = state.generation
    state.animator?.cancel()
    val duration = durationMs ?: when {
        entering -> PredictiveBackMotion.ENTER_DURATION_MS
        target >= 1f -> PredictiveBackMotion.FLING_DURATION_MS
        else -> PredictiveBackMotion.CANCEL_DURATION_MS
    }
    // 页面过渡不补 fling：它走的是常规淡出，`mergedProgress` 会把 fling 再叠一次
    // （p + f×(1−p)），淡出会早半拍结束。
    val useFling = durationMs == null && target >= 1f
    if (target >= 1f) state.commitAnimating = true
    val anim = android.animation.ValueAnimator.ofFloat(0f, 1f).apply {
        this.duration = duration
        setInterpolator(
            interpolator ?: when {
                durationMs != null -> PredictiveBackMotion.cancelInterpolator()
                entering -> PredictiveBackMotion.enterInterpolator()
                target >= 1f -> PredictiveBackMotion.commitInterpolator()
                else -> PredictiveBackMotion.cancelInterpolator()
            }
        )
        addUpdateListener {
            if (generation != state.generation) return@addUpdateListener
            val t = it.animatedValue as Float
            state.progress.floatValue = from + (target - from) * t
            state.fling.floatValue = if (useFling) t else 0f
        }
        addListener(object : android.animation.AnimatorListenerAdapter() {
            override fun onAnimationCancel(animation: android.animation.Animator) {
                if (target >= 1f) state.commitAnimating = false
            }

            override fun onAnimationEnd(animation: android.animation.Animator) {
                // 必须排在代际检查之前：它描述「本动画是否还在跑」，与代际无关
                if (target >= 1f) state.commitAnimating = false
                if (generation != state.generation) return
                state.progress.floatValue = target
                state.fling.floatValue = if (useFling) 1f else 0f
                onDone()
            }
        })
        start()
    }
    state.animator = anim
}

private val Float.dp get() = androidx.compose.ui.unit.Dp(this)
