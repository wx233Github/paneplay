package com.guanlan.compare.feature.compare

/**
 * 检查页的对比方式（互斥选择，一次只能看一种）。
 *
 * 「擦除（WIPE）」于 2026-10-01 移除：滑杆式对比在冻结帧上要额外拖一次才能看，
 * 实际使用率低；腾出的位置给 [DIFF]（逐像素绝对差，与「保存差异图」同一算法），
 * 差异图此前只能存到相册再看，页内看不到。老存档里的 `WIPE` 由
 * `MainActivity` 恢复会话时的 `runCatching { valueOf(...) }` 回落 [SPLIT]。
 *
 * 缩放不是对比方式（可与任一方式叠加），因此 1:1 放大走预览区手势，不占本枚举。
 */
enum class InspectionMode(val label: String) {
    SPLIT("并排"),
    BLINK("闪烁"),
    OVERLAY("叠加"),
    DIFF("差异图"),
    HEATMAP("热力图"),
}
