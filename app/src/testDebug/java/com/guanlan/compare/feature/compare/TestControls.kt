package com.guanlan.compare.feature.compare

import com.guanlan.compare.analysis.SeekPreviewFrames

/**
 * 测试专用的 `PerVideoControls` 构造助手。
 *
 * 为什么要有它：`PerVideoControls` 的 40 个字段在生产代码里**一律不带默认值**——这样
 * 「生产接线处漏传字段」会变成编译错误（亮度手势曾整整一个版本没接线，编译器因为默认值不响）。
 * 但测试只关心自己那一两项，写满 40 个字段是纯噪音。
 *
 * 纪律：默认值**只允许出现在这里**。生产代码（`app/src/main`）里出现任何字段默认值都是回归——
 * 那条约束由 `GesturePlumbingTest.perVideoControlsWiresEveryDeclaredField` 与编译器共同把守。
 *
 * 各参数默认值 = 去默认值之前 data class 的原默认值，语义不变。
 */
fun testControls(
    enabled: Boolean = true,
    isMuted: Boolean = false,
    holdSpeed: Float = 1f,
    holdActive: Boolean = false,
    holdSourceId: String? = null,
    brightness: Float = 1f,
    onBrightnessChange: (Float) -> Unit = {},
    markers: List<com.guanlan.compare.session.ObservationMarker> = emptyList(),
    loopStartMs: Long = -1L,
    loopEndMs: Long = -1L,
    onPlayPause: () -> Unit = {},
    isSourcePlaying: (String) -> Boolean = { _ -> false },
    onToggleSourcePlay: (String) -> Unit = { _ -> },
    isEnded: (String) -> Boolean = { _ -> false },
    autoReplay: Boolean = false,
    onSourceSeekCommit: (String, Long) -> Unit = { _, _ -> },
    onSourceSeekPreview: (String, Long) -> Unit = { _, _ -> },
    onSourceSeekStart: (String) -> Unit = { _ -> },
    onSourceSeekEnd: (String) -> Unit = { _ -> },
    onSourceSeekCancel: (String) -> Unit = { _ -> },
    sourceSeekPreviewFor: String? = null,
    sourceSeekPreview: SeekPreviewFrames? = null,
    sourcePositionMs: (String) -> Long = { _ -> 0L },
    sourceDurationMs: (String) -> Long = { _ -> 0L },
    onToggleMute: (String) -> Unit = { _ -> },
    isSourceMuted: (String) -> Boolean = { _ -> false },
    sourceVolume: (String) -> Int = { _ -> 100 },
    onSourceVolumeChange: (String, Int) -> Unit = { _, _ -> },
    sourceVolumeOpenFor: String? = null,
    onSourceVolumeOpenChange: (String?) -> Unit = {},
    onAddMarker: () -> Unit = {},
    onStep: (String, Long) -> Unit = { _, _ -> },
    stepFeedbackLabel: () -> String = { "" },
    onHoldStart: (String) -> Unit = { _ -> },
    onHoldEnd: (String) -> Unit = { _ -> },
    sourceSpeed: (String) -> Float = { _ -> 1f },
    onSourceSpeedChange: (String, Float) -> Unit = { _, _ -> },
    isSourceDetached: (String) -> Boolean = { _ -> false },
    onSourceDetach: (String) -> Unit = { _ -> },
    onSourceReattach: (String) -> Unit = { _ -> },
): PerVideoControls = PerVideoControls(
    enabled = enabled,
    isMuted = isMuted,
    holdSpeed = holdSpeed,
    holdActive = holdActive,
    holdSourceId = holdSourceId,
    brightness = brightness,
    onBrightnessChange = onBrightnessChange,
    markers = markers,
    loopStartMs = loopStartMs,
    loopEndMs = loopEndMs,
    onPlayPause = onPlayPause,
    isSourcePlaying = isSourcePlaying,
    onToggleSourcePlay = onToggleSourcePlay,
    isEnded = isEnded,
    autoReplay = autoReplay,
    onSourceSeekCommit = onSourceSeekCommit,
    onSourceSeekPreview = onSourceSeekPreview,
    onSourceSeekStart = onSourceSeekStart,
    onSourceSeekEnd = onSourceSeekEnd,
    onSourceSeekCancel = onSourceSeekCancel,
    sourceSeekPreviewFor = sourceSeekPreviewFor,
    sourceSeekPreview = sourceSeekPreview,
    sourcePositionMs = sourcePositionMs,
    sourceDurationMs = sourceDurationMs,
    onToggleMute = onToggleMute,
    isSourceMuted = isSourceMuted,
    sourceVolume = sourceVolume,
    onSourceVolumeChange = onSourceVolumeChange,
    sourceVolumeOpenFor = sourceVolumeOpenFor,
    onSourceVolumeOpenChange = onSourceVolumeOpenChange,
    onAddMarker = onAddMarker,
    onStep = onStep,
    stepFeedbackLabel = stepFeedbackLabel,
    onHoldStart = onHoldStart,
    onHoldEnd = onHoldEnd,
    sourceSpeed = sourceSpeed,
    onSourceSpeedChange = onSourceSpeedChange,
    isSourceDetached = isSourceDetached,
    onSourceDetach = onSourceDetach,
    onSourceReattach = onSourceReattach,
)
