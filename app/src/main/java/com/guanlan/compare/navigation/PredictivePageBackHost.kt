package com.guanlan.compare.navigation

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
import com.guanlan.compare.ui.gesture.blockPointerFallThrough
import java.util.concurrent.CancellationException

/**
 * 本页与「返回」的关系，决定宿主怎么接管返回、退场怎么画。
 *
 * - [Stacked] 压层级页（全部会话 / 收藏夹 / 显示范围 / 设置二级页）：返回 = 退回上一层，
 *   所以宿主注册返回处理器（开「返回预测」时跟手）；被外部置空时播**页面过渡**（滑 1/14 + 淡）。
 * - [Destination] 底栏目的地（设置首页）：与 tab 平级，**返回 = 退出应用到桌面**（系统预览
 *   「窗口缩回」）。所以宿主**不注册任何返回处理器**——注册了就得给出一份与提交结果一致的
 *   跟手预览，而这里的结果是退出应用，预览却只能露出下面的 tab 内容，两者不一致
 *   （Android 明确反对）。进出都是整屏滑、底页不淡化（淡化会透出窗口底色，读成幽灵/发白）。
 */
enum class PredictivePageKind {
    Stacked,
    Destination,
}

/**
 * [PredictivePageBackHost] 的进度与句柄。
 *
 * 句柄**不由调用方直接改进度**：手势、提交、取消、进场全部由宿主内部驱动，
 * 调用方只需要 [animateOut]（顶栏 ← 按钮）。
 */
