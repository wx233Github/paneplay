package com.guanlan.compare.feature.compare

/**
 * 「播完显示重播」的判据（纯逻辑，可单测）。
 *
 * 背景：单路中央键早已有播完态（`CompareScreen.kt` 的 `isEnded -> Icons.Default.Replay`），
 * 但它整颗被 `AnimatedVisibility(visible = showSurfaceControls)` 包着，而 `showSurfaceControls`
 * 只认 `controlsVisible || tileFocused || tileHovered`——手机上既无 hover 也无焦点，
 * 播完后画面静止、没有任何入口把它唤出来，于是用户看不到重播。本对象负责把「播完」
 * 这个状态并进可见性判据。
 *
 * 与工具栏「自动重播」（autoReplay）的关系：开启时播完会自动回片头、没有停留态，
 * 此时🚫 不得显示重播钮——否则循环播放中画面会常挂一枚永远点不到的按钮。
 */
object ReplayEntryPolicy {

    /**
     * 是否因「本路已播完」而强制露出控制层（含中央那枚重播键与底部进度条）。
     *
     * 强制露出而非仅换图标：播完时若刚好处在控制层自动隐藏后，只换图标仍然看不见。
     * 附带收益是进度条一起出来，可以直接拖回某段重看，而不只能从头。
     */
    fun shouldRevealControlsOnEnded(isEnded: Boolean, autoReplay: Boolean): Boolean =
        isEnded && !autoReplay

    /**
     * 工具栏左固定键是否切到「重播全部」形态。
     *
     * 判据 must 与 `MainActivity.togglePlayback()` 里全播完分支的 `allEnded` 同源
     * （`players.take(selectedUris.size).all { STATE_ENDED }`）——否则会出现
     * 「按钮说重播、点下去却走起播」或反过来的错配。
     *
     * ⚠ `anySourcePlaying` 优先：播完态由位置循环汇聚，与播放态之间存在一拍延迟，
     * 两值理论上短暂同真（例如刚点重播那一拍）。此时按「在播」显示（暂停），
     * 否则按钮会在一瞬间说「重播全部」而实际已经在播。
     */
    fun isGlobalReplay(allEnded: Boolean, autoReplay: Boolean, anySourcePlaying: Boolean = false): Boolean =
        allEnded && !autoReplay && !anySourcePlaying

    /** 工具栏左固定键的文案（无障碍朗读与长按提示都用它）。 */
    fun globalPlayLabel(allEnded: Boolean, autoReplay: Boolean, anySourcePlaying: Boolean): String =
        when {
            anySourcePlaying -> "暂停全部"
            isGlobalReplay(allEnded, autoReplay, false) -> "重播全部"
            else -> "播放全部"
        }
}
