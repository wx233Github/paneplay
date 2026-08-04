package com.example.videocompare.analysis

enum class AlignmentMode(val allowsResize: Boolean, val displayName: String) {
    STRICT(false, "严格对齐"),
    AUTOMATIC(true, "自动缩放对齐"),
}
