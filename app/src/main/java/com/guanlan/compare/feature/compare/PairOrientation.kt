package com.guanlan.compare.feature.compare

import androidx.compose.ui.unit.dp

/**
 * 检查页「并排」对比里参考帧与目标帧的摆放方向。
 *
 * 为什么默认是 [AUTO]：竖屏上下排列时每帧占满内容宽（像素面积约为左右排列的 4 倍），
 * 横屏上下排列两帧各只剩很窄一条、只有左右放得下——方向是被屏幕形状决定的，
 * 不该要求用户每次旋转后手动切一遍。显式选择（[STACKED]/[SIDE_BY_SIDE]）优先于 AUTO，
 * 留给竖构图、超宽幅这类需要人工覆盖的素材。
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
 * 实际是否上下排列：显式选择优先，[PairOrientation.AUTO] 跟随屏幕是否竖屏。
 *
 * 纯函数，由 `PairOrientationTest` 直接判定；UI 只负责传参调用。
 */
internal fun resolvePairStacked(orientation: PairOrientation, portrait: Boolean): Boolean = when (orientation) {
    PairOrientation.STACKED -> true
    PairOrientation.SIDE_BY_SIDE -> false
    PairOrientation.AUTO -> portrait
}

/**
 * 并排对比时帧盒高度相对单帧 16:9 的倍数：上下两行 = 2，左右两列 = 0.5，非并排 = 1。
 *
 * 帧盒高度（`CompareScreen.VideoPane` 的 `frameHeight`）必须按对比层的真实高度算：
 * 上下排列按单帧高算会把下半截裁掉，左右排列按单帧高算会在画面下方留一条空底。
 */
internal fun pairRowFactor(mode: InspectionMode, stacked: Boolean): Float = when {
    mode != InspectionMode.SPLIT -> 1f
    stacked -> 2f
    else -> 0.5f
}

/**
 * 上下排列两帧之间的空隙。帧盒高度预算必须算上它（[pairRowFactor] 只给倍数），
 * 否则第二帧底部会被卡片裁掉一条。`FrameInspectionImage` 与 `VideoPane` 共用本常量。
 */
internal val PairStackGap = 4.dp
