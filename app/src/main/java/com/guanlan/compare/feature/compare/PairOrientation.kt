package com.guanlan.compare.feature.compare

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 检查页「并排」对比里参考帧与目标帧的摆放方向。
 *
 * 为什么默认是 [AUTO]：竖屏上下排列时每帧占满内容宽（像素面积约为左右排列的 4 倍），
 * 横屏上下排列两帧各只剩很窄一条、只有左右放得下——方向是被屏幕形状决定的，
 * 不该要求用户每次旋转后手动切一遍。显式选择（[STACKED]/[SIDE_BY_SIDE]）优先于 AUTO，
 * 留给竖构图、超宽幅这类需要人工覆盖的素材。
 *
 * AUTO 另有一条**画幅混搭**例外：一帧横幅（16:9）配一帧竖幅（9:16）时上下堆叠，
 * 两行高度是 `0.56×宽 + 1.78×宽 ≈ 2.3 倍宽度`，屏幕上必然一大一小、还特别长；
 * 这种组合默认改左右排列（用户 2026-10-02 拍板「9:16 和 16:9 对比时默认左右排列」）。
 */
enum class PairOrientation(val label: String) {
    AUTO("自动"),
    STACKED("上下"),
    SIDE_BY_SIDE("左右"),
    ;

    companion object {
        /** 会话存档里存 `name`；未知值或空串回落 [AUTO]（旧存档没有这个字段）。 */
        fun fromName(raw: String?): PairOrientation = entries.firstOrNull { it.name == raw } ?: AUTO
    }
}

/**
 * 实际是否上下排列：显式选择优先；[PairOrientation.AUTO] 跟随屏幕是否竖屏，
 * 但**画幅混搭**（一横幅一竖幅）时改左右。
 *
 * 纯函数，由 `PairOrientationTest` 直接判定；UI 只负责传参调用。
 *
 * @param referenceAspect 参考帧**内容**画幅（宽/高）；帧未就绪传 null（此时按屏幕形状定）
 * @param targetAspect 目标帧内容画幅；帧未就绪传 null
 */
internal fun resolvePairStacked(
    orientation: PairOrientation,
    portrait: Boolean,
    referenceAspect: Float?,
    targetAspect: Float?,
): Boolean = when (orientation) {
    PairOrientation.STACKED -> true
    PairOrientation.SIDE_BY_SIDE -> false
    PairOrientation.AUTO -> portrait && !isMixedAspect(referenceAspect, targetAspect)
}

/**
 * 两帧是否**画幅混搭**：一帧横幅（≥1）、一帧竖幅（<1）。
 *
 * 为什么按「横幅/竖幅」而不是按比值阈值：混搭的代价来自两行高度之和（横幅那行只有半宽高、
 * 竖幅那行接近 1.8 倍宽），只要一边是竖幅、另一边是横幅，上下堆就一定一大一小；
 * 同为横幅（16:9 配 4:3）或同为竖幅时，上下堆的两行长短接近，按屏幕形状排即可。
 *
 * 帧未就绪（null）或画幅非法（≤0）时不算混搭——没有可靠信息时退回屏幕形状判据。
 */
internal fun isMixedAspect(referenceAspect: Float?, targetAspect: Float?): Boolean {
    if (referenceAspect == null || targetAspect == null) return false
    if (referenceAspect <= 0f || targetAspect <= 0f) return false
    return (referenceAspect >= 1f) != (targetAspect >= 1f)
}

/**
 * 检查页对比层的高度（内容区宽度为 [width]）。
 *
 * 高度必须按对比层的**真实**几何算，三处历史缺陷都出在这一行：
 * 上下排列按单帧高算 → 第二帧底部被卡片裁掉；左右排列按单帧高算 → 画面下方留一条空底；
 * 并排按「共同画布」比例算 → 宽高比不同的那一帧多出整条黑边的高度（2026-10-02 用户报障）。
 *
 * @param referenceAspect 参考帧**内容**画幅（宽/高），见 `FramePair.referenceDisplayAspect`
 * @param targetAspect 目标帧内容画幅
 * @param canvasAspect 两帧共同画布比例（非并排的四种方式用；= 对齐后位图的比例）
 */
internal fun pairLayerHeight(
    width: Dp,
    mode: InspectionMode,
    stacked: Boolean,
    referenceAspect: Float,
    targetAspect: Float,
    canvasAspect: Float,
): Dp = when {
    mode != InspectionMode.SPLIT -> width / canvasAspect
    stacked -> width / referenceAspect + PairStackGap + width / targetAspect
    // 左右排列：两列各占半宽，行高取较高的一列
    else -> width / (2f * minOf(referenceAspect, targetAspect))
}

/**
 * 帧盒被可用高度夹住时，对比层要**整体等比缩小**的比例（上下与左右排列共用）。
 *
 * 两帧的"整层"自然高度（上下 = 两行之和 + 间隙；左右 = 较高的一列）超过画面区可用高度时，
 * 若让每帧各自适配，其中一帧会被单独压窄——两帧宽度不一致，横向就不可比了；按盒裁切则会把画面
 * 内容切掉。正确做法是把**整层**一起缩小：两帧保持同尺度、画面完整、相对几何完全不变。
 *
 * @return 乘到对比层上的缩放比；装得下时恒 1f
 */
internal fun pairLayerFitScale(neededHeight: Dp, availableHeight: Dp): Float =
    if (availableHeight <= 0.dp || neededHeight <= availableHeight) 1f
    else availableHeight.value / neededHeight.value

/**
 * 上下排列两帧之间的空隙。帧盒高度预算必须算上它（[pairLayerHeight] 里已含），
 * 否则第二帧底部会被卡片裁掉一条。`FrameInspectionImage` 与 `VideoPane` 共用本常量。
 */
internal val PairStackGap = 4.dp
