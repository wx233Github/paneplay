package com.example.videocompare.feature.compare

object VideoOverlayPolicy {
    /** 开关开启即显示视频标识与参数；播放中不隐藏，REF/CMP 标签常驻可随时点选。 */
    fun shouldShow(isEnabled: Boolean): Boolean = isEnabled

    /**
     * 「独立」标识的三态规则（2026-09-12 拍板）：它不再被并进视频标识开关——
     *  - 视频标识开：并入标识条那一行常显（不是跟着控件显隐）
     *  - 视频标识关：跟视频控件一起显隐（控件在才有）
     * 无独立标记时整枚不渲染。
     */
    fun shouldShowDetachedBadge(isEnabled: Boolean, detached: Boolean, controlsVisible: Boolean): Boolean =
        detached && (isEnabled || controlsVisible)

    /**
     * 顶部标识层的渲染判定（纯逻辑，可单测）。
     *
     * 背景：**只开性能条**时（视频标识关、该路独立、单路控件此时不可见），独立徽章原先
     * 不渲染——用户报「只有性能条时，视频独立徽章没有和显示性能条时并排」。
     * 三个开关是独立的，判定必须把它们都算进来，不能只看「视频标识」。
     */
    data class OverlayVisibility(
        /** 是否渲染标识/独立徽章容器 */
        val showBadge: Boolean,
        /** 徽章只报独立状态（省掉角色圆点与参数） */
        val markOnly: Boolean,
    ) {
        /**
         * 是否渲染**独立的一行**标识徽章。
         *
         * 「只开性能条」那一档（`markOnly`）不渲染本行：独立标记要**并入性能条同一行**
         * （真机报障「独立视频的徽章在只存在性能条的时候怎么没有并入」——截图里
         * 「独立」在 fps 胶囊上方单独占一行）。此时由 `PerformanceStrip(leadingDetached = true)`
         * 在首枚位置画出「独立」。
         */
        val badgeRowRendered: Boolean get() = showBadge && !markOnly
    }

    fun resolve(
        videoOverlayEnabled: Boolean,
        performanceOverlayEnabled: Boolean,
        detached: Boolean,
        controlsVisible: Boolean,
    ): OverlayVisibility {
        val badgeShown = shouldShow(videoOverlayEnabled)
        val detachedOnly = !badgeShown && shouldShowDetachedBadge(false, detached, controlsVisible)
        // 只有性能条陪同的那一档：徽章只报独立（不给角色/参数，避免凭空多出信息）
        val alongsidePerformance = performanceOverlayEnabled && detached
        return OverlayVisibility(
            showBadge = badgeShown || detachedOnly || alongsidePerformance,
            markOnly = alongsidePerformance && !badgeShown,
        )
    }
}
