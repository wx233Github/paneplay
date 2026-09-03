package com.example.videocompare.feature.compare

/** 页面壳层布局：手机竖屏 / 短横屏（2×2 舞台+右置工具）/ 宽屏桌面（spacer 工具条+右锚面板） */
enum class WorkspaceLayout {
    MOBILE,
    SHORT_LANDSCAPE,
    DESKTOP;

    companion object {
        fun forWidth(widthDp: Int): WorkspaceLayout = if (widthDp >= 600) DESKTOP else MOBILE

        /** 基准断点：短横屏 = 横向且高≤600dp；宽屏 = 宽≥600dp 且非短横屏；其余手机竖屏 */
        fun resolve(widthDp: Int, heightDp: Int): WorkspaceLayout = when {
            widthDp > heightDp && heightDp <= 600 -> SHORT_LANDSCAPE
            widthDp >= 600 -> DESKTOP
            else -> MOBILE
        }
    }
}
