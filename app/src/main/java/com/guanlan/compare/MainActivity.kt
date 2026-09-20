package com.guanlan.compare

import android.content.Intent
import android.os.Environment
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import android.content.pm.ActivityInfo
import android.net.Uri
import android.provider.OpenableColumns
import android.os.Bundle
import android.os.Build
import android.os.SystemClock
import android.view.Display
import android.hardware.display.DisplayManager
import androidx.activity.ComponentActivity
import androidx.activity.BackEventCompat
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import android.content.ContentValues
import android.provider.MediaStore
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.MediaItem
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.video.VideoFrameMetadataListener
import com.guanlan.compare.feature.compare.CompareScreen
import com.guanlan.compare.feature.compare.ToolbarConfig
import com.guanlan.compare.feature.compare.ToolbarEditorDialog
import com.guanlan.compare.feature.compare.PerVideoControls
import com.guanlan.compare.feature.compare.CompareVideo
import com.guanlan.compare.feature.compare.ComparisonDisplayMode
import com.guanlan.compare.feature.compare.InspectionMode
import com.guanlan.compare.feature.compare.InspectionSessionState
import com.guanlan.compare.feature.home.HomeScreen
import com.guanlan.compare.analysis.FrameCapture
import com.guanlan.compare.analysis.FrameQualityAnalysis
import com.guanlan.compare.analysis.FramePair
import com.guanlan.compare.analysis.FramePairExtractor
import com.guanlan.compare.analysis.DifferenceFrameCapture
import com.guanlan.compare.analysis.DifferenceImageGenerator
import com.guanlan.compare.analysis.HeatmapGenerator
import com.guanlan.compare.analysis.SeekPreviewExtractor
import com.guanlan.compare.analysis.SeekPreviewFrames
import com.guanlan.compare.analysis.SeekPreviewFrame
import com.guanlan.compare.analysis.SeekPreviewCache
import com.guanlan.compare.analysis.SeekPreviewKey
import com.guanlan.compare.analysis.NormalizedRoi
import com.guanlan.compare.export.ObservationPngComposer
import com.guanlan.compare.export.ObservationEvidenceMetadata
import com.guanlan.compare.export.ObservationMetricSnapshot
import com.guanlan.compare.analysis.AnalysisOperation
import com.guanlan.compare.analysis.AnalysisTarget
import com.guanlan.compare.analysis.AlignmentMode
import com.guanlan.compare.playback.Media3PlayerController
import com.guanlan.compare.playback.DecoderInfo
import com.guanlan.compare.playback.DecoderMode
import com.guanlan.compare.playback.videoRenderersFactory
import com.guanlan.compare.playback.PlaybackAction
import com.guanlan.compare.playback.PlaybackCoordinator
import com.guanlan.compare.playback.FrameStepPolicy
import com.guanlan.compare.playback.StepMode
import com.guanlan.compare.playback.InspectionSettings
import com.guanlan.compare.playback.ReferenceTimeline
import com.guanlan.compare.playback.ReferencePosition
import com.guanlan.compare.playback.PlaybackTelemetry
import com.guanlan.compare.playback.PlaybackPerformanceTracker
import com.guanlan.compare.playback.PerformanceSessionState
import com.guanlan.compare.playback.PerformanceSample
import com.guanlan.compare.playback.SyncTelemetry
import com.guanlan.compare.playback.SyncTelemetryCalculator
import com.guanlan.compare.playback.SourceRole
import com.guanlan.compare.playback.SourceRolePolicy
import com.guanlan.compare.selection.VideoSelection
import androidx.compose.material3.MaterialTheme
import com.guanlan.compare.ui.theme.SettingsScreen
import com.guanlan.compare.ui.theme.VideoCompareTheme
import com.guanlan.compare.ui.theme.ToneSeed
import com.guanlan.compare.ui.theme.ThemeMode
import com.guanlan.compare.feedback.MarkerFeedback
import com.guanlan.compare.session.ComparisonSession
import com.guanlan.compare.session.ComparisonSessionStore
import com.guanlan.compare.session.LoopRange
import com.guanlan.compare.session.ObservationMarker
import com.guanlan.compare.session.SessionRestorePolicy
import com.guanlan.compare.navigation.PredictiveBackMotion
import com.guanlan.compare.navigation.AppDestination
import com.guanlan.compare.navigation.WorkspaceNavigation
import com.guanlan.compare.navigation.WorkspaceDestination
import com.guanlan.compare.media.VideoMetadata
import com.guanlan.compare.media.VideoMetadataReader
import com.guanlan.compare.media.VideoMetadataLabel
import com.guanlan.compare.media.VideoPlaybackProfile
import com.guanlan.compare.media.VideoContainerMime
import com.guanlan.compare.playback.VideoDynamicRange
import com.guanlan.compare.playback.VideoPlaybackDecision
import com.guanlan.compare.playback.VideoPlaybackDecisionPolicy
import com.guanlan.compare.session.SessionPresentation
import com.guanlan.compare.session.SessionUriAccess
import com.guanlan.compare.feedback.OperationFeedback
import com.guanlan.compare.diagnostics.CrashReporter
import com.guanlan.compare.diagnostics.RuntimeLog
import kotlinx.coroutines.Job
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.collect

@OptIn(ExperimentalMaterial3Api::class)
class MainActivity : ComponentActivity() {
    override fun onResume() {
        super.onResume()
        applyRequestedMaxRefreshRate()
    }

    /**
     * 请求窗口按显示最高刷新率出帧。
     *
     * 真机实测：播放中不触碰屏幕时显示稳定在你 60Hz（`frame` 行连续 12 个窗口
     * `ui=60fps p50=p90=p99=max=16`），手指一碰立刻回到 120Hz——系统的
     * 视频/省电逻辑在降频。降频本身不代表卡，但它让「手指刚落下 / 面板刚开始展开」
     * 那几十毫秒处在 60Hz 且要等模式切换，观感就是用户说的「与手机刷新率不匹配」。
     *
     * 用 `View.setRequestedFrameRate`（API 34+）而不是 `preferredDisplayModeId`：
     * 后者是强制选模式，会抢掉 HDR 播放需要的模式选择（本项目要播 HDR/杜比视界）；
     * 前者只是参与模式选择的帧率投票，不影响 HDR 路径。
     */
    private fun applyRequestedMaxRefreshRate() {
        if (android.os.Build.VERSION.SDK_INT < 34) return
        val display = getSystemService(android.hardware.display.DisplayManager::class.java)
            ?.getDisplay(android.view.Display.DEFAULT_DISPLAY) ?: return
        val maxRate = display.supportedRefreshRates.maxOrNull() ?: return
        if (maxRate <= 1f) return
        val ok = runCatching {
            window.decorView.setRequestedFrameRate(maxRate)
        }.isSuccess
        // 同时记**实际**刷新率：只记请求值会得出「投过票就没事了」的错误结论。
        // 真机 2210/2253 日志：连投 33 拍 requested=120Hz ok=true，actual 仍是 60Hz——
        // LTPO 只在有触摸/内容变化时升到 120，播放这种静态内容天然停在 60（参考图刷新率
        // 选择也看不到 120Hz 选项）。这是系统行为，不是应用能改的；
        // 结论：不再追求 120Hz，把读数留着以便区分「系统降频」与「应用卡」。
        val actual = display.refreshRate
        RuntimeLog.log("display: requested=${maxRate}Hz actual=${"%.0f".format(actual)}Hz ok=$ok")
    }

    /**
     * 无障碍/内容捕获开关快照（诊断）。
     *
     * 真机日志里滑动期间 20~40% 主线程样本落在「跨图层坐标查询」链
     * （`updateMatrix ⟸ LayoutCoordinates.localBoundingBoxOf / SemanticsNode.getTouchBoundsInRoot / boundsInWindow`）。
     * 这类查询的发起者只可能是有界面的系统消费者：Compose 语义机器（无障碍、内容捕获、滚动捕获）
     * 与我们自己的 onGloballyPositioned。前者整体挂在 `AccessibilityManager.isEnabled` 之后，
     * 开关状态决定该往哪边查，而日志此前从未记录过它——这一行就是判据。
     */
    private fun logAccessibilityState() {
        val am = getSystemService(android.view.accessibility.AccessibilityManager::class.java)
        val services = am?.getEnabledAccessibilityServiceList(
            android.accessibilityservice.AccessibilityServiceInfo.FEEDBACK_ALL_MASK,
        )?.joinToString(",") { it.resolveInfo?.serviceInfo?.name ?: "?" } ?: ""
        val contentCapture = getSystemService(android.view.contentcapture.ContentCaptureManager::class.java)
            ?.isContentCaptureEnabled == true
        RuntimeLog.log(
            "a11y: enabled=${am?.isEnabled == true} " +
                "touchExploration=${am?.isTouchExplorationEnabled == true} " +
                "contentCapture=$contentCapture services=[$services]",
        )
    }

    private companion object {
        private const val REFERENCE_STEP_KEY = "reference"

        /** 分享导出的临时目录（cacheDir 下） */

        /** 默认长按速度（×）：2x 起步，兼顾多路解码余量（过高倍率多路会撞解码墙） */
        private const val DEFAULT_HOLD_SPEED = 2f
        /** 后退回看跳幅系数：跳幅 = holdSpeed × BACK_SEEK_MS_PER_SPEED */
        private const val BACK_SEEK_MS_PER_SPEED = 400L
        const val VIDEO_URIS_KEY = "video_uris"
        const val ORIENTATION_KEY = "screen_orientation"
        const val POSITION_KEY = "logical_position"
        const val REFERENCE_SOURCE_KEY = "reference_source"
        const val OFFSET_VALUES_KEY = "offset_values"
        const val STEP_MS_KEY = "step_ms"
        const val MUTED_KEY = "muted"
        const val AUDIO_VOLUME_KEY = "audio_volume"
        const val VIDEO_OVERLAY_KEY = "video_overlay"
        const val PERFORMANCE_OVERLAY_KEY = "performance_overlay"
        const val DISPLAY_MODE_KEY = "display_mode"
        const val DESTINATION_KEY = "app_destination"
        const val ANALYSIS_TARGET_KEY = "analysis_target"
        const val STALL_THRESHOLD_MS = 1_500L

        /**
         * 持续缓冲多久才算「该路自己跟不上」。缓冲过的路本该等它自己恢复——
         * 原先一被纠偏 reseek 就回 READY → 降级被立即撤销 → 下一秒再降级，
         * 65 秒里 reseek 12 次、降级反复翻转，该路全程缓冲（真机 2154 日志）。
         */
        const val SEEK_RESUME_TIMEOUT_MS = 1_500L
        const val TELEMETRY_UPDATE_INTERVAL_MS = 500L
        const val RESUME_LAST_STATE_KEY = "resume_last_state"
        const val PREDICTIVE_BACK_KEY = "predictive_back"

        /** 色调三键：固定色调名 / 自定义色（`0xRRGGBB`，缺省 = -1 表示未选）/ 色板（逗号分隔的 hex）。
         * 旧的 `app_palette` 键不再读取（旧存档静默回落默认色）。 */
        const val TONE_SEED_KEY = "tone_seed"
        const val TONE_CUSTOM_KEY = "tone_custom"
        const val TONE_PALETTE_KEY = "tone_palette"
        /** 「回到上次播放状态」最小有效位置：低于此值视为初始态不恢复/不提示 */
        const val RESUME_MIN_POSITION_MS = 3_000L
    }

    private val players = mutableListOf<ExoPlayer>()
    private lateinit var coordinator: PlaybackCoordinator
    private lateinit var sessionStore: ComparisonSessionStore
    private lateinit var crashReporter: CrashReporter
    private val selectedUris = mutableStateListOf<Uri>()
    /** 删除标记撤销（D-08）：暂存被删标记与位置，Snackbar 动作或过期时清理。 */
    private var markerUndoPending by mutableStateOf<Pair<Int, com.guanlan.compare.session.ObservationMarker>?>(null)
    private val offsetsMs = mutableStateMapOf<String, Long>()
    private val videoMetadata = mutableStateMapOf<String, VideoMetadata>()
    private val playbackTelemetry = mutableStateMapOf<String, PlaybackTelemetry>()
    private val syncTelemetry = mutableStateMapOf<String, SyncTelemetry>()
    private val liveBitrateBps = mutableStateMapOf<String, Long>()

    /**
     * 已在飞（IO 线程正读文件大小）的码率请求。
     *
     * 不是状态、不该触发重组，所以是普通 set —— 它只挡「READY 反复触发 → 重复派发 IO」。
     */
    private val bitrateInFlight = HashSet<String>()
    private val readyStates = mutableStateMapOf<String, Boolean>()
    private val blockedStates = mutableStateMapOf<String, String>()
    private val renderTrackers = mutableMapOf<String, PlaybackPerformanceTracker>()
    private var isPlayingState by mutableStateOf(false)

    /**
     * 任一路在播的可观察镜像。
     *
     * 工具条的隐藏与播放图标要读「实际有没有路在播」而不是 [isPlaying] 意图位：异步档可以逐路起播
     * （`isPlaying` 仍为 false → 工具条永不隐藏）也可以逐路暂停到一路不剩（意图位不变 → 图标不联动）。
     *
     * 不能直接读 `coordinator.anySourcePlaying()`：那是播放器原始状态，**不产生重组订阅**，
     * 逐路播放/暂停不会刷新 UI（本项目踩过同一坑：`holdStepActive` 读它不触发重组，
     * 长按徽章能显示纯靠位置循环每 50ms 顺带重组）。
     *
     * 刷新点：位置循环每拍汇聚一次——覆盖所有触发路径（双击/单路键/自动重播/自动暂停），
     * 无需在十几处入口逐个记着同步。仅值变化时写入，避免 50ms 一次多余重组。
     */
    private var anySourcePlayingState by mutableStateOf(false)
    /**
     * 已播完的路（`STATE_ENDED`）汇聚，判据见 [anySourcePlayingState] 注释：裸 ExoPlayer 状态
     * 不产生重组订阅，逐路播完不会刷新 UI。位置循环每拍读一次、仅变化时写 state。
     *
     * 用途：「播完显示重播」的判据。不能直接读 `coordinator.isSourceEnded`——它只是
     * `playersById[id].isEnded` 的转发（PlaybackCoordinator.kt:782），读它不订阅任何 state，
     * 播完这个事件就驱动不了重组，按钮永远不出现。
     */
    private var endedSourcesState by mutableStateOf<Set<String>>(emptySet())
    /**
     * 全部活动路是否都已播完（工具栏左固定键据此把「播放全部」切成「重播全部」）。
     *
     * 与 [endedSourcesState] 分开：后者只统计可播路（供单格重播判定），本值按
     * `players.take(selectedUris.size)` 全体判——降级路也算，与 `togglePlayback()` 里
     * 的 `allEnded`（MainActivity.kt 全播完分支）保持同一判据，避免按钮说重播、点下去却起播。
     */
    private var allSourcesEndedState by mutableStateOf(false)
    private var logicalPositionState by mutableStateOf(0L)
    private var sourceSeekPreview by mutableStateOf<SeekPreviewFrames?>(null)
    private var currentSessionName by mutableStateOf("")
    private var showSourceSeekPreview by mutableStateOf(false)
    /** 当前拖动预览归属的路；null=无拖动。 */
    private var sourceSeekPreviewSource by mutableStateOf<String?>(null)
    private var seekPreviewJob: Job? = null
    private var seekPreviewRequestId = 0L
    private var seekGestureId = 0L
    private val seekPreviewCache = SeekPreviewCache()
    private val seekPreviewRequests = Channel<SeekPreviewRequest>(Channel.CONFLATED)
    private var seekPreviewSession: SeekPreviewExtractor.Session? = null
    private var seekPreviewSessionKey: String? = null
    private var durationMs by mutableLongStateOf(0L)
    private var referenceSource: String
        get() = inspectionSession.referenceSource
        set(value) {
            inspectionSession = inspectionSession.copy(referenceSource = value)
        }
    private var isMuted by mutableStateOf(false)
    private val sourceVolumes = mutableStateMapOf<String, Int>()
    /** 单路音量条页面级互斥：同一时间最多一个 tile 展开（null=全收起，界面态不持久化）。 */
    private var sourceVolumeOpenFor by mutableStateOf<String?>(null)
    /** 检查页强制关闭画面覆盖：暂存进页前状态，返回播放器时恢复 */
    private var overlayStateBeforeInspect: Pair<Boolean, Boolean>? = null
    /** 进检查页前是否在播：返回播放器时自动恢复 */
    private var wasPlayingBeforeInspect = false
    /**
     * 工具条同步/异步作用域（不持久化，重进默认同步）：
     * 同步档所有单路操作转发全局（拖进度条=全局 seek、步进=全局步进、调速=全局速度）；
     * 异步档操作仅本路（detach，位置/速度独立，纠偏不拉）。
     */
    private var allSourcesAsync by mutableStateOf(false)
    /** 多循环预设（持久化）；激活项属界面状态，重进默认不循环 */
    private var loopRanges by mutableStateOf<List<LoopRange>>(emptyList())
    private var activeLoopIndex by mutableStateOf(-1)
    private var loopDraftStartMs by mutableLongStateOf(-1L)
    private var loopDraftEndMs by mutableLongStateOf(-1L)
    /** 控制面板内嵌反馈行：Snackbar 被面板 Sheet 遮挡，同步/循环等面板内操作反馈都走这里 */
    /** 面板反馈统一写入：不带撤销动作的反馈会作废未消费的撤销暂存 */
    private fun setPanelMessage(message: String?, action: String? = null) {
        panelMessage = message
        panelMessageAction = action
        if (action == null) pendingLoopUndo = null
    }

    /** 面板反馈行「撤销」：恢复最近一次删除的循环预设，并清掉撤销态 */
    private fun undoPanelAction() {
        pendingLoopUndo?.invoke()
        pendingLoopUndo = null
        setPanelMessage("已恢复")
    }

    /** 控制面板内嵌反馈行：Snackbar 被面板 Sheet 遮挡，同步/循环等面板内操作反馈都走这里 */
    private var panelMessage by mutableStateOf<String?>(null)
    /** 面板反馈行动作标签（如「撤销」），null = 无动作 */
    private var panelMessageAction by mutableStateOf<String?>(null)
    /** 删除循环的撤销暂存：index 到 item；清除反馈行时真丢 */
    private var pendingLoopUndo: (() -> Unit)? = null

    /** 当前激活的循环区间；null=未循环。手动进入/退出，回跳只作用于同步路。 */
    private val activeLoopRange: LoopRange?
        get() = activeLoopIndex.takeIf { it in loopRanges.indices }?.let { loopRanges[it] }
    private val sourceMutedSources = mutableStateMapOf<String, Boolean>()
    /** 每路独立速度覆盖（用户拍板：速度单路化）；无覆盖时跟随全局速度。 */
    private val sourceSpeeds = mutableMapOf<String, Float>()
    private var screenBrightness by mutableFloatStateOf(1f)

    /** window.attributes 上次写入时刻：手势拖动每帧回调，靠时间节流避免每帧 IPC。 */
    private var lastBrightnessWriteAtMs = 0L
    private var stepMs by mutableLongStateOf(5_000L)
    private var stepFrames by mutableStateOf(1)
    private var stepMode by mutableStateOf(StepMode.TIME)
    private var audioVolumePercent by mutableLongStateOf(100L)
    private var playbackSpeed by mutableStateOf(1f)
    /** 长按快进速度（×）：前进=变速倍率，后退=回看跳幅；全局偏好持久化 */
    private var holdSpeed by mutableFloatStateOf(DEFAULT_HOLD_SPEED)

    /** A-B 循环：起点/终点，-1 表示未设置；两者都有效且 end > start 时循环触发 */
    private var videoResizeMode by mutableIntStateOf(AspectRatioFrameLayout.RESIZE_MODE_FIT)
    /** 方向偏好（D-06：不进会话文件，仅运行期/重建期保持），供 popover 选中态显示 */
    private var screenOrientationPref by mutableIntStateOf(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED)

    /** 方向偏好统一写入：状态 + 实际方向 + SharedPreferences（设置页三选项与工具条快切共用） */
    private fun persistHoldSpeed() {
        getPreferences(MODE_PRIVATE).edit().putFloat("hold_speed", holdSpeed).apply()
    }

    /** 音量偏好节流落盘：手势拖动期间每帧回调，不能每帧全量写盘。 */
    private val volumePersistJob = mutableStateOf<kotlinx.coroutines.Job?>(null)

    private fun scheduleVolumePersist() {
        volumePersistJob.value?.cancel()
        val id = selectedUris.joinToString("|")
        volumePersistJob.value = lifecycleScope.launch {
            kotlinx.coroutines.delay(400)
            if (id == selectedUris.joinToString("|")) saveSession()
        }
    }

    /** 手势偏好落盘（全局偏好，与解码方式同库；不随会话存档走）。 */
    private fun saveGestureSettings(s: com.guanlan.compare.playback.GestureSettings) {
        val g = com.guanlan.compare.playback.GestureSettings
        getPreferences(MODE_PRIVATE).edit()
            .putBoolean(g.PREF_KEY_VOLUME, s.volumeEnabled)
            .putBoolean(g.PREF_KEY_BRIGHTNESS, s.brightnessEnabled)
            .putBoolean(g.PREF_KEY_REMEMBER_BRIGHTNESS, s.rememberBrightness)
            .putBoolean(g.PREF_KEY_SEEK, s.seekEnabled)
            .putBoolean(g.PREF_KEY_PINCH, s.pinchZoomEnabled)
            .putBoolean(g.PREF_KEY_DOUBLE_SEEK, s.doubleTapSeekEnabled)
            .putLong(g.PREF_KEY_DOUBLE_SEEK_MS, s.doubleTapSeekMs)
            .putBoolean(g.PREF_KEY_DOUBLE_PLAY, s.doubleTapPlayEnabled)
            .apply()
    }

    /**
     * 屏幕亮度写入（工具栏亮度弹层与视频表面亮度手势共用）。
     *
     * 写 `window.attributes` 是一次 Binder IPC，手势每帧回调不能每帧写。按**时间**节流
     * （约 60fps 的 1/4），不是按变化量：按 1% 去重时拖到 90% 附近会「跨不过 1% 就不写」，
     * 数值在段内来回摆动、观感像卡住（真机报障「亮度条只在 90% 多来回摆动」）。
     */
    private fun applyBrightness(v: Float) {
        screenBrightness = v
        val nowMs = SystemClock.elapsedRealtime()
        if (nowMs - lastBrightnessWriteAtMs >= 16L) {
            lastBrightnessWriteAtMs = nowMs
            window.attributes = window.attributes.apply { this.screenBrightness = v }
        }
    }

    private fun setOrientationPref(orientation: Int) {
        screenOrientationPref = orientation
        applyOrientation()
        getPreferences(MODE_PRIVATE).edit().putInt("screen_orientation", orientation).apply()
    }

    /**
     * 屏幕方向唯一出口：项目库在手机上恒竖屏，其余页面听设置里的偏好。
     *
     * 为什么项目库要强制竖屏：它是一列纵向列表，横屏下卡片被拉成宽条、缩略图与标题都变形，
     * 而且它是会话入口——用户从横屏播放页按返回时，如果项目库跟着横着，就得再手动转回来。
     * 只在**手机**（最小宽度 < 600dp）强制：平板上项目库横屏是正常用法。
     *
     * ⚠ 工具条的方向键（[onToggleScreenOrientation]）不写偏好、直接改 `requestedOrientation`，
     * 是有意的临时直切；本函数只在**换页**与**改偏好**时调用，不会把它冲掉。
     */
    /**
     * 应用屏幕方向。
     *
     * [forDestination] 默认当前目的地；预测返回**提交**时要提前传目标页：
     * 那时 `appDestination` 还是离场页（页面正在飞出，不能提前换），但用户已经提交离场，
     * 转屏请求可以立刻发（真机日志：等 450ms 飞出动画跑完才转 = 用户报的「还是要等一下」）。
     */
    private fun applyOrientation(forDestination: AppDestination = appDestination) {
        val isPhone = resources.configuration.smallestScreenWidthDp < 600
        val desired = if (isPhone && forDestination == AppDestination.PROJECTS) {
            android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
        } else {
            screenOrientationPref
        }
        if (requestedOrientation != desired) requestedOrientation = desired
    }
    private var sourceRoles by mutableStateOf(SourceRolePolicy.defaults(0))
    private var analysisMessage by mutableStateOf<String?>(null)
    private var analysisMetricSnapshot by mutableStateOf<ObservationMetricSnapshot?>(null)
    private var statusMessage by mutableStateOf<String?>(null)
    private var inspectionSession by mutableStateOf(
        InspectionSessionState(referenceSource = "video-0", analysisTargetSource = null),
    )
    private var isFrameOperationRunning by mutableStateOf(false)
    private var overlayOpacity by mutableLongStateOf(50L)
    private var wipePosition by mutableLongStateOf(50L)
    private var frameInspectionPair by mutableStateOf<FramePair?>(null)
    private var frameInspectionPositionMs by mutableLongStateOf(0L)
    private var inspectionPositionMs by mutableLongStateOf(0L)
    private var isVideoOverlayEnabled by mutableStateOf(false)
    private var performanceOverlayEnabled by mutableStateOf(false)

    /** 视频表面手势开关（全局偏好，与解码方式/主题同库） */
    private var gestureSettings by mutableStateOf(com.guanlan.compare.playback.GestureSettings())
    private val performanceStates = mutableStateMapOf<String, PerformanceSessionState>()
    private var playableSourceIds: Set<String> = emptySet()
    private var activeOperation by mutableStateOf<OperationFeedback?>(null)
    private val markers = mutableStateListOf<ObservationMarker>()
    private var themeMode by mutableStateOf(ThemeMode.SYSTEM)
    private var toneSeed by mutableStateOf(ToneSeed.DEFAULT)
    /** 非 null = 当前生效的是自定义色（与 [toneSeed] 互斥，选中态由它俩共同决定）。 */
    private var customSeed by mutableStateOf<Int?>(null)
    /** 用户加过的自定义色板（`0xRRGGBB`，不含 alpha）。 */
    private var tonePalette by mutableStateOf<List<Int>>(emptyList())
    private var decoderMode by mutableStateOf(DecoderMode.HARDWARE)
    private var displayMode by mutableStateOf(ComparisonDisplayMode.SPLIT)
    private var appDestination by mutableStateOf(AppDestination.PROJECTS)

    /**
     * 设置整屏页是否打开。
     *
     * 由 MainActivity 顶层持有：它是**两个入口（项目库 / 对比页）共用的唯一开关**；
     * 设置页本身渲染在两层页面之上的顶层覆盖层里（不是 Dialog，也不进 AppDestination）——
     * 底层页面常驻组合、`PlayerView` 表面不搬迁（仓库硬约束：🚫 不上 NavHost）。
     */
    private var settingsOpen by mutableStateOf(false)

    /**
     * 设置页预测返回的两个进度量（与页面级 `predictiveProgress`/`predictiveFling` 同源，
     * 但**不复用**：两者可以同时处于非零（设置页开着时底下的页面也在动画），共用会让
     * 「设置飞出去了、底下的播放器也跟着变形」）。
     */
    private val settingsPredictiveProgress = androidx.compose.runtime.mutableFloatStateOf(0f)
    private val settingsPredictiveFling = androidx.compose.runtime.mutableFloatStateOf(0f)

    /** 进设置页前是否在播放（关页后按这个恢复；见 openSettings/closeSettings）。 */
    private var settingsResumePlayback = false
    private var controlDrawerOpen by mutableStateOf(false)
    private var sessionRevision by mutableStateOf(0)
    private var positionJob: Job? = null
    private var mediaLoadJob: Job? = null
    private var restorePositionJob: Job? = null
    private var isRestoringSession = false
    /** 设置→回到上次播放状态开关 */
    private var resumeLastState by mutableStateOf(false)
    /** 设置→返回预测开关（默认关闭） */
    private var predictiveBackEnabled by mutableStateOf(false)
    /** 逐帧进度：只存不组合——写入只会重跑 graphicsLayer，不会再重组整页（流畅度根源） */
    private val predictiveProgress = androidx.compose.runtime.mutableFloatStateOf(0f)
    /** 提交段 fling 进度（0→1）：飞出+淡出，走 graphicsLayer，完成时才真正换页（拆卸不可见） */
    private val predictiveFling = androidx.compose.runtime.mutableFloatStateOf(0f)
    /** 粗粒度开关：手势进行中与否（驱动父页挂载），一次手势只翻转两次 */
    private var predictiveFlipOn by mutableStateOf(false)

    /**
     * 本轮手势的**离场页**（进度首次 >0 时定性）：变换只认它，不认「当前 page」。
     * 否则导航完成后、复位之前那几帧里，刚上台的页面会读到手势残留的 progress 被错变换。
     */
    private var predictiveClosingDest by mutableStateOf(AppDestination.PROJECTS)

    /**
     * 「进入播放页/检查页」的入场进度（1=完全在屏外右侧，0=完全就位）。
     *
     * 与 [predictiveProgress] 分开持有：那个是返回预测状态机驱动的（手势 + 提交 + 复位配对），
     * 复用它会让两套状态互相复位。这里只由 [beginEntryAnimation] 驱动一次，纯入场用。
     */
    private val entryProgress = androidx.compose.runtime.mutableFloatStateOf(0f)

