package com.paneplay.ui.theme
import android.provider.Settings
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.roundToInt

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
            ) <= 0f ||
                Settings.Global.getFloat(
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
 * 同一位置「换内容」时那点横移的规格（与 [ContentSwitchFadeSpec] 同长同缓动）。
 *
 * 位移动画要 `FiniteAnimationSpec<IntOffset>`，喂不进 Float 那条，所以在同一处补一份 IntOffset 形态，
 * 不另抄一个时长数字。
 */
internal val ContentSwitchSlideSpec: FiniteAnimationSpec<IntOffset> = tween(
    durationMillis = 180,
    easing = androidx.compose.animation.core.CubicBezierEasing(0.4f, 0f, 0.2f, 1f),
)

/**
 * 取用切换规格：**减动效时瞬时**。
 *
 * 不许用 `EnterTransition.None` / `ExitTransition.None` 代替：零动画下过渡永不结束，
 * 宿主会永久留存并吞掉触摸（项目规则里记着这条）。
 */
@Composable
internal fun rememberContentSwitchSpec(): FiniteAnimationSpec<Float> =
    if (rememberReducedMotion()) snap() else ContentSwitchFadeSpec

/** 见 [ContentSwitchSlideSpec]：与 [rememberContentSwitchSpec] 同一纪律，减动效时瞬时。 */
@Composable
internal fun rememberContentSwitchSlideSpec(): FiniteAnimationSpec<IntOffset> =
    if (rememberReducedMotion()) snap() else ContentSwitchSlideSpec

/**
 * 底栏「换内容」（tab 行 ↔ 选择行）的两段时钟：**进场淡入与出场淡出同时起跑、各 [BarContentSwapMs] 交叠**。
 *
 * 为什么必须串行：2026-11-16 用户报「选择态底栏出现的视频标题会闪一下」。原因是进出同时跑——
 * 四个 tab 标签与视频 chip 挤在同一个 64dp 里同时在场、还各自反向移 4dp，看上去就是叠字抖一下。
 * 串起来之后任何时刻只有一行字。
 */
internal const val BarContentSwapMs = 80

/** 见 [BarContentSwapMs]。两份规格（淡出 / 淡入）：换内容只淡、不做位移。 */
internal class BarContentSwapSpecs(
    reducedMotion: Boolean
) {
    val outFade: FiniteAnimationSpec<Float> =
        if (reducedMotion) snap() else tween(BarContentSwapMs)

    // 淡入**提前半个时长**起跑，与淡出重叠：原先 delay = 全长 80ms 的串行淡在交接帧留下
    // 「旧行已淡出、新行 α=0 还没起」的空洞帧，人眼即读成「标题闪一下」（用户 2026-11-18 第 5 次报）。
    // 这里外壳/采样恒定，内容层短交叠不会重演停靠档「两外壳交叠、投影从 0 涨」那种旧闪。
    val inFade: FiniteAnimationSpec<Float> =
        if (reducedMotion) snap() else tween(BarContentSwapMs)
}

/** 见 [BarContentSwapSpecs]：减动效时四份全瞬时（不许用 `None`，零动画会让过渡永不结束）。 */
@Composable
internal fun rememberBarContentSwap(): BarContentSwapSpecs {
    val reduced = rememberReducedMotion()
    return remember(reduced) { BarContentSwapSpecs(reduced) }
}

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
 * 宿主（`Popup`）不能只看数据是否为空——数据置空当帧就拆窗口的话，退场动画永远不播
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
 * 减动效**不能**用 `ExitTransition.None`：`visibleState` 版 `AnimatedVisibility` 在「零动画」下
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

// ── 底栏目的地切换（tab 内容 / 设置首页）：pager 连续位移（用户 2026-11-17 拍板换 pager）──

/**
 * 底栏目的地切换的**时长公式**（照抄 Only Player `RootNavigationState.animateTo`）：`100ms × 页距 + 100ms`，页距 `coerceAtLeast(2)`。
 *
 * 为什么不再按「每页 400ms 线性叠加」：那版按剩余页数线性变长，视频↔收藏(2 页)=800ms、
 * 视频↔设置(3 页)=1200ms —— 用户 2026-11-17 报「两个边上 tab 切换很慢」正是跨 2/3 页的两端最慢。
 * Only Player 用 `coerceAtLeast(2)` 把相邻页压平、页距封顶 2 后再线性，实测：相邻=300ms、跨 2 页=300ms、
 * 跨 3 页=400ms，不随跨页线性叠加。pager 从**当前 scroll 偏移**续跑，故连按第二次仍按剩余页距重算，不会「第二次更快」。
 *
 * 页内容两层都**不许淡化、不许压暗**：半透明的旧页会透出窗口底色，真机上读成「幽灵/发白」
 * （用户 2026-11-01 报障）。pager 天然不淡化，这一条由 `HomeShellWiringTest` 与像素门钉住。
 */
internal const val DestinationSlideBaseMs = 100

/** 页距 → 时长：`100 × max(2, round(页距)) + 100`（照 Only Player，不随跨页线性变慢）。 */
internal fun destinationSwitchDurationMs(remainingPages: Float): Int {
    val pageDistance = abs(remainingPages).roundToInt().coerceAtLeast(2)
    return DestinationSlideBaseMs * pageDistance + DestinationSlideBaseMs
}

/**
 * 底栏目的地切换的 pager 动画规格。
 *
 * @param remainingPages 目标页与当前滚动位置的距离（单位=页，取绝对值；调用方保证 > 0）
 * @param reducedMotion 系统关掉了动画 → 直接 snap（纪律同 [rememberContentSwitchSpec]）
 */
internal fun destinationPagerSpec(
    remainingPages: Float,
    reducedMotion: Boolean,
): AnimationSpec<Float> = if (reducedMotion) {
    snap()
} else {
    tween(
        durationMillis = destinationSwitchDurationMs(remainingPages),
        easing = androidx.compose.animation.core.CubicBezierEasing(0.4f, 0f, 0.2f, 1f),
    )
}

// ── 视频库刷新（顶栏转圈 + 刷新完内容淡入）──

/**
 * 刷新中**顶栏转圈**的淡入淡出。
 *
 * 比 [ContentSwitchSpec] 略短：它是「一个控件出现了」，不是「换了一屏」，慢了会读成卡了一下。
 */
internal val RefreshIndicatorFadeSpec: TweenSpec<Float> = tween(durationMillis = 160)

/**
 * 刷新带来的**新增行高亮**：亮起 → 停住 → 退，共 1200ms（用户 2026-11-02 拍板）。
 *
 * 旧规格是 600ms 的 1 → 0 直线淡出 —— 人眼能抓住的只有开头两三百毫秒，真机上被报「太快、看不见」。
 * 现在走的是**线性时钟**（0 → 1，匀速），真正的形状由纯函数 [newRowFlashAlpha] 给：
 * 快速亮起 → 停住 → 退。「看见」主要来自停住那一段，而不是峰值。
 *
 * 总时长上限压在 1800ms 以内：再长会被读成「选中态底色」，而不是「刚多了几行」。
 * 整块内容的透明度这一版**仍然不动** —— 那正是用户两次报障的「闪一下」。
 * 形状做成纯函数是为了能被机器判（两态必须分得开），而不是把四段时长写进动画曲线里靠肉眼核。
 */
internal val NewRowFlashSpec: TweenSpec<Float> = tween(
    durationMillis = NewRowFlashDurationMs,
    easing = LinearEasing,
)

/** 亮起用掉的时长（毫秒）：够短才读成「亮了一下」，不是「渐显」。 */
internal const val NewRowFlashRiseMs = 120

/** 停在峰值上的时长（毫秒）：真正让人看清「哪几行是刚来的」靠这一段。 */
internal const val NewRowFlashHoldMs = 600

/** 退掉的时长（毫秒）。 */
internal const val NewRowFlashFadeMs = 480

/**
 * [NewRowFlashSpec] 的总时长（毫秒）= 亮起 + 停住 + 退。
 *
 * 必须写在三个分项**之后**：Kotlin 的顶层 `const` 按声明顺序求值，
 * 反过来写会报「Variable 'NewRowFlashRiseMs' must be initialized」。
 */
internal const val NewRowFlashDurationMs = NewRowFlashRiseMs + NewRowFlashHoldMs + NewRowFlashFadeMs

/**
 * 新增行高亮在 [progress]（0 → 1 的线性时钟）处的**强度**（0 → 1）。
 *
 * 三段：前 [NewRowFlashRiseMs] 线性亮起 → 接着 [NewRowFlashHoldMs] 停在 1 → 最后 [NewRowFlashFadeMs] 线性退掉。
 * 端点两端都返回 0：动画结束（或从未开始）时这一层完全不画。
 */
internal fun newRowFlashAlpha(progress: Float): Float {
    if (progress <= 0f || progress >= 1f) return 0f
    val elapsed = progress * NewRowFlashDurationMs
    return when {
        elapsed <= NewRowFlashRiseMs -> elapsed / NewRowFlashRiseMs
        elapsed <= NewRowFlashRiseMs + NewRowFlashHoldMs -> 1f
        else -> 1f - (elapsed - NewRowFlashRiseMs - NewRowFlashHoldMs) / NewRowFlashFadeMs
    }
}

/**
 * 新增行高亮的**最大不透明度**（叠在行底色上）。
 *
 * 14% 是一眼能瞟到、又不盖住缩略图与文字的档；再深会与选中态的 `primaryContainer` 抢读。
 * （2026-10-30 曾是 10%，随「看不见」的反馈一并抬高。）
 */
internal const val NewRowFlashMaxAlpha = 0.14f

/**
 * 「静态高亮」用的时钟值：落在 [NewRowFlashRiseMs] 之后的**停住段**里，[newRowFlashAlpha] 恒为 1。
 *
 * 为什么新增行不靠动画亮：一次性闪光要求用户恰好在那一秒多看屏幕，真机上反复出现「有新增却看不见」
 * （2026-11-02 三次报障）。改成**保持着色直到用户自己滚动列表**之后，看不看得见不再取决于时机。
 */
internal const val NewRowFlashHoldProgress = 0.5f

/**
 * 新增行高亮的**自动收起时长**（毫秒，2026-11-03 用户拍板）。
 *
 * 高亮原本一直留到用户滚动列表为止；用户要求改成「有别的操作就收、最多留 3 秒」——
 * 3 秒够看清是哪几行新来的，又不会让一屏泛着底色、看着像选中态。
 * 操作只要**按下**就算（点行、点顶栏、开始滑），不必等它完成。
 */
internal const val NewRowHighlightTimeoutMs = 3_000L

/**
 * 「N 个新视频 · 点此查看」胶囊的自动收起时间（用户 2026-12-12 要求按时间隐藏）。
 * 8 秒：够看清数量并决定点不点，又不会长期挡住列表顶部。
 */
internal const val NewChipAutoHideMs = 8_000L

/**
 * 骨架 → 内容的**交接淡入**（用户 2026-10-30 拍板随方案 D 一起加）。
 *
 * 只在「骨架刚刚消失」那一拍播一次。首帧就有缓存播种的那一档**不播** ——
 * 那正是「进 App 列表闪一下」的现场，播它等于把问题换个地方。
 */
internal val SkeletonHandoffFadeSpec: TweenSpec<Float> = tween(durationMillis = 160)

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
internal fun rememberNewRowFlashSpec(): FiniteAnimationSpec<Float> =
    if (rememberReducedMotion()) snap() else NewRowFlashSpec

/** 见 [rememberNewRowFlashSpec]。 */
@Composable
internal fun rememberSkeletonHandoffFadeSpec(): FiniteAnimationSpec<Float> =
    if (rememberReducedMotion()) snap() else SkeletonHandoffFadeSpec

/**
 * 把「新增行」的一次性高亮画在行/格背后 —— 不动布局、不动滚动位置，只加一层绘制。
 *
 * [progress] 在**绘制期**读：1200ms 里只重画、不重组，几百行的列表也不会因此掉帧
 * （与「只在 `graphicsLayer` 绘制期读进度」同一条理由，见 `PredictivePageBackHost`）。
 */
internal fun Modifier.newRowFlash(color: Color, progress: () -> Float): Modifier = drawBehind {
    val strength = newRowFlashAlpha(progress())
    if (strength > 0f) drawRect(color = color.copy(alpha = NewRowFlashMaxAlpha * strength))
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

/** 菜单展开/收回的位移幅度（⑥ 落位 / ⑦ 滑入用，只作用于绘制层）。 */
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
    motion: com.paneplay.ui.MenuMotion,
): FiniteAnimationSpec<Float> {
    if (motion.enterMs <= 0 || rememberReducedMotion()) return snap()
    return when (motion.effect) {
        // 标准档（参考 App 原样）：单段**强减速** —— 前 3 帧走完约 80%
        com.paneplay.ui.MenuEffect.STANDARD ->
            tween(
                durationMillis = motion.enterMs,
                easing = androidx.compose.animation.core.CubicBezierEasing(0.16f, 1f, 0.3f, 1f),
            )
        com.paneplay.ui.MenuEffect.TWO_STAGE ->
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
    motion: com.paneplay.ui.MenuMotion,
): FiniteAnimationSpec<Float> {
    if (motion.exitMs <= 0 || rememberReducedMotion()) return snap()
    return tween(durationMillis = motion.exitMs, easing = androidx.compose.animation.core.FastOutSlowInEasing)
}

/** 减动效时当帧到位（纪律同其它规格：减动效一律 snap）。 */
@Composable
internal fun rememberMenuFadeSpec(
    motion: com.paneplay.ui.MenuMotion = com.paneplay.ui.MenuMotion.DEFAULT,
): FiniteAnimationSpec<Float> {
    if (rememberReducedMotion()) return snap()
    // 标准档（参考 App 原样）：淡入和长高一起走（实测约 240ms，边亮边长）
    if (motion.effect == com.paneplay.ui.MenuEffect.STANDARD) {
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
