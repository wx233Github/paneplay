package com.guanlan.compare.ui.theme
import androidx.compose.ui.graphics.Color

import android.provider.Settings
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.animation.core.tween
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp

/** Android 没有跨版本稳定的 Compose reduced-motion token，使用系统动画缩放作为原生信号。 */
@Composable
fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            ) <= 0f || Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.TRANSITION_ANIMATION_SCALE,
                1f,
            ) <= 0f
        }.getOrDefault(false)
    }
}

/**
 * 撤销类**底部浮层**（顶层 Snackbar、恢复状态气泡）的升降运动唯一实现：
 * 从底升起入场、反向落回退场；退场跑完才允许宿主拆窗口（见 [needsUndoTipHost]）。
 *
 * 为什么不是 `MaterialTheme.motionScheme.fastSpatialSpec()`（更"正确"的调用法）：
 * 本项目解析到的 material3（1.4.0）里 `motionScheme` 访问器与 `MotionSchemeKeyTokens`
 * 都是 `internal`，业务代码取不到（实测编译失败）。故与 `CompareScreen.RecordKeyColorSpec`
 * 同法：引用官方 token **数值**并注明出处，上游转公开后可直接换成 API 调用。
 *
 * 取值来源 `androidx.compose.material3.tokens.ExpressiveMotionTokens`（反编译核对）：
 *   FastSpatial = damping 0.6 / stiffness 800  ← 位移（spatial 类允许 overshoot）
 *   FastEffects = damping 1.0 / stiffness 3800 ← 透明度（effects 类不允许 overshoot）
 */
private val UndoTipLiftSpec: FiniteAnimationSpec<IntOffset> =
    spring(dampingRatio = 0.6f, stiffness = 800f)

/** 见 [UndoTipLiftSpec]：淡入淡出走 FastEffects（临界阻尼、不 overshoot）。 */

/**
 * **同级内容切换**的淡入淡出（底栏三 tab / 浏览模式三档 / 搜索态 / 选择态）。
 *
 * 只做**淡**、不做位移：这几处切换没有「从哪来」的方向语义（它们不是层级进出），加位移反倒会让人
 * 以为页面在跳。层级进出（文件夹下钻）另有方向感过渡，不用这一枚。
 */
/**
 * 底栏**共享药丸**落位规格（照参考实现 `FloatingBottomBar` 的 `spring(1f, 300f, 0.5f)`）。
 * 拖动中跟手用 `snapTo`（不能用弹簧，会拖不动），只有松手落位和外部切 tab 才用它。
 */
internal val BarPillSpring = spring<Float>(dampingRatio = 1f, stiffness = 300f)

/**
 * 药丸**落位**：松手、以及外部切 tab 都走它。
 *
 * 抽出来是为了能被机器判"到底是逐帧动还是瞬移"——测试里用受控时钟跑它，
 * 取中段时刻断言 `value` 落在两端**之间**（`snapTo` 会立刻到终点，判得出来）。
 * 减动效时瞬移，这是项目纪律（减动效一律 snap）。
 */
internal suspend fun settleBarPill(
    pill: androidx.compose.animation.core.Animatable<
        Float,
        androidx.compose.animation.core.AnimationVector1D,
        >,
    target: Float,
    reducedMotion: Boolean,
) {
    if (reducedMotion) pill.snapTo(target) else pill.animateTo(target, BarPillSpring)
}

internal val ContentSwitchFadeSpec: FiniteAnimationSpec<Float> = tween(durationMillis = 180)

/**
 * 取用切换规格：**减动效时瞬时**。
 *
 * 🚫 不许用 `EnterTransition.None` / `ExitTransition.None` 代替：零动画下过渡永不结束，
 * 宿主会永久留存并吞掉触摸（项目规则里记着这条）。
 */
@Composable
internal fun rememberContentSwitchSpec(): FiniteAnimationSpec<Float> =
    if (rememberReducedMotion()) snap() else ContentSwitchFadeSpec

internal val UndoTipFadeSpec: FiniteAnimationSpec<Float> = spring(dampingRatio = 1f, stiffness = 3800f)

/**
 * 见 [UndoTipLiftSpec]：**同一组** FastSpatial 数值（damping 0.6 / stiffness 800，出处
 * `ExpressiveMotionTokens`），供 Float 型位移使用——行内撤销占位条的「原行上移淡出 / 矮条下落就位」
 * 是像素位移（`animateFloatAsState` 的 0→1 进度），喂不进 `FiniteAnimationSpec<IntOffset>`，
 * 故在此同源补一份 Float 形态，**不新增第二份数值**。
 */