    /**
     * 入场「图层是否已挂」的**布尔**开关（组合期唯一读的量）。
     *
     * ⚠ 不能让 `CompareScreen` 在组合期读 [entryProgress]（浮点）：那等于动画每帧
     * 重组整个 CompareScreen —— 真机日志实测进入播放页时
     * `frame ui=98fps p99=33 max=107 slow=24/246`（慢帧 24 次），
     * 而同文件的设计铁律正是「逐帧进度只在 graphicsLayer 绘制期读，不参与组合」。
     * 这里只在动画起止各翻转一次：起手 true（挂图层）、结束 false（卸掉，静置零成本）。
     */
    private var entryActive by mutableStateOf(false)

    /** 进入动画的句柄（进位动画的唯一持有者，见 [beginEntryAnimation]）。 */
    private var entryAnim: android.animation.ValueAnimator? = null

    /**
     * 起「进入播放页」的入场动画：从右缘整屏滑入。
     *
     * ⚠ 本函数必须**同时**做两件事：① 立刻把进度置到起点（1 = 页面在整屏外）；
     * ② **自己持有把进度动画回 0 的那只 `ValueAnimator`**。
     *
     * 只剩 ① 是本项目踩过的机型级事故：曾为了「不闪一帧」在改 `appDestination` 的同拍调用本
     * 函数，却把动画本体留在 `LaunchedEffect(appDestination)` 里，于是有两处各起一个动画；
     * 随后又为「只留一个写者」把 `LaunchedEffect` 里那份删掉，**却忘了把动画搬进来** ——
     * 结果进度被永久钉在 1（页面停在屏外），且因为 `appDestination` 已是 COMPARE、
     * `enteringFromAnotherPage` 恒 false，再点也救不回来。真机症状 = 「直接进不去播放页了」，
     * 日志证据 = `flip: enter start` 有、`enter end` 一次都没有。
     *
     * 「置起点」与「动画回就位」是一件事的两半，必须同一个持有者，任何一半单独存在都是缺陷。
     * 取值与曲线复用 [com.guanlan.compare.navigation.PredictiveBackMotion]（与设置页进场、
     * 子页点击进入同一条曲线），不另造。
     */
    private fun beginEntryAnimation() {
        // ⚠ 顺序不能反：cancel 会触发旧动画的 onAnimationEnd（把进度归 0、卸图层），
        // 所以必须**先 cancel 再置起点**；反过来写会被那一下归零抹掉起点，
        // 表现就变成「没有进入动画」（或从半路开始滑）。
        entryAnim?.cancel()
        entryProgress.floatValue = 1f
        entryActive = true
        // 归入 flip: 族（与 fling/settle/commit/reset 同前缀）：用户报「进入播放页动画卡顿」，
        // 下次日志里这两行的时间戳就是动画区间，直接与 `frame ... | workspace` 的
        // 慢帧数/最慢帧对齐，不必再靠「哪个窗口慢」反推。
        // ⚠ 首行必须**同时**出现在同一份日志里（见上面注释：只有 start 没有 end = 回归）。
        RuntimeLog.log(
            "flip: enter start dur=${com.guanlan.compare.navigation.PredictiveBackMotion.ENTER_DURATION_MS}ms",
        )
        entryAnim = android.animation.ValueAnimator.ofFloat(1f, 0f).apply {
            duration = com.guanlan.compare.navigation.PredictiveBackMotion.ENTER_DURATION_MS
            interpolator = com.guanlan.compare.navigation.PredictiveBackMotion.enterInterpolator()
            addUpdateListener { entryProgress.floatValue = it.animatedValue as Float }
            // ⚠ Android 在 cancel 之后**仍会**调 onAnimationEnd，所以「被打断的动画」也会走到下头。
            // 用 cancelled 把两者分开：`enter end` 必须**只**代表「真的跑完了」，
            // 否则「start / end 成对」这条判断（本项目的回归探针）会被重入时的假 end 蒙过去。
            // 归位与卸图层两件事无论如何都要做（重入时调用方也会再置起点，幂等）。
            var cancelled = false
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationCancel(animation: android.animation.Animator) {
                    cancelled = true
                }

                override fun onAnimationEnd(animation: android.animation.Animator) {
                    entryProgress.floatValue = 0f
                    entryActive = false
                    if (!cancelled) RuntimeLog.log("flip: enter end")
                }
            })
            start()
        }
    }

    /**
     * 设置页的**进场**进度（1 = 整屏在右缘之外，0 = 就位）。与离场用的
     * [settingsPredictiveProgress] 分开持有：那个由手势/提交/复位配对驱动，
     * 复用它会让两套状态互相复位（二级页那对也是同样理由）。
     */
    private val settingsEntryProgress = androidx.compose.runtime.mutableFloatStateOf(1f)

    /** 进场图层是否已挂（组合期只读它；浮点值只在 graphicsLayer 绘制期读）。 */
    private var settingsEntryActive by mutableStateOf(false)
    private var settingsEntryAnim: android.animation.ValueAnimator? = null

    /**
     * 打开设置页的进场动画：从右缘整屏滑入。
     *
     * 取值与曲线直接复用 [com.guanlan.compare.navigation.PredictiveBackMotion]：
     * 「点进子页」那套（`slideInHorizontally(initialOffsetX = { it })` + 420ms 减速）
     * 是本项目已定的动画语言，设置页作为同级整屏页不该另起一条曲线。
     * 原先只靠 `AnimatedVisibility` 的默认淡入，在 4 路视频之上读起来像「突然盖上来」。
     *
     * ⚠ 与 `openSettings()` 里那处「作废在跑的关页补间」是两件事：关页补间写的是
     * `settingsPredictiveProgress`，这里写的是 `settingsEntryProgress`（互不干扰）。
     */
    private fun beginSettingsEntryAnimation() {
        settingsEntryAnim?.cancel()
        settingsEntryProgress.floatValue = 1f
        settingsEntryActive = true
        settingsEntryAnim = android.animation.ValueAnimator.ofFloat(1f, 0f).apply {
            duration = com.guanlan.compare.navigation.PredictiveBackMotion.ENTER_DURATION_MS
            interpolator = com.guanlan.compare.navigation.PredictiveBackMotion.enterInterpolator()
            addUpdateListener { settingsEntryProgress.floatValue = it.animatedValue as Float }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) {
                    // 结束即归位并卸图层：静置时零成本（与工作区那只同款）
                    settingsEntryActive = false
                    settingsEntryProgress.floatValue = 0f
                }
            })
            start()
        }
    }

    /** 提交动画代际：await 期间若被新手势/新提交接管，旧的待启动画作废 */
    private var settleGeneration = 0

    /**
     * 「已被新手指接管」的**代际**标记，不是「已提交」标记。
     *
     * 历史：这里曾有一对「已提交」布尔量，用来表达「已提交的返回
     * 不可被后续手势取消撤销」。它们的致命缺陷是**只在 onDone 里清，而 onDone 在被取消时
     * 不执行** —— 被取消一次就永久为真，此后每次取消都不滑回、progress 卡在半路。
     * 真机表现正是用户报的两条：连续快滑返回循环 + 返回后底层变暗（滑动一下才恢复）。
     *
     * 退役理由：真正的解法是**打断动画**（见 `PredictiveBackMotion.interruptStart`）——
     * 新手势从页面当前位移接管，被取消的那发本来就不需要任何人去撤销，标志随之多余。
     */

    /**
     * 页面级**提交补间正在进行**（动画开始时置位、结束时清零）。
     *
     * 与已退役的 `predictiveCommitInFlight` 的关键区别：它的生命周期**绑在动画本身**，
     * 无论动画正常结束还是被取消都会清掉，所以不存在「被取消一次就永久为真」。
     *
     * 用途：提交期间**吞掉新手势**。用户连续快滑的真实意图是「连按两次返回」，
     * 而不是「取消上一次返回」；让第二发把第一发的补间顶掉，第一发的导航（onDone）
     * 就被丢弃了 —— 这正是用户报的「连续快滑返回还是会循环」。
     */
    private var predictiveCommitAnimating = false

    /**
     * 设置页那层的同款标记。
     */
    private var settingsCommitAnimating = false

    /**
     * 页面级返回的**打断交接口**（新手势按下时调用）：把「离场进度」折算成「已完成的行程比例」。
     *
     * 打断语义取自 AOSP PredictiveBack：手指落到哪、页面就从哪继续——
     * 被打断的页面**不回到 identity**，所以不会出现「上一发被取消后停在半路」的残留。
     *
     * ⚠ 为什么必须折算而不能原样留着：`progress` 是**手势位移比例**（0→1 对应手指从右缘滑到左缘），
     * 而提交段已经把位移推到**整屏**（`fling` 补完量）。只留 progress 会让新手指一按住就把
     * 已飞走的页面**拽回 53.7%**——那是可见的跳变。折算成 `from` 后，新动画从「页面当前的
     * 实际位置」起步，位移连续。
     */
    private fun pageInterruptStart(): Float {
        val complete = PredictiveBackMotion.interruptStart(
            predictiveProgress.floatValue, predictiveFling.floatValue,
        )
        predictiveFling.floatValue = 0f
        predictiveProgress.floatValue = complete
        return complete
    }

    /**
     * 待复位标记：换页/关抽屉落地后再把预测返回进度归零。
     * 若在 onDone() 之后立刻复位，组合切换要等 3~4 帧（真机日志：commit 后 61ms 才卸载离场页），
     * 这几帧里离场页已恢复 identity、动画已被清掉，屏幕上完整显示的就是旧页面
     * ——用户报的「返回项目库时闪一下播放页画面」。
     */
    private var predictiveResetPending by mutableStateOf(false)

    /** 诊断：逐帧留痕（≤80ms 一条），分辨闪是「状态错帧」还是「表面拆卸」 */
    private var lastFlipTraceAt = 0L
    private fun traceFlip(phase: String) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastFlipTraceAt < 80L) return
        lastFlipTraceAt = now
        RuntimeLog.log(
            "flip: $phase p=${"%.2f".format(predictiveProgress.floatValue)} " +
                "f=${"%.2f".format(predictiveFling.floatValue)} closing=$predictiveClosingDest " +
                "dest=$appDestination"
        )
    }

    /** 统一写入口：进度 + 翻转开关 + 离场页定性一起维护 */
    private fun setPredictiveProgress(value: Float) {
        if (value > 0f && !predictiveFlipOn) {
            predictiveClosingDest = appDestination
            // 新手势必须从 identity 起步：清掉上一段提交动画可能残留的 fling
            predictiveFling.floatValue = 0f
            // 检查页离场：手一碰就把表面收回工作区（此刻检查页还整页盖着，重绑不可见），
            // 让解码器在用户拖动这几百毫秒里重新出帧；提交前再等它真的画出来
            if (appDestination == AppDestination.INSPECT) {
                com.guanlan.compare.feature.compare.WorkspaceSurfaceRegistry.reclaimToWorkspace()
            }
        }
        predictiveProgress.floatValue = value
        val on = value > 0f
        if (on != predictiveFlipOn) predictiveFlipOn = on
    }
    /** 恢复上次状态后待撤销偏差：Snackbar 「撤销」触发时回退到开头 */
    private var resumeUndoPending = false
    /** 撤销悬浮弹窗倒计时秒数（0=不显示）；每秒递减，到 0 自动消失 */
    private var resumeUndoSeconds by mutableStateOf(0)
    private var resumeUndoJob: Job? = null
    private fun startResumeUndo() {
        resumeUndoJob?.cancel()
        resumeUndoSeconds = 5
        resumeUndoJob = lifecycleScope.launch {
            while (resumeUndoSeconds > 0) {
                delay(1_000L)
                resumeUndoSeconds--
            }
            resumeUndoSeconds = 0
            resumeUndoPending = false
        }
    }
    /** 收起「已恢复上次播放状态」气泡（不撤销：保留已恢复的位置） */
    private fun dismissResumeUndo() {
        resumeUndoJob?.cancel()
        resumeUndoJob = null
        resumeUndoSeconds = 0
        resumeUndoPending = false
    }
    /** 撤销「回到上次播放状态」：回到开头并暂停，关闭倒计时气泡 */
    private fun undoResume() {
        resumeUndoJob?.cancel()
        resumeUndoJob = null
        resumeUndoSeconds = 0
        resumeUndoPending = false
        coordinator.pauseAll()
        isPlaying = false
        coordinator.seekTo(0L, resume = false, nowMs = SystemClock.elapsedRealtime())
    }
    /** 循环播放：播完自动重播（工具栏开关，不持久化） */
    private var autoReplay by mutableStateOf(false)
    /**
     * 工具栏功能项的显示与顺序（「编辑工具栏」弹窗改的就是它）。
     * 随会话存档：用户排好的工具栏不应该每次开 App 都回到默认。
     */
    private var toolbarConfig by mutableStateOf(ToolbarConfig.DEFAULT)
    /** 编辑器弹窗开合。 */
    private var toolbarEditorOpen by mutableStateOf(false)
    private val lastAutoReplayAtMs = mutableMapOf<String, Long>()
    /** 「回到上次播放状态」应用后暂存位置：恢复定位完成前 saveSession 不覆写磁盘位置 */
    private var resumeStoredPositions: List<Long>? = null
    private var resumeStoredDetached: List<String>? = null
    private fun persistResumeLastState(value: Boolean) {
        resumeLastState = value
        getPreferences(MODE_PRIVATE).edit().putBoolean(RESUME_LAST_STATE_KEY, value).apply()
    }
    private fun persistPredictiveBack(value: Boolean) {
        predictiveBackEnabled = value
        setPredictiveProgress(0f)
        getPreferences(MODE_PRIVATE).edit().putBoolean(PREDICTIVE_BACK_KEY, value).apply()
    }

    /** 选固定色调：同时清掉自定义色（两者互斥，不能即选固定色又让自定义色生效）。 */
    private fun persistToneSeed(seed: ToneSeed) {
        toneSeed = seed
        customSeed = null
        getPreferences(MODE_PRIVATE).edit()
            .putString(TONE_SEED_KEY, seed.name)
            .remove(TONE_CUSTOM_KEY)
            .apply()
    }

    private fun persistCustomSeed(argb: Int?) {
        customSeed = argb
        getPreferences(MODE_PRIVATE).edit().apply {
            if (argb == null) remove(TONE_CUSTOM_KEY) else putInt(TONE_CUSTOM_KEY, argb)
        }.apply()
    }

    private fun persistTonePalette(colors: List<Int>) {
        tonePalette = colors
        getPreferences(MODE_PRIVATE).edit()
            .putString(TONE_PALETTE_KEY, colors.joinToString(",") { Integer.toHexString(it) })
            .apply()
    }

    /**
     * 设置页的返回预测补间：提交滑出 [PredictiveBackMotion.FLING_DURATION_MS] 后关页，
     * 取消滑回 [PredictiveBackMotion.CANCEL_DURATION_MS]。曲线与页面级同一套。
     */
    private fun settleSettingsPredictive(target: Float, onDone: () -> Unit = {}) {
        val from = settingsPredictiveProgress.floatValue
        // 每段补间带代际号：新手势/重新打开设置会 +1，旧动画的 onAnimationEnd 据此作废。
        // 没有它就会出现「返回后立刻点设置 → 开了一下又被关掉」（真机报障的偶发没反应）：
        // 关页那发 450ms 补间还在跑，用户这一拍重开，动画下一帧把 progress 顶回 1（页面飞走），
        // 末尾再执行 `closeSettings()` 把刚开的设置关掉。
        settingsSettleGeneration++
        val generation = settingsSettleGeneration
        settingsSettle?.cancel()
        // 曲线取自 PredictiveBackMotion（与工作区那套同一真源）：原来这里用 slideFraction
        // 当提交段插值器，与播放页实际用的 PathInterpolator(0.05,0.7,0.1,1) 不是一条曲线，
        // 观感对不上——用户要求「返回预测统一用播放页返回项目页的效果」。
        val spec = if (target >= 1f) {
            PredictiveBackMotion.commitInterpolator()
        } else {
            PredictiveBackMotion.cancelInterpolator()
        }
        val duration = if (target >= 1f) PredictiveBackMotion.FLING_DURATION_MS
        else PredictiveBackMotion.CANCEL_DURATION_MS
        if (target >= 1f) settingsCommitAnimating = true
        var cancelled = false
        settingsSettle = android.animation.ValueAnimator.ofFloat(0f, 1f).apply {
            this.duration = duration
            interpolator = spec
            addUpdateListener { anim ->
                if (generation != settingsSettleGeneration) return@addUpdateListener
                val t = anim.animatedValue as Float
                settingsPredictiveProgress.floatValue = from + (target - from) * t
                if (target >= 1f) settingsPredictiveFling.floatValue = t
            }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationCancel(animation: android.animation.Animator) { cancelled = true }
                override fun onAnimationEnd(animation: android.animation.Animator) {
                    // ⚠ 标记清零必须在代际号检查**之前**：代际不匹配时直接 return 会把标记永久留在
                    // 「提交中」，此后新手势全被吞掉（设置页返回再也进不去）。它描述的是
                    // 「本动画是否还在跑」，与代际无关。
                    if (target >= 1f) settingsCommitAnimating = false
                    if (cancelled) {
                        // 提交被接管：页面没关，**必须把两个量都归零**。
                        // 只靠「覆盖层 onDispose 复位」不够——它要等 AnimatedVisibility 的淡出跑完，
                        // 而 scrim 的渲染条件正是 `settingsProgress > 0 || settingsFling > 0`，
                        // 中间这段窗口黑罩就留在屏幕上（用户报「设置页返回后还是变暗」）。
                        // 与页面级 settlePredictiveBack 的取消分支同口径。
                        settingsPredictiveProgress.floatValue = 0f
                        settingsPredictiveFling.floatValue = 0f
                        return
                    }
                    if (generation != settingsSettleGeneration) return
                    settingsPredictiveProgress.floatValue = target
                    settingsPredictiveFling.floatValue = if (target >= 1f) 1f else 0f
                    // 复位不在这里：见 closeSettings 的注释，改由覆盖层离组时统一做
                    if (target >= 1f) onDone()
                }
            })
            start()
        }
    }

    /** 设置页补间动画句柄与代际号（见 [settleSettingsPredictive] 的竞态注释）。 */
    private var settingsSettle: android.animation.ValueAnimator? = null
    private var settingsSettleGeneration = 0

    /**
     * 返回预测进度补间到端点后再执行 onDone（提交滑出 180ms / 取消滑回 240ms）。
     * 用手 ValueAnimator 而非 delay(16) 轮询：帧对齐、走系统动画时长缩放（关掉动画时直接归位）。
     * 曲线取 AndroidX Emphasized（系统返回动效同款）。
     */
    private var predictiveSettle: android.animation.ValueAnimator? = null

    private fun settlePredictiveBack(target: Float, onDone: () -> Unit = {}) {
        val from = predictiveProgress.floatValue
        // 提交段：progress 从当前跟手值补到 1（离场页整页翻出屏幕），fling 同步 0→1
        // 只驱动底层 scrim 淡出；onDone 在动画末尾执行——换页（composition 拆卸、
        // PlayerView 释放）发生在页面已完全出屏之后 → 拆卸不可见（防落地闪）
        if (target > from) {
            RuntimeLog.log("flip: fling from=${"%.2f".format(from)} dur=${PredictiveBackMotion.FLING_DURATION_MS}ms")
            // 转屏在**松手即发**，不等 450ms 飞出动画跑完。
            // 为什么可以提前：离场页 alpha 在前 20%（约 90ms）就归零，剩下的行程里转屏动画
            // 与飞出动画并行；而转屏请求本身只要 ~1ms（日志实测 applyOrientation 与
            // activity:configChange 同一毫秒）。等到动画末尾再发，用户就要先看完 450ms
            // 飞出才看到屏幕开始转——真机连报三轮的就是这个。
            // 只传目标页、不动 `appDestination`：提前换页会让飞出中的工作区被立刻卸载（可见跳变）。
            if (appDestination == AppDestination.COMPARE) {
                applyOrientation(AppDestination.PROJECTS)
            }
            // 幂等兜底：极快手势没经过跟手起跳点时，这里补一次回收
            if (appDestination == AppDestination.INSPECT) {
                com.guanlan.compare.feature.compare.WorkspaceSurfaceRegistry.reclaimToWorkspace()
            }
            predictiveSettle?.cancel()
            settleGeneration++
            val generation = settleGeneration
            predictiveCommitAnimating = true
            val registry = com.guanlan.compare.feature.compare.WorkspaceSurfaceRegistry
            val warming = appDestination == AppDestination.INSPECT && registry.warmIds.isNotEmpty()
            var cancelled = false
            predictiveSettle = android.animation.ValueAnimator.ofFloat(0f, 1f).apply {
                duration = PredictiveBackMotion.FLING_DURATION_MS
                interpolator = PredictiveBackMotion.commitInterpolator()
                addUpdateListener {
                    // ⚠ 代际号守卫：与取消段对称。没有它时「提交动画被新一轮接管」会继续
                    // 按旧的 from/target 写 progress —— 用户「返回项目库后立即点视频」，
                    // 换页已发生、这发动画还在推旧页位移，表现为「点了没反应 / 页面卡一下」。
                    if (generation != settleGeneration) return@addUpdateListener
                    val t = it.animatedValue as Float
                    // 提交段把 progress 连续补到 1：离场页整页滑出屏幕、底层视差同步归位
                    // （progress 若直接归 0，底层会从 −2% 一帧弹回原位 = 落地闪的机理之一）
                    setPredictiveProgress(from + (1f - from) * t)
                    predictiveFling.floatValue = t
                    traceFlip("fling")
                }
                addListener(object : android.animation.AnimatorListenerAdapter() {
                    override fun onAnimationCancel(animation: android.animation.Animator) { cancelled = true }
                    override fun onAnimationEnd(animation: android.animation.Animator) {
                        // ⚠ 标记必须在**两条路径**都清：只清正常结束那条，会让标记在取消后永久为真
                        // （已退役的 `*CommitInFlight` 正是死在这个形态上）
                        predictiveCommitAnimating = false
                        if (cancelled) {
                            // 提交被取消：页面没换，检查页还在台上——把表面还回瞬态 View，
                            // 并把进度与 fling 一并归零。**只清 fling 会让 progress 留在半路**，
                            // 而 scrim 用的是合成进度 → 一层半透明黑罩留在页面上
                            // （用户报的「返回后界面会变暗，滑动一下又恢复」）。
                            predictiveFling.floatValue = 0f
                            setPredictiveProgress(0f)
                            registry.reacquireTransient()
                            // 转屏请求已提前发出，这一下取消要收回来：页面还在工作区，
                            // 不还原就会「手势取消了、屏幕却转竖了」。
                            applyOrientation()
                            return
                        }
                        settleGeneration++
                        // 先换页、后复位：复位会让离场页恢复 identity（完全可见）。
                        // 若排在导航前，导航携带的 pause/saveSession 慢帧（日志实锤 108ms）
                        // 就会把「弹回来的旧页面」画在屏幕上 = 用户反复报的那一下闪
                        // 关键：**不在这里把 fling 归零**。fling=1 时离场页 alpha=0（不可见），
                        // 归零会让 alpha 跳回 1 —— 换页要等 31~60ms 才真正卸载离场页
                        // （日志 commit→release 31~61ms），这几帧它就会以「缩到 0.9 的顶层」
                        // 重新显形 → 用户报的「回到底层时顶层内容一闪而过」。
                        // fling 与进度一并在复位时清（那时离场页已移出组合，不可见）。
                        traceFlip("end")
                        onDone()
                        // 复位交给下一轮组合（换页真正落地之后），见 predictiveResetPending 注释
                        predictiveResetPending = true
                    }
                })
                if (!warming) {
                    start()
                } else {
                    // 滑出前等工作区真的出帧（见 awaitWorkspaceWarm）：等完再动，露出的就是画面
                    lifecycleScope.launch {
                        awaitWorkspaceWarm("fling")
                        // 等待期间被新手势/新提交接管 → 这个动画作废，别补一发过时的滑出
                        if (generation == settleGeneration) start()
                    }
                }
            }
            return
        }
        RuntimeLog.log(
            "flip: settle ${"%.2f".format(from)}->${"%.2f".format(target)} dur=${PredictiveBackMotion.CANCEL_DURATION_MS}ms"
        )
        settleGeneration++
        predictiveSettle?.cancel()
        if (appDestination == AppDestination.INSPECT) {
            // 手势取消=检查页还要继续用，表面还回瞬态 View（否则页内改冻结位置不再出帧）
            com.guanlan.compare.feature.compare.WorkspaceSurfaceRegistry.reacquireTransient()
        }
        if (kotlin.math.abs(target - from) < 0.01f) {
            setPredictiveProgress(target)
            onDone()
            return
        }
        var cancelled = false
        predictiveSettle = android.animation.ValueAnimator.ofFloat(from, target).apply {
            duration = PredictiveBackMotion.CANCEL_DURATION_MS
            // 曲线取共享真源。此处是**取消段**（target<from，滑回原位）——
            // 原来错用了提交段的曲线常量，与设置页/二级页的取消段对不上。
            interpolator = PredictiveBackMotion.cancelInterpolator()
            addUpdateListener { setPredictiveProgress(it.animatedValue as Float) }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationCancel(animation: android.animation.Animator) { cancelled = true }
                override fun onAnimationEnd(animation: android.animation.Animator) {
                    // ⚠ 这里**刻意不清零**（与提交段相反，别按「统一口径」改掉）：
                    // 本动画是**滑回段**（from → target < from），被取消只可能是「新手势接管」，
                    // 而 `pageInterruptStart()` 会**先读当前值**再从那里续上（打断语义）。
                    // 清零会让进度从半路（如 0.3）瞬间跳到 0 = 一次可见的回弹。
                    // 与提交段的差别在「谁取消」：提交段有 `predictiveCommitAnimating` 吞掉新手势，
                    // 能被取消只可能是重置 → 那时必须清零，否则黑罩留下。
                    if (cancelled) return
                    setPredictiveProgress(target)
                    onDone()
                }
            })
            start()
        }
    }
    private var mediaLoadGeneration = 0L

    /**
     * 显示名缓存上限。显示名是**不变**的（与 URI 一对一），缓存与 `videoMetadata` 同寿命；
     * 上限只是防守，条数等于导入过的视频数。
     */
    private val DISPLAY_NAME_CACHE_MAX = 256
    private var mediaPreparationPending by mutableStateOf(false)
    private var lastTelemetryUpdateAtMs = 0L
    private var lastRuntimeHhMs = 0L
    private var lastMemoryAttributionMs = 0L

    /** 累计音频欠载次数（破音取证：>0 说明 AudioTrack 缺数据，与纠偏改速无关）。 */
    private var audioUnderruns = 0

    private var userWantsPlaying: Boolean
        get() = isPlayingState
        set(value) { isPlayingState = value }

    private var isPlaying: Boolean
        get() = userWantsPlaying
        set(value) { userWantsPlaying = value }
    private var playCommandIssued = false
    private val bufferStartsAtMs = mutableMapOf<String, Long>()
    private val degradedSources = mutableSetOf<String>()

    /** 降级集合的唯一写入出口：同步告知 coordinator，避免降级路仍被纠偏拽回缓冲。 */
    private fun setDegraded(sourceId: String, degraded: Boolean) {
        val changed = if (degraded) degradedSources.add(sourceId) else degradedSources.remove(sourceId)
        if (changed) {
            // 落日志：降级状态原先不可见，只能从 reseek 频率反推——没有读数就没有取证。
            RuntimeLog.log("degraded src=$sourceId -> $degraded all=${degradedSources.sorted()}")
            coordinator.setExcludedFromSync(degradedSources.toSet())
        }
    }

    private fun clearDegraded() {
        if (degradedSources.isEmpty()) return
        degradedSources.clear()
        coordinator.setExcludedFromSync(emptySet())
    }
    private var seekResumePendingAtMs = 0L
    private val readySourcesRequiredForPlay: Set<String>
        get() = playableSourceIds.minus(degradedSources).ifEmpty { playableSourceIds }

    private val isSeeking: Boolean
        get() = coordinator.hasPendingSeek || coordinator.isSeekResumePending || isHoldStepping()

    private var logicalPositionMs: Long
        get() = logicalPositionState
        set(value) { logicalPositionState = value.coerceAtLeast(0L) }

    private var analysisTargetSource: String?
        get() = inspectionSession.analysisTargetSource
        set(value) {
            inspectionSession = inspectionSession.copy(analysisTargetSource = value)
        }

    private var blinkIntervalMs: Long
        get() = inspectionSession.blinkIntervalMs
        set(value) {
            inspectionSession = inspectionSession.copy(blinkIntervalMs = value)
        }

    private var inspectionMode: InspectionMode
        get() = inspectionSession.mode
        set(value) {
            inspectionSession = inspectionSession.copy(mode = value)
        }

    private var alignmentMode: AlignmentMode
        get() = inspectionSession.alignmentMode
        set(value) {
            if (inspectionSession.alignmentMode != value) {
                analysisMessage = null
                analysisMetricSnapshot = null
            }
            inspectionSession = inspectionSession.copy(alignmentMode = value)
        }

    private var advancedMetricsExpanded: Boolean
        get() = inspectionSession.advancedMetricsExpanded
        set(value) {
            inspectionSession = inspectionSession.copy(advancedMetricsExpanded = value)
        }

    private var roiRect: android.graphics.RectF?
        get() = inspectionSession.roi?.let { android.graphics.RectF(it.left, it.top, it.right, it.bottom) }
        set(value) {
            inspectionSession = inspectionSession.copy(roi = value?.toNormalizedRoi())
        }

    private data class SeekPreviewRequest(
        val requestId: Long,
        val gestureId: Long,
        val uris: List<Uri>,
        val labels: List<String>,
        val positionMs: Long,
    )

    private var pendingReplaceIndex = -1
    private val singleVideoPicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val idx = pendingReplaceIndex
        pendingReplaceIndex = -1
        if (uri != null && idx in selectedUris.indices) replaceSingleVideo(idx, uri)
    }
    // 诊断导出反馈：显示在设置页内部，3.5s 自动清除
    var exportFeedback by mutableStateOf<String?>(null)
        private set

    /** 崩溃报告可导出性。导出成功即清记录并置 false（旧报告不再反复跟着导出）。 */
    private var crashReportAvailable by mutableStateOf(false)

    /**
     * 导出是否进行中（写 MediaStore 是异步的）。
     *
     * 不给这个标志时连点会插多条记录（验收门要求的导出前确认也拦不住双击）。
     */
    private var exportInFlight by mutableStateOf(false)

    /** 会话内导出序号：同一分钟内导多次时靠它区分文件名。 */
    private var exportSeq = 0

    /**
     * 本次崩溃报告的**目标文件名**。确认弹窗要显示具体路径（用户要求「内容改成报告路径，
     * 不写提示词」），而路径里的文件名必须与真正写出的那个一致，否则弹窗内容就是假的。
     * 导出成功后换一个新名字（下一次导出用新时间戳）。
     */
    private var crashReportFileName by mutableStateOf(newCrashReportName())

    /** 本次崩溃报告的落盘路径（Downloads 目录 + 上面的文件名）。 */
    private fun crashReportTargetPath(): String =
        File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
            crashReportFileName,
        ).absolutePath

    private fun newCrashReportName(): String = "crash-report-${System.currentTimeMillis()}.txt"

    private val pickVideos = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        crashReporter.record("picker:return count=${uris.size}")
        val videos = VideoSelection.limitForComparison(uris)
        if (!VideoSelection.canStartComparison(videos.size)) {
            if (uris.isNotEmpty()) statusMessage = "至少需要选择 2 个视频"
            return@registerForActivityResult
        }
        videos.forEach { uri ->
            runCatching {
                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }.onFailure { crashReporter.record("uri:persist-failed ${it.javaClass.simpleName}") }
        }
        statusMessage = "已选择 ${videos.size} 个视频"
        loadVideos(videos)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 导航栏完全透明：auto 模式浅色主题会给手势条区垫白色 scrim，形成底部白边
        // 关闭系统导航栏对比度强制：手势模式下系统会在透明导航栏上自动垫一层对比层
        // （深色内容垫浅、浅色内容垫深），导致手势条区始终有一条亮/白横带
        window.isNavigationBarContrastEnforced = false
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
        )
        crashReporter = CrashReporter(this).also { reporter ->
            reporter.install()
            // 崩溃现场读数：两次 OOM 的栈落在完全不同的地方（String.format / 无障碍语义快照）
            // ——「谁分配谁倒」，栈无法归因，必须带上堆分类与关键计数。
            // OOM 时内存已满，这里只做廉价读取且整体 runCatching。
            reporter.stateProvider = {
                val info = android.os.Debug.MemoryInfo()
                runCatching { android.os.Debug.getMemoryInfo(info) }
                fun stat(key: String) = info.getMemoryStat(key)?.toLongOrNull()?.div(1024) ?: -1L
                val rt = Runtime.getRuntime()
                listOf(
                    "heap=${(rt.totalMemory() - rt.freeMemory()) shr 20}M/${rt.maxMemory() shr 20}M",
                    "pss=${info.totalPss shr 10}M java=${stat("summary.java-heap")}M " +
                        "native=${stat("summary.native-heap")}M graphics=${stat("summary.graphics")}M",
                    "logQ=${com.guanlan.compare.diagnostics.RuntimeLog.queueDepth()} " +
                        "preview=${seekPreviewCache.approximateByteCount() shr 20}M " +
                        "thumb=${HomeScreenThumbnailCacheSize() shr 20}M players=${players.size}",
                    "a11y=${runCatching { (getSystemService(ACCESSIBILITY_SERVICE) as? android.view.accessibility.AccessibilityManager)?.isEnabled == true }.getOrDefault(false)}",
                )
            }
        }
        com.guanlan.compare.diagnostics.RuntimeLog.init(applicationContext)
        com.guanlan.compare.diagnostics.FrameJankSampler.start { currentRefreshRateHz() }
        com.guanlan.compare.diagnostics.MainThreadSampler.start()
        sessionStore = ComparisonSessionStore(this)
        themeMode = ThemeMode.fromStoredValue(getPreferences(MODE_PRIVATE).getString("theme_mode", null))
        toneSeed = ToneSeed.fromStoredValue(getPreferences(MODE_PRIVATE).getString(TONE_SEED_KEY, null))
        customSeed = getPreferences(MODE_PRIVATE).getInt(TONE_CUSTOM_KEY, -1).takeIf { it >= 0 }
        tonePalette = getPreferences(MODE_PRIVATE).getString(TONE_PALETTE_KEY, null)
            ?.split(',')?.mapNotNull { it.toIntOrNull(16) } ?: emptyList()
        decoderMode = DecoderMode.fromStoredValue(getPreferences(MODE_PRIVATE).getString(DecoderMode.PREF_KEY, null))
        gestureSettings = com.guanlan.compare.playback.GestureSettings.load(
            get = { key, def -> getPreferences(MODE_PRIVATE).getBoolean(key, def) },
            getLong = { key, def -> getPreferences(MODE_PRIVATE).getLong(key, def) },
        )
        resumeLastState = getPreferences(MODE_PRIVATE).getBoolean(RESUME_LAST_STATE_KEY, false)
        predictiveBackEnabled = getPreferences(MODE_PRIVATE).getBoolean(PREDICTIVE_BACK_KEY, false)
        // 方向偏好（设置页三选项 + 工具条快切共用）：跟随设备/锁定竖/锁定横
        getPreferences(MODE_PRIVATE).getInt("screen_orientation", android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED)
            .takeIf { it != android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED }
            ?.let {
                screenOrientationPref = it
                requestedOrientation = it
            }
        holdSpeed = getPreferences(MODE_PRIVATE).getFloat("hold_speed", DEFAULT_HOLD_SPEED)
        crashReportAvailable = crashReporter.hasExportableReport()
        repeat(4) {
            players += createExoPlayer()
        }
        coordinator = PlaybackCoordinator(players.mapIndexed { index, player ->
            Media3PlayerController("video-$index", player)
        }) { message ->
            RuntimeLog.log("coord: $message")
        }
        attachPlayerListeners()
        startPositionUpdates()
        startSeekPreviewWorker()

        handleShareIntent(intent)

        savedInstanceState?.getStringArrayList(VIDEO_URIS_KEY)
            ?.map(Uri::parse)
            ?.takeIf { VideoSelection.canStartComparison(it.size) }
            ?.let { loadVideos(it, persistSession = false) }
        // D-06：方向不进会话文件，只在重建期间保持（用户显式选过竖/横才恢复）
        savedInstanceState?.getInt(ORIENTATION_KEY, android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED)
            ?.takeIf { it != android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED }
            ?.let { requestedOrientation = it }
        logicalPositionMs = savedInstanceState?.getLong(POSITION_KEY) ?: 0L
        inspectionPositionMs = savedInstanceState?.getLong("inspection_position") ?: logicalPositionMs
        savedInstanceState?.getLongArray(OFFSET_VALUES_KEY)?.forEachIndexed { index, offset ->
            updateOffset("video-$index", offset)
        }
        referenceSource = savedInstanceState?.getString(REFERENCE_SOURCE_KEY) ?: "video-0"
        isMuted = savedInstanceState?.getBoolean(MUTED_KEY) ?: false
        stepMs = savedInstanceState?.getLong(STEP_MS_KEY) ?: 5_000L
        stepFrames = savedInstanceState?.getInt("step_frames") ?: 1
        playbackSpeed = savedInstanceState?.getFloat("playback_speed") ?: 1f
        audioVolumePercent = savedInstanceState?.getLong(AUDIO_VOLUME_KEY) ?: 100L
        isVideoOverlayEnabled = savedInstanceState?.getBoolean(VIDEO_OVERLAY_KEY) ?: false
        performanceOverlayEnabled = savedInstanceState?.getBoolean(PERFORMANCE_OVERLAY_KEY) ?: false
        displayMode = savedInstanceState?.getString(DISPLAY_MODE_KEY)?.let { value -> runCatching { ComparisonDisplayMode.valueOf(value) }.getOrNull() } ?: ComparisonDisplayMode.SPLIT
        appDestination = savedInstanceState?.getString(DESTINATION_KEY)?.let { value -> runCatching { AppDestination.valueOf(value) }.getOrNull() }
            ?: if (selectedUris.size >= 2) AppDestination.COMPARE else AppDestination.PROJECTS
        analysisTargetSource = savedInstanceState?.getString(ANALYSIS_TARGET_KEY)
            ?.let { AnalysisTarget.resolve(referenceSource, it, selectedUris.indices.map { "video-$it" }) }
            ?: AnalysisTarget.resolve(
                referenceSource,
                sessionStore.loadLatest()?.analysisTarget,
                selectedUris.indices.map { "video-$it" },
            )
        coordinator.setMuted(isMuted)
        coordinator.setAudioVolume(ReferenceTimeline.playerVolume(audioVolumePercent.toInt()))
        refreshReferenceTimeline()

        setContent {
            VideoCompareTheme(themeMode = themeMode, toneSeed = toneSeed, customSeed = customSeed) {
                // 刷新率投票不能只靠 onResume：同 Activity 内「回项目库→打开会话」不会触发
                // onResume，而日志开关是进应用后才打开的，于是真机日志里 display: 一行都没有
                // （实测）。换页时补一次，保证日志开关打开后的下一次进页一定能看到结果。
                androidx.compose.runtime.LaunchedEffect(appDestination) {
                    applyRequestedMaxRefreshRate()
                    logAccessibilityState()
                    // 项目库强制竖屏在这里落地：从横屏播放页返回时，这一拍把屏幕转回竖直
                    applyOrientation()
                }
                // 面板反馈行自动消失；消失时撤销暂存一并作废（真删）
                androidx.compose.runtime.LaunchedEffect(panelMessage) {
                    if (panelMessage != null) {
                        delay(3_500L)
                        panelMessage = null
                        panelMessageAction = null
                        pendingLoopUndo = null
                    }
                }
                // 换页/关抽屉落地后再复位预测返回进度（不能抢在组合切换之前）
                androidx.compose.runtime.LaunchedEffect(appDestination, predictiveResetPending) {
                    if (predictiveResetPending) {
                        predictiveResetPending = false
                        traceFlip("reset")
                        predictiveFling.floatValue = 0f
                        setPredictiveProgress(0f)
                    }
                }
                // ── 进入动画（照参考实现 `LyraVoid/FolkPatch` 的 NavTransitions.kt）──
                // 进入非底栏路由：子页 `slideInHorizontally(initialOffsetX = { it })`（从右缘整屏滑入）。
                //
                // ⚠ 这里**只负责回项目库时的复位**，起动画是 `beginEntryAnimation()` 一个人的事。
                // 原先这里也起一份动画（`ValueAnimator` + 自己的 `addUpdateListener`），而
                // `loadVideos` 那边为了「不闪一帧」改成同拍置位之后，**两处都会起动画**：
                // 真机日志 `flip: enter start` 4 次 / `enter end` 2 次 —— 第二个动画在
                // 39.064ms 把 progress 重设回 1，页面「滑到 65% 啪一下弹回屏外」，
                // 随后两个动画逐帧互相覆盖同一个值（抖动），最后先结束的那个把图层摘掉（硬切）。
                // 观感就是用户报的「进入播放页的动画有些卡顿」——所以进入进度**只允许一个写者**。
                androidx.compose.runtime.LaunchedEffect(appDestination) {
                    if (appDestination == AppDestination.PROJECTS) {
                        // 连动画一起停：只清进度的话，在跑的那只 ValueAnimator
                        // 下一帧还会把 1f→0f 的值写回来（与设置页 closeSettings 同款处理）。
                        entryAnim?.cancel()
                        entryAnim = null
                        entryProgress.floatValue = 0f
                        entryActive = false
                    }
                }
                val performBack: () -> Unit = {
                    RuntimeLog.log(
                        "flip: commit dest=$appDestination progress=${predictiveProgress.floatValue} flipOn=$predictiveFlipOn"
                    )
                    // **不在导航前复位**：复位=离场页恢复 identity（完全可见），
                    // 必须排在下面导航/存盘之后，否则慢帧里画出来的就是弹回来的旧页面
                    when {
                        controlDrawerOpen -> controlDrawerOpen = false
                        appDestination == AppDestination.INSPECT -> leaveInspectionWarmed()
                        appDestination == AppDestination.COMPARE -> {
                            // ⚠ 顺序：**先落目的地 → 立刻发转向请求 → 再干别的活**。
                            // `applyOrientation()` 按 `appDestination == PROJECTS` 决定要不要强制竖屏，
                            // 所以必须排在赋值之后；但它又必须排在 `pauseAll()`/`saveSession()` **之前**。
                            // 真机日志实测这段顺序的代价（`flip: commit` → `activity:configChange`）：
                            // 排在 pauseAll 之后时中间隔 142ms（暂停多路 + 拆表面），
                            // 排在 saveSession 之后时还要叠加约 200ms 的同步写盘。
                            // 转向请求本身只要 1ms（日志里 applyOrientation 与 configChange 同一毫秒），
                            // 所以越早发越好——剩下的转屏动画与后面的收尾工作并行。
                            appDestination = AppDestination.PROJECTS
                            applyOrientation()
                            // 与 onReturnHome 对齐：必须先存盘（含拖后每路位置/独立/播停/循环），
                            // 系统返回手势不该绕过存档——否则重进恢复的是更早的固定快照（1303 日志实锤）
                            coordinator.pauseAll()
                            isPlaying = false
                            saveSession()
                        }
                        else -> finish()
                    }
                    predictiveResetPending = true
                }
                // 两个回调都**常驻组合**，只翻 enabled：条件组合会在手势协程未跑完时 removeCallback，
                // 平台侧接管状态悬空→项目库返回「没效果」（7edecb2 实测回归，f8dda21 已验证形状）
                // 面板打开时不走页面级预测返回：整页会飞出并淡掉（前 20% alpha 归零），
                // 底层常驻的项目库露出来闪一下，落地才关面板并复位。面板场景退化成普通返回。
                // 设置页开着时页面级返回一律让位（见下面 PredictiveBackHandler 同款注释）
                BackHandler(
                    enabled = (!predictiveBackEnabled || controlDrawerOpen) && !settingsOpen,
                    onBack = performBack,
                )
                // 项目库根层不拦截（enabled=false）：否则系统 back-to-home 动画被吃掉
                // ⚠ 必须叠加 !settingsOpen：设置页是**顶层覆盖层**，不是 AppDestination。
                // 不拦的话系统返回手势会命中这个页面级预测返回 → 底下的对比页被翻走
                // （设置页还盖在上面），落地后用户看到的是「返回把播放器关了、设置还在」。
                PredictiveBackHandler(
                    enabled = predictiveBackEnabled && !controlDrawerOpen && !settingsOpen &&
                        appDestination != AppDestination.PROJECTS,
                ) { events ->
                    if (predictiveCommitAnimating) {
                        // 提交补间进行中：吞掉这一发手势（连按两次返回 = 想退两层，不是取消上一层）
                        RuntimeLog.log("flip: gesture swallowed (commit animating)")
                        events.collect { }
                        return@PredictiveBackHandler
                    }
                    try {
                        // 新手势接管（打断语义）：从**页面当前的实际位移**续上，不回到 identity。
                        val from0 = pageInterruptStart()
                        events.collect {
                            setPredictiveProgress(PredictiveBackMotion.applyGestureProgress(from0, it.progress))
                        }
                        // ★ 手势提交：先把滑出补完再切页，避免顶层页瞬间消失的断裂感。
                        // **必须捕获出发地并在落地时复核**：这发补间跑 900ms，期间用户完全可以
                        // 已经点了视频/切了页；末尾无条件 `performBack()` 会拿新的 appDestination
                        // 再切一次 → 用户报的「从播放页回到项目页立即点击视频不会立即进入」。
                        // 补间代际号拦不住它（`onAnimationEnd` 是在递增之后才调 onDone 的）。
                        val departure = appDestination
                        settlePredictiveBack(1f) {
                            if (appDestination == departure) performBack()
                        }
                    } catch (e: java.util.concurrent.CancellationException) {
                        // 手势取消：滑回原位，不导航不存盘。
                        // ⚠ 不再需要 `if (!commitInFlight)` 守卫：本发若已提交，说明 collect 段早已
                        // 结束、协程不会停在这里；能走到这条 catch 的一定是「本发被新手指打断」。
                        // 旧写法把「上一发」的提交状态留给「这一发」判断，标志一旦没被清掉就永久为真
                        // → 此后再也不滑回 → progress 卡在半路（用户报的连续快滑循环 + 返回后变暗）。
                        settlePredictiveBack(0f)
                    }
                }
                // 关掉「返回预测」开关时，设置页那层的返回走这条普通路径（预测手势回调是关的，
                // 而页面级 BackHandler 又因 !settingsOpen 让位——没有这条，按返回会直接退出应用）
                BackHandler(enabled = settingsOpen && !predictiveBackEnabled) { closeSettings() }
                // 设置页的预测返回：与页面级同款两段式动效（手势段跟手缩 0.9 + 右移，
                // 提交段 450ms 飞出并淡掉），区别只是「离场页」是设置覆盖层自身、
                // 「落地」是关掉设置页而不是换 AppDestination。
                // 关掉「返回预测」开关时退化成普通返回（下面的 BackHandler 那一路）。
                PredictiveBackHandler(enabled = settingsOpen && predictiveBackEnabled) { events ->
                    if (settingsCommitAnimating) {
                        events.collect { }
                        return@PredictiveBackHandler
                    }
                    try {
                        // 与页面级同款起跳点处理：新手势必须从 identity 起步。
                        // 只清 fling 是不够的——上一轮若在动画中被取消，progress 会残留非 0
                        // （那时页面停在半缩放状态，新手势第一帧直接跳到手势值 = 视口突跳）。
                        val from0 = PredictiveBackMotion.interruptStart(
                            settingsPredictiveProgress.floatValue, settingsPredictiveFling.floatValue,
                        )
                        settingsPredictiveFling.floatValue = 0f
                        settingsPredictiveProgress.floatValue = from0
                        events.collect {
                            settingsPredictiveProgress.floatValue =
                                PredictiveBackMotion.applyGestureProgress(from0, it.progress)
                        }
                        // 同页面级：落地时复核「设置页还开着」再关。补间跑 900ms，
                        // 期间用户可能已经又切了页/重新打开了设置。
                        settleSettingsPredictive(1f) {
                            if (settingsOpen) closeSettings()
                        }
                    } catch (e: java.util.concurrent.CancellationException) {
                        // 同页面级：能走到这里的必是「本发被打断」，直接滑回（见那边注释）
                        settleSettingsPredictive(0f)
                    }
                }
                // 会话列表：首帧同步读一次（没有旧值可显示），之后每次刷新都走 IO 线程。
                // 原来写作 remember(sessionRevision) { sessionStore.loadAll() } —— 在合成期读盘：
                // saveSession() 的 sessionRevision++ 正好落在返回项目库那一帧，主线程卡 223ms
                // 且整列卡片全部重建 = 用户看到的「回项目库闪一下」（真机日志实锤）
                var homeSessions by remember { mutableStateOf(sessionStore.loadAll()) }
                androidx.compose.runtime.LaunchedEffect(sessionRevision) {
                    homeSessions = withContext(Dispatchers.IO) { sessionStore.loadAll() }
                }
                // 项目库常驻底层（同一实例）：播放器→项目库翻页直接露出它——
                // 放在 if/else 分支里手势期间根本没组合，露出来的是窗口白底；
                // 「由远及近」只随手势生效，静止恒 identity；落地不换实例（不闪）
                Box(
                    Modifier.fillMaxSize().then(
                        if (predictiveFlipOn && !controlDrawerOpen && predictiveClosingDest == AppDestination.COMPARE)
                            Modifier.graphicsLayer {
                                val motion = com.guanlan.compare.navigation.PredictiveBackMotion
                                val pv = predictiveProgress.floatValue
                                val fv = predictiveFling.floatValue
                                val fg = motion.foregroundShiftPx(pv, size.width) +
                                    fv * (motion.flingTargetPx(size.width) -
                                        motion.foregroundShiftPx(pv, size.width))
                                translationX = motion.backgroundShiftPx(fg, size.width)
                            }
                        else Modifier
                    ),
                ) {
                HomeScreen(
                    onSelectVideos = { pickVideos.launch(VideoSelection.acceptedMimeTypes) },
                    sessions = homeSessions,
                    onRestoreRecentSession = { session ->
                        if (SessionRestorePolicy.restoreAfterUserSelection()) restoreSession(session)
                    },
                    onDeleteSession = { session ->
                        sessionStore.delete(session.id)
                        sessionRevision++
                    },
                    onRenameSession = { session, name ->
                        sessionStore.rename(session.id, name)
                        sessionRevision++
                    },
                    onOpenSettings = ::openSettings,
                    // 只在该页可见时才喂消息：HomeScreen 常驻底层、自带一个 SnackbarHost，
                    // 对比页那个也订阅同一个 statusMessage → 同一条提示会被两个宿主同时显示
                    // （以前两条都压在 bottom=24dp 完全重合看不出来，改了避让高度后错位就见两条）
                    statusMessage = if (appDestination == AppDestination.PROJECTS) statusMessage else null,
                    onDismissStatus = { statusMessage = null },
                )
                }
                // 底层暗化 scrim（参考图：露出的前页较暗）：盖在项目库上、对比页下，
                // 随手势加深；每帧重算 alpha 但只重绘这一层 Box，不重组页面
                if (predictiveFlipOn && !controlDrawerOpen && predictiveClosingDest == AppDestination.COMPARE) {
                    Box(
                        Modifier.fillMaxSize().graphicsLayer {
                            alpha = com.guanlan.compare.navigation.PredictiveBackMotion
                                .backgroundScrimAlpha(
                                    com.guanlan.compare.navigation.PredictiveBackMotion.mergedProgress(
                                        predictiveProgress.floatValue, predictiveFling.floatValue,
                                    )
                                )
                        }.background(androidx.compose.ui.graphics.Color.Black),
                    )
                }
                if (selectedUris.size >= 2 && appDestination != AppDestination.PROJECTS) {
                    CompareScreen(
                        destination = appDestination,
                        predictiveBackProgress = predictiveProgress,
                        predictiveFling = predictiveFling,
                        predictiveClosing = predictiveClosingDest,
                        predictiveFlipOn = predictiveFlipOn && !controlDrawerOpen,
                        // 入场进度（组合期只读 entryActive 布尔量，浮点值只在 graphicsLayer 绘制期读，
                        // 否则动画每帧重组整个 CompareScreen —— 见 entryActive 注释）
                        entryProgress = entryProgress,
                        entryActive = entryActive,
                        onNavigate = { destination ->
                            if (destination == AppDestination.INSPECT) wasPlayingBeforeInspect = isPlaying
                            if (destination == AppDestination.PROJECTS || destination == AppDestination.INSPECT) {
                                coordinator.pauseAll()
                                isPlaying = false
                            }
                            if (destination == AppDestination.INSPECT) {
                                inspectionPositionMs = logicalPositionMs
                                // 检查页强制关画面覆盖（视频标识/性能），返回播放器恢复
                                overlayStateBeforeInspect = isVideoOverlayEnabled to performanceOverlayEnabled
                                isVideoOverlayEnabled = false
                                performanceOverlayEnabled = false
                                extractInspectionPair()
                            } else {
                                leaveInspectionWarmed()
                            }
                            controlDrawerOpen = false
                            RuntimeLog.log("flip: navigate dest=$destination")
                            appDestination = destination
                        },
                        videos = selectedUris.mapIndexed { index, uri ->
                            CompareVideo(
                                "video-$index", uri, players[index], "video-$index" == referenceSource,
                                videoMetadata[uri.toString()], sourceRoles.getOrElse(index) { SourceRole.REF },
                                liveBitrateBps = liveBitrateBps["video-$index"],
                            )
                        },
                        controlDrawerOpen = controlDrawerOpen,
                        onControlDrawerOpenChange = { controlDrawerOpen = it },
                        allSourcesAsync = allSourcesAsync,
                        onScopeChange = { async ->
                            allSourcesAsync = async
                            statusMessage = if (async) "异步模式：单路操作仅本路" else "同步模式：单路操作带动全局"
                        },
                        onSyncRestore = {
                            // 恢复 = 回到完全同步状态：作用域回同步档 + 位置对齐 + 每路速度重置回全局速度
                            allSourcesAsync = false
                            sourceSpeeds.clear()
                            coordinator.restoreAllSpeedsTo(playbackSpeed)
                            coordinator.syncRestore(logicalPositionMs, SystemClock.elapsedRealtime(), resume = isPlaying)
                            saveSession()
                            statusMessage = "已同步恢复：全部路重新对齐到逻辑位置"
                        },
                        sessionName = currentSessionName,
                        // 任一路在播：异步档逐路起播/暂停时意图位不动，工具条隐藏与图标读实际播放态
                        anySourcePlaying = anySourcePlayingState,
                        // 全播完：工具栏左固定键切「重播全部」（判据与 togglePlayback 全播完分支同源）
                        allEnded = allSourcesEndedState,
                        toolbarConfig = toolbarConfig,
                        // 轻量步进 seek（stepSeekAll）不标记 coordinator 的 pending seek，seekTo 重定位的 BUFFERING
                        // 会漏过 isSeeking 抑制 → 单点步进闪转圈/自动隐藏收走控件。叠加步进收敛窗把它也当 seek
                        isSeeking = isSeeking ||
                            SystemClock.elapsedRealtime() - lastStepSeekAtMs < StepSeekConvergeWindowMs,
                        isMuted = isMuted,
                        stepMs = stepMs,
                        stepMode = stepMode,
                        stepFrames = stepFrames,
                        referenceFrameRate = referenceFrameRate(),
                        onStepModeChange = { mode -> stepMode = mode; saveSession() },
                         onChooseVideos = { pickVideos.launch(VideoSelection.acceptedMimeTypes) },
                         onToggleScreenOrientation = {
                             // 直切=临时动作：只改运行态不写偏好，重启/重开回到设置页所选
                             val landscapeNow = resources.configuration.orientation ==
                                 android.content.res.Configuration.ORIENTATION_LANDSCAPE
                             requestedOrientation =
                                 if (landscapeNow) android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
                                 else android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                         },
                         resizeMode = videoResizeMode,
                         onResizeModeChange = { videoResizeMode = it },
                         onReloadSource = ::reloadSource,
                         onReplaceSource = { id ->
                             val idx = id.substringAfterLast('-').toIntOrNull() ?: -1
                             if (idx in selectedUris.indices) {
                                 pendingReplaceIndex = idx
                                 singleVideoPicker.launch(arrayOf("video/*"))
                             }
                         },
                         controls = PerVideoControls(
                            // 工作区的逐路控件恒可用；检查页那边才用 enabled=false 关掉。
                            // 显式写出（原先靠默认值 true）——否则这条会被「漏传=静默默认」
                            // 覆盖，40 个字段里就它没接线也看不出来。
                            enabled = true,
                             // 手势读 controls.brightness / controls.onBrightnessChange（左侧亮度竖滑）。
                             // 原先这两项漏传 → 用的是 data class 默认值（1f / 空实现），亮度手势等于没接线。
                             brightness = screenBrightness,
                             onBrightnessChange = ::applyBrightness,
                             isMuted = isMuted,
                             holdSpeed = holdSpeed,
                             // 长按态要画在**视频区居中顶部**（比控制层更靠内），且必须实时——
                             // 放在位置循环里走 syncTelemetry 会被 seek 冻结逻辑掩盖（冻结时不下发）。
                             holdActive = holdActiveState,
                             holdSourceId = holdSourceState,
                             markers = markers,
                             loopStartMs = activeLoopRange?.startMs ?: -1L,
                             loopEndMs = activeLoopRange?.endMs ?: -1L,
                             isSourceDetached = { sourceId -> coordinator.isSourceDetached(sourceId) },
                             onSourceDetach = { sourceId ->
                                 coordinator.markSourceDetached(sourceId)
                                 // 独立标记随会话持久化：不存盘则退出后丢（detachedSources 存档为空）
                                 saveSession()
                             },
                             onSourceReattach = ::reattachSource,
                             onPlayPause = ::togglePlayback,
                             isSourcePlaying = { sourceId -> coordinator.isSourcePlaying(sourceId) },
                             onToggleSourcePlay = { sourceId ->
                                 val activeRange = players.take(selectedUris.size)
                                 val allEnded = activeRange.isNotEmpty() && activeRange.all { it.playbackState == Player.STATE_ENDED }
                                 when {
                                     // 全部播完：逻辑轴已在尾部，任何播放入口都升级为全局重播
                                     allEnded -> togglePlayback()
                                     // 异步档/该路独立/该路已播完：单路语义——短路播完可单路从头重看并变独立路
                                     // （否则同步档短路也被拖进全局 togglePlayback → allActiveSourcesReady() 恒 false → 卡「等待准备」）
                                     allSourcesAsync || coordinator.isSourceDetached(sourceId) || coordinator.isSourceEnded(sourceId) ->
                                         coordinator.toggleSourcePlay(sourceId, logicalPositionMs)
                                     // 同步档：作用于同步集合的播放/暂停。
                                     // 不能用 togglePlayback——那是工具栏的「全部」语义，
                                     // 会把独立路一起停掉（用户报障：同步档双击传导到独立视频）
                                     else -> toggleSyncPlayback()
                                 }
                             },
                             // 读汇聚后的 state 而不是 coordinator.isSourceEnded：后者的裸 ExoPlayer
                             // 状态不产生 Compose 订阅，播完事件驱动不了重组、重播钮永远不出现
                             // （与 anySourcePlayingState 同类，见该字段注释）
                             isEnded = { sourceId -> sourceId in endedSourcesState },
                             autoReplay = autoReplay,
                             onSourceSeekCommit = ::sourceSeekCommit,
                             onSourceSeekPreview = ::previewSourceSeek,
                             onSourceSeekStart = ::sourceSeekStart,
                             onSourceSeekEnd = ::sourceSeekEnd,
                             onSourceSeekCancel = ::sourceSeekCancel,
                             sourceSeekPreviewFor = sourceSeekPreviewSource,
                             sourceSeekPreview = sourceSeekPreview,
                             sourceVolumeOpenFor = sourceVolumeOpenFor,
                             onSourceVolumeOpenChange = { sourceVolumeOpenFor = it },
                             sourcePositionMs = { sourceId ->
                                 val position = if (coordinator.isSourceDetached(sourceId)) coordinator.sourcePositionMs(sourceId)
                                 else sourceLogicalPosition(sourceId)
                                 val duration = coordinator.sourceDurationMs(sourceId)
                                 // 短路播完后逻辑轴仍继续推进；tile 时间/进度固定在该媒体的真实尾部
                                 if (duration > 0L) position.coerceIn(0L, duration) else position
                             },
                             sourceDurationMs = { sourceId -> coordinator.sourceDurationMs(sourceId) },
                             onToggleMute = { sourceId ->
                                 val newMuted = !(sourceMutedSources[sourceId] ?: false)
                                 sourceMutedSources[sourceId] = newMuted
                                 coordinator.setSourceMuted(sourceId, newMuted)
                                 saveSession()
                             },
                             isSourceMuted = { sourceId -> sourceMutedSources[sourceId] ?: false },
                             sourceVolume = { sourceId -> sourceVolumes[sourceId] ?: 100 },
                             onSourceVolumeChange = { sourceId, pct ->
                                 sourceVolumes[sourceId] = pct
                                 coordinator.setSourceVolume(sourceId, pct / 100f)
                                 // 手势拖动每帧都会回调一次；saveSession 是全量序列化 + 写盘，
                                 // 每帧调等于拖动期间持续做磁盘 I/O（旧路径是点滑杆、调用频次低得多）。
                                 // 改节流：拖动中不写，松手后 400ms 落一次。
                                 scheduleVolumePersist()
                             },
                             onAddMarker = {
                                 markers += ObservationMarker(logicalPositionMs, "标记")
                                 statusMessage = MarkerFeedback.added
                                 saveSession()
                             },
                             onStep = ::stepSource,
                             stepFeedbackLabel = {
                                 if (stepMode == com.guanlan.compare.playback.StepMode.FRAME) {
                                     "$stepFrames 帧"
                                 } else {
                                     "${stepMs / 1000} 秒"
                                 }
                             },
                             onHoldStart = ::startHoldStep,
                             onHoldEnd = ::endHoldStep,
                             sourceSpeed = { sourceId -> coordinator.sourcePlaybackSpeed(sourceId) },
                             onSourceSpeedChange = { sourceId, speed ->
                                 if (allSourcesAsync || coordinator.isSourceDetached(sourceId)) {
                                     // 异步档或该路已独立：仅本路变速。独立路本就脱离同步集合，
                                     // 不同速不会触发纠偏；同步档下改全局速度会连带改变其它路（同名字段不同语义）
                                     sourceSpeeds[sourceId] = speed
                                     coordinator.setSourcePlaybackSpeed(sourceId, speed)
                                     coordinator.markSourceDetached(sourceId)
                                 } else {
                                     // 同步档的同步路：调任何路速度 = 调全局速度，全体一起变速，无漂移。
                                     // 但要清掉 coordinator 内残留的本路覆盖，否则该路仍按旧速度跑、菜单显示也对不上
                                     sourceSpeeds.remove(sourceId)
                                     coordinator.clearSourceSpeed(sourceId)
                                     playbackSpeed = speed
                                     coordinator.setPlaybackSpeed(speed)
                                 }
                                 saveSession()
                             },
                         ),
                         autoReplay = autoReplay,
                         onAutoReplayChange = {
                             autoReplay = it
                             statusMessage = if (it) "自动重播已开启：播完回到片头" else "自动重播已关闭"
                         },
                         onReturnHome = {
                            coordinator.pauseAll()
                            isPlaying = false
                            // 循环播放只在本次工作区会话内有效，不跨会话残留
                            autoReplay = false
                            // 同 performBack：换页 → 转屏 → 最后才做那次同步写盘
                            appDestination = AppDestination.PROJECTS
                            applyOrientation()
                            // 离开前保存当前每路位置/独立/播停态，「回到上次播放状态」下次恢复用
                            saveSession()
                        },
                         resumeUndoSeconds = resumeUndoSeconds,
                         onResumeUndo = ::undoResume,
                         onDismissResumeUndo = ::dismissResumeUndo,
                        inspectionMode = inspectionMode,
                        onInspectionModeChange = { inspectionMode = it; saveSession() },
                        blinkIntervalMs = blinkIntervalMs,
                        onBlinkIntervalChange = { blinkIntervalMs = it; saveSession() },
                        displayMode = displayMode,
                        onDisplayModeChange = { displayMode = it; saveSession() },
                        gestureSettings = gestureSettings,
                        onGestureSettingsChange = { next -> gestureSettings = next; saveGestureSettings(next) },
                        predictiveBackEnabled = predictiveBackEnabled,
                        onOpenSettings = ::openSettings,
                        settingsOpen = settingsOpen,
                        overlayOpacity = overlayOpacity,
                        onOverlayOpacityChange = { overlayOpacity = it },
                        wipePosition = wipePosition,
                        onWipePositionChange = { wipePosition = it },
                        onPlayPause = ::togglePlayback,
                        loopDraftStartMs = loopDraftStartMs,
                        loopDraftEndMs = loopDraftEndMs,
                        panelMessage = panelMessage,
                        panelMessageAction = panelMessageAction,
                        onPanelMessageAction = ::undoPanelAction,
                        loopRanges = loopRanges,
                        activeLoopIndex = activeLoopIndex,
                        onSetLoopStart = {
                            loopDraftStartMs = logicalPositionMs.coerceIn(0L, durationMs.coerceAtLeast(0L))
                            setPanelMessage("起点已设，再设终点后点 + 添加")
                        },
                        onSetLoopEnd = {
                            if (loopDraftStartMs < 0L) {
                                // 起点未设时设终点：终点值恒大于 -1，会误报「已设」，必须拦截
                                setPanelMessage("请先用旗标设起点")
                            } else {
                                val pos = logicalPositionMs.coerceIn(0L, durationMs.coerceAtLeast(0L))
                                if (pos > loopDraftStartMs) {
                                    loopDraftEndMs = pos
                                    setPanelMessage("终点已设，点 + 添加")
                                } else {
                                    setPanelMessage("终点需晚于起点（当前 ${formatTimeMs(logicalPositionMs)} ≤ 起点 ${formatTimeMs(loopDraftStartMs)}）")
                                }
                            }
                        },
                        onAddLoop = {
                            if (loopDraftStartMs < 0L || loopDraftEndMs <= loopDraftStartMs) {
                                setPanelMessage("区间无效：先用旗标设好起点与终点")
                            } else {
                                loopRanges = loopRanges + LoopRange(loopDraftStartMs, loopDraftEndMs)
                                loopDraftStartMs = -1L
                                loopDraftEndMs = -1L
                                setPanelMessage("已添加循环 ${loopRanges.size}")
                                saveSession()
                            }
                        },
                        onToggleLoop = { index ->
                            activeLoopIndex = if (activeLoopIndex == index) -1 else index
                            setPanelMessage(if (activeLoopIndex >= 0) "已开始循环，到终点自动回跳" else "已停止循环")
                        },
                        onDeleteLoop = { index ->
                            if (index in loopRanges.indices) {
                                val removed = loopRanges[index]
                                val removedActive = activeLoopIndex == index
                                val removedActiveIndex = activeLoopIndex
                                loopRanges = loopRanges.filterIndexed { i, _ -> i != index }
                                if (activeLoopIndex == index) activeLoopIndex = -1
                                else if (activeLoopIndex > index) activeLoopIndex -= 1
                                saveSession()
                                // 撤销：塞回原位并恢复该行的激活态；反馈行消失时真丢
                                pendingLoopUndo = {
                                    loopRanges = buildList {
                                        addAll(loopRanges)
                                        add(index, removed)
                                    }
                                    if (removedActive) activeLoopIndex = index
                                    else if (removedActiveIndex > index) activeLoopIndex += 1
                                    saveSession()
                                }
                                panelMessage = "已删除循环 ${index + 1}"
                                panelMessageAction = "撤销"
                            }
                        },
                        onClearLoop = {
                            // 清除全部预设并退出循环（可撤销）
                            val removedRanges = loopRanges
                            val removedActiveIndex = activeLoopIndex
                            loopRanges = emptyList()
                            activeLoopIndex = -1
                            saveSession()
                            pendingLoopUndo = {
                                loopRanges = removedRanges
                                activeLoopIndex = removedActiveIndex
                                saveSession()
                            }
                            panelMessage = "已清除全部循环"
                            panelMessageAction = "撤销"
                        },
                        onUpdateLoop = { index, updated ->
                            if (index in loopRanges.indices) {
                                loopRanges = loopRanges.toMutableList().also { it[index] = updated }
                                saveSession()
                            }
                        },
                         onReferenceSourceChange = { sourceId ->
                             clearInspectionEvidence()
                             referenceSource = sourceId
                            refreshReferenceTimeline()
                            analysisTargetSource = AnalysisTarget.resolve(
                                sourceId,
                                analysisTargetSource,
                                selectedUris.indices.map { "video-$it" },
                            )
                            saveSession()
                        },
                        offsetsMs = offsetsMs,
                        onOffsetChange = ::updateOffset,
                         onStepChange = { stepMs = it; saveSession() },
                         onStepFramesChange = { stepFrames = it; saveSession() },
                         holdSpeed = holdSpeed,
                         onHoldSpeedChange = { holdSpeed = it; persistHoldSpeed() },
                         playbackSpeed = playbackSpeed,
                         onPlaybackSpeedChange = { playbackSpeed = it; coordinator.setPlaybackSpeed(it); saveSession() },
                        onMuteChange = { muted ->
                            isMuted = muted
                            coordinator.setMuted(muted)
                            saveSession()
                        },
                        audioVolumePercent = audioVolumePercent,
                        onAudioVolumeChange = { percent ->
                            audioVolumePercent = percent
                            coordinator.setAudioVolume(ReferenceTimeline.playerVolume(percent.toInt()))
                            saveSession()
                        },
                        activeOperationMessage = activeOperation?.progress,
                        analysisMessage = analysisMessage,
                        analysisMetricSnapshot = analysisMetricSnapshot,
                        statusMessage = statusMessage,
                        onDismissStatus = { statusMessage = null },
                        snackbarActionLabel = if (markerUndoPending != null) "撤销" else null,
                        onSnackbarResult = { performed ->
                            markerUndoPending?.let { (index, marker) ->
                                if (performed) {
                                    markers.add(index.coerceAtMost(markers.size), marker)
                                    saveSession()
                                }
                                markerUndoPending = null
                            }
                        },
                        inspectionPositionMs = inspectionPositionMs,
                        onAnalyzeFrame = ::analyzeCurrentFrame,
                        onDismissAnalysis = { analysisMessage = null },
                         frameInspectionPair = frameInspectionPair,
                         onSaveObservation = ::saveObservation,
                         onCaptureReferenceFrame = ::captureReferenceFrame,
                         onSaveDifferenceFrame = ::saveDifferenceFrame,
                         isVideoOverlayEnabled = isVideoOverlayEnabled,
                         onVideoOverlayEnabledChange = { isVideoOverlayEnabled = it; saveSession() },
                         performanceOverlayEnabled = performanceOverlayEnabled,
                         onPerformanceOverlayEnabledChange = { enabled ->
                             performanceOverlayEnabled = enabled
                             saveSession()
                         },
                         performanceStates = performanceStates,
                         readyStates = readyStates,
                         blockedStates = blockedStates,
                         advancedMetricsExpanded = advancedMetricsExpanded,
                         onAdvancedMetricsExpandedChange = { expanded ->
                             advancedMetricsExpanded = expanded
                             saveSession()
                         },
                        onRoleChange = ::updateSourceRole,
                        alignmentMode = alignmentMode,
                         onAlignmentModeChange = { alignmentMode = it; clearInspectionEvidence(); saveSession() },
                         isFrameOperationRunning = isFrameOperationRunning,
                         playbackTelemetry = playbackTelemetry,
                         syncTelemetry = syncTelemetry,
                         analysisTargetSource = analysisTargetSource,
                         onAnalysisTargetChange = { target ->
                             clearInspectionEvidence()
                             analysisTargetSource = target
                            // 切目标后重新提取 pair，检查方式立即对新目标生效
                            extractInspectionPair()
                            saveSession()
                        },
                        markers = markers,
                        onAddMarker = { label ->
                            markers += ObservationMarker(logicalPositionMs, label)
                            statusMessage = MarkerFeedback.added
                            saveSession()
                        },
                        onDeleteMarker = { index ->
                            if (index in markers.indices) {
                                // D-08：删错可撤销，暂存被删标记与位置
                                markerUndoPending = index to markers.removeAt(index)
                                statusMessage = "已删除标记"
                                saveSession()
                            }
                        },
                        onUpdateMarkerNote = { index, note ->
                            if (index in markers.indices) {
                                markers[index] = markers[index].copy(note = note.trim())
                                saveSession()
                            }
                        },
                        onSeekMarker = ::moveInspectionPosition,
                        roiRect = roiRect,
                        onRoiChange = {
                            analysisMessage = null
                            analysisMetricSnapshot = null
                            roiRect = it
                            saveSession()
                        },
                      )
                }
                // ── 设置整屏页（顶层覆盖层）─────────────────────────────────────
                // 为什么盖在最外层而不是进了 AppDestination：设置页没有视频表面可飞，
                // 插进 flip/预测返回的状态机会让「离场页缩 0.9 + 右移」作用在一张纯设置页上；
                // 覆盖层则保证项目库/播放器**全程留在组合里**（PlayerView 表面不搬迁 → 不黑帧）。
                // 打开时暂停全部播放器、关闭时恢复（整屏后视频不可见，继续播只耗解码与电）。
                // 设置页的底层暗化：设置页是「盖在最上面的整页覆盖层」，
                // 与工作区→项目库、工作区→检查页一样，离场时底层要被压暗
                // （不放 scrim 时设置页飞走、底下的播放器/项目库是全亮的，比原生返回预览亮一档）。
                // 只在预测返回进行中画（与工作区 `predictiveFlipOn` 同一语义）：
                // 平常打开设置页时它是整屏不透明页，垫一层黑影没有意义，还会在淡入期压暗底层。
                //
                // ⚠ 必须叠 `settingsOpen`：这一层是**独立于设置页之外**画的（AnimatedVisibility
                // 消失后它照样在），只要进度被哪条路径留在 (0,1) 就会**永久压暗底下的播放器**——
                // 用户报的「设置页返回后还是变暗」。设置页开着时它被整屏页盖住、本来也看不见，
                // 所以这个门不会误伤任何可见状态；关页后则彻底杜绝残留黑罩。
                if (settingsOpen &&
                    (settingsPredictiveProgress.floatValue > 0f || settingsPredictiveFling.floatValue > 0f)
                ) {
                    Box(
                        Modifier.fillMaxSize().graphicsLayer {
                            alpha = com.guanlan.compare.navigation.PredictiveBackMotion
                                .backgroundScrimAlpha(
                                    com.guanlan.compare.navigation.PredictiveBackMotion.mergedProgress(
                                        settingsPredictiveProgress.floatValue, settingsPredictiveFling.floatValue,
                                    )
                                )
                        }.background(androidx.compose.ui.graphics.Color.Black),
                    )
                }
                androidx.compose.animation.AnimatedVisibility(
                    visible = settingsOpen,
                    // 进场不淡入：位移已由 beginSettingsEntryAnimation() 承担，
                    // 叠加淡入会在头 150ms 里把半透明的整页压在 4 路视频上（观感发虚）。
                    // 参考实现 `slideInHorizontally` 本身也不淡入，工作区那只同样 `alpha = 1f`。
                    // 退场保持淡出不变。
                    enter = androidx.compose.animation.EnterTransition.None,
                    exit = androidx.compose.animation.fadeOut(),
                ) {
                    // 复位只有两个安全时机，缺一不可（两个都踩过）：
                    //   ① 这里（覆盖层真正离开组合）：此时淡出已结束，复位不会画出旧画面。
                    //      若改到 `settingsOpen=false` 同拍复位，淡出期间离场页恢复 identity → 闪一下。
                    //   ② `openSettings()` 里强制清零：退场动画期间重开设置时，覆盖层是被**复用**
                    //      的，onDispose 永不触发，progress 会停在 1 → 整页被平移到屏外 → 点不到 ×。
                    androidx.compose.runtime.DisposableEffect(Unit) {
                        onDispose {
                            settingsPredictiveProgress.floatValue = 0f
                            settingsPredictiveFling.floatValue = 0f
                        }
                    }
                    // 返回预测动效与页面级同源（`PredictiveBackMotion`）：跟手缩放 + 右移 + 圆角，
                    // 提交段飞出并淡掉。没这个当「手势预测返回」时系统只画默认的整屏淡出，
                    // 在 4 路视频之上很容易被当成「没反应」。
                    // 圆角取设备真实窗口圆角，与工作区/检查页同源（口径不一致时设置页飞出去会「更方」）
                    val settingsDeviceCorner = com.guanlan.compare.navigation.rememberDeviceCornerRadiusDp()
                    val settingsFlip = Modifier.graphicsLayer {
                        val p = settingsPredictiveProgress.floatValue
                        val f = settingsPredictiveFling.floatValue
                        val scale = com.guanlan.compare.navigation.PredictiveBackMotion.foregroundScale(p)
                        scaleX = scale
                        scaleY = scale
                        val shift = com.guanlan.compare.navigation.PredictiveBackMotion
                            .foregroundShiftPx(p, size.width)
                        // 离场（手势/提交）位移
                        val exiting = shift + f * (
                            com.guanlan.compare.navigation.PredictiveBackMotion
                                .flingTargetPx(size.width) - shift
                            )
                        // 进场位移：从整屏外滑入，用与离场同一套位移原语（p=1 恰是一屏宽）。
                        // 两个量都只在这里的绘制期读（本块就是 graphicsLayer 的 lambda），
                        // 不进组合期 —— 否则动画每帧重组整个覆盖层。
                        val entering = if (settingsEntryActive) {
                            com.guanlan.compare.navigation.PredictiveBackMotion
                                .foregroundShiftPx(settingsEntryProgress.floatValue, size.width)
                        } else 0f
                        translationX = exiting + entering
                        alpha = 1f
                        val r = com.guanlan.compare.navigation.PredictiveBackMotion
                            .foregroundCornerRadiusDp(p, settingsDeviceCorner).dp
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(r)
                        clip = true
                    }
                    androidx.compose.material3.Surface(
                        Modifier.fillMaxSize().then(settingsFlip),
                        color = MaterialTheme.colorScheme.background,
                    ) {
                        // 「编辑工具栏」弹窗：托管在 MainActivity（toolbarConfig 的唯一真相也在这里）
                        if (toolbarEditorOpen) {
                            ToolbarEditorDialog(
                                initial = toolbarConfig,
                                onConfirm = {
                                    toolbarConfig = it
                                    toolbarEditorOpen = false
                                },
                                onDismiss = { toolbarEditorOpen = false },
                            )
                        }
                        SettingsScreen(
                            onOpenToolbarEditor = { toolbarEditorOpen = true },
                            // 覆盖层淡出期间 composable 仍活着：返回处理器必须同步让位，
                            // 否则它会吃掉页面级返回（只把子页置空，用户看不到任何变化）
                            overlayVisible = settingsOpen,
                            decoderMode = decoderMode,
                            onDecoderModeChange = ::applyDecoderMode,
                            resumeLastState = resumeLastState,
                            onResumeLastStateChange = ::persistResumeLastState,
                            predictiveBackEnabled = predictiveBackEnabled,
                            onPredictiveBackEnabledChange = ::persistPredictiveBack,
                            themeMode = themeMode,
                            onThemeModeChange = { mode ->
                                themeMode = mode
                                getPreferences(MODE_PRIVATE).edit().putString("theme_mode", mode.name).apply()
                            },
                            toneSeed = toneSeed,
                            onToneSeedChange = ::persistToneSeed,
                            customSeed = customSeed,
                            onCustomSeedChange = ::persistCustomSeed,
                            tonePalette = tonePalette,
                            onTonePaletteChange = ::persistTonePalette,
                            screenOrientation = screenOrientationPref,
                            onScreenOrientationChange = ::setOrientationPref,
                            gestureSettings = gestureSettings,
                            onGestureSettingsChange = { next -> gestureSettings = next; saveGestureSettings(next) },
                            crashReportAvailable = crashReportAvailable,
                            onExportCrashReport = ::exportCrashReport,
                            onExportRuntimeLog = ::exportRuntimeLog,
                            exportInFlight = exportInFlight,
                            crashReportTargetPath = crashReportTargetPath(),
                            exportFeedback = exportFeedback,
                            onDismissExportFeedback = { exportFeedback = null },
                            onDismiss = { closeSettings() },
                        )
                    }
                }
            }
        }
    }


    override fun onSaveInstanceState(outState: Bundle) {
        outState.putStringArrayList(VIDEO_URIS_KEY, ArrayList(selectedUris.map(Uri::toString)))
        outState.putLong(POSITION_KEY, logicalPositionMs)
        outState.putLong("inspection_position", inspectionPositionMs)
        outState.putString(REFERENCE_SOURCE_KEY, referenceSource)
        outState.putLongArray(OFFSET_VALUES_KEY, selectedUris.indices.map { offsetsMs["video-$it"] ?: 0L }.toLongArray())
        outState.putLong(STEP_MS_KEY, stepMs)
        outState.putInt("step_frames", stepFrames)
        outState.putBoolean("frame_step_mode", stepMode == StepMode.FRAME)
        outState.putBoolean(MUTED_KEY, isMuted)
        outState.putLong(AUDIO_VOLUME_KEY, audioVolumePercent)
        outState.putBoolean(VIDEO_OVERLAY_KEY, isVideoOverlayEnabled)
        outState.putBoolean(PERFORMANCE_OVERLAY_KEY, performanceOverlayEnabled)
        outState.putString(DISPLAY_MODE_KEY, displayMode.name)
        outState.putString(DESTINATION_KEY, appDestination.name)
        outState.putFloat("playback_speed", playbackSpeed)
        outState.putInt(ORIENTATION_KEY, requestedOrientation)
        outState.putString(ANALYSIS_TARGET_KEY, analysisTargetSource)
        super.onSaveInstanceState(outState)
    }

    override fun onStop() {
        super.onStop()
        // 退到后台/被杀前保存当前每路位置，「回到上次播放状态」下次恢复用
        if (appDestination == AppDestination.COMPARE) saveSession()
    }

    override fun onDestroy() {
        positionJob?.cancel()
        mediaLoadJob?.cancel()
        restorePositionJob?.cancel()
        seekPreviewRequests.close()
        seekPreviewJob?.cancel()
        seekPreviewSession?.close()
        seekPreviewSession = null
        seekPreviewSessionKey = null
        players.forEach(ExoPlayer::release)
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleShareIntent(intent)
    }

    private fun handleShareIntent(intent: Intent?) {
        if (intent == null) return
        val videos = intent.shareStreamUris()?.takeIf { it.isNotEmpty() } ?: return
        val limited = VideoSelection.limitForComparison(videos)
        if (VideoSelection.canStartComparison(limited.size)) {
            if (videos.size > limited.size) {
                statusMessage = "分享包含 ${videos.size} 个视频，最多支持 4 路，已导入前 ${limited.size} 个"
            }
            var persistFailed = 0
            limited.forEach { uri ->
                runCatching {
                    contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }.onFailure {
                    persistFailed++
                    crashReporter.record("uri:persist-share ${it.javaClass.simpleName}")
                }
            }
            if (persistFailed > 0) {
                statusMessage = "$persistFailed 个分享视频不支持持久访问，重启后可能需要重新导入"
            }
            loadVideos(limited)
        }
    }

    private fun updateSourceRole(sourceId: String, role: SourceRole) {
        val index = sourceId.substringAfterLast('-').toIntOrNull() ?: return
        val updatedRoles = SourceRolePolicy.assignRole(sourceRoles, index, role)
        sourceRoles = updatedRoles
        val referenceIndex = updatedRoles.indexOf(SourceRole.REF)
        if (referenceIndex >= 0) {
            val newReferenceSource = "video-$referenceIndex"
            if (newReferenceSource != referenceSource) {
                analysisMessage = null
                analysisMetricSnapshot = null
                referenceSource = newReferenceSource
                refreshReferenceTimeline()
                analysisTargetSource = AnalysisTarget.resolve(
                    referenceSource,
                    analysisTargetSource,
                    selectedUris.indices.map { "video-$it" },
                )
            }
        }
        saveSession()
    }

    /**
     * 会话恢复的**起始状态**：必须在 `setMediaItem(item, pos)` 之前就位，
     * 否则算出的起播位置会缺偏移、独立路会被当成同步路（表现=「先从头跳一下」）。
     */
    private data class RestoreStart(
        val logicalPositionMs: Long,
        val offsetsMs: List<Long>,
        val detachedPositions: Map<String, Long>,
    )

    /** 读取分享意图中的视频 URI。API 33+ 走新签名，低版本保留旧签名。 */
    /** 读取分享意图中的视频 URI。API 33+ 走新签名，低版本保留旧签名。 */
    private fun Intent.shareStreamUris(): List<Uri>? {
        val stream: List<Uri>? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            when (action) {
                Intent.ACTION_SEND -> getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)?.let(::listOf)
                Intent.ACTION_SEND_MULTIPLE -> getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
                else -> null
            }
        } else {
            @Suppress("DEPRECATION")
            when (action) {
                Intent.ACTION_SEND -> getParcelableExtra<Uri>(Intent.EXTRA_STREAM)?.let(::listOf)
                Intent.ACTION_SEND_MULTIPLE -> getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)
                else -> null
            }
        }
        return stream?.filterNotNull()?.filter { isVideoUri(it) }
    }

    private fun loadVideos(
        uris: List<Uri>,
        initialRoles: List<SourceRole>? = null,
        persistSession: Boolean = true,
        /**
         * 会话恢复用的起始位置（逻辑位 + 各路偏移 + 独立路位置）。
         *
         * ⚠ 为什么必须**传进来**而不是恢复完再 seek：`setMediaItem(item, pos)` 的 pos 只能在
         * prepare 之前给。而恢复链原本的顺序是「loadVideos → 恢复 offsets/detached → 事后 seek」，
         * 于是 setMediaItem 那一刻 offsets 还是空的、独立路标记也还没恢复 —— 算出来的位置全错
         * （同步路缺偏移、独立路被当成同步路），用户看到的就是「先从头跳一下」。
         */
        restore: RestoreStart? = null,
    ) {
        val generation = ++mediaLoadGeneration
        crashReporter.record("load:start count=${uris.size}")
        coordinator.pauseAll()
        mediaLoadJob?.cancel()
        // 新会话不继承上个会话的工具栏循环开关
        autoReplay = false
        // 同上：新会话回到默认工具栏布局
        toolbarConfig = ToolbarConfig.DEFAULT
        isPlayingState = false
        anySourcePlayingState = false
        // 新会话必须清空播完态：留着上一个会话的 id 会让新导入的路一进页面就显示「重播」
        endedSourcesState = emptySet()
        allSourcesEndedState = false
        logicalPositionState = 0L
        selectedUris.clear()
        markers.clear()
        selectedUris.addAll(uris)
        // 进入动画只在**换页**时起：本函数也会被「Activity 重建后恢复」调用
        // （那时已在播放页，再滑一次会是一次多余的整屏位移）。
        val enteringFromAnotherPage = appDestination != AppDestination.COMPARE
        appDestination = AppDestination.COMPARE
        // 与上面赋值同拍：否则这一帧先画一次「已就位的整页」= 用户报的进入闪一下。
        // `LaunchedEffect(appDestination)` 在**组合之后**才跑，只靠它救不了这一帧。
        if (enteringFromAnotherPage) beginEntryAnimation()
        mediaPreparationPending = true
        coordinator.setActiveSources(emptySet())
        seekPreviewCache.clearAndRecycle()
        seekPreviewSession?.close()
        seekPreviewSession = null
        sourceRoles = SourceRolePolicy.normalize(initialRoles.orEmpty(), uris.size)
        referenceSource = "video-" + sourceRoles.indexOf(SourceRole.REF).coerceAtLeast(0)
        currentSessionName = SessionPresentation.referenceVideoName(
            uris.getOrNull(referenceSource.substringAfterLast('-').toIntOrNull() ?: 0)?.let(::displayNameFor),
        )
        inspectionSession = InspectionSessionState(referenceSource = referenceSource, analysisTargetSource = null)
        sourceVolumes.clear()
        sourceMutedSources.clear()
        sourceSpeeds.clear()
        videoMetadata.clear()
        frameInspectionPair = null
        frameInspectionPositionMs = 0L
        analysisMessage = null
        analysisMetricSnapshot = null
        playbackTelemetry.clear()
        syncTelemetry.clear()
        liveBitrateBps.clear()
        bitrateInFlight.clear()
        readyStates.clear()
        blockedStates.clear()
        playableSourceIds = emptySet()
        clearDegraded()
        playCommandIssued = false
        bufferStartsAtMs.clear()
        renderTrackers.clear()
        uris.indices.forEach { index ->
            renderTrackers["video-$index"] = PlaybackPerformanceTracker()
        }
        performanceStates.clear()
        offsetsMs.clear()
        players.forEachIndexed { index, player ->
            if (player.isReleased) return@forEachIndexed
            player.stop()
            player.clearMediaItems()
        }
        mediaLoadJob = lifecycleScope.launch {
            val metadataByUri = withContext(kotlinx.coroutines.Dispatchers.IO) {
                // 显示名 + resolver MIME（两次 binder 查询）都在这里预热：
                // 下面循环里 mediaItemFor() 就只读缓存了，不在主线程再问一次 provider。
                warmUriQueries(uris)
                uris.associateWith { uri -> VideoMetadataReader.read(this@MainActivity, uri) }
            }
            if (generation != mediaLoadGeneration) return@launch
            metadataByUri.forEach { (uri, metadata) ->
                metadata?.let { videoMetadata[uri.toString()] = it }
            }
            val metadataFailed = metadataByUri.values.count { it == null }
            if (metadataFailed > 0) {
                statusMessage = "$metadataFailed 路视频元数据读取失败，已交给播放器直接尝试解码"
            }
            val profiles = uris.map { uri ->
                val metadata = metadataByUri[uri]
                if (metadata == null) {
                    VideoPlaybackProfile(0, 0, VideoDynamicRange.UNKNOWN)
                } else {
                    VideoPlaybackProfile(metadata.width, metadata.height, metadata.dynamicRange, metadata.decoderAvailable)
                }
            }
            val displaySupportsDolbyVision = supportsDolbyVisionDisplay()
            window.colorMode = if (
                displaySupportsHdr() && profiles.any {
                    it.dynamicRange in setOf(VideoDynamicRange.HDR10, VideoDynamicRange.HLG, VideoDynamicRange.DOLBY_VISION)
                }
            ) {
                ActivityInfo.COLOR_MODE_HDR
            } else {
                ActivityInfo.COLOR_MODE_DEFAULT
            }
            playableSourceIds = profiles.mapIndexedNotNull { index, profile ->
                val decision = VideoPlaybackDecisionPolicy.forDevice(
                    profile.dynamicRange,
                    profile.decoderAvailable,
                    displaySupportsDolbyVision,
                )
                if (decision != VideoPlaybackDecision.BLOCK_DOLBY_VISION) "video-$index" else null
            }.toSet()
            coordinator.setActiveSources(playableSourceIds)
            if (playableSourceIds.isEmpty()) {
                mediaPreparationPending = false
                statusMessage = "没有可在当前设备上正确解码的视频"
            }
            // ⚠ 恢复链的参数必须在这里就位，且**早于下面的 setMediaItem**：
            // 偏移决定同步路的起播位置、独立路标记决定它用自己的位置还是逻辑位。
            // 原来这两样都在 loadVideos 返回之后才恢复 → setMediaItem 拿到的是错值。
            val restoreLogicalPos = restore?.logicalPositionMs
            val restoreOffsets = restore?.offsetsMs.orEmpty()
            val restoreDetached = restore?.detachedPositions.orEmpty()
            if (restoreOffsets.isNotEmpty()) {
                restoreOffsets.forEachIndexed { index, offset -> offsetsMs["video-$index"] = offset }
            }
            if (restoreDetached.isNotEmpty()) {
                // 先只标同步集合的排除关系——位置随下面的 setMediaItem(item, pos) 一起落位，
                // 不再需要 queueDetachedPositions 的事后派发（那条路保留给重建/换源）
                restoreDetached.keys.forEach { coordinator.markSourceDetached(it) }
            }
            players.forEachIndexed { index, player ->
                uris.getOrNull(index)?.let { uri ->
                    runCatching {
                        val profile = profiles[index]
                        val decision = VideoPlaybackDecisionPolicy.forDevice(
                            profile.dynamicRange,
                            profile.decoderAvailable,
                            displaySupportsDolbyVision,
                        )
                        if (decision == VideoPlaybackDecision.BLOCK_DOLBY_VISION) {
                            blockedStates["video-$index"] = "设备不支持 Dolby Vision 正确输出"
                            playbackTelemetry["video-$index"] = PlaybackTelemetry(
                                errorMessage = "设备不支持 Dolby Vision 正确输出，无法可靠显示颜色",
                            )
                            return@runCatching
                        }
                        if ("video-$index" !in playableSourceIds) return@runCatching
                        blockedStates.remove("video-$index")
                        player.setMediaItem(
                            mediaItemFor(uri),
                            startPositionFor(
                                index,
                                restoreLogicalPos ?: logicalPositionMs,
                                restoreDetached.ifEmpty { builtDetachedPositions() },
                            ),
                        )
                        player.prepare()
                    }.onFailure { crashReporter.record("load:video-$index ${it.stackTraceToString()}") }
                }
            }
            if (uris.size >= 3) {
                if (decoderMode == DecoderMode.HARDWARE) {
                    val maxDecoders = withContext(kotlinx.coroutines.Dispatchers.IO) {
                        VideoMetadataReader.maxConcurrentHardwareDecoders()
                    }
                    if (maxDecoders < uris.size) {
                        statusMessage = "设备硬件解码器数量（$maxDecoders）少于视频路数（${uris.size}），部分视频可能使用软解或黑屏"
                    }
                } else {
                    // 软解不受硬件解码器数量限制，但多路同时软解依赖 CPU，提示资源面
                    statusMessage = "软解模式：多路同时软解较耗 CPU，高码率视频可能卡顿"
                }
            }
        }
        logicalPositionMs = 0L
        loopRanges = emptyList()
        activeLoopIndex = -1
        loopDraftStartMs = -1L
        loopDraftEndMs = -1L
        referenceSource = "video-" + sourceRoles.indexOf(SourceRole.REF).let { if (it < 0) 0 else it }
        isMuted = false
        stepMs = 5_000L
        stepFrames = 1
        stepMode = StepMode.TIME
        audioVolumePercent = 100L
        playbackSpeed = 1f
        analysisTargetSource = AnalysisTarget.resolve("video-0", null, uris.indices.map { "video-$it" })
        coordinator.setMuted(false)
        coordinator.setAudioVolume(1f)
        if (persistSession) saveSession()
    }

    private fun createExoPlayer(): ExoPlayer {
        // 缓冲：min 10s / max 10s，**不按分辨率或长按态分档**。
        //
        // 为什么不分档：LoadControl 在 ExoPlayer.Builder 时定型、之后不可更换。首次启动时
        // `onCreate` 先建播放器（`videoMetadata` 还空着，元数据在 loadVideos 协程里异步读），
        // 所以「启动 → 播放 → 长按 4x」这条**真机崩溃路径**上判定恒为 false，保守档 10s/10s
        // 从来没生效过（只有切解码方式/换源触发的重建才可能命中，行为还不一致）。
        //
        // 而 max=50s 在倍速下会放大成灾：media3 `DefaultLoadControl.shouldContinueLoading`
        // 在 `playbackSpeed > 1` 时做 `minBufferUs = min(minBufferUs × speed, maxBufferUs)`，
        // 4x 配 max=50s 就是**朝 40s 播放量加载**（4K 15Mbps ≈ 75MB/路），两路叠加把
        // 512MB 堆顶满 → OOM（栈落在 `AsynchronousMediaCodecCallback.flush`，崩点只是
        // 「下一个倒霉的分配处」）。且 `prioritizeTimeOverSizeThresholds = true` 使
        // 这一支**完全绕过 targetBufferBytes 字节上限**，16MB 的字节约束在这个分支不生效。
        // max 收到 10s 后 4x 只加载 10s（≈19MB/路），字节上限也不再被绕过。
        //
        // 分寸：10s 缓冲对本地文件回放足够（要观察的是同步与画质，不是抗网络抖动），
        // 4K 的瓶颈本就是解码墙（3168×1440 实测 2.3fps），深缓冲无收益。
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(10_000, 10_000, 1_000, 5_000)
            .setTargetBufferBytes(16 * 1024 * 1024)
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()
        // 多路加载检查间隔调小：默认 1MB 的检查粒度在并发加载时反应迟钝，官方建议降到 KB 级
        val dataSourceFactory = DefaultDataSource.Factory(this)
        val mediaSourceFactory = ProgressiveMediaSource.Factory(dataSourceFactory)
            .setContinueLoadingCheckIntervalBytes(32 * 1024)
        return ExoPlayer.Builder(this)
            // 关闭「显示器帧率跟随视频帧率」：media3 自 1.3 起默认开启帧率匹配，播放期会经
            // Surface.setFrameRate(fps×速度, FIXED_SOURCE) 把整屏刷新率钉到视频帧率。本项目
            // 4 路源帧率各异（24/25/27/30fps）、各自独立下发，最后一个写入者胜出 → 整个 App
            // （含全部 Compose 滑动/动画）被拖动到 24~30Hz，观感即「与手机刷新率不匹配」。
            // 比对工具要的是四路同拍呈现 + UI 跟手，不要显示器帧率匹配。
            .setVideoChangeFrameRateStrategy(C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_OFF)
            .setLoadControl(loadControl)
            .setMediaSourceFactory(mediaSourceFactory)
            .setRenderersFactory(videoRenderersFactory(this, decoderMode))
            .build()
    }

    /** 切换解码方式：持久化偏好，并立即按新模式重建播放器（decoder 选择不可热替换）。 */
    private fun applyDecoderMode(mode: DecoderMode) {
        if (mode == decoderMode) return
        decoderMode = mode
        getPreferences(MODE_PRIVATE).edit().putString(DecoderMode.PREF_KEY, mode.prefValue).apply()
        rebuildAllPlayers(rebuildNotice = "已切换${mode.label}，正在重新加载")
    }

    /**
     * 释放并重建全部播放器（全新 codec + surface），保留观察状态并恢复位置。
     * 用途：解码方式切换；方向变化后主动重建（SurfaceView 旋转黑屏的唯一可靠解，
     * 用户日志实证：转向后新表面不渲染、playerState 正常，重绑反而引爆 codec ERROR）。
     */
    private fun rebuildAllPlayers(rebuildNotice: String? = null) {
        val resumePosition = logicalPositionMs
        val detachedPositions = selectedUris.indices
            .map { "video-$it" }
            .filter { coordinator.isSourceDetached(it) }
            .associateWith { coordinator.sourcePositionMs(it) }
        coordinator.pauseAll()
        seekPreviewCache.clearAndRecycle()
        players.forEach { runCatching { it.release() }.onFailure { crashReporter.record("decoder:release ${it.javaClass.simpleName}") } }
        players.clear()
        repeat(4) { players += createExoPlayer() }
        coordinator = PlaybackCoordinator(players.mapIndexed { index, player ->
            Media3PlayerController("video-$index", player)
        }) { message ->
            RuntimeLog.log("coord: $message")
        }
        attachPlayerListeners()
        if (selectedUris.size >= 2) {
            // 工作区切换：保留观察状态（标记/ROI/偏移/角色/分析目标），仅重建播放器重载当前视频
            readyStates.clear()
            bufferStartsAtMs.clear()
            clearDegraded()
            renderTrackers.clear()
            playCommandIssued = false
            coordinator.setActiveSources(playableSourceIds)
            restorePerSourcePlaybackState(detachedPositions)
            players.forEachIndexed { index, player ->
                selectedUris.getOrNull(index)?.let { uri ->
                    runCatching {
                        player.setMediaItem(
                            mediaItemFor(uri),
                            startPositionFor(index, resumePosition, detachedPositions),
                        )
                        player.prepare()
                    }.onFailure { crashReporter.record("decoder:reload-video-$index ${it.stackTraceToString()}") }
                }
            }
            rebuildNotice?.let { statusMessage = it }
            restorePositionAfterReload(resumePosition, detachedPositions)
        }
        RuntimeLog.log("players:rebuildAll done pos=$resumePosition")
    }

    private fun reloadSource(videoId: String) {
        val index = videoId.substringAfterLast('-').toIntOrNull() ?: return
        if (index !in players.indices || index !in selectedUris.indices) return
        // 统一恢复链：先清错误态与降级集合，重载后由 READY 回调重新纳入就绪集合
        setDegraded(videoId, false)
        playbackTelemetry.remove(videoId)
        readyStates[videoId] = false
        bufferStartsAtMs.remove(videoId)
        // 重载前记住该路位置：原先 reload 不记账，重载后播放器回到 0——
        // 参考路归零会把逻辑位置拖回 0（表现为"参考路重载后从头播放"），
        // 非参考路则被纠偏按逻辑轴 reseek 拉回（表现为"缓冲很久"）。两者同一根因。
        val resumeAtMs = players[index].currentPosition
        val wasPlaying = players[index].isPlaying
        runCatching {
            val player = players[index]
            player.stop()
            player.setMediaItem(mediaItemFor(selectedUris[index]), resumeAtMs)
            player.prepare()
        }.onFailure { crashReporter.record("reload-video-$index ${it.stackTraceToString()}") }
        // 等该路自己 READY 后 seek 回原位（只动这一路，不触发全体 seek）：
        // 复用 rebuildAllPlayers 的"等就绪再回写"思路，但作用域限本路
        lifecycleScope.launch {
            val deadline = SystemClock.elapsedRealtime() + com.guanlan.compare.playback.ReloadRestorePolicy.TIMEOUT_MS
            while (SystemClock.elapsedRealtime() < deadline) {
                if (players[index].playbackState == Player.STATE_READY) {
                    players[index].seekTo(
                        com.guanlan.compare.playback.ReloadRestorePolicy.targetPositionMs(
                            resumeAtMs,
                            players[index].duration,
                        ),
                    )
                    if (wasPlaying) players[index].play() else players[index].pause()
                    RuntimeLog.log("reload:seekTo src=$videoId pos=$resumeAtMs")
                    return@launch
                }
                delay(50L)
            }
            RuntimeLog.log("reload:seekTo timeout src=$videoId pos=$resumeAtMs")
        }
        statusMessage = "第 ${index + 1} 路已重新加载（回到 ${resumeAtMs / 1000}s）"
    }

    private fun replaceSingleVideo(index: Int, newUri: Uri) {
        if (index !in selectedUris.indices) return
        clearInspectionEvidence()
        val resumePosition = logicalPositionMs
        val detachedPositions = selectedUris.indices
            .map { "video-$it" }
            .filter { coordinator.isSourceDetached(it) }
            .associateWith { coordinator.sourcePositionMs(it) }
        val oldUri = selectedUris.getOrNull(index)
        runCatching {
            contentResolver.takePersistableUriPermission(newUri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }.onFailure { crashReporter.record("uri:persist-replace ${it.javaClass.simpleName}") }
        lifecycleScope.launch {
            val meta = withContext(kotlinx.coroutines.Dispatchers.IO) {
                VideoMetadataReader.read(this@MainActivity, newUri)
            }
            if (meta != null) videoMetadata[newUri.toString()] = meta
            if (oldUri != null && oldUri != newUri) videoMetadata.remove(oldUri.toString())
            selectedUris[index] = newUri
            coordinator.pauseAll()
            seekPreviewCache.clearAndRecycle()
            players.forEach { runCatching { it.release() }.onFailure { crashReporter.record("replace:release ${it.javaClass.simpleName}") } }
            players.clear()
            repeat(4) { players += createExoPlayer() }
            coordinator = PlaybackCoordinator(players.mapIndexed { i, player ->
                Media3PlayerController("video-$i", player)
            }) { message ->
                RuntimeLog.log("coord: $message")
            }
            attachPlayerListeners()
            readyStates.clear()
            bufferStartsAtMs.clear()
            clearDegraded()
            renderTrackers.clear()
            playCommandIssued = false
            coordinator.setActiveSources(playableSourceIds)
            restorePerSourcePlaybackState(detachedPositions)
            players.forEachIndexed { i, player ->
                val u = selectedUris.getOrNull(i)
                if (u != null) {
                    runCatching {
                        player.setMediaItem(mediaItemFor(u), startPositionFor(i, resumePosition, detachedPositions))
                        player.prepare()
                    }.onFailure { crashReporter.record("replace:reload-video-$i ${it.stackTraceToString()}") }
                }
            }
            statusMessage = "第 ${index + 1} 路已替换（保留角色与偏移）"
            restorePositionAfterReload(resumePosition, detachedPositions)
            saveSession()
        }
    }


    /**
     * 从 setMediaItem 到真正 READY 之间的**起播位置**（ms）。
     *
     * 为什么需要它：`setMediaItem(uri)` 的起点恒为 0，只能靠 prepare 完成后再 `seekTo`
     * 追回去——用户看到的就是「先从头开始再跳一下」。media3 提供了
     * `setMediaItem(item, startPositionMs)`，起点在 prepare 时就定好，这段跳变不存在。
     *
     * 逻辑位 + 该路偏移即目标（与 `LogicalTime.playerPosition` 同一算式）；
     * duration 未知时传 0 让它不做上界夹取（播放器自己会夹到片长）。
     */
    private fun startPositionFor(index: Int, logicalPos: Long, detached: Map<String, Long>): Long {
        val sourceId = "video-$index"
        return com.guanlan.compare.playback.StartPositionPolicy.resolve(
            logicalPos,
            offsetsMs[sourceId] ?: 0L,
            detached[sourceId],
        )
    }


    /** 当前各独立路的位置快照（恢复/重建链路共用同一算式）。 */
    private fun builtDetachedPositions(): Map<String, Long> = selectedUris.indices
        .map { "video-$it" }
        .filter { coordinator.isSourceDetached(it) }
        .associateWith { coordinator.sourcePositionMs(it) }

    /** 播放器重建后恢复每路观察状态：偏移、速度、音量、静音与 detached 脱同步标记。 */
    private fun restorePerSourcePlaybackState(detachedPositions: Map<String, Long> = emptyMap()) {
        offsetsMs.forEach { (sourceId, offset) -> coordinator.setOffset(sourceId, offset) }
        coordinator.setPlaybackSpeed(playbackSpeed)
        coordinator.setMuted(isMuted)
        coordinator.setAudioVolume(ReferenceTimeline.playerVolume(audioVolumePercent.toInt()))
        sourceSpeeds.forEach { (sourceId, speed) -> coordinator.setSourcePlaybackSpeed(sourceId, speed) }
        sourceVolumes.forEach { (sourceId, percent) -> coordinator.setSourceVolume(sourceId, percent / 100f) }
        sourceMutedSources.forEach { (sourceId, muted) -> coordinator.setSourceMuted(sourceId, muted) }
        // detached 路先脱同步（避免对齐窗口内被拉回逻辑位置），位置等全部 READY 后再恢复
        detachedPositions.keys.forEach { coordinator.markSourceDetached(it) }
    }

    /** 播放器重建后等所有路 READY，再 seek 回原位置；后续统一恢复由位置循环接管。 */
    private fun restorePositionAfterReload(positionMs: Long, detachedPositions: Map<String, Long> = emptyMap()) {
        if (selectedUris.isEmpty()) return
        // 快速连续重建（解码切换/换源）时，旧轮询任务会把旧位置写入新播放器
        restorePositionJob?.cancel()
        restorePositionJob = lifecycleScope.launch {
            // 窗口 15s：restoreSession 的恢复轮询与媒体准备异步任务并发——大文件元数据/prepare
            // 超 5s 时旧窗口到点作废（1204 日志实锤：恢复从未落位、从 0 起播），5s 不够用
            val deadline = SystemClock.elapsedRealtime() + 15_000L
            while (SystemClock.elapsedRealtime() < deadline) {
                val allReady = players.take(selectedUris.size).all { it.playbackState == Player.STATE_READY }
                if (allReady) {
                    RuntimeLog.log("resume:seekTo pos=$positionMs detached=${detachedPositions.keys}")
                    // 独立路并入对齐链路：先登记落位目标，随下面 seekTo 同一拍派发。
                    // 旁路直接 seek 会让独立路比同步路晚 601ms 出画面（11:49 日志实锤）
                    coordinator.queueDetachedPositions(detachedPositions, nowMs = SystemClock.elapsedRealtime())
                    coordinator.seekTo(positionMs, resume = isPlaying, nowMs = SystemClock.elapsedRealtime())
                    // 恢复定位落位完成：之后 saveSession 写真实位置
                    resumeStoredPositions = null
                    resumeStoredDetached = null
                    return@launch
                }
                delay(50L)
            }
            // 超时未落位：清掉暂存，否则之后所有 saveSession 都把这份过期快照写进磁盘。
            // 真落位失败才少见（15s 窗口）：日志留证，下次日志直接判定卡在哪
            RuntimeLog.log(
                "resume:timeout pos=$positionMs states=${players.take(selectedUris.size).map { it.playbackState }}",
            )
            resumeStoredPositions = null
            resumeStoredDetached = null
        }
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        RuntimeLog.log(
            "activity:configChange orient=${newConfig.orientation} w=${newConfig.screenWidthDp} h=${newConfig.screenHeightDp}",
        )
    }

    private fun attachPlayerListeners() {
        players.forEachIndexed { index, player ->
            val sourceId = "video-$index"
            renderTrackers[sourceId] = PlaybackPerformanceTracker()
            player.addListener(object : Player.Listener {
                override fun onIsPlayingChanged(playing: Boolean) {
                    if (isSeeking) return
                }

                override fun onPlaybackStateChanged(playbackState: Int) {
                    // 附带当前变速/缓存态：区分「解码墙 vs 多路 AudioTrack 写回压」（G17 缓冲振荡判定）
                    val srcIndex = sourceId.substringAfterLast('-').toIntOrNull()
                    val srcSpeed = srcIndex?.let { players.getOrNull(it)?.playbackParameters?.speed } ?: 0f
                    RuntimeLog.log(
                        "player:$sourceId state=$playbackState speed=${"%.1f".format(srcSpeed)}"
                    )
                    crashReporter.record("player:$sourceId state=$playbackState")
                    readyStates[sourceId] = playbackState == Player.STATE_READY
                    if (playbackState == Player.STATE_READY && allActiveSourcesReady()) {
                        mediaPreparationPending = false
                    }
                    if (playbackState == Player.STATE_READY || playbackState == Player.STATE_ENDED) {
                        val bufferingStartedAt = bufferStartsAtMs.remove(sourceId)
                        if (bufferingStartedAt != null) {
                            // 一次缓冲结束：累计次数与时长（仅真实播放缓冲，seek 对齐期不含）
                            val duration = (SystemClock.elapsedRealtime() - bufferingStartedAt).coerceAtLeast(0L)
                            // 显式缓冲结束日志：spinner=本次是否真被用户看到转圈（与 BufferingIndicatorPolicy 同源），附加解码上下文
                            RuntimeLog.log(
                                "buffer:end src=$sourceId dur=${duration}ms spinner=${spinnerVisible()} ${decCtx(sourceId)}",
                            )
                        }
                        // 码率：每次 READY（含 ENDED 重看期间）若还没算过就按文件字节×8000/时长算一次，
                        // 覆盖容器 `KEY_BIT_RATE` 声明固定值。此 listener 已被证实在实机稳定触发（buffer 日志同源）。
                        if (liveBitrateBps[sourceId] == null && sourceId !in bitrateInFlight) {
                            computeBitrateAtReady(sourceId, player)
                        }
                    } else if (playbackState == Player.STATE_BUFFERING) {
                        bufferStartsAtMs.getOrPut(sourceId) { SystemClock.elapsedRealtime() }
                        // 显式缓冲开始日志：与 onPlaybackStateChanged 同帧判定，spinner=转圈、seekAligned=seek 对齐期；附解码上下文
                        RuntimeLog.log(
                            "buffer:start src=$sourceId spinner=${spinnerVisible()} seekAligned=${isSeeking} ${decCtx(sourceId)}",
                        )
                    }
                    val sustainedBuffer = playbackState == Player.STATE_BUFFERING &&
                        userWantsPlaying &&
                        !isSeeking &&
                        !coordinator.hasPendingSeek &&
                        (SystemClock.elapsedRealtime() - (bufferStartsAtMs[sourceId] ?: Long.MAX_VALUE)) >= STALL_THRESHOLD_MS &&
                        players.take(selectedUris.size).any { it !== player && it.isPlaying }
                    if (sustainedBuffer) {
                        if (sourceId != referenceSource) {
                            setDegraded(sourceId, true)
                        }
                    }
                    if (playbackState == Player.STATE_READY && userWantsPlaying) {
                        setDegraded(sourceId, false)
                        if (!playCommandIssued && allActiveSourcesReady()) {
                            playCommandIssued = true
                            coordinator.playAt(logicalPositionMs, SystemClock.elapsedRealtime())
                        } else if (
                            playCommandIssued &&
                            !player.isPlaying &&
                            !coordinator.hasPendingSeek &&
                            !coordinator.isSeekResumePending
                        ) {
                            // 仅在非 seek 对齐期才单路重入：seek 后各路就绪时间不同，若先就绪的路
                            // 用 playSource 去追“此刻逻辑位置”（移动目标）会反复 seek → 转圈。
                            // seek 对齐期统一由位置循环在全部就绪后 playAt。
                            coordinator.playSource(sourceId, logicalPositionMs, SystemClock.elapsedRealtime())
                        }
                    }
                    refreshReferenceTimeline()
                    updatePlaybackState(sourceId, playbackState == Player.STATE_BUFFERING, null)
                    if (playbackState == Player.STATE_ENDED && selectedUris.size >= 2) {
                        if (autoReplay) {
                            // 自动重播：播完回到片头（按路节流，防多路连续 ENDED 互吞触发）。
                            // 异步档/独立路：每路播完各自回开头重播（长短不一互不等待，不误转 detached）；
                            // 同步档：同步集合全部非独立路都 ENDED 才整体回开头重播
                            val now2 = SystemClock.elapsedRealtime()
                            if (now2 - (lastAutoReplayAtMs[sourceId] ?: 0L) > 800L) {
                                lastAutoReplayAtMs[sourceId] = now2
                                if (allSourcesAsync || coordinator.isSourceDetached(sourceId)) {
                                    coordinator.replaySource(sourceId, now2)
                                } else {
                                    val syncAllEnded = players.take(selectedUris.size).withIndex().all { (i, p) ->
                                        coordinator.isSourceDetached("video-$i") || p.playbackState == Player.STATE_ENDED
                                    }
                                    if (syncAllEnded) {
                                        userWantsPlaying = true
                                        isPlaying = true
                                        seek(0L, resume = true)
                                    }
                                }
                            }
                        } else {
                            // 重置播放态：否则 tile/工具栏播放键的 toggle 取反基于过期
                            // isPlaying=true，第一次点击走暂停分支表现为「无法重播」
                            val allEnded = players.take(selectedUris.size).all { it.playbackState == Player.STATE_ENDED }
                            if (allEnded) {
                                userWantsPlaying = false
                                isPlaying = false
                            }
                        }
                    }
                }

                override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                    RuntimeLog.log("player:$sourceId error=${error.errorCodeName} ${error.message}")
                    crashReporter.record("player:$sourceId error=${error.message}")
                    readyStates[sourceId] = false
                    mediaPreparationPending = false
                    if (sourceId != referenceSource) {
                        setDegraded(sourceId, true)
                    }
                    updatePlaybackState(sourceId, false, error.message ?: "解码失败")
                }
            })
            player.setVideoFrameMetadataListener(VideoFrameMetadataListener { _, _, _, _ ->
                renderTrackers[sourceId]?.record(SystemClock.elapsedRealtime())
            })
            // 说明：换 surface 后 ExoPlayer 会把当前帧重新渲染一遍，上面的逐帧元数据回调
            // 随之触发 → 返回预测的「等工作区出帧」门控就用它作信号（时刻统一 elapsedRealtime）
            player.addAnalyticsListener(object : AnalyticsListener {
                override fun onDroppedVideoFrames(
                    eventTime: AnalyticsListener.EventTime,
                    droppedFrames: Int,
                    elapsedMs: Long,
                ) {
                    renderTrackers[sourceId]?.setDroppedFrames(droppedFrames.toLong())
                }

                /**
                 * 音频欠载（破音的直接证据）：AudioTrack 没拿到足够 PCM 就会重复/丢弃采样，
                 * 听感即咔哒或破音。多路高码率（4K HDR）下解码挤占 CPU 时最容易发生。
                 * 这个回调是**直接读数**——有没有欠载、多久一次，不再靠推测；
                 * 若长时间不出现该行，说明破音来自参数变更时的音频管线排空（见 applyDriftSpeed）。
                 */
                override fun onAudioUnderrun(
                    eventTime: AnalyticsListener.EventTime,
                    bufferSize: Int,
                    bufferSizeMs: Long,
                    elapsedSinceLastFeedMs: Long,
                ) {
                    audioUnderruns += 1
                    RuntimeLog.log(
                        "audio:underrun src=$sourceId n=$audioUnderruns " +
                            "buffer=${bufferSizeMs}ms sinceFeed=${elapsedSinceLastFeedMs}ms",
                    )
                }

                override fun onVideoDecoderInitialized(
                    eventTime: AnalyticsListener.EventTime,
                    decoderName: String,
                    decoderInitializationDurationMs: Long,
                ) {
                    val current = playbackTelemetry[sourceId] ?: PlaybackTelemetry()
                    playbackTelemetry[sourceId] = current.copy(
                        decoderName = decoderName,
                        isHardwareDecoder = DecoderInfo.isHardware(decoderName),
                    )
                }
            })
        }
    }

    private fun startPositionUpdates() {
        positionJob = lifecycleScope.launch {
            while (isActive) {
                // 控制面板 / 设置弹窗打开时整轮降频：面板挡住大半屏幕，tile 时间显示 250ms 精度足够，
                // 重组量减半以上（面板滑动掉帧的主驱动=每 50ms 逻辑位置回写触发全 item 重组）
                // 手势进行中同样降频：50ms 一轮的逻辑位置回写会触发整页重组，
                // 撞掉补间帧（真机日志：提交动画期间 jank 33~74ms）
                val loopDelayMs = if (
                    controlDrawerOpen || predictiveFlipOn ||
                    com.guanlan.compare.ui.theme.SettingsVisibility.isOpen
                ) 250L else 50L
                // 播放态汇聚（见 anySourcePlayingState 注释）：每拍读一次实际状态，仅变化时写 state。
                // 必须放在 `size < 2` 提前 continue 之前——单路会话下工具条也要联动
                val anyPlayingNow = coordinator.anySourcePlaying()
                if (anyPlayingNow != anySourcePlayingState) anySourcePlayingState = anyPlayingNow
                // 播完路汇聚：判据 = 该路 STATE_ENDED，与 tile 中央键（isEnded -> Replay）同源。
                // 只统计当前活动路，换源/减少路数时不得残留旧 id（残留会让已不存在的路显示重播）。
                val endedNow = players.take(selectedUris.size).withIndex()
                    .mapNotNull { (i, p) -> "video-$i".takeIf { p.playbackState == Player.STATE_ENDED } }
                    .toSet()
                if (endedNow != endedSourcesState) endedSourcesState = endedNow
                // 全体播完（与 togglePlayback 的 allEnded 同判据）。必须放在 `size < 2` 提前 continue
                // 之前，单路会话也要联动。
                val allEndedNow = selectedUris.isNotEmpty() && endedNow.size == selectedUris.size
                if (allEndedNow != allSourcesEndedState) allSourcesEndedState = allEndedNow
                if (selectedUris.size < 2) {
                    delay(loopDelayMs)
                    continue
                }
                coordinator.updateSeekProgress(SystemClock.elapsedRealtime())
                coordinator.updatePendingPositionCorrection()
                if (!coordinator.hasPendingSeek && coordinator.isSeekResumePending) {
                    val now = SystemClock.elapsedRealtime()
                    if (seekResumePendingAtMs == 0L) seekResumePendingAtMs = now
                    if (allActiveSourcesReady()) {
                        coordinator.clearSeekResumePending()
                        seekResumePendingAtMs = 0L
                        coordinator.playAt(logicalPositionMs, now)
                    } else if (now - seekResumePendingAtMs >= SEEK_RESUME_TIMEOUT_MS) {
                        // 恢复等待超时：把未就绪的非参考路降级，避免"等待统一播放 vs 降级需有路在播"
                        // 互相等待导致进度条无限加载；参考路保留等待（产品原则：参考路永不降级）。
                        playableSourceIds
                            .filter { it != referenceSource && readyStates[it] != true }
                            .forEach { setDegraded(it, true) }
                        seekResumePendingAtMs = 0L
                        if (allActiveSourcesReady()) {
                            coordinator.clearSeekResumePending()
                            coordinator.playAt(logicalPositionMs, now)
                        }
                    }
                } else {
                    seekResumePendingAtMs = 0L
                }
                val referenceIndex = referenceSource.substringAfterLast('-').toIntOrNull() ?: 0
                if (referenceIndex !in 0 until selectedUris.size || referenceIndex >= players.size) {
                    delay(50L)
                    continue
                }
                // 长按（isSeeking 含 isHoldStepping）或连发 burst（stepFreezeUntil 窗内）才冻结徽章；
                // 单点步进是轻量直驱、位置即刻到位，不进「定位中」
                val seekApplying = isSeeking || coordinator.hasPendingPositionCorrection ||
                    SystemClock.elapsedRealtime() < stepFreezeUntil
                // 进度条位置回写抑制只针对「逐跳轻量 seek」：参考路渲染帧位置滞后于累加目标，回写会把显示拉回旧值（时间倒退）；
                // 变速是连续播放，参考路真实位置实时前进，放行回写——否则进度条静止、松手 seek 回没动过的旧逻辑位置（「回原点」）
                // 长按只剩「变速快进」（逐跳回看已随步进键长按一并移除），故恒 false；
                // 保留这个具名量是为了让下面 suppressWriteback 的读法与 AGENTS 契约一致
                val holdStepMode = false
                // 位置回写抑制不能用 isSeeking——它含 isHoldStepping()，变速时恒 true 会反杀放行；
                // 只认原始 seek 分量（含变速非逐跳时 lastStepAtMs 也不阻挠）
                val suppressWriteback = coordinator.hasPendingSeek || coordinator.isSeekResumePending ||
                    coordinator.hasPendingPositionCorrection ||
                    holdStepMode || (SystemClock.elapsedRealtime() - lastStepAtMs < 600L && !isHoldStepping()) ||
                    // 恢复定位窗口（resumeStoredPositions 未清）：恢复 seek 已 settle 但播放尚未真正从
                    // 恢复位走起，写回会把 logicalPositionMs 读回实时低值（1249 日志实锤：pos=2705 被拖到 1554）
                    resumeStoredPositions != null
                if (!suppressWriteback) {
                    // 锚点推导：参考路未独立→以参考路为锚（既有路径）；参考路脱成独立→临时换一条
                    // 未独立的就绪同步路当锚，独立参考不再驱动逻辑轴（否则拖参考/拖其余路都会回弹秒）
                    derivedLogicalPosition()?.let { logicalPositionMs = it }
                }
                // UI 遥测状态降频更新：每 100ms 全量写入 mutableStateMap 会强制 Compose 重组，
                // 拖累 UI 线程 → TextureView 渲染延迟 → ExoPlayer 判定渲染停滞 → 频繁缓冲。
                // 显示刷新 500ms 足够，同步核心逻辑（correctDrift/seek）不依赖这些值。
                val tickNowMs = SystemClock.elapsedRealtime()
                if (tickNowMs - lastTelemetryUpdateAtMs >= TELEMETRY_UPDATE_INTERVAL_MS) {
                    lastTelemetryUpdateAtMs = tickNowMs
                    players.take(selectedUris.size).forEachIndexed { index, player ->
                    val sourceId = "video-$index"
                    val isReady = readyStates[sourceId] == true
                    val safePosition = runCatching { player.currentPosition }.getOrDefault(0L)
                    val safeDuration = runCatching { player.duration }.getOrDefault(0L)
                    val expected = com.guanlan.compare.playback.LogicalTime.playerPosition(
                        logicalPositionMs,
                        offsetsMs[sourceId] ?: 0L,
                        safeDuration,
                    )
                    val detached = coordinator.isSourceDetached(sourceId)
                    val syncActive = !seekApplying && !detached && isReady && player.isPlaying && sourceId in playableSourceIds
                    val drift = if (syncActive) safePosition - expected else 0L
                    val previousPeak = syncTelemetry[sourceId]?.peakDriftMs ?: 0L
                    if (syncActive) {
                        syncTelemetry[sourceId] = SyncTelemetryCalculator.update(drift, logicalPositionMs, previousPeak)
                    } else if (detached) {
                        // 单路脱同步：位置与逻辑时间轴无关，漂移无意义，标记「独立」避免巨大残差值
                        syncTelemetry[sourceId] = SyncTelemetry(detached = true)
                    } else if (!isReady) {
                        syncTelemetry[sourceId] = SyncTelemetry()
                    }
                    playbackTelemetry[sourceId] = runCatching {
                        renderTrackers[sourceId]?.snapshot(
                            SystemClock.elapsedRealtime(),
                            player.videoDecoderCounters,
                            playbackTelemetry[sourceId]?.isBuffering ?: false,
                            playbackTelemetry[sourceId]?.errorMessage,
                            playbackTelemetry[sourceId]?.decoderName,
                            playbackTelemetry[sourceId]?.isHardwareDecoder,
                        ) ?: PlaybackTelemetry()
                    }.getOrElse {
                        crashReporter.record("telemetry:$sourceId ${it.javaClass.simpleName}")
                        PlaybackTelemetry()
                    }
                    // 码率不在位置循环里算：READY/ENDED 分支的 computeBitrateAtReady 已封顶一次；
                    // 旧副本在时长尚未就绪（dur=TIME_UNSET）时每拍重试一遍，等于每 500ms 在
                    // 主线程做一次 openFileDescriptor（真机日志：reason=stat dur=-9223372036854775807），
                    // 且 prepare 阶段预取失败后永不退出。
                    if (isPlaying && isReady && sourceId in playableSourceIds) {
                        val currentPerformance = performanceStates[sourceId] ?: PerformanceSessionState()
                        performanceStates[sourceId] = currentPerformance.record(
                            PerformanceSample(
                                atMs = SystemClock.elapsedRealtime(),
                                actualFps = playbackTelemetry[sourceId]?.renderedFps,
                                sourceFps = videoMetadata[selectedUris.getOrNull(index)?.toString()]?.frameRate,
                                renderedFrames = playbackTelemetry[sourceId]?.renderedFrames ?: 0L,
                                droppedFrames = playbackTelemetry[sourceId]?.droppedFrames ?: 0L,
                                driftMs = kotlin.math.abs(drift),
                                buffering = playbackTelemetry[sourceId]?.isBuffering == true,
                                error = playbackTelemetry[sourceId]?.errorMessage != null,
                            ),
                        )
                    }
                    }
                }
                // 低频心跳（2.5s 一行）：一行带全部路的 playbackState/硬软解/渲染fps/(源帧率)，
                // 画解码墙时间线——替代无电脑时的 adb logcat（重建后旧轮询任务也可能打到这，代际由循环自身保证）。
                // 字符串拼接前置在 enabled 之外会很浪费（4 路 mapIndexed + 多次 format 每 2.5s 无条件跑）
                val hhNow = SystemClock.elapsedRealtime()
                if (hhNow - lastRuntimeHhMs >= 2500L && selectedUris.isNotEmpty()) {
                    lastRuntimeHhMs = hhNow
                    if (RuntimeLog.enabled) {
                        val hb = players.take(selectedUris.size).mapIndexed { hi, hp ->
                            val hs = "video-$hi"
                            val ht = playbackTelemetry[hs]
                            val srcFps = videoMetadata[selectedUris.getOrNull(hi)?.toString()]?.frameRate
                            "${hs}:${hp.playbackState}${ht?.decoderLabel ?: "-"}" +
                                "${ht?.renderedFps?.let { "%.0f".format(it) } ?: "-"}fps" +
                                "(src:${srcFps?.let { "%.0f".format(it) } ?: "?"})"
                        }.joinToString(" ")
                        // 堆读数随心跳落盘：崩溃报告只有崩溃点那一帧的 footprint，
                        // 无法区分「持续泄漏」与「播放正常占用」；带 heap 的时间线才能定案。
                        val rt = Runtime.getRuntime()
                        val heapMb = (rt.totalMemory() - rt.freeMemory()) shr 20
                        val heapMaxMb = rt.maxMemory() shr 20
                        // skips=纠偏变速被节流跳过的次数：破音取证（改速会排空音频管线）。
                        // 计数必须落日志才算取证——上一轮加了计数器却没接输出，等于没有读数。
                        // skips=被节流拦下的改速次数，writes=真正下发到播放器的改速次数。
                        // 每次下发都会排空音频管线（破音）；skips 持续增长说明漂移在阈値附近抖动。
                        // 计数必须落日志才算取证——上一轮加了计数器却没接输出，等于没有读数。
                        val skips = coordinator.driftSpeedSkips
                        val speedWrites = coordinator.driftSpeedWrites
                        RuntimeLog.log(
                            "hb pos=$logicalPositionMs heap=$heapMb/$heapMaxMb " +
                                "skips=$skips spdW=$speedWrites $hb",
                        )
                        // 归因读数降频：每 4 拍（约 10s）一次就够看趋势，而 Debug.getMemoryInfo
                        // 读 /proc/self/smaps 很慢，每 2.5s 一次是纯浪费。
                        //
                        // ⚠ 整行必须到 IO 线程去算：它是一个**纯诊断字符串**，没有任何东西等它。
                        // 主线程采样里它的命中形态是 `memoryAttributionLine ⟸
                        // MainActivity.access$memoryAttributionLine ⟸
                        // MainActivity$startPositionUpdates$1.invokeSuspend`（占 8~9%）。
                        // ⚠ 别把它说成「每个 124ms 重帧的元凶」——实测 `mem` 行前的主线程空洞只有
                        // 42~44ms，落在 124ms 帧之内但只占其中一部分（同一窗里还有 pv: factory、
                        // buffer:start 等）。它是被证实的一段，不是全部。
                        if (hhNow - lastMemoryAttributionMs >= 10_000L) {
                            lastMemoryAttributionMs = hhNow
                            // players 是主线程持有的 mutableListOf：在主线程取快照再交给 IO 线程
                            val playerCount = players.size
                            lifecycleScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                                // 诊断读数抛异常会崩掉整个 App——整体 runCatching（同 CrashReporter.stateProvider 的写法）
                                runCatching { RuntimeLog.log(memoryAttributionLine(playerCount)) }
                            }
                        }
                        // Java 堆按拍采样（每 2.5s）：Runtime 读数是纯字段读取、零成本。
                        //
                        // 为什么需要：10s 粒度的 mem 行显示 java 稳定在 ~186M **不涨**，而崩溃报告
                        // 说崩溃瞬间堆已满（`<1% of heap free after GC`）——两者矛盾只能解释为
                        // **堆是被某次突发吃满的**，10s 采样正好每次都错过。2.5s 粒度 + GC 计数
                        // 才能看出「是持续攀爬（泄漏）还是尖峰后回落（突发分配）」。
                        RuntimeLog.log(
                            "java heap=$heapMb/$heapMaxMb " +
                                "gc=${runCatching { android.os.Debug.getRuntimeStat("art.gc.gc-count") }.getOrNull() ?: "?"}",
                        )
                        // 重组计数：与心跳同频（2.5s）。某层计数接近「帧率×2.5」即说明它每帧重组
                        com.guanlan.compare.diagnostics.RecompositionProbe.drain()?.let {
                            RuntimeLog.log("recomp $it")
                        }
                        // 主线程热点：本机无 Profiler，靠采样定位「时间花在哪个函数」
                        com.guanlan.compare.diagnostics.MainThreadSampler.drain()?.let {
                            RuntimeLog.log("hot $it")
                        }
                    }
                }
                val activePlayersReady = readySourcesRequiredForPlay.isNotEmpty() && readySourcesRequiredForPlay.all { sourceId ->
                    val index = sourceId.substringAfterLast('-').toIntOrNull() ?: return@all false
                    readyStates[sourceId] == true && players.getOrNull(index)?.isPlaying == true
                }
                // A-B 循环：手动激活后才生效；回跳不拉异步路（拍板：独立路不受全局循环影响）
                val activeLoop = activeLoopRange
                val loopTarget = activeLoop?.target
                if (isPlaying && !seekApplying && activeLoop != null) {
                    if (loopTarget == null) {
                        // 整体循环：逻辑轴到终点→全局回跳
                        if (logicalPositionMs >= activeLoop.endMs) seek(activeLoop.startMs, resume = true)
                    } else {
                        // 单路循环：仅该源媒体位置到终点→单源重定位回startMs
                        val lp = playerFor(loopTarget)
                        val srcPos = runCatching { lp?.currentPosition ?: 0L }.getOrDefault(0L)
                        if (lp != null && srcPos >= activeLoop.endMs) {
                            coordinator.seekSource(loopTarget, activeLoop.startMs, nowMs = SystemClock.elapsedRealtime())
                        }
                    }
                } else if (!allSourcesAsync && isPlaying && !seekApplying && activePlayersReady) {
                    // 异步档不做漂移纠偏：各路自由自走（自动循环把短路回 0 后，按逻辑轴算预期位
                    // 会落到片尾 clamp 值，2s 节流一过就 reseek 回片尾 → ENDED → 循环死循环尾部缓冲）
                    coordinator.correctDrift(logicalPositionMs, nowMs = SystemClock.elapsedRealtime())
                }
                delay(loopDelayMs)
            }
        }
    }

    private fun updatePlaybackState(sourceId: String, isBuffering: Boolean, errorMessage: String?) {
        val current = playbackTelemetry[sourceId] ?: PlaybackTelemetry()
        playbackTelemetry[sourceId] = current.copy(isBuffering = isBuffering, errorMessage = errorMessage)
    }

    /** 单路进度条位置：detached 路用自身位置，同步路用全局逻辑位置（各路已被对齐） */
    private fun sourceLogicalPosition(sourceId: String): Long = logicalPositionMs

    /** 单路 seek 生命周期（AGENTS 契约）：拖动只出预览帧，提交才 seekSource；结束/取消立即清预览。 */
    private fun sourceSeekStart(sourceId: String) {
        seekGestureId += 1L
        sourceSeekPreviewSource = sourceId
    }

    private fun previewSourceSeek(sourceId: String, positionMs: Long) {
        val index = sourceId.substringAfterLast('-').toIntOrNull() ?: return
        val uri = selectedUris.getOrNull(index) ?: return
        sourceSeekPreviewSource = sourceId
        showSourceSeekPreview = true
        val label = sourceRoles.getOrNull(index)?.let { role ->
            when (role) {
                SourceRole.REF -> "参考"
                SourceRole.UNASSIGNED -> null
                else -> role.label
            }
        } ?: "视频 ${index + 1}"
        // 缓存命中立即显示，拖过的位置秒出预览，不等异步提取
        seekPreviewCache.get(SeekPreviewKey.from(listOf(uri.toString()), positionMs))?.let { sourceSeekPreview = it }
        seekPreviewRequests.trySend(
            SeekPreviewRequest(++seekPreviewRequestId, seekGestureId, listOf(uri), listOf(label), positionMs),
        )
    }

    private fun sourceSeekCommit(sourceId: String, positionMs: Long) {
        if (coordinator.isSourceDetached(sourceId)) {
            // 独立（detached）路拖进度条：仅该路定位，不碰同步集合——否则全局 seek 只作用于
            // 同步路不动独立路（进度条不响应）却把其余路拉去对齐（缓冲/定位中）。
            coordinator.seekSource(sourceId, positionMs, SystemClock.elapsedRealtime())
        } else if (allSourcesAsync) {
            // 异步档：仅本路脱同步定位，其余路不动
            coordinator.seekSource(sourceId, positionMs, SystemClock.elapsedRealtime())
        } else {
            // 同步档：以被拖路面为锚——拖动值=该路面实际位置，换算逻辑=拖值−该路偏移，
            // 使被拖路面正好落到用户拖的点 t，其余路面 (t−offset)+各自offset 看齐被拖画面
            // （REF 路 offset=0，行为与“拖逻辑轴”一致）
            val offset = offsetsMs[sourceId] ?: 0L
            seek((positionMs - offset).coerceAtLeast(0L), resume = isPlaying)
        }
        clearSourceSeekPreview()
    }

    private fun sourceSeekEnd(sourceId: String) = clearSourceSeekPreview()

    private fun sourceSeekCancel(sourceId: String) {
        seekGestureId += 1L
        seekPreviewRequestId += 1L
        clearSourceSeekPreview()
    }

    private fun clearSourceSeekPreview() {
        showSourceSeekPreview = false
        sourceSeekPreview = null
        sourceSeekPreviewSource = null
    }

    /**
     * 打开设置整屏页：暂停全部播放器但**记住进页前的播放意图**，关页后恢复。
     *
     * 为什么要暂停：设置页是整屏的，视频完全不可见；继续播只耗解码与电（4 路 4K 尤其明显）。
     * 为什么恢复而不是一律停：用户「改个配色再接着看」是主路径，回来还得手动再点播放就很烦。
     */
    private fun openSettings() {
        // 强制从 identity 打开：上一次关闭若仍在退场动画里（覆盖层被复用、onDispose 没跑），
        // progress 会停在 1 → 页被平移出屏 → 用户点不到顶栏的 ×（真机报障过一次）
        // 同时作废还在跑的关页补间：否则它下一帧就把 progress 顶回 1，末尾还会把设置关掉
        settingsSettleGeneration++
        settingsSettle?.cancel()
        settingsSettle = null
        settingsPredictiveProgress.floatValue = 0f
        settingsPredictiveFling.floatValue = 0f
        settingsResumePlayback = isPlaying || anySourcePlayingState
        if (anySourcePlayingState) {
            coordinator.pauseAll()
            isPlaying = false
            playCommandIssued = false
        }
        settingsOpen = true
        beginSettingsEntryAnimation()
    }

    /** 关闭设置页：只在进页前确实在播时才自动续播（进页前是暂停态就保持暂停）。 */
    /**
     * 关闭设置页。
     *
     * ⚠ 这里**不复位**预测返回进度：`AnimatedVisibility` 的退场动画还要跑约 300ms，
     * 期间覆盖层仍在画；此时把进度清 0 等于「离场页恢复 identity = 完全可见」，
     * 真机观感就是「退出设置页时闪一下设置页的画面」。
     * 复位改在覆盖层**真正离开组合**时做（下面的 `DisposableEffect.onDispose`）。
     */
    private fun closeSettings() {
        // 这里**不动**预测返回进度：关页走 `AnimatedVisibility` 的淡出（手势提交那一路
        // 已经自己把进度推满并让 alpha 归零了）。复位只在覆盖层真正离组时做——
        // 放在这里同拍复位会在淡出期间把离场页恢复成 identity，表现为「退出时闪一下设置页」。
        // 落一行读数：真机上若再报「返回后还是变暗」，这行直接给出关页那一刻的进度残值
        // （scrim 的 alpha 由它算），不必再靠肉眼猜是哪条路径留的。
        RuntimeLog.log(
            "settings:close p=${"%.2f".format(settingsPredictiveProgress.floatValue)} " +
                "f=${"%.2f".format(settingsPredictiveFling.floatValue)}",
        )
        // 进场动画若还在跑就停掉：退场淡出期间若仍挂着「整屏外」的位移，
        // 那一下淡出会带着位移走（观感像又滑了一下）。停在这儿并把进度归位，
        // 退场就只是纯淡出（与原行为一致）。
        settingsEntryAnim?.cancel()
        settingsEntryAnim = null
        settingsEntryActive = false
        settingsEntryProgress.floatValue = 0f
        settingsOpen = false
        if (settingsResumePlayback) {
            settingsResumePlayback = false
            togglePlayback()
        }
    }

    private fun togglePlayback() {
        if (mediaPreparationPending) {
            statusMessage = "视频仍在准备，请稍候"
            return
        }
        val shouldPlay = !anySourcePlayingState
        isPlaying = shouldPlay
        if (!shouldPlay) {
            playCommandIssued = false
            // 工具栏按钮文案是「暂停全部」：含独立路。单路入口（双击中央/该格播放键）
            // 走 toggleSyncPlayback（只作用同步集合），两者语义不同，不要合并。
            coordinator.pauseAll()
        } else {
            val activeRange = players.take(selectedUris.size)
            val allEnded = activeRange.isNotEmpty() && activeRange.all { it.playbackState == Player.STATE_ENDED }
            logicalPositionMs = if (allEnded) 0L else PlaybackAction.playPosition(logicalPositionMs, durationMs)
            if (allEnded) {
                // 全部播完后重播：ENDED 路的 readyStates 已被置 false（READY 才为 true），
                // allActiveSourcesReady() 恒 false，直接 playAt 会死锁在「等待准备」——
                // 改走 seek 链：seekTo 让 ENDED 路离开 ENDED，READY 后统一恢复播放
                playCommandIssued = false
                seek(0L)
            } else if (activeRange.any { it.playbackState == Player.STATE_ENDED } && allSourcesAsync) {
                // 异步档部分路已播完 + 按全局播放：ENDED 路各自回 0 重播，未完的照常续播。
                // 同步档不走此分支（短路等全局播完的语义不变，点短路画面可单独重看）
                val now = SystemClock.elapsedRealtime()
                playCommandIssued = true
                activeRange.forEachIndexed { i, p ->
                    if (p.playbackState == Player.STATE_ENDED) coordinator.replaySource("video-$i", now)
                    else if (!p.isPlaying) p.play()
                }
            } else if (allActiveSourcesReady()) {
                playCommandIssued = true
                // 与上面 pauseAll 对称：工具栏起播含独立路（「播放全部」）
                coordinator.playAt(logicalPositionMs, SystemClock.elapsedRealtime())
            } else {
                statusMessage = "等待所有视频准备完成"
            }
        }
    }

    /**
     * 用户手势/单格按钮的全局播放暂停：**只作用同步集合**，独立路不受影响。
     *
     * 与工具栏 [togglePlayback] 的区别（用户报障「同步档双击传导到独立视频」）：
     *  · 工具栏按钮文案是「播放全部/暂停全部」→ [togglePlayback]，含独立路；
     *  · 双击画面中央 / 单格播放键是**对这一格的动作** → 本方法，独立路各有自己的播放态。
     *
     * 长按变速早已收进同步集合（setSyncSpeedsTo），播放/暂停不收就会仍呈传导。
     */
    private fun toggleSyncPlayback() {
        if (mediaPreparationPending) {
            statusMessage = "视频仍在准备，请稍候"
            return
        }
        val shouldPlay = !coordinator.anySyncSourcePlaying()
        isPlaying = shouldPlay
        if (!shouldPlay) {
            playCommandIssued = false
            coordinator.pauseSync()
        } else {
            val activeRange = players.take(selectedUris.size)
            val allEnded = activeRange.isNotEmpty() && activeRange.all { it.playbackState == Player.STATE_ENDED }
            if (allEnded) {
                playCommandIssued = false
                seek(0L)
            } else if (allActiveSourcesReady()) {
                playCommandIssued = true
                coordinator.playAtSync(logicalPositionMs, SystemClock.elapsedRealtime())
            } else {
                statusMessage = "等待所有视频准备完成"
            }
        }
    }

    private fun allActiveSourcesReady(): Boolean =
        com.guanlan.compare.playback.PlaybackStartPolicy.canStart(readySourcesRequiredForPlay, readyStates)

    /** 解码上下文：从最近一次遥测快照取解码器/硬软解/渲染fps/丢失帧 —— buffer/heartbeat 诊断共用 */
    private fun decCtx(sourceId: String): String {
        val t = playbackTelemetry[sourceId]
        val dec = t?.decoderName?.substringAfterLast('.')?.takeLast(18) ?: "-"
        val hw = when (t?.isHardwareDecoder) { true -> "硬"; false -> "软"; else -> "-" }
        val fps = t?.renderedFps?.let { "%.0f".format(it) } ?: "-"
        val lost = t?.let { it.droppedFrames + it.skippedFrames } ?: -1L
        return "dec=$dec hw=$hw fps=$fps lost=$lost"
    }

    /** 转圈可见性 = 播放意图 && 非 seek（含轻量步进收敛窗）——与 BufferingIndicatorPolicy 同源 */
    private fun spinnerVisible(): Boolean {
        val seekActive = isSeeking ||
            SystemClock.elapsedRealtime() - lastStepSeekAtMs < StepSeekConvergeWindowMs
        return isPlaying && !seekActive
    }

    /**
     * 码率封顶一次：实际平均码率 = 文件字节×8000 / 时长(ms)，READY 后时长可用时算一次，
     * 覆盖容器 KEY_BIT_RATE 声明的固定值。
     *
     * ⚠ 文件大小（`openFileDescriptor`/`openAssetFileDescriptor`）必须走 IO 线程：
     * 本函数由 `onPlaybackStateChanged` 的 READY 分支调用，**恒在主线程**，而真机 hot 采样
     * 点名 `MainActivity.computeBitrateAtReady` 占 9%、且正落在进入动画那几帧里——
     * 4 路各一次 fd 打开就是 4 次主线程存储往返。
     *
     * 在飞标记单独用 [bitrateInFlight]，**不用 `-1L` 往 `liveBitrateBps` 里塞哨兵**：
     * 那是 `Long?` 数据字段，哨兵值将来被谁格式化了就是一个假码率。
     * 代际校验同 `loadVideos`，换会话后旧结果不回写。
     */
    private fun computeBitrateAtReady(sourceId: String, player: ExoPlayer) {
        val index = sourceId.substringAfterLast('-').toIntOrNull() ?: return
        val uri = selectedUris.getOrNull(index) ?: return
        val dur = runCatching { player.duration }.getOrDefault(0L)
        if (dur <= 0L) {
            RuntimeLog.log("bitrate:$sourceId dur=0 size=n/a reason=dur-not-ready")
            return
        }
        val generation = mediaLoadGeneration
        bitrateInFlight += sourceId
        lifecycleScope.launch {
            val result: Pair<Long, String> = withContext(kotlinx.coroutines.Dispatchers.IO) {
                val stat = runCatching {
                    contentResolver.openFileDescriptor(uri, "r")?.use { it.statSize }
                }.getOrNull()
                if (stat != null && stat > 0L) {
                    stat to "stat"
                } else {
                    val afd = runCatching {
                        contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length - it.startOffset } ?: 0L
                    }.getOrDefault(0L)
                    afd to "afd"
                }
            }
            val (size, reason) = result
            bitrateInFlight -= sourceId
            if (generation != mediaLoadGeneration) return@launch
            RuntimeLog.log("bitrate:$sourceId size=$size dur=$dur reason=$reason")
            // 读不到大小就保持键缺席（与原行为一致：下次 READY 再试一次）
            if (size > 0L) liveBitrateBps[sourceId] = size * 8_000L / dur
        }
    }

    /** 逻辑位置锚点推导：参考路未独立→以参考路为锚；参考路独立→临时换一条未独立的就绪同步路当锚；无可用锚→null（冻结不动） */
    private fun derivedLogicalPosition(): Long? {
        if (!coordinator.isSourceDetached(referenceSource)) {
            val ri = referenceSource.substringAfterLast('-').toIntOrNull() ?: return null
            if (ri !in 0 until selectedUris.size || ri >= players.size) return null
            return ReferencePosition.logicalPosition(
                runCatching { players[ri].currentPosition }.getOrDefault(0L),
                offsetsMs[referenceSource] ?: 0L,
                durationMs,
            )
        }
        // 参考路独立：换一条未独立、就绪且可播的同步路当临时锚，独立参考不再驱动逻辑轴
        (0 until players.size)
            .filter { i ->
                val sid = "video-$i"
                sid != referenceSource && !coordinator.isSourceDetached(sid) &&
                    readyStates[sid] == true && sid in playableSourceIds
            }
            .firstOrNull()
            ?.let { i ->
                return com.guanlan.compare.playback.LogicalTime.logicalPosition(
                    runCatching { players[i].currentPosition }.getOrDefault(0L),
                    offsetsMs["video-$i"] ?: 0L,
                    durationMs,
                )
            }
        return null
    }

    /** 长按快进（4x 临时变速+静音）/长按后退（临时暂停+连发定位）的恢复现场 */
    /** 长按前各路播放态：前进保持一致、后退暂停，endHold 恢复 */
    private val holdWasPlaying = mutableMapOf<String, Boolean>()
    /** 长按前各路的速度还原值（静音不再参与：长按不写用户可见的静音状态） */
    private val holdFastRestore = mutableMapOf<String, Float>()
    /** 长按前该路的静音状态（仅独立路用：单路长按会临时静该路，松手还原） */
    private val holdSourceMutedBefore = mutableMapOf<String, Boolean>()

    private fun playerFor(sourceId: String) =
        sourceId.substringAfterLast('-').toIntOrNull()?.let { players.getOrNull(it) }

    /**
     * 长按 = **变速快进**（`holdSpeed`×），长按入口只有一处：视频画面任意位置。
     *
     * 历史：① 原先只有步进键能长按（前进变速 / 后退逐跳回看）→ ② 步进键长按移除、
     * 「后退回看」「暂停态降级逐跳」一并删除，只保留前进变速（2026-09-13 用户拍板）。
     * 回看改由双击左半屏承担；暂停态长按同样变速（会自动 seek 并播放）。
     */
    private fun startHoldStep(sourceId: String) {
        RuntimeLog.log("hold src=$sourceId speed=${"%.1f".format(holdSpeed)}")

        val detached = coordinator.isSourceDetached(sourceId)
        val playing = if (detached) (playerFor(sourceId)?.isPlaying ?: false) else isPlaying
        synchronized(holdStepLock) { holdStepActive.add(sourceId) }
        publishHoldState()
        coordinator.abandonPendingSeek()
        // 记录长按前播放态，供 endHold 恢复
        if (!holdWasPlaying.containsKey(sourceId)) {
            holdWasPlaying[sourceId] = playing
        }
        // 变速（holdSpeed×）+ 禁音轨：ExoPlayer 无音频时钟时走 drop-to-keyframe
        // （解码跟不上就丢帧继续跑，不转圈；官方 issue #2777 同解）。
        // 绝不叠加 step seek——叠加才是「转圈」的真因。
        if (holdFastRestore.containsKey(sourceId)) return
        val speed = if (detached) coordinator.sourcePlaybackSpeed(sourceId) else playbackSpeed
        holdFastRestore[sourceId] = speed
        // 独立路长按会临时置该路静音（单路音量状态，松手要还原）；
        // 同步路不写任何静音——见下方注释。
        if (detached) holdSourceMutedBefore[sourceId] = sourceMutedSources[sourceId] ?: false
        if (detached) {
            with(coordinator) { setSourcePlaybackSpeed(sourceId, holdSpeed); setSourceMuted(sourceId, true) }
        } else {
            // 只作用于同步集合：独立路保持自己的速度与音轨（用户报障：同步档长按传导到独立视频）。
            // 不能用 restoreAllSpeedsTo——它是全量的，且会 clear 掉独立路的单路速度覆盖
            // （永久丢失，还原时读不回）。
            coordinator.setSyncSpeedsTo(holdSpeed)
            // 关键：同步档长按**不碰全局 `isMuted`**（2026-09-14 用户拍板）。
            // 长按只需要「关掉音轨」——ExoPlayer 无音频时钟即走 drop-to-keyframe，
            // 这已由 setAudioRenderingDisabledForSync() 达成。
            // 原先这里额外写 isMuted = true + setMuted(true)，有两个真问题：
            //  ① 55873fa 把长按收进同步集合后，长按**一路**会静音**所有同步路**（用户可见的后遗症）；
            //  ② isMuted 随会话存档持久化，而 endHoldStep 有一条在恢复之前 return 的路径
            //     （holdWasPlaying 缺失）——静音就永久残留，且静音会把音量滑杆一并禁用
            //     （旧 `enabled = !isMuted`），用户卡在不可交互的弹层里。
            coordinator.setAudioRenderingDisabledForSync()
        }
    }

    private fun endHoldStep(sourceId: String) {
        RuntimeLog.log("hold-end src=$sourceId")
        synchronized(holdStepLock) { holdStepActive.remove(sourceId) }
        publishHoldState()
        coordinator.abandonPendingSeek()
        val wasPlaying = holdWasPlaying.remove(sourceId) ?: return
        if (coordinator.isSourceDetached(sourceId)) {
            // 独立路：变速还原 + 该路静音还原 + 对齐本路位置，按需恢复播放
            holdFastRestore.remove(sourceId)?.let { coordinator.setSourcePlaybackSpeed(sourceId, it) }
            holdSourceMutedBefore.remove(sourceId)?.let { coordinator.setSourceMuted(sourceId, it) }
            coordinator.restoreAudioRendering()
            val now = SystemClock.elapsedRealtime()
            val pos = coordinator.sourcePositionMs(sourceId)
            if (wasPlaying) {
                coordinator.seekSource(sourceId, pos, nowMs = now)
            }
            if (wasPlaying && !(playerFor(sourceId)?.isPlaying ?: false)) playerFor(sourceId)?.play()
            return
        }
        // 变速还原（同样只作用于同步集合，与 startHoldStep 对称）。
        // 不恢复全局静音——长按从未改过 isMuted（见 startHoldStep 注释）。
        holdFastRestore.remove(sourceId)?.let { coordinator.setSyncSpeedsTo(it) }
        coordinator.restoreAudioRendering()
        // 同步档：统一 settle 对齐所有路（coord.seek 全部 pause→seek→就绪→恢复），
        // 松手时拉平相位，避免个别路漂移 >250ms 后 correctDrift 每 2s reseek 死循环 → 缓冲常驻
        isPlaying = wasPlaying
        playCommandIssued = wasPlaying
        coordinator.seekTo(logicalPositionMs, resume = wasPlaying)
    }

    /** 长按 hold 进行中的路：连发步进走轻量直驱（绕协调器时序）+ 抑制参考路位置回写 */
    private val holdStepActive = mutableSetOf<String>()

    /**
     * [holdStepActive] 的可观察镜像。
     *
     * 原来徽章读的是 `isHoldStepping()`（普通 mutableSetOf）——能否显示取决于「长按期间是否
     * 恰好有别的 state 触发重组」，能工作纯属巧合（位置循环每 50ms 写一次 state 掩盖了它）。
     * 暂停态长按不会写位置 → 徽章不出。现改为每次增删同步一份 state。
     */
    private var holdActiveState by mutableStateOf(false)
    private var holdSourceState by mutableStateOf<String?>(null)
    private val holdStepLock = Any()

    private fun isHoldStepping(): Boolean = synchronized(holdStepLock) { holdStepActive.isNotEmpty() }

    /** 增删长按映射后统一刷新可观察镜像（唯一出口，避免两处 state 走散）。 */
    private fun publishHoldState() = synchronized(holdStepLock) {
        holdActiveState = holdStepActive.isNotEmpty()
        holdSourceState = holdStepActive.firstOrNull()
    }


    /** 快速连步（长按/连点）目标累加：seek settle 前逻辑位置不更新，基于它会重复/回退目标 */
    private var lastStepAtMs = 0L
    /** 连发 burst 冻结窗（毫秒）：burst（距上次步进<600ms）时置 now+600，单点置 0；徽章只在窗内显示定位中 */
    private var stepFreezeUntil = 0L
    /** 轻量步进 seek 收敛窗时长：seekTo 重定位到 READY 的窗口，期间当 isSeeking 抑制转圈/自动隐藏 */
    private val StepSeekConvergeWindowMs = 1200L
    /** 最近一次轻量步进 seek 时刻 */
    private var lastStepSeekAtMs = 0L
    private val rapidStepTargets = mutableMapOf<String, Long>()

    private fun stepTargetFor(key: String, current: Long, direction: Long, durationMs: Long): Long {
        val now = SystemClock.elapsedRealtime()
        val rapid = now - lastStepAtMs < 600L
        lastStepAtMs = now
        val base = if (rapid) rapidStepTargets[key] ?: current else current
        // 后退回看跳幅随长按速度放大；普通单步/点按用有效步长
        val increment = if (isHoldStepping()) (holdSpeed * BACK_SEEK_MS_PER_SPEED).toLong() else effectiveStepMs()
        val target = base + direction * increment
        val bounded = if (durationMs > 0L) target.coerceIn(0L, durationMs) else target.coerceAtLeast(0L)
        rapidStepTargets[key] = bounded
        return bounded
    }

    private fun step(direction: Long) {
        val now = SystemClock.elapsedRealtime()
        // 单点（距上次>600ms）不冻结徽章；连发 burst 冻结至今+600ms（时间窗自动解除，不用 sticky 布尔），
        // 否则最后一次 burst 会永久 true → 徽章一直定位中
        stepFreezeUntil = if (now - lastStepAtMs < 600L) now + 600L else 0L
        lastStepSeekAtMs = now
        val target = stepTargetFor(REFERENCE_STEP_KEY, logicalPositionMs, direction, durationMs)
        // 单点与长按连发统一走轻量直驱（stepSeekAll）：避免全局 seek 完整时序
        // （全路 pause→seek→就绪→统一 play）的 settle 顿感；逻辑位置由累加直接生效
        logicalPositionMs = target
        coordinator.stepSeekAll(target, now)
    }



    /** 单路步进：同步档带动全局时间轴（该路独立除外）；异步档仅本路（复用全局步进模式/步长）。 */
    private fun stepSource(videoId: String, direction: Long) {
        val nowMs = SystemClock.elapsedRealtime()
        val detached = coordinator.isSourceDetached(videoId)
        if (!allSourcesAsync && !detached) {
            step(direction)
            return
        }
        val target = stepTargetFor(videoId, coordinator.sourcePositionMs(videoId), direction, coordinator.sourceDurationMs(videoId))
        if (synchronized(holdStepLock) { videoId in holdStepActive }) {
            // 长按连发：轻量直驱（seekSource 的 play/pause 切换+排队时序在连发下必然风暴）
            coordinator.stepSeekSource(videoId, target, nowMs)
        } else {
            coordinator.seekSource(videoId, target, nowMs = nowMs)
        }
    }

    /** tile 菜单「回到同步」：该路清独立速度、对齐到逻辑位置并恢复播放状态 */
    private fun reattachSource(sourceId: String) {
        sourceSpeeds.remove(sourceId)
        coordinator.reattachSource(sourceId, logicalPositionMs, SystemClock.elapsedRealtime(), play = isPlaying)
        saveSession()
    }

    private fun effectiveStepMs(): Long = when (stepMode) {
        StepMode.TIME -> stepMs
        StepMode.FRAME -> FrameStepPolicy.stepMs(referenceFrameRate()) * stepFrames
    }

    private fun referenceFrameRate(): Float? {
        val index = referenceSource.substringAfterLast('-').toIntOrNull() ?: return null
        return videoMetadata[selectedUris.getOrNull(index)?.toString()]?.frameRate
    }

    private fun mediaItemFor(uri: Uri): MediaItem {
        val name = displayNameFor(uri)
        val mimeType = VideoContainerMime.preferFor(name, resolverMimeFor(uri))
        return MediaItem.Builder()
            .setUri(uri)
            .apply { mimeType?.let(::setMimeType) }
            .build()
    }

    private fun isVideoUri(uri: Uri): Boolean {
        val name = displayNameFor(uri)
        val resolverMime = resolverMimeFor(uri)
        return VideoContainerMime.fromFileName(name) != null || resolverMime?.startsWith("video/") == true
    }

    private fun supportsDolbyVisionDisplay(): Boolean {
        val display = getSystemService(DisplayManager::class.java)?.getDisplay(Display.DEFAULT_DISPLAY)
            ?: return false
        return Display.HdrCapabilities.HDR_TYPE_DOLBY_VISION in display.mode.supportedHdrTypes
    }

    private fun displaySupportsHdr(): Boolean {
        val display = getSystemService(DisplayManager::class.java)?.getDisplay(Display.DEFAULT_DISPLAY)
            ?: return false
        return display.mode.supportedHdrTypes.isNotEmpty()
    }

    /** 当前显示刷新率：帧耗时采样器用它算「实际帧率 vs 刷新率」，不再按 60Hz 猜阈值 */
    private fun currentRefreshRateHz(): Float =
        getSystemService(DisplayManager::class.java)
            ?.getDisplay(Display.DEFAULT_DISPLAY)
            ?.refreshRate
            ?: 60f

    private fun seek(positionMs: Long) {
        seek(positionMs, isPlaying)
    }

    private fun seek(positionMs: Long, resume: Boolean) {
        logicalPositionMs = positionMs.coerceIn(0L, durationMs.coerceAtLeast(0L))
        coordinator.seekTo(logicalPositionMs, resume = resume, nowMs = SystemClock.elapsedRealtime())
    }

    private fun startSeekPreviewWorker() {
        seekPreviewJob = lifecycleScope.launch(Dispatchers.IO) {
            for (request in seekPreviewRequests) {
                var currentRequest = request
                while (true) {
                    val newerRequest = seekPreviewRequests.tryReceive().getOrNull() ?: break
                    currentRequest = newerRequest
                }
                val sessionKey = currentRequest.uris.joinToString("|")
                if (seekPreviewSession == null || seekPreviewSessionKey != sessionKey) {
                    seekPreviewSession?.close()
                    seekPreviewSession = runCatching {
                        SeekPreviewExtractor.Session(
                            this@MainActivity,
                            currentRequest.uris,
                            currentRequest.labels,
                            // 单路预览 Popup 展示更大，清晰度同步提高：单路 1280 / 多路 640（一帧/路，内存可接受）
                            maxWidth = if (currentRequest.uris.size == 1) 1280 else 640,
                        )
                    }.getOrNull()
                    seekPreviewSessionKey = sessionKey
                }
                val key = SeekPreviewKey.from(
                    currentRequest.uris.map { it.toString() },
                    currentRequest.positionMs,
                )
                val preview = seekPreviewCache.get(key) ?: seekPreviewSession?.extract(currentRequest.positionMs)
                    ?.also { seekPreviewCache.put(key, it) }
                withContext(Dispatchers.Main) {
                    // 只在拖动中且手势未取消时显示提取结果；
                    // 手势结束或点击场景不写状态，避免预览图一闪而逝。
                    if (showSourceSeekPreview && currentRequest.gestureId == seekGestureId && preview != null) {
                        sourceSeekPreview = preview
                    }
                }
            }
        }
    }

    private fun updateOffset(sourceId: String, offsetMs: Long) {
        offsetsMs[sourceId] = offsetMs
        coordinator.setOffset(sourceId, offsetMs)
        saveSession()
    }

    private fun refreshReferenceTimeline() {
        if (selectedUris.isEmpty()) {
            durationMs = 0L
            return
        }
        val durations = players.take(selectedUris.size).mapIndexed { index, player ->
            "video-$index" to player.duration
        }.toMap()
        durationMs = ReferenceTimeline.durationMs(referenceSource, durations)
    }

    private fun currentEvidencePositionMs(): Long =
        if (appDestination == AppDestination.INSPECT) inspectionPositionMs else logicalPositionMs

    private fun clearInspectionEvidence() {
        analysisMessage = null
        analysisMetricSnapshot = null
        frameInspectionPair = null
        frameInspectionPositionMs = 0L
    }

    /** 返回播放器：恢复进页前的覆盖开关；进页前在播则自动恢复播放（仅从检查页返回时） */
    /**
     * 工作区表面预热：把检查页占用的 player 收回工作区 View，并等这些路**真的画出新帧**。
     * 重绑会让解码器 flush + 从关键帧重解（真机抽帧实测黑屏 80~150ms），提前换页/滑出
     * 露出来的就是那块黑；上限 [PredictiveBackMotion.SURFACE_WARM_TIMEOUT_MS]，超时照常走。
     */
    /** 工作区是否已经把重绑后的帧画出来了（无需等待=可立刻换页/滑出） */
    private fun workspaceWarmReady(): Boolean {
        val registry = com.guanlan.compare.feature.compare.WorkspaceSurfaceRegistry
        val ids = registry.warmIds
        val since = registry.warmSinceMs
        if (ids.isEmpty() || since == 0L) return true
        return ids.all { (renderTrackers[it]?.lastRenderAtMs() ?: 0L) > since }
    }

    private suspend fun awaitWorkspaceWarm(tag: String) {
        com.guanlan.compare.feature.compare.WorkspaceSurfaceRegistry.reclaimToWorkspace()
        val registry = com.guanlan.compare.feature.compare.WorkspaceSurfaceRegistry
        val since = registry.warmSinceMs
        if (since == 0L) return
        val deadline = since + PredictiveBackMotion.SURFACE_WARM_TIMEOUT_MS
        while (SystemClock.elapsedRealtime() < deadline && !workspaceWarmReady()) {
            delay(8L)
        }
        RuntimeLog.log(
            "flip: warm[$tag] ready=${workspaceWarmReady()} " +
                "waited=${SystemClock.elapsedRealtime() - since}ms ids=${registry.warmIds.size}"
        )
    }

    /**
     * 非手势离开检查页（返回键/返回箭头）：先预热工作区表面再换页。
     * 已预热时**必须同步换页**——走协程会让调用方（提交动画收尾）在换页前就把进度复位，
     * 检查页会瞬间弹回全屏 = 又造一次闪。
     */
    private fun leaveInspectionWarmed() {
        if (appDestination != AppDestination.INSPECT || workspaceWarmReady()) {
            leaveInspection()
            return
        }
        lifecycleScope.launch {
            awaitWorkspaceWarm("leave")
            leaveInspection()
        }
    }

    private fun leaveInspection() {
        overlayStateBeforeInspect?.let { (videoOverlay, perfOverlay) ->
            isVideoOverlayEnabled = videoOverlay
            performanceOverlayEnabled = perfOverlay
        }
        overlayStateBeforeInspect = null
        clearInspectionEvidence()
        val resume = appDestination == AppDestination.INSPECT && wasPlayingBeforeInspect
        wasPlayingBeforeInspect = false
        appDestination = AppDestination.COMPARE
        RuntimeLog.log("flip: leaveInspect resume=$resume")
        if (resume) togglePlayback()
    }

    private fun moveInspectionPosition(positionMs: Long) {
        val bounded = positionMs.coerceIn(0L, durationMs.coerceAtLeast(0L))
        inspectionPositionMs = bounded
        clearInspectionEvidence()
        seek(bounded, resume = false)
        // 冻结位置变化后 pair 已过时，重新提取（extract 内部按 inspectionPositionMs 快照）
        extractInspectionPair()
    }

    private fun captureReferenceFrame() {
        if (!AnalysisOperation.canStart(isFrameOperationRunning)) return
        val index = referenceSource.substringAfterLast('-').toIntOrNull() ?: return
        val uri = selectedUris.getOrNull(index) ?: return
        val positionMs = currentEvidencePositionMs()
        isFrameOperationRunning = true
        activeOperation = OperationFeedback.REFERENCE_FRAME
        lifecycleScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            try {
                val saved = FrameCapture.saveReferenceFrame(this@MainActivity, uri, positionMs)
                withContext(kotlinx.coroutines.Dispatchers.Main) {
                    statusMessage = if (saved) OperationFeedback.REFERENCE_FRAME.success else OperationFeedback.REFERENCE_FRAME.failure
                }
            } finally {
                withContext(kotlinx.coroutines.Dispatchers.Main) {
                    isFrameOperationRunning = false
                    activeOperation = null
                }
            }
        }
    }

    private fun analyzeCurrentFrame() {
        if (!AnalysisOperation.canStart(isFrameOperationRunning)) return
        val referenceIndex = referenceSource.substringAfterLast('-').toIntOrNull() ?: return
        val targetIndex = analysisTargetSource?.substringAfterLast('-')?.toIntOrNull() ?: return
        val referenceUri = selectedUris[referenceIndex]
        val targetUri = selectedUris[targetIndex]
        val positionMs = currentEvidencePositionMs()
        val selectedReferenceSource = referenceSource
        val selectedTargetSource = analysisTargetSource ?: return
        val selectedAlignmentMode = alignmentMode
        val selectedRoi = roiRect?.toNormalizedRoi()
        val selectedRoiKey = selectedRoi?.let(::roiKey)
        val generation = mediaLoadGeneration
        isFrameOperationRunning = true
        activeOperation = OperationFeedback.ANALYSIS
        lifecycleScope.launch {
            try {
                val result = withContext(kotlinx.coroutines.Dispatchers.IO) {
                    FrameQualityAnalysis.analyze(this@MainActivity, referenceUri, targetUri, positionMs, selectedAlignmentMode, selectedRoi)
                }
                if (
                    generation == mediaLoadGeneration &&
                    appDestination == AppDestination.INSPECT &&
                    inspectionPositionMs == positionMs &&
                    referenceSource == selectedReferenceSource &&
                    analysisTargetSource == selectedTargetSource &&
                    alignmentMode == selectedAlignmentMode &&
                    roiRect?.toNormalizedRoi()?.let(::roiKey) == selectedRoiKey
                ) {
                    analysisMessage = result?.let {
                    analysisMetricSnapshot = ObservationMetricSnapshot(
                        positionMs = positionMs,
                        referenceSource = selectedReferenceSource,
                        compareSource = selectedTargetSource,
                        roi = selectedRoiKey,
                        psnrDb = it.psnrDb,
                        ssim = it.ssim,
                        alignmentMode = it.alignmentMode.name,
                    )
                    val psnr = if (it.psnrDb.isInfinite()) "∞" else "%.2f dB".format(it.psnrDb)
                    "PSNR：$psnr\nSSIM：%.4f\n尺寸：${it.width}×${it.height}\n对齐：${it.alignmentMode.displayName}\n时间：${formatTimeMs(positionMs)}".format(it.ssim)
                    } ?: "无法分析：两路视频必须可抽帧；严格模式还要求分辨率完全一致。"
                }
            } finally {
                isFrameOperationRunning = false
                activeOperation = null
            }
        }
    }

    private fun saveDifferenceFrame() {
        if (!AnalysisOperation.canStart(isFrameOperationRunning)) return
        val referenceIndex = referenceSource.substringAfterLast('-').toIntOrNull() ?: return
        val targetIndex = analysisTargetSource?.substringAfterLast('-')?.toIntOrNull() ?: return
        val positionMs = currentEvidencePositionMs()
        val selectedAlignmentMode = alignmentMode
        val selectedRoi = roiRect?.toNormalizedRoi()
        val selectedUris = this.selectedUris.toList()
        val selectedReferenceSource = referenceSource
        val selectedTargetSource = analysisTargetSource ?: return
        val generation = mediaLoadGeneration
        val referenceUri = selectedUris[referenceIndex]
        val targetUri = selectedUris[targetIndex]
        isFrameOperationRunning = true
        activeOperation = OperationFeedback.DIFFERENCE_FRAME
        lifecycleScope.launch {
            val saved = runCatching {
                withContext(kotlinx.coroutines.Dispatchers.IO) {
                    DifferenceFrameCapture.saveDifference(
                        this@MainActivity,
                        referenceUri,
                        targetUri,
                        positionMs,
                        selectedAlignmentMode,
                        selectedRoi,
                    )
                }
            }.getOrElse { error ->
                crashReporter.record("difference:save ${error.stackTraceToString()}")
                false
            }
            withContext(Dispatchers.Main) {
                if (
                    generation == mediaLoadGeneration &&
                    appDestination == AppDestination.INSPECT &&
                    inspectionPositionMs == positionMs &&
                    referenceSource == selectedReferenceSource &&
                    analysisTargetSource == selectedTargetSource &&
                    alignmentMode == selectedAlignmentMode &&
                    roiRect?.toNormalizedRoi()?.let(::roiKey) == selectedRoi?.let(::roiKey)
                ) {
                    statusMessage = if (saved) OperationFeedback.DIFFERENCE_FRAME.success else OperationFeedback.DIFFERENCE_FRAME.failure
                }
                isFrameOperationRunning = false
                activeOperation = null
            }
        }
    }

    /**
     * 内存**归因**读数（每心跳一行）。
     *
     * 崩溃报告只有崩溃那一瞬的 footprint：`Failed to allocate a 40 byte allocation ...
     * <1% of heap free after GC` 说明堆被**存活对象**占满，但看不出占的是哪一类。
     * 本机无 Profiler，这里用系统自带的分类统计直接给答案：
     * - `graphics` 大 → 位图/Surface（预览帧、缩略图、PlayerView 表面）；
     * - `java` 大 → 堆对象（无界集合/状态）；
     * - `native` 大 → 解码器与原生缓冲（ExoPlayer/MediaCodec）；
     * - `a11y` 打开 → Compose 每帧给整棵语义树建快照（崩溃点正在 `updateSemanticsNodesCopyAndPanes`）。
     */
    private fun memoryAttributionLine(playerCount: Int): String {
        val info = android.os.Debug.MemoryInfo()
        runCatching { android.os.Debug.getMemoryInfo(info) }
        fun stat(key: String) = info.getMemoryStat(key).toLongOrNull()?.div(1024) ?: -1L
        val accessibility = runCatching {
            (getSystemService(android.content.Context.ACCESSIBILITY_SERVICE) as? android.view.accessibility.AccessibilityManager)
                ?.isEnabled == true
        }.getOrDefault(false)
        val previewBytes = seekPreviewCache.approximateByteCount() shr 20
        val thumbBytes = HomeScreenThumbnailCacheSize() shr 20
        // logQ=写盘队列积压：日志开着时这是 Java 堆增长的直接嫌疑（无界队列 + 每行一次文件开关）
        val logQueue = com.guanlan.compare.diagnostics.RuntimeLog.queueDepth()
        return "mem pss=${info.totalPss shr 10}M java=${stat("summary.java-heap")}M logQ=$logQueue " +
            "native=${stat("summary.native-heap")}M graphics=${stat("summary.graphics")}M " +
            "code=${stat("summary.code")}M a11y=$accessibility " +
            "preview=${previewBytes}M thumb=${thumbBytes}M players=$playerCount"
    }

    /** 缩略图 LruCache 占用（MB）：与预览帧并列，用来分辨是哪一类位图在涨。 */
    private fun HomeScreenThumbnailCacheSize(): Long =
        com.guanlan.compare.feature.home.ThumbnailCache.byteCount()

    private fun exportCrashReport() {
        if (exportInFlight) return
        val report = crashReporter.exportableReport()
        // 用与弹窗显示一致的文件名（弹窗显示的就是这个路径）
        val name = crashReportFileName
        if (report.isBlank()) {
            statusMessage = "无崩溃记录（本次未捕获系统级异常退出）"
            return
        }
        exportInFlight = true
        lifecycleScope.launch(Dispatchers.Main) {
            val path = writeToDownloads(name, report)
            // 反馈必须走设置 Dialog 自己的 exportFeedback（Dialog 窗口内的 AlertDialog）。
            // 写 statusMessage 不行：它的宿主 TopLevelSnackbarHost 是 Popup，层级低于
            // Dialog 窗口（AGENTS 已记），设置页开着时提示被整个盖住等于没提示。
            if (path != null) {
                // 导出后清报告：否则同一份旧报告每次导出都跟着带，把「这次有没有崩」
                // 淹没（真机上连续几轮导出的都是同一条 15:35 的旧报告）。
                crashReporter.clear()
                crashReportAvailable = false
                // 换新文件名：下一次导出是一个新路径（弹窗显示的那个）
                crashReportFileName = newCrashReportName()
            }
            exportInFlight = false
            exportFeedback = if (path != null) {
                "崩溃报告已导出（记录已清除）\n完整路径：$path"
            } else {
                "崩溃报告导出失败"
            }
        }
    }

    /**
     * 写到 Download/，返回可照抄的绝对路径（挂起在 IO 线程）。
     *
     * 必须回读 DisPLAY_NAME 而不是用请求名拼路径：MediaStore 遇到同名会自动改名
     * （追加 "(1)"），拼出来的路径指向一个不存在的文件。
     */
    private suspend fun writeToDownloads(name: String, content: String): String? =
        withContext(Dispatchers.IO) {
            runCatching {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                    put(MediaStore.MediaColumns.MIME_TYPE, "text/plain")
                    put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                }
                val uri = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: return@runCatching null
                contentResolver.openOutputStream(uri)?.use { it.write(content.toByteArray()) }
                exportedFilePath(uri, name)
            }.getOrNull()
        }

    @Suppress("DEPRECATION")
    private fun exportedFilePath(uri: Uri, fallbackName: String): String {
        val actualName = runCatching {
            contentResolver.query(
                uri,
                arrayOf(MediaStore.MediaColumns.DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
        }.getOrNull() ?: fallbackName
        val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        return File(downloads, actualName).absolutePath
    }


    fun exportRuntimeLog() {
        if (exportInFlight) return
        val runtimeLog = com.guanlan.compare.diagnostics.RuntimeLog
        val buffered = runtimeLog.bufferedCount()
        val dropped = runtimeLog.droppedCount()
        exportSeq++
        // 文件名带会话序号：同一分钟内导多份时靠时间戳分不出哪份是「复现卡顿那次」
        val name = "guanlan-runtime-log_" +
            SimpleDateFormat("MMdd-HHmm", Locale.US).format(Date()) + "_" + exportSeq + ".txt"
        val content = buildString {
            appendLine("观澜运行日志 ${BuildConfig.VERSION_NAME} · ${BuildConfig.BUILD_TYPE}")
            appendLine(runtimeLogContextHeader())
            appendLine("--- 日志完整性 ---")
            appendLine("本次缓冲 $buffered 行（上限 ${runtimeLog.CAP}）；丢弃 $dropped 行")
            if (dropped > 0) {
                appendLine("⚠ 有丢行：队列积压或缓冲溢出，更早的行已被冲掉，因果链可能不完整")
            }
            appendLine("注意：日志不跨重启（每次启动清空），且只保留最近约 10.7 分钟")
            appendLine("--- 运行日志 ---")
            appendLine(runtimeLog.dump())
            // 用 exportableReport：native 崩溃/低内存被杀没有 Java 栈，回落系统级退出摘要
            crashReporter.exportableReport().takeIf { it.isNotBlank() }?.let { report ->
                appendLine("--- 崩溃报告 ---")
                appendLine(report)
            }
        }
        // 导出运行日志也清掉崩溃报告：不加这一步时，旧报告会随每一份运行日志反复出现，
        // 把「这次有没有崩」淹没（连续几份日志里的都是同一条 15:35 的旧报告，
        // 而清逻辑原先只挂在「导出崩溃报告」那条路上，那条路你从没走过）。
        val clearedCrashReport = crashReportAvailable
        if (crashReportAvailable) {
            crashReporter.clear()
            crashReportAvailable = false
        }
        exportInFlight = true
        // 落到 Download/ 固定目录（原走分享选择器，落点每次不定，脚本取不到）
        lifecycleScope.launch(Dispatchers.Main) {
            val path = writeToDownloads(name, content)
            runtimeLog.clear()
            exportInFlight = false
            exportFeedback = if (path != null) {
                buildString {
                    appendLine("运行日志已导出（$buffered 行，记录已清除）")
                    if (clearedCrashReport) appendLine("崩溃报告一并清除")
                    append("完整路径：$path")
                }
            } else {
                "运行日志导出失败"
            }
        }
    }

    /** 导出头：设备/系统/会话上下文，让日志脱离手机也能读因果 */
    private fun runtimeLogContextHeader(): String {
        val b = StringBuilder()
        b.appendLine("设备: " + android.os.Build.MANUFACTURER + " " + android.os.Build.MODEL +
            " (" + android.os.Build.VERSION.RELEASE + " API " + android.os.Build.VERSION.SDK_INT + ")")
        // 包标识：versionName + 安装时间——每次覆盖安装都会变，日志一眼判定新旧包（旧包排查成本过高）
        runCatching {
            val info = packageManager.getPackageInfo(packageName, 0)
            val installed = java.text.SimpleDateFormat("MM-dd HH:mm:ss", java.util.Locale.CHINA)
                .format(java.util.Date(info.lastUpdateTime))
            b.appendLine("包: v" + info.versionName + " (" + info.versionCode + ") · " + BuildConfig.BUILD_TYPE + " · 安装于 " + installed)
        }
        b.appendLine("布局: $displayMode · 异步: $allSourcesAsync · 音频: 全部出水 · " +
            "速度: " + "%.1f".format(playbackSpeed) + "x · 长按: " + "%.1f".format(holdSpeed) + "x")
        b.appendLine("参考路: $referenceSource · 方向: $screenOrientationPref · 工具栏自动循环: " + if (autoReplay) "开" else "关")
        b.appendLine("解码: ${decoderMode.label} · 步进: ${if (stepMode == com.guanlan.compare.playback.StepMode.TIME) "${stepMs}ms" else "${stepFrames}帧/参考帧"} · A-B循环: ${activeLoopRange?.let { "[${it.startMs},${it.endMs}]" } ?: "关"}")
        b.appendLine("会话:")
        selectedUris.forEachIndexed { i, uri ->
            val m = videoMetadata[uri.toString()]
            val dim = if (m != null) "${m.width}x${m.height} ${m.dynamicRange}" else "?"
            val fps = m?.frameRate?.let { "%.1f".format(it) + "fps" } ?: "?"
            b.appendLine("  video-$i ${m?.displayName ?: "?"} $dim $fps ${m?.codecString ?: ""}")
        }
        return b.toString()
    }

    private fun saveObservation() {
        if (!AnalysisOperation.canStart(isFrameOperationRunning)) return
        val referenceIndex = referenceSource.substringAfterLast('-').toIntOrNull() ?: return
        val targetIndex = analysisTargetSource?.substringAfterLast('-')?.toIntOrNull() ?: return
        val referenceUri = selectedUris.getOrNull(referenceIndex) ?: return
        val targetUri = selectedUris.getOrNull(targetIndex) ?: return
        val positionMs = if (frameInspectionPair != null) frameInspectionPositionMs else currentEvidencePositionMs()
        val selectedRoi = roiRect?.toNormalizedRoi()
        val selectedRoiRect = roiRect?.let { android.graphics.RectF(it) }
        val selectedAlignmentMode = alignmentMode
        val selectedInspectionMode = inspectionMode
        val selectedReferenceSource = referenceSource
        val selectedTargetSource = analysisTargetSource ?: return
        val cachedPair = frameInspectionPair
        val selectedMetrics = analysisMetricSnapshot
        val selectedPerformanceOverlayEnabled = performanceOverlayEnabled
        val selectedPerformanceStates = performanceStates.toMap()
        val selectedDecoderLabel = decoderMode.label
        val referenceMetadata = videoMetadata[referenceUri.toString()]
        val targetMetadata = videoMetadata[targetUri.toString()]
        isFrameOperationRunning = true
        activeOperation = OperationFeedback.OBSERVATION
        lifecycleScope.launch(Dispatchers.IO) {
            val saved = runCatching {
                val pair = cachedPair ?: FramePairExtractor.extract(
                    this@MainActivity,
                    referenceUri,
                    targetUri,
                    positionMs,
                    selectedAlignmentMode,
                ) ?: return@runCatching false
                val matchingMetrics = selectedMetrics?.forObservation(
                    positionMs = positionMs,
                    referenceSource = selectedReferenceSource,
                    compareSource = selectedTargetSource,
                    roi = selectedRoi?.let(::roiKey),
                    alignmentMode = selectedAlignmentMode.name,
                )
                val performanceLabel = if (selectedPerformanceOverlayEnabled) {
                    val referenceState = selectedPerformanceStates[selectedReferenceSource]
                    val targetState = selectedPerformanceStates[selectedTargetSource]
                    "REF 平均 ${referenceState?.averageActualFps?.let { "%.1f".format(it) } ?: "--"}fps / 掉帧 ${referenceState?.totalDroppedFrames ?: 0} · " +
                        "CMP 平均 ${targetState?.averageActualFps?.let { "%.1f".format(it) } ?: "--"}fps / 掉帧 ${targetState?.totalDroppedFrames ?: 0}"
                } else {
                    null
                }
                val exportReference = ObservationPngComposer.downscale(pair.reference)
                val exportTarget = ObservationPngComposer.downscale(pair.target)
                val composed = ObservationPngComposer.compose(
                    reference = exportReference,
                    compare = exportTarget,
                    roi = selectedRoiRect,
                    difference = if (selectedInspectionMode == InspectionMode.HEATMAP) {
                        HeatmapGenerator.create(exportReference, exportTarget, selectedRoi)
                    } else {
                        DifferenceImageGenerator.create(exportReference, exportTarget)
                    },
                    metadata = ObservationEvidenceMetadata.summary(
                        positionMs = positionMs,
                        referenceLabel = "${referenceMetadata?.displayName ?: "未命名视频"} · ${VideoMetadataLabel.format(referenceMetadata?.width ?: 0, referenceMetadata?.height ?: 0, referenceMetadata?.mimeType, referenceMetadata?.frameRate, referenceMetadata?.bitrateBps).ifEmpty { "未知规格" }}",
                        compareLabel = "${targetMetadata?.displayName ?: "未命名视频"} · ${VideoMetadataLabel.format(targetMetadata?.width ?: 0, targetMetadata?.height ?: 0, targetMetadata?.mimeType, targetMetadata?.frameRate, targetMetadata?.bitrateBps).ifEmpty { "未知规格" }}",
                        mode = selectedInspectionMode.label,
                        roiLabel = selectedRoi?.let(::roiKey),
                        metrics = matchingMetrics,
                        performanceLabel = performanceLabel,
                        decoderLabel = selectedDecoderLabel,
                    ),
                )
                composed?.let {
                    ObservationPngComposer.save(this@MainActivity, it, positionMs, referenceMetadata?.displayName)
                } == true
            }.getOrElse { error ->
                crashReporter.record("observation:save ${error.stackTraceToString()}")
                false
            }
            withContext(Dispatchers.Main) {
                statusMessage = if (saved) OperationFeedback.OBSERVATION.success else OperationFeedback.OBSERVATION.failure
                isFrameOperationRunning = false
                activeOperation = null
            }
        }
    }

    /** 进检查页/切目标/移动冻结位置后自动提取 pair：检查方式直接生效。 */
    private fun extractInspectionPair() {
        if (!AnalysisOperation.canStart(isFrameOperationRunning)) return
        val referenceIndex = referenceSource.substringAfterLast('-').toIntOrNull() ?: return
        val targetIndex = analysisTargetSource?.substringAfterLast('-')?.toIntOrNull() ?: return
        val positionMs = currentEvidencePositionMs()
        val selectedAlignmentMode = alignmentMode
        val selectedUris = this.selectedUris.toList()
        val selectedReferenceSource = referenceSource
        val selectedTargetSource = analysisTargetSource ?: return
        val generation = mediaLoadGeneration
        frameInspectionPositionMs = positionMs
        frameInspectionPair = null
        // 调用点均已暂停（进页/切目标/定位 seek）。这里不能再 pause()：
        // pause 会清 inFlightSeek/queuedSeek，把定位刚排队的 seek 作废，
        // 表现即「切定位点后 REF 画面不更新」
        isFrameOperationRunning = true
        lifecycleScope.launch {
            try {
                val pair = withContext(kotlinx.coroutines.Dispatchers.IO) {
                    FramePairExtractor.extract(
                        this@MainActivity,
                        selectedUris[referenceIndex],
                        selectedUris[targetIndex],
                        positionMs,
                        selectedAlignmentMode,
                    )
                }
                if (
                    generation == mediaLoadGeneration &&
                    appDestination == AppDestination.INSPECT &&
                    inspectionPositionMs == positionMs &&
                    referenceSource == selectedReferenceSource &&
                    analysisTargetSource == selectedTargetSource &&
                    alignmentMode == selectedAlignmentMode
                ) {
                    frameInspectionPair = pair
                    if (pair == null) {
                        statusMessage = "无法打开帧检查：两路视频必须可抽帧；严格模式还要求分辨率一致"
                    }
                }
            } finally {
                isFrameOperationRunning = false
            }
        }
    }

    private fun restoreSession(session: ComparisonSession) {
        val uris = session.videoUris.map(Uri::parse)
        if (!VideoSelection.canStartComparison(uris.size)) return
        isRestoringSession = true
        lifecycleScope.launch {
            try {
            // 访问性检查涉及打开内容流，放 IO 线程避免主线程卡顿（ANR 风险）
            val accessible = withContext(Dispatchers.IO) {
                uris.map { uri ->
                    runCatching { contentResolver.openInputStream(uri)?.use { } != null }.getOrDefault(false)
                }
            }
            if (!SessionUriAccess.canRestore(accessible)) {
                statusMessage = "视频文件无法访问，请重新选择文件后再创建对比"
                isRestoringSession = false
                return@launch
            }
            // ★ 恢复起始位置必须在 loadVideos **之前**算好并传进去：
            // `setMediaItem(item, pos)` 的 pos 只在 prepare 前能定，而 loadVideos 内部会清 offsets；
            // 原先「先 loadVideos、再恢复 offsets/detached、最后事后 seek」的顺序会让
            // setMediaItem 拿到缺偏移的逻辑位（独立路还会被当成同步路）→ 用户看到「先从头跳一下」。
            val restoredRoles = SourceRolePolicy.normalize(
                session.sourceRoles.mapNotNull { value -> SourceRole.entries.find { it.name == value } },
                uris.size,
            )
            val restoreStart: RestoreStart? = if (resumeLastState) {
                val maxLastPos = session.lastPositions.maxOrNull() ?: 0L
                RuntimeLog.log(
                    "resume:decision maxLastPos=$maxLastPos detached=${session.detachedSources} playing=${session.lastPlaying} loop=${session.autoReplay}",
                )
                if (maxLastPos > RESUME_MIN_POSITION_MS || session.detachedSources.isNotEmpty()) {
                    val rIdx = restoredRoles.indexOf(SourceRole.REF).coerceAtLeast(0)
                    val rDetached = session.detachedSources.contains("video-$rIdx")
                    // 逻辑位取法须与 derivedLogicalPosition 锚点逻辑一致（参考路已独立时它的
                    // lastPositions 只是独立媒体位，不是逻辑轴）。此处 durationMs 传 0 表示不上界夹取——
                    // 锚点值本就是播过的真实位置，且此刻新时长还没读出来。
                    val lPos = if (!rDetached) {
                        session.lastPositions.getOrNull(rIdx)?.coerceAtLeast(0L) ?: 0L
                    } else {
                        val anchorIdx = (0 until uris.size).firstOrNull { i ->
                            val sid = "video-$i"
                            sid != "video-$rIdx" && sid !in session.detachedSources
                        }
                        if (anchorIdx != null) {
                            com.guanlan.compare.playback.LogicalTime.logicalPosition(
                                session.lastPositions.getOrNull(anchorIdx) ?: 0L,
                                session.offsetsMs.getOrNull(anchorIdx) ?: 0L,
                                0L,
                            )
                        } else {
                            session.lastPositions.getOrNull(rIdx)?.coerceAtLeast(0L) ?: 0L
                        }
                    }
                    val dPos = session.detachedSources.mapNotNull { sid ->
                        val i = sid.substringAfterLast('-').toIntOrNull()
                        i?.takeIf { it in session.lastPositions.indices }?.let { sid to session.lastPositions[it] }
                    }.toMap()
                    RestoreStart(lPos, session.offsetsMs, dPos)
                } else null
            } else null
            loadVideos(
                uris,
                initialRoles = restoredRoles,
                persistSession = false,
                restore = restoreStart,
            )
            val availableSources = uris.indices.map { "video-$it" }
            sourceRoles = restoredRoles
            referenceSource = "video-${sourceRoles.indexOf(SourceRole.REF).coerceAtLeast(0)}"
        stepMs = session.stepMs
        stepFrames = session.stepFrames
        stepMode = if (session.frameStepMode) StepMode.FRAME else StepMode.TIME
        audioVolumePercent = session.audioVolumePercent
        playbackSpeed = session.playbackSpeed.coerceIn(0.25f, 2f)
        analysisTargetSource = AnalysisTarget.resolve(
            referenceSource,
            session.analysisTarget,
            availableSources,
        )
        session.offsetsMs.forEachIndexed { index, offset -> updateOffset("video-$index", offset) }
        coordinator.setAudioVolume(ReferenceTimeline.playerVolume(audioVolumePercent.toInt()))
        coordinator.setPlaybackSpeed(playbackSpeed)
        markers.clear()
        markers.addAll(session.markers)
        performanceOverlayEnabled = session.performanceOverlayEnabled
        roiRect = session.roi?.takeIf { it.size == 4 }?.let { values ->
            android.graphics.RectF(values[0], values[1], values[2], values[3])
        }
        inspectionMode = runCatching { InspectionMode.valueOf(session.inspectionMode) }.getOrDefault(InspectionMode.SPLIT)
        alignmentMode = runCatching { AlignmentMode.valueOf(session.alignmentMode) }.getOrDefault(AlignmentMode.STRICT)
        advancedMetricsExpanded = session.advancedMetricsExpanded
        blinkIntervalMs = session.blinkIntervalMs.coerceIn(200L, 2_000L)
        // 多循环预设恢复；激活态不恢复（拍板：重进默认不循环）
        loopRanges = session.loops
        activeLoopIndex = -1
        loopDraftStartMs = -1L
        loopDraftEndMs = -1L
        isMuted = session.muted
        // 静音必须同步到 coordinator（UI 态恢复了但播放器音量没恢复，重播声音会回来）
        coordinator.setMuted(session.muted)
        displayMode = runCatching { ComparisonDisplayMode.valueOf(session.displayMode) }.getOrDefault(ComparisonDisplayMode.SPLIT)
        // 同步/异步档随会话恢复（循环语义随档位变化，只恢复循环不恢复档位等于没恢复）
        allSourcesAsync = session.asyncMode
        session.sourceVolumes.forEachIndexed { index, value ->
            val sourceId = "video-$index"
            sourceVolumes[sourceId] = value
            coordinator.setSourceVolume(sourceId, value / 100f)
        }
        session.perSourceMuted.forEachIndexed { index, value ->
            val sourceId = "video-$index"
            sourceMutedSources[sourceId] = value
            coordinator.setSourceMuted(sourceId, value)
        }
        // 每路独立速度不再跨会话保留（拍板：异步态不持久化，重进默认全同步），
        // 忽略旧会话的 sourceSpeeds 字段，避免恢复即速度漂移风暴
        isVideoOverlayEnabled = session.videoOverlayEnabled
        appDestination = AppDestination.COMPARE
        refreshReferenceTimeline()
        // 回到上次播放状态（设置开关）：有实质位置才恢复（阈值 3s）——视频在初始态时退出重进
        // 不弹「已恢复」气泡、不触发恢复定位
        // 恢复参数早在 loadVideos 之前就算好了（见上面的 restoreStart）。
        // 这里只落「播放态 + 逻辑位 + 撤销气泡」，并让 restorePositionAfterReload 做一次
        // settle 确认（起播位置已经在 setMediaItem 定好，这一步是幂等兜底）。
        restoreStart?.let { start ->
            isPlaying = session.lastPlaying
            // 工具栏自动循环随「回到上次播放状态」一并恢复（上次开了循环，重进还是开）
            autoReplay = session.autoReplay
            // 工具栏布局随会话恢复（用户排好的顺序不该每次开 App 回到默认）
            toolbarConfig = ToolbarConfig.parse(session.toolbarConfig)
            // 逻辑位置同步设为恢复位置：否则位置循环的统一恢复 playAt(0) 会把刚 seek 到
            // 恢复位的参考路拽回 0（1142 日志实锤：重进后 pos 永远从 0 开始）
            logicalPositionMs = start.logicalPositionMs
            // 恢复定位完成前（restorePositionAfterReload 成功分支）saveSession 用暂存位置，避免覆写成 0
            resumeStoredPositions = session.lastPositions
            resumeStoredDetached = session.detachedSources
            restorePositionAfterReload(start.logicalPositionMs, start.detachedPositions)
            // 进播放页即弹「已恢复上次播放状态」撤销气泡（5 秒倒计时自动消失），可点撤销回到开头
            resumeUndoPending = true
            startResumeUndo()
        }
        isRestoringSession = false
        saveSession()
            } finally {
                isRestoringSession = false
            }
        }
    }

    private fun saveSession() {
        if (selectedUris.size < 2 || !::sessionStore.isInitialized) return
        // 会话恢复过程中禁止中途写入：部分恢复的状态覆盖磁盘完整会话
        if (isRestoringSession) return
        currentSessionName = SessionPresentation.referenceVideoName(
            selectedUris.getOrNull(referenceSource.substringAfterLast('-').toIntOrNull() ?: 0)
                ?.let(::displayNameFor),
        )
        sessionStore.save(
            ComparisonSession(
                id = selectedUris.joinToString("|") { it.toString() },
                name = currentSessionName,
                updatedAtMs = System.currentTimeMillis(),
                videoUris = selectedUris.map(Uri::toString),
                referenceSource = referenceSource,
                // 保留位置槽（codec 按索引读写，删掉会让老存档整体错位）：
                // 单路出声当前无入口，恒为「全部出声」，语义与未实现该功能一致
                audioSource = "all",
                offsetsMs = selectedUris.indices.map { offsetsMs["video-$it"] ?: 0L },
                stepMs = stepMs,
                stepFrames = stepFrames,
                frameStepMode = stepMode == StepMode.FRAME,
                audioVolumePercent = audioVolumePercent,
                analysisTarget = analysisTargetSource,
                sourceRoles = sourceRoles.map(SourceRole::name),
                playbackSpeed = playbackSpeed,
                markers = markers.toList(),
                performanceOverlayEnabled = performanceOverlayEnabled,
                roi = roiRect?.let { listOf(it.left, it.top, it.right, it.bottom) },
                inspectionMode = inspectionMode.name,
                alignmentMode = alignmentMode.name,
                advancedMetricsExpanded = advancedMetricsExpanded,
                blinkIntervalMs = blinkIntervalMs,
                loops = loopRanges,
                muted = isMuted,
                displayMode = displayMode.name,
                sourceVolumes = selectedUris.indices.map { sourceVolumes["video-$it"] ?: 100 },
                perSourceMuted = selectedUris.indices.map { sourceMutedSources["video-$it"] ?: false },
                // 每路独立速度不跨会话保留：全部按全局速度写入（字段保留兼容）
                sourceSpeeds = selectedUris.indices.map { playbackSpeed },
                videoOverlayEnabled = isVideoOverlayEnabled,
                // 回到上次播放状态：存每路当前位/独立路/播停态。恢复定位完成前用暂存值，不覆写磁盘
                lastPositions = resumeStoredPositions
                    ?: selectedUris.indices.map { runCatching { coordinator.sourcePositionMs("video-$it") }.getOrDefault(0L) },
                detachedSources = resumeStoredDetached
                    ?: selectedUris.indices.map { "video-$it" }.filter(coordinator::isSourceDetached),
                lastPlaying = isPlaying,
                autoReplay = autoReplay,
                asyncMode = allSourcesAsync,
                toolbarConfig = toolbarConfig.serialize(),
            ),
        )
        sessionRevision++
    }

    /**
     * 与 `videoOverlayPolicy` 的收口同理：这一对「按 URI 问 provider」的事实只在**导入/恢复时预热一次**。
     *
     * 原先 `displayNameFor` 每次调用都同步跑一次 `ContentResolver.query`（一次 binder 往返 +
     * provider 查询），而 `mediaItemFor()` 在 `loadVideos` 的循环里逐路调它 —— 4 路就是 4 次。
     * 真机 hot 采样点名 `MainActivity.mediaItemFor ⟸ displayNameFor` 占 10%。
     *
     * ⚠ 同一个函数里还有**同类**的第二次 binder 往返：`contentResolver.getType(uri)`。
     * 只缓存显示名后，第二次真机采样的 `mediaItemFor` 仍有 **17%** —— 剩下的就是它。
     * 所以两个事实必须成对缓存（见 [warmUriQueries]），少一个就只修掉一半。
     */
    // ⚠ 必须线程安全：预热在 IO 线程写、`mediaItemFor`/`isVideoUri` 在主线程读。
    // 普通 HashMap 并发扩容会死循环（rehash 成环），这是经典事故，不是理论风险。
    // 用 synchronizedMap 而不是 ConcurrentHashMap：后者不接受 null 值，而这两个事实都允许为 null。
    private val displayNameCache =
        java.util.Collections.synchronizedMap(HashMap<String, String?>())
    private val resolverMimeCache =
        java.util.Collections.synchronizedMap(HashMap<String, String?>())

    /**
     * 预热：在 `withContext(Dispatchers.IO)` 里调，把两次 binder 往返都挪出主线程。
     *
     * 两个事实一起预热是有意的——只预热一个，`mediaItemFor` 里剩下的那次仍是主线程往返。
     */
    private fun warmUriQueries(uris: List<Uri>) {
        uris.forEach { uri ->
            displayNameFor(uri)
            resolverMimeFor(uri)
        }
    }

    /** 上限只是防守：条数等于导入过的视频数，正常远低于此。 */
    private fun displayNameFor(uri: Uri): String? {
        val key = uri.toString()
        // ⚠ 用 containsKey 而不是「查出来是 null 就重查」：显示名**允许**为 null
        // （`uri.lastPathSegment` 也可能是 null），那样写等于 null 永远不进缓存、
        // 每次调用照旧一次 binder 查询，缓存形同虚设。
        synchronized(displayNameCache) {
            if (displayNameCache.containsKey(key)) return displayNameCache[key]
        }
        val name = queryDisplayName(uri)
        if (displayNameCache.size > DISPLAY_NAME_CACHE_MAX) displayNameCache.clear()
        displayNameCache[key] = name
        return name
    }

    /** [displayNameFor] 的同款缓存，对 `ContentResolver.getType`（另一次 binder 往返）。 */
    private fun resolverMimeFor(uri: Uri): String? {
        val key = uri.toString()
        synchronized(resolverMimeCache) {
            if (resolverMimeCache.containsKey(key)) return resolverMimeCache[key]
        }
        val mime = runCatching { contentResolver.getType(uri) }.getOrNull()
        if (resolverMimeCache.size > DISPLAY_NAME_CACHE_MAX) resolverMimeCache.clear()
        resolverMimeCache[key] = mime
        return mime
    }

    private fun queryDisplayName(uri: Uri): String? = runCatching {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }.getOrNull() ?: uri.lastPathSegment

    private fun formatTimeMs(ms: Long): String {
        val totalSeconds = ms / 1000
        val minutes = totalSeconds / 60
        val seconds = totalSeconds % 60
        val millis = ms % 1000
        return "%02d:%02d.%03d".format(minutes, seconds, millis)
    }

    private fun android.graphics.RectF.toNormalizedRoi(): NormalizedRoi =
        NormalizedRoi(left, top, right, bottom)

    private fun roiKey(roi: NormalizedRoi): String =
        listOf(roi.left, roi.top, roi.right, roi.bottom).joinToString(",") { "%.4f".format(it) }
}
