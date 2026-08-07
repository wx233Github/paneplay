package com.example.videocompare.feature.compare

/** 页面壳层布局：手机底部导航栏 / 宽屏侧栏（旧名 BOTTOM_CONTROLS / SIDE_CONTROLS） */
enum class WorkspaceLayout {
    MOBILE,
    DESKTOP;

    companion object {
        fun forWidth(widthDp: Int): WorkspaceLayout = if (widthDp >= 600) DESKTOP else MOBILE
    }
}
