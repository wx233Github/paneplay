package com.paneplay.analysis

/**
 * **legacy（2026-10-01 起不再有用户可选档位）**：对齐恒为「朝高分辨率那一路自动对齐」
 * （[FrameAlignment.align]），本枚举仅剩两处用途：
 * 其一，`ComparisonSession.alignmentMode` 槽位（codec `offset+14`）的类型化写入值；
 * 其二，老存档/旧实现的语义留档。读取侧不据它做任何分支。
 */
enum class AlignmentMode(
    val allowsResize: Boolean,
    val displayName: String
) {
    STRICT(false, "严格对齐"),
    AUTOMATIC(true, "自动缩放对齐"),
}
