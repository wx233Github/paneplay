package com.paneplay.ui.theme

import androidx.compose.ui.unit.dp
import com.paneplay.playback.DecoderMode
import com.paneplay.ui.glass.GlassLevel
import com.paneplay.ui.glass.PanelGlassMode
import com.paneplay.ui.glass.SliderGlassMode
import com.paneplay.ui.glass.ToolbarGlassMode
import com.paneplay.ui.glass.TopBarGlassTuning

/*
 * 设置页入参分组（2026-12-03）。
 *
 * 原来 `SettingsScreen` 有 63 个平铺形参、`SettingsScreenArgs` 有 63 个同构字段，
 * 加一项要在签名 / Args / 转发三处各写一次。分组只解决调用侧要列 63 个名字，
 * 函数体仍按原名读（顶部本地别名）。
 */

@androidx.compose.runtime.Immutable
data class SettingsHostArgs(
    val overlayVisible: Boolean,
    val subPageHost: com.paneplay.navigation.PredictivePageBackHostState,
    val onSubPageOpenChange: (Boolean) -> Unit,
    val snackbarHostState: androidx.compose.material3.SnackbarHostState,
    val snackbarBottomOffset: androidx.compose.ui.unit.Dp = 24.dp,
    val contentBottomInset: androidx.compose.ui.unit.Dp = 0.dp,
    val predictiveBackEnabled: Boolean,
    val onPredictiveBackEnabledChange: (Boolean) -> Unit,
)

@androidx.compose.runtime.Immutable
data class SettingsMotionArgs(
    val menuMotion: com.paneplay.ui.MenuMotion = com.paneplay.ui.MenuMotion.DEFAULT,
    val onMenuMotionChange: (com.paneplay.ui.MenuMotion) -> Unit = {},
    val rememberOrientation: Boolean = true,
    val onRememberOrientationChange: (Boolean) -> Unit = {},
)

@androidx.compose.runtime.Immutable
data class SettingsPlaybackArgs(
    val decoderMode: DecoderMode,
    val onDecoderModeChange: (DecoderMode) -> Unit,
    val resumeLastState: Boolean,
    val onResumeLastStateChange: (Boolean) -> Unit,
    val screenOrientation: Int,
    val onScreenOrientationChange: (Int) -> Unit,
    val notificationsGranted: Boolean,
    val onOpenNotificationSettings: () -> Unit,
    val gestureSettings: com.paneplay.playback.GestureSettings,
    val onGestureSettingsChange: (com.paneplay.playback.GestureSettings) -> Unit,
)

@androidx.compose.runtime.Immutable
data class SettingsAppearanceArgs(
    val themeMode: ThemeMode,
    val onThemeModeChange: (ThemeMode) -> Unit,
    val toneSeed: ToneSeed,
    val onToneSeedChange: (ToneSeed) -> Unit,
    val customSeed: Int?,
    val onCustomSeedChange: (Int?) -> Unit,
    /**
     * 拖动中的即时预览：**只改内存态、不落盘**（落盘由 [onCustomSeedChange] 在停手后调）。
     * 缺省与落盘同路径（预览也落盘），生产调用点显式传「只改内存」的那个。
     */
    val onCustomSeedPreview: (Int) -> Unit = onCustomSeedChange,
    val tonePalette: List<Int>,
    val onTonePaletteChange: (List<Int>) -> Unit,
    val dynamicColor: Boolean,
    val onDynamicColorChange: (Boolean) -> Unit,
    /** 「主色调」总开关（缺省 true 以不打断既有出图/预览调用点；生产调用点显式传真实值）。 */
    val mainTone: Boolean = true,
    val onMainToneChange: (Boolean) -> Unit = {},
    val colorStyle: ColorStyle,
    val onColorStyleChange: (ColorStyle) -> Unit,
    val colorSpecVersion: ColorSpecVersion,
    val onColorSpecVersionChange: (ColorSpecVersion) -> Unit,
    val toolbarGlassMode: com.paneplay.ui.glass.ToolbarGlassMode,
    val onToolbarGlassModeChange: (com.paneplay.ui.glass.ToolbarGlassMode) -> Unit,
    val panelGlassMode: com.paneplay.ui.glass.PanelGlassMode,
    val onPanelGlassModeChange: (com.paneplay.ui.glass.PanelGlassMode) -> Unit,
    val sliderGlassMode: com.paneplay.ui.glass.SliderGlassMode,
    val onSliderGlassModeChange: (com.paneplay.ui.glass.SliderGlassMode) -> Unit,
    val bottomBarStyle: com.paneplay.ui.glass.BottomBarStyle,
    val onBottomBarStyleChange: (com.paneplay.ui.glass.BottomBarStyle) -> Unit,
    val glassLevel: GlassLevel,
    val onGlassLevelChange: (GlassLevel) -> Unit,
    val glassOverrideEnabled: Boolean,
    val onGlassOverrideEnabledChange: (Boolean) -> Unit,
    val topBarBlur: Boolean,
    val onTopBarBlurChange: (Boolean) -> Unit,
    val topBarGlassMode: com.paneplay.ui.glass.ToolbarGlassMode = com.paneplay.ui.glass.ToolbarGlassMode.DEFAULT,
    val topBarTuning: com.paneplay.ui.glass.TopBarGlassTuning = com.paneplay.ui.glass.TopBarGlassTuning.Default,
)