class PredictivePageBackHostState internal constructor() {
    /** 离场进度：0 = 就位，1 = 完全在右缘之外。 */
    internal val progress = mutableFloatStateOf(1f)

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
    /** 本页与「返回」的关系：压层级页 or 底栏目的地（见 [PredictivePageKind]）。 */
    kind: PredictivePageKind = PredictivePageKind.Stacked,
    /** 诊断日志里的层名（真机上用它对齐 begin/commit/end 三行读数）。 */
    name: String,
    state: PredictivePageBackHostState = rememberPredictivePageBackHostState(),
) {
    val currentDismiss by rememberUpdatedState(onDismiss)
    val stillActive by rememberUpdatedState(active)
    val deviceCornerDp = rememberDeviceCornerRadiusDp()
    // 底栏目的地不接管返回（返回交给系统 = 退出应用回桌面，系统自己播「窗口缩回」预览）
    val consumesBack = kind == PredictivePageKind.Stacked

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
                // 底栏目的地：220ms + `cubic-bezier(.4,0,.2,1)`，与底栏 tab 切换同一套；
                // 压层级页：默认的进场时长与曲线（补位 + 压暗那条路）。
                settle(
                    state,
                    target = 0f,
                    entering = true,
                    durationMs = if (consumesBack) null else com.guanlan.compare.ui.theme.DestinationSlideDurationMs.toLong(),
                    interpolator = if (consumesBack) null else PredictiveBackMotion.destinationInterpolator(),
                ) { state.entering = false }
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
                // 退场两条路：
                // · 压层级页 → 页面过渡：滑 1/14 屏宽 + 淡（底页也在同一拍离开，补位/压暗没有意义）；
                // · 底栏目的地 → 与进场对称的整屏滑出（底页同拍整屏左推），
                //   且**不淡化不压暗**：半透明会透出窗口底色，真机上读成幽灵/发白（用户 2026-11-01 报障）。
                //   时长与曲线取 `DestinationSlideDurationMs` / `destinationInterpolator()`，
                //   与底栏 tab 切换是同一个规格（用户要求「tab 与设置完全同一套」）。
                state.exiting = true
                settle(
                    state,
                    target = 1f,
                    durationMs = if (consumesBack) {
                        PredictiveBackMotion.PAGE_TRANSITION_MS
                    } else {
                        com.guanlan.compare.ui.theme.DestinationSlideDurationMs.toLong()
                    },
                    interpolator = if (consumesBack) null else PredictiveBackMotion.destinationInterpolator(),
                ) {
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
                if (consumesBack && state.shown && !state.entering && !state.exiting && p > 0f) {
                    // 压层级页：底页只补位一小段（前景整屏滑，底页跟着退一点，读成纵深）
                    val fg = PredictiveBackMotion.foregroundShiftPx(p, size.width)
                    translationX = PredictiveBackMotion.backgroundShiftPx(fg, size.width)
                    alpha = 1f
                } else if (!consumesBack) {
                    // 底栏目的地（设置首页）：前景与底页像一张横条上**相邻的两页**一起平移 ——
                    // 前景在 `+p·宽`、底页在 `(p−1)·宽`，两者永远正好差一屏（底页在前景左边一格）。
                    // 进场 p:1→0 = 整条左移一屏（设置页从右滑入、首页整屏左推出）；
                    // 退场 p:0→1 = 整条右移一屏（设置页滑出、首页整屏滑回）。
                    //（用户 2026-11-01：「新页整屏滑入，旧页整屏向左推出，不淡不压暗」）。
                    // 不许写成 `-p·宽`：那样两层同时朝屏幕外飞，进场时底页已在 −宽、前景在 +宽，
                    // 中间露出 (2p−1) 屏宽的窗口白底 —— 真机 2026-11-01 量到入场首帧 87% 列纯白，
                    // 用户报「tab 切到设置页动画和其他页不一致」（门 `destinationKeepsTheBackdropAdjacent`）。
                    // 不淡化：半透明底页会透出窗口底色，真机上读成幽灵/发白。
                    // 只在 `shown` 期间横移：宿主闲置时 `progress` 停在 1，无条件算会把底页推出屏外
                    // —— 「除了设置页，其它页全空白」（2026-11-01 真机报障，
                    // 门 `inactiveDestinationLeavesTheBackdropInPlace` 钉住）。
                    translationX = if (state.shown) (p - 1f) * size.width else 0f
                    alpha = 1f
                } else {
                    translationX = 0f
                    // 进场段底页淡出（参考实现「新页滑入、旧页 fadeOut」）；手势段保持 1，压暗交给 scrim。
                    // 只对 Stacked 生效：Destination 走上面那条整屏横移，底页不该"化掉"。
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
                Modifier.fillMaxSize().blockPointerFallThrough().graphicsLayer {
                    val p = PredictiveBackMotion.mergedProgress(
                        state.progress.floatValue,
                        state.fling.floatValue,
                    )
                    if (state.exiting) {
                        if (consumesBack) {
                            // 页面过渡（外部置空）：滑 1/14 屏宽 + 淡，与底栏切页同族
                            translationX = p * size.width / 14f
                            alpha = 1f - p
                        } else {
                            // 底栏目的地：与进场对称的整屏滑出，不淡化
                            translationX = p * size.width
                            alpha = 1f
                        }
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
        // `consumesBack = false`（底栏目的地）时两条都置灰：返回交给系统（退出应用回桌面，
        // 系统播自己的「窗口缩回」预览，与结果一致）。 仍然**注册但不启用**，不要写成条件组合：
        // 条件组合会在手势协程没跑完时 removeCallback，平台侧接管状态悬空（Activity 层踩过，7edecb2）。
        PredictiveBackHandler(enabled = active && consumesBack && predictiveEnabled) { events ->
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
            com.guanlan.compare.diagnostics.RuntimeLog.log("back:$name begin")
            try {
                events.collect {
                    state.progress.floatValue = PredictiveBackMotion.applyGestureProgress(from0, it.progress)
                }
                settle(state, target = 1f) {
                    com.guanlan.compare.diagnostics.RuntimeLog.log("back:$name commit")
                    if (stillActive) currentDismiss()
                }
            } catch (e: CancellationException) {
                settle(state, target = 0f) {}
            }
        }
        // 非预测返回这条路也要留一行读数：真机上「返回打给了谁」只能靠它
        // （日志开关在设置 → 诊断；预测返回那条路另有 begin/commit 两行）。
        BackHandler(enabled = active && consumesBack && !predictiveEnabled) {
            com.guanlan.compare.diagnostics.RuntimeLog.log("back:$name plain")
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
        setInterpolator(interpolator ?: when {
            durationMs != null -> PredictiveBackMotion.cancelInterpolator()
            entering -> PredictiveBackMotion.enterInterpolator()
            target >= 1f -> PredictiveBackMotion.commitInterpolator()
            else -> PredictiveBackMotion.cancelInterpolator()
        })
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
