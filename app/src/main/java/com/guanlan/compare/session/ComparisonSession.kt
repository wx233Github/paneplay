package com.guanlan.compare.session

data class ComparisonSession(
    val id: String = "",
    val name: String = "视频对比",
    val updatedAtMs: Long = System.currentTimeMillis(),
    val videoUris: List<String>,
    val referenceSource: String,
    /**
     * **单路出声**（只让某一路出声）的选择入口已于 2026-09-14 整体移除：
     * 工具栏/控制面板里那枚「音频源」下拉在 md3-live 重构时丢了消费点，`audioSource`
     * 与 `onAudioSourceChange` 在 CompareScreen 里只剩声明、零消费（死接线），
     * 而 coordinator 的音轨开关却仍按它把所有非选中路静音。
     *
     * 本字段**保留仅供 codec 位置索引**（与 [liveComparisonMode] 同理）：它位于编码
     * 第 5 位，删掉会让所有已存会话整体错位。恒写 "all"，读取后不参与任何逻辑，
     * 音轨渲染恒开（见 PlaybackCoordinator.applyAudioSelection）。
     *
     * 每路音量/每路静音是**另一条链**（[sourceVolumes]/[perSourceMuted]），仍然生效。
     */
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
    val videoOverlayEnabled: Boolean = false,
    /** 上次播放位置（每路，逻辑/独立皆按各自源位持久化）；「回到上次播放状态」恢复用 */
    val lastPositions: List<Long> = emptyList(),
    /** 上次独立(detached)的路 */
    val detachedSources: List<String> = emptyList(),
    /** 上次播放/暂停 */
    val lastPlaying: Boolean = false,
    /** 上次工具栏自动循环开关（随「回到上次播放状态」恢复，不单独跨会话残留） */
    val autoReplay: Boolean = false,
    /**
     * 工具栏功能项的显示与顺序，存 [com.guanlan.compare.feature.compare.ToolbarConfig.serialize] 的
     * 字符串形态。**刻意不存 ToolbarConfig 类型**：session 包对 UI 层零依赖是本项目的既有分层
     * 约束（`session`/`playback`/`analysis`/`media`/`diagnostics` 对 UI 的 import 均为 0），
     * 引一个 UI 类型进来就把这条破了。同 displayMode 存 `"SPLIT"` 字符串一个路子。
     */
    val toolbarConfig: String = "",
    /** 上次同步/异步档（循环语义随档位变化，恢复循环必须连同档位） */
    val asyncMode: Boolean = false,
    /**
     * 每路的**自定义名称**（按身份序号存，空串 = 未命名，回落文件名）。
     *
     * ⚠ 刻意与 `VideoMetadata.displayName` 分开：后者参与容器 MIME 判定
     * （`VideoContainerMime.preferFor` / `isVideoUri`），拿别名覆盖它会让 MPEG-TS
     * 预判失效（每次白费约 2.2 秒扫描）。别名只用于显示。
     */
    val videoNames: List<String> = emptyList(),
    /**
     * **显示顺序**（座位表）：`displayOrder[slot] = 身份序号`，恒为 `0 until 路数` 的排列；
     * 空表 = 自然顺序（老存档）。
     *
     * 为什么不直接重排 [videoUris]：全仓身份是 `"video-N"` 且由下标派生，
     * [sourceRoles]/[offsetsMs]/[sourceVolumes]/[sourceSpeeds]/[perSourceMuted]/
     * [detachedSources]/[lastPositions]/`markers[].sourceId`/`loops[].target`/
     * [referenceSource]/`analysisTarget` 全部按身份键；重排数组要求这 9 类状态同步置换，
     * 漏一处即静默错位（调音量作用到别的视频上）。座位表只多一层映射，身份不动。
     */
    val displayOrder: List<Int> = emptyList(),
)

data class ObservationMarker(
    val positionMs: Long,
    val label: String,
    val note: String = "",
    /** 绑定的路 id；空=全局标记（旧数据与检查页添加的检查笔记） */
    val sourceId: String = "",
)