@androidx.compose.runtime.Immutable
data class SettingsLibraryArgs(
    val onOpenToolbarEditor: () -> Unit,
    val onOpenScope: () -> Unit,
    val onManageFolders: () -> Unit,
    /** 是否已获「所有文件访问」；未获时媒体库组末条显示「允许所有文件访问」入口。
     *  默认 true 只为不打断既有出图/预览调用点（生产调用点 MainActivity 显式传真实值）。 */
    val allFilesAccess: Boolean = true,
    /** 跳系统设置「所有文件访问」页。默认空实现同理由。 */
    val onRequestAllFilesAccess: () -> Unit = {},
)

@androidx.compose.runtime.Immutable
data class SettingsDiagnosticsArgs(
    val crashReportAvailable: Boolean,
    val onExportCrashReport: () -> Unit,
    val onExportRuntimeLog: () -> Unit,
    val onExportThumbnailDiagnostic: () -> Unit,
    val exportInFlight: Boolean,
    val crashReportTargetPath: String,
    val exportFeedback: String?,
    val onDismissExportFeedback: () -> Unit,
)

/** 更新检查状态（关于页展示用）。 */
sealed interface UpdateStatus {
    data object Idle : UpdateStatus

    data object Checking : UpdateStatus

    data class UpToDate(
        val tag: String
    ) : UpdateStatus

    data class Available(
        val info: com.paneplay.update.UpdateInfo
    ) : UpdateStatus

    data class Failed(
        val message: String
    ) : UpdateStatus

    /** 下载中：带已下载/总字节，供抽屉显示进度条与百分比（无法拿到总大小时 total=0）。 */
    data class Downloading(
        val downloaded: Long = 0L,
        val total: Long = 0L,
    ) : UpdateStatus

    /** 下载完成、等待用户点「完成」拉起系统安装器。 */
    data class Ready(
        val info: com.paneplay.update.UpdateInfo,
        val file: java.io.File,
        val sizeBytes: Long,
    ) : UpdateStatus
}

/**
 * 关于页入参：更新通道 / 自动检查 / 检查状态与回调。
 * 版本、架构、安卓版本在 Section 内部读系统值（Build / buildVariantLabel）。
 */
@androidx.compose.runtime.Immutable
data class SettingsAboutArgs(
    val updateChannel: com.paneplay.update.UpdateChannel = com.paneplay.update.UpdateChannel.STABLE,
    val onUpdateChannelChange: (com.paneplay.update.UpdateChannel) -> Unit = {},
    val autoCheckUpdates: Boolean = true,
    val onAutoCheckUpdatesChange: (Boolean) -> Unit = {},
    val updateStatus: UpdateStatus = UpdateStatus.Idle,
    val onCheckUpdate: () -> Unit = {},
    /** 已有更新/正在下载/已下载时，点行打开底部抽屉（不重新检查）。 */
    val onShowUpdateSheet: () -> Unit = {},
    val onDownloadAndInstall: (com.paneplay.update.UpdateInfo) -> Unit = {},
    val onOpenGitHub: () -> Unit = {},
    val onExportRuntimeLog: () -> Unit = {},
)