internal val UndoTipShiftSpec: FiniteAnimationSpec<Float> =
    spring(dampingRatio = 0.6f, stiffness = 800f)

/**
 * 浮层可见性状态：入/退场动画跑完才算落定。
 *
 * ⚠ 宿主（`Popup`）不能只看数据是否为空——数据置空当帧就拆窗口的话，退场动画永远不播
 * （这正是改前「柔和出现、硬切消失」的成因）。判据用 [needsUndoTipHost]。
 */
@Composable
internal fun rememberUndoTipVisible(visible: Boolean): MutableTransitionState<Boolean> {
    val state = remember { MutableTransitionState(false) }
    state.targetState = visible
    return state
}

/** 宿主是否仍需存在：显示中、入场中、退场中皆 true；退场跑完转 false（此时才可拆窗口）。 */
internal fun MutableTransitionState<Boolean>.needsUndoTipHost(): Boolean = currentState || targetState

/** 入场：从底升起 + 淡入；减动效走 [snap]（当帧到位，且过渡会正常收尾）。 */
@Composable
internal fun undoTipEnter(): EnterTransition = if (rememberReducedMotion()) {
    slideInVertically(snap()) { it } + fadeIn(snap())
} else {
    slideInVertically(UndoTipLiftSpec) { it } + fadeIn(UndoTipFadeSpec)
}

/**
 * 退场：反向落回底部 + 淡出；减动效走 [snap]。
 *
 * ⚠ 减动效**不能**用 `ExitTransition.None`：`visibleState` 版 `AnimatedVisibility` 在「零动画」下
 * 过渡永不结束（实测 `currentState` 恒 true，探针跑过 1.2 秒仍不翻），[needsUndoTipHost] 就一直为
 * true——宿主永远拆不掉，真机上等于留着一个吞触摸的空窗口。`snap()` 同样当帧到位，
 * 但过渡会正常收尾（与面板 `animateContentSize` 的减动效写法同源）。
 */
@Composable
internal fun undoTipExit(): ExitTransition = if (rememberReducedMotion()) {
    slideOutVertically(snap()) { it } + fadeOut(snap())
} else {
    slideOutVertically(UndoTipLiftSpec) { it } + fadeOut(UndoTipFadeSpec)
}

// ── 底栏选中块（三档动画的规格都在这里；减动效一律 snap） ──

/**
 * 选中块的**颜色**过渡（底 → 亮、标签色一起换）。
 *
 * 为什么比内容淡入慢：内容切换是"换掉一屏"，底栏是**常驻控件**——
 * 快过 180ms 会读成"闪一下"，看不出"选中块亮起来"的过程。
 */
internal val BarSelectedColorSpec: FiniteAnimationSpec<Color> = tween(durationMillis = 220)

/**
 * 选中块"从旧项滑过来"的位移。
 *
 * 用 `dampingRatio = 1f` 的一次到位弹簧：底栏是常驻控件，回弹会被读成"没对准"。
 */
internal val BarPillSlideSpec: FiniteAnimationSpec<Float> = spring(dampingRatio = 1f, stiffness = 900f)

/** 选中块轻微放大（[BarPillSelectedScale] 倍），与颜色同时发生。 */
internal val BarPillScaleSpec: FiniteAnimationSpec<Float> = spring(dampingRatio = 1f, stiffness = 1400f)

/** 选中块的放大倍率：只放大 4%，再多会让相邻项看起来在躲。 */
internal const val BarPillSelectedScale = 1.04f

/** 选中块滑入的起步偏移（贴边起步再归位，读起来就是"药丸从那一项滑过来"）。 */
internal val BarPillSlideDistance = 28.dp

/**
 * 同级内容切换的**方向位移**规格：新页只从切换方向那一侧滑进一小段（屏宽的 1/14），
 * 不是整页位移 —— 整屏位移会把「标签页切换」读成「进入下一层」，那是另一种语义。
 *
 * 与 [ContentSwitchFadeSpec] 同时发生：位移给方向感，淡入给"两页不是硬切"的过渡。
 */
internal val ContentShiftSpec: FiniteAnimationSpec<IntOffset> = tween(durationMillis = 200)

