package com.paneplay

import android.content.Intent
import android.content.pm.ActivityInfo
import android.hardware.display.DisplayManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.SystemClock
import android.provider.MediaStore
import android.view.Display
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import com.paneplay.analysis.AlignmentMode
import com.paneplay.analysis.AnalysisTarget
import com.paneplay.analysis.FramePair
import com.paneplay.analysis.FramePairExtractor
import com.paneplay.analysis.SeekPreviewCache
import com.paneplay.analysis.SeekPreviewExtractor
import com.paneplay.analysis.SeekPreviewFrames
import com.paneplay.diagnostics.CrashReporter
import com.paneplay.diagnostics.RuntimeLog
import com.paneplay.feature.compare.CompareAppearance
import com.paneplay.feature.compare.CompareInspection
import com.paneplay.feature.compare.CompareLoops
import com.paneplay.feature.compare.CompareNotices
import com.paneplay.feature.compare.CompareScreen
import com.paneplay.feature.compare.CompareScreenArgs
import com.paneplay.feature.compare.CompareSession
import com.paneplay.feature.compare.CompareShell
import com.paneplay.feature.compare.CompareTelemetry
import com.paneplay.feature.compare.CompareTransport
import com.paneplay.feature.compare.CompareVideo
import com.paneplay.feature.compare.ComparisonDisplayMode
import com.paneplay.feature.compare.InspectionMode
import com.paneplay.feature.compare.InspectionSessionState
import com.paneplay.feature.compare.LoopRecordingPhase
import com.paneplay.feature.compare.LoopRecordingPolicy
import com.paneplay.feature.compare.PairOrientation
import com.paneplay.feature.compare.PanelMessageSection
import com.paneplay.feature.compare.PerVideoControls
import com.paneplay.feature.compare.ReplaceSourceSheet
import com.paneplay.feature.compare.ToolbarConfig
import com.paneplay.feature.compare.UndoPlaceholderWindowMs
import com.paneplay.feature.compare.migrateGlassLevel
import com.paneplay.feature.compare.migrateTopBarBlur
import com.paneplay.feature.compare.toBottomBarStyle
import com.paneplay.feature.compare.toPanelGlassMode
import com.paneplay.feature.compare.toSliderGlassMode
import com.paneplay.feature.compare.toToolbarGlassMode
import com.paneplay.feature.home.FavoriteCallbacks
import com.paneplay.feature.home.FolderScopeKind
import com.paneplay.feature.home.HomeNotices
import com.paneplay.feature.home.HomeScreen
import com.paneplay.feature.home.HomeSessionActions
import com.paneplay.feature.home.HomeShellInputs
import com.paneplay.feature.home.HomeTopBarGlass
import com.paneplay.feature.home.LibraryCallbacks
import com.paneplay.feature.home.LibraryContentMode
import com.paneplay.feature.home.LibraryDisplayField
import com.paneplay.feature.home.LibrarySubtitleStyle
import com.paneplay.feature.home.LibraryUiPreferences
import com.paneplay.feature.home.LibraryUiState
import com.paneplay.feature.home.LibraryViewMode
import com.paneplay.feature.player.NotificationPermission
import com.paneplay.feature.player.PlaybackService
import com.paneplay.feature.player.PlayerPipTargets
import com.paneplay.feature.player.PlayerPlaylist
import com.paneplay.feature.player.PlayerPlaylistItem
import com.paneplay.feature.player.PlayerQueueOrigin
import com.paneplay.feature.player.PlayerRequest
import com.paneplay.feature.player.PlayerScreen
import com.paneplay.feature.player.PlayerSeekTargets
import com.paneplay.feature.player.PlayerSkipTargets
import com.paneplay.feature.player.VideoFilterSettings
import com.paneplay.feature.player.mergedProgressMs
import com.paneplay.feature.player.playerQueueOriginOf
import com.paneplay.feedback.MarkerFeedback
import com.paneplay.feedback.OperationFeedback
import com.paneplay.media.VideoMetadata
import com.paneplay.media.VideoMetadataReader
import com.paneplay.media.VideoPlaybackProfile
import com.paneplay.media.library.AllFilesAccess
import com.paneplay.media.library.LibraryRefreshPlan
import com.paneplay.media.library.LibraryVideo
import com.paneplay.media.library.LibraryVideoCache
import com.paneplay.media.library.VideoDeleteNotice
import com.paneplay.media.library.VideoFileEditor
import com.paneplay.media.library.VideoLibraryQuery
import com.paneplay.media.library.VideoNameRules
import com.paneplay.media.library.VideoSort
import com.paneplay.media.library.diffLibraryRows
import com.paneplay.media.library.planLibraryRefresh
import com.paneplay.media.library.restoreVideoRows
import com.paneplay.media.library.withoutUris
import com.paneplay.navigation.AppDestination
import com.paneplay.navigation.PredictiveBackMotion
import com.paneplay.playback.BrightnessFollowSystem
import com.paneplay.playback.DecoderMode
import com.paneplay.playback.FrameStepPolicy
import com.paneplay.playback.GestureSettings
import com.paneplay.playback.Media3PlayerController
import com.paneplay.playback.PerformanceSample
import com.paneplay.playback.PerformanceSessionState
import com.paneplay.playback.PlaybackCoordinator
import com.paneplay.playback.PlaybackPerformanceTracker
import com.paneplay.playback.PlaybackTelemetry
import com.paneplay.playback.ReferenceTimeline
import com.paneplay.playback.SourceRole
import com.paneplay.playback.SourceRolePolicy
import com.paneplay.playback.StepMode
import com.paneplay.playback.SyncTelemetry
import com.paneplay.playback.SyncTelemetryCalculator
import com.paneplay.playback.VideoDynamicRange
import com.paneplay.playback.VideoPlaybackDecision
import com.paneplay.playback.VideoPlaybackDecisionPolicy
import com.paneplay.selection.VideoSelection
import com.paneplay.session.ComparisonSession
import com.paneplay.session.ComparisonSessionStore
import com.paneplay.session.FavoriteStore
import com.paneplay.session.LoopRange
import com.paneplay.session.ObservationMarker
import com.paneplay.session.RecentVideo
import com.paneplay.session.RecentVideoLibrary
import com.paneplay.session.RecentVideoStore
import com.paneplay.session.SessionPresentation
import com.paneplay.session.SessionRestorePolicy
import com.paneplay.session.SessionSlotBuilder
import com.paneplay.session.VideoDisplayOrder
import com.paneplay.session.VideoSlotPolicy
import com.paneplay.session.favoriteKeyOf
import com.paneplay.settings.ReplaceSourceTier
import com.paneplay.settings.SettingsPreferences
import com.paneplay.ui.glass.BottomBarStyle
import com.paneplay.ui.glass.GlassLevel
import com.paneplay.ui.glass.PanelGlassMode
import com.paneplay.ui.glass.SliderGlassMode
import com.paneplay.ui.glass.ToolbarGlassMode
import com.paneplay.ui.glass.TopBarGlassTuning
import com.paneplay.ui.theme.ColorSpecVersion
import com.paneplay.ui.theme.ColorStyle
import com.paneplay.ui.theme.PanePlayTheme
import com.paneplay.ui.theme.SettingsAboutArgs
import com.paneplay.ui.theme.SettingsAppearanceArgs
import com.paneplay.ui.theme.SettingsDiagnosticsArgs
import com.paneplay.ui.theme.SettingsHostArgs
import com.paneplay.ui.theme.SettingsLibraryArgs
import com.paneplay.ui.theme.SettingsMotionArgs
import com.paneplay.ui.theme.SettingsPlaybackArgs
import com.paneplay.ui.theme.SettingsScreen
import com.paneplay.ui.theme.SettingsScreenArgs
import com.paneplay.ui.theme.ThemeMode
import com.paneplay.ui.theme.ToneSeed
import com.paneplay.ui.theme.UpdateStatus
import com.paneplay.ui.theme.refreshIndicatorRemainingMs
import com.paneplay.ui.theme.resolveDark
import com.paneplay.ui.theme.themeRevealEffect
import com.paneplay.update.UpdateChannel
import com.paneplay.update.UpdateChecker
import com.paneplay.update.UpdateInfo
import com.paneplay.update.UpdateInstaller
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
class MainActivity :
    ComponentActivity(),
    com.paneplay.playback.PlayerRosterHost {
    override fun onResume() {
        super.onResume()
        applyRequestedMaxRefreshRate()
        // 视频库：先按需问一次读权限（同一次进程只问一次），再把权限态与列表拉齐
        ensureMediaPermission()
        syncMediaPermission()
        syncAllFilesAccess()
        // 通知权限只能从系统设置改：没有回调，回到前台是唯一能观察到变化的时机
        syncNotificationPermission()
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

    internal companion object {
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

        /**
         * 持续缓冲多久才算「该路自己跟不上」。缓冲过的路本该等它自己恢复——
         * 原先一被纠偏 reseek 就回 READY → 降级被立即撤销 → 下一秒再降级，
         * 65 秒里 reseek 12 次、降级反复翻转，该路全程缓冲（真机 2154 日志）。
         */
        const val SEEK_RESUME_TIMEOUT_MS = 1_500L
        const val TELEMETRY_UPDATE_INTERVAL_MS = 500L

        /** 色调三键：固定色调名 / 自定义色（`0xRRGGBB`，缺省 = -1 表示未选）/ 色板（逗号分隔的 hex）。
         * 旧的 `app_palette` 键不再读取（旧存档静默回落默认色）。 */
        /**
         * 取色三键（按枚举 `name` 存，缺省 = 各自枚举的 DEFAULT）。
         *
         * 与色调三键分开：色调管**色相来源**（选了哪个色 / 自定义色 / 色板），这三键管
         * **怎么生成**（是否取系统壁纸、用哪套算法、用哪版规范）。
         * 莫奈开启时色调置灰但**保留其存档值**——关掉莫奈要能回到用户上次选的色，
         * 不要因为置灰就把色调键清空。
         */
        /**
         * 工具栏观感档位（`DEFAULT`/`FROSTED`/`LIQUID`，按枚举 `name` 存）。**缺省 = `DEFAULT`**。
         *
         * 不复用旧的布尔键 `liquid_glass`：布尔只表达「玻璃开/关」两态，表达不了毛玻璃与液态玻璃之分。
         * 旧键（老存档里可能有）不再读取，静默按缺省回落默认档。
         */
        const val TOOLBAR_GLASS_MODE_KEY = "toolbar_glass_mode"

        /**
         * 控制面板玻璃（`PanelGlassMode`，按枚举 `name` 存）。**缺省 = `OFF`**。
         *
         * 与工具栏键 `toolbar_glass_mode` **互相独立**（用户 2026-09-26 拍板：面板要能单独调）。
         * 面板面积是胶囊的 8 倍以上，两处最优档位本来就未必相同。
         */
        const val PANEL_GLASS_KEY = "panel_glass_mode"

        /**
         * 滑块条（音量条 / 亮度条）观感（`SliderGlassMode`，按枚举 `name` 存）。**缺省 = `DEFAULT`**。
         *
         * 音量条与亮度条**共用**这一档（用户 2026-10-05 拍板）：两者是同一个共用件、同尺寸、同场景，
         * 分开调只会多出两个没人会分别设置的键。
         */
        const val SLIDER_GLASS_KEY = "slider_glass_mode"

        /**
         * 首页底栏观感（`BottomBarStyle`，按枚举 `name` 存）。**缺省 = `MD3`**。
         *
         * 与工具栏/面板/滑块条三个键互相独立：底栏默认档是标准 `NavigationBar`（不挂录制层），
         * 另两档是**悬浮胶囊**玻璃，档位混用会让「默认档零开销」这条失效。
         */
        const val BOTTOM_BAR_STYLE_KEY = "bottom_bar_style"

        /**
         * 玻璃质感的**总档**（`GlassLevel`，按枚举 `name` 存）。**缺省 = 按四个旧键迁移**。
         *
         * 收口动机（用户 2026-11-11）：同一个「毛玻璃」原本要在四处各选一次。总档负责「一起改」，
         * 逐处差异交给 [GLASS_OVERRIDE_KEY]。迁移规则见 `migrateGlassLevel`：四个旧键同级 → 总档取该级、
         * 覆盖关；不同级 → 总档取底栏那一级、覆盖开，四处旧值原样保留。
         */
        const val GLASS_LEVEL_KEY = "glass_level"

        /** 「按位置覆盖」开关：为真时四处各自生效，总档只作为选择起点。缺省 = 迁移结果。 */
        const val GLASS_OVERRIDE_KEY = "glass_override"

        /**
         * 顶栏模糊开关（默认关）。2026-11-15 起顶栏只有一个布尔：开 = 采样模糊 + 软边，关 = 不透明底。
         *
         * 旧键 [TOP_BAR_GLASS_ENABLED_KEY] / [TOP_BAR_GLASS_LEVEL_KEY] 只用于一次性迁移
         * （见 `migrateTopBarBlur`），`top_bar_edge` 不再读取。
         */
        const val TOP_BAR_BLUR_KEY = "top_bar_blur"

        /** 顶栏玻璃九维参数（调参面板拖动即写）。缺失 = 用 `TopBarGlassTuning.Default`。 */
        const val TOP_BAR_TUNING_BLUR_KEY = "top_bar_tuning_blur"
        const val TOP_BAR_TUNING_VEIL_KEY = "top_bar_tuning_veil"
        const val TOP_BAR_TUNING_BRIGHTNESS_KEY = "top_bar_tuning_brightness"
        const val TOP_BAR_TUNING_CONTRAST_KEY = "top_bar_tuning_contrast"
        const val TOP_BAR_TUNING_SATURATION_KEY = "top_bar_tuning_saturation"
        const val TOP_BAR_TUNING_LENS_BAND_KEY = "top_bar_tuning_lens_band"
        const val TOP_BAR_TUNING_LENS_AMOUNT_KEY = "top_bar_tuning_lens_amount"
        const val TOP_BAR_TUNING_RIM_KEY = "top_bar_tuning_rim"
        const val TOP_BAR_TUNING_INNER_SHADOW_KEY = "top_bar_tuning_inner_shadow"
        const val TOP_BAR_TUNING_FADE_KEY = "top_bar_tuning_fade"

        /** 顶栏玻璃参数的存档版本号（缺省 0）。用于一次性把旧默认值迁到新默认，见读档处的 v1 迁移。 */
        const val TOP_BAR_TUNING_VERSION_KEY = "top_bar_tuning_version"

        /** 旧键（迁移用）：顶栏玻璃开关。 */
        const val TOP_BAR_GLASS_ENABLED_KEY = "top_bar_glass_enabled"

        /** 旧键（迁移用）：顶栏档位，空串 = 跟随「玻璃质感」总档。 */
        const val TOP_BAR_GLASS_LEVEL_KEY = "top_bar_glass_level"

        /** 播放页周期性回写进度的间隔。30 秒 = 「后台被回收最多丢半分钟」与写盘次数的折中。 */
        internal const val PROGRESS_SAVE_INTERVAL_MS = 30_000L

        /** 会话内进度采样周期（只喂内存表，不写盘）。 */
        internal const val PROGRESS_SAMPLE_INTERVAL_MS = 1_000L

        /** 「回到上次播放状态」最小有效位置：低于此值视为初始态不恢复/不提示 */
        const val RESUME_MIN_POSITION_MS = 3_000L
    }

    /** 播放器池的持有者（候选 2：从散落字段收进 PlayerRoster；后续 coordinator/回调继续往这里聚）。 */
    internal val playerRoster = com.paneplay.playback.PlayerRoster()

    /** 兼容既有调用：只读视图，读取的仍是 PlayerRoster 持有的同一份池（下标 == 身份号）；写入口只剩 PlayerRoster。 */
    internal val players: List<ExoPlayer> get() = playerRoster.players

    /** 同步协调器由 PlayerRoster 持有；此处只做转发（初始化时机与原先一致）。 */
    internal val coordinator: PlaybackCoordinator get() = playerRoster.coordinator
    private lateinit var sessionStore: ComparisonSessionStore

    /** 应用级设置偏好深模块（候选 3）：键名 / 缺省 / 编码形态都收在它里面。 */
    private val settingsPrefs by lazy { SettingsPreferences(getPreferences(MODE_PRIVATE)) }

    /**
     * 最近播放视频的持久化（独立 prefs 文件 `recent_videos`）。
     *
     * 与会话库**分开**：会话是用户自己攒的项目（不截断），最近播放是入口（上限
     * [RecentVideoLibrary.LIMIT] 条、同 URI 覆盖），两者的清理口径本来就不该绑在一起。
     */
    internal lateinit var recentVideoStore: RecentVideoStore

    /** 收藏的持久化（独立 prefs 文件 `favorites`）。 */
    internal lateinit var favoriteStore: FavoriteStore

    /**
     * 最近播放的修订号：+1 触发首页那份 `recentVideos` 走 IO 重读（与会话列表同一范式）。
     *
     * 不要在合成期直接 `recentVideoStore.loadAll()`：读盘落在进入对比页那一帧上，
     * 会话列表早年就是这么踩到 223ms 主线程卡顿的（见 `homeSessions` 处的注释）。
     */
    internal var recentRevision by mutableStateOf(0)

    /** 收藏改动计数：与 [recentRevision] 同一范式，界面据此在 IO 上重读。 */
    internal var favoritesRevision by mutableStateOf(0)
    internal lateinit var crashReporter: CrashReporter
    internal val selectedUris = mutableStateListOf<Uri>()

    /**
     * **显示顺序（座位表）**：`displayOrder[slot] = 身份序号`。空表 = 自然顺序。
     *
     * 这是「调整视频排序」的唯一落点——**不重排 [selectedUris]/[players]**。
     * 原因（勿重新推导，2026-XX 实测）：全仓身份 `"video-N"` 由下标派生，重排数组要求
     * `sourceRoles`/`offsetsMs`/`sourceVolumes`/`sourceSpeeds`/`sourceMutedSources`/
     * `detachedSources`/`lastPositions`/`markers[].sourceId`/`loops[].target`/
     * `referenceSource`/`analysisTargetSource` 同步置换，漏一处即静默错位。
     * 另外 `players` 重排会让格位换绑 player = 重绑表面 = 纯黑 80~150ms。
     */
    internal val displayOrder = mutableStateListOf<Int>()

    /**
     * 每路**自定义名称**（按身份序号存，空串 = 未命名）。
     *
     * 与 `displayNameCache`/`VideoMetadata.displayName` 严格分开：后者参与容器 MIME
     * 判定（`VideoContainerMime.preferFor`/`isVideoUri`），被别名覆盖会让 MPEG-TS 预判失效
     * （每次白费约 2.2 秒扫描）。别名只用于显示。
     */
    internal val videoNames = mutableStateListOf<String>()

    /**
     * **已删除的槽位**（身份序号）：不参与画面与列表，设置已清空，**入存档**。
     *
     * 与 [hiddenSlots] 的区别（勿混）：
     *  - 删除 = 持久态：清该路设置、释放播放器、不再占「视频列表」行；
     *  - 隐藏 = 临时态：保留设置与播放器实例、仍占一行（可点眼睛恢复）、**不入存档**。
     * 两者共用同一套停用语义（都不参与画面与播放），四类视图统一由
     * [com.paneplay.session.VideoSlotPolicy] 导出。
     */
    internal val removedSlots = mutableStateOf<Set<Int>>(emptySet())

    /** **已隐藏的槽位**（身份序号）：临时屏蔽，不入存档，重进会话默认全部可见。 */
    internal val hiddenSlots = mutableStateOf<Set<Int>>(emptySet())

    /**
     * 当前**画面路**数量（活跃路数）：路数上下限的**唯一**判据。
     *
     * 隐藏与删除都会减少它；隐藏不改变「视频列表」行数，删除才减。
     *
     * 撤销窗口内已暂存删除的路（[pendingVideoDeletes]）**也算在里面**：本窗口的播放语义是
     * 「点删除当帧就停播并移出画面」（与改造前逐条等价），那一路当帧已经不在画面里，所以它必须
     * 立刻从路数里减掉——上限/下限按钮也就同步变灰/复亮。**不存在**第二份「再减掉暂存数」的
     * 有效路数：那会把同一路减两次，按钮过早变灰。
     */
    internal val activeVideoCount: Int
        get() = VideoSlotPolicy.activeCount(
            removed = removedSlots.value + pendingVideoDeletes,
            hidden = hiddenSlots.value,
            count = selectedUris.size,
        )

    /**
     * 行内撤销占位条的两份暂存（撤销入口在列表行内，不再走 Snackbar / 面板反馈行）。
     *
     * 窗口内数据**原封不动**（不真删），只有 3.5 秒窗口走满才落地（[commitLoopDelete] /
     * [commitMarkerDelete]）——所以「撤销」＝把该项从暂存里摘掉，无需恢复逻辑。
     * 按**实例身份**匹配、不按下标：删一条不会串台到同参数的另一条。
     */
    // 循环与标记都是 data class：同参数两条值相等但确实是两条，所以按对象身份判等（见 StagedDeletion）。
    private val loopDeletions = com.paneplay.ui.StagedDeletion<LoopRange>(byIdentity = true)
    private val markerDeletions = com.paneplay.ui.StagedDeletion<ObservationMarker>(byIdentity = true)

    /**
     * 「视频列表」行的待删暂存（身份序号）：与上面两份同范式（点删除 → 暂存 → 到点提交 / 撤销），
     * 但**播放语义是改造前的原语义**——点垃圾桶当帧就 `stop()` 并移出画面（同框路数立刻少一路），
     * 只是「视频列表」里那一行仍在原位显示矮占位条；[removedSlots] 与资源释放推迟到
     * [UndoPlaceholderWindowMs] 窗口走满（[commitVideoDelete]）。
     *
     * 所以本集合是「**当帧已停用**」的一部分：它同时进 [inactiveSlots] 与 [activeVideoCount]，
     * 画面、活跃路数、参考路改指、同步集合都当它已删（见 [requestVideoDelete] 的当帧段）。
     * 撤销（[undoVideoDelete]）再把这一路沿既有的「停过又回来」路径放回画面（`reattachSource` +
     * `prepare()`），行恢复原样、数据从未改动（[removedSlots] 全程不动）。
     * 用 `Set<Int>`：身份唯一，天然去重。
     */
    /** 视频删除的暂存与窗口：键是**列表行身份序号**（本身就是唯一值）。 */
    private val videoDeletions = com.paneplay.ui.StagedDeletion<Int>()
    private val pendingVideoDeletes: Set<Int> get() = videoDeletions.pending

    /**
     * 项目库会话行的待删暂存（会话 id）：点「删除」只进这里——[sessionStore] 与
     * [sessionRevision] 全程不动，所以首页那份 `homeSessions` 仍是原样（行留在原位、行数不变），
     * 到点才由 [commitSessionDelete] 落地。
     *
     * 用 `Set<String>`：会话 id 唯一，天然去重；窗口内撤销＝把这个 id 摘掉（数据从未改动）。
     */
    /** 会话删除的暂存与窗口（见 [com.paneplay.ui.StagedDeletion]）。 */
    private val sessionDeletions = com.paneplay.ui.StagedDeletion<String>()
    private val pendingSessionDeletes: Set<String> get() = sessionDeletions.pending

    /** 「已删除 N 个会话 · 撤销」的载荷（与视频删除同一范式）：窗口开着时非空。 */
    private var sessionDeleteNotice by mutableStateOf<com.paneplay.session.SessionDeleteNotice?>(null)

    /**
     * 整卡「清除全部预设并退出循环」的撤销暂存：[loopRanges] 的**整体快照**（null = 无暂存）。
     *
     * 点清空**当帧不清空、不退出循环**——[loopRanges] / [activeLoopIndex] 原样不动，所以循环组
     * 列表区被一条 32dp 矮条（文案「已清除 N 个循环预设」，N 取本快照条数）替代；到点才由
     * [commitLoopClear] 真正清空并退出循环。窗口内撤销＝丢快照。
     */
    // 整卡清空：至多一份快照，键按对象身份（清空 → 撤销 → 再清空会产生值相等的另一份列表）。
    private val loopClearDeletion = com.paneplay.ui.StagedDeletion<List<LoopRange>>(byIdentity = true)
    internal val offsetsMs = mutableStateMapOf<String, Long>()
    internal val videoMetadata = mutableStateMapOf<String, VideoMetadata>()
    internal val playbackTelemetry = mutableStateMapOf<String, PlaybackTelemetry>()
    private val syncTelemetry = mutableStateMapOf<String, SyncTelemetry>()
    internal val liveBitrateBps = mutableStateMapOf<String, Long>()

    /**
     * 已在飞（IO 线程正读文件大小）的码率请求。
     *
     * 不是状态、不该触发重组，所以是普通 set —— 它只挡「READY 反复触发 → 重复派发 IO」。
     */
    internal val bitrateInFlight = HashSet<String>()
    internal val readyStates = mutableStateMapOf<String, Boolean>()
    private val blockedStates = mutableStateMapOf<String, String>()
    internal val renderTrackers = mutableMapOf<String, PlaybackPerformanceTracker>()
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
    internal var anySourcePlayingState by mutableStateOf(false)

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
     * `activePlayers` 全体判——降级路也算，与 `togglePlayback()` 里
     * 的 `allEnded`（MainActivity.kt 全播完分支）保持同一判据，避免按钮说重播、点下去却起播。
     */
    private var allSourcesEndedState by mutableStateOf(false)
    private var logicalPositionState by mutableStateOf(0L)
    internal var sourceSeekPreview by mutableStateOf<SeekPreviewFrames?>(null)
    private var currentSessionName by mutableStateOf("")

    /**
     * **会话稳定 id**：只在真正新建 / 恢复会话时重算，之后不再随 `selectedUris` 变化。
     *
     * 为什么不能用 `selectedUris.joinToString("|")` 现算：增删路数会改变该串，
     * 而 `SessionLibrary.upsert` 按 id 判重 → 补一路就在项目库里**多出一条新会话**
     * （真机复现）。稳定 id 让「同一会话的内容变更」仍然更新同一条记录。
     */
    private var currentSessionId: String = ""
    internal var showSourceSeekPreview by mutableStateOf(false)

    /** 当前拖动预览归属的路；null=无拖动。 */
    internal var sourceSeekPreviewSource by mutableStateOf<String?>(null)
    internal var seekPreviewJob: Job? = null
    internal var seekPreviewRequestId = 0L
    internal var seekGestureId = 0L
    internal val seekPreviewCache = SeekPreviewCache()
    internal val seekPreviewRequests = Channel<SeekPreviewRequest>(Channel.CONFLATED)
    internal var seekPreviewSession: SeekPreviewExtractor.Session? = null
    internal var seekPreviewSessionKey: String? = null
    internal var durationMs by mutableLongStateOf(0L)
    internal var referenceSource: String
        get() = inspectionSession.referenceSource
        set(value) {
            inspectionSession = inspectionSession.copy(referenceSource = value)
        }
    internal var isMuted by mutableStateOf(false)
    internal val sourceVolumes = mutableStateMapOf<String, Int>()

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
    internal var allSourcesAsync by mutableStateOf(false)

    /** 多循环预设（持久化）；激活项属界面状态，重进默认不循环 */
    private var loopRanges by mutableStateOf<List<LoopRange>>(emptyList())
    private var activeLoopIndex by mutableStateOf(-1)
    private var loopDraftStartMs by mutableLongStateOf(-1L)
    private var loopDraftEndMs by mutableLongStateOf(-1L)

    /**
     * 区间录制相位（界面状态，不持久化——重进会话默认不录制）。
     *
     * 三态而非一个布尔的理由见 `LoopRecordingPhase`：点 X / 返回键后要先播完离场动画
     * 才清草稿，否则卡片顶部进度带会先塌成 0 再淡出、胶囊宽度也会跳。
     */
    private var loopRecordPhase by mutableStateOf(LoopRecordingPhase.IDLE)

    /**
     * 面板「录制」键入口：清草稿 → 进录制态 → **关闭控制面板**（用户拍板：点击即关面板）。
     * 允许打断离场中的上一次录制（直接回到 RECORDING），否则连点两次录制键会被
     * 上一次的离场相位吞掉一次。
     */
    private fun startLoopRecording() {
        loopDraftStartMs = -1L
        loopDraftEndMs = -1L
        loopRecordPhase = LoopRecordingPhase.RECORDING
        controlDrawerOpen = false
    }

    /**
     * 请求结束录制（X 键「取消」分支、X 键提交后、返回键）：**只推进相位，不清草稿**。
     * 清草稿由离场动画跑完后的 `LaunchedEffect` 负责——这正是「点击确认后动画离场」成立的前提。
     */
    private fun exitLoopRecording() {
        if (loopRecordPhase != LoopRecordingPhase.IDLE) loopRecordPhase = LoopRecordingPhase.EXITING
    }

    /** 瞬时时机的硬复位（换页/回项目库/会话重置）：不走动画，直接抹掉。 */
    private fun resetLoopRecording() {
        loopRecordPhase = LoopRecordingPhase.IDLE
        loopDraftStartMs = -1L
        loopDraftEndMs = -1L
    }

    /** 控制面板内嵌反馈行：Snackbar 被面板 Sheet 遮挡，同步/循环等面板内操作反馈都走这里 */

    /**
     * 面板反馈统一写入。
     *
     * [section] 是**归属组**，决定提示渲染在哪个折叠组内——每个写入点必须如实标注
     * （标错的后果是提示出现在别的组里，或该组收起时看不到）。
     */
    private fun setPanelMessage(
        message: String?,
        action: String? = null,
        section: PanelMessageSection? = null,
    ) {
        panelMessage = message
        panelMessageAction = action
        panelMessageSection = section
    }

    /**
     * 面板反馈行「撤销」：删除类撤销的入口已全部移入占位条（行内 / 整卡），当前没有任何写入点
     * 会带动作标签，这里只负责收掉反馈行——保留这条通用入口是为了不把反馈行的动作能力一并拆掉。
     */
    private fun undoPanelAction() {
        setPanelMessage(null)
    }

    /**
     * 循环预设行点「删除该预设」：**只进入行内撤销占位**，不动 [loopRanges]——
     * 到点落地走 [commitLoopDelete]，撤销走 [undoLoopDelete]。
     *
     * 数据在窗口内保持原样，因此下标全程有效：不需要「暂存被删项再按下标塞回」那套补偿。
     */
    private fun requestLoopDelete(index: Int) {
        if (index !in loopRanges.indices) return
        val loop = loopRanges[index]
        loopDeletions.stage(loop)
    }

    /** 行内占位条「撤销」：仅摘掉暂存（数据从未改动），行按同一组运动参数原路回放。 */
    private fun undoLoopDelete(loop: LoopRange) {
        loopDeletions.drop(loop)
    }

    /**
     * 3.5 秒窗口走满：**此处才是真删**（原 `onDeleteLoop` 实现体）。
     *
     * 撤销入口已由行内占位条承接，故不再写 `panelMessageAction = "撤销"`；反馈行改走
     * [setPanelMessage]，顺带作废别的未消费撤销暂存（与反馈行「消失即作废」同一条约定）。
     */
    private fun commitLoopDelete(loop: LoopRange) {
        loopDeletions.drop(loop)
        val index = loopRanges.indexOfFirst { it === loop }
        if (index < 0) return
        loopRanges = loopRanges.filterIndexed { i, _ -> i != index }
        if (activeLoopIndex == index) activeLoopIndex = -1
        else if (activeLoopIndex > index) activeLoopIndex -= 1
        saveSession()
        setPanelMessage("已删除循环 ${index + 1}", section = PanelMessageSection.ALIGNMENT)
    }

    /**
     * 整卡「清除全部预设并退出循环」：**只进整卡撤销暂存**，当帧不清空 [loopRanges]、也不退出循环
     * （与 [requestLoopDelete] 同一条约定：窗口内数据原样，于是下标/身份全程有效、撤销无需恢复逻辑）。
     *
     * 侧效：循环组列表区被一条 32dp 矮条替代（见 `ControlDrawerPanel` 的 `pendingLoopClearCount`），
     * 「清除全部预设并退出循环」那一行随之消失——**窗口内无法再次触发**清空。
     */
    private fun requestLoopClear() {
        if (loopClearDeletion.count > 0) return
        if (loopRanges.isEmpty()) return
        loopClearDeletion.stage(loopRanges)
    }

    /** 整卡矮条「撤销」：丢快照即可（[loopRanges] / [activeLoopIndex] 从未改动）。 */
    private fun undoLoopClear() {
        loopClearDeletion.clear()
    }

    /**
     * 3.5 秒窗口走满：**此处才是真清空 + 退出循环**（原 `onClearLoop` 的落地动作）。
     *
     * 撤销入口已由整卡矮条承接，故不再挂面板反馈行的动作（否则两处撤销入口并存）。
     */
    private fun commitLoopClear() {
        val staged = loopClearDeletion.drain().firstOrNull() ?: return
        // staged 只是快照，真清空用的是当前列表（窗口内列表从未改动，二者相等）
        check(staged === loopRanges) { "循环列表在撤销窗口内被改动过" }
        loopRanges = emptyList()
        activeLoopIndex = -1
        saveSession()
        setPanelMessage("已清除全部循环", section = PanelMessageSection.ALIGNMENT)
    }

    /** 标记行点「删除标记」：只进入行内撤销占位，不动 [markers]（见 [requestLoopDelete] 同款约定）。 */
    private fun requestMarkerDelete(index: Int) {
        if (index !in markers.indices) return
        val marker = markers[index]
        markerDeletions.stage(marker)
    }

    /** 行内占位条「撤销」：仅摘掉暂存。 */
    private fun undoMarkerDelete(marker: ObservationMarker) {
        markerDeletions.drop(marker)
    }

    /** 3.5 秒窗口走满：真正删除标记（原 `onDeleteMarker` 实现体）。 */
    private fun commitMarkerDelete(marker: ObservationMarker) {
        markerDeletions.drop(marker)
        val index = markers.indexOfFirst { it === marker }
        if (index < 0) return
        markers.removeAt(index)
        statusMessage = "已删除标记"
        saveSession()
    }

    /**
     * 项目库会话行点「删除」：**只进暂存**——[sessionStore] 与 [sessionRevision] 都不动；
     * 首页那份列表在输入处就滤掉待删项，所以该行**当拍消失**，反悔入口是底部那条提示。
     *
     * 历史：最早是「确认弹窗 → 点确认即真删」，弹窗整块删除后曾用行内矮占位条，
     * 2026-12-01 用户选定改为「与视频删除同一套」的底部提示。
     */
    private fun requestSessionDelete(session: ComparisonSession) {
        if (!sessionDeletions.stage(session.id)) return
        // 行在**这一拍**就从列表消失（宿主传给首页的 sessions 已滤掉待删项），
        // 反悔入口是底部那条提示 —— 与视频删除同一套（用户 2026-12-01 选「方向二」）。
        sessionDeleteNotice = com.paneplay.session.SessionDeleteNotice(
            count = sessionDeletions.count,
            token = sessionDeletions.token,
        )
    }

    /** 底部提示上的「撤销」：整批摘回（磁盘与 [sessionRevision] 从未改动）。 */
    private fun undoSessionDeletes() {
        sessionDeletions.clear()
        sessionDeleteNotice = null
    }

    /** 3.5 秒窗口走满：整批真删（一次 `sessionRevision++`，首页只重读一次列表）。 */
    private fun commitSessionDeletes() {
        val ids = sessionDeletions.drain()
        sessionDeleteNotice = null
        if (ids.isEmpty()) return
        ids.forEach { sessionStore.delete(it) }
        sessionRevision++
    }

    /** 控制面板内嵌反馈行：Snackbar 被面板 Sheet 遮挡，同步/循环等面板内操作反馈都走这里 */
    private var panelMessage by mutableStateOf<String?>(null)

    /** 面板反馈行动作标签（如「撤销」），null = 无动作 */
    private var panelMessageAction by mutableStateOf<String?>(null)

    /** 反馈归属组：决定它渲染在哪个折叠组内。 */
    private var panelMessageSection by mutableStateOf<PanelMessageSection?>(null)

    /**
     * 按显示序取出**列表行**身份：`includeHidden` 时含隐藏路（「视频列表」的行集合），
     * 否则只取画面路。
     *
     * 一律经 `VideoSlotPolicy` 导出（禁止各处自行 filter），避免「列表行/画面路」两套判据漂移。
     */
    private fun displayOrderIdentities(includeHidden: Boolean): List<Int> =
        VideoDisplayOrder.orderedIdentities(
            order = displayOrder,
            removed = removedSlots.value,
            hidden = hiddenSlots.value,
            count = selectedUris.size,
            includeHidden = includeHidden,
        )

    /** 组装单个 `CompareVideo`；[hidden] 供列表行标记（画面路恒 false）。 */
    private fun compareVideoFor(identity: Int, hidden: Boolean): CompareVideo? {
        val uri = selectedUris.getOrNull(identity) ?: return null
        val player = players.getOrNull(identity) ?: return null
        val sourceId = "video-$identity"
        return CompareVideo(
            sourceId, uri, player, sourceId == referenceSource,
            videoMetadata[uri.toString()],
            sourceRoles.getOrElse(identity) { SourceRole.REF },
            liveBitrateBps = liveBitrateBps[sourceId],
            customName = videoNames.getOrNull(identity)?.takeIf(String::isNotBlank),
            hidden = hidden,
        )
    }

    /**
     * 隐藏 / 恢复一路。
     *
     * 隐藏 = 临时屏蔽：**保留设置与播放器实例**，只把它从画面路集合拿掉并 `stop()`。
     * 播放器不 `release()` 是刻意的——隐藏是随时可恢复的动作，重建播放器会让那格表面
     * 重新挂载（纯黑 80~150ms，见 `docs/rules-playback.md`）。
     */
    internal fun toggleVideoHidden(identity: Int) {
        if (identity !in selectedUris.indices) return
        val hidden = hiddenSlots.value
        val sourceId = "video-$identity"
        if (identity in hidden) {
            hiddenSlots.value = hidden - identity
            // 走 reattachSource 而**不是** seekSource：后者内部 `detachedSourceIds.add(sourceId)`，
            // 一次恢复就把该路永久标成独立路（真机复现：「恢复后变成独立视频」）。
            // reattachSource 恰好是「单路回归同步」语义——清 detached、清速度覆盖、对齐逻辑位置。
            coordinator.reattachSource(
                sourceId,
                logicalPositionMs,
                nowMs = SystemClock.elapsedRealtime(),
                play = isPlaying,
            )
            // 该路此前被 stop()，`prepare()` 不会自动重来 → 必须显式重新准备，
            // 否则 readyStates 恒 false，播放卡在「等待所有视频准备完成」。
            runCatching { players.getOrNull(identity)?.prepare() }
            applyActiveSources()
        } else {
            if (!VideoSlotPolicy.canHide(removedSlots.value, hidden, selectedUris.size, identity)) {
                setPanelMessage("至少保留 ${VideoSlotPolicy.MIN_ACTIVE} 路视频", section = PanelMessageSection.VIDEO_LIST)
                return
            }
            hiddenSlots.value = hidden + identity
            // 停住但保留实例：隐藏是随时可恢复的动作，重建会让那格表面重新挂载（黑 80~150ms）
            runCatching { players.getOrNull(identity)?.stop() }
            applyActiveSources()
            // 循环目标指向被隐藏的路时退回「整体」（界面与执行同判据）
            detachLoopsTargeting(identity)
            // 参考路被隐藏则改指剩余路（用户拍板：允许隐藏参考路并自动改指）
            ensureReferenceIsActive()
        }
        saveSession()
    }

    /**
     * 「视频列表」行点垃圾桶：**当帧段**（停播 + 移出画面），落地与撤销见 [commitVideoDelete] /
     * [undoVideoDelete]。
     *
     * 改造前点击那一刻做的动作**逐条都在这里**：该路立即 `stop()`、进 [pendingVideoDeletes]
     * （于是 [inactiveSlots] / [activeVideoCount] / `activeSourceIds` 当帧就少了这一路——同框路数
     * 立刻少一路）、指向它的循环退回「整体」、参考路被删则改指剩余路、写面板反馈。
     * 与改造前**唯一的差别**：`removedSlots` 与播放器释放推迟到窗口走满，好让「视频列表」的那一行
     * 原地留一条矮占位条承接撤销。
     *
     * 删除按钮的可用性判据与今天一致（`video.hidden || canDeleteVideo`，见 `VideoOrderList`）；
     * 这里再用 [VideoSlotPolicy.canDelete] 复核一次，并且**把已暂存的删除一并算作已删**——窗口内
     * [removedSlots] 不动，若不复核，用户能连点出「到点才发现低于下限」的删除（白等一个窗口，
     * 且那一路的播放已停）。
     */
    private fun requestVideoDelete(identity: Int) {
        if (identity !in selectedUris.indices) return
        if (identity in removedSlots.value) return
        if (identity in pendingVideoDeletes) return
        val canDelete = VideoSlotPolicy.canDelete(
            removed = removedSlots.value + pendingVideoDeletes,
            hidden = hiddenSlots.value,
            count = selectedUris.size,
            identity = identity,
        )
        if (!canDelete) {
            setPanelMessage("至少保留 ${VideoSlotPolicy.MIN_ACTIVE} 路视频", section = PanelMessageSection.VIDEO_LIST)
            return
        }
        // 当帧段：这一路立刻退出活跃集与画面（与改造前的点击效果逐条等价）
        videoDeletions.stage(identity)
        runCatching { players.getOrNull(identity)?.stop() }
        applyActiveSources()
        // 循环目标指向被删的路时退回「整体」（界面与执行同判据）
        detachLoopsTargeting(identity)
        // 参考路被删则改指剩余路（与隐藏共用同一兜底）
        ensureReferenceIsActive()
    }

    /**
     * 行内占位条「撤销」：把当帧移出画面的这一路**完整放回**（画面、路数、播放），行恢复原样。
     *
     * 恢复走的是与 [toggleVideoHidden] 恢复分支**同一条既有路径** `reattachSource` + `prepare()`：
     * 该路已被 `stop()`，`prepare()` 不会自动重来，不补这一步 `readyStates` 恒 false、播放卡在
     * 「等待所有视频准备完成」；`reattachSource` 是「单路回归同步」语义（清 detached、清速度覆盖、
     * 对齐逻辑位置），不能换成 `seekSource`（后者会把该路永久标成独立路）。
     * [refreshPlayableSources] 也不能省：它是「这条路能不能播」的唯一真源，回归的槽必须重算进去。
     *
     * 数据侧无需任何回滚：[removedSlots] 窗口内从未改动。
     */
    private fun undoVideoDelete(identity: Int) {
        if (identity !in pendingVideoDeletes) return
        videoDeletions.drop(identity)
        coordinator.reattachSource(
            "video-$identity",
            logicalPositionMs,
            nowMs = SystemClock.elapsedRealtime(),
            play = isPlaying,
        )
        runCatching { players.getOrNull(identity)?.prepare() }
        refreshPlayableSources()
        saveSession()
    }

    /**
     * 撤销窗口走满：**落地段**（[removedSlots] + 释放），列表里该行随之消失。
     *
     * 当帧段已由 [requestVideoDelete] 做完（停播 / 移出画面），这里只落两件改造前发生在点击那一刻
     * 的收尾：把身份写进 [removedSlots]（入存档），再按 [finalizeDeleteVideoSlot] 的既有语义释放
     * 播放器、清该路设置。
     *
     * 顺序不能反：先把身份从暂存里摘掉再落地，否则「已在暂存」判据会把落地动作自己挡掉。
     */
    private fun commitVideoDelete(identity: Int) {
        videoDeletions.drop(identity)
        deleteVideoSlot(identity)
        // 只在真的落地后收尾：身份越界/重复时上面会原样退出，此时不该顺手清别的路
        if (identity in removedSlots.value) finalizeDeleteVideoSlot()
    }

    /**
     * 删除一路的**落地段**：把身份写进 [removedSlots]（画面与列表行都消失、入存档），播放器只停
     * 不释放——释放与清设置见 [finalizeDeleteVideoSlot]。
     *
     * 停播与「移出画面」**不在这里**（那是 [requestVideoDelete] 的当帧段）：窗口内该路早已不在
     * 画面里，落地时再做一遍只会与暂存态互相打架。同理这里**不再复核** `canDelete`——那个决定在
     * 用户点删除那一刻已经做过并且已经生效（当帧移出画面）；落地时再判一次等于同一决定判两遍，
     * 判不过就会把一路已经 `stop()`、不会自动 `prepare()` 的路原样放回画面（黑格且永不就绪）。
     * 撤销入口由行内占位条承接，故这里也不写 `panelMessageAction = "撤销"`。
     */
    internal fun deleteVideoSlot(identity: Int) {
        if (identity !in selectedUris.indices) return
        val removed = removedSlots.value
        if (identity in removed) return
        hiddenSlots.value = hiddenSlots.value - identity
        removedSlots.value = removed + identity
    }

    /**
     * 删除落地后的收尾：真正释放播放器并清空该路设置（[removedSlots] 里的每一路）。
     *
     * 触发时机 = 行内占位条的 3.5 秒窗口走满（[commitVideoDelete]）。面板反馈行消失时还会再调一次，
     * 那是兜底：此时 [removedSlots] 通常已被清过一轮，重复清理无副作用（`remove` 幂等、
     * `release()` 包在 `runCatching` 里）。
     */
    internal fun finalizeDeleteVideoSlot() {
        val removed = removedSlots.value
        if (removed.isEmpty()) return
        removed.forEach { identity ->
            val sourceId = "video-$identity"
            // 清该路设置：与「删除 = 真少一路」的语义一致，避免残留项被下次补路继承
            offsetsMs.remove(sourceId)
            // sourceRoles 是不可变 List 状态：整体替换（它是 List，没有下标写）
            if (identity in sourceRoles.indices) {
                sourceRoles = sourceRoles.toMutableList().also { it[identity] = SourceRole.UNASSIGNED }
            }
            sourceVolumes.remove(sourceId)
            sourceMutedSources.remove(sourceId)
            sourceSpeeds.remove(sourceId)
            if (identity in videoNames.indices) videoNames[identity] = ""
            markers.removeAll { it.sourceId == sourceId }
            // 播放遥测与就绪态同样以身份为键，删除后必须一并清：残留会被下次补路复用的
            // 槽位继承（`liveBitrateBps` 非 null 会让 `computeBitrateAtReady` 的判据
            // `liveBitrateBps[sourceId] == null` 为 false → 新视频沿用上一个视频的码率；
            // `readyStates` 残留还会让就绪判据在 prepare 之前短暂为 true）。
            liveBitrateBps.remove(sourceId)
            playbackTelemetry.remove(sourceId)
            readyStates.remove(sourceId)
            blockedStates.remove(sourceId)
            bufferStartsAtMs.remove(sourceId)
            renderTrackers.remove(sourceId)
            bitrateInFlight.remove(sourceId)
            performanceStates.remove(sourceId)
            // `syncTelemetry` 的峰值会被下一路的 `SyncTelemetryCalculator.update` 继承
            // （它读 `syncTelemetry[sourceId]?.peakDriftMs` 作 previousPeak）→ 不清则新视频
            // 一上来就显示上一个视频的漂移峰值。
            syncTelemetry.remove(sourceId)
            // 降级态必须显式撤掉：残留会让补路复用该槽后，新视频被 `readySourcesRequiredForPlay`
            // 与 `coordinator.setExcludedFromSync` 当成降级路排除出同步纠偏（画面不纠偏）。
            setDegraded(sourceId, false)
            runCatching { players.getOrNull(identity)?.release() }
                .onFailure { crashReporter.record("slot:release-$identity ${it.javaClass.simpleName}") }
        }
        // 参考路 / 分析目标若被删，改指剩余路：走与隐藏共用的兜底。
        // 这里曾写成「先 set referenceSource = remaining.first()，再用 SourceRolePolicy.normalize
        // 覆盖」——sourceRoles 此时已被清成 UNASSIGNED，normalize 会把**下标 0** 设成 REF，
        // 与上一行的赋值不一致（当 remaining.first() != 0 时参考路指向错）。
        ensureReferenceIsActive()
        applyActiveSources()
        saveSession()
    }

    /**
     * 点加号补路：多选文件，按空槽顺序填入；超出上限的部分丢弃并提示。
     *
     * 复用**已删除的槽位**（身份键被新视频继承），故「身份永不变」在补路时同样成立。
     */
    internal fun addVideoSlots() {
        val slots = VideoSlotPolicy.availableSlots(removedSlots.value, selectedUris.size)
        if (slots.isEmpty()) {
            setPanelMessage("已达 ${VideoSlotPolicy.MAX_SLOTS} 路上限", section = PanelMessageSection.VIDEO_LIST)
            return
        }
        pendingAddSlots = slots
        addVideoPicker.launch(arrayOf("video/*"))
    }

    /**
     * 更换视频面板里行尾「＋」：把**单个**视频加到第一个空槽（更进一步档）。
     * 复用 [applyAddedVideos] 的落槽/读元数据/重建播放器逻辑，只是不走系统选择器。
     */
    internal fun addVideoToEmptySlot(uri: Uri) {
        val slots = VideoSlotPolicy.availableSlots(removedSlots.value, selectedUris.size)
        if (slots.isEmpty()) {
            setPanelMessage("已达 ${VideoSlotPolicy.MAX_SLOTS} 路上限", section = PanelMessageSection.VIDEO_LIST)
            return
        }
        pendingAddSlots = listOf(slots.first())
        applyAddedVideos(listOf(uri))
    }

    /** 把选中的 URI 填入 [pendingAddSlots]；超出部分丢弃并提示。 */
    private fun applyAddedVideos(uris: List<Uri>) {
        val slots = pendingAddSlots
        pendingAddSlots = emptyList()
        if (uris.isEmpty() || slots.isEmpty()) return
        val accepted = uris.take(slots.size)
        accepted.forEachIndexed { i, uri ->
            val slot = slots[i]
            runCatching {
                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }.onFailure { crashReporter.record("uri:persist-add ${it.javaClass.simpleName}") }
            // 槽位只增不减：补进新槽时先把 selectedUris 扩到该下标，再写入该槽
            while (selectedUris.size < slot) selectedUris.add(uri)
            if (slot < selectedUris.size) selectedUris[slot] = uri else selectedUris.add(uri)
            removedSlots.value = removedSlots.value - slot
            // 该槽若曾用过（被删除过），旧别名必须清掉，否则新视频会继承上一个视频的名字
            while (videoNames.size <= slot) videoNames.add("")
            videoNames[slot] = ""
        }
        if (uris.size > accepted.size) {
            setPanelMessage(
                "已添加 ${accepted.size} 路，${uris.size - accepted.size} 路超过上限未加入",
                section = PanelMessageSection.VIDEO_LIST,
            )
        } else {
            setPanelMessage("已添加 ${accepted.size} 路视频", section = PanelMessageSection.VIDEO_LIST)
        }
        // 读新文件的元数据：不读则列表名回落编号（显示「视频n」），要重进会话才出文件名
        accepted.forEachIndexed { i, uri ->
            val slot = slots[i]
            resolveAddedMetadata(slot, uri)
        }
        // 新槽必须重新纳入可播集合：`playableSourceIds` 原先只在 loadVideos 算过，
        // 补路不重算它 → 新路被判「不可播」→ 不参与就绪判定、seek 被跳过 → 整页无法播放。
        refreshPlayableSources()
        rebuildPlayersForSlots()
    }

    /**
     * 异步读补进来的那一路元数据并写入 [videoMetadata]（与导入路径一致）。
     *
     * 不读的后果：列表名取 `metadata.displayName`，此时为 null → 回落显示「视频n」，
     * 必须重进会话（restoreSession 会读）才出文件名（真机复现）。
     */
    private fun resolveAddedMetadata(slot: Int, uri: Uri) {
        lifecycleScope.launch {
            val meta = withContext(Dispatchers.IO) {
                runCatching { VideoMetadataReader.read(this@MainActivity, uri) }.getOrNull()
            } ?: return@launch
            videoMetadata[uri.toString()] = meta
            // 这里**不得**写 statusMessage：它在播放页是弹窗/toast 形态，补路的反馈只该走
            // 面板的 panelMessage（用户报「多出一个弹窗提示」就是这行造成的）。
            // 元数据写入 videoMetadata（state map）本身即触发重组，列表名随之变为文件名。
            // 新文件可能改变可播集合（如补进来的正是杜比视界路），故重算一次。
            refreshPlayableSources()
        }
    }

    /**
     * 保证**参考路仍在活跃集内**：不在则改指剩余活跃路，并同步分析目标。
     *
     * 隐藏与删除都调它（用户拍板：允许隐藏参考路，自动改指剩余某一路）。
     * 参考路是整个同步体系的锚点（偏移、漂移纠正都相对它算），悬空会让逻辑轴失去基准。
     *
     * 只改指向、不动 activeSourceIds——调用方负责在改状态之后调用。
     */
    private fun ensureReferenceIsActive() {
        val activeIds = activeIdentities.map { "video-$it" }
        if (activeIds.isEmpty()) return
        if (referenceSource in activeIds) {
            // 参考路仍活跃，只须确保分析目标不与它重合（resolve 内部已处理）
            analysisTargetSource = AnalysisTarget.resolve(
                referenceSource,
                analysisTargetSource,
                activeIds,
            )
            return
        }
        // 参考路已停用：改指剩余路的第一条（保持既有 SourceRole 语义由 normalize 统一）
        referenceSource = activeIds.first()
        analysisTargetSource = AnalysisTarget.resolve(referenceSource, analysisTargetSource, activeIds)
    }

    /** 循环目标指向 [identity] 的区间退回「整体」；界面与执行两侧同判据。 */
    private fun detachLoopsTargeting(identity: Int) {
        val sourceId = "video-$identity"
        if (loopRanges.none { it.target == sourceId }) return
        loopRanges = loopRanges.map { if (it.target == sourceId) it.copy(target = null) else it }
    }

    /**
     * 活跃路集合：`playableSourceIds` 再减掉隐藏与已删除的槽。
     *
     * `coordinator` 已有「不在 `activeSourceIds` 就跳过」的现成判据
     * （`PlaybackCoordinator` 的同步/seek 循环），故隐藏与删除只需把它从集合拿掉。
     */
    internal fun applyActiveSources() {
        coordinator.setActiveSources(activeSourceIds)
    }

    /**
     * 按当前 `selectedUris` + `videoMetadata` **重算可播集合** `playableSourceIds`。
     *
     * 为什么需要它：`playableSourceIds` 原先只在 `loadVideos` 里算一次，而**补路**走的是
     * `rebuildPlayersForSlots`、**撤回**只回退了标记——两处都不重算它，于是新槽（或撤回的槽）
     * 在 6 个消费点被判为「不可播」：不参与就绪判定、不参与纠偏、seek 也被跳过，
     * 表现就是「添加视频后整个播放页无法播放」「删除后撤回无法播放」。
     *
     * 与 [activeSourceIds] 的分工：本集合回答「这条路在**本设备**上能不能正确解码」
     * （杜比视界被拦的路排除），[activeSourceIds] 回答「这条路**本次会话里参不参与**」
     * （隐藏/已删除的排除）。两者不可互相替代。
     */
    internal fun refreshPlayableSources() {
        val displaySupportsDolbyVision = supportsDolbyVisionDisplay()
        playableSourceIds = selectedUris.indices.mapNotNull { index ->
            val uri = selectedUris.getOrNull(index) ?: return@mapNotNull null
            val metadata = videoMetadata[uri.toString()]
            val profile = if (metadata == null) {
                VideoPlaybackProfile(0, 0, VideoDynamicRange.UNKNOWN)
            } else {
                VideoPlaybackProfile(
                    metadata.width,
                    metadata.height,
                    metadata.dynamicRange,
                    metadata.decoderAvailable,
                )
            }
            val decision = VideoPlaybackDecisionPolicy.forDevice(
                profile.dynamicRange,
                profile.decoderAvailable,
                displaySupportsDolbyVision,
            )
            "video-$index".takeIf { decision != VideoPlaybackDecision.BLOCK_DOLBY_VISION }
        }.toSet()
        applyActiveSources()
    }

    /**
     * 当前**已停用**的槽位（隐藏 + 已删除 + 撤销窗口内当帧已移出画面的暂存删除）。
     *
     * 所有「活跃路」判据都必须先减掉它。 暂存删除（[pendingVideoDeletes]）**必须在里面**：
     * 窗口内那一路上播放已 `stop()`、画面也已移出，若这里不含它，就会出现「已经不在画面里、
     * 却仍算活跃路」的自相矛盾（就绪判定等它 READY、播完判定等它 ENDED → 卡死）。
     */
    private val inactiveSlots: Set<Int>
        get() = removedSlots.value + hiddenSlots.value + pendingVideoDeletes

    /**
     * 活跃路 id 集合：**所有播放相关判据的唯一基数**。
     *
     * 不能写成 `playableSourceIds` 减停用槽：它只在 `loadVideos` 里算过一次，补路进来的
     * 新槽**不在其中**（真机复现：添加视频后整个播放页无法播放——新路被当成「非活跃」而永不就绪）。
     * 故与 [activeIdentities] 同源，都取 `selectedUris.indices` 减停用槽；
     * 「这条路能不能播」由 [degradedSources] / `playableSourceIds` 的既有语义另管。
     *
     * 禁止在别处写 `players.take(selectedUris.size)`——它把隐藏与已删除的槽也算进
     * 「应该就绪/应该播完」的范围，而它们 `stop()` 后既不是 `READY` 也不是 `ENDED`，
     * 会让「等待所有视频准备完成」永不满足、「重播全部」永不出现、恢复定位轮询必然超时。
     * 门 `ActiveSourceSetTest` 扫源码禁止该写法。
     */
    internal val activeSourceIds: Set<String>
        get() = activeIdentities.map { "video-$it" }.toSet()

    /**
     * 活跃**身份序号**列表（升序，已剔除隐藏与已删除的槽）。
     *
     * 需要「身份 → 播放器/状态」映射时用它，而不是 `players.withIndex()`——
     * 后者把停用槽也算进去，会多出不该参与判定的路。
     */
    internal val activeIdentities: List<Int>
        get() {
            val inactive = inactiveSlots
            return selectedUris.indices.filter { it !in inactive }
        }

    /**
     * 活跃播放器列表（按身份升序，已剔除隐藏与已删除的槽）。
     *
     * 与 [activeSourceIds] 同源：都是 [inactiveSlots] 的补集，改一处即两处同时生效。
     */
    internal val activePlayers: List<ExoPlayer>
        get() {
            val inactive = inactiveSlots
            return selectedUris.indices
                .filter { it !in inactive }
                .mapNotNull { players.getOrNull(it) }
        }

    /**
     * 槽位内容变化后为新增的槽建播放器，并重建 `PlaybackCoordinator` 的映射。
     *
     * `Media3PlayerController.sourceId` 在构造期定型、coordinator 的 `playersById` 也在构造期
     * 定型，故新增或释放槽位后必须重建 coordinator（与 `replaceSingleVideo` 同一套路）。
     * 已存在的播放器实例**不重建**——它们的表面全程不搬迁。
     */

    /** 池形状变化后由 PlayerRoster 驱动整段重建；本类只实现三个宿主钩子（见 PlayerRosterHost）。 */
    private fun rebuildPlayersForSlots() {
        playerRoster.rebuildForSlots(selectedUris.size)
    }

    // ---- PlayerRosterHost：把重建所需的宿主能力注入 PlayerRoster ----

    override fun createPlayer(index: Int): ExoPlayer = createExoPlayer(index, dolbyVisionHintFor(index))

    override fun attachMedia(index: Int, player: ExoPlayer) {
        selectedUris.getOrNull(index)?.let { uri ->
            runCatching {
                player.setMediaItem(mediaItemFor(uri), logicalPositionMs.coerceAtLeast(0L))
                player.prepare()
            }.onFailure { crashReporter.record("slot:prepare-$index ${it.javaClass.simpleName}") }
        }
    }

    override fun onRosterRebuilt() {
        playerRoster.coordinator = PlaybackCoordinator(
            players.mapIndexed { index, player ->
                Media3PlayerController("video-$index", player)
            }
        ) { message ->
            RuntimeLog.log("coord: $message")
        }
        this.attachPlayerListeners()
        applyActiveSources()
        saveSession()
    }

    /** 当前激活的循环区间；null=未循环。手动进入/退出，回跳只作用于同步路。 */
    internal val activeLoopRange: LoopRange?
        get() = activeLoopIndex.takeIf { it in loopRanges.indices }?.let { loopRanges[it] }
    internal val sourceMutedSources = mutableStateMapOf<String, Boolean>()

    /** 每路独立速度覆盖（用户拍板：速度单路化）；无覆盖时跟随全局速度。 */
    internal val sourceSpeeds = mutableMapOf<String, Float>()
    private var screenBrightness by mutableFloatStateOf(1f)

    /**
     * 视频页（播放页 / 对比页）接管屏幕亮度**之前**的窗口值；非视频页为 null。
     *
     * 窗口是 Activity 级的：首页、库、播放页、对比页共用同一个 `window`。不记这一份、
     * 不在离页时写回，就等于「调一支视频的亮度，整个 App 一起变暗，且退出去也不复原」
     * （用户 2026-11-07 报障原话）。接管只发生在视频页，见 [enterBrightnessOwner]。
     */
    private var brightnessOwnerSnapshot: Float? = null

    /** 「记住亮度」的存档值（[BrightnessFollowSystem] = 没存过），进视频页时用它起步。 */
    private var rememberedBrightness = BrightnessFollowSystem

    /** window.attributes 上次写入时刻：手势拖动每帧回调，靠时间节流避免每帧 IPC。 */
    private var lastBrightnessWriteAtMs = 0L
    internal var stepMs by mutableLongStateOf(5_000L)
    internal var stepFrames by mutableStateOf(1)
    internal var stepMode by mutableStateOf(StepMode.TIME)
    internal var audioVolumePercent by mutableLongStateOf(100L)
    internal var playbackSpeed by mutableStateOf(1f)

    /** 长按快进速度（×）：前进=变速倍率，后退=回看跳幅；全局偏好持久化 */
    internal var holdSpeed by mutableFloatStateOf(DEFAULT_HOLD_SPEED)

    /** A-B 循环：起点/终点，-1 表示未设置；两者都有效且 end > start 时循环触发 */
    private var videoResizeMode by mutableIntStateOf(AspectRatioFrameLayout.RESIZE_MODE_FIT)

    /** 方向偏好（D-06：不进会话文件，仅运行期/重建期保持），供 popover 选中态显示 */
    internal var screenOrientationPref by mutableIntStateOf(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED)

    /** 方向偏好统一写入：状态 + 实际方向 + SharedPreferences（设置页三选项与工具条快切共用） */
    private fun persistHoldSpeed() {
        settingsPrefs.setHoldSpeed(holdSpeed)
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
    private fun saveGestureSettings(s: com.paneplay.playback.GestureSettings) {
        val g = com.paneplay.playback.GestureSettings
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
            writeWindowBrightness(v)
        }
    }

    /**
     * 只写窗口亮度、不动手势读数。
     *
     * 还原路径专用：还原值可能是 [BrightnessFollowSystem]（跟随系统），把它当读数写进
     * `screenBrightness` 会让亮度条显示成 0%。
     */
    private fun writeWindowBrightness(v: Float) {
        val target = if (v > 0f) v else android.view.WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        window.attributes = window.attributes.apply { this.screenBrightness = target }
    }

    /**
     * 进入视频页：记下窗口原值，并按「记住亮度」决定起步值。
     *
     * 幂等（播放页与对比页互相切换时会重复调用）：已经接管时直接返回，否则第二层会把
     * 「接管后的亮度」误当成原值记下来，退出时就还回不去了。
     */
    private fun enterBrightnessOwner() {
        if (brightnessOwnerSnapshot != null) return
        val snapshot = window.attributes.screenBrightness
        brightnessOwnerSnapshot = snapshot
        val start = com.paneplay.playback.brightnessOnEnteringVideoPage(
            remember = gestureSettings.rememberBrightness,
            stored = rememberedBrightness,
            current = snapshot,
        )
        screenBrightness = if (start > 0f) start else 1f
        if (start != snapshot) writeWindowBrightness(start)
    }

    /**
     * 离开视频页：把窗口亮度写回进入前的值，并落「记住亮度」的存档。
     *
     * **一律还原**，哪怕「记住亮度」开着：那个开关的语义是「下次进视频页沿用上次的亮度」，
     * 不是「退出去也把别的页面一起调暗」——后者正是被报的缺陷。
     */
    private fun exitBrightnessOwner() {
        val snapshot = brightnessOwnerSnapshot ?: return
        brightnessOwnerSnapshot = null
        writeWindowBrightness(com.paneplay.playback.brightnessOnLeavingVideoPage(snapshot))
        screenBrightness = if (snapshot > 0f) snapshot else 1f
        if (gestureSettings.rememberBrightness) {
            rememberedBrightness = screenBrightness
            getPreferences(MODE_PRIVATE).edit()
                .putFloat(GestureSettings.PREF_KEY_LAST_BRIGHTNESS, rememberedBrightness)
                .apply()
        }
    }

    private fun setOrientationPref(orientation: Int) {
        screenOrientationPref = orientation
        applyOrientation()
        // 「记住旋转方向」关闭时只临时生效、不落盘，重启回默认（用户 2026-11-22）。
        if (rememberOrientation) {
            getPreferences(MODE_PRIVATE).edit().putInt("screen_orientation", orientation).apply()
        }
    }

    /** 当前视频记住的方向（按 URI）；未记过或找不到当前视频时返回 UNSPECIFIED。 */
    private fun rememberedPlayerOrientation(): Int {
        val uri = playerRequest?.uri?.toString()
            ?: return android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        return getPreferences(MODE_PRIVATE)
            .getInt("screen_orientation_uri_$uri", android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED)
    }

    /** 当前会话记住的方向（按会话 id）；未记过时返回 UNSPECIFIED。 */
    private fun rememberedSessionOrientation(): Int {
        if (currentSessionId.isBlank()) return android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        return getPreferences(MODE_PRIVATE)
            .getInt(
                "screen_orientation_session_$currentSessionId",
                android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED,
            )
    }

    /**
     * 屏幕方向唯一出口：项目库在手机上恒竖屏，其余页面听设置里的偏好。
     *
     * 为什么项目库要强制竖屏：它是一列纵向列表，横屏下卡片被拉成宽条、缩略图与标题都变形，
     * 而且它是会话入口——用户从横屏播放页按返回时，如果项目库跟着横着，就得再手动转回来。
     * 只在**手机**（最小宽度 < 600dp）强制：平板上项目库横屏是正常用法。
     *
     * 工具条的方向键（[onToggleScreenOrientation]）不写偏好、直接改 `requestedOrientation`，
     * 是有意的临时直切；本函数只在**换页**与**改偏好**时调用，不会把它冲掉。
     */

    /**
     * 应用屏幕方向。
     *
     * [forDestination] 默认当前目的地；预测返回**提交**时要提前传目标页：
     * 那时 `appDestination` 还是离场页（页面正在飞出，不能提前换），但用户已经提交离场，
     * 转屏请求可以立刻发（真机日志：等 450ms 飞出动画跑完才转 = 用户报的「还是要等一下」）。
     */
    internal fun applyOrientation(forDestination: AppDestination = appDestination) {
        // 播放页**还没读到视频比例时一律不请求转向**：否则会先按「横屏」请求一次，元数据到手再改成竖屏
        // —— 用户看到的就是「先横过去再竖回来」（真机报障第 9 条）。
        if (forDestination == AppDestination.PLAYER && playerVideoIsPortrait == null) return
        val isPhone = resources.configuration.smallestScreenWidthDp < 600
        val desired = when {
            isPhone && forDestination == AppDestination.PROJECTS ->
                android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
            // 单视频播放页按**视频比例**自适应；「记住旋转方向」开启时优先用**这一支视频**记下的方向。
            forDestination == AppDestination.PLAYER -> when {
                // 2026-11-24：单视频播放不再看全局 screenOrientationPref（那是旧的全局单偏好，
                // 会压过「这一支视频」记住的方向与视频比例，导致锁竖/串台）。只在记住开关开启时用本视频记忆。
                rememberOrientation &&
                    rememberedPlayerOrientation() !=
                    android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED ->
                    rememberedPlayerOrientation()
                playerVideoIsPortrait == true ->
                    android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
                else ->
                    android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            }
            // 对比工作区按**会话**记忆方向（用户 2026-11-23：旋转按单个视频 / 会话记忆）。
            forDestination == AppDestination.COMPARE || forDestination == AppDestination.INSPECT -> when {
                // 同上：会话方向只按「本会话」记忆，不读全局偏好。
                rememberOrientation &&
                    rememberedSessionOrientation() !=
                    android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED ->
                    rememberedSessionOrientation()
                else -> android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
            else -> screenOrientationPref
        }
        if (com.paneplay.BuildConfig.DEBUG) {
            com.paneplay.diagnostics.RuntimeLog.log(
                "orient:apply dest=$forDestination isPhone=$isPhone desired=$desired pref=$screenOrientationPref " +
                    "remember=$rememberOrientation playerUriMem=${if (forDestination == AppDestination.PLAYER) rememberedPlayerOrientation() else 0} " +
                    "sessMem=${rememberedSessionOrientation()} portrait=$playerVideoIsPortrait current=$requestedOrientation",
            )
        }
        if (requestedOrientation != desired) requestedOrientation = desired
    }

    /**
     * 沉浸式全屏：隐藏 / 恢复系统栏。
     *
     * 全仓此前只有「重设状态栏图标明暗」（`onCreate` 里的 `isAppearanceLightStatusBars`），
     * **没有一处真正隐藏系统栏** —— 对比页那个「全屏播放」是铺满窗口的 Dialog，系统栏照旧在。
     */
    internal fun setSystemBarsHidden(hidden: Boolean) {
        val controller = androidx.core.view.WindowCompat.getInsetsController(window, window.decorView)
        if (hidden) {
            // 临时显示后自动收回（不改布局）：用户从边缘划入时仍能叫出系统栏，划走即恢复沉浸
            controller.systemBarsBehavior =
                androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(androidx.core.view.WindowInsetsCompat.Type.systemBars())
        }
    }

    /** 仅在单播页实际播放时隐藏系统栏。 */
    internal fun updatePlayerSystemBars() {
        if (appDestination == AppDestination.PLAYER && !isInPictureInPictureMode) {
            setSystemBarsHidden(!playerControlsVisible)
        }
    }

    /**
     * 把窗口刷新率钉到设备支持的最高档（或还原）。用于绕开「视频表面帧率把整窗合成刷新匹配到 60Hz」——
     * 播放页里那条 58.8fps 视频会把 120Hz 面板拉到 60Hz，导致播放列表面板滑动发顿（日志 0427 已证）。
     * 这是一个可关闭的实验开关式策略：进入播放页置高、离开还原。需真机验证并留意功耗。
     */
    internal fun applyHighRefreshRate(enabled: Boolean) {
        runCatching {
            val lp = window.attributes
            if (enabled) {
                if (!refreshRateSaved) {
                    savedPreferredModeId = lp.preferredDisplayModeId
                    savedPreferredRefreshRate = lp.preferredRefreshRate
                    refreshRateSaved = true
                }
                val dm = if (android.os.Build.VERSION.SDK_INT >= 30) {
                    display
                } else {
                    @Suppress("DEPRECATION")
                    windowManager.defaultDisplay
                }
                val maxMode = dm?.supportedModes?.maxByOrNull { it.refreshRate }
                if (maxMode != null) {
                    lp.preferredDisplayModeId = maxMode.modeId
                    lp.preferredRefreshRate = maxMode.refreshRate
                    window.attributes = lp
                }
            } else if (refreshRateSaved) {
                // 还原进播放页前的偏好，而不是塞 0（0 不是「无偏好」的合法表达）。
                lp.preferredDisplayModeId = savedPreferredModeId
                lp.preferredRefreshRate = savedPreferredRefreshRate
                window.attributes = lp
                refreshRateSaved = false
            }
        }
    }

    /** 本设备是否支持画中画。API 26+ 才有 PiP，本项目 minSdk 29，故只看系统特性。 */
    internal val pipSupported: Boolean by lazy {
        packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_PICTURE_IN_PICTURE)
    }

    /** 进/出 PiP 的状态（播放页据此收掉控件与手势）。 */
    internal var playerInPip by mutableStateOf(false)

    /** 播放页控件当前是否可见（由 PlayerScreen 上报）：系统栏随它联动显示/沉浸。 */
    internal var playerControlsVisible by mutableStateOf(false)

    /** 进播放页起点（elapsedRealtime），用于「open→首帧」耗时日志；0 = 未计时。 */
    internal var playerOpenStartMs: Long = 0L

    /** 进播放页前的刷新率偏好，离开时原样还原（评审 2026-11-29：不用 0 当「无偏好」）。 */
    private var savedPreferredModeId = -1
    private var savedPreferredRefreshRate = -1f
    private var refreshRateSaved = false

    /** 画面在窗口里的矩形（播放页上报）。PiP 的 `setSourceRectHint` 用它，进小窗的转场才从画面处开始。 */
    internal var playerVideoBounds by mutableStateOf<android.graphics.Rect?>(null)

    /** API 31 以下没有 `setAutoEnterEnabled`，只能靠这个回调（同样是「用户按 Home」的时机）。 */
    @Deprecated("Deprecated in Java")
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.S) enterPlayerPip()
    }

    /**
     * 进出 PiP 的**唯一状态写入点**：播放页据此收掉控件与手势。
     *
     * 同时落一条读数：PiP 是系统托管的窗口，出问题时只能靠这一行区分「没进 PiP」与
     * 「进了但状态没切过来」。
     */
    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: android.content.res.Configuration,
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        RuntimeLog.log("pip:mode inPip=$isInPictureInPictureMode")
        playerInPip = isInPictureInPictureMode
        // 进 PiP 时把在途的手势预览收干净：预览弹窗是窗口级 Popup，会跟着进小窗盖住画面
        if (isInPictureInPictureMode) cancelPlayerSeek() else updatePlayerSystemBars()
    }

    internal var sourceRoles by mutableStateOf(SourceRolePolicy.defaults(0))
    internal var statusMessage by mutableStateOf<String?>(null)
    private var inspectionSession by mutableStateOf(
        InspectionSessionState(referenceSource = "video-0", analysisTargetSource = null),
    )
    internal var isFrameOperationRunning by mutableStateOf(false)
    private var overlayOpacity by mutableLongStateOf(50L)
    internal var frameInspectionPair by mutableStateOf<FramePair?>(null)
    internal var frameInspectionPositionMs by mutableLongStateOf(0L)
    private var inspectionPositionMs by mutableLongStateOf(0L)
    private var isVideoOverlayEnabled by mutableStateOf(false)
    internal var performanceOverlayEnabled by mutableStateOf(false)

    /** 视频表面手势开关（全局偏好，与解码方式/主题同库） */
    private var gestureSettings by mutableStateOf(com.paneplay.playback.GestureSettings())
    internal val performanceStates = mutableStateMapOf<String, PerformanceSessionState>()
    internal var playableSourceIds: Set<String> = emptySet()
    internal var activeOperation by mutableStateOf<OperationFeedback?>(null)
    private val markers = mutableStateListOf<ObservationMarker>()
    private var themeMode by mutableStateOf(ThemeMode.SYSTEM)
    private var toneSeed by mutableStateOf(ToneSeed.DEFAULT)

    /** 非 null = 当前生效的是自定义色（与 [toneSeed] 互斥，选中态由它俩共同决定）。 */
    private var customSeed by mutableStateOf<Int?>(null)

    /** 用户加过的自定义色板（`0xRRGGBB`，不含 alpha）。 */
    private var tonePalette by mutableStateOf<List<Int>>(emptyList())

    /** 工具栏观感档位（设置 → 外观）。缺省 `DEFAULT`（不透明外壳，零额外开销）。 */
    private var toolbarGlassMode by mutableStateOf(ToolbarGlassMode.DEFAULT)

    /** 面板玻璃（设置 → 外观）。缺省 `OFF`（不挂录制层、不画玻璃，零额外开销）。 */
    private var panelGlassMode by mutableStateOf(PanelGlassMode.OFF)

    /** 滑块条（音量条/亮度条）观感档位。缺省 `DEFAULT`（现状实色底，零额外开销）。 */
    private var sliderGlassMode by mutableStateOf(SliderGlassMode.DEFAULT)

    /** 首页底栏观感。缺省 `MD3`（标准 `NavigationBar`，不挂录制层、零额外开销）。 */
    private var bottomBarStyle by mutableStateOf(BottomBarStyle.DEFAULT)

    /** 玻璃质感总档（设置 → 外观 → 界面）。改它 = 四处一起改（见 [applyGlassLevel]）。 */
    private var glassLevel by mutableStateOf(GlassLevel.DEFAULT)

    /** 「按位置覆盖」：为真时四处可以各自不同，总档不再强制四处一致。缺省 = 迁移结果。 */
    private var glassOverrideEnabled by mutableStateOf(false)

    /**
     * 顶栏模糊开关（设置 → 外观）。关 = 顶栏不透明底，不挂采样层（零额外开销）。
     *
     * 2026-11-15 用户拍板：顶栏从「玻璃质感」总档里退出来，也不再区分毛玻璃/液态、不再单列边界档 ——
     * 顶栏贴着列表，需要的只是「看得出下面还在滚」，不需要一套可调材质。于是三档收敛成一个布尔：
     * 开 = 8dp 采样模糊 + 顶部 16dp 渐隐软边；关 = 不透明底。
     * 老存档的三个旧键（开关/档位/边界）只用于一次性迁移，见 [migrateTopBarBlur]。
     */
    private var topBarBlur by mutableStateOf(false)

    /**
     * 顶栏玻璃的四个可调参数（模糊 / 白纱 / 饱和度 / 底边渐隐）。
     *
     * 2026-11-16 起从逐档常量改成运行时状态：观感差距（与 InstallerX-Revived 的截图比）只能靠
     * 真机实时拖出来，靠改代码重装对不出来。改它 = 长按首页页头标题开面板，见 `TopBarGlassTuning`。
     * 与 [topBarBlur] 分工：[topBarBlur] 管开不开（关 = 不挂采样层、零开销），这里管开的时候长什么样。
     */
    private var topBarTuning by mutableStateOf(TopBarGlassTuning.Default)

    /** 顶栏最终档位：开 = 毛玻璃参数（8dp 模糊、无折射），关 = 默认档（不采样、不绘制）。 */
    private val topBarGlassMode: ToolbarGlassMode
        get() = if (topBarBlur) ToolbarGlassMode.FROSTED else ToolbarGlassMode.DEFAULT

    /**
     * 视频库是否已拿到读视频权限。
     *
     * **不要用 `libraryVideos.isEmpty()` 反推权限态**：`VideoLibraryQuery.query` 在「未授权」与
     * 「真的没有视频」两种情况下都返回空表，用空表反推会让「授权引导」与「空态」互相冒充。
     */
    private var libraryPermissionGranted by mutableStateOf(false)

    /**
     * 是否只拿到**部分**授权（Android 14+ 选了「选择照片和视频…」）。
     *
     * 与 [libraryPermissionGranted] 是两回事：部分授权时**能读**（列表照常显示），
     * 只是顶部多一条「改为全部可见」的出口。
     */
    private var libraryPartialAccess by mutableStateOf(false)

    /**
     * 「所有文件访问」（`MANAGE_EXTERNAL_STORAGE`）是否已授予。
     *
     * 它是**第二条取数路径的总闸**：隐藏目录里的视频、以及系统媒体库还没索引的文件，
     * 都只能靠遍历文件系统拿到（见 `VolumeScanner`）。没这条权限时列表与老版本一模一样。
     */
    private var libraryAllFilesAccess by mutableStateOf(false)

    // 更新检查（2026-12-07「检查更新做全、补上联网」）：状态供设置·关于页展示。
    private var updateStatus by mutableStateOf<UpdateStatus>(UpdateStatus.Idle)
    private var updateChannel by mutableStateOf(UpdateChannel.STABLE)
    private var autoCheckUpdates by mutableStateOf(true)

    /** 下载任务句柄：取消下载、切场景时用。 */
    private var updateDownloadJob: kotlinx.coroutines.Job? = null

    /** 本次会话内用户点过「稍后」：自动检查不再自动弹抽屉（进程退出即失效）。 */
    private var updateDeferred by mutableStateOf(false)

    /** 底部更新抽屉是否展开（发现新版本 / 下载中 / 下载完成）。 */
    private var updateSheetOpen by mutableStateOf(false)

    /** 检查更新；[auto] 为启动静默检查（发现新版本弹底部抽屉，失败静默不打扰）。 */
    private fun checkForUpdate(auto: Boolean) {
        if (updateStatus is UpdateStatus.Checking || updateStatus is UpdateStatus.Downloading) return
        // 手动检查时清掉「稍后」的抑制：用户主动点，理应再次弹出。
        if (!auto) updateDeferred = false
        updateStatus = UpdateStatus.Checking
        val startedAt = android.os.SystemClock.elapsedRealtime()
        lifecycleScope.launch {
            val result = runCatching { withContext(Dispatchers.IO) { UpdateChecker.checkLatest(updateChannel) } }
            // 转圈至少显示 800ms，避免「只闪 0.x 秒就跳结果」（用户反馈）。
            val elapsed = android.os.SystemClock.elapsedRealtime() - startedAt
            if (elapsed < 800L) kotlinx.coroutines.delay(800L - elapsed)
            settingsPrefs.setLastUpdateCheckMs(System.currentTimeMillis())
            result.onSuccess { info ->
                if (info == null) {
                    updateStatus = UpdateStatus.UpToDate("")
                } else {
                    // 本项目发布是 CI 的 ci-* 版本，tag 不是语义版本，改用「发布时间 vs 本机安装时间」判新旧；
                    // 两者都拿不到时间时，退化为语义版本比较（兼容发过 vX.Y.Z 的情况）。
                    val installedMs = runCatching {
                        packageManager.getPackageInfo(packageName, 0).lastUpdateTime
                    }.getOrDefault(0L)
                    val remoteMs = UpdateChecker.publishedAtMs(info.publishedAt)
                    val newer = when {
                        remoteMs > 0L && installedMs > 0L -> remoteMs > installedMs
                        else -> UpdateChecker.compareVersions(BuildConfig.VERSION_NAME, info.versionName) < 0
                    }
                    if (newer) {
                        updateStatus = UpdateStatus.Available(info)
                        // 手动检查一律弹；自动检查除非本会话点过「稍后」，也弹。
                        updateSheetOpen = !auto || !updateDeferred
                    } else {
                        updateStatus = UpdateStatus.UpToDate(info.tagName)
                    }
                }
            }.onFailure { error ->
                android.util.Log.w("PanePlayUpdate", "检查更新失败: ${error.message}")
                // 自动检查失败静默：回到空闲（不能让转圈卡在 Checking），不弹任何东西；手动检查才置失败。
                updateStatus = if (auto) UpdateStatus.Idle else UpdateStatus.Failed(error.message ?: "网络错误")
            }
        }
    }

    /** 冷启动静默检查（不限频：每次启动都查一次，用户 2026-12-07 要求取消 24h 限制）。 */
    private fun maybeAutoCheckUpdate() {
        if (!autoCheckUpdates) return
        checkForUpdate(auto = true)
    }

    /** 开始下载（抽屉里点「立即更新」）。下载中可取消；取消回到「发现新版本」。 */
    private fun startUpdateDownload(info: UpdateInfo) {
        val url = info.apkUrl
        if (url == null) {
            openExternalUrl(info.htmlUrl)
            return
        }
        updateDownloadJob?.cancel()
        updateSheetOpen = true
        updateStatus = UpdateStatus.Downloading(0L, info.apkSize)
        updateDownloadJob = lifecycleScope.launch {
            try {
                val file = UpdateInstaller.downloadToCache(this@MainActivity, url) { done, total ->
                    updateStatus = UpdateStatus.Downloading(done, if (total > 0L) total else info.apkSize)
                }
                if (file == null) {
                    // 下载失败不属于「检查失败」，别复用失败副标题：回「发现新版本」，轻提示后可重试。
                    updateStatus = UpdateStatus.Available(info)
                    toastDownloadFailed()
                } else {
                    updateStatus = UpdateStatus.Ready(info, file, file.length().takeIf { it > 0L } ?: info.apkSize)
                    // 下载完成即自动调起系统安装器（用户 2026-12-09 要求）；失败只提示，
                    // 保留 Ready 态让用户点「立即安装」重试。
                    launchInstaller(file)
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                updateStatus = UpdateStatus.Available(info)
                throw e
            } catch (e: Exception) {
                android.util.Log.w("PanePlayUpdate", "下载更新失败: ${e.message}")
                updateStatus = UpdateStatus.Available(info)
                toastDownloadFailed()
            } finally {
                updateDownloadJob = null
            }
        }
    }

    /** 取消下载（抽屉里点「取消下载」）：回「发现新版本」态，抽屉保留。 */
    private fun cancelUpdateDownload() {
        updateDownloadJob?.cancel()
    }

    /** 抽屉里点「完成」：拉起系统安装器，收起抽屉。 */
    private fun installUpdateNow(file: java.io.File) {
        updateSheetOpen = false
        updateStatus = UpdateStatus.Idle
        launchInstaller(file)
    }

    /** 拉起系统安装器（不改变抽屉与状态）。下载完成时自动调用；失败只提示。 */
    private fun launchInstaller(file: java.io.File) {
        runCatching { UpdateInstaller.install(this, file) }.onFailure { error ->
            android.widget.Toast.makeText(
                this@MainActivity,
                "无法拉起安装器：${error.message}",
                android.widget.Toast.LENGTH_LONG,
            ).show()
        }
    }

    /** 抽屉里点「稍后」：本次会话内不再自动弹（状态仍为发现新版本，行可再打开）。 */
    private fun deferUpdate() {
        updateDeferred = true
        updateSheetOpen = false
    }

    private fun toastDownloadFailed() {
        android.widget.Toast.makeText(this, "下载失败，请检查网络", android.widget.Toast.LENGTH_LONG).show()
    }

    private fun openExternalUrl(url: String) {
        if (url.isBlank()) return
        runCatching {
            startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url)))
        }
    }

    /**
     * 后台播放通知权限（Android 13+）。
     *
     * 与媒体权限分开：那条决定「能不能列出视频」，这条只决定「后台播放时通知栏里有没有它」。
     * 起播不再自动申请（用户已否掉「播放时弹权限」），入口在设置页播放组。
     */
    private var notificationsGranted by mutableStateOf(true)

    /**
     * 库查询的代际号：文件系统扫描可能跑几秒，期间用户完全可能又点刷新／翻了「隐藏文件/目录」开关，
     * 旧结果回来必须丢掉（项目既有的异步纪律：核对请求代际再落状态）。
     */
    private var libraryQueryGeneration = 0

    /** 视频库当前查询结果。 */
    private var libraryVideos by mutableStateOf<List<LibraryVideo>>(emptyList())

    private var libraryViewMode by mutableStateOf(LibraryViewMode.DEFAULT)

    /** **文件夹**的布局（与 [libraryViewMode] 各存各的键）。 */
    private var libraryFolderViewMode by mutableStateOf(LibraryViewMode.DEFAULT)
    private var libraryContentMode by mutableStateOf(LibraryContentMode.DEFAULT)
    private var librarySort by mutableStateOf(VideoSort.DEFAULT)

    /** 行内显示项（缺省 = 与重构前观感一致，见 `LibraryDisplayField.DEFAULT`）。 */
    private var libraryDisplayFields by mutableStateOf(LibraryDisplayField.DEFAULT)

    /** 副标题排版（**临时 A/B 项**，用户真机实测后定稿并删除另一档）。 */
    private var librarySubtitleStyle by mutableStateOf(LibrarySubtitleStyle.DEFAULT)

    /** 「显示范围」白名单（空 = 不限范围）与「管理文件夹」黑名单。两个键都存目录路径集合。 */
    private var libraryScopeIncluded by mutableStateOf(emptySet<String>())
    private var libraryScopeExcluded by mutableStateOf(emptySet<String>())

    /** 「隐藏文件/目录」开关：只管 `.` 开头的目录与文件。 */
    private var libraryIndexHidden by mutableStateOf(false)

    /** 「忽略 .nomedia 目录」开关。**默认不忽略**（对齐 only_player）；与上一个开关彼此独立。 */
    private var libraryIgnoreNoMedia by mutableStateOf(false)

    /** 视频库 4 个设置的读写口（住 activity 同一份 `getPreferences(MODE_PRIVATE)`，不新建文件）。 */
    private var libraryUiPreferences: LibraryUiPreferences? = null

    /** 本次进程内是否已自动问过一次读视频权限（拒绝后不再纠缠；下次启动会再问一次）。 */
    private var libraryPermissionRequested = false

    /** 是否已经查过一次库：`onResume` 靠它避免每次切回前台都跑一次全表查询。 */
    private var libraryLoaded = false

    /**
     * 首帧「正在查」态（界面据此画骨架而不是空态，见 `LibraryUiState.loading`）。
     *
     * 只有**手上一条都没有**时才为真：缓存播种出列表之后不该再闪骨架（那是倒退）。
     */
    private var libraryLoading by mutableStateOf(false)

    /**
     * 是否正在重查（手上已有列表时的刷新）。
     *
     * 与 [libraryLoading] 分工见 `LibraryUiState.refreshing`：首帧由骨架表达，这个只管
     * 「列表在屏上、后台在查」，界面据此在顶栏出一枚转圈。
     */
    private var libraryRefreshing by mutableStateOf(false)

    /**
     * 列表内容版本号：重查**真的换了内容**才 +1（界面据此播「新增行高亮」）。
     *
     * 用「内容变没变」而不是「刷新结束没结束」：翻开关但结果没变时不该亮；
     * 探测补帧率这类局部更新也不该触发（那条路换的是列表实例、不是本版本号）。
     */
    private var libraryContentRevision by mutableIntStateOf(0)

    /**
     * 与 [libraryContentRevision] **同一拍**写入：这次重查里新出现的视频 URI。
     *
     * 分开存而不让界面自己算：界面拿不到「上一次的列表」，而两处各算一次必然漂
     * （`sameContent` 是顺序无关比较，差集不是它的子集）。空集 = 没有新增可标。
     */
    private var libraryAddedUris by mutableStateOf<Set<String>>(emptySet())

    /**
     * 视频库列表的落盘缓存（冷启动播种）。为什么用私有文件而不是 prefs、以及时序，
     * 见 `LibraryVideoCache` 的 KDoc。`onCreate` 建，之后只被读一次、被查询成功路径覆盖写。
     */
    private lateinit var libraryVideoCache: LibraryVideoCache

    /** 莫奈取色：种子改由系统壁纸给出。缺省关（`false` 时零系统资源读取）。 */
    private var dynamicColor by mutableStateOf(false)

    /** 色彩风格（强调色生成算法）。缺省 `TONAL_SPOT`（= 改造前的固定行为）。 */
    private var colorStyle by mutableStateOf(ColorStyle.DEFAULT)

    /**
     * 「主色调」总开关：缺省关（=中性白，见 PanePlayTheme）。
     *
     * 必须用**常量缺省**、真正的持久值在 onCreate 里回填（与 toneSeed/colorStyle 等同一惯例）。
     * 不要在属性初始化器里读 `settingsPrefs`/`getPreferences`：属性初始化器在 Activity 构造期
     * （早于 `attach()`）执行，那时 baseContext 还是 null，`getPreferences` 会 NPE → 启动即闪退。
     */
    private var mainTone by mutableStateOf(false)

    /** 色彩空间（规范版本）。缺省 `SPEC_2021`（= 改造前的固定行为）。 */
    private var colorSpecVersion by mutableStateOf(ColorSpecVersion.DEFAULT)
    internal var decoderMode by mutableStateOf(DecoderMode.HARDWARE)

    /** 菜单展开动效档位（设置 → 外观 → 菜单动效）；默认值见 `MenuMotion.DEFAULT`。 */
    internal var menuMotion by mutableStateOf(com.paneplay.ui.MenuMotion.DEFAULT)
    internal var displayMode by mutableStateOf(ComparisonDisplayMode.SPLIT)
    internal var appDestination by mutableStateOf(AppDestination.PROJECTS)

    /** 单视频播放页的入参（null = 不在播放页）。 */
    internal var playerRequest by mutableStateOf<PlayerRequest?>(null)

    /**
     * 播放页的播放队列（**进入播放页那一刻冻结**）。
     *
     * 「上一支 / 下一支」按这条序列前后翻。冻结而不是每次实时读最近播放：最近播放会随播放记录
     * 重排（`recordRecentVideos` 走的是全量重放），实时读的话在播放页里翻一支，序列就在脚下
     * 挪一格，两枚键的可用性跟着跳。播放页内部换片沿用同一份队列。
     */
    internal var playerQueue by mutableStateOf<List<PlayerRequest>>(emptyList())

    /**
     * 最近播放的**播放请求快照**（首页组合期写入；`openSingleVideo` 据此冻结队列）。
     *
     * 与 [playerQueue] 的区别：这份随最近播放实时更新，队列只在进入播放页那一刻从它拷一份。
     */
    internal var recentPlayerRequests by mutableStateOf<List<PlayerRequest>>(emptyList())

    /**
     * 当前 [playerQueue] 是从哪个入口的列表来的（"library:目录" / "favorites" / "recent"）。
     *
     * 同一个来源再次进入播放页时**沿用**缓存队列 —— 否则用户删掉的行、拖过的顺序一退出就复原。
     * 队列本身仍不写盘：进程结束即清空。
     */
    internal var playerQueueOriginKey by mutableStateOf<String?>(null)

    /** 播放页元数据：同时决定「进竖屏还是横屏」与「用 SurfaceView 还是 TextureView」。 */
    internal var playerMetadata by mutableStateOf<VideoMetadata?>(null)

    /** 竖屏视频（高 > 宽）。null = 还没读到元数据（此时不请求转向，避免先横再竖转两次）。 */
    internal var playerVideoIsPortrait by mutableStateOf<Boolean?>(null)

    /**
     * 播放页的播放器**遥控器**（用户需求 R19 起播放器本体住在 [PlaybackService]）。
     *
     * 界面侧不再自己建播放器：后台播放要求播放器在 Activity 之外活着，于是它归前台服务所有，
     * 这里持有的是 `MediaController`（实现 `Player`，界面代码几乎不用改）。
     */
    internal var playerInstance by mutableStateOf<androidx.media3.session.MediaController?>(null)

    /**
     * 主线程消息队列：播放页退出时用它推一帧再释放播放器。
     *
     * 为什么不用 `withFrameNanos`：那是 Compose 的帧时钟原语，要求协程上下文带 `MonotonicFrameClock`，
     * 而 `lifecycleScope` 没有 —— 会抛 IllegalStateException（真机报障「返回直接退出 app」的真因）。
     * 这里只需要「等组合跑完这一帧的拆解」，与帧时钟无关。
     */
    internal val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())

    /** 周期回写播放进度的任务（见 `startPlayerProgressSaver`）。 */
    internal var playerProgressJob: kotlinx.coroutines.Job? = null

    /** 会话内进度采样的任务（只喂内存表，见 `sampleLivePlaybackProgress`）。 */
    /** 采样拍数：只为诊断日志节流（`prog:sample` 每 10 拍打一行，别把环形缓冲冲爆）。 */
    internal var playerProgressSampleTicks = 0

    internal var playerProgressSampleJob: kotlinx.coroutines.Job? = null

    /**
     * 会话内播放进度（uri → 位置，只增不减）。
     *
     * 只用于**显示**：播放列表的「已看 x%」取 `max(落盘快照, 这里)`。播完自动换下一支时
     * 上一支的最终位置从来没落过盘，只有这张表能当场反映出来（用户报的「看完变未看」）。
     * 退出播放页不清空 —— 同一会话里再打开队列还能看到；进程结束自然消失。
     */
    internal val livePlaybackProgressByUri = mutableStateMapOf<String, Long>()

    /** 落盘进度快照（按 uri）：「接着上次看」的起点，来自首页那份最近播放。 */
    internal var recentProgressByUri by mutableStateOf<Map<String, Long>>(emptyMap())

    /**
     * 续播开关：外部 app 递来的单支队列不续播。
     *
     * 判据只在 `openSingleVideo` 落一次，不散在各个 seek 点上 —— 否则换片路径一多必漏一条。
     */
    internal var playerResumeEnabled by mutableStateOf(true)

    /** 续播提示（顶部文字胶囊）：显示一次后由界面清空。 */
    internal var playerResumeNotice by mutableStateOf<String?>(null)

    /** 连接中的控制器（连接是异步的：退出时若还没连上，要把它按掉，否则会漏一个连着的会话）。 */
    internal var playerControllerFuture:
        com.google.common.util.concurrent.ListenableFuture<androidx.media3.session.MediaController>? = null

    /**
     * 设置整屏页是否打开。
     *
     * 由 MainActivity 顶层持有：它是**两个入口（项目库 / 对比页）共用的唯一开关**；
     * 设置页本身渲染在两层页面之上的顶层覆盖层里（不是 Dialog，也不进 AppDestination）——
     * 底层页面常驻组合、`PlayerView` 表面不搬迁（仓库硬约束： 不上 NavHost）。
     */
    // 设置页改成内容目的地后，这两个进度仍被**页面级**的预测返回逻辑读写
    // （关页补间/代际号那套把设置也当作一个可退出的页面），所以不能删。
    private var settingsOpen by mutableStateOf(false)

    /**
     * 设置**二级页**的预测返回宿主状态：由这里创建、传给 `SettingsScreen` 与 `HomeScreen` 两处。
     *
     * 为什么提升到宿主：`HomeScreen` 的底栏要跟二级页**同进度**淡出，而底栏画在它的根层；
     * 状态留在 `SettingsScreen` 内部时，底栏只能用布尔量猜时机（页面还没退完、底栏先弹回来）。
     */
    private val settingsSubPageHost =
        com.paneplay.navigation.PredictivePageBackHostState()

    /**
     * 设置**二级页**是否开着（某一组已展开）。与 [settingsSubPageHost] 同源，由 `SettingsScreen` 上报。
     *
     * 只给底栏做**命中门**：画的那部分读页面进度，不读它；但 `graphicsLayer` 的 alpha
     * 只管画不管命中，进度归零后节点必须真的离开组合，否则底栏那一条会变成
     * 「看不见却能点」的死区。布尔量要跨重组，所以落在宿主。
     */
    private var settingsSubPageOpen by mutableStateOf(false)

    /**
     * 设置页预测返回的两个进度量（与页面级 `predictiveProgress`/`predictiveFling` 同源，
     * 但**不复用**：两者可以同时处于非零（设置页开着时底下的页面也在动画），共用会让
     * 「设置飞出去了、底下的播放器也跟着变形」）。
     */

    /** 进设置页前是否在播放（关页后按这个恢复；见 openSettings/closeSettings）。 */
    private var settingsResumePlayback = false
    private var controlDrawerOpen by mutableStateOf(false)
    private var sessionRevision by mutableStateOf(0)
    private var positionJob: Job? = null
    private var mediaLoadJob: Job? = null
    internal var restorePositionJob: Job? = null
    private var isRestoringSession = false

    /** 设置→回到上次播放状态开关 */
    internal var resumeLastState by mutableStateOf(false)

    /** 设置→记住旋转方向开关（用户 2026-11-22；2026-12-01 起默认关）：关则改方向不落盘、重启按默认 */
    private var rememberOrientation by mutableStateOf(false)

    /** 设置→返回预测开关（默认关闭） */
    private var predictiveBackEnabled by mutableStateOf(false)

    /** 单视频播放页的滤镜参数（宿主持有；效果链由 `PlaybackService` 挂到真播放器上）。 */
    /**
     * 滤镜参数。`internal` 而非 private：拆出去的 `MainActivityPlayer.kt` 里连上控制器后要把
     * 当前值同步给服务（同文件内的扩展函数访问不到 private 成员）。
     */
    internal var videoFilterSettings by mutableStateOf(VideoFilterSettings.DEFAULT)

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
     * 不能让 `CompareScreen` 在组合期读 [entryProgress]（浮点）：那等于动画每帧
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
     * 本函数必须**同时**做两件事：① 立刻把进度置到起点（1 = 页面在整屏外）；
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
     * 取值与曲线复用 [com.paneplay.navigation.PredictiveBackMotion]（与设置页进场、
     * 子页点击进入同一条曲线），不另造。
     */
    private fun beginEntryAnimation() {
        // 顺序不能反：cancel 会触发旧动画的 onAnimationEnd（把进度归 0、卸图层），
        // 所以必须**先 cancel 再置起点**；反过来写会被那一下归零抹掉起点，
        // 表现就变成「没有进入动画」（或从半路开始滑）。
        entryAnim?.cancel()
        entryProgress.floatValue = 1f
        entryActive = true
        // 归入 flip: 族（与 fling/settle/commit/reset 同前缀）：用户报「进入播放页动画卡顿」，
        // 下次日志里这两行的时间戳就是动画区间，直接与 `frame ... | workspace` 的
        // 慢帧数/最慢帧对齐，不必再靠「哪个窗口慢」反推。
        // 首行必须**同时**出现在同一份日志里（见上面注释：只有 start 没有 end = 回归）。
        RuntimeLog.log(
            "flip: enter start dur=${com.paneplay.navigation.PredictiveBackMotion.ENTER_DURATION_MS}ms",
        )
        entryAnim = android.animation.ValueAnimator.ofFloat(1f, 0f).apply {
            duration = com.paneplay.navigation.PredictiveBackMotion.ENTER_DURATION_MS
            interpolator = com.paneplay.navigation.PredictiveBackMotion.enterInterpolator()
            addUpdateListener { entryProgress.floatValue = it.animatedValue as Float }
            // Android 在 cancel 之后**仍会**调 onAnimationEnd，所以「被打断的动画」也会走到下头。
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
     * 主题揭示动画的在飞请求（null = 无）。
     *
     * 由设置页的「深浅色模式」胶囊点击时填入**该胶囊在设置页坐标系里的中心**，
     * 交给 `ThemeRevealHost` 扩散。动画结束由宿主回调清空。
     * 不要在别处（如工具条）复用同一个状态：揭示圆心的坐标系是**宿主自身**的，
     * 不同宿主的坐标不能互相套用。
     */
    private var themeReveal by mutableStateOf<com.paneplay.ui.theme.ThemeRevealRequest?>(null)

    /**
     * 打开设置页的进场动画：从右缘整屏滑入。
     *
     * 取值与曲线直接复用 [com.paneplay.navigation.PredictiveBackMotion]：
     * 「点进子页」那套（`slideInHorizontally(initialOffsetX = { it })` + 420ms 减速）
     * 是本项目已定的动画语言，设置页作为同级整屏页不该另起一条曲线。
     * 原先只靠 `AnimatedVisibility` 的默认淡入，在 4 路视频之上读起来像「突然盖上来」。
     *
     * 与 `openSettings()` 里那处「作废在跑的关页补间」是两件事：关页补间写的是
     */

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
     * 页面级返回的**打断交接口**（新手势按下时调用）：把「离场进度」折算成「已完成的行程比例」。
     *
     * 打断语义取自 AOSP PredictiveBack：手指落到哪、页面就从哪继续——
     * 被打断的页面**不回到 identity**，所以不会出现「上一发被取消后停在半路」的残留。
     *
     * 为什么必须折算而不能原样留着：`progress` 是**手势位移比例**（0→1 对应手指从右缘滑到左缘），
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
                com.paneplay.feature.compare.WorkspaceSurfaceRegistry.reclaimToWorkspace()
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
    internal var autoReplay by mutableStateOf(false)

    /**
     * 工具栏功能项的显示与顺序（「编辑工具栏」弹窗改的就是它）。
     * 随会话存档：用户排好的工具栏不应该每次开 App 都回到默认。
     */
    private var toolbarConfig by mutableStateOf(ToolbarConfig.DEFAULT)

    /** 编辑器弹窗开合。 */
    private var toolbarEditorOpen by mutableStateOf(false)

    /**
     * 「显示范围」/「管理文件夹」弹窗（null = 没开）。
     *
     * 34 之后这两个入口从库页 ⋮ 搬进设置页，**弹窗本体仍由 MainActivity 托管** ——
     * 与「编辑工具栏」同一先例：面板要用视频库的全量目录树，而 `ui/theme` 不该反向依赖 `feature/home`。
     */
    private var folderScopeSheet by mutableStateOf<FolderScopeKind?>(null)
    internal val lastAutoReplayAtMs = mutableMapOf<String, Long>()

    /** 「回到上次播放状态」应用后暂存位置：恢复定位完成前 saveSession 不覆写磁盘位置 */
    internal var resumeStoredPositions: List<Long>? = null
    internal var resumeStoredDetached: List<String>? = null

    private fun persistResumeLastState(value: Boolean) {
        resumeLastState = value
        settingsPrefs.setResumeLastState(value)
    }

    private fun persistPredictiveBack(value: Boolean) {
        predictiveBackEnabled = value
        setPredictiveProgress(0f)
        settingsPrefs.setPredictiveBack(value)
    }

    /** 选固定色调：同时清掉自定义色（两者互斥，不能即选固定色又让自定义色生效）。 */
    private fun persistToneSeed(seed: ToneSeed) {
        toneSeed = seed
        customSeed = null
        // 盘上的互斥由 SettingsPreferences.setToneSeed 一并 remove(K_TONE_CUSTOM) 完成。
        settingsPrefs.setToneSeed(seed)
    }

    private fun persistCustomSeed(argb: Int?) {
        customSeed = argb
        settingsPrefs.setCustomSeed(argb)
    }

    private fun persistTonePalette(colors: List<Int>) {
        tonePalette = colors
        settingsPrefs.setTonePalette(colors)
    }

    /** 工具栏观感档位：状态 + 持久化（与色调三键同一处 `getPreferences(MODE_PRIVATE)`，按枚举 name 存）。 */
    private fun persistToolbarGlassMode(mode: ToolbarGlassMode) {
        toolbarGlassMode = mode
        getPreferences(MODE_PRIVATE).edit().putString(TOOLBAR_GLASS_MODE_KEY, mode.name).apply()
    }

    /** 面板玻璃：状态 + 持久化（同一处 `getPreferences(MODE_PRIVATE)`，按枚举 name 存）。 */
    private fun persistPanelGlassMode(value: PanelGlassMode) {
        panelGlassMode = value
        getPreferences(MODE_PRIVATE).edit().putString(PANEL_GLASS_KEY, value.name).apply()
    }

    /** 滑块条观感：状态 + 持久化（与上面两档同一处 `getPreferences(MODE_PRIVATE)`，按枚举 name 存）。 */
    private fun persistSliderGlassMode(mode: SliderGlassMode) {
        sliderGlassMode = mode
        getPreferences(MODE_PRIVATE).edit().putString(SLIDER_GLASS_KEY, mode.name).apply()
    }

    /** 首页底栏观感：状态 + 持久化（与上面三档同一处 prefs，按枚举 name 存）。 */
    private fun persistBottomBarStyle(style: BottomBarStyle) {
        bottomBarStyle = style
        getPreferences(MODE_PRIVATE).edit().putString(BOTTOM_BAR_STYLE_KEY, style.name).apply()
    }

    /** 顶栏模糊：状态 + 持久化（顶栏已退出「玻璃质感」总档，只剩这一个布尔）。 */
    internal fun persistTopBarBlur(enabled: Boolean) {
        topBarBlur = enabled
        getPreferences(MODE_PRIVATE).edit().putBoolean(TOP_BAR_BLUR_KEY, enabled).apply()
    }

    /** 顶栏调参落盘的去抖任务（拖动时频繁触发 persistTopBarTuning，合并成一次写，评审 P3-6）。 */
    private var topBarTuningPersistJob: Job? = null

    /**
     * 顶栏玻璃的九维参数：状态 + 持久化。
     *
     * 为什么落盘：调参要跨重启连续对（关一次 App 就回默认值，等于每次从零开始）。
     * 每个维度各自存一个键，不打包成字符串：将来只改其中一个的语义时不必写迁移。
     */
    internal fun persistTopBarTuning(tuning: TopBarGlassTuning) {
        topBarTuning = tuning
        // 拖动滑块时每一帧都会回调这里。同步写 SharedPreferences 是 IPC 级成本，逐帧写会拖慢拖动（评审 P3-6）。
        // 状态立即更新（保证实时预览），落盘去抖 250ms、松手后只写一次。
        topBarTuningPersistJob?.cancel()
        topBarTuningPersistJob = lifecycleScope.launch {
            delay(250)
            getPreferences(MODE_PRIVATE).edit()
                .putFloat(TOP_BAR_TUNING_BLUR_KEY, tuning.blurDp)
                .putFloat(TOP_BAR_TUNING_VEIL_KEY, tuning.veilAlpha)
                .putFloat(TOP_BAR_TUNING_BRIGHTNESS_KEY, tuning.brightness)
                .putFloat(TOP_BAR_TUNING_CONTRAST_KEY, tuning.contrast)
                .putFloat(TOP_BAR_TUNING_SATURATION_KEY, tuning.saturation)
                .putFloat(TOP_BAR_TUNING_LENS_BAND_KEY, tuning.lensBandDp)
                .putFloat(TOP_BAR_TUNING_LENS_AMOUNT_KEY, tuning.lensAmountDp)
                .putFloat(TOP_BAR_TUNING_RIM_KEY, tuning.rimAlpha)
                .putFloat(TOP_BAR_TUNING_INNER_SHADOW_KEY, tuning.innerShadowAlpha)
                .putFloat(TOP_BAR_TUNING_FADE_KEY, tuning.fadeFraction)
                .apply()
        }
    }

    /**
     * 玻璃质感总档：状态 + 四处一起写 + 五个键一起落盘。
     *
     * 一条约束：改总档必须把四个旧键**一起**写掉。只写 `glass_level` 会让「覆盖开着」的旧状态
     * 在下一次读档时把总档推回底栏那一级，用户会看到「改了总档，重启后没变」。
     *
     * 顶栏**不在这四处里**：它 2026-11-15 起彻底退出总档，只剩「顶栏模糊」一个布尔开关。
     */
    private fun applyGlassLevel(level: GlassLevel) {
        glassLevel = level
        toolbarGlassMode = level.toToolbarGlassMode()
        panelGlassMode = level.toPanelGlassMode()
        sliderGlassMode = level.toSliderGlassMode()
        bottomBarStyle = level.toBottomBarStyle()
        getPreferences(MODE_PRIVATE).edit()
            .putString(GLASS_LEVEL_KEY, level.name)
            .putString(TOOLBAR_GLASS_MODE_KEY, toolbarGlassMode.name)
            .putString(PANEL_GLASS_KEY, panelGlassMode.name)
            .putString(SLIDER_GLASS_KEY, sliderGlassMode.name)
            .putString(BOTTOM_BAR_STYLE_KEY, bottomBarStyle.name)
            .apply()
    }

    /** 「按位置覆盖」：只落开关本身，四处档位保持当前值。 */
    private fun persistGlassOverrideEnabled(enabled: Boolean) {
        glassOverrideEnabled = enabled
        getPreferences(MODE_PRIVATE).edit().putBoolean(GLASS_OVERRIDE_KEY, enabled).apply()
    }

    /** 视频库：列表 / 网格。 */
    private fun persistLibraryViewMode(mode: LibraryViewMode) {
        libraryViewMode = mode
        libraryUiPreferences?.setViewMode(mode)
    }

    /**
     * 滤镜参数。
     *
     * 写盘之外还要**把参数发给服务**：效果链只能挂在服务里的 ExoPlayer 上（界面拿到的是
     * `MediaController`，而 `setVideoEffects` 是 ExoPlayer 独有的 API）。播放中改参数也走这条路，
     * 所以面板是即时生效的。
     */
    private fun persistVideoFilterSettings(settings: VideoFilterSettings) {
        videoFilterSettings = settings
        settingsPrefs.setVideoFilter(settings)
        (playerInstance as? androidx.media3.session.MediaController)?.sendCustomCommand(
            PlaybackService.filterCommand(),
            PlaybackService.filterArgs(settings, playerMetadata?.dynamicRange),
        )
    }

    /** 视频库：**文件夹**的列表 / 网格（与视频那套独立）。 */
    private fun persistLibraryFolderViewMode(mode: LibraryViewMode) {
        libraryFolderViewMode = mode
        libraryUiPreferences?.setFolderViewMode(mode)
    }

    /** 行内显示项（整份替换）。 */
    private fun persistLibraryDisplayFields(fields: Set<LibraryDisplayField>) {
        libraryDisplayFields = fields
        libraryUiPreferences?.setDisplayFields(fields)
    }

    /** 副标题排版（临时 A/B 项）。 */
    private fun persistLibrarySubtitleStyle(style: LibrarySubtitleStyle) {
        librarySubtitleStyle = style
        libraryUiPreferences?.setSubtitleStyle(style)
    }

    /** 「显示范围」白名单（整份替换；空集合 = 不限范围）。 */
    private fun persistLibraryScopeIncluded(paths: Set<String>) {
        libraryScopeIncluded = paths
        libraryUiPreferences?.setScopeIncluded(paths)
    }

    /** 「管理文件夹」黑名单（整份替换）。 */
    private fun persistLibraryScopeExcluded(paths: Set<String>) {
        libraryScopeExcluded = paths
        libraryUiPreferences?.setScopeExcluded(paths)
    }

    /** 视频库：平铺 / 文件夹 / 树形目录。 */
    private fun persistLibraryContentMode(mode: LibraryContentMode) {
        libraryContentMode = mode
        libraryUiPreferences?.setContentMode(mode)
    }

    /** 视频库：排序档位。 */
    private fun persistLibrarySort(sort: VideoSort) {
        librarySort = sort
        libraryUiPreferences?.setSort(sort)
    }

    /** 「隐藏文件/目录」开关。**只改开关不查库**：查询由调用方接着做，两件事同一帧完成。 */
    private fun persistLibraryIndexHidden(value: Boolean) {
        libraryIndexHidden = value
        libraryUiPreferences?.setIndexHidden(value)
    }

    /** 「忽略 .nomedia 目录」开关。同上：只落盘，查询由调用方接着做。 */
    private fun persistLibraryIgnoreNoMedia(value: Boolean) {
        libraryIgnoreNoMedia = value
        libraryUiPreferences?.setIgnoreNoMedia(value)
    }

    /**
     * 未授权时清空列表并返回（**不弹提示**：引导在首页的空态里）。隐藏目录查询的失败回退
     * 收在 `VideoLibraryQuery` 内部，这里不接异常。
     */

    /**
     * 重新查询设备视频库。
     *
     * [showIndicator] = false 用于**后台对账**（删除成功后）：内容已经落地、行也早摘掉了，
     * 再亮一次转圈/骨架只会让"已经删完了"看起来还没完。
     */
    // 媒体库内容变更（新增 / 删除 / 改名视频）自动刷新：Only Player 有、我们此前没有
    // （用户 2026-11-18 报「Only Player 似乎有对新视频的自动更新机制」）。监听外部卷 MediaStore，
    // 收到变更后 250ms 去抖再重查，避免批量写入时反复触发。**自动刷新走 MediaStore 快路径**
    // （跳过几万次 stat 的文件系统全量扫描），否则「别的 App 增删视频」要等好几秒才反应——
    // 用户 2026-11-19 报「比 Only Player 慢很多」。文件存在性校验仍照常做（几百次 stat，快）。
    // 媒体库内容变更自动刷新的监听器（提取为 MediaStoreChangeWatcher：监视 → 去抖 → 批量回调）。
    // 自动刷新走 MediaStore 快路径（deepScan=false），文件存在性校验仍照常做。
    private var mediaWatcher: com.paneplay.media.library.MediaStoreChangeWatcher? = null

    private fun refreshLibrary(showIndicator: Boolean = true, deepScan: Boolean = true) {
        val state = VideoLibraryQuery.accessState(this)
        libraryPermissionGranted = state != VideoLibraryQuery.MediaAccess.NONE
        libraryPartialAccess = state == VideoLibraryQuery.MediaAccess.PARTIAL
        libraryAllFilesAccess = AllFilesAccess.isGranted(this)
        if (!libraryPermissionGranted) {
            libraryVideos = emptyList()
            libraryLoaded = false
            // 未授权时不画骨架：界面那一路会先出授权引导，骨架只会把引导推后一帧
            libraryLoading = false
            libraryRefreshing = false
            return
        }
        // **必须离开主线程**：接入文件系统扫描之后，一次全量遍历是「几万次 stat」级别的活儿
        // （参考实现同款做法），在点击回调里同步跑就是 ANR。扫描本身权限门控，没授权时它不跑。
        val generation = ++libraryQueryGeneration
        val indexHidden = true // 恒含隐藏项（显示层按开关即时过滤，见 VideoLibraryTab scoped，用户 2026-11-25）
        val ignoreNoMedia = libraryIgnoreNoMedia
        // 骨架只属于**首次加载**：缓存播种已经把列表画出来了、或删空后剩下的空态，再闪骨架都是倒退
        if (libraryVideos.isEmpty() && !libraryLoaded) libraryLoading = true
        // 转圈只在「列表已经在屏上」时有意义：首帧那档由骨架表达，两个指示器同时出不叫反馈
        libraryRefreshing = showIndicator && libraryVideos.isNotEmpty()
        // 转圈最短可见时长的起点（小库上查询只有几十毫秒，不补时长就看不见）
        val refreshStartedAt = SystemClock.elapsedRealtime()
        lifecycleScope.launch {
            val outcome = withContext(Dispatchers.IO) {
                // 深扫（VolumeScanner 全盘遍历，日志里可达 9s）降到后台线程优先级：它和首屏滑动抢 CPU 是「刚开始滑动卡」的主因。
                // 快查（deepScan=false）保持默认优先级，不拖慢首屏。
                if (deepScan) {
                    val oldPriority = android.os.Process.getThreadPriority(android.os.Process.myTid())
                    android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND)
                    try {
                        VideoLibraryQuery.query(this@MainActivity, ignoreNoMedia, indexHidden, includeFilesystemScan = deepScan, verifyByContentUri = deepScan)
                    } finally {
                        android.os.Process.setThreadPriority(oldPriority)
                    }
                } else {
                    VideoLibraryQuery.query(this@MainActivity, ignoreNoMedia, indexHidden, includeFilesystemScan = deepScan, verifyByContentUri = deepScan)
                }
            }
            // 代际与**两个开关**都要核对：期间可能又刷新了，或用户翻了任一开关
            if (generation != libraryQueryGeneration ||
                ignoreNoMedia != libraryIgnoreNoMedia
            ) {
                return@launch
            }
            // 查询失败 ≠ 库里没有视频：保留旧列表、跳过整表覆盖与写盘（否则一次 provider 抖动
            // 会把库清空，还把空表写进下次冷启动的播种缓存）。
            val rows = when (outcome) {
                is com.paneplay.media.library.LibraryQueryOutcome.Rows -> outcome.rows
                com.paneplay.media.library.LibraryQueryOutcome.Failed -> {
                    com.paneplay.diagnostics.RuntimeLog.log("lib:refresh query-failed keep=${libraryVideos.size}")
                    libraryLoading = false
                    libraryRefreshing = false
                    return@launch
                }
            }
            // 内容真变了才升版本号（界面据此给**新增的那几行**亮一下）：翻开关但结果一样时不该亮。
            // 判据必须是**与顺序无关**的内容比较：缓存播种的顺序来自上次查询，而
            // 「MediaStore + 文件系统扫描」合流的顺序不保证跨进程稳定 —— 用 `rows != libraryVideos`
            // 时每次冷启动都会因顺序抖动被判成「变了」，于是每次启动都亮一遍（真机 2026-10-26 报障）。
            val previous = libraryVideos
            val diff = diffLibraryRows(previous, rows)
            com.paneplay.diagnostics.RuntimeLog.log(
                "lib:refresh changed=${diff.changed} prev=${previous.size} rows=${rows.size} " +
                    "sameSet=${rows.mapTo(HashSet()) { it.id } == previous.mapTo(HashSet()) { it.id }} " +
                    "added=${diff.added.size}",
            )
            libraryVideos = rows
            libraryLoaded = true
            libraryLoading = false
            // 先落「哪几行是新的」，再升版本号：版本号是界面的触发键，它在自增时就该能读到这份集合
            // 只在**真有新增**时覆盖：没有新增的重查**不清空**待播集合。
            // 按"每次查询覆盖"下发时，一次紧接着的空重查会在列表页第一次组合之前把它抹掉，
            // 冷启动于是永远不亮（真机 2026-11-02 报障，二次修复仍未解决）。
            if (diff.added.isNotEmpty()) libraryAddedUris = diff.added
            if (diff.changed) libraryContentRevision++
            // 指示器**最短可见**：内容已经落地，这里只让转圈多留一会儿，不拖慢列表。
            // 延迟后必须复核代际 —— 期间又发起一次刷新的话，转圈归新的那次管，不能被这里关掉。
            val holdMs = refreshIndicatorRemainingMs(
                refreshStartedAt,
                SystemClock.elapsedRealtime(),
            )
            if (holdMs > 0) delay(holdMs)
            if (generation == libraryQueryGeneration) libraryRefreshing = false
            // 落盘交给 IO：几万条时这不是一帧能干完的活（它是下次冷启动的播种源）
            withContext(Dispatchers.IO) { libraryVideoCache.save(rows) }
        }
    }

    /**
     * 冷启动首次拉库：先做一次「快查」（deepScan=false，只走 MediaStore、跳过 VolumeScanner 全盘扫描）
     * 把列表先画出来，再在后台补一次完整查询（隐藏目录 + 文件系统扫描）覆盖。
     * 直接冷启动跑完整深扫约 5s（11-28 日志 lib:scan 4849ms），期间列表空着 → 观感「启动卡」。
     */
    private fun refreshLibraryInitial() {
        refreshLibrary(showIndicator = false, deepScan = false)
        lifecycleScope.launch {
            kotlinx.coroutines.delay(2500)
            refreshLibrary(showIndicator = false, deepScan = true)
        }
    }

    /**
     * 增量刷新：只重查变更的这几个视频 `_ID`，再并进当前列表（对齐 only_player 的 `syncMediaStoreItem`）。
     *
     * 与全量 [refreshLibrary] 共用同一把代际号和内容比较/新增高亮；不做骨架与转圈（自动刷新静默进行）。
     * 尚未完成首次加载时没有可靠基线，退化成一次全量快路径刷新。
     */
    private fun refreshLibraryIncremental(changedIds: Collection<Long>) {
        if (changedIds.isEmpty()) return
        if (!libraryLoaded) {
            refreshLibrary(showIndicator = false, deepScan = false)
            return
        }
        // 与全量刷新同一把代际号：让在途的全量查询作废（否则它稍后回来会用旧结果覆盖这次增量）。
        // 增量不管理转圈，若刚作废的是一次手动刷新的转圈，这里顺手关掉，免得它卡住。
        val generation = ++libraryQueryGeneration
        libraryRefreshing = false
        val indexHidden = true // 恒含隐藏项（显示层按开关即时过滤，见 VideoLibraryTab scoped，用户 2026-11-25）
        lifecycleScope.launch {
            val outcome = withContext(Dispatchers.IO) {
                VideoLibraryQuery.queryByIds(this@MainActivity, changedIds, indexHidden)
            }
            if (generation != libraryQueryGeneration || indexHidden != libraryIndexHidden) return@launch
            val rows = when (outcome) {
                is com.paneplay.media.library.LibraryQueryOutcome.Rows -> outcome.rows
                com.paneplay.media.library.LibraryQueryOutcome.Failed -> null
            }
            if (rows == null) {
                // 查询失败 ≠ 这些行被删。放弃本次增量、保留旧列表，等下一次观察者/手动刷新纠正（评审 P2-4）。
                com.paneplay.diagnostics.RuntimeLog.log("lib:refreshIncremental query-failed ids=${changedIds.size}")
                return@launch
            }
            val previous = libraryVideos
            val updated = VideoLibraryQuery.applyChangedRows(previous, changedIds.toHashSet(), rows)
            val diff = diffLibraryRows(previous, updated)
            if (!diff.changed) return@launch
            com.paneplay.diagnostics.RuntimeLog.log(
                "lib:refreshIncremental ids=${changedIds.size} found=${rows.size} " +
                    "prev=${previous.size} now=${updated.size} added=${diff.added.size}",
            )
            libraryVideos = updated
            if (diff.added.isNotEmpty()) libraryAddedUris = diff.added
            libraryContentRevision++
            withContext(Dispatchers.IO) { libraryVideoCache.save(updated) }
        }
    }

    /**
     * 系统设置里给了「所有文件访问」之后回到应用时重查。
     *
     * 这条权限**不走 `onActivityResult`**（没有回调），`onResume` 是唯一能观察到那次授权的时机；
     * 少了它用户会看到「给了权限但列表没变」—— 与「权限没生效」无法区分。
     */
    private fun syncAllFilesAccess() {
        val granted = AllFilesAccess.isGranted(this)
        if (granted == libraryAllFilesAccess) return
        libraryAllFilesAccess = granted
        // 记一行：用户从系统设置返回后到底「应用观察到了变化」还是「进程被系统杀了重来」，
        // 只看列表刷没刷是分不出来的（用户 2026-12-13 问过这个）。日志不跨重启，
        // 所以若这段没出现、而日志里出现新的 `boot:`，那就是进程被杀了。
        RuntimeLog.log("lib:allfiles granted=$granted")
        // 从「没有」变「有」必须重扫一次：扫描分支是按权限门控的，不重扫列表一行都不会多
        if (libraryPermissionGranted) refreshLibrary()
    }

    /** 读回通知权限态（onResume 调用：用户可能刚在系统设置里改过）。 */
    private fun syncNotificationPermission() {
        notificationsGranted = NotificationPermission.isGranted(this)
    }

    /** 打开系统设置的本应用通知页（拿不到就记一行日志，界面按钮仍是可用态，再次点击可重试）。 */
    internal fun openNotificationSettings() {
        val intent = NotificationPermission.settingsIntent(this)
        if (intent == null) {
            RuntimeLog.log("notif:no-settings-page")
            return
        }
        runCatching { startActivity(intent) }
            .onFailure { RuntimeLog.log("notif:settings failed ${it.message}") }
    }

    /**
     * 打开系统设置的「所有文件访问」页。
     *
     * 这条权限没有运行时弹窗（不像 `READ_MEDIA_VIDEO`），只能把用户送过去自己开；
     * 回来后的重扫见 [syncAllFilesAccess]。打不开设置页时只记日志 —— 界面上的提示条已经
     * 说明了「需要这条权限才能看隐藏目录」，不必再弹一个更含糊的吐司。
     */
    internal fun requestAllFilesAccess() {
        val intent = AllFilesAccess.settingsIntent(this)
        if (intent == null) {
            RuntimeLog.log("lib:allfiles-no-settings-page sdk=${android.os.Build.VERSION.SDK_INT}")
            return
        }
        runCatching { startActivity(intent) }
            .onFailure { RuntimeLog.log("lib:allfiles-open-fail ex=${it.javaClass.simpleName}") }
    }

    /**
     * 首次进入首页时自动问一次读视频权限。
     *
     * 判据读**系统实际权限**而不是 [libraryPermissionGranted]：后者在冷启动时还没同步过，
     * 已授权的老用户会被再问一次。`libraryPermissionRequested` 保证同一次进程只问一次
     * （`onResume` 每次回前台都调本函数，否则会变成每次切回都弹授权框）。
     */
    private fun ensureMediaPermission() {
        if (libraryPermissionRequested) return
        if (VideoLibraryQuery.hasReadPermission(this)) return
        libraryPermissionRequested = true
        requestMediaPermission.launch(VideoLibraryQuery.readPermissions())
    }

    /**
     * 用户**主动**点「授予权限」时走这条：**不走一次性守卫**。
     *
     * 守卫（`libraryPermissionRequested`）是给冷启动自动申请用的。只用它的话，用户在系统弹窗里点了
     * 「不允许」之后再点页内按钮**什么都不发生** —— 真机报障第 1 条「拒绝后无法拉起授权」。
     */
    internal fun requestMediaPermissionNow() {
        val alreadyAsked = libraryPermissionRequested
        libraryPermissionRequested = true
        val permission = VideoLibraryQuery.fullPermission(android.os.Build.VERSION.SDK_INT)
        // 已经问过一次、且系统不再让我们解释（`shouldShowRequestPermissionRationale` = false）
        // = 已被拒绝/「不再询问」：此时再 launch 会被系统**直接回绝、连弹窗都没有**
        // （Android 11+ 的行为），用户点「授予权限」就是毫无反应 —— 真机报障第 1 条。
        // 这种状态唯一的出路是应用详情页。
        val canAskAgain = shouldShowRequestPermissionRationale(permission)
        if (!alreadyAsked || canAskAgain) {
            requestMediaPermission.launch(VideoLibraryQuery.readPermissions())
            return
        }
        RuntimeLog.log("lib:permission blocked → app settings")
        runCatching {
            startActivity(
                android.content.Intent(
                    android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    android.net.Uri.fromParts("package", packageName, null),
                ),
            )
        }
    }

    /**
     * 同步权限态并在需要时补一次查询。
     *
     * 两件事：① 用户在系统设置里改过权限 → 状态与列表跟着变；② 授予了权限但还没查过库
     * （冷启动、或刚从授权框回来）→ 补一次。**态没变且已查过就直接返回**：`onResume` 每次都跑
     * 全表查询的话，几百条视频的库每次切回前台都要卡一下。
     */
    private fun syncMediaPermission() {
        val state = VideoLibraryQuery.accessState(this)
        val granted = state != VideoLibraryQuery.MediaAccess.NONE
        // 部分授权的**升级**也要跟着变（用户在系统设置里从「选择部分」改成「全部」时，
        // 只比 granted 会看不到差别，提示条会一直挂着）
        libraryPartialAccess = state == VideoLibraryQuery.MediaAccess.PARTIAL
        if (granted != libraryPermissionGranted) {
            libraryPermissionGranted = granted
            if (!granted) {
                libraryVideos = emptyList()
                libraryLoaded = false
                libraryLoading = false
                return
            }
        }
        if (libraryPermissionGranted && !libraryLoaded) refreshLibraryInitial()
    }

    /**
     * 把本次选中的视频记进「最近播放」（一次对比 = 所选每一路各记一条）。
     *
     * 为什么「开始对比」也要记：最近播放是**入口**（用户要能从这里一键回到刚看过的那几支），
     * 只记单视频播放会让「刚做完对比的那几支」在最近播放里不出现，与用户的记忆不一致。
     *
     * 位置留 -1（还没播）：这里只知道选了它，不知道看到哪儿；进度条由播放页回写。
     */

    /**
     * 从历史里移除一条（历史行尾 ⋮ 的动作）。
     *
     * 与 [recordRecentVideos] **同一范式**：写盘后 `recentRevision++`，界面在 IO 上重读 ——
     * 不要在合成期直接改那份列表。
     */
    private fun removeRecentVideo(uri: String) {
        recentVideoStore.remove(uri)
        recentRevision++
    }

    private fun recordRecentVideos(videos: List<LibraryVideo>) {
        if (videos.isEmpty()) return
        val now = System.currentTimeMillis()
        recentVideoStore.recordAll(
            videos.map { video ->
                RecentVideo(
                    uri = video.uri.toString(),
                    displayName = video.displayName,
                    lastPlayedAtMs = now,
                    durationMs = video.durationMs,
                )
            },
        )
        recentRevision++
    }

    /**
     * 收藏一组视频（幂等：已收藏过的不会重复）。
     *
     * 与 [recordRecentVideos] 同一范式：写盘后 `favoritesRevision++`，界面在 IO 上重读；
     * 也同它一样**不**在这一层做 UI 反馈（提示由首页那条 Snackbar 自己出）。
     */
    internal fun addFavoriteVideos(videos: List<LibraryVideo>) {
        if (videos.isEmpty()) return
        favoriteStore.addVideos(videos, System.currentTimeMillis())
        favoritesRevision++
    }

    /** 在 [parentId] 下新建收藏夹（null = 根级）。 */
    internal fun addFavoriteFolder(title: String, parentId: Long?): Long {
        val id = favoriteStore.addFolder(title.trim(), parentId, System.currentTimeMillis())
        favoritesRevision++
        return id
    }

    /** 移动收藏项（非法目标由 `FavoriteLibrary.move` 拒绝，这里不做第二套判据）。 */
    internal fun moveFavorites(ids: Set<Long>, parentId: Long?) {
        if (ids.isEmpty()) return
        favoriteStore.move(ids, parentId)
        favoritesRevision++
    }

    /** 删除收藏项及其全部子孙。 */
    internal fun deleteFavorites(ids: Set<Long>) {
        if (ids.isEmpty()) return
        favoriteStore.remove(ids)
        favoritesRevision++
    }

    /**
     * 失联收藏重新定位：把一条收藏的目标身份换成媒体库里现在的那份。
     *
     * 与改名迁移同源（都改 `targetKey`），但这条是按**条目 id** 精确改 —— 失联行的旧路径
     * 指向早就不存在的文件，按路径是找不到它的。
     */
    internal fun relocateFavorite(id: Long, newKey: String, newTitle: String) {
        if (favoriteStore.replaceTarget(id, newKey, newTitle)) {
            favoritesRevision++
            statusMessage = "已重新定位到「$newTitle」"
        } else {
            statusMessage = "这条收藏已经不在了"
        }
    }

    /** 视频库顶栏动作的回调包。 */
    private val libraryCallbacks: LibraryCallbacks
        get() = LibraryCallbacks(
            onViewModeChange = ::persistLibraryViewMode,
            onFolderViewModeChange = ::persistLibraryFolderViewMode,
            onContentModeChange = ::persistLibraryContentMode,
            onSortChange = ::persistLibrarySort,
            onDisplayFieldsChange = ::persistLibraryDisplayFields,
            onSubtitleStyleChange = ::persistLibrarySubtitleStyle,
            onScopeIncludedChange = ::persistLibraryScopeIncluded,
            onScopeExcludedChange = ::persistLibraryScopeExcluded,
            onIndexHiddenChange = { value -> persistLibraryIndexHidden(value) },
            onIgnoreNoMediaChange = { value ->
                persistLibraryIgnoreNoMedia(value)
                refreshLibrary()
            },
            onRefresh = ::refreshLibrary,
            // 界面把那几行亮过了 → 清空待播集合，同一批只亮一次
            onNewRowsShown = {
                RuntimeLog.log("lib:shown n=${libraryAddedUris.size}")
                libraryAddedUris = emptySet()
            },
            // 保留下来的 SAF 多选入口：授权目录之外、或临时挑两个视频不进「视频」页也能直接开对比
            onImport = { pickVideos.launch(VideoSelection.acceptedMimeTypes) },
            onRequestPermission = ::requestMediaPermissionNow,
            onRequestAllFilesAccess = ::requestAllFilesAccess,
            onOpenVideo = { video, siblings ->
                openSingleVideo(
                    request = video.toPlayerRequest(),
                    // 「所见即队列」：项目库当前的排序、筛选、分组都体现在这份 siblings 上
                    origin = playerQueueOriginOf("library:${video.folderPath}", siblings),
                )
            },
        )

    /** 莫奈取色开关：单独一个布尔键（缺省 false）。 */
    private fun persistDynamicColor(enabled: Boolean) {
        dynamicColor = enabled
        settingsPrefs.setDynamicColor(enabled)
    }

    /** 色彩风格：按枚举 `name` 存（改枚举常量名会让老存档回落默认，与 ThemeMode 同一约定）。 */
    private fun persistColorStyle(style: ColorStyle) {
        colorStyle = style
        settingsPrefs.setColorStyle(style)
    }

    /** 色彩空间：按枚举 `name` 存。 */
    private fun persistColorSpecVersion(version: ColorSpecVersion) {
        colorSpecVersion = version
        settingsPrefs.setColorSpecVersion(version)
    }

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
                com.paneplay.feature.compare.WorkspaceSurfaceRegistry.reclaimToWorkspace()
            }
            predictiveSettle?.cancel()
            settleGeneration++
            val generation = settleGeneration
            predictiveCommitAnimating = true
            val registry = com.paneplay.feature.compare.WorkspaceSurfaceRegistry
            val warming = appDestination == AppDestination.INSPECT && registry.warmIds.isNotEmpty()
            var cancelled = false
            predictiveSettle = android.animation.ValueAnimator.ofFloat(0f, 1f).apply {
                duration = PredictiveBackMotion.FLING_DURATION_MS
                interpolator = PredictiveBackMotion.commitInterpolator()
                addUpdateListener {
                    // 代际号守卫：与取消段对称。没有它时「提交动画被新一轮接管」会继续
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
                        // 标记必须在**两条路径**都清：只清正常结束那条，会让标记在取消后永久为真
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
            com.paneplay.feature.compare.WorkspaceSurfaceRegistry.reacquireTransient()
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
                    // 这里**刻意不清零**（与提交段相反，别按「统一口径」改掉）：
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

    internal var mediaPreparationPending by mutableStateOf(false)
    private var lastTelemetryUpdateAtMs = 0L
    private var lastRuntimeHhMs = 0L
    private var lastMemoryAttributionMs = 0L

    /** 累计音频欠载次数（破音取证：>0 说明 AudioTrack 缺数据，与纠偏改速无关）。 */
    internal var audioUnderruns = 0

    internal var userWantsPlaying: Boolean
        get() = isPlayingState
        set(value) { isPlayingState = value }

    internal var isPlaying: Boolean
        get() = userWantsPlaying
        set(value) { userWantsPlaying = value }
    internal var playCommandIssued = false
    internal val bufferStartsAtMs = mutableMapOf<String, Long>()
    private val degradedSources = mutableSetOf<String>()

    /** 降级集合的唯一写入出口：同步告知 coordinator，避免降级路仍被纠偏拽回缓冲。 */
    internal fun setDegraded(sourceId: String, degraded: Boolean) {
        val changed = if (degraded) degradedSources.add(sourceId) else degradedSources.remove(sourceId)
        if (changed) {
            // 落日志：降级状态原先不可见，只能从 reseek 频率反推——没有读数就没有取证。
            RuntimeLog.log("degraded src=$sourceId -> $degraded all=${degradedSources.sorted()}")
            coordinator.setExcludedFromSync(degradedSources.toSet())
        }
    }

    internal fun clearDegraded() {
        if (degradedSources.isEmpty()) return
        degradedSources.clear()
        coordinator.setExcludedFromSync(emptySet())
    }

    private var seekResumePendingAtMs = 0L
    internal val readySourcesRequiredForPlay: Set<String>
        // 必须先减**停用槽**（隐藏 + 已删除）再减降级路：隐藏路已被 stop()，
        // 它的 readyStates 恒不为 true，留在集合里会让「等待所有视频准备完成」永不满足
        // （真机复现：隐藏一路后整个播放页按播放无反应）。降级路的 ifEmpty 兜底沿用原语义。
        get() = activeSourceIds.minus(degradedSources).ifEmpty { activeSourceIds }

    internal val isSeeking: Boolean
        get() = coordinator.hasPendingSeek || coordinator.isSeekResumePending || isHoldStepping()

    internal var logicalPositionMs: Long
        get() = logicalPositionState
        set(value) { logicalPositionState = value.coerceAtLeast(0L) }

    internal var analysisTargetSource: String?
        get() = inspectionSession.analysisTargetSource
        set(value) {
            inspectionSession = inspectionSession.copy(analysisTargetSource = value)
        }

    private var blinkIntervalMs: Long
        get() = inspectionSession.blinkIntervalMs
        set(value) {
            inspectionSession = inspectionSession.copy(blinkIntervalMs = value)
        }

    internal var inspectionMode: InspectionMode
        get() = inspectionSession.mode
        set(value) {
            inspectionSession = inspectionSession.copy(mode = value)
        }

    /**
     * 检查页并排对比的摆放方向（自动/上下/左右）。独立于 [inspectionSession]：
     * 它是会话级持久化字段（`ComparisonSession.pairOrientation`），不是运行时检查态。
     */
    internal var pairOrientation by mutableStateOf(PairOrientation.AUTO)

    /**
     * legacy 位置槽：原本是「辅助指标」区的折叠态，指标区随页面收窄一并删除
     * （2026-10-01）。字段与 codec 槽位必须保留——codec 按下标读写，删掉中段这一格
     * 会让其后字段整体左移、老存档被静默丢弃（见 `docs/rules-playback.md`「数据与实现纪律」）。
     */
    private var advancedMetricsExpanded: Boolean
        get() = inspectionSession.advancedMetricsExpanded
        set(value) {
            inspectionSession = inspectionSession.copy(advancedMetricsExpanded = value)
        }

    // 原 `internal var roiRect` 已删（2026-10-01）：ROI 框选入口随检查页收窄移除后它恒为 null，
    // 上游没有写入者、下游读到的也是 null。存档里的 `roi` 位置槽不受影响——那由
    // `ComparisonSessionCodec` 按索引原样读写（见 `saveSession`），与本运行时映射无关。
    private var pendingReplaceIndex = -1

    /**
     * 「更换该路视频」当前要改的槽位；非 null 时弹出视频库选择面板。
     * 选择器不再点一下就直接开系统文件管理器，而是先给一个小型视频库列表，列表顶部再给文件管理器入口。
     */
    private var replacePickerIndex by mutableStateOf<Int?>(null)

    /** 「更换视频」面板功能档位；onCreate 时从偏好同步（默认 BASIC＝前三个）。 */
    // 评审 2026-11-29：刻意固定为 ADVANCED（更换面板默认展示高级档），不再从偏好同步、不提供设置项切换。
    private var replaceSourceTierState by mutableStateOf(ReplaceSourceTier.ADVANCED)
    private val singleVideoPicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val idx = pendingReplaceIndex
        pendingReplaceIndex = -1
        if (uri != null && idx in selectedUris.indices) replaceSingleVideo(idx, uri)
    }

    /** 「视频列表」加号：待填充的槽位（点加号时算好，回调里按序填）。 */
    private var pendingAddSlots: List<Int> = emptyList()

    /**
     * 加号补路的选择器：**多选**（用户拍板），超量部分由 [applyAddedVideos] 截断并提示。
     *
     * 与 `singleVideoPicker`（单选、用于替换某一路的文件）分开：两者语义不同
     * ——替换是「换掉这一格的内容」，补路是「把空槽填上」。
     */
    private val addVideoPicker =
        registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
            applyAddedVideos(uris)
        }

    // 诊断导出反馈：显示在设置页内部，3.5s 自动清除
    var exportFeedback by mutableStateOf<String?>(null)
        internal set

    /** 崩溃报告可导出性。导出成功即清记录并置 false（旧报告不再反复跟着导出）。 */
    internal var crashReportAvailable by mutableStateOf(false)

    /**
     * 导出是否进行中（写 MediaStore 是异步的）。
     *
     * 不给这个标志时连点会插多条记录（验收门要求的导出前确认也拦不住双击）。
     */
    internal var exportInFlight by mutableStateOf(false)

    /** 会话内导出序号：同一分钟内导多次时靠它区分文件名。 */
    internal var exportSeq = 0

    /**
     * 本次崩溃报告的**目标文件名**。确认弹窗要显示具体路径（用户要求「内容改成报告路径，
     * 不写提示词」），而路径里的文件名必须与真正写出的那个一致，否则弹窗内容就是假的。
     * 导出成功后换一个新名字（下一次导出用新时间戳）。
     */
    internal var crashReportFileName by mutableStateOf(newCrashReportName())

    /** 本次崩溃报告的落盘路径（Downloads 目录 + 上面的文件名）。 */
    private fun crashReportTargetPath(): String =
        File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
            crashReportFileName,
        ).absolutePath

    internal fun newCrashReportName(): String = "crash-report-${System.currentTimeMillis()}.txt"

    /**
     * 读视频权限。用**复数**申请：Android 14+ 要把 `READ_MEDIA_VISUAL_USER_SELECTED` 一起报上去，
     * 系统弹窗才会给出「选择照片和视频…」这个选项（只申请全量那条时部分授权路径不会出现）。
     */
    private val requestMediaPermission =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
            val state = VideoLibraryQuery.accessState(this)
            crashReporter.record("media-permission:return state=$state any=${result.values.any { it }}")
            libraryPermissionGranted = state != VideoLibraryQuery.MediaAccess.NONE
            libraryPartialAccess = state == VideoLibraryQuery.MediaAccess.PARTIAL
            if (libraryPermissionGranted) refreshLibrary() else libraryVideos = emptyList()
        }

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

    // ── 真实文件的两个写操作（删除 / 改名） ──────────────────────────────
    // 待确认的目标：系统弹窗是**异步**的，回到这里时只知道"用户点了允许/取消"，
    // 不知道对象是谁 —— 所以要在发起前把它记下来，回调里再取用（取完立刻清空）。
    private var stagedDeletionAwaitingSystemDialog: StagedVideoDeletion? = null
    private var pendingRename: Pair<LibraryVideo, String>? = null

    /**
     * 删除：**先过系统确认弹窗**（用户 2026-10 拍板），不在 App 里再叠一层确认。
     *
     * API 30+ 走 `MediaStore.createDeleteRequest`（系统弹窗，用户可取消）；
     * API 29 没有这套 API，直接删 —— 删别人的文件会抛 `RecoverableSecurityException`，
     * 那就退化成"请在系统相册里删"的提示，不假装成功。
     */
    /**
     * 删除视频。应用内已经用 M3 确认框问过一次了（[com.paneplay.feature.home.DeleteVideosDialog]）。
     *
     * 分档（用户 2026-10-30 定「删除 UI 用 MD3 样式」）：
     * - 有「所有文件访问」→ **直接删**，不再弹系统确认框（否则会连着问两次，后一次还是系统脸）；
     * - 没有该权限（Android 11+）→ 回退到系统删除请求，这一次确认躲不掉；
     * - Android 10 没有那个 API → 直接删。
     */

    /**
     * 一批「已确认、还没真删」的视频。**乐观移除 + 可撤销窗口**（用户 2026-11-04 拍板「乙」）。
     *
     * 旧链路是「删文件 → 重查整个库 → 列表才换」，中间两段异步全程不反馈，真机上读成
     * 「点了删除没反应」。现在：确认后立刻把行摘掉 → 底部给一条「已删除 N 个视频 · 撤销」 →
     * 窗口（[UndoPlaceholderWindowMs]，与会话删除同一个 3.5s 口径）过后才动文件 →
     * 删成功后只做**静默对账**（不亮转圈，用户刚删完不该再看一次加载）。
     */
    private class StagedVideoDeletion(
        val entries: List<Pair<Int, LibraryVideo>>
    ) {
        var commitJob: Job? = null
    }

    private var stagedVideoDeletion: StagedVideoDeletion? = null
    private var videoDeleteNoticeToken = 0L

    /** 界面据它显示「已删除 N 个视频 · 撤销」；置空即收起提示。 */
    internal var videoDeleteNotice by mutableStateOf<VideoDeleteNotice?>(null)

    private fun requestDeleteVideos(videos: List<LibraryVideo>) {
        if (videos.isEmpty()) return
        if (libraryPartialAccess) {
            statusMessage = "当前只授权了部分视频，无法删除"
            return
        }
        // 上一批还在撤销窗口里：先让它落地，避免两批共用一个窗口（撤销只会还原一批）
        commitStagedVideoDeletion()
        val uris = videos.map { it.uri }.toSet()
        val entries = libraryVideos.withIndex()
            .filter { it.value.uri in uris }
            .map { it.index to it.value }
        if (entries.isEmpty()) return
        libraryVideos = withoutUris(libraryVideos, uris)
        if (libraryAddedUris.isNotEmpty()) {
            libraryAddedUris = libraryAddedUris - uris.map { it.toString() }.toSet()
        }
        val staged = StagedVideoDeletion(entries)
        stagedVideoDeletion = staged
        videoDeleteNoticeToken += 1
        videoDeleteNotice = VideoDeleteNotice(count = entries.size, token = videoDeleteNoticeToken)
        RuntimeLog.log(
            "lib:delete-staged n=${entries.size} token=$videoDeleteNoticeToken",
        )
        staged.commitJob = lifecycleScope.launch {
            delay(UndoPlaceholderWindowMs)
            // 期间可能被撤销或换成新的一批：只有"还是我"才提交
            if (stagedVideoDeletion === staged) commitStagedVideoDeletion()
        }
    }

    /** 撤销窗口到点（或用户又发起一批）：把这批真删掉。 */
    private fun commitStagedVideoDeletion() {
        val staged = stagedVideoDeletion ?: return
        stagedVideoDeletion = null
        staged.commitJob?.cancel()
        videoDeleteNotice = null
        RuntimeLog.log("lib:delete-commit n=${staged.entries.size}")
        performVideoDeletion(staged)
    }

    /** 用户点了「撤销」：窗口内不碰文件，把行按原位插回。 */
    internal fun undoStagedVideoDeletion() {
        val staged = stagedVideoDeletion ?: return
        stagedVideoDeletion = null
        staged.commitJob?.cancel()
        videoDeleteNotice = null
        libraryVideos = restoreVideoRows(libraryVideos, staged.entries)
        RuntimeLog.log("lib:delete-undone n=${staged.entries.size}")
    }

    /**
     * 真删这一批，按权限分档（用户 2026-10-30 定「删除 UI 用 MD3 样式」）：
     * - 有「所有文件访问」→ 直接删，不再弹系统确认框（否则会连着问两次，后一次还是系统脸）；
     * - 没有该权限（Android 11+）→ 回退到系统删除请求，这一次确认躲不掉；
     * - Android 10 没有那个 API → 直接删。
     */
    private fun performVideoDeletion(staged: StagedVideoDeletion) {
        val uris = staged.entries.map { it.second.uri }
        if (AllFilesAccess.isGranted(this) || Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            deleteVideosWithoutPrompt(staged)
        } else {
            stagedDeletionAwaitingSystemDialog = staged
            val request = MediaStore.createDeleteRequest(contentResolver, uris)
            deleteVideosLauncher.launch(IntentSenderRequest.Builder(request.intentSender).build())
        }
    }

    /**
     * 直接删（应用内已确认过）。
     *
     * 失败或被系统拦下时把行**插回原位**并给出可执行的下一步 —— 行已经在确认那一刻从列表上
     * 消失了，这里不还原就是"凭空少了一条"。
     */
    private fun deleteVideosWithoutPrompt(staged: StagedVideoDeletion) {
        val uris = staged.entries.map { it.second.uri }
        lifecycleScope.launch {
            val removed = withContext(Dispatchers.IO) {
                runCatching { VideoFileEditor.delete(contentResolver, uris) }
            }
            removed.fold(
                onSuccess = { count ->
                    if (count > 0) {
                        // 静默对账：行早就摘掉了，转圈只会让"已删完"看起来还没完
                        refreshLibrary(showIndicator = false)
                    } else {
                        libraryVideos = restoreVideoRows(libraryVideos, staged.entries)
                        statusMessage = "没有删掉任何视频，可能需要在系统相册里删除"
                    }
                },
                onFailure = { error ->
                    crashReporter.record("media:delete-failed ${error.javaClass.simpleName}")
                    libraryVideos = restoreVideoRows(libraryVideos, staged.entries)
                    statusMessage = "删除失败，请在系统相册里删除"
                },
            )
        }
    }

    private val deleteVideosLauncher =
        registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
            val staged = stagedDeletionAwaitingSystemDialog
            stagedDeletionAwaitingSystemDialog = null
            if (staged == null) return@registerForActivityResult
            if (result.resultCode == android.app.Activity.RESULT_OK) {
                // 系统已经删完了：行早就摘掉，这里只对账，不再亮转圈
                refreshLibrary(showIndicator = false)
            } else {
                // 系统框被取消：行已经乐观移除了，按原位还原，别让列表凭空少一条
                libraryVideos = restoreVideoRows(libraryVideos, staged.entries)
                RuntimeLog.log("lib:delete-cancelled n=${staged.entries.size}")
            }
        }

    /**
     * 改名：先改**真实文件名**（用户拍板不用本地别名），再迁移按路径存身份的收藏。
     *
     * 30+ 先要一次写权限（`createWriteRequest`，系统弹窗）；同一次授权在应用下次重启前都有效，
     * 所以不是每次改名都弹窗。
     */
    private fun requestRenameVideo(video: LibraryVideo, newBaseName: String) {
        if (libraryPartialAccess) {
            statusMessage = "当前只授权了部分视频，无法改名"
            return
        }
        val newDisplayName = newBaseName + VideoNameRules.extensionOf(video.displayName)
        if (newDisplayName == video.displayName) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            pendingRename = video to newDisplayName
            val request = MediaStore.createWriteRequest(contentResolver, listOf(video.uri))
            renameVideoLauncher.launch(IntentSenderRequest.Builder(request.intentSender).build())
        } else {
            performRename(video, newDisplayName)
        }
    }

    private val renameVideoLauncher =
        registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
            val pending = pendingRename
            pendingRename = null
            if (result.resultCode == android.app.Activity.RESULT_OK && pending != null) {
                performRename(pending.first, pending.second)
            }
        }

    private fun performRename(video: LibraryVideo, newDisplayName: String) {
        lifecycleScope.launch {
            val changed = withContext(Dispatchers.IO) {
                runCatching { VideoFileEditor.rename(contentResolver, video.uri, newDisplayName) }
            }
            changed.fold(
                onSuccess = { ok ->
                    if (!ok) {
                        statusMessage = "改名没有生效：这条记录已经不在了"
                        return@launch
                    }
                    // 收藏按**绝对路径**存身份，改名换的正是路径 → 不同步迁移就会变成一条点不开的收藏。
                    // 会话 / 最近播放 / 缩略图缓存存的是 URI，改名不动 URI，故不用管。
                    val oldKey = favoriteKeyOf(video)
                    val newKey = video.filePath
                        ?.let { path ->
                            val dir = path.substringBeforeLast('/', "")
                            if (dir.isEmpty()) newDisplayName else "$dir/$newDisplayName"
                        }
                        ?: oldKey
                    if (newKey != oldKey && favoriteStore.retarget(oldKey, newKey, newDisplayName)) {
                        favoritesRevision++
                    }
                    statusMessage = "已改名为「$newDisplayName」"
                    refreshLibrary()
                },
                onFailure = { error ->
                    crashReporter.record("media:rename-failed ${error.javaClass.simpleName}")
                    statusMessage = "改名没有成功：系统没有允许这次修改"
                },
            )
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        updateChannel = settingsPrefs.updateChannel()
        autoCheckUpdates = settingsPrefs.autoCheckUpdates()
        maybeAutoCheckUpdate()
        playerRoster.host = this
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
                    "logQ=${com.paneplay.diagnostics.RuntimeLog.queueDepth()} " +
                        "preview=${seekPreviewCache.approximateByteCount() shr 20}M " +
                        "thumb=${HomeScreenThumbnailCacheSize() shr 20}M players=${players.size}",
                    "a11y=${runCatching { (getSystemService(ACCESSIBILITY_SERVICE) as? android.view.accessibility.AccessibilityManager)?.isEnabled == true }.getOrDefault(false)}",
                    // 缩略图读数与运行日志开关无关（日志要手动拨、且启动清空，而缩略图崩溃就在
                    // 启动后几秒内，用户来不及开）。放这里让**任何**崩溃都自动带上这条现场。
                    "thumb=" + com.paneplay.media.VideoThumbnailReader.lastDiagnostic,
                )
            }
        }
        com.paneplay.diagnostics.RuntimeLog.init(applicationContext)
        // 面包屑：不受日志开关控制、同步落盘、启动不清空（崩溃后重启仍读得到「上次崩在哪」）
        com.paneplay.diagnostics.CrashBreadcrumb.init(applicationContext)
        // 媒体库自动更新：监听外部卷 MediaStore，新增/删除/改名视频时去抖后按 ID 增量重查
        // （用户 2026-11-18 要自动更新、2026-11-19 要更快）。监听 + 去抖细节见 MediaStoreChangeWatcher。
        runCatching {
            mediaWatcher = com.paneplay.media.library.MediaStoreChangeWatcher(
                contentResolver = contentResolver,
                onBatch = { ids, full ->
                    if (libraryPermissionGranted) {
                        when (val plan = planLibraryRefresh(full, ids)) {
                            LibraryRefreshPlan.Full -> refreshLibrary(showIndicator = false, deepScan = false)
                            is LibraryRefreshPlan.Incremental -> refreshLibraryIncremental(plan.ids)
                        }
                    }
                },
            ).also { it.start() }
        }
        com.paneplay.diagnostics.FrameJankSampler.start { currentRefreshRateHz() }
        com.paneplay.diagnostics.MainThreadSampler.start()
        sessionStore = ComparisonSessionStore(this)
        recentVideoStore = RecentVideoStore(this)
        favoriteStore = FavoriteStore(this)
        themeMode = ThemeMode.fromStoredValue(getPreferences(MODE_PRIVATE).getString("theme_mode", null))
        toneSeed = settingsPrefs.toneSeed()
        customSeed = settingsPrefs.customSeed()
        tonePalette = settingsPrefs.tonePalette()
        // 缺省 = DEFAULT（不透明外壳）；老存档的旧布尔键 `liquid_glass` 不再读取，静默回落默认档
        toolbarGlassMode = ToolbarGlassMode.fromStoredValue(
            getPreferences(MODE_PRIVATE).getString(TOOLBAR_GLASS_MODE_KEY, null),
        )
        panelGlassMode = PanelGlassMode.fromStoredValue(
            getPreferences(MODE_PRIVATE).getString(PANEL_GLASS_KEY, null),
        )
        sliderGlassMode = SliderGlassMode.fromStoredValue(
            getPreferences(MODE_PRIVATE).getString(SLIDER_GLASS_KEY, null),
        )
        // 首页底栏观感：缺省 MD3（标准 NavigationBar）；老存档没有这个键，静默回落默认档
        bottomBarStyle = BottomBarStyle.fromStoredValue(
            getPreferences(MODE_PRIVATE).getString(BOTTOM_BAR_STYLE_KEY, null),
        )
        // 玻璃质感总档：有 `glass_level` 就按它读；没有（第一次升级到这个版本）就按四处旧值迁移。
        // 四个旧键同级 → 总档 = 该级、覆盖关；不同级 → 总档 = 底栏那一级、覆盖开（一处也不丢）。
        val prefs = getPreferences(MODE_PRIVATE)
        with(
            migrateGlassLevel(
                toolbar = toolbarGlassMode,
                panel = panelGlassMode,
                slider = sliderGlassMode,
                bar = bottomBarStyle,
                storedLevel = prefs.getString(GLASS_LEVEL_KEY, null),
                storedOverride = prefs.getBoolean(GLASS_OVERRIDE_KEY, false),
            ),
        ) {
            glassLevel = level
            glassOverrideEnabled = overrideEnabled
        }
        // 顶栏模糊：缺省关。老存档只有「开关 + 档位 + 边界」三键，按合成出来的旧档位迁移
        // （毛玻璃/液态 = 开，默认档/没设过 = 关）；新键一旦写过就以它为准。
        topBarBlur = if (prefs.contains(TOP_BAR_BLUR_KEY)) {
            prefs.getBoolean(TOP_BAR_BLUR_KEY, false)
        } else {
            migrateTopBarBlur(
                enabled = prefs.getBoolean(TOP_BAR_GLASS_ENABLED_KEY, true),
                level = prefs.getString(TOP_BAR_GLASS_LEVEL_KEY, null)
                    ?.takeIf { it.isNotEmpty() }
                    ?.let { GlassLevel.fromStoredValue(it) },
                total = glassLevel,
            )
        }
        // 顶栏玻璃参数一次性迁移 v2（2026-12-10）：整窗页顶栏比背景亮 8~10/255，根因是本档
        // contrast=1.10 把接近白的背景推过 255、饱和度偏高。v1 已把 contrast 降到 1.00、saturation 降到 1.15、
        // fadeFraction 降到 0.14；v2 进一步把 saturation 降到 1.00（见 TopBarGlassTuning.Default）。
        // 旧装机存了 top_bar_tuning_* 的值会覆盖新默认，若不迁移等于白改，故在这里先把整套写回新 Default 并记版本 v2。
        // 版本号升到 2：已装过 r140（version=1）的机器也会命中，重新拿到 saturation=1.00。
        // 顺序要求：必须先迁移再读——apply() 会同步更新内存缓存，下面的 getFloat 才能读到新默认，不会被旧键盖回去。
        // 只迁这一次：之后用户自己调的值按原样保留（version 已为 2，不再覆盖）。
        if (prefs.getInt(TOP_BAR_TUNING_VERSION_KEY, 0) < 4) {
            val d = TopBarGlassTuning.Default
            prefs.edit()
                .putFloat(TOP_BAR_TUNING_BLUR_KEY, d.blurDp)
                .putFloat(TOP_BAR_TUNING_VEIL_KEY, d.veilAlpha)
                .putFloat(TOP_BAR_TUNING_BRIGHTNESS_KEY, d.brightness)
                .putFloat(TOP_BAR_TUNING_CONTRAST_KEY, d.contrast)
                .putFloat(TOP_BAR_TUNING_SATURATION_KEY, d.saturation)
                .putFloat(TOP_BAR_TUNING_LENS_BAND_KEY, d.lensBandDp)
                .putFloat(TOP_BAR_TUNING_LENS_AMOUNT_KEY, d.lensAmountDp)
                .putFloat(TOP_BAR_TUNING_RIM_KEY, d.rimAlpha)
                .putFloat(TOP_BAR_TUNING_INNER_SHADOW_KEY, d.innerShadowAlpha)
                .putFloat(TOP_BAR_TUNING_FADE_KEY, d.fadeFraction)
                .putInt(TOP_BAR_TUNING_VERSION_KEY, 4)
                .apply()
        }
        // 顶栏玻璃九维参数：缺哪个就用 Default 里那个（Default 就是定稿值）
        topBarTuning = TopBarGlassTuning(
            // 模糊默认 2026-11-18 由 5dp 调到 20dp（用户报带子下文字糊不动）。老存档若正好是
            // 旧默认 5dp 则迁到新默认，用户手工调过的其它值保留。
            blurDp = prefs.getFloat(TOP_BAR_TUNING_BLUR_KEY, TopBarGlassTuning.Default.blurDp)
                .let { if (it < 12f) TopBarGlassTuning.Default.blurDp else it },
            veilAlpha = prefs.getFloat(TOP_BAR_TUNING_VEIL_KEY, TopBarGlassTuning.Default.veilAlpha),
            brightness = prefs.getFloat(
                TOP_BAR_TUNING_BRIGHTNESS_KEY,
                TopBarGlassTuning.Default.brightness,
            ),
            contrast = prefs.getFloat(
                TOP_BAR_TUNING_CONTRAST_KEY,
                TopBarGlassTuning.Default.contrast,
            ),
            saturation = prefs.getFloat(
                TOP_BAR_TUNING_SATURATION_KEY,
                TopBarGlassTuning.Default.saturation,
            ),
            // 旧默认折射 8/20dp 已废：带子贴屏幕顶，折射只在下沿可见，看着像「上下画反」（用户 2026-11-17 报）。
            // 老存档若正好是这对旧默认值，迁到 0；用户手工调过的其它值保留。
            lensBandDp = prefs.getFloat(
                TOP_BAR_TUNING_LENS_BAND_KEY,
                TopBarGlassTuning.Default.lensBandDp,
            ).let { if (it == 8f) 0f else it },
            lensAmountDp = prefs.getFloat(
                TOP_BAR_TUNING_LENS_AMOUNT_KEY,
                TopBarGlassTuning.Default.lensAmountDp,
            ).let { if (it == 20f) 0f else it },
            rimAlpha = prefs.getFloat(TOP_BAR_TUNING_RIM_KEY, TopBarGlassTuning.Default.rimAlpha),
            innerShadowAlpha = prefs.getFloat(
                TOP_BAR_TUNING_INNER_SHADOW_KEY,
                TopBarGlassTuning.Default.innerShadowAlpha,
            ),
            fadeFraction = prefs.getFloat(
                TOP_BAR_TUNING_FADE_KEY,
                TopBarGlassTuning.Default.fadeFraction,
            ),
        )
        // 视频库 4 个设置：住 activity 同一份 prefs（键见 LibraryUiPreferences）。
        // 这里只把**设置**读回来，保证首帧顶栏档位就是存档值；列表查询交给 onResume 的
        // syncMediaPermission（那时权限态才可信，也才避免在 onCreate 里做重活）。
        LibraryUiPreferences(getPreferences(MODE_PRIVATE)).also { prefs ->
            libraryUiPreferences = prefs
            libraryViewMode = prefs.viewMode()
            libraryFolderViewMode = prefs.folderViewMode()
            libraryContentMode = prefs.contentMode()
            librarySort = prefs.sort()
            libraryDisplayFields = prefs.displayFields()
            librarySubtitleStyle = prefs.subtitleStyle()
            libraryScopeIncluded = prefs.scopeIncluded()
            libraryScopeExcluded = prefs.scopeExcluded()
            libraryIndexHidden = prefs.indexHidden()
            libraryIgnoreNoMedia = prefs.ignoreNoMedia()
        }
        libraryPermissionGranted = VideoLibraryQuery.hasReadPermission(this)
        libraryPartialAccess = VideoLibraryQuery.accessState(this) == VideoLibraryQuery.MediaAccess.PARTIAL
        // 冷启动**播种**：先把上次查到的列表喂给界面，首帧就是内容而不是空态（真机报障
        // 「进 App 先闪一下空态」的根因）。参考实现同款做法，时序见 `LibraryVideoCache` 的 KDoc。
        // 真正的新鲜度仍由 onResume 的 `syncMediaPermission` → `refreshLibrary` 负责：
        // 播种只管「第一眼不空」，不是缓存优先、不再查。
        // 日志开关**跨重启保留**：启动期问题（冷启动闪一下）只在进程起来那几百毫秒内发生，
        // 必须在这里先把上次的选择恢复回来，否则那几行永远采不到。
        com.paneplay.diagnostics.RuntimeLog.attach(applicationContext)
        libraryVideoCache = LibraryVideoCache(applicationContext)
        if (libraryPermissionGranted) {
            libraryVideos = libraryVideoCache.load()
            com.paneplay.diagnostics.RuntimeLog.log("boot:cache-seeded n=${libraryVideos.size}")
        }
        // 只有一条都没播到种时才亮骨架（首次安装，或缓存被清）
        libraryLoading = libraryPermissionGranted && libraryVideos.isEmpty()
        dynamicColor = settingsPrefs.dynamicColor()
        colorStyle = settingsPrefs.colorStyle()
        colorSpecVersion = settingsPrefs.colorSpecVersion()
        mainTone = settingsPrefs.mainToneEnabled()
        decoderMode = DecoderMode.fromStoredValue(getPreferences(MODE_PRIVATE).getString(DecoderMode.PREF_KEY, null))
        menuMotion = com.paneplay.ui.MenuMotion.fromStored(
            getPreferences(MODE_PRIVATE).getString(com.paneplay.ui.MenuMotion.PREF_KEY, null),
        )
        // 同步给菜单（菜单在组合期读这个全局值，见 MenuMotion.kt 的说明）
        com.paneplay.ui.MenuMotionState.current = menuMotion
        gestureSettings = com.paneplay.playback.GestureSettings.load(
            get = { key, def -> getPreferences(MODE_PRIVATE).getBoolean(key, def) },
            getLong = { key, def -> getPreferences(MODE_PRIVATE).getLong(key, def) },
        )
        rememberedBrightness = getPreferences(MODE_PRIVATE).getFloat(
            GestureSettings.PREF_KEY_LAST_BRIGHTNESS,
            com.paneplay.playback.BrightnessFollowSystem,
        )
        resumeLastState = settingsPrefs.resumeLastState()
        com.paneplay.settings.AutoPlayPreference.bind(settingsPrefs)
        rememberOrientation = settingsPrefs.rememberOrientation()
        predictiveBackEnabled = settingsPrefs.predictiveBack()
        videoFilterSettings = settingsPrefs.videoFilter()
        // 方向偏好（设置页三选项 + 工具条快切共用）：跟随设备/锁定竖/锁定横。
        // 仅当「记住旋转方向」开启时才沿用上次落盘的方向（用户 2026-11-22）。
        if (rememberOrientation) {
            getPreferences(MODE_PRIVATE).getInt("screen_orientation", android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED)
                .takeIf { it != android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED }
                ?.let {
                    screenOrientationPref = it
                    requestedOrientation = it
                }
        }
        holdSpeed = settingsPrefs.holdSpeed()
        crashReportAvailable = crashReporter.hasExportableReport()
        playerRoster.rebuildAll(4) { index -> createExoPlayer(index) }
        playerRoster.coordinator = PlaybackCoordinator(
            players.mapIndexed { index, player ->
                Media3PlayerController("video-$index", player)
            }
        ) { message ->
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
        appDestination = savedInstanceState?.getString(DESTINATION_KEY)
            ?.let { value -> runCatching { AppDestination.valueOf(value) }.getOrNull() }
            // 播放页**不可恢复**：它的播放器与入参都是进程内的，重建后没有播放器可绑，
            // 复原出来只会是一个空转的黑页。落回首页。
            ?.takeIf { it != AppDestination.PLAYER }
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
            // 会话切换时清掉「上一会话残留」的浮层开关与预览：这些状态挂在 Activity 上，
            // 而底层工作区是常驻组合（不上 NavHost），不清就会带着上一个会话的音量条/预览进新会话
            // （真机报障：竖屏整帧长按静音键后回主页、进另一个会话，音量条还在）。同模式的
            // sourceSeekPreviewSource / holdSourceState / panelMessage(Action) 一并清，避免同类残留。
            androidx.compose.runtime.LaunchedEffect(currentSessionId) {
                sourceVolumeOpenFor = null
                sourceSeekPreviewSource = null
                holdSourceState = null
                panelMessage = null
                panelMessageAction = null
                // 文本类残留同样按会话清理（用户 2026-10-05 明确要求）：
                // 状态提示与导出反馈都是「上一个会话的字符串」，不清会带进新会话
                statusMessage = null
                exportFeedback = null
            }
            // 状态栏/导航栏图标明暗必须跟随 **App 内主题档位**，不能只跟随系统深浅色。
            //
            // 为什么（2026-09-25 修复）：上面 `enableEdgeToEdge(SystemBarStyle.auto(...))` 的判据是
            // 「系统是否处于深色模式」，与 App 内 `themeMode` 选的档位**无关**。两者不一致时图标
            // 就看不见了：选「深色」而系统停在浅色 → 图标仍是深色，压在深色背景上几乎隐身；
            // 反向同理。`auto` 只在 onCreate 求值一次，档位随后再变它也不会重新判，所以必须在
            // Compose 里按当前档位持续校正（`SideEffect` 每次重组后都会重设，档位一变即生效）。
            //
            // 语义提醒：`isAppearanceLightStatusBars = true` 表示「背景是浅色 → 图标用深色」，
            // 与这里的 `dark` 正好相反，故取反。
            val systemDark = androidx.compose.foundation.isSystemInDarkTheme()
            val barsDark = themeMode.resolveDark(systemDark)
            val hostView = androidx.compose.ui.platform.LocalView.current
            androidx.compose.runtime.SideEffect {
                val host = hostView.context as? android.app.Activity ?: return@SideEffect
                androidx.core.view.WindowCompat.getInsetsController(host.window, hostView).apply {
                    isAppearanceLightStatusBars = !barsDark
                    isAppearanceLightNavigationBars = !barsDark
                }
            }
            PanePlayTheme(
                themeMode = themeMode,
                toneSeed = toneSeed,
                customSeed = customSeed,
                colorStyle = colorStyle,
                colorSpecVersion = colorSpecVersion,
                dynamicColor = dynamicColor,
                mainTone = mainTone,
            ) {
                // 「所有文件访问」开屏一次性引导：与媒体库入口卡片共用同一句正文。
                // 只在「已给读媒体权限、但还没给所有文件访问、且没展示过」时弹一次；
                // 点「去开启」或「以后再说」都记为已展示，不再重复打扰。
                val allFilesOnboard = androidx.compose.runtime.remember {
                    androidx.compose.runtime.mutableStateOf(false)
                }
                androidx.compose.runtime.LaunchedEffect(
                    libraryPermissionGranted,
                    libraryAllFilesAccess,
                ) {
                    if (libraryPermissionGranted &&
                        !libraryAllFilesAccess &&
                        android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R &&
                        !settingsPrefs.allFilesOnboardShown()
                    ) {
                        allFilesOnboard.value = true
                    }
                }
                if (allFilesOnboard.value) {
                    androidx.compose.material3.AlertDialog(
                        onDismissRequest = {
                            settingsPrefs.setAllFilesOnboardShown(true)
                            allFilesOnboard.value = false
                        },
                        title = { androidx.compose.material3.Text("允许所有文件访问") },
                        text = {
                            androidx.compose.material3.Text(
                                "隐藏目录和 .nomedia 目录里的视频，授权后才能扫描到。",
                            )
                        },
                        confirmButton = {
                            androidx.compose.material3.TextButton(
                                onClick = {
                                    settingsPrefs.setAllFilesOnboardShown(true)
                                    allFilesOnboard.value = false
                                    requestAllFilesAccess()
                                },
                            ) { androidx.compose.material3.Text("去开启") }
                        },
                        dismissButton = {
                            androidx.compose.material3.TextButton(
                                onClick = {
                                    settingsPrefs.setAllFilesOnboardShown(true)
                                    allFilesOnboard.value = false
                                },
                            ) { androidx.compose.material3.Text("以后再说") }
                        },
                    )
                }
                // 检查更新底部抽屉：宿主放在整棵 UI 的根部（不绑「关于页」），
                // 这样冷启动自动检查发现新版本时，无论当前在哪一页都能弹出。
                com.paneplay.ui.theme.UpdateCheckSheet(
                    open = updateSheetOpen,
                    status = updateStatus,
                    channelLabel = updateChannel.label,
                    onDismiss = {
                        if (updateStatus is UpdateStatus.Available) deferUpdate() else updateSheetOpen = false
                    },
                    onLater = { deferUpdate() },
                    onStartDownload = { info -> startUpdateDownload(info) },
                    onCancelDownload = { cancelUpdateDownload() },
                    onInstall = { file -> installUpdateNow(file) },
                    onOpenGitHub = { openExternalUrl("https://github.com/wx233Github/paneplay") },
                )
                // 刷新率投票不能只靠 onResume：同 Activity 内「回项目库→打开会话」不会触发
                // onResume，而日志开关是进应用后才打开的，于是真机日志里 display: 一行都没有
                // （实测）。换页时补一次，保证日志开关打开后的下一次进页一定能看到结果。
                androidx.compose.runtime.LaunchedEffect(appDestination) {
                    applyRequestedMaxRefreshRate()
                    logAccessibilityState()
                    // 项目库强制竖屏在这里落地：从横屏播放页返回时，这一拍把屏幕转回竖直
                    applyOrientation()
                }
                // 屏幕亮度只在**视频页**（播放页 / 对比页）接管：进页记下窗口原值、离页写回。
                // 放在目的地这一层而不是各页自己的 onDispose —— 进页/离页的路径各有好几条
                // （库/最近/收藏/换片/PiP 回退），逐条挂必然漏一条，漏了就整屏亮度泄漏到首页。
                androidx.compose.runtime.DisposableEffect(appDestination) {
                    val ownsBrightness = appDestination == AppDestination.PLAYER ||
                        appDestination == AppDestination.COMPARE
                    if (ownsBrightness) enterBrightnessOwner()
                    onDispose { if (ownsBrightness) exitBrightnessOwner() }
                }
                // 行内撤销占位条的 3.5 秒窗口计时：**每条待删项各自一条**协程，窗口走满才落地。
                //
                // 为什么放这里而不是面板/检查页里：面板在 AnimatedVisibility 内，收起即离开组合，
                // 本地计时会让「已点删除」在窗口内静默失效（用户看不到行、却也没删成）；这里是整个
                // 主题作用域内常驻的层级。撤销＝把该项从 pending 里摘掉 → 键变化 → 协程取消（不再落地）。
                // 必须 `key(identityHashCode(项))`：同参数的两条若用值做键会撞键，且不 key 的话
                // 列表增删会让「位置」把协程错配到另一条上。
                com.paneplay.ui.StagedDeletionPerItemEffect(
                    staged = loopDeletions,
                    windowMs = UndoPlaceholderWindowMs,
                    onItemElapsed = { commitLoopDelete(it) },
                )
                com.paneplay.ui.StagedDeletionPerItemEffect(
                    staged = markerDeletions,
                    windowMs = UndoPlaceholderWindowMs,
                    onItemElapsed = { commitMarkerDelete(it) },
                )
                // 「视频列表」行同范式：键直接取**身份序号**（它本身就是唯一值，不像循环/标记那样
                // 按内容相等会撞键，故不需要 identityHashCode）。
                com.paneplay.ui.StagedDeletionPerItemEffect(
                    staged = videoDeletions,
                    windowMs = UndoPlaceholderWindowMs,
                    onItemElapsed = { commitVideoDelete(it) },
                )
                // 项目库会话行同范式：键取**会话 id**（id 本身就是唯一值，不像循环/标记那样按内容
                // 相等会撞键，故不需要 identityHashCode）。窗口内 sessionStore / sessionRevision
                // 全程不动，所以行留在原位、行数不变；撤销＝从暂存里摘掉该 id → 键变化 → 协程取消。
                // 会话删除：**一批一个窗口**（键取「有无暂存」）。连续删多个时窗口从第一次开始算、
                // 到点整批落地，提示里的计数随之增长 —— 用户 2026-12-01 选的「方向二」。
                com.paneplay.ui.StagedDeletionBatchEffect(
                    staged = sessionDeletions,
                    windowMs = UndoPlaceholderWindowMs,
                    onBatchElapsed = { commitSessionDeletes() },
                )
                // 整卡清除循环预设：同一时刻至多一份快照，一条协程够用。键取「有无暂存」的布尔量
                // ——快照内容可能相等（清空 → 撤销 → 再清空），拿列表当键会漏掉重启。
                com.paneplay.ui.StagedDeletionBatchEffect(
                    staged = loopClearDeletion,
                    windowMs = UndoPlaceholderWindowMs,
                    onBatchElapsed = { commitLoopClear() },
                )
                // 区间录制离场收尾：动画跑完才清草稿。
                // **顺序是本条的全部意义**——离场期间（EXITING）草稿必须原样保留，
                // 卡片顶部那条 A→当前进度带才有值可淡出、胶囊也才有旧宽度可收回。
                // 若改成点 X 时直接清草稿，进度带会先塌成零宽再消失（视觉上是抽一下），
                // 这就是用户要求「点击确认后也需要动画离场」要挡住的形态。
                androidx.compose.runtime.LaunchedEffect(loopRecordPhase) {
                    if (loopRecordPhase == LoopRecordingPhase.EXITING) {
                        delay(LoopRecordingPolicy.EXIT_MS)
                        loopRecordPhase = LoopRecordingPhase.IDLE
                        loopDraftStartMs = -1L
                        loopDraftEndMs = -1L
                    }
                }
                // 面板反馈行自动消失；消失时撤销暂存一并作废（真删）
                androidx.compose.runtime.LaunchedEffect(panelMessage) {
                    if (panelMessage != null) {
                        delay(3_500L)
                        panelMessage = null
                        panelMessageAction = null
                        panelMessageSection = null
                        // 视频删除的释放时机已移到行内占位条的窗口走满那一刻（`commitVideoDelete`）；
                        // 这里再收一次尾只是兜底（清理幂等）。
                        finalizeDeleteVideoSlot()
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
                // 这里**只负责回项目库时的复位**，起动画是 `beginEntryAnimation()` 一个人的事。
                // 原先这里也起一份动画（`ValueAnimator` + 自己的 `addUpdateListener`），而
                // `loadVideos` 那边为了「不闪一帧」改成同拍置位之后，**两处都会起动画**：
                // 真机日志 `flip: enter start` 4 次 / `enter end` 2 次 —— 第二个动画在
                // 39.064ms 把 progress 重设回 1，页面「滑到 65% 啪一下弹回屏外」，
                // 随后两个动画逐帧互相覆盖同一个值（抖动），最后先结束的那个把图层摘掉（硬切）。
                // 观感就是用户报的「进入播放页的动画有些卡顿」——所以进入进度**只允许一个写者**。
                androidx.compose.runtime.LaunchedEffect(appDestination) {
                    // 回到**没有任何覆盖页**的首页才复位入场动画
                    if (!appDestination.isOverlayPage) {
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
                        // 录制中按返回 = 放弃本次录制（走离场动画，与点 X 的取消分支同路）。
                        // 排在 controlDrawerOpen 之后：录制中若又打开了面板，返回应先关面板，
                        // 让用户能回到三键继续录制，而不是一次按掉整个录制。
                        LoopRecordingPolicy.isSessionActive(loopRecordPhase) -> exitLoopRecording()
                        appDestination == AppDestination.INSPECT -> leaveInspectionWarmed()
                        // 播放页：退出即回首页（存进度、复位方向与系统栏都在 closeSingleVideo 里）。
                        // 必须排在 `else -> finish()` 之前 —— 漏了这枚分支按返回会**直接退出 App**。
                        appDestination == AppDestination.PLAYER -> closeSingleVideo()
                        appDestination == AppDestination.COMPARE -> {
                            // 顺序：**先落目的地 → 立刻发转向请求 → 再干别的活**。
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
                    enabled = (
                        !predictiveBackEnabled ||
                            controlDrawerOpen ||
                            LoopRecordingPolicy.isSessionActive(loopRecordPhase)
                    ) &&
                        !settingsOpen,
                    onBack = performBack,
                )
                // 播放页在「返回预测」开启时同样要能返回：工作区那条预测返回链只认
                // `isCompareWorkbench`（它跑的是翻页动效），播放页没有跟手翻页，
                // 故单开一条「抬手即关」。两条的 enabled 互斥，不会同时生效。
                PredictiveBackHandler(
                    enabled = predictiveBackEnabled && appDestination == AppDestination.PLAYER && !settingsOpen,
                ) { events ->
                    // 不画跟手进度；collect 正常走完才关。中途取消会抛 CancellationException
                    // 越过下面这行，天然不会误关。
                    events.collect { }
                    if (appDestination == AppDestination.PLAYER) closeSingleVideo()
                }
                // 项目库根层不拦截（enabled=false）：否则系统 back-to-home 动画被吃掉
                // 必须叠加 !settingsOpen：设置页是**顶层覆盖层**，不是 AppDestination。
                // 不拦的话系统返回手势会命中这个页面级预测返回 → 底下的对比页被翻走
                // （设置页还盖在上面），落地后用户看到的是「返回把播放器关了、设置还在」。
                PredictiveBackHandler(
                    // 也必须叠加 !录制会话语义：录制中按返回是「放弃本次录制」，
                    // 不能让页面级预测返回把整页翻走（三键刚滑入就被整页飞出去，观感是崩的）
                    enabled = predictiveBackEnabled &&
                        !controlDrawerOpen &&
                        !settingsOpen &&
                        !LoopRecordingPolicy.isSessionActive(loopRecordPhase) &&
                        appDestination.isCompareWorkbench,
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
                        // 手势提交：先把滑出补完再切页，避免顶层页瞬间消失的断裂感。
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
                        // 不再需要 `if (!commitInFlight)` 守卫：本发若已提交，说明 collect 段早已
                        // 结束、协程不会停在这里；能走到这条 catch 的一定是「本发被新手指打断」。
                        // 旧写法把「上一发」的提交状态留给「这一发」判断，标志一旦没被清掉就永久为真
                        // → 此后再也不滑回 → progress 卡在半路（用户报的连续快滑循环 + 返回后变暗）。
                        settlePredictiveBack(0f)
                    }
                }
                // 设置首页（分组列表）**不拦截返回**：它和别的底栏项同级，按返回应当直接回桌面
                // （系统自带的 back-to-home 动画才有机会播）。原先靠这条 BackHandler 与设置页根层的
                // PredictiveBackHandler 关页 → 用户报「设置首页回不到桌面」（真机 2026-10-28）。
                // 会话列表：首帧同步读一次（没有旧值可显示），之后每次刷新都走 IO 线程。
                // 原来写作 remember(sessionRevision) { sessionStore.loadAll() } —— 在合成期读盘：
                // saveSession() 的 sessionRevision++ 正好落在返回项目库那一帧，主线程卡 223ms
                // 且整列卡片全部重建 = 用户看到的「回项目库闪一下」（真机日志实锤）
                var homeSessions by remember { mutableStateOf(sessionStore.loadAll()) }
                androidx.compose.runtime.LaunchedEffect(sessionRevision) {
                    homeSessions = withContext(Dispatchers.IO) { sessionStore.loadAll() }
                }
                // 最近播放视频：同一范式（首帧同步读一次给旧值，之后每次 +revision 都走 IO）
                var homeRecentVideos by remember { mutableStateOf(recentVideoStore.loadAll()) }
                androidx.compose.runtime.LaunchedEffect(recentRevision) {
                    homeRecentVideos = withContext(Dispatchers.IO) { recentVideoStore.loadAll() }
                }
                // 播放页「上一支 / 下一支」的队列要在 openSingleVideo（不是组合函数）里落成，
                // 而那里不能读盘（rules-playback：主线程 loadAll 会卡住进入那一帧）——
                // 所以这里把已加载的那份最近播放推给宿主，队列只认这一个来源
                androidx.compose.runtime.LaunchedEffect(homeRecentVideos) {
                    recentPlayerRequests = homeRecentVideos.map {
                        PlayerRequest(
                            uri = Uri.parse(it.uri),
                            title = it.displayName,
                            // 时长要带：播放列表第二行的「已看/总长」读队列里的这一份，
                            // 漏带的表现是每行都只能写「已看 0:31」
                            durationMs = it.durationMs,
                        )
                    }
                    // 续播起点：只取真的看过（>0）的那些，未看过的行不参与
                    recentProgressByUri = homeRecentVideos
                        .filter { it.positionMs > 0L }
                        .associate { it.uri to it.positionMs }
                }
                // 收藏：同一范式（首帧同步读一次给旧值，之后每次 +revision 都走 IO）
                var homeFavorites by remember { mutableStateOf(favoriteStore.loadAll()) }
                androidx.compose.runtime.LaunchedEffect(favoritesRevision) {
                    homeFavorites = withContext(Dispatchers.IO) { favoriteStore.loadAll() }
                }
                // 项目库常驻底层（同一实例）：播放器→项目库翻页直接露出它——
                // 放在 if/else 分支里手势期间根本没组合，露出来的是窗口白底；
                // 「由远及近」只随手势生效，静止恒 identity；落地不换实例（不闪）
                Box(
                    Modifier.fillMaxSize().then(
                        if (predictiveFlipOn && !controlDrawerOpen && predictiveClosingDest == AppDestination.COMPARE)
                            Modifier.graphicsLayer {
                                val motion = com.paneplay.navigation.PredictiveBackMotion
                                val pv = predictiveProgress.floatValue
                                val fv = predictiveFling.floatValue
                                val fg = motion.foregroundShiftPx(pv, size.width) +
                                    fv * (
                                        motion.flingTargetPx(size.width) -
                                            motion.foregroundShiftPx(pv, size.width)
                                    )
                                translationX = motion.backgroundShiftPx(fg, size.width)
                            }
                        else Modifier
                    ),
                ) {
                    HomeScreen(
                        // 待删的会话在宿主的暂存里，从列表输入处就滤掉：行**立即**消失，
                        // 与视频删除一致（此前是行原地塌成占位矮条，行数不变）。
                        sessions = homeSessions.filterNot { it.id in pendingSessionDeletes },
                        shell = HomeShellInputs(
                            onOpenSettings = ::openSettings,
                            settingsOpen = settingsOpen,
                            onCloseSettings = ::closeSettings,
                            settingsSubPageHost = settingsSubPageHost,
                            settingsSubPageOpen = settingsSubPageOpen,
                        ),
                        glass = HomeTopBarGlass(
                            topBarGlassMode = topBarGlassMode,
                            topBarTuning = topBarTuning,
                            onTopBarTuningChange = ::persistTopBarTuning,
                        ),
                        notices = HomeNotices(
                            statusMessage = if (appDestination.isOverlayPage) null else statusMessage,
                            onDismissStatus = { statusMessage = null },
                            videoDeleteNotice = videoDeleteNotice,
                            onUndoVideoDelete = ::undoStagedVideoDeletion,
                            sessionDeleteNotice = sessionDeleteNotice,
                            onUndoSessionDeletes = ::undoSessionDeletes,
                        ),
                        sessionActions = HomeSessionActions(
                            onRequestSessionDelete = ::requestSessionDelete,
                            onRestoreRecentSession = { session ->
                                if (SessionRestorePolicy.restoreAfterUserSelection()) restoreSession(session)
                            },
                            onRenameSession = { session, name ->
                                sessionStore.rename(session.id, name)
                                sessionRevision++
                            },
                        ),
                        settingsContent = { homeSnackbarHostState ->
                            // 主题揭示动画宿主（抓帧 + 从点击处向外扩散的圆）：原先挂在覆盖层的 Surface 上，
                            // 设置改成**内容目的地**后必须挪到这里 —— 只写组件不接线 = 动画永不触发。
                            // 局部绑定是必须的：`themeReveal` 是 by-delegate 属性，在嵌套 lambda 里
                            // 既不能裸写（隐式接收者不是 MainActivity）也不能用 `this@MainActivity` 限定。
                            val revealNow = themeReveal
                            val onRevealFinished: () -> Unit = { themeReveal = null }
                            androidx.compose.foundation.layout.Box(
                                androidx.compose.ui.Modifier
                                    .fillMaxSize()
                                    .themeRevealEffect(reveal = revealNow, onFinished = onRevealFinished),
                            ) {
                                // 供设置页的深浅色胶囊上报点击位置（揭示圆心）
                                androidx.compose.runtime.CompositionLocalProvider(
                                    com.paneplay.ui.theme.LocalThemeRevealTrigger provides { origin ->
                                        themeReveal = com.paneplay.ui.theme.ThemeRevealRequest(origin)
                                    },
                                ) {
                                    SettingsScreen(
                                        SettingsScreenArgs(
                                            host = SettingsHostArgs(
                                                // 覆盖层淡出期间 composable 仍活着：返回处理器必须同步让位，
                                                // 否则它会吃掉页面级返回（只把子页置空，用户看不到任何变化）
                                                overlayVisible = settingsOpen,
                                                subPageHost = settingsSubPageHost,
                                                onSubPageOpenChange = { settingsSubPageOpen = it },
                                                // 用**首页那一个**宿主 state：设置页不再自建（否则两页提示差一个底栏）
                                                snackbarHostState = homeSnackbarHostState,
                                                // 与首页同一个判据函数：两处提示高度必须一致
                                                snackbarBottomOffset = com.paneplay.ui.glass.bottomTipOffset(),
                                                // 悬浮档底栏不占布局位：设置页滚动内容也要留出它（滑到底不被胶囊压住）
                                                // 设置页是根层整窗页、底栏画在它**之上**：停靠档也要留出底栏高度
                                                // 二级页把底栏藏起来时不再留这份高度：留着就是用户报的
                                                // 「设置子页底部还有一大段空白」（2026-11-13，录屏实测页尾空 92dp）。
                                                contentBottomInset = if (settingsSubPageOpen) {
                                                    0.dp
                                                } else if (bottomBarStyle.isGlass) {
                                                    com.paneplay.ui.glass.FloatingBarReserve
                                                } else {
                                                    com.paneplay.ui.glass.BottomBarHeight
                                                },
                                                predictiveBackEnabled = predictiveBackEnabled,
                                                onPredictiveBackEnabledChange = ::persistPredictiveBack,
                                            ),
                                            motion = SettingsMotionArgs(
                                                menuMotion = menuMotion,
                                                onMenuMotionChange = { chosen ->
                                                    menuMotion = chosen
                                                    com.paneplay.ui.MenuMotionState.current = chosen
                                                    getPreferences(MODE_PRIVATE).edit()
                                                        .putString(com.paneplay.ui.MenuMotion.PREF_KEY, chosen.name)
                                                        .apply()
                                                },
                                                rememberOrientation = rememberOrientation,
                                                onRememberOrientationChange = { next ->
                                                    rememberOrientation = next
                                                    settingsPrefs.setRememberOrientation(next)
                                                },
                                            ),
                                            playback = SettingsPlaybackArgs(
                                                decoderMode = decoderMode,
                                                onDecoderModeChange = ::applyDecoderMode,
                                                resumeLastState = resumeLastState,
                                                onResumeLastStateChange = ::persistResumeLastState,
                                                screenOrientation = screenOrientationPref,
                                                onScreenOrientationChange = ::setOrientationPref,
                                                notificationsGranted = notificationsGranted,
                                                onOpenNotificationSettings = ::openNotificationSettings,
                                                gestureSettings = gestureSettings,
                                                onGestureSettingsChange = { next -> gestureSettings = next; saveGestureSettings(next) },
                                            ),
                                            appearance = SettingsAppearanceArgs(
                                                themeMode = themeMode,
                                                onThemeModeChange = { mode ->
                                                    themeMode = mode
                                                    getPreferences(MODE_PRIVATE).edit().putString("theme_mode", mode.name).apply()
                                                },
                                                toneSeed = toneSeed,
                                                onToneSeedChange = ::persistToneSeed,
                                                customSeed = customSeed,
                                                onCustomSeedChange = ::persistCustomSeed,
                                                // 拖动中的即时预览只改内存态，落盘由 persistCustomSeed 在停手后调
                                                onCustomSeedPreview = { customSeed = it },
                                                tonePalette = tonePalette,
                                                onTonePaletteChange = ::persistTonePalette,
                                                dynamicColor = dynamicColor,
                                                onDynamicColorChange = ::persistDynamicColor,
                                                mainTone = mainTone,
                                                onMainToneChange = { mainTone = it; settingsPrefs.setMainTone(it) },
                                                colorStyle = colorStyle,
                                                onColorStyleChange = ::persistColorStyle,
                                                colorSpecVersion = colorSpecVersion,
                                                onColorSpecVersionChange = ::persistColorSpecVersion,
                                                toolbarGlassMode = toolbarGlassMode,
                                                onToolbarGlassModeChange = ::persistToolbarGlassMode,
                                                panelGlassMode = panelGlassMode,
                                                onPanelGlassModeChange = ::persistPanelGlassMode,
                                                sliderGlassMode = sliderGlassMode,
                                                onSliderGlassModeChange = ::persistSliderGlassMode,
                                                bottomBarStyle = bottomBarStyle,
                                                onBottomBarStyleChange = ::persistBottomBarStyle,
                                                glassLevel = glassLevel,
                                                onGlassLevelChange = ::applyGlassLevel,
                                                glassOverrideEnabled = glassOverrideEnabled,
                                                onGlassOverrideEnabledChange = ::persistGlassOverrideEnabled,
                                                topBarBlur = topBarBlur,
                                                onTopBarBlurChange = ::persistTopBarBlur,
                                                // 设置页页头与首页/全部会话共用同一条玻璃带子：档位与九维必须同源
                                                topBarGlassMode = topBarGlassMode,
                                                topBarTuning = topBarTuning,
                                            ),
                                            library = SettingsLibraryArgs(
                                                onOpenToolbarEditor = { toolbarEditorOpen = true },
                                                // 34：媒体库组里的两个入口（弹窗本体就在上面）
                                                onOpenScope = { folderScopeSheet = FolderScopeKind.INCLUDED },
                                                onManageFolders = { folderScopeSheet = FolderScopeKind.EXCLUDED },
                                                allFilesAccess = libraryAllFilesAccess,
                                                onRequestAllFilesAccess = ::requestAllFilesAccess,
                                            ),
                                            diagnostics = SettingsDiagnosticsArgs(
                                                crashReportAvailable = crashReportAvailable,
                                                onExportCrashReport = ::exportCrashReport,
                                                onExportRuntimeLog = ::exportRuntimeLog,
                                                onExportThumbnailDiagnostic = ::exportThumbnailDiagnostic,
                                                exportInFlight = exportInFlight,
                                                crashReportTargetPath = crashReportTargetPath(),
                                                exportFeedback = exportFeedback,
                                                onDismissExportFeedback = { exportFeedback = null },
                                            ),
                                            about = SettingsAboutArgs(
                                                updateChannel = updateChannel,
                                                onUpdateChannelChange = { next ->
                                                    updateChannel = next
                                                    settingsPrefs.setUpdateChannel(next)
                                                },
                                                autoCheckUpdates = autoCheckUpdates,
                                                onAutoCheckUpdatesChange = { next ->
                                                    autoCheckUpdates = next
                                                    settingsPrefs.setAutoCheckUpdates(next)
                                                },
                                                updateStatus = updateStatus,
                                                onCheckUpdate = { checkForUpdate(auto = false) },
                                                onShowUpdateSheet = { updateSheetOpen = true },
                                                onDownloadAndInstall = { info -> startUpdateDownload(info) },
                                                onOpenGitHub = { openExternalUrl("https://github.com/wx233Github/paneplay") },
                                                onExportRuntimeLog = ::exportRuntimeLog,
                                            ),
                                        )
                                    )
                                }
                            }
                        },
                        // 范围页作为「设置页之上的一层」交给首页的容器渲染：
                        // 底页（设置页）、压暗、离场变换、底栏采样因此都在同一个宿主里。
                        folderScope = folderScopeSheet?.let { kind ->
                            androidx.compose.runtime.remember(
                                kind, libraryVideos, libraryScopeIncluded, libraryScopeExcluded,
                            ) {
                                com.paneplay.feature.home.FolderScopeRequest(
                                    kind = kind,
                                    // 列**全量**目录（含已被排除的）：传过滤后的会形成死角 ——
                                    // 排除了就再也看不见，也就点不回来
                                    videos = libraryVideos,
                                    selected = if (kind == FolderScopeKind.INCLUDED) {
                                        libraryScopeIncluded
                                    } else {
                                        libraryScopeExcluded
                                    },
                                    onSelectionChange = { paths ->
                                        if (kind == FolderScopeKind.INCLUDED) {
                                            persistLibraryScopeIncluded(paths)
                                        } else {
                                            persistLibraryScopeExcluded(paths)
                                        }
                                    },
                                )
                            }
                        },
                        onDismissFolderScope = { folderScopeSheet = null },
                        // 设置页作为**首页内容区的目的地**渲染（用户要求：转过去显示底栏，
                        // 不是独立界面）。放在这里而不是顶层覆盖层：底栏与它天然共存，
                        // 也不会有"覆盖层底部让出一个栏高、缝里透出首页内容"那个问题。
                        // 首页是否是当前前台目的地：只有它是前台，库页/收藏页的下钻返回处理器才激活
                        // （官方口径；不绑会让「从播放页回来」被当成一次返回提交）
                        pageActive = appDestination == AppDestination.PROJECTS,
                        // 只在该页可见时才喂消息：HomeScreen 常驻底层、自带一个 SnackbarHost，
                        // 对比页那个也订阅同一个 statusMessage → 同一条提示会被两个宿主同时显示
                        // （以前两条都压在 bottom=24dp 完全重合看不出来，改了避让高度后错位就见两条）
                        // 首页可见才提示：覆盖页（工作区/检查页/播放页）都在它之上，提示会被盖住
                        library = LibraryUiState(
                            permissionGranted = libraryPermissionGranted,
                            partialAccess = libraryPartialAccess,
                            allFilesAccess = libraryAllFilesAccess,
                            // 这里是**全量**：目录白/黑名单由界面层过滤（见 VideoLibraryTab 的 `scoped`），
                            // 保持全量是为了让勾选面板能列出被排除的目录。
                            videos = libraryVideos,
                            loading = libraryLoading,
                            refreshing = libraryRefreshing,
                            contentRevision = libraryContentRevision,
                            addedUris = libraryAddedUris,
                            viewMode = libraryViewMode,
                            folderViewMode = libraryFolderViewMode,
                            contentMode = libraryContentMode,
                            sort = librarySort,
                            displayFields = libraryDisplayFields,
                            subtitleStyle = librarySubtitleStyle,
                            scopeIncluded = libraryScopeIncluded,
                            scopeExcluded = libraryScopeExcluded,
                            // 「播放进度」显示项的数据：与历史页同一份最近播放记录，宿主取好打成表。
                            // 键用 URI 字符串，与 LibraryVideo.uri.toString() 同一坐标系。
                            recentPositions = homeRecentVideos
                                .filter { it.positionMs > 0L }
                                .associate { it.uri to it.positionMs },
                            indexHidden = libraryIndexHidden,
                            ignoreNoMedia = libraryIgnoreNoMedia,
                        ),
                        libraryCallbacks = libraryCallbacks,
                        bottomBarStyle = bottomBarStyle,
                        onStartComparison = { videos ->
                            // 长按选择 → 开始对比：先记最近播放（写盘之后再进对比页，顺序不影响正确性，
                            // 但先记能保证「进了对比页再返回」时首页那份列表已经能重读到），再走既有的 loadVideos。
                            // 不在这里补 takePersistableUriPermission：MediaStore 的 URI 本来就取不到
                            // 持久授权（那是 SAF 的能力），补一次只会拿到 no-op 或异常。
                            // 路数上下限（2~4）已由选择栏保证，与 VideoSelection.limitForComparison 同源。
                            recordRecentVideos(videos)
                            loadVideos(videos.map { it.uri })
                        },
                        recentVideos = homeRecentVideos.take(RecentVideoLibrary.DISPLAY_LIMIT),
                        predictiveBackEnabled = predictiveBackEnabled,
                        onRemoveRecentVideo = { video -> removeRecentVideo(video.uri) },
                        onOpenRecentVideo = { video ->
                            // 最近播放：队列仍是这份最近播放本身（唯一的跨入口序列）
                            openSingleVideo(
                                request = PlayerRequest(
                                    uri = Uri.parse(video.uri),
                                    title = video.displayName,
                                    durationMs = video.durationMs,
                                ),
                                origin = PlayerQueueOrigin(key = "recent", items = recentPlayerRequests),
                            )
                        },
                        favorites = homeFavorites,
                        favoriteCallbacks = FavoriteCallbacks(
                            onAddFolder = { title, parentId -> addFavoriteFolder(title, parentId) },
                            onMove = { ids, parentId -> moveFavorites(ids, parentId) },
                            onDelete = { ids -> deleteFavorites(ids) },
                            // 收藏里点视频 = 进单视频播放页（与「最近播放」同一出口）
                            onOpenVideo = { video, siblings ->
                                openSingleVideo(
                                    request = video.toPlayerRequest(),
                                    origin = playerQueueOriginOf("favorites", siblings),
                                )
                            },
                            onRelocate = { id, key, title -> relocateFavorite(id, key, title) },
                        ),
                        onFavoriteVideos = ::addFavoriteVideos,
                        onDeleteVideos = ::requestDeleteVideos,
                        onRenameVideo = ::requestRenameVideo,
                        // 「已删除 N 个视频 · 撤销」：撤销窗口开着时给出这条提示，宿主置空即收起
                        // 顶栏玻璃：开关（开不开）与四参数（开的时候什么样）分开传
                    )
                    // 「编辑工具栏」的弹窗本体。2026-10-08 把设置改成首页内容区的目的地时，
                    // 这里连同 ToolbarEditorDialog(...) 的渲染块一起被删掉，只剩回调把
                    // toolbarEditorOpen 置 true —— 于是点那一行什么都不会发生（用户 2026-11-12 报「没反应」）。
                    if (toolbarEditorOpen) {
                        com.paneplay.feature.compare.ToolbarEditorDialog(
                            initial = toolbarConfig,
                            onConfirm = { config ->
                                toolbarConfig = config
                                toolbarEditorOpen = false
                            },
                            onDismiss = { toolbarEditorOpen = false },
                        )
                    }
                }
                // 底层暗化 scrim（参考图：露出的前页较暗）：盖在项目库上、对比页下，
                // 随手势加深；每帧重算 alpha 但只重绘这一层 Box，不重组页面
                if (predictiveFlipOn && !controlDrawerOpen && predictiveClosingDest == AppDestination.COMPARE) {
                    Box(
                        Modifier.fillMaxSize().graphicsLayer {
                            alpha = com.paneplay.navigation.PredictiveBackMotion
                                .backgroundScrimAlpha(
                                    com.paneplay.navigation.PredictiveBackMotion.mergedProgress(
                                        predictiveProgress.floatValue, predictiveFling.floatValue,
                                    )
                                )
                        }.background(androidx.compose.ui.graphics.Color.Black),
                    )
                }
                // 刷新率策略：播放页把窗口钉到最高刷新，绕开视频表面的帧率匹配（面板滑动更顺）。
                androidx.compose.runtime.LaunchedEffect(appDestination) {
                    applyHighRefreshRate(appDestination == AppDestination.PLAYER)
                }
                // 单视频播放页：盖在常驻首页之上（与工作区同级；两者目的地互斥，不会同时组合）
                val playerTransitionState = androidx.compose.runtime.remember {
                    androidx.compose.animation.core.MutableTransitionState(false)
                }
                playerTransitionState.targetState = appDestination == AppDestination.PLAYER
                // 进出场缩放到 0.94/0.96 会留出约 6% 边，露出下方亮色视频库 → 「边缘漏光」。
                // 垫一层不缩放、不淡出的全屏黑底：只要进场或退场动画还在（currentState 或 targetState 为真）就存在，
                // 让缩放内容始终落在黑底上，边就是黑的而不是漏出库的亮色。
                if (playerTransitionState.currentState || playerTransitionState.targetState) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(androidx.compose.ui.graphics.Color.Black),
                    )
                }
                androidx.compose.animation.AnimatedVisibility(
                    visibleState = playerTransitionState,
                    enter = androidx.compose.animation.fadeIn(
                        animationSpec = androidx.compose.animation.core.tween(
                            durationMillis = 300,
                            easing = androidx.compose.animation.core.FastOutSlowInEasing,
                        ),
                    ) + androidx.compose.animation.scaleIn(
                        initialScale = 0.94f,
                        animationSpec = androidx.compose.animation.core.tween(
                            durationMillis = 300,
                            easing = androidx.compose.animation.core.FastOutSlowInEasing,
                        ),
                    ),
                    exit = androidx.compose.animation.fadeOut(
                        animationSpec = androidx.compose.animation.core.tween(
                            durationMillis = 260,
                            easing = androidx.compose.animation.core.FastOutLinearInEasing,
                        ),
                    ) + androidx.compose.animation.scaleOut(
                        targetScale = 0.96f,
                        animationSpec = androidx.compose.animation.core.tween(
                            durationMillis = 260,
                            easing = androidx.compose.animation.core.FastOutLinearInEasing,
                        ),
                    ),
                ) {
                    // 当前这一支在冻结队列里的下标（-1 = 不在队列里，两枚按钮都置灰）
                    val playerQueueIndex = playerQueue.indexOfFirst { it.uri == playerRequest?.uri }
                    // 播放列表第二行的「已看 x%」：与视频库「播放进度」显示项同一份数据
                    // （`homeRecentVideos` 的 positionMs），键是 URI 字符串
                    val recentPositionByUri = homeRecentVideos
                        .filter { it.positionMs > 0L }
                        .associate { it.uri to it.positionMs }
                    // 时长兜底：文件系统扫进来的行 MediaStore 不给 DURATION（`VolumeScanner` 写 0），
                    // 那些行算不出百分比、也不显示时长角标；记录里存过时长就直接用它
                    val recentDurationByUri = homeRecentVideos
                        .filter { it.durationMs > 0L }
                        .associate { it.uri to it.durationMs }
                    PlayerScreen(
                        title = playerRequest?.title.orEmpty(),
                        metadata = playerMetadata,
                        player = playerInstance,
                        // 手势走与工作区同一份设置（开关、双击跳幅）；亮度是窗口属性，故存在宿主这里
                        gestures = gestureSettings,
                        brightness = screenBrightness,
                        onBrightnessChange = ::applyBrightness,
                        holdSpeed = holdSpeed,
                        filterSettings = videoFilterSettings,
                        onFilterSettingsChange = ::persistVideoFilterSettings,
                        onControlsVisibleChange = { v ->
                            playerControlsVisible = v
                            updatePlayerSystemBars()
                        },
                        // 进度条预览/提交复用工作区那条 seek 预览链路（同一个 worker 与缓存）
                        seekTargets = PlayerSeekTargets(
                            onPreview = ::previewPlayerSeek,
                            onCommit = ::commitPlayerSeek,
                            onCancel = ::cancelPlayerSeek,
                        ),
                        preview = sourceSeekPreview,
                        // 播放列表：队列（`playerQueue`）由这里冻结、换片走同一个 `openSingleVideo`；
                        // 面板里只读、当前那一支高亮
                        playlist = PlayerPlaylist(
                            items = playerQueue.mapIndexed { index, request ->
                                PlayerPlaylistItem(
                                    uri = request.uri,
                                    title = request.title,
                                    isCurrent = index == playerQueueIndex,
                                    durationMs = request.durationMs.takeIf { it > 0L }
                                        ?: (recentDurationByUri[request.uri.toString()] ?: 0L),
                                    // 「已看 x%」取 `max(落盘快照, 会话内实时表)`：刚播完跳到下一支的那支
                                    // 只有实时表里有数（落盘只在退出/后台/30 秒时发生）
                                    progressMs = mergedProgressMs(
                                        snapshotMs = recentPositionByUri[request.uri.toString()] ?: -1L,
                                        liveMs = livePlaybackProgressByUri[request.uri.toString()],
                                    ),
                                )
                            },
                            // 三个动作全部落在**播放器队列**上（真队列）：换片不重建播放器，删除只出队，
                            // 拖动重排直接改队列次序（用户 2026-11-05 拍板要真功能，不写盘）
                            onSelect = { index ->
                                // 续播：看过一半的接着上次看，看完的从头（`seekToQueueItem` 里判）
                                if (playerInstance != null) {
                                    seekToQueueItem(index)
                                } else {
                                    playerQueue.getOrNull(index)?.let { openSingleVideo(it) }
                                }
                            },
                            onRemove = { index -> playerInstance?.removeMediaItem(index) },
                            onMove = { from, to -> playerInstance?.moveMediaItem(from, to) },
                        ),
                        // 旋转：照参考实现的 `RotationState.rotate()` —— 按**当前屏幕方向取反**，
                        // 不写设置里的方向偏好（那是 `applyOrientation` 的事，只在换页/改偏好时跑）
                        onRotate = {
                            val landscapeNow = resources.configuration.orientation ==
                                android.content.res.Configuration.ORIENTATION_LANDSCAPE
                            val target = if (landscapeNow) {
                                android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
                            } else {
                                android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                            }
                            // 「记住旋转方向」开启时，把方向记到**这一支视频（URI）**上（下次打开同一支沿用）；
                            // 关闭时只对当次生效。不写全局偏好，避免串到对比页（用户 2026-11-23）。
                            if (rememberOrientation) {
                                playerRequest?.uri?.toString()?.let { uri ->
                                    getPreferences(MODE_PRIVATE).edit()
                                        .putInt("screen_orientation_uri_$uri", target).apply()
                                }
                            }
                            // 无论是否记住，都必须立即把当前窗口转到目标方向。
                            // 不能只在 else 分支设：setOrientationPref 内部调的 applyOrientation 在播放页
                            // 会按视频比例把 requestedOrientation 改回横屏，导致「记住旋转方向」一开、旋转键就失效
                            // （用户 2026-11-23 报）。放在这里兜底，最后一次写入以 target 为准。
                            if (com.paneplay.BuildConfig.DEBUG) {
                                com.paneplay.diagnostics.RuntimeLog.log(
                                    "orient:rotate uri=${playerRequest?.uri} target=$target remember=$rememberOrientation",
                                )
                            }
                            requestedOrientation = target
                        },
                        // 上一支/下一支：作用在播放器队列上（`seekToPreviousMediaItem`），
                        // 可用性由同一份下标算出 —— 与播放列表页看到的是同一个队列
                        skipTargets = PlayerSkipTargets(
                            hasPrevious = playerQueueIndex > 0,
                            hasNext = playerQueueIndex in 0 until playerQueue.lastIndex,
                            onPrevious = {
                                // 与播放列表点行同一条路：换片就按续播规则定位
                                if (playerInstance != null) {
                                    seekToQueueItem(playerQueueIndex - 1)
                                } else {
                                    playerQueue.getOrNull(playerQueueIndex - 1)?.let { openSingleVideo(it) }
                                }
                            },
                            onNext = {
                                if (playerInstance != null) {
                                    seekToQueueItem(playerQueueIndex + 1)
                                } else {
                                    playerQueue.getOrNull(playerQueueIndex + 1)?.let { openSingleVideo(it) }
                                }
                            },
                        ),
                        // 续播提示（「从 0:31 继续」）：文案由宿主定，界面显示一次就回调清空
                        resumeNotice = playerResumeNotice,
                        onResumeNoticeShown = { playerResumeNotice = null },
                        inPictureInPicture = playerInPip,
                        // 设备不支持 PiP 时不给目标（给了也点不动）
                        pipTargets = if (pipSupported) {
                            PlayerPipTargets(
                                onEnterPip = ::enterPlayerPip,
                                onVideoBoundsChange = { rect ->
                                    val next = android.graphics.Rect(
                                        rect.left.toInt(), rect.top.toInt(),
                                        rect.right.toInt(), rect.bottom.toInt(),
                                    )
                                    // 只在真的变了才写：这个回调在每次布局后都会跑，
                                    // 无条件写 state 会让宿主每次布局都重组一次
                                    if (next != playerVideoBounds) playerVideoBounds = next
                                },
                            )
                        } else {
                            null
                        },
                        onBack = ::closeSingleVideo,
                        roundedCornersEnabled = playerMetadata?.dynamicRange
                            ?.let { it == com.paneplay.playback.VideoDynamicRange.SDR } ?: true,
                    )
                }
                if (selectedUris.size >= 2 && appDestination.isCompareWorkbench) {
                    CompareScreen(
                        CompareScreenArgs(
                            shell = CompareShell(
                                destination = appDestination,
                                predictiveBackProgress = predictiveProgress,
                                predictiveFling = predictiveFling,
                                predictiveFlipOn = predictiveFlipOn && !controlDrawerOpen,
                                predictiveClosing = predictiveClosingDest,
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
                                    // 换页即抹掉录制相位（不走动画）：用户已经离开工作区，
                                    // 三键区与进度带都不该再有任何残留，回来时是干净的空态
                                    resetLoopRecording()
                                    RuntimeLog.log("flip: navigate dest=$destination")
                                    appDestination = destination
                                },
                                controlDrawerOpen = controlDrawerOpen,
                                onControlDrawerOpenChange = { controlDrawerOpen = it },
                                predictiveBackEnabled = predictiveBackEnabled,
                                settingsOpen = settingsOpen,
                                onOpenSettings = ::openSettings,
                                onReturnHome = {
                                    coordinator.pauseAll()
                                    isPlaying = false
                                    // 循环播放只在本次工作区会话内有效，不跨会话残留
                                    autoReplay = false
                                    // 录制相位同理：回项目库是一次硬退出，不留残影（不走离场动画）
                                    resetLoopRecording()
                                    // 同 performBack：换页 → 转屏 → 最后才做那次同步写盘
                                    appDestination = AppDestination.PROJECTS
                                    applyOrientation()
                                    // 离开前保存当前每路位置/独立/播停态，「回到上次播放状态」下次恢复用
                                    saveSession()
                                },
                                sessionName = currentSessionName,
                            ),
                            session = CompareSession(
                                // 按**显示序**装配：`displayOrder[slot] = 身份序号`。身份（"video-N"）
                                // 与格位在此分离——列表顺序是「画在哪」，id/player/角色是「是谁」。
                                // 这样渲染层与各消费点（偏移/音量/标记/循环按 id 取）无需感知排序。
                                //
                                // 编号只数**画面路**（隐藏与已删除的不占号）：先滤掉停用槽再写
                                // displayNumber。若把隐藏路也算进编号，恢复后会跳号。
                                videos = VideoDisplayOrder
                                    .numberedVisibleSlots(
                                        order = displayOrder,
                                        removed = removedSlots.value,
                                        hidden = hiddenSlots.value,
                                        pendingDelete = pendingVideoDeletes,
                                        count = selectedUris.size,
                                    )
                                    .mapNotNull { (slot, identity) ->
                                        val uri = selectedUris.getOrNull(identity) ?: return@mapNotNull null
                                        val player = players.getOrNull(identity) ?: return@mapNotNull null
                                        val sourceId = "video-$identity"
                                        CompareVideo(
                                            sourceId, uri, player, sourceId == referenceSource,
                                            videoMetadata[uri.toString()],
                                            sourceRoles.getOrElse(identity) { SourceRole.REF },
                                            liveBitrateBps = liveBitrateBps[sourceId],
                                            customName = videoNames.getOrNull(identity)?.takeIf(String::isNotBlank),
                                            // 编号 = **当前位置**（slot+1），不是身份序号：排序后第几格就是视频几。
                                            // 唯一的写入点——身份与位置在这里完成换算，其余显示点只读该字段。
                                            displayNumber = slot + 1,
                                        )
                                    },
                                // 「视频列表」的行集合：含隐藏路（点眼睛可恢复）、不含已删除路。
                                // 与 videos（画面路）分开传入——列表要能看到隐藏行，画面不能。
                                orderListVideos = displayOrderIdentities(includeHidden = true)
                                    .mapNotNull { identity -> compareVideoFor(identity, hidden = identity in hiddenSlots.value) },
                                onMoveVideo = { fromSlot, toSlot ->
                                    val current = VideoDisplayOrder.normalize(displayOrder, selectedUris.size)
                                    val moved = VideoDisplayOrder.move(current, fromSlot, toSlot)
                                    displayOrder.clear()
                                    displayOrder.addAll(moved)
                                    saveSession()
                                },
                                onRenameVideo = { videoId, name ->
                                    val identity = videoId.substringAfterLast('-').toIntOrNull()
                                    if (identity != null && identity in selectedUris.indices) {
                                        // 名称表按身份存，长度补齐到路数（中间位补空串）
                                        while (videoNames.size < selectedUris.size) videoNames.add("")
                                        videoNames[identity] = name.trim()
                                        saveSession()
                                    }
                                },
                                canAddVideo = VideoSlotPolicy.canAdd(removedSlots.value, selectedUris.size),
                                canHideVideo = activeVideoCount > VideoSlotPolicy.MIN_ACTIVE,
                                canDeleteVideo = activeVideoCount > VideoSlotPolicy.MIN_ACTIVE,
                                onToggleHidden = { videoId ->
                                    val identity = videoId.substringAfterLast('-').toIntOrNull()
                                    if (identity != null) toggleVideoHidden(identity)
                                },
                                onDeleteVideo = { videoId ->
                                    // 点删除＝当帧停播并移出画面（改造前的原语义）；行内占位条承接撤销，
                                    // 到点才由 `commitVideoDelete` 落地（`removedSlots` + 释放）
                                    val identity = videoId.substringAfterLast('-').toIntOrNull()
                                    if (identity != null) requestVideoDelete(identity)
                                },
                                pendingVideoDeletes = pendingVideoDeletes.map { "video-$it" }.toSet(),
                                onUndoVideoDelete = { videoId ->
                                    val identity = videoId.substringAfterLast('-').toIntOrNull()
                                    if (identity != null) undoVideoDelete(identity)
                                },
                                onAddVideos = { addVideoSlots() },
                                onReplaceSource = { id ->
                                    val idx = id.substringAfterLast('-').toIntOrNull() ?: -1
                                    // 先弹视频库选择面板（里面有「从文件管理器选择」入口），不直接开系统选择器
                                    if (idx in selectedUris.indices) replacePickerIndex = idx
                                },
                                onReloadSource = ::reloadSource,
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
                                onOffsetChange = ::applyOffsetInteractive,
                                onRoleChange = ::updateSourceRole,
                            ),
                            transport = CompareTransport(
                                // 任一路在播：异步档逐路起播/暂停时意图位不动，工具条隐藏与图标读实际播放态
                                anySourcePlaying = anySourcePlayingState,
                                // 全播完：工具栏左固定键切「重播全部」（判据与 togglePlayback 全播完分支同源）
                                allEnded = allSourcesEndedState,
                                // 轻量步进 seek（stepSeekAll）不标记 coordinator 的 pending seek，seekTo 重定位的 BUFFERING
                                // 会漏过 isSeeking 抑制 → 单点步进闪转圈/自动隐藏收走控件。叠加步进收敛窗把它也当 seek
                                isSeeking = isSeeking ||
                                    SystemClock.elapsedRealtime() - lastStepSeekAtMs < StepSeekConvergeWindowMs,
                                isMuted = isMuted,
                                onPlayPause = ::togglePlayback,
                                playbackSpeed = playbackSpeed,
                                onPlaybackSpeedChange = { playbackSpeed = it; coordinator.setPlaybackSpeed(it); saveSession() },
                                holdSpeed = holdSpeed,
                                onHoldSpeedChange = { holdSpeed = it; persistHoldSpeed() },
                                stepMs = stepMs,
                                stepMode = stepMode,
                                stepFrames = stepFrames,
                                referenceFrameRate = referenceFrameRate(),
                                onStepModeChange = { mode -> stepMode = mode; saveSession() },
                                onStepChange = { stepMs = it; saveSession() },
                                onStepFramesChange = { stepFrames = it; saveSession() },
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
                                onSyncRestore = {
                                    // 恢复 = 回到完全同步状态：作用域回同步档 + 位置对齐 + 每路速度重置回全局速度
                                    allSourcesAsync = false
                                    sourceSpeeds.clear()
                                    coordinator.restoreAllSpeedsTo(playbackSpeed)
                                    coordinator.syncRestore(logicalPositionMs, SystemClock.elapsedRealtime(), resume = isPlaying)
                                    saveSession()
                                    statusMessage = "已恢复对齐"
                                },
                                allSourcesAsync = allSourcesAsync,
                                onScopeChange = { async ->
                                    allSourcesAsync = async
                                    statusMessage = if (async) "异步模式：单路操作仅本路" else "同步模式：单路操作带动全局"
                                },
                                autoReplay = autoReplay,
                                onAutoReplayChange = {
                                    autoReplay = it
                                    statusMessage = if (it) "自动重播已开启：播完回到片头" else "自动重播已关闭"
                                },
                                resizeMode = videoResizeMode,
                                onResizeModeChange = { videoResizeMode = it },
                                onToggleScreenOrientation = {
                                    // 记住开 → 记到**当前会话**上并立即生效；关 → 只对当次生效（用户 2026-11-23）。
                                    val landscapeNow = resources.configuration.orientation ==
                                        android.content.res.Configuration.ORIENTATION_LANDSCAPE
                                    val target =
                                        if (landscapeNow) android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
                                        else android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                                    if (rememberOrientation && currentSessionId.isNotBlank()) {
                                        getPreferences(MODE_PRIVATE).edit()
                                            .putInt("screen_orientation_session_$currentSessionId", target).apply()
                                        com.paneplay.diagnostics.RuntimeLog.log(
                                            "orient:toggleSession id=$currentSessionId target=$target remember=$rememberOrientation",
                                        )
                                    }
                                    requestedOrientation = target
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
                                    // 录制相位 + **未 gate 的草稿**：卡片顶部那条 A→当前进度带
                                    // 在离场期间（EXITING）还要读草稿值做淡出，所以这里不能像面板那样
                                    // 把草稿收成 -1——那样进度带会先塌掉再淡出。可见性由相位单独判定。
                                    loopRecordPhase = loopRecordPhase,
                                    loopDraftStartMs = loopDraftStartMs,
                                    loopDraftEndMs = loopDraftEndMs,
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
                                        val activeRange = activePlayers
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
                                        if (stepMode == com.paneplay.playback.StepMode.FRAME) {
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
                            ),
                            appearance = CompareAppearance(
                                toolbarConfig = toolbarConfig,
                                toolbarGlassMode = toolbarGlassMode,
                                // 面板档位在此**归一**：`OFF` 传 null，下游（CompareScreen）只判 null
                                // 即知「要不要画玻璃」；非 OFF（含横屏）也传 null —— 横屏面板与视频区并列不重叠、
                                // 采样不到东西，启用范围判据在 CompareScreen 里按 layout 收敛。
                                panelGlassMode = panelGlassMode.takeIf { it.isGlass },
                                sliderGlassMode = sliderGlassMode,
                                displayMode = displayMode,
                                onDisplayModeChange = { displayMode = it; saveSession() },
                                overlayOpacity = overlayOpacity,
                                onOverlayOpacityChange = { overlayOpacity = it },
                                isVideoOverlayEnabled = isVideoOverlayEnabled,
                                onVideoOverlayEnabledChange = { isVideoOverlayEnabled = it; saveSession() },
                                performanceOverlayEnabled = performanceOverlayEnabled,
                                onPerformanceOverlayEnabledChange = { enabled ->
                                    performanceOverlayEnabled = enabled
                                    saveSession()
                                },
                                blinkIntervalMs = blinkIntervalMs,
                                onBlinkIntervalChange = { blinkIntervalMs = it; saveSession() },
                                inspectionMode = inspectionMode,
                                onInspectionModeChange = { inspectionMode = it; saveSession() },
                                pairOrientation = pairOrientation,
                                onPairOrientationChange = { pairOrientation = it; saveSession() },
                            ),
                            loops = CompareLoops(
                                // 面板只看**真正录制中**的草稿：离场那 260ms 里若继续传草稿值，
                                // 面板（若此时被打开）会闪一下上一次的起止时间再消失。
                                // 视频表面相反，必须拿未 gate 的草稿——进度带要靠它淡出（见下面 PerVideoControls）。
                                loopDraftStartMs = if (LoopRecordingPolicy.isInteractive(loopRecordPhase)) loopDraftStartMs else -1L,
                                loopDraftEndMs = if (LoopRecordingPolicy.isInteractive(loopRecordPhase)) loopDraftEndMs else -1L,
                                loopRanges = loopRanges,
                                activeLoopIndex = activeLoopIndex,
                                onStartLoopRecording = ::startLoopRecording,
                                loopRecordPhase = loopRecordPhase,
                                // A：设起点。重打起点会作废已打的终点——旧终点是按旧起点估的量，
                                // 留着会得到一个跨过新起点的区间（甚至 B<A），不如让用户重打。
                                onLoopRecordStart = {
                                    LoopRecordingPolicy.markAt(logicalPositionMs, durationMs)
                                        .takeIf { it >= 0L }
                                        ?.let {
                                            loopDraftStartMs = it
                                            loopDraftEndMs = -1L
                                        }
                                },
                                // B：设终点。按钮侧已按 canMarkEnd 置灰，这里是二道保险（读屏/键盘路径也能进来）
                                onLoopRecordEnd = {
                                    if (LoopRecordingPolicy.canMarkEnd(loopDraftStartMs)) {
                                        LoopRecordingPolicy.markAt(logicalPositionMs, durationMs)
                                            .takeIf { it >= 0L }
                                            ?.let { loopDraftEndMs = it }
                                    }
                                },
                                // X：`canCommit` 真 → 加入列表并**立即激活循环**；假 → 丢弃本次录制。
                                // **数据变更放在点击瞬间**（不等离场动画）：循环若能晚 260ms 才生效，
                                // 用户会觉得"点了没反应"。动画只是视觉收尾，不承担生效时机。
                                //
                                // 这里刻意不写 panelMessage：确认时面板是关的，而 panelMessage 只在
                                // ControlDrawerPanel 内渲染、且有 3.5s 自动清除——写进去用户永远看不到。
                                // 反馈由可视元素承担：进度带淡出 + A-B 高亮立刻出现在各条进度条上。
                                onLoopRecordCommit = {
                                    if (LoopRecordingPolicy.canCommit(loopDraftStartMs, loopDraftEndMs)) {
                                        // 先取下标再赋值：`loopRanges` 一旦重新赋值，`loopRanges.size` 就变成新长度
                                        val newIndex = loopRanges.size
                                        loopRanges = loopRanges + LoopRange(loopDraftStartMs, loopDraftEndMs)
                                        activeLoopIndex = newIndex
                                        saveSession()
                                    }
                                    exitLoopRecording()
                                },
                                onToggleLoop = { index ->
                                    activeLoopIndex = if (activeLoopIndex == index) -1 else index
                                    setPanelMessage(
                                        if (activeLoopIndex >= 0) "已开始循环，到终点自动回跳" else "已停止循环",
                                        section = PanelMessageSection.ALIGNMENT,
                                    )
                                },
                                onDeleteLoop = { index -> requestLoopDelete(index) },
                                onClearLoop = ::requestLoopClear,
                                pendingLoopDeletes = loopDeletions.pending.toList(),
                                onUndoLoopDelete = ::undoLoopDelete,
                                pendingLoopClearCount = loopClearDeletion.pending.firstOrNull()?.size ?: 0,
                                onUndoLoopClear = ::undoLoopClear,
                                onUpdateLoop = { index, updated ->
                                    if (index in loopRanges.indices) {
                                        loopRanges = loopRanges.toMutableList().also { it[index] = updated }
                                        saveSession()
                                    }
                                },
                            ),
                            inspection = CompareInspection(
                                // D-08 标记删除的撤销入口已移到标记行内的占位条；Snackbar 继续服务
                                // 其它 statusMessage（不再带动作标签）
                                inspectionPositionMs = inspectionPositionMs,
                                analysisTargetSource = analysisTargetSource,
                                onAnalysisTargetChange = { target ->
                                    clearInspectionEvidence()
                                    analysisTargetSource = target
                                    // 切目标后重新提取 pair，检查方式立即对新目标生效
                                    extractInspectionPair()
                                    saveSession()
                                },
                                isFrameOperationRunning = isFrameOperationRunning,
                                frameInspectionPair = frameInspectionPair,
                                onSaveObservation = ::saveObservation,
                                markers = markers,
                                onAddMarker = { label ->
                                    markers += ObservationMarker(logicalPositionMs, label)
                                    statusMessage = MarkerFeedback.added
                                    saveSession()
                                },
                                // 检查页在**冻结位置**建标记：位置由页面传回（页面持有 inspectionPositionMs），
                                // 与工作区手势那条共用同一套标记存储、反馈与落盘逻辑（不另造一套）
                                onAddMarkerAtPosition = { positionMs ->
                                    markers += ObservationMarker(positionMs, "标记")
                                    statusMessage = MarkerFeedback.added
                                    saveSession()
                                },
                                onDeleteMarker = { index -> requestMarkerDelete(index) },
                                pendingMarkerDeletes = markerDeletions.pending.toList(),
                                onUndoMarkerDelete = ::undoMarkerDelete,
                                onUpdateMarkerNote = { index, note ->
                                    if (index in markers.indices) {
                                        markers[index] = markers[index].copy(note = note.trim())
                                        saveSession()
                                    }
                                },
                                onSeekMarker = ::moveInspectionPosition,
                                gestureSettings = gestureSettings,
                                onGestureSettingsChange = { next -> gestureSettings = next; saveGestureSettings(next) },
                                activeOperationMessage = activeOperation?.progress,
                            ),
                            telemetry = CompareTelemetry(
                                playbackTelemetry = playbackTelemetry,
                                syncTelemetry = syncTelemetry,
                                performanceStates = performanceStates,
                                readyStates = readyStates,
                                blockedStates = blockedStates,
                            ),
                            notices = CompareNotices(
                                statusMessage = statusMessage,
                                onDismissStatus = { statusMessage = null },
                                panelMessage = panelMessage,
                                panelMessageAction = panelMessageAction,
                                panelMessageSection = panelMessageSection,
                                onPanelMessageAction = ::undoPanelAction,
                                resumeUndoSeconds = resumeUndoSeconds,
                                onResumeUndo = ::undoResume,
                                onDismissResumeUndo = ::dismissResumeUndo,
                            ),
                        )
                    )
                    // 更换某一路视频：先从视频库选择面板挑（顶部带文件管理器入口）
                    replacePickerIndex?.let { replaceIdx ->
                        ReplaceSourceSheet(
                            videos = libraryVideos,
                            includeHidden = libraryIndexHidden,
                            currentUri = selectedUris.getOrNull(replaceIdx),
                            tier = replaceSourceTierState,
                            occupied = selectedUris.mapIndexedNotNull { i, u ->
                                if (i != replaceIdx) u to (i + 1) else null
                            }.toMap(),
                            slotNumber = replaceIdx + 1,
                            favoriteKeys = homeFavorites
                                .filter { it.kind == com.paneplay.session.FavoriteKind.VIDEO }
                                .map { it.targetKey }
                                .toSet(),
                            onRefreshLibrary = { refreshLibrary(showIndicator = true) },
                            onAddToEmptySlot = if (
                                replaceSourceTierState == ReplaceSourceTier.ADVANCED &&
                                VideoSlotPolicy.availableSlots(removedSlots.value, selectedUris.size).isNotEmpty()
                            ) {
                                { lv: LibraryVideo ->
                                    addVideoToEmptySlot(lv.uri)
                                    replacePickerIndex = null
                                }
                            } else {
                                null
                            },
                            onDismiss = { replacePickerIndex = null },
                            onPick = { video ->
                                replaceSingleVideo(replaceIdx, video.uri)
                                replacePickerIndex = null
                            },
                            onOpenFileManager = {
                                replacePickerIndex = null
                                pendingReplaceIndex = replaceIdx
                                singleVideoPicker.launch(arrayOf("video/*"))
                            },
                        )
                    }
                }
                // 设置页是**首页内容区的目的地**（不是 Activity 级覆盖层）：
                // 它连同「按下返回回桌面」的语义一起收在 HomeScreen 的容器里，
                // 这里不再画独立的 scrim，也不再持有它的预测返回进度（那套状态已无写入方）。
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
        // 退到后台/被杀前保存当前每路位置，「回到上次播放状态」下次恢复用。
        // 判据是**比较工作台**而不是「正好是工作区」：检查页用的是同一批播放器与同一个会话，
        // 在检查页退到后台同样必须存盘（原先写 `== COMPARE`，在检查页退后台等于不存 —— 真缺陷）。
        if (appDestination.isCompareWorkbench) saveSession()
        // 播放页同理（R19 起它会继续在后台播，进程被回收时不存就丢进度）
        if (appDestination == AppDestination.PLAYER) saveCurrentPlayerProgress()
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
        playerRoster.releaseAll()
        // 播放页那只私有播放器不在 `players` 里，必须单独释放（否则 Activity 销毁后解码器仍在）
        teardownPlayerInstance()
        mediaWatcher?.stop()
        mediaWatcher = null
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleShareIntent(intent)
    }

    /**
     * 外部 app「打开方式」送进来的单支视频。
     *
     * 队列来源用 `external:<uri>` 作键：换一支外部视频就是换来源（不会误沿用上一次的库队列），
     * 而同一支再来一次仍能沿用用户在这次会话里的编辑结果。
     */
    private fun openExternalVideo(uri: Uri) {
        val request = PlayerRequest(
            uri = uri,
            title = displayNameFor(uri) ?: uri.lastPathSegment.orEmpty(),
        )
        openSingleVideo(
            request = request,
            origin = PlayerQueueOrigin(key = "external:$uri", items = listOf(request)),
        )
    }

    private fun handleShareIntent(intent: Intent?) {
        if (intent == null) return
        // 「打开方式」（ACTION_VIEW）：外部 app / 文件管理器点开一个视频交给我们。
        // 与「分享」（SEND）不同，这条进来的通常只有一支，语义是「就播它」而不是「拿来对比」，
        // 所以直接进单视频播放页；队列只有这一支（上一支/下一支置灰），
        // 也不写进最近播放 —— 对方给的 content:// 是一次性读权限，重启后多半已失效。
        if (intent.action == Intent.ACTION_VIEW) {
            val uri = intent.data
            if (uri != null && isVideoUri(uri)) {
                openExternalVideo(uri)
                return
            }
        }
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
         * 为什么必须**传进来**而不是恢复完再 seek：`setMediaItem(item, pos)` 的 pos 只能在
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
        // 新会话不继承上个会话的排序与命名：两者都按身份存，路数/身份变了会错位。
        // 会话恢复走 restoreSession → 装配完成后再回填（见恢复链）。
        displayOrder.clear()
        videoNames.clear()
        // 槽位状态重置：隐藏是临时态（新会话一律可见）。
        // `removedSlots` **只在新建会话时清空**：恢复链必须在 loadVideos **之前**就设好它
        // （否则已删除的路会被当成活跃路加载一轮），故恢复流程（`isRestoringSession`）下不能清。
        hiddenSlots.value = emptySet()
        if (!isRestoringSession) removedSlots.value = emptySet()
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
        // 新会话（含恢复）在此刻定型 id；此后增删路数不再改它（见字段 KDoc）
        // 恢复既有会话时必须沿用**它自己的 id**，否则换一路视频后 id 变成新的 URI 组合 →
        // `saveSession` 会 upsert 出一条新会话（用户 2026-11-22 报「对比会话更换视频会创建新会话」）。
        if (!isRestoringSession) {
            currentSessionId = uris.joinToString("|") { it.toString() }
        }
        inspectionSession = InspectionSessionState(referenceSource = referenceSource, analysisTargetSource = null)
        sourceVolumes.clear()
        sourceMutedSources.clear()
        sourceSpeeds.clear()
        videoMetadata.clear()
        frameInspectionPair = null
        frameInspectionPositionMs = 0L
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
            // 杜比视界路的解码器必须按 DV 重建播放器才选得对：RenderersFactory 在
            // ExoPlayer.Builder 时定型、之后不可更换。此刻媒体项还没设（上面已 stop +
            // clearMediaItems），所以重建不需要恢复位置。
            if (hasDolbyVisionSource()) {
                rebuildAllPlayers(reloadVideos = false)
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
                displaySupportsHdr() &&
                profiles.any {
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
            applyActiveSources()
            if (playableSourceIds.isEmpty()) {
                mediaPreparationPending = false
                statusMessage = "没有可在当前设备上正确解码的视频"
            }
            // 恢复链的参数必须在这里就位，且**早于下面的 setMediaItem**：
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
            // 进入播放页即自动播放：**必须**放在媒体项设置之后。
            // 放早（例如会话应用那一刻）会让旧会话残留的播放器先满足
            // 「READY 且用户想播」而一起出声 —— player listener 的起播判据正是这两条。
            isPlaying = true
            if (uris.size >= 3) {
                // 穷尽 when（无 else）：将来再加档位时编译器会报错，而不是静默落进某个分支说错话。
                when (decoderMode) {
                    DecoderMode.SOFTWARE -> {
                        // 软解不受硬件解码器数量限制，但多路同时软解依赖 CPU，提示资源面
                        statusMessage = "软解模式：多路同时软解较耗 CPU，高码率视频可能卡顿"
                    }

                    DecoderMode.HARDWARE,
                    DecoderMode.HARDWARE_ONLY,
                    -> {
                        // 自动与仅硬解都要看硬件解码器上限，区别在超限后果：
                        // 自动档会回落到软解，仅硬解档**没有兜底、那几路直接播不了**——提示不能混用。
                        val maxDecoders = withContext(kotlinx.coroutines.Dispatchers.IO) {
                            VideoMetadataReader.maxConcurrentHardwareDecoders()
                        }
                        if (maxDecoders < uris.size) {
                            statusMessage = if (decoderMode == DecoderMode.HARDWARE_ONLY) {
                                "仅硬解模式：设备硬件解码器数量（$maxDecoders）少于视频路数（${uris.size}），超出的视频将无法播放"
                            } else {
                                "设备硬件解码器数量（$maxDecoders）少于视频路数（${uris.size}），部分视频可能使用软解或黑屏"
                            }
                        }
                    }
                }
            }
        }
        logicalPositionMs = 0L
        loopRanges = emptyList()
        activeLoopIndex = -1
        loopRecordPhase = LoopRecordingPhase.IDLE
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

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        RuntimeLog.log(
            "activity:configChange orient=${newConfig.orientation} w=${newConfig.screenWidthDp} h=${newConfig.screenHeightDp}",
        )
    }

    private fun startPositionUpdates() {
        positionJob = lifecycleScope.launch {
            while (isActive) {
                // 控制面板 / 设置弹窗打开时整轮降频：面板挡住大半屏幕，tile 时间显示 250ms 精度足够，
                // 重组量减半以上（面板滑动掉帧的主驱动=每 50ms 逻辑位置回写触发全 item 重组）
                // 手势进行中同样降频：50ms 一轮的逻辑位置回写会触发整页重组，
                // 撞掉补间帧（真机日志：提交动画期间 jank 33~74ms）
                val loopDelayMs = com.paneplay.playback.PositionPollPolicy.intervalMs(
                    controlDrawerOpen = controlDrawerOpen,
                    predictiveFlipOn = predictiveFlipOn,
                    settingsOpen = settingsOpen,
                )
                // 播放态汇聚（见 anySourcePlayingState 注释）：每拍读一次实际状态，仅变化时写 state。
                // 必须放在 `size < 2` 提前 continue 之前——单路会话下工具条也要联动
                val anyPlayingNow = coordinator.anySourcePlaying()
                if (anyPlayingNow != anySourcePlayingState) anySourcePlayingState = anyPlayingNow
                // 播完路汇聚：判据 = 该路 STATE_ENDED，与 tile 中央键（isEnded -> Replay）同源。
                // 只统计当前活动路，换源/减少路数时不得残留旧 id（残留会让已不存在的路显示重播）。
                // 只统计**活跃路**（隐藏与已删除的槽不算）：它们 stop() 后既非 READY 也非 ENDED，
                // 计入会让「全体播完」永远不成立 → 工具栏「重播全部」不出现（真机已复现同类问题）。
                val endedNow = activeIdentities
                    .mapNotNull { i -> "video-$i".takeIf { players.getOrNull(i)?.playbackState == Player.STATE_ENDED } }
                    .toSet()
                if (endedNow != endedSourcesState) endedSourcesState = endedNow
                // 全体播完（与 togglePlayback 的 allEnded 同判据）。必须放在 `size < 2` 提前 continue
                // 之前，单路会话也要联动。基数用**活跃路数**，不是 selectedUris.size。
                val allEndedNow = activeIdentities.isNotEmpty() && endedNow.size == activeIdentities.size
                if (allEndedNow != allSourcesEndedState) allSourcesEndedState = allEndedNow
                if (activeVideoCount < VideoSlotPolicy.MIN_ACTIVE) {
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
                val seekApplying = isSeeking ||
                    coordinator.hasPendingPositionCorrection ||
                    SystemClock.elapsedRealtime() < stepFreezeUntil
                // 进度条位置回写抑制只针对「逐跳轻量 seek」：参考路渲染帧位置滞后于累加目标，回写会把显示拉回旧值（时间倒退）；
                // 变速是连续播放，参考路真实位置实时前进，放行回写——否则进度条静止、松手 seek 回没动过的旧逻辑位置（「回原点」）
                // 长按只剩「变速快进」（逐跳回看已随步进键长按一并移除），故恒 false；
                // 保留这个具名量是为了让下面 suppressWriteback 的读法与 AGENTS 契约一致
                val holdStepMode = false
                // 位置回写抑制不能用 isSeeking——它含 isHoldStepping()，变速时恒 true 会反杀放行；
                // 只认原始 seek 分量（含变速非逐跳时 lastStepAtMs 也不阻挠）
                val suppressWriteback = coordinator.hasPendingSeek ||
                    coordinator.isSeekResumePending ||
                    coordinator.hasPendingPositionCorrection ||
                    holdStepMode ||
                    (SystemClock.elapsedRealtime() - lastStepAtMs < 600L && !isHoldStepping()) ||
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
                    // 必须用 activeIdentities 配对取**身份号**：activePlayers 的序号是「活跃序号」，
                    // 隐藏中间一路后两者不再相等（用序号当身份会把遥测写到别的路上）。
                    activePlayers.zip(activeIdentities).forEach { (player, identity) ->
                        val sourceId = "video-$identity"
                        val isReady = readyStates[sourceId] == true
                        val safePosition = runCatching { player.currentPosition }.getOrDefault(0L)
                        val safeDuration = runCatching { player.duration }.getOrDefault(0L)
                        val expected = com.paneplay.playback.LogicalTime.playerPosition(
                            logicalPositionMs,
                            offsetsMs[sourceId] ?: 0L,
                            safeDuration,
                        )
                        val detached = coordinator.isSourceDetached(sourceId)
                        val syncActive = !seekApplying && !detached && isReady && player.isPlaying && sourceId in playableSourceIds
                        val drift = if (syncActive) safePosition - expected else 0L
                        val previousPeak = syncTelemetry[sourceId]?.peakDriftMs ?: 0L
                        if (syncActive) {
                            syncTelemetry[sourceId] = SyncTelemetryCalculator.update(
                                driftMs = drift,
                                logicalPositionMs = logicalPositionMs,
                                previousPeakDriftMs = previousPeak,
                                correcting = coordinator.isDriftCorrecting(sourceId),
                            )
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
                                    sourceFps = videoMetadata[selectedUris.getOrNull(identity)?.toString()]?.frameRate,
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
                        // 同上：身份号来自 activeIdentities，不用活跃序号
                        val hb = activePlayers.zip(activeIdentities).map { (hp, hi) ->
                            val hs = "video-$hi"
                            val ht = playbackTelemetry[hs]
                            val srcFps = videoMetadata[selectedUris.getOrNull(hi)?.toString()]?.frameRate
                            // 多路心跳每路一行：playbackState + 硬软解标签 + 渲染fps(源帧率)。
                            "$hs:${hp.playbackState}${ht?.decoderLabel ?: "-"}" +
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
                        // 整行必须到 IO 线程去算：它是一个**纯诊断字符串**，没有任何东西等它。
                        // 主线程采样里它的命中形态是 `memoryAttributionLine ⟸
                        // MainActivity.access$memoryAttributionLine ⟸
                        // MainActivity$startPositionUpdates$1.invokeSuspend`（占 8~9%）。
                        // 别把它说成「每个 124ms 重帧的元凶」——实测 `mem` 行前的主线程空洞只有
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
                        com.paneplay.diagnostics.RecompositionProbe.drain()?.let {
                            RuntimeLog.log("recomp $it")
                        }
                        // 主线程热点：本机无 Profiler，靠采样定位「时间花在哪个函数」
                        com.paneplay.diagnostics.MainThreadSampler.drain()?.let {
                            RuntimeLog.log("hot $it")
                        }
                    }
                }
                val activePlayersReady = readySourcesRequiredForPlay.isNotEmpty() &&
                    readySourcesRequiredForPlay.all { sourceId ->
                        val index = sourceId.substringAfterLast('-').toIntOrNull() ?: return@all false
                        readyStates[sourceId] == true && players.getOrNull(index)?.isPlaying == true
                    }
                // A-B 循环：手动激活后才生效；回跳不拉异步路（拍板：独立路不受全局循环影响）
                val activeLoop = activeLoopRange
                // 目标失效（身份在本会话里不存在，如新会话路数变少）一律按**整体**处理：
                // 与界面同一条判据（ControlDrawerPanel 那边查不到即显示「整体」）。
                // 曾只判 `playerFor(...) != null`，失效时静默什么都不做，
                // 而界面显示「整体」→ 用户以为在整体循环、实际循环没动。
                val loopTarget = activeLoop?.target?.takeIf { id ->
                    id.substringAfterLast('-').toIntOrNull()?.let { it in selectedUris.indices } == true
                }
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

    internal fun updatePlaybackState(sourceId: String, isBuffering: Boolean, errorMessage: String?) {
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
        settingsResumePlayback = isPlaying || anySourcePlayingState
        if (anySourcePlayingState) {
            coordinator.pauseAll()
            isPlaying = false
            playCommandIssued = false
        }
        settingsOpen = true
    }

    /** 关闭设置页：只在进页前确实在播时才自动续播（进页前是暂停态就保持暂停）。 */

    /**
     * 关闭设置页（切到别的底栏项、或从范围页退出时）。
     *
     * 退场仍是 `AnimatedVisibility` 的「滑 1/14 屏宽 + 淡出」，与 tab 切换同一套；
     * 范围页是设置页之上的子页，必须**同拍一起收**（见下）。
     */
    private fun closeSettings() {
        settingsOpen = false
        // 范围页是设置页之上的子页：关设置必须连它一起收。
        // 少了这一句，点底栏其它项时设置关了、范围页还盖着 → 用户看到「界面不变」
        // （真机 2026-10-28 报障）。
        folderScopeSheet = null
        if (settingsResumePlayback) {
            settingsResumePlayback = false
            togglePlayback()
        }
    }

    /**
     * 码率封顶一次：实际平均码率 = 文件字节×8000 / 时长(ms)，READY 后时长可用时算一次，
     * 覆盖容器 KEY_BIT_RATE 声明的固定值。
     *
     * 文件大小（`openFileDescriptor`/`openAssetFileDescriptor`）必须走 IO 线程：
     * 本函数由 `onPlaybackStateChanged` 的 READY 分支调用，**恒在主线程**，而真机 hot 采样
     * 点名 `MainActivity.computeBitrateAtReady` 占 9%、且正落在进入动画那几帧里——
     * 4 路各一次 fd 打开就是 4 次主线程存储往返。
     *
     * 在飞标记单独用 [bitrateInFlight]，**不用 `-1L` 往 `liveBitrateBps` 里塞哨兵**：
     * 那是 `Long?` 数据字段，哨兵值将来被谁格式化了就是一个假码率。
     * 代际校验同 `loadVideos`，换会话后旧结果不回写。
     */
    internal fun computeBitrateAtReady(sourceId: String, player: ExoPlayer) {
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
            return com.paneplay.playback.LogicalTime.logicalPosition(
                runCatching { players[ri].currentPosition }.getOrDefault(0L),
                offsetsMs[referenceSource] ?: 0L,
                durationMs,
            )
        }
        // 参考路独立：换一条未独立、就绪且可播的同步路当临时锚，独立参考不再驱动逻辑轴
        (0 until players.size)
            .filter { i ->
                val sid = "video-$i"
                sid != referenceSource &&
                    !coordinator.isSourceDetached(sid) &&
                    readyStates[sid] == true &&
                    sid in playableSourceIds
            }
            .firstOrNull()
            ?.let { i ->
                return com.paneplay.playback.LogicalTime.logicalPosition(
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
    internal val StepSeekConvergeWindowMs = 1200L

    /** 最近一次轻量步进 seek 时刻 */
    internal var lastStepSeekAtMs = 0L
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

    internal fun seek(positionMs: Long) {
        seek(positionMs, isPlaying)
    }

    internal fun seek(positionMs: Long, resume: Boolean) {
        logicalPositionMs = positionMs.coerceIn(0L, durationMs.coerceAtLeast(0L))
        coordinator.seekTo(logicalPositionMs, resume = resume, nowMs = SystemClock.elapsedRealtime())
    }

    /**
     * 偏移变更分两条路：交互（用户按 ±10ms / 手输）**立即重定位**，
     * 恢复/回填（[restoreFromState] / [applySession]）**只登记**。
     */
    private fun updateOffset(sourceId: String, offsetMs: Long) {
        offsetsMs[sourceId] = offsetMs
        coordinator.setOffset(sourceId, offsetMs)
        saveSession()
    }

    /**
     * 交互式改偏移：登记 + **立即重定位该路**，让 ±10ms 一步就能看见。
     *
     * 只登记的话偏移要等 [PlaybackCoordinator.correctDrift] 生效，而它死区是 120ms ⇒
     * 单次 10ms 落在死区里、什么都不做（真机「按了没有反馈」的根因）。
     * 内部用单路轻量定位，**不影响其余路**（见 `PlaybackCoordinator.applyOffset`）。
     */
    private fun applyOffsetInteractive(sourceId: String, offsetMs: Long) {
        offsetsMs[sourceId] = offsetMs
        coordinator.applyOffset(sourceId, offsetMs, logicalPositionMs, SystemClock.elapsedRealtime())
        saveSession()
    }

    internal fun refreshReferenceTimeline() {
        if (selectedUris.isEmpty()) {
            durationMs = 0L
            return
        }
        // 身份号取自 activeIdentities（活跃序号≠身份）
        val durations = activePlayers.zip(activeIdentities).associate { (player, identity) ->
            "video-$identity" to player.duration
        }
        durationMs = ReferenceTimeline.durationMs(referenceSource, durations)
    }

    internal fun currentEvidencePositionMs(): Long =
        if (appDestination == AppDestination.INSPECT) inspectionPositionMs else logicalPositionMs

    internal fun clearInspectionEvidence() {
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
        val registry = com.paneplay.feature.compare.WorkspaceSurfaceRegistry
        val ids = registry.warmIds
        val since = registry.warmSinceMs
        if (ids.isEmpty() || since == 0L) return true
        return ids.all { (renderTrackers[it]?.lastRenderAtMs() ?: 0L) > since }
    }

    private suspend fun awaitWorkspaceWarm(tag: String) {
        com.paneplay.feature.compare.WorkspaceSurfaceRegistry.reclaimToWorkspace()
        val registry = com.paneplay.feature.compare.WorkspaceSurfaceRegistry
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

    /** 进检查页/切目标/移动冻结位置后自动提取 pair：检查方式直接生效。 */
    private fun extractInspectionPair() {
        if (isFrameOperationRunning) return
        val referenceIndex = referenceSource.substringAfterLast('-').toIntOrNull() ?: return
        val targetIndex = analysisTargetSource?.substringAfterLast('-')?.toIntOrNull() ?: return
        val positionMs = currentEvidencePositionMs()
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
                    )
                }
                if (
                    generation == mediaLoadGeneration &&
                    appDestination == AppDestination.INSPECT &&
                    inspectionPositionMs == positionMs &&
                    referenceSource == selectedReferenceSource &&
                    analysisTargetSource == selectedTargetSource
                ) {
                    frameInspectionPair = pair
                    // 提取失败不再只丢一条转瞬即逝的提示：失败态由检查页画面区常驻显示
                    // （`inspectionPair == null && !isFrameOperationRunning`）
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
        // 恢复后沿用原会话 id（见 loadVideos 里同名注释）：换视频只更新这条会话，不新建。
        currentSessionId = session.id.ifEmpty { uris.joinToString("|") { it.toString() } }
        lifecycleScope.launch {
            try {
                // 访问性检查涉及打开内容流，放 IO 线程避免主线程卡顿（ANR 风险）
                val accessible = withContext(Dispatchers.IO) {
                    uris.map { uri ->
                        runCatching { contentResolver.openInputStream(uri)?.use { } != null }.getOrDefault(false)
                    }
                }
                if (!(accessible.isNotEmpty() && accessible.all { it })) {
                    statusMessage = "视频文件无法访问，请重新选择文件后再创建对比"
                    isRestoringSession = false
                    return@launch
                }
                // 恢复起始位置必须在 loadVideos **之前**算好并传进去：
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
                                com.paneplay.playback.LogicalTime.logicalPosition(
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
                    } else {
                        null
                    }
                } else {
                    null
                }
                // 已删除槽位必须在 **loadVideos 之前**恢复：loadVideos 会按 uris.size 建播放器、
                // 清 readyStates 并派发 prepare，若此时 removedSlots 还是空，已删除的路会被当成
                // 活跃路加载一轮（白建播放器、白 prepare，且中途 ready 状态被写脏）。
                // 隐藏是临时态、不入存档 → 恢复后一律可见。
                removedSlots.value = VideoSlotPolicy.normalize(
                    removed = session.removedSlots.toSet(),
                    hidden = emptySet(),
                    count = uris.size,
                ).first
                loadVideos(
                    uris,
                    initialRoles = restoredRoles,
                    persistSession = false,
                    restore = restoreStart,
                )
                val availableSources = uris.indices.map { "video-$it" }
                sourceRoles = restoredRoles
                referenceSource = "video-${sourceRoles.indexOf(SourceRole.REF).coerceAtLeast(0)}"
                // 「视频排序」回填（必须在 loadVideos 之后：那里会清空这两个状态）。
                // 路数以本次恢复的 uris 为准，normalize 会把老存档/坏数据回落成自然顺序。
                videoNames.clear()
                videoNames.addAll(session.videoNames.take(uris.size))
                displayOrder.clear()
                displayOrder.addAll(VideoDisplayOrder.normalize(session.displayOrder, uris.size))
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
                // ROI 已整块从页面去掉（2026-10-01）：框选与清除入口都不在了，因此**不再恢复**老存档里的框
                // ——否则旧会话会画出一个清不掉的 ROI 框与「ROI 局部放大」条。会话 codec 的 roi 位置槽保留
                // （追加式演进、不删位置槽），读出即忽略。
                inspectionMode = runCatching { InspectionMode.valueOf(session.inspectionMode) }.getOrDefault(InspectionMode.SPLIT)
                // 旧存档没有本字段 → AUTO（竖屏上下、横屏左右）
                pairOrientation = PairOrientation.fromName(session.pairOrientation)
                // session.alignmentMode 是 legacy 位置槽：读出后不参与任何逻辑（对齐恒为朝高分辨率自动对齐）。
                // advancedMetricsExpanded 同理（指标区已删），保留为位置槽只为 codec 下标不错位。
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

    internal fun saveSession() {
        if (selectedUris.size < 2 || !::sessionStore.isInitialized) return
        // 会话恢复过程中禁止中途写入：部分恢复的状态覆盖磁盘完整会话
        if (isRestoringSession) return
        currentSessionName = SessionPresentation.referenceVideoName(
            selectedUris.getOrNull(referenceSource.substringAfterLast('-').toIntOrNull() ?: 0)
                ?.let(::displayNameFor),
        )
        val slots = SessionSlotBuilder.build(
            videoCount = selectedUris.size,
            playbackSpeed = playbackSpeed,
            offsetsBySlot = offsetsMs,
            volumesBySlot = sourceVolumes,
            mutedBySlot = sourceMutedSources,
            names = videoNames,
            displayOrder = displayOrder,
            removed = removedSlots.value,
        )
        sessionStore.save(
            ComparisonSession(
                // 用稳定 id（不随路数变化）：否则补路会 upsert 出第二条会话
                id = currentSessionId.ifEmpty { selectedUris.joinToString("|") { it.toString() } },
                name = currentSessionName,
                updatedAtMs = System.currentTimeMillis(),
                videoUris = selectedUris.map(Uri::toString),
                referenceSource = referenceSource,
                // 保留位置槽（codec 按索引读写，删掉会让老存档整体错位）：
                // 单路出声当前无入口，恒为「全部出声」，语义与未实现该功能一致
                audioSource = "all",
                offsetsMs = slots.offsetsMs,
                stepMs = stepMs,
                stepFrames = stepFrames,
                frameStepMode = stepMode == StepMode.FRAME,
                audioVolumePercent = audioVolumePercent,
                analysisTarget = analysisTargetSource,
                sourceRoles = sourceRoles.map(SourceRole::name),
                playbackSpeed = playbackSpeed,
                markers = markers.toList(),
                performanceOverlayEnabled = performanceOverlayEnabled,
                // `roi` 位置槽不在这里写：ROI 框选入口已移除（2026-10-01），没有可写的值。
                // codec 仍按索引原样保留该槽（`ComparisonSession.roi` 默认 null → 空串），
                // 删掉槽位会让其后字段整体左移、老存档被静默丢弃（`docs/rules-playback.md`）。
                inspectionMode = inspectionMode.name,
                pairOrientation = pairOrientation.name,
                // legacy 位置槽（codec offset+14）：只占位、读取侧不参与逻辑。
                // 写 AUTOMATIC 是现行行为的如实记录（朝高分辨率自动对齐），不再有用户档位。
                alignmentMode = AlignmentMode.AUTOMATIC.name,
                advancedMetricsExpanded = advancedMetricsExpanded,
                blinkIntervalMs = blinkIntervalMs,
                loops = loopRanges,
                muted = isMuted,
                displayMode = displayMode.name,
                sourceVolumes = slots.sourceVolumes,
                perSourceMuted = slots.perSourceMuted,
                // 每路独立速度不跨会话保留：全部按全局速度写入（字段保留兼容）
                sourceSpeeds = slots.sourceSpeeds,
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
                // 「视频排序」两字段（codec 末尾追加槽，老存档缺槽回落空表=自然顺序/未命名）。
                // 名称按**身份**写、长度为路数（含空串占位），不能只写非空的——那会让后面的名字错位。
                videoNames = slots.videoNames,
                displayOrder = slots.displayOrder,
                // 已删除的槽位（排序后写，便于比对）；隐藏不入档（临时态）
                removedSlots = slots.removedSlots,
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
     * 同一个函数里还有**同类**的第二次 binder 往返：`contentResolver.getType(uri)`。
     * 只缓存显示名后，第二次真机采样的 `mediaItemFor` 仍有 **17%** —— 剩下的就是它。
     * 所以两个事实必须成对缓存（见 [warmUriQueries]），少一个就只修掉一半。
     */
    // 必须线程安全：预热在 IO 线程写、`mediaItemFor`/`isVideoUri` 在主线程读。
    // 普通 HashMap 并发扩容会死循环（rehash 成环），这是经典事故，不是理论风险。
    // 用 synchronizedMap 而不是 ConcurrentHashMap：后者不接受 null 值，而这两个事实都允许为 null。
    internal val displayNameCache =
        java.util.Collections.synchronizedMap(HashMap<String, String?>())
    internal val resolverMimeCache =
        java.util.Collections.synchronizedMap(HashMap<String, String?>())

    private fun formatTimeMs(ms: Long): String {
        val totalSeconds = ms / 1000
        val minutes = totalSeconds / 60
        val seconds = totalSeconds % 60
        val millis = ms % 1000
        return "%02d:%02d.%03d".format(minutes, seconds, millis)
    }
}
