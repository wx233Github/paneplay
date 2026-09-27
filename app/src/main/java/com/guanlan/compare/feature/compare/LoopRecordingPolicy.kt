package com.guanlan.compare.feature.compare

import androidx.compose.runtime.Immutable

/**
 * 区间录制（工具栏 A / X / B 三键）的相位（纯逻辑，可单测）。
 *
 * 为什么需要 [EXITING] 这个中间态，而不是「点 X 就把录制态置 false」：
 * 用户明确要求**点击确认后要走动画离场**。三键区滑出、卡片顶部进度带淡出、胶囊宽度
 * 收回、脉冲描边淡出——这四者都要在离场期间继续读得到**草稿的几何值**。
 * 若点击当帧就清 `loopDraftStartMs/EndMs`，进度带的宽度会先塌成 0 再淡出（视觉上
 * 是"抽搐一下然后消失"），胶囊也会因为内容骤变而跳。所以：
 *   点击 X 或返回键 → 只把相位推进到 [EXITING]（草稿**原样保留**）
 *   动画跑完（[LoopRecordingPolicy.EXIT_MS]）→ 才清草稿、回到 [IDLE]
 *
 * 三个相的语义分工也是刻意的：
 *   [IDLE]      工具栏是正常的 `toolbarConfig.scrolling`，三键区不参与组合
 *   [RECORDING] 三键接管滑动区，A/B 可打点、胶囊脉冲描边、进度带跟手增长
 *   [EXITING]   三键区开始滑出、描边与进度带淡出；**交互已关**（不能再打点/重复确认），
 *               但视觉元素还在，保证动画播得完整
 */
@Immutable
enum class LoopRecordingPhase { IDLE, RECORDING, EXITING }

/**
 * 区间录制的判据（纯逻辑，可单测）。
 *
 * 抽成 object 而非散在 Compose 里的理由与 [ReplayEntryPolicy]、[GestureFlashLifetime] 一致：
 * 让单测直接测生产代码，而不是在测试里复制一份模式。这里装的都是**能判错**的规则——
 * B 键什么时候可点、X 什么时候该变成打勾、打点要不要钳制、进度带宽度会不会出负值。
 */
object LoopRecordingPolicy {

    /**
     * 离场动画时长（毫秒）。**这是 UI 动画时长的唯一真源**。
     *
     * 三处必须读它、不得各写一个字面量：
     *  · `MainActivity` 里 `delay(EXIT_MS)` 决定何时真正清草稿
     *  · 三键区滑出与进度带淡出的 `tween`
     *  · 胶囊宽度收回与描边淡出的 `tween`
     * 一旦某处漂移，就会出现「状态清了但动画还在跑」（进度带被抽掉）或
     * 「动画播完了草稿还在」（下一次录制开局带着上一次的残迹）。
     */
    const val EXIT_MS = 260L

    /**
     * 录制会话是否进行中（含离场中）——三键区是否参与组合、进度带是否可见的依据。
     *
     * ⚠ 用途要跟 [isInteractive] 分清：本函数答的是「录制的视觉还在不在」，
     * 不答「现在能不能打点」。
     */
    fun isSessionActive(phase: LoopRecordingPhase): Boolean = phase != LoopRecordingPhase.IDLE

    /**
     * 是否处于真正**可交互**的录制中（脉冲描边常亮/呼吸、A/B 可点、X 可提交）。
     *
     * [LoopRecordingPhase.EXITING] 必须为 false：离场这 260ms 里用户手指还可能落在
     * 刚滑走的三键位置上，若仍判定为可交互，会重复提交出一个多余的区间
     * （或刚清完草稿又被打上一个新 A）。
     */
    fun isInteractive(phase: LoopRecordingPhase): Boolean = phase == LoopRecordingPhase.RECORDING

    /**
     * B 键（设终点）是否可用：起点已打才允许打终点。
     *
     * 反过来「先 B 后 A」不做支持——区间语义是 A→B，允许反序打点只会让
     * `canCommit` 的判据变复杂，且在 A 未定时 B 的值会被随后打的 A 覆盖掉。
     */
    fun canMarkEnd(draftStartMs: Long): Boolean = draftStartMs >= 0L

    /**
     * X 键是否进入「打勾」态（A+B 有效，点击即加入列表并开始循环）。
     *
     * false 时 X 显示取消图标，点击＝丢弃本次录制。所以本函数同时是**两件事**的判据：
     * X 画成打勾还是叉、以及点下去是提交还是放弃。这两件事必须同源，
     * 否则会出现「显示打勾却只是取消」这种用户无法理解的错配。
     */
    fun canCommit(draftStartMs: Long, draftEndMs: Long): Boolean =
        draftStartMs >= 0L && draftEndMs > draftStartMs

    /**
     * 把「当前位置」钳成合法打点值；返回 **-1 表示这次打点无效**（保持不变）。
     *
     * 时长未知（`durationMs <= 0`，例如还在 prepare）一律返回 -1，而不是返回 0：
     * 返回 0 会让 A 键看起来「打上了」（随后 `canMarkEnd(0) = true`、B 键变可点），
     * 但那个 0 根本没有时间轴可依，用户按到 B 才发现什么都没发生。
     * 返回 -1 则 A 键保持在未设态、B 键维持禁用——**「打不了点」这件事在界面上直接可见**，
     * 不会静默产生一个 `LoopRange(0, 0)` 混进列表。
     */
    fun markAt(positionMs: Long, durationMs: Long): Long {
        if (durationMs <= 0L) return -1L
        return positionMs.coerceIn(0L, durationMs)
    }

    /**
     * 录制草稿在时间轴上的横向比例区间（**起点 → 尾端**）。
     *
     * [tailMs] 由调用方决定传什么，这是刻意留的：
     *  · B 已打 → 传 `draftEndMs`（区间已定，高亮覆盖 A→B）
     *  · B 未打 → 传当前播放位置（区间还在长，高亮跟着画面走）
     * 判据放在外面是因为「取哪个」是产品语义（"录完了" vs "还在录"），而
     * 「怎么钳制」是几何纪律——后者只该有一份实现，就是这里。
     *
     * 返回 null 表示不该画：无起点、或时长未知。
     *
     * `tailMs < startMs` 时返回 `start..start`（零宽）而**不是**负宽区间：
     * 宽度 `endInclusive - start` 会直接喂给 `fillMaxWidth(fraction)`，
     * 负值让它抛异常（fraction 必须在 0f..1f）。循环跳回 A 点后的那一拍、
     * 或用户往回拖进度条时，`tail < start` 是真实会发生的。
     */
    fun draftBand(
        startMs: Long,
        tailMs: Long,
        durationMs: Long,
    ): ClosedFloatingPointRange<Float>? {
        if (startMs < 0L || durationMs <= 0L) return null
        val startFraction = (startMs.toFloat() / durationMs).coerceIn(0f, 1f)
        val tailFraction = (tailMs.toFloat() / durationMs).coerceIn(0f, 1f)
        return if (tailFraction < startFraction) startFraction..startFraction
        else startFraction..tailFraction
    }
}