/** 减动效时位移用 `snap<IntOffset>()`（与淡入的 snap 同源，见 [rememberContentSwitchSpec]）。 */
@Composable
internal fun rememberContentShiftSpec(): FiniteAnimationSpec<IntOffset> =
    if (rememberReducedMotion()) snap() else ContentShiftSpec

// ── 视频库刷新（顶栏转圈 + 刷新完内容淡入）──

/**
 * 刷新中**顶栏转圈**的淡入淡出。
 *
 * 比 [ContentSwitchSpec] 略短：它是「一个控件出现了」，不是「换了一屏」，慢了会读成卡了一下。
 */
internal val RefreshIndicatorFadeSpec: TweenSpec<Float> = tween(durationMillis = 160)

/**
 * 刷新完成后**列表内容淡入**的规格。
 *
 * 比 [ContentSwitchFadeSpec] 慢两档（220ms → 300ms）：淡的是一整屏内容，220ms 在真机上
 * 仍读成「闪了一下」而不是「换了一屏」（用户 2026-10-18 报障）。
 */
internal val RefreshContentFadeSpec: TweenSpec<Float> = tween(durationMillis = 300)

/**
 * 刷新完成时内容淡入的**起点不透明度**。
 *
 * 不从 0 起：整块归零会先让列表消失一帧，观感是「闪一下再出现」而不是「新内容浮进来」。
 * 0.15 是「看得出在变、但还认得出是同一屏」的档。
 */
internal const val RefreshContentFadeFrom = 0.15f

/**
 * 刷新指示器**最短可见时长**（毫秒）。
 *
 * 小库上一次查询只有几十毫秒，转圈闪一帧就没了 = 等于没有反馈。指示器至少留这么久，
 * 期间内容照常更新（只让指示器多留一会儿，不拖慢列表）。
 */
internal const val RefreshIndicatorMinVisibleMs = 500L

/**
 * 刷新指示器还要再显示多久（毫秒），已经超过最短时长则返回 0。
 *
 * 抽成纯函数是为了能被机器判：「快查询要补、慢查询不补」两态必须分得开（门 `RefreshMotionTest`），
 * 否则这条最短时长很容易被写成恒 `delay(500)`（慢库上白白多转半秒）。
 */
internal fun refreshIndicatorRemainingMs(startedAtMs: Long, nowMs: Long): Long =
    (RefreshIndicatorMinVisibleMs - (nowMs - startedAtMs)).coerceAtLeast(0L)

/** 减动效时转圈/内容都当帧到位（纪律同 [rememberContentSwitchSpec]：减动效一律 snap）。 */
@Composable
internal fun rememberRefreshIndicatorFadeSpec(): FiniteAnimationSpec<Float> =
    if (rememberReducedMotion()) snap() else RefreshIndicatorFadeSpec

/** 见 [rememberRefreshIndicatorFadeSpec]。 */
@Composable
internal fun rememberRefreshContentFadeSpec(): FiniteAnimationSpec<Float> =
    if (rememberReducedMotion()) snap() else RefreshContentFadeSpec

/**
 * 刷新完成后把列表内容从 [RefreshContentFadeFrom] 拉到不透明。
 *
 * 抽成函数是为了能被机器判「逐帧淡入还是瞬移」（门 `RefreshMotionTest`：受控时钟下取中段，
 * `snapTo` 会立刻到 1，判得出来）——与 [settleBarPill] 同一套装置、同一理由。
 */
internal suspend fun refreshContentFadeIn(
    alpha: androidx.compose.animation.core.Animatable<
        Float,
        androidx.compose.animation.core.AnimationVector1D,
        >,
    spec: FiniteAnimationSpec<Float>,
) {
    alpha.snapTo(RefreshContentFadeFrom)
    alpha.animateTo(1f, spec)
}

/**
 * 文件夹/收藏夹下钻时，**旧层上那层暗化**的最大不透明度。
 *
 * 推入式的关键：旧层**不动**，只靠这层暗化表达"新层压上来了"。8% 是下限里可见、上限里不脏的档
 * ——再深会把底下的缩略图压成灰块，再浅则看不出层次（两层同时位移的旧做法会被读成"整页在滑"）。
 */
internal const val DrillScrimMaxAlpha = 0.08f

// ── 下拉菜单展开（缩放 + 淡入）──

