package com.example.videocompare.feature.compare

enum class WorkspaceLayout {
    BOTTOM_CONTROLS,
    SIDE_CONTROLS;

    companion object {
        fun forWidth(widthDp: Int): WorkspaceLayout = if (widthDp >= 600) SIDE_CONTROLS else BOTTOM_CONTROLS
    }
}
