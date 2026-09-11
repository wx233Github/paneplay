package com.example.videocompare.session

data class ComparisonSession(
    val id: String = "",
    val name: String = "视频对比",
    val updatedAtMs: Long = System.currentTimeMillis(),
    val videoUris: List<String>,
    val referenceSource: String,
    val audioSource: String,
    val offsetsMs: List<Long>,
    val stepMs: Long,
    /** 逐帧模式步进帧数（codec 追加末尾，旧会话默认 1 帧） */
    val stepFrames: Int = 1,
    val audioVolumePercent: Long,
    val analysisTarget: String? = null,
    val sourceRoles: List<String> = emptyList(),
    val playbackSpeed: Float = 1f,
    val markers: List<ObservationMarker> = emptyList(),
    val frameStepMode: Boolean = false,
    val performanceOverlayEnabled: Boolean = false,
    val roi: List<Float>? = null,
    val inspectionMode: String = "SPLIT",
    val alignmentMode: String = "STRICT",
    val advancedMetricsExpanded: Boolean = false,
    val blinkIntervalMs: Long = 500L,
    val loopStartMs: Long = -1L,
    val loopEndMs: Long = -1L,
    /** 多循环预设列表（codec 30+）；旧会话的 loopStartMs/loopEndMs 在解码侧迁移为首项 */
    val loops: List<LoopRange> = emptyList(),
    val muted: Boolean = false,
    val displayMode: String = "SPLIT",
    /**
     * 实时播放的闪烁（同步播放/闪烁切换）2026-09-11 已删除，本字段保留**只为**不打乱
     * codec 的位置索引（后续字段都按 offset 取）：恒定 "SYNC"，无任何消费点。
     * 注意：检查页的闪烁是另一回事（InspectionSessionState.blinkIntervalMs + InspectionMode.BLINK），不在此列。
     */
    val liveComparisonMode: String = "SYNC",
    val sourceVolumes: List<Int> = emptyList(),
    val perSourceMuted: List<Boolean> = emptyList(),
    val sourceSpeeds: List<Float> = emptyList(),
    val videoOverlayEnabled: Boolean = true,
    /** 上次播放位置（每路，逻辑/独立皆按各自源位持久化）；「回到上次播放状态」恢复用 */
    val lastPositions: List<Long> = emptyList(),
    /** 上次独立(detached)的路 */
    val detachedSources: List<String> = emptyList(),
    /** 上次播放/暂停 */
    val lastPlaying: Boolean = false,
    /** 上次工具栏自动循环开关（随「回到上次播放状态」恢复，不单独跨会话残留） */
    val autoReplay: Boolean = false,
    /** 上次同步/异步档（循环语义随档位变化，恢复循环必须连同档位） */
    val asyncMode: Boolean = false,
)

data class ObservationMarker(
    val positionMs: Long,
    val label: String,
    val note: String = "",
    /** 绑定的路 id；空=全局标记（旧数据与检查页添加的检查笔记） */
    val sourceId: String = "",
)