/**
 * 菜单展开的淡入/露出规格。
 *
 * 只改绘制层（`graphicsLayer` + `drawWithContent` 裁剪），**不参与布局、也不做缩放** ——
 * 菜单从第一帧就按最终尺寸布局，`Popup` 量到的尺寸恒定、位置不会被重算；
 * 而缩放会让带阴影的卡片逐帧重算阴影，边框会闪（真机 2026-10-20 实测：关掉系统动画就不闪）。
 */
internal val MenuFadeSpec: TweenSpec<Float> = tween(durationMillis = 80)

/**
 * 菜单**长高**的规格（高度 0 → 最终高度）。
 *
 * 比淡入长：淡入只是"亮起来"，长高才是"展开"这场戏的主角；120ms 太快，真机上看不出在长
 * （用户 2026-10-20 报「感受不到从上往下的展开」）。
 */
internal val MenuRevealSpec: TweenSpec<Float> =
    tween(durationMillis = 200, easing = androidx.compose.animation.core.FastOutSlowInEasing)

/** 菜单展开/收回的位移幅度（⑥ 落位 / ⑦ 滑入 用，只作用于绘制层）。 */
internal val MenuShiftDistance = 8.dp

/**
 * 菜单**展开**规格：按设置档位取时长，曲线也随效果走。
 *
 * - ⑤ 两段式：`keyframes` —— 45% 时间走完 75%，其余慢慢补齐（有明显的起步与收尾两拍）；
 * - ⑥⑦⑧：统一的减速曲线（位移/内容由调用方各自驱动）；
 * - 关闭档：`snap`（瞬开）。
 */
@Composable
internal fun rememberMenuEnterSpec(
    motion: com.guanlan.compare.ui.MenuMotion,
): FiniteAnimationSpec<Float> {
    if (motion.enterMs <= 0 || rememberReducedMotion()) return snap()
    return when (motion.effect) {
        // 标准档（参考 App 原样）：单段**强减速** —— 前 3 帧走完约 80%
        com.guanlan.compare.ui.MenuEffect.STANDARD ->
            tween(
                durationMillis = motion.enterMs,
                easing = androidx.compose.animation.core.CubicBezierEasing(0.16f, 1f, 0.3f, 1f),
            )
        com.guanlan.compare.ui.MenuEffect.TWO_STAGE ->
            androidx.compose.animation.core.keyframes {
                durationMillis = motion.enterMs
                0f at 0
                0.75f at (motion.enterMs * 45) / 100 using androidx.compose.animation.core.FastOutSlowInEasing
                1f at motion.enterMs
            }
        else ->
            tween(
                durationMillis = motion.enterMs,
                easing = androidx.compose.animation.core.FastOutSlowInEasing,
            )
    }
}

/**
 * 菜单**收回**规格：时长 = 展开 × 0.6（用户 2026-10-21 拍板 3A）。
 *
 * 为什么不能沿用展开规格：展开选 920ms 时收回也 920ms，会明显“拖”；收回是用眼睛等它消失，
 * 比等它出现更烦。
 */
@Composable
internal fun rememberMenuExitSpec(
    motion: com.guanlan.compare.ui.MenuMotion,
): FiniteAnimationSpec<Float> {
    if (motion.exitMs <= 0 || rememberReducedMotion()) return snap()
    return tween(durationMillis = motion.exitMs, easing = androidx.compose.animation.core.FastOutSlowInEasing)
}

/** 减动效时当帧到位（纪律同其它规格：减动效一律 snap）。 */
@Composable
internal fun rememberMenuFadeSpec(
    motion: com.guanlan.compare.ui.MenuMotion = com.guanlan.compare.ui.MenuMotion.DEFAULT,
): FiniteAnimationSpec<Float> {
    if (rememberReducedMotion()) return snap()
    // 标准档（参考 App 原样）：淡入和长高一起走（实测约 240ms，边亮边长）
    if (motion.effect == com.guanlan.compare.ui.MenuEffect.STANDARD) {
        return tween(
            durationMillis = motion.enterMs * 240 / 420,
            easing = androidx.compose.animation.core.FastOutSlowInEasing,
        )
    }
    return MenuFadeSpec
}

/** 见 [rememberMenuFadeSpec]。 */
@Composable
internal fun rememberMenuRevealSpec(): FiniteAnimationSpec<Float> =
    if (rememberReducedMotion()) snap() else MenuRevealSpec
