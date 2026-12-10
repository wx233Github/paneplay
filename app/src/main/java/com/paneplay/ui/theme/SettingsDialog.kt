package com.paneplay.ui.theme

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.outlined.Animation
import androidx.compose.material.icons.outlined.BlurOn
import androidx.compose.material.icons.outlined.Brightness6
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.DashboardCustomize
import androidx.compose.material.icons.outlined.DoubleArrow
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.LinearScale
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.ScreenRotation
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.outlined.Undo
import androidx.compose.material.icons.outlined.ViewDay
import androidx.compose.material.icons.outlined.ViewSidebar
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material.icons.outlined.WebAsset
import androidx.compose.material.icons.outlined.ZoomOutMap
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.paneplay.BuildConfig
import com.paneplay.R
import com.paneplay.diagnostics.RuntimeLog
import com.paneplay.feature.compare.TopBarGlassHeight
import com.paneplay.feature.compare.rememberTopBarBackdrop
import com.paneplay.feature.compare.toBottomBarStyle
import com.paneplay.feature.compare.toGlassLevel
import com.paneplay.feature.compare.toPanelGlassMode
import com.paneplay.feature.compare.toSliderGlassMode
import com.paneplay.feature.compare.toToolbarGlassMode
import com.paneplay.feature.compare.topBarGlassRecorder
import com.paneplay.playback.DecoderMode
import com.paneplay.ui.AppDropdownMenu
import com.paneplay.ui.glass.GlassLevel
import com.paneplay.ui.glass.PageTopBarBand
import com.paneplay.ui.glass.PanelGlassMode
import com.paneplay.ui.glass.SliderGlassMode
import com.paneplay.ui.glass.ToolbarGlassMode
import com.paneplay.ui.glass.TopBarGlassTuning
import kotlinx.coroutines.launch

/** 「记住旋转方向」等开关的空回调占位（用顶层常量而非内联 `{}`，避免源码级门解析播放段体时被花括号扰乱）。 */
private val noopBooleanChange: (Boolean) -> Unit = {}

/**
 * 设置弹窗是否打开（全局可见的最小状态）。
 *
 * 为什么需要它：位置轮询每 50ms 回写一次逻辑位置，会触发读该 state 的整页重组
 * （仓库已记录的面板掉帧主驱动），所以重浮层打开时要降到 250ms；但控制面板的开关
 * 在 MainActivity 手里，设置弹窗的开关却是各页面私有的 `remember`，主循环看不到，
 * 真机日志里设置页滑动段与面板段同一批热点。这里由弹窗内容自己登记开合，
 * 两个宿主页（项目库 / 对比页）共用同一份实现，弹窗关闭自动撤销。
 *
 * 登记点必须在**弹窗最外层**（导航首页/二级页的共同父级）：挂到某一页上时，
 * 切页会把整段降频一起撤销。
 */

/**
 * 版本行：带上构建变体与构建时刻。
 *
 * 为什么必须显示它：`quick`（debuggable）与 `perf`（非 debuggable）外观、versionCode
 * 完全一致，但界面响应差 2~4 倍。不看变体就分不清手上是哪个包，性能结论会错到
 * 「拿 debug 包判卡顿」那种程度（本项目真踩过）。
 *
 * 构建时刻读 `R.string.build_stamp`（`generateBuildStamp` 每次构建重写），
 * 不走 `BuildConfig`：配置缓存会把它冻在配置阶段（见 app/build.gradle.kts 末尾说明）。
 */
@Composable
fun buildVariantLabel(): String {
    // 内部版本号 = 短提交 + 提交时间：排障时一眼看出「装的是哪个包」。
    // 之前只能靠包文件时间戳猜，来回确认了三轮都没落地。
    val build = listOf(BuildConfig.GIT_HASH, BuildConfig.GIT_TIME)
        .filter { it.isNotBlank() }
        .joinToString(" ")
    // 构建时刻：提交号随提交固定，未提交的两次出包版本行一模一样，排障时分不清装的是哪一个。
    val stamp = stringResource(R.string.build_stamp)
    val stampSuffix = if (stamp.isBlank()) "" else " · 包 $stamp"
    val suffix = if (build.isEmpty()) "" else " · $build"
    return BuildConfig.VERSION_NAME + " · " + BuildConfig.BUILD_TYPE + suffix + stampSuffix
}

/** 设置分组：首页一张导航卡 = 一个二级页。顺序即首页顺序。 */
enum class SettingsGroup(
    val title: String,
    val summary: String,
    val icon: ImageVector
) {
    PLAYBACK("播放", "解码与播放控制", Icons.Default.PlayArrow),

    LIBRARY("媒体库", "扫描并管理你的视频", Icons.Default.VideoLibrary),

    // 2026-12-08 用户要求副标题改成「一句话概括」，不再罗列设置项名。
    APPEARANCE("外观", "根据你的喜好调整外观", Icons.Default.Palette),
    GESTURES("手势", "播放页的触摸操作", Icons.Default.TouchApp),
    DIAGNOSTICS("诊断", "崩溃报告与运行日志", Icons.Default.BugReport),
    ABOUT("关于", "版本、支持与鸣谢", Icons.Default.Info),
}

/**
 * 设置**整屏页**（首页 = 分类列表 → 二级页），项目库与播放器共用的唯一设置实现。
 *
 * 形态（2026-09-14 二次改造）：官方 [Android 设置指引](https://developer.android.com/design/ui/mobile/guides/patterns/settings)
 * 明确「15 项以上要收进二级页」「用容器分组而不是靠留白分隔」，AOSP 指引则写明
 * 「字段多时用 **full-screen dialog**」——所以这不是「弹窗调大」，是**整屏页面**：
 * 铺满全屏、顶部 `TopAppBar`（首页 =「设置」+ 关闭；二级页 =「← 组名」）、
 * 内容在宽屏上限宽居中（官方：「不要让单栏设置项拉满全宽」）。
 * 不要退回 520dp 浮层：20 项设置塞进浮层必然要滚动 + 底部固定按钮，是两层壳。
 *
 * 形态 2026-09-14 按参考图重做：导航首页 → 二级页；组内容装在 `surfaceContainerHigh`
 * 圆角卡里（原先是无框小标题靠留白分段）。当时外壳：520dp 宽度上限、88dvh 内滚（**现已改整屏页**，见上方 ）、
 * `shapes.extraLarge` 圆角、底部固定「完成」。
 *
 * **手势分组原先「默认收起」是被删掉的**：那把长内容压进单页的权宜之计；二级页本身就是
 * 收纳层，再套一层折叠是两层抽屉，所以 `gesturesExpanded` 及其动画一并删除（设置项一项不少）。
 *
 * 参数表是这个页面与 `MainActivity` 之间的完整契约，**注释已压缩**：每项归属哪个二级页
 * 见 `SettingsGroup`，逐项含义见各 Section 实现（`PlaybackSection`/`AppearanceSection`/
 * `GesturesSection`/`DiagnosticsSection`/`AboutSection`），不要在这里再抄一遍。
 * 宿主调用点：`HomeScreen:191`、`CompareScreen:1050`。
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    host: SettingsHostArgs,
    motion: SettingsMotionArgs,
    playback: SettingsPlaybackArgs,
    appearance: SettingsAppearanceArgs,
    library: SettingsLibraryArgs,
    diagnostics: SettingsDiagnosticsArgs,
    about: SettingsAboutArgs = SettingsAboutArgs(),
) {
    val overlayVisible = host.overlayVisible
    val subPageHost = host.subPageHost
    val onSubPageOpenChange = host.onSubPageOpenChange
    val snackbarHostState = host.snackbarHostState
    val snackbarBottomOffset = host.snackbarBottomOffset
    val contentBottomInset = host.contentBottomInset
    val predictiveBackEnabled = host.predictiveBackEnabled
    val onPredictiveBackEnabledChange = host.onPredictiveBackEnabledChange
    val menuMotion = motion.menuMotion
    val onMenuMotionChange = motion.onMenuMotionChange
    val rememberOrientation = motion.rememberOrientation
    val onRememberOrientationChange = motion.onRememberOrientationChange
    val decoderMode = playback.decoderMode
    val onDecoderModeChange = playback.onDecoderModeChange
    val resumeLastState = playback.resumeLastState
    val onResumeLastStateChange = playback.onResumeLastStateChange
    val screenOrientation = playback.screenOrientation
    val onScreenOrientationChange = playback.onScreenOrientationChange
    val notificationsGranted = playback.notificationsGranted
    val onOpenNotificationSettings = playback.onOpenNotificationSettings
    val gestureSettings = playback.gestureSettings
    val onGestureSettingsChange = playback.onGestureSettingsChange
    val themeMode = appearance.themeMode
    val onThemeModeChange = appearance.onThemeModeChange
    val toneSeed = appearance.toneSeed
    val onToneSeedChange = appearance.onToneSeedChange
    val customSeed = appearance.customSeed
    val onCustomSeedChange = appearance.onCustomSeedChange
    val onCustomSeedPreview = appearance.onCustomSeedPreview
    val tonePalette = appearance.tonePalette
    val onTonePaletteChange = appearance.onTonePaletteChange
    val dynamicColor = appearance.dynamicColor
    val onDynamicColorChange = appearance.onDynamicColorChange
    val mainTone = appearance.mainTone
    val onMainToneChange = appearance.onMainToneChange
    val colorStyle = appearance.colorStyle
    val onColorStyleChange = appearance.onColorStyleChange
    val colorSpecVersion = appearance.colorSpecVersion
    val onColorSpecVersionChange = appearance.onColorSpecVersionChange
    val toolbarGlassMode = appearance.toolbarGlassMode
    val onToolbarGlassModeChange = appearance.onToolbarGlassModeChange
    val panelGlassMode = appearance.panelGlassMode
    val onPanelGlassModeChange = appearance.onPanelGlassModeChange
    val sliderGlassMode = appearance.sliderGlassMode
    val onSliderGlassModeChange = appearance.onSliderGlassModeChange
    val bottomBarStyle = appearance.bottomBarStyle
    val onBottomBarStyleChange = appearance.onBottomBarStyleChange
    val glassLevel = appearance.glassLevel
    val onGlassLevelChange = appearance.onGlassLevelChange
    val glassOverrideEnabled = appearance.glassOverrideEnabled
    val onGlassOverrideEnabledChange = appearance.onGlassOverrideEnabledChange
    val topBarBlur = appearance.topBarBlur
    val onTopBarBlurChange = appearance.onTopBarBlurChange
    val topBarGlassMode = appearance.topBarGlassMode
    val topBarTuning = appearance.topBarTuning
    val onOpenToolbarEditor = library.onOpenToolbarEditor
    val onOpenScope = library.onOpenScope
    val onManageFolders = library.onManageFolders
    val allFilesAccess = library.allFilesAccess
    val onRequestAllFilesAccess = library.onRequestAllFilesAccess
    val crashReportAvailable = diagnostics.crashReportAvailable
    val onExportCrashReport = diagnostics.onExportCrashReport
    val onExportRuntimeLog = diagnostics.onExportRuntimeLog
    val onExportThumbnailDiagnostic = diagnostics.onExportThumbnailDiagnostic
    val exportInFlight = diagnostics.exportInFlight
    val crashReportTargetPath = diagnostics.crashReportTargetPath
    val exportFeedback = diagnostics.exportFeedback
    val onDismissExportFeedback = diagnostics.onDismissExportFeedback

    // 位置回写降频**不在这里做**：判据归 `playback.PositionPollPolicy`，调用方传 `settingsOpen`
    // 布尔量。历史上这里写过 `SettingsVisibility.isOpen = true`（组合即改另一个 module 的调度频率），
    // 2026-12-03 移除——组合动作不该有跨 module 的副作用。
    // 运行日志手动开关：不持久化；导出成功后 MainActivity 置 enabled=false，
    // exportFeedback 变化时回读同步开关状态
    var recording by remember { mutableStateOf(RuntimeLog.enabled) }
    // 用 updateRecording 而不是直接赋值：开关要持久化，否则冷启动那几百毫秒采不到（启动期闪一下这类问题）
    LaunchedEffect(recording) { RuntimeLog.updateRecording(recording) }
    LaunchedEffect(exportFeedback) { recording = RuntimeLog.enabled }

    // 轻提示宿主：诊断页「开始记录」这类只告知一句的反馈走它（不用弹窗打断）。
    // 必须提升到这一层——宿主是 `SettingsLayer` 的 Scaffold，而产生方在二级页内部。
    var currentGroup by remember { mutableStateOf<SettingsGroup?>(null) }

    // 每次**打开**设置都回到首页：这个覆盖层的首页层是常驻组合的（二级页叠在它之上），
    // `currentGroup` 又是 `remember` —— 不重置的话「上次停在哪个二级页」会被带到下一次打开，
    // 用户视角就是「点设置却跳到了别的页」。
    LaunchedEffect(overlayVisible) {
        if (overlayVisible) currentGroup = null
    }
    // 二级页开合上报给宿主：底栏靠它决定「进度归零后节点还留不留」（alpha 不管命中）。
    LaunchedEffect(currentGroup != null) { onSubPageOpenChange(currentGroup != null) }
    // ── 二级页：由容器统一接管（底页 = 设置首页）────────────────────────────────
    // 返回手势、底页补位、层间压暗、前景离场变换都收在 `PredictivePageBackHost` 里。
    // 这里**不再**自己注册 BackHandler/PredictiveBackHandler，也不再自己算 scrim 与位移：
    // 三处各写一份正是「同一个返回，三页三个观感」的成因（真机 2026-10-27/28 连报）。
    // 状态由宿主传入（见形参 `subPageHost`）：底栏要跟这条进度同步淡出。
    com.paneplay.navigation.PredictivePageBackHost(
        active = currentGroup != null,
        predictiveEnabled = predictiveBackEnabled,
        onDismiss = { currentGroup = null },
        name = "settings-subpage",
        state = subPageHost,
        backdrop = {
            SettingsLayer(
                contentBottomInset = contentBottomInset,
                title = "设置",
                topBarGlassMode = topBarGlassMode,
                topBarTuning = topBarTuning,
            ) {
                SettingsHome(onOpen = { currentGroup = it })
            }
        },
        content = { closeAnimated ->
            currentGroup?.let { group ->
                SettingsLayer(
                    contentBottomInset = contentBottomInset,
                    title = group.title,
                    topBarGlassMode = topBarGlassMode,
                    topBarTuning = topBarTuning,
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    iconDescription = "返回设置",
                    onIconClick = closeAnimated,
                    // 顶层要吞掉落在空白处的点击：底层的首页卡片就在同一位置，
                    // 不吞就会「点子页的空白 → 打开了另一个设置组」。
                    // 只消费「纯点击」的抬起事件、不消费 DOWN：detectTapGestures 会抢下 DOWN，
                    // 让垂直滚动拿不到手势（外观/关于页要滑好几次才动）。
                    modifier = Modifier.swallowBlankTaps(),
                ) {
                    SettingsSubPage(
                        group = group,
                        menuMotion = menuMotion,
                        onMenuMotionChange = onMenuMotionChange,
                        onOpenToolbarEditor = onOpenToolbarEditor,
                        onOpenScope = onOpenScope,
                        onManageFolders = onManageFolders,
                        allFilesAccess = allFilesAccess,
                        onRequestAllFilesAccess = onRequestAllFilesAccess,
                        decoderMode = decoderMode,
                        onDecoderModeChange = onDecoderModeChange,
                        resumeLastState = resumeLastState,
                        onResumeLastStateChange = onResumeLastStateChange,
                        rememberOrientation = rememberOrientation,
                        onRememberOrientationChange = onRememberOrientationChange,
                        notificationsGranted = notificationsGranted,
                        onOpenNotificationSettings = onOpenNotificationSettings,
                        predictiveBackEnabled = predictiveBackEnabled,
                        onPredictiveBackEnabledChange = onPredictiveBackEnabledChange,
                        themeMode = themeMode,
                        onThemeModeChange = onThemeModeChange,
                        toneSeed = toneSeed,
                        onToneSeedChange = onToneSeedChange,
                        customSeed = customSeed,
                        onCustomSeedChange = onCustomSeedChange,
                        onCustomSeedPreview = onCustomSeedPreview,
                        tonePalette = tonePalette,
                        onTonePaletteChange = onTonePaletteChange,
                        screenOrientation = screenOrientation,
                        onScreenOrientationChange = onScreenOrientationChange,
                        toolbarGlassMode = toolbarGlassMode,
                        onToolbarGlassModeChange = onToolbarGlassModeChange,
                        panelGlassMode = panelGlassMode,
                        onPanelGlassModeChange = onPanelGlassModeChange,
                        sliderGlassMode = sliderGlassMode,
                        onSliderGlassModeChange = onSliderGlassModeChange,
                        bottomBarStyle = bottomBarStyle,
                        onBottomBarStyleChange = onBottomBarStyleChange,
                        glassLevel = glassLevel,
                        onGlassLevelChange = onGlassLevelChange,
                        glassOverrideEnabled = glassOverrideEnabled,
                        onGlassOverrideEnabledChange = onGlassOverrideEnabledChange,
                        topBarBlur = topBarBlur,
                        onTopBarBlurChange = onTopBarBlurChange,
                        gestureSettings = gestureSettings,
                        onGestureSettingsChange = onGestureSettingsChange,
                        dynamicColor = dynamicColor,
                        onDynamicColorChange = onDynamicColorChange,
                        mainTone = mainTone,
                        onMainToneChange = onMainToneChange,
                        colorStyle = colorStyle,
                        onColorStyleChange = onColorStyleChange,
                        colorSpecVersion = colorSpecVersion,
                        onColorSpecVersionChange = onColorSpecVersionChange,
                        crashReportAvailable = crashReportAvailable,
                        onExportCrashReport = onExportCrashReport,
                        onExportRuntimeLog = onExportRuntimeLog,
                        onExportThumbnailDiagnostic = onExportThumbnailDiagnostic,
                        exportInFlight = exportInFlight,
                        recording = recording,
                        onRecordingChange = { recording = it },
                        snackbarHostState = snackbarHostState,
                        crashReportTargetPath = crashReportTargetPath,
                        about = about,
                    )
                }
            }
        },
    )

    if (exportFeedback != null) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = onDismissExportFeedback,
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = onDismissExportFeedback) {
                    Text("好")
                }
            },
            title = { Text("导出完成") },
            text = {
                Text(exportFeedback, style = MaterialTheme.typography.bodyMedium)
            },
        )
    }
}

/**
 * 设置页的一层（整屏）：玻璃带子上的页头 + 限宽居中的可滚动内容。
 *
 * 2026-11-17 起页头不再自己拼 `TopAppBar` 的默认外壳，而是走 [PageTopBarBand]：
 * 设置首页、设置二级页、全部会话三处必须共用同一条带子（同一档位、同一组九维参数、
 * 同一套软边与采样层），否则就是用户报的「设置子页顶栏没有模糊、全部会话有下分割线」。
 *
 * 带子画在**每一层内部**（跟着 `PredictivePageBackHost` 的层走）：提到最外层时二级页滑出
 * 会出现「内容走了、带子不动」的割裂。
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun SettingsLayer(
    title: String,
    /** 顶栏左侧图标；**首页不画**（设置改成底栏目的地后不再有「关闭设置」的 ×），二级页画「←」。 */
    icon: ImageVector? = null,
    iconDescription: String = "",
    onIconClick: () -> Unit = {},
    modifier: Modifier = Modifier,
    /** 轻提示宿主（「开始记录」这类只告知一句的反馈走这里，不用弹窗）。 */
    snackbarHost: @Composable () -> Unit = {},
    /** 悬浮底栏的内容底部预留（见 [SettingsScreen] 的同名参数说明）。 */
    contentBottomInset: androidx.compose.ui.unit.Dp = 0.dp,
    /** 顶栏玻璃档与九维参数：与首页 / 全部会话同源，见 [SettingsScreen] 的同名参数。 */
    topBarGlassMode: com.paneplay.ui.glass.ToolbarGlassMode =
        com.paneplay.ui.glass.ToolbarGlassMode.DEFAULT,
    topBarTuning: com.paneplay.ui.glass.TopBarGlassTuning =
        com.paneplay.ui.glass.TopBarGlassTuning.Default,
    content: @Composable () -> Unit,
) {
    // 设置页在 pager 的 page content 里，拿不到首页读到的 `hostStatusBarInset`，自己读一次。
    val statusBarInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    // 采样层挂在内容上、带子画在它上面：内容从玻璃底下穿过去才有东西可糊。
    val bandBackdrop = rememberTopBarBackdrop(topBarGlassMode)
    // 「乙 滚动感知」：静止在顶部时页头没有带子，内容滚到它下面才淡入（纪律与首页 `topBarSurfaceAlpha` 一致）。
    // 设置页此前把内容整体 `padding(top=带高)` 顶到带子下方 → 采样层只采到纯背景，玻璃永远糊不到东西，
    // 用户 2026-11-17 报的「设置子页顶栏没有模糊 / 顶部一条主色泛光」根因都在这里。
    var topBarScrollPx by remember { mutableStateOf(0f) }
    val topBarSurfaceAlpha by animateFloatAsState(
        targetValue = 1f, // 恒不透明：设置页内容会快速穿过带子，滚动淡入的空窗会让标题透出（用户 2026-11-24 报，模糊档同样存在）
        animationSpec = tween(180),
        label = "settingsTopBarSurfaceAlpha",
    )
    val topBarScrollConnection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                // 手指上拖 = 内容上移（available.y < 0）→ 累计滚动深度；往回拖按反方向回收。
                topBarScrollPx = (topBarScrollPx - available.y).coerceAtLeast(0f)
                return Offset.Zero
            }
        }
    }
    // 取证（2026-12-10）：整窗带子「顶部透字」需要判定带子是不是从 y=0 铺起、statusBarInset 是不是 0。
    // 只在首次布局记一行，不消费事件、不改布局。
    val topBandLogged = remember { mutableStateOf(false) }
    Box(modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .nestedScroll(topBarScrollConnection)
                .topBarGlassRecorder(topBarGlassMode, bandBackdrop),
        ) {
            Scaffold(
                // 顶边由带子让（下面内容用首段 Spacer 让出）。
                containerColor = MaterialTheme.colorScheme.background,
                // 底边自己让：本页铺到窗口底（宿主 pager 不再替它让导航条，见 `HomeScreen`
                // 外层 Box 的注释），`containerColor` 铺满整页、只有滚动内容停在小白条之上。
                // 这样二级页返回的圆角裁剪（`PredictivePageBackHost` 前景页边界）才包住小白条
                // （用户 2026-12-08 报「返回的圆角没有包含小白条区域」）。
                contentWindowInsets = WindowInsets.navigationBars,
                snackbarHost = snackbarHost,
                topBar = {},
            ) { insets ->
                // 宽屏限宽居中：官方「不要让单栏设置项拉满全宽」；竖屏不足 640 自然回退原宽
                Row(
                    Modifier
                        .fillMaxSize()
                        .padding(insets),
                    horizontalArrangement = Arrangement.Center,
                ) {
                    val subpageScrollState = rememberScrollState()
                    Column(
                        Modifier
                            .fillMaxHeight()
                            .width((LocalConfiguration.current.screenWidthDp - 24).dp.coerceAtMost(640.dp))
                            .then(com.paneplay.diagnostics.rememberScrollProbe(title, subpageScrollState))
                            .verticalScroll(subpageScrollState)
                            // 顶部让位放在**滚动内容里**（首段 Spacer）：静止时让开带子、滚动后内容钻到带子下面，
                            // 采样层才采得到东西。底部让位同理不占布局位，避免滚到底被悬浮胶囊压住。
                            .padding(bottom = contentBottomInset),
                    ) {
                        Spacer(Modifier.height(TopBarGlassHeight + statusBarInset))
                        content()
                        Spacer(Modifier.height(24.dp))
                    }
                }
            }
        }
        com.paneplay.ui.glass.PageTopBarBand(
            mode = topBarGlassMode,
            backdrop = bandBackdrop,
            tuning = topBarTuning,
            statusBarInset = statusBarInset,
            surfaceAlpha = topBarSurfaceAlpha,
            modifier = Modifier.onGloballyPositioned { coords ->
                if (!topBandLogged.value) {
                    topBandLogged.value = true
                    RuntimeLog.log(
                        "topband: insetDp=${statusBarInset.value} " +
                            "y=${coords.positionInRoot().y} h=${coords.size.height}",
                    )
                }
            },
        ) { barModifier ->
            TopAppBar(
                modifier = barModifier,
                // 玻璃已铺到屏幕顶，窗口 inset 由带子给，`TopAppBar` 自己不再吃。
                // 字重不在这里定：`Type.kt` 是唯一真源，titleLarge = 22sp/Bold。
                title = { Text(title) },
                navigationIcon = {
                    if (icon != null) {
                        IconButton(onClick = onIconClick) {
                            Icon(icon, iconDescription, modifier = Modifier.size(20.dp))
                        }
                    }
                },
                windowInsets = WindowInsets(0, 0, 0, 0),
                colors = androidx.compose.material3.TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                ),
            )
        }
    }
}

/** 设置首页：一段一类的分段列表，整段可点。标题在顶栏，页内不再重复。 */
@Composable
private fun SettingsHome(onOpen: (SettingsGroup) -> Unit) {
    // 必须走 SettingsSegmentColumn（带 3dp 段间距）：直接塞进普通 Column 时段与段相连，
    // 只有相邻边界抗锯齿的一线浅色，看起来仍是一整块——「首末大圆角、中间小圆角」就白做了
    Column(Modifier.padding(top = 8.dp)) {
        SettingsSegmentColumn {
            SettingsGroup.entries.forEachIndexed { index, group ->
                SettingsSegment(index = index, count = SettingsGroup.entries.size, onClick = { onOpen(group) }) {
                    // 内边距与图标间距全抄参考实现（icon 24dp / Spacer 20dp / arrow 20dp），
                    // 标题用 bodyLarge（不是 titleMedium）——参考图里卡片标题与开关行标题同级。
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            group.icon,
                            null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(24.dp),
                        )
                        Spacer(Modifier.width(20.dp))
                        Column(Modifier.weight(1f)) {
                            Text(group.title, style = ListRowTitleTextStyle)
                            Text(
                                group.summary,
                                style = ListRowSubtitleTextStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        SettingsRowChevron()
                    }
                }
            }
        }
    }
}

/** 二级页：返回行 + 该组内容（内容装在卡片里）。 */
@Composable
private fun SettingsSubPage(
    group: SettingsGroup,
    /** 菜单动效档位（外观页分组用）。不可给默认值：漏传必须编译失败 */
    menuMotion: com.paneplay.ui.MenuMotion,
    onMenuMotionChange: (com.paneplay.ui.MenuMotion) -> Unit,
    onOpenToolbarEditor: () -> Unit,
    onOpenScope: () -> Unit,
    onManageFolders: () -> Unit,
    allFilesAccess: Boolean,
    onRequestAllFilesAccess: () -> Unit,
    decoderMode: DecoderMode,
    onDecoderModeChange: (DecoderMode) -> Unit,
    resumeLastState: Boolean,
    onResumeLastStateChange: (Boolean) -> Unit,
    /** 记住旋转方向开关（用户 2026-11-22）。带默认值只为不打断既有测试出图调用点，生产调用点显式传。 */
    rememberOrientation: Boolean = true,
    onRememberOrientationChange: (Boolean) -> Unit = noopBooleanChange,
    /** 后台播放通知权限是否已开启（Android 13+ 才有这条运行时权限）。不可给默认值：漏传必须编译失败 */
    notificationsGranted: Boolean,
    /** 打开系统设置的本应用通知页。不可给默认值：漏传必须编译失败 */
    onOpenNotificationSettings: () -> Unit,
    predictiveBackEnabled: Boolean,
    onPredictiveBackEnabledChange: (Boolean) -> Unit,
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
    toneSeed: ToneSeed,
    onToneSeedChange: (ToneSeed) -> Unit,
    customSeed: Int?,
    onCustomSeedChange: (Int?) -> Unit,
    /** 拖动中的即时预览：只改内存态、不落盘。 */
    onCustomSeedPreview: (Int) -> Unit,
    tonePalette: List<Int>,
    onTonePaletteChange: (List<Int>) -> Unit,
    screenOrientation: Int,
    onScreenOrientationChange: (Int) -> Unit,
    toolbarGlassMode: com.paneplay.ui.glass.ToolbarGlassMode,
    onToolbarGlassModeChange: (com.paneplay.ui.glass.ToolbarGlassMode) -> Unit,
    /** 控制面板玻璃（外观页，**独立于工具栏档位**）。不可给默认值：漏传必须编译失败 */
    panelGlassMode: com.paneplay.ui.glass.PanelGlassMode,
    onPanelGlassModeChange: (com.paneplay.ui.glass.PanelGlassMode) -> Unit,
    sliderGlassMode: com.paneplay.ui.glass.SliderGlassMode,
    onSliderGlassModeChange: (com.paneplay.ui.glass.SliderGlassMode) -> Unit,
    /** 首页底栏观感（MD3 或两档胶囊玻璃）。不可给默认值：漏传必须编译失败 */
    bottomBarStyle: com.paneplay.ui.glass.BottomBarStyle,
    onBottomBarStyleChange: (com.paneplay.ui.glass.BottomBarStyle) -> Unit,
    /**
     * 玻璃质感**总档**：四处（工具栏 / 面板 / 滑块条 / 底栏）一次改齐。
     * 不可给默认值：漏传必须编译失败。
     */
    glassLevel: GlassLevel,
    onGlassLevelChange: (GlassLevel) -> Unit,
    /**
     * 「按位置覆盖」：为真时四处可以各自不同（四个细分行才显示），为假时四处跟随 [glassLevel]。
     * 不可给默认值：漏传必须编译失败。
     */
    glassOverrideEnabled: Boolean,
    onGlassOverrideEnabledChange: (Boolean) -> Unit,
    /** 顶栏模糊（2026-11-15 起只有一个开关）：开 = 采样模糊 + 软边，关 = 不透明底。 */
    topBarBlur: Boolean,
    onTopBarBlurChange: (Boolean) -> Unit,
    gestureSettings: com.paneplay.playback.GestureSettings,
    onGestureSettingsChange: (com.paneplay.playback.GestureSettings) -> Unit,
    dynamicColor: Boolean,
    onDynamicColorChange: (Boolean) -> Unit,
    mainTone: Boolean,
    onMainToneChange: (Boolean) -> Unit,
    colorStyle: ColorStyle,
    onColorStyleChange: (ColorStyle) -> Unit,
    colorSpecVersion: ColorSpecVersion,
    onColorSpecVersionChange: (ColorSpecVersion) -> Unit,
    crashReportAvailable: Boolean,
    onExportCrashReport: () -> Unit,
    onExportRuntimeLog: () -> Unit,
    onExportThumbnailDiagnostic: () -> Unit,
    exportInFlight: Boolean,
    recording: Boolean,
    onRecordingChange: (Boolean) -> Unit,
    snackbarHostState: androidx.compose.material3.SnackbarHostState,
    crashReportTargetPath: String,
    about: SettingsAboutArgs,
) {
    Column(Modifier.padding(top = 8.dp)) {
        when (group) {
            SettingsGroup.PLAYBACK -> PlaybackSection(
                decoderMode, onDecoderModeChange,
                resumeLastState, onResumeLastStateChange,
                rememberOrientation, onRememberOrientationChange,
                notificationsGranted, onOpenNotificationSettings,
            )
            SettingsGroup.LIBRARY -> LibrarySection(
                onOpenScope = onOpenScope,
                onManageFolders = onManageFolders,
                allFilesAccess = allFilesAccess,
                onRequestAllFilesAccess = onRequestAllFilesAccess,
            )
            SettingsGroup.APPEARANCE -> AppearanceSection(
                menuMotion = menuMotion,
                onMenuMotionChange = onMenuMotionChange,
                themeMode = themeMode, onThemeModeChange = onThemeModeChange,
                toneSeed, onToneSeedChange, customSeed, onCustomSeedChange,
                onCustomSeedPreview,
                tonePalette, onTonePaletteChange,
                screenOrientation, onScreenOrientationChange,
                toolbarGlassMode, onToolbarGlassModeChange,
                panelGlassMode, onPanelGlassModeChange,
                sliderGlassMode, onSliderGlassModeChange,
                bottomBarStyle, onBottomBarStyleChange,
                glassLevel, onGlassLevelChange,
                glassOverrideEnabled, onGlassOverrideEnabledChange,
                topBarBlur, onTopBarBlurChange,
                onOpenToolbarEditor = onOpenToolbarEditor,
                dynamicColor = dynamicColor, onDynamicColorChange = onDynamicColorChange,
                mainTone = mainTone, onMainToneChange = onMainToneChange,
                colorStyle = colorStyle, onColorStyleChange = onColorStyleChange,
                colorSpecVersion = colorSpecVersion,
                onColorSpecVersionChange = onColorSpecVersionChange,
            )
            SettingsGroup.GESTURES -> GesturesSection(
                gestureSettings, onGestureSettingsChange,
                predictiveBackEnabled, onPredictiveBackEnabledChange,
            )
            SettingsGroup.DIAGNOSTICS -> DiagnosticsSection(
                crashReportAvailable, onExportCrashReport, onExportRuntimeLog,
                onExportThumbnailDiagnostic,
                exportInFlight, recording, onRecordingChange,
                snackbarHostState = snackbarHostState,
                crashReportTargetPath = crashReportTargetPath,
            )
            SettingsGroup.ABOUT -> AboutSection(about)
        }
    }
}

/**
 * 设置列表的「段」：**首段圆上两角、末段圆下两角，中间段四角都是 4dp**。
 *
 * 来自参考图的实测（`img01`，1440 宽 / 3x，用最小二乘拟合圆角半径）：段间距 8px =
 * **2.7dp**，首段上角 / 末段下角 **≈18dp**（raw 55px），中间所有角 **≈6dp**（raw 18px）。
 * 也就是说整屏读起来是**一条列表被细缝分成若干段**，而不是一叠各自独立的卡片——每张卡都给自己画 24dp 圆角时，视觉上会散成
 * 5 张浮卡（本项目改前就是这样）。
 *
 * 实现上不做「嵌套容器 + 内部行」，而是**每一行本身就是一段**：段与段之间只有 3dp，
 * 圆角按位置取，于是首末自动成外框。
 */
@Composable
private fun SettingsSegment(
    index: Int,
    count: Int,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val shape = segmentShape(index, count)
    val color = MaterialTheme.colorScheme.surfaceContainerHigh
    // 内边距只有这一套：行高由内容撑（标题 bodyLarge 24dp + 副标题 bodySmall 16dp = 40dp，
    // 加 2×12 得 64dp，与参考图实测 65.2dp 对齐）。此前首页 18/16、开关行 minHeight 48 + 2、
    // 诊断行 6dp 三套规格并存，同一屏里段高从 32.5 到 93.5dp 不等——「尺寸不统一」即由此而来。
    val body: @Composable () -> Unit = { Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) { content() } }
    if (onClick != null) {
        Surface(onClick = onClick, modifier = modifier.fillMaxWidth(), shape = shape, color = color) { body() }
    } else {
        Surface(modifier = modifier.fillMaxWidth(), shape = shape, color = color) { body() }
    }
}

/**
 * 段圆角：首段上两角、末段下两角 16dp，其余 5dp。
 *
 * 数值直接抄参考实现（`FolkPatch` 的 `SplicedColumnGroup`：`CornerRadius = 16.dp`、
 * `ConnectionRadius = 5.dp`），不是目测拟合——上一版把它当成「16 / 8dp」是拿错了缩放比例
 * 反推的（截图是 360dp/4x，此前误按 3x 换算，整组数值都偏大）。
 * （写成常量而非读 `MaterialTheme.shapes`：本函数不是 `@Composable`。）
 */
private fun segmentShape(index: Int, count: Int): RoundedCornerShape {
    val outer = 16.dp
    val inner = 5.dp
    return RoundedCornerShape(
        topStart = if (index == 0) outer else inner,
        topEnd = if (index == 0) outer else inner,
        bottomStart = if (index == count - 1) outer else inner,
        bottomEnd = if (index == count - 1) outer else inner,
    )
}

/** 段列表的容器：段间 2dp（对齐参考实现 `SplicedColumnGroup.targetTopPadding = 2.dp`）。 */
@Composable
private fun SettingsSegmentColumn(content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) { content() }
}

/**
 * 媒体库组（34）：两个入口都是「打开一个面板」，所以是整行可点 + 右箭头，不是开关。
 *
 * 搬过来的原因：它们原先藏在库页顶栏的 ⋮ 里，属于**全库范围**的设置，放在设置页才找得到。
 */
@Composable
private fun LibrarySection(
    onOpenScope: () -> Unit,
    onManageFolders: () -> Unit,
    allFilesAccess: Boolean,
    onRequestAllFilesAccess: () -> Unit,
) {
    // 缩略图取帧策略已写死为「时长 50% 处 + 避黑自愈」（见 ThumbnailFramePolicy），
    // 不再暴露设置界面（用户 2026-11-18 定案：去掉三选一与帧位置滑块）。
    // 未获「所有文件访问」时，组内末条多一个入口：系统对此权限无运行时弹窗，只能送用户去系统设置。
    val showAllFiles = !allFilesAccess
    val count = if (showAllFiles) 3 else 2
    AppearanceGroupCard(AppearanceGroup("扫描来源", "", segments = count), firstInPage = true) {
        SettingsSegment(index = 0, count = count) {
            SettingsLinkRow(Icons.Outlined.FolderOpen, "显示范围", "只显示指定目录里的视频", onOpenScope)
        }
        SettingsSegment(index = 1, count = count) {
            SettingsLinkRow(Icons.Outlined.CreateNewFolder, "管理文件夹", "排除不想在媒体库里看到的目录", onManageFolders)
        }
        if (showAllFiles) {
            SettingsSegment(index = 2, count = count) {
                SettingsLinkRow(Icons.Outlined.Settings, "允许所有文件访问", "隐藏目录和 .nomedia 目录里的视频，授权后才能扫描到。", onRequestAllFilesAccess)
            }
        }
    }
}

@Composable
private fun PlaybackSection(
    decoderMode: DecoderMode,
    onDecoderModeChange: (DecoderMode) -> Unit,
    resumeLastState: Boolean,
    onResumeLastStateChange: (Boolean) -> Unit,
    /** 记住旋转方向开关（用户 2026-11-22）。带默认值只为不打断既有测试出图调用点，生产调用点显式传。 */
    rememberOrientation: Boolean = true,
    onRememberOrientationChange: (Boolean) -> Unit = noopBooleanChange,
    /** 后台播放通知权限是否已开启（Android 13+ 才有这条运行时权限）。不可给默认值：漏传必须编译失败 */
    notificationsGranted: Boolean,
    /** 打开系统设置的本应用通知页。不可给默认值：漏传必须编译失败 */
    onOpenNotificationSettings: () -> Unit,
) {
    AppearanceGroupCard(AppearanceGroup("解码与续播", "", segments = 3), firstInPage = true) {
        SettingsSegment(index = 0, count = 3) {
            // 选择行（统一语法）：副标题是当前值，右件 ›，点开浮层菜单用单选圈
            SettingsPickerRow(
                icon = Icons.Outlined.Memory,
                title = "解码方式",
                options = DecoderMode.entries,
                selected = decoderMode,
                optionLabel = { it.label },
                onSelect = onDecoderModeChange,
            )
        }
        SettingsSegment(index = 1, count = 3) {
            SettingsSwitchRow(Icons.Outlined.History, "继续播放", "重开会话时从上次播放位置继续", resumeLastState, onResumeLastStateChange)
        }
        SettingsSegment(index = 2, count = 3) {
            SettingsSwitchRow(Icons.Outlined.ScreenRotation, "记住旋转方向", "开启后记住你手动选的屏幕方向", rememberOrientation, onRememberOrientationChange)
        }
    }
    AppearanceGroupCard(AppearanceGroup("通知与自动播放", "", segments = 2)) {
        SettingsSegment(index = 0, count = 2) {
            // 与同组另几行同一套骨架：图标 + 标题 + 副标题（这里是当前状态）+ 行尾动作。
            // 行内控件不随值出现/消失（docs/rules-ui.md）：不可用只能用 `enabled = false` 表达，
            // 不得写成 `if (!notificationsGranted) { TextButton(...) }`。
            SettingsRow(
                icon = Icons.Outlined.NotificationsActive,
                title = "后台播放通知",
                subtitle = if (notificationsGranted) "已开启" else "未开启：后台播放时通知栏里看不到它",
                onClick = null,
            ) {
                TextButton(onClick = onOpenNotificationSettings, enabled = !notificationsGranted) {
                    Text("去开启")
                }
            }
        }
        SettingsSegment(index = 1, count = 2) {
            SettingsSwitchRow(
                Icons.Default.PlayArrow,
                "自动播放",
                "视频自动开始播放",
                com.paneplay.settings.AutoPlayPreference.onOpen,
                { com.paneplay.settings.AutoPlayPreference.onOpen = it },
            )
        }
    }
}

@Composable
private fun AppearanceSection(
    menuMotion: com.paneplay.ui.MenuMotion,
    onMenuMotionChange: (com.paneplay.ui.MenuMotion) -> Unit,
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
    toneSeed: ToneSeed,
    onToneSeedChange: (ToneSeed) -> Unit,
    customSeed: Int?,
    onCustomSeedChange: (Int?) -> Unit,
    /** 拖动中的即时预览：只改内存态、不落盘。 */
    onCustomSeedPreview: (Int) -> Unit,
    tonePalette: List<Int>,
    onTonePaletteChange: (List<Int>) -> Unit,
    screenOrientation: Int,
    onScreenOrientationChange: (Int) -> Unit,
    toolbarGlassMode: com.paneplay.ui.glass.ToolbarGlassMode,
    onToolbarGlassModeChange: (com.paneplay.ui.glass.ToolbarGlassMode) -> Unit,
    /** 控制面板玻璃（外观页，**独立于工具栏档位**）。不可给默认值：漏传必须编译失败 */
    panelGlassMode: com.paneplay.ui.glass.PanelGlassMode,
    onPanelGlassModeChange: (com.paneplay.ui.glass.PanelGlassMode) -> Unit,
    sliderGlassMode: com.paneplay.ui.glass.SliderGlassMode,
    onSliderGlassModeChange: (com.paneplay.ui.glass.SliderGlassMode) -> Unit,
    /** 首页底栏观感（MD3 或两档胶囊玻璃）。不可给默认值：漏传必须编译失败 */
    bottomBarStyle: com.paneplay.ui.glass.BottomBarStyle,
    onBottomBarStyleChange: (com.paneplay.ui.glass.BottomBarStyle) -> Unit,
    /**
     * 玻璃质感**总档**：四处（工具栏 / 面板 / 滑块条 / 底栏）一次改齐。
     * 不可给默认值：漏传必须编译失败。
     */
    glassLevel: GlassLevel,
    onGlassLevelChange: (GlassLevel) -> Unit,
    /**
     * 「按位置覆盖」：为真时四处可以各自不同（四个细分行才显示），为假时四处跟随 [glassLevel]。
     * 不可给默认值：漏传必须编译失败。
     */
    glassOverrideEnabled: Boolean,
    onGlassOverrideEnabledChange: (Boolean) -> Unit,
    /** 顶栏模糊（2026-11-15 起只有一个开关）：开 = 采样模糊 + 软边，关 = 不透明底。 */
    topBarBlur: Boolean,
    onTopBarBlurChange: (Boolean) -> Unit,
    onOpenToolbarEditor: () -> Unit,
    dynamicColor: Boolean,
    onDynamicColorChange: (Boolean) -> Unit,
    colorStyle: ColorStyle,
    onColorStyleChange: (ColorStyle) -> Unit,
    colorSpecVersion: ColorSpecVersion,
    onColorSpecVersionChange: (ColorSpecVersion) -> Unit,
    mainTone: Boolean,
    onMainToneChange: (Boolean) -> Unit,
) {
    // 分组（用户要求「功能组做出分区」）：**每组一张卡**，组标题在卡上方。
    // 组 = 「同一类设置」；组内段间距 2dp（沿用原规格），组间距 GroupGap 明显更大——
    // 分区感来自「卡片边界 + 更大留白」，而不是只靠标题文字。
    // 段序号必须在**组内**重新计数（index/count 按组算），否则组内首段拿不到 16dp 外角、
    //    整页会读成「一条被细缝切开的列表」而不是「若干张卡」。
    val monetAvailable = monetSupported()
    // 莫奈开启时色调置灰（2-a / 本轮 Q3=B：**保持置灰、不隐藏**）。
    // 色彩风格**不再**随之置灰：壁纸色只是换个种子，风格算法照样生效
    //   （用户实测「开启莫奈取色时色彩风格用不了」——那是多余限制，已取消）。
    val dynamicOn = dynamicColor && monetAvailable
    // 色彩风格/色彩空间只在「有配色来源」时生效：主色调 或 莫奈 任一开即生效；都关则置灰。
    val colorControlsEnabled = mainTone || dynamicOn
    val isDarkTheme = themeMode.resolveDark(isSystemInDarkTheme())
    // 色调行右侧显示的当前生效色：莫奈开启时是壁纸种子色（此刻真正的取色来源），
    // 否则自定义色优先，再否则所选固定色调在当前明暗/风格/空间下的主色。
    val monetSeedColor = if (dynamicOn) rememberMonetSeedColor(LocalContext.current, isDarkTheme) else null
    val toneActiveColor = monetSeedColor
        ?: customSeed?.let { customSeedColor(it) }
        ?: toneSeed.primaryColor(isDarkTheme, colorStyle, colorSpecVersion)
    val toneHex = "#" + String.format("%06X", toneActiveColor.toArgb() and 0xFFFFFF)
    var showToneEditor by remember { mutableStateOf(false) }

    AppearanceGroupCard(
        AppearanceGroup("深浅色模式", "快速切换浅色和深色", segments = 2),
        firstInPage = true,
    ) {
        SettingsSegment(index = 0, count = 2) {
            SettingLabel("屏幕方向")
            ChoiceBlockGroup(Modifier.fillMaxWidth().padding(top = 2.dp)) {
                listOf(
                    "跟随设备" to android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED,
                    "竖屏" to android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT,
                    "横屏" to android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE,
                ).forEach { (label, value) ->
                    ChoiceBlock(label, selected = screenOrientation == value, onClick = { onScreenOrientationChange(value) })
                }
            }
        }
        SettingsSegment(index = 1, count = 2) {
            SettingLabel("主题模式")
            ThemeModeChoiceRow(themeMode, onThemeModeChange)
        }
    }

    AppearanceGroupCard(AppearanceGroup("主题颜色", "调整动态取色、主题色和色彩规范", segments = 3)) {
        SettingsSegment(index = 0, count = 3) {
            SettingsSwitchRow(
                icon = Icons.Outlined.Palette,
                title = "主色调",
                hint = "使用自选色调",
                checked = mainTone,
                // 与「莫奈取色」互斥：开主色调即关莫奈。
                onChange = { on ->
                    onMainToneChange(on)
                    if (on) onDynamicColorChange(false)
                },
            )
        }
        SettingsSegment(index = 1, count = 3) {
            // API < 31 无 Monet：置灰明示「需要 Android 12」，而不是给一个看着能用、
            // 点了没反应的开关（本项目纪律：设置项开关必须真的有效）。
            Column(Modifier.alpha(if (monetAvailable) 1f else DisabledAlpha)) {
                SettingsSwitchRow(
                    icon = Icons.Outlined.Palette,
                    title = "莫奈取色",
                    hint = if (monetAvailable) "从系统壁纸取色作为色调"
                    else "需要 Android 12 及以上系统",
                    checked = dynamicOn,
                    // 不支持的机型上不写 onChange：写了就等于留一条静默失效的路径
                    // 与「主色调」互斥：开莫奈即关主色调。
                    onChange = { on ->
                        if (monetAvailable) {
                            onDynamicColorChange(on)
                            if (on) onMainToneChange(false)
                        }
                    },
                )
            }
        }
        SettingsSegment(index = 2, count = 3) {
            ToneColorRow(
                hex = toneHex,
                swatch = toneActiveColor,
                enabled = mainTone,
                // 莫奈开启时色调不参与取色（主色调已被互斥关掉）：副标题说明来源，不留灰行让人猜。
                hint = if (dynamicOn) "由壁纸决定" else null,
                onClick = { showToneEditor = true },
            )
        }
    }
    if (showToneEditor) {
        ToneEditorDialog(
            toneSeed = toneSeed,
            customSeed = customSeed,
            onCustomSeedPreview = onCustomSeedPreview,
            onCustomSeedChange = onCustomSeedChange,
            tonePalette = tonePalette,
            onTonePaletteChange = onTonePaletteChange,
            isDark = isDarkTheme,
            colorStyle = colorStyle,
            colorSpecVersion = colorSpecVersion,
            onDismiss = { showToneEditor = false },
        )
    }

    AppearanceGroupCard(AppearanceGroup("色彩风格", "", segments = 1)) {
        SettingsSegment(index = 0, count = 1) {
            // 横排可滚动胶囊（照参考实现 FolkPatch 的 ColorStylePicker）：9 种全放、一眼扫完。
            // 为什么不用纵向列表：9 项会把设置页撑得很长，而每项只需两字标签即可自明。
            ChoiceScrollRow(
                labels = ColorStyle.entries.map { it.label },
                selectedIndex = ColorStyle.entries.indexOf(colorStyle),
                // 只有「有配色来源」（主色调或莫奈开）时风格才生效；两个都关时置灰。
                enabled = colorControlsEnabled,
                onSelect = { onColorStyleChange(ColorStyle.entries[it]) },
            )
        }
    }

    AppearanceGroupCard(AppearanceGroup("色彩空间", "", segments = 1)) {
        SettingsSegment(index = 0, count = 1) {
            // 两格并排分段（照参考实现 FolkPatch 的 ColorStandardSelector）。
            // 只两项且不需要副标题，用均分块式即可；走 ChoiceBlockGroup 复用统一几何。
            ChoiceBlockGroup(
                Modifier.fillMaxWidth().padding(top = 2.dp)
                    .alpha(if (colorControlsEnabled) 1f else DisabledAlpha),
            ) {
                ColorSpecVersion.entries.forEach { spec ->
                    ChoiceBlock(
                        label = spec.label,
                        selected = spec == colorSpecVersion,
                        onClick = { if (colorControlsEnabled) onColorSpecVersionChange(spec) },
                        icon = if (spec == ColorSpecVersion.SPEC_2025) Icons.Default.AutoAwesome
                        else Icons.Default.Build,
                    )
                }
            }
        }
    }

    // ── 界面（2026-11-11 四处档位合并成总档；2026-11-15 顶栏退出总档、只留一颗模糊开关）────
    // 段 = ①玻璃质感 ②按位置覆盖 ③~⑥覆盖开启时的四处细分 ⑦顶栏模糊（始终一颗开关）⑧编辑工具栏
    // 顶栏不在这四处的细分里：它的玻璃不是材质，而是「内容要不要从标题后面穿过去」这个行为，
    // 所以不进总档、也不细分档位与边界 —— 开就是采样模糊＋软边，关就是不透明底。
    val overrideRows = if (glassOverrideEnabled) 4 else 0
    val topBarRows = 1
    val interfaceSegmentCount = 3 + overrideRows + topBarRows
    var interfaceIndex = 0
    AppearanceGroupCard(
        AppearanceGroup("界面", "", segments = interfaceSegmentCount),
    ) {
        SettingsSegment(index = interfaceIndex++, count = interfaceSegmentCount) {
            SettingsPickerRow(
                icon = Icons.Outlined.BlurOn,
                title = "玻璃质感",
                options = GlassLevel.entries,
                selected = glassLevel,
                optionLabel = { it.label },
                onSelect = onGlassLevelChange,
            )
        }
        SettingsSegment(index = interfaceIndex++, count = interfaceSegmentCount) {
            SettingsSwitchRow(
                icon = Icons.Outlined.DashboardCustomize,
                title = "按位置覆盖",
                hint = if (glassOverrideEnabled) {
                    "四处各自选择"
                } else {
                    "四处跟随总档"
                },
                checked = glassOverrideEnabled,
                onChange = onGlassOverrideEnabledChange,
            )
        }
        if (glassOverrideEnabled) {
            SettingsSegment(index = interfaceIndex++, count = interfaceSegmentCount) {
                SettingsPickerRow(
                    icon = Icons.Outlined.ViewSidebar,
                    title = "工具栏",
                    options = GlassLevel.entries,
                    selected = toolbarGlassMode.toGlassLevel(),
                    optionLabel = { it.label },
                    onSelect = { onToolbarGlassModeChange(it.toToolbarGlassMode()) },
                )
            }
            SettingsSegment(index = interfaceIndex++, count = interfaceSegmentCount) {
                // 面板玻璃与工具栏各自独立（用户 2026-09-26 拍板）：面板面积是胶囊的 8 倍以上。
                SettingsPickerRow(
                    icon = Icons.Outlined.Dashboard,
                    title = "面板",
                    options = GlassLevel.entries,
                    selected = panelGlassMode.toGlassLevel(),
                    optionLabel = { it.label },
                    onSelect = { onPanelGlassModeChange(it.toPanelGlassMode()) },
                )
            }
            SettingsSegment(index = interfaceIndex++, count = interfaceSegmentCount) {
                // 音量条与亮度条**共用**这一档（用户 2026-10-05 拍板）。
                SettingsPickerRow(
                    icon = Icons.Outlined.LinearScale,
                    title = "滑块条",
                    options = GlassLevel.entries,
                    selected = sliderGlassMode.toGlassLevel(),
                    optionLabel = { it.label },
                    onSelect = { onSliderGlassModeChange(it.toSliderGlassMode()) },
                )
            }
            SettingsSegment(index = interfaceIndex++, count = interfaceSegmentCount) {
                SettingsPickerRow(
                    icon = Icons.Outlined.ViewDay,
                    title = "底栏",
                    options = GlassLevel.entries,
                    selected = bottomBarStyle.toGlassLevel(),
                    optionLabel = { it.label },
                    onSelect = { onBottomBarStyleChange(it.toBottomBarStyle()) },
                )
            }
        }
        SettingsSegment(index = interfaceIndex++, count = interfaceSegmentCount) {
            SettingsSwitchRow(
                icon = Icons.Outlined.WebAsset,
                title = "顶栏模糊",
                hint = if (topBarBlur) "内容从标题后面穿过，边缘渐隐" else "关闭时用不透明底色",
                checked = topBarBlur,
                onChange = onTopBarBlurChange,
            )
        }
        SettingsSegment(index = interfaceSegmentCount - 1, count = interfaceSegmentCount) {
            SettingsLinkRow(
                icon = Icons.Outlined.Edit,
                title = "编辑工具栏",
                hint = "选择底部工具栏显示哪些功能，长按可拖动排序",
                onClick = { onOpenToolbarEditor() },
            )
        }
    }

    // ── 菜单动效（用户 2026-10-21 要求做成 App 内可选项）─────────────────────────
    // 原型稿（mockups/menu-expand-effects.html，已删）里 ⑤~⑧ 四种效果 × 640/920 两档；
    // 退场时长按 3A 取展开的 60%（展开很慢时收回不能一样慢）。
    AppearanceGroupCard(AppearanceGroup("菜单动效", "", segments = 1)) {
        SettingsSegment(index = 0, count = 1) {
            SettingsPickerRow(
                icon = Icons.Outlined.Animation,
                title = "展开效果",
                options = com.paneplay.ui.MenuMotion.entries,
                selected = menuMotion,
                optionLabel = { it.label },
                onSelect = onMenuMotionChange,
            )
        }
    }
}

/**
 * 组间距：明显大于组内段间距 2dp，分区感主要来自它。
 *
 *首组不吃它（`AppearanceGroupCard(firstInPage = true)`）：子页外层已经有 8dp
 * （`SettingsSubPage` 的 `padding(top = 8.dp)`），首组再加 20dp 就成了 28dp —— 比播放/库/手势/
 * 诊断/关于五个子页的首块（8dp + 段内 12dp）多出一整段空白，真机上读作「外观页标题下面空了一大块」
 * （用户 2026-11-11 报障，出图实测墨迹顶 194px vs 178px）。
 */
private val AppearanceGroupGap = 20.dp

/** 外观页的一个分组：标题 + 副标题 + 段数（段数用于在组内算首末圆角）。 */
private data class AppearanceGroup(
    val title: String,
    val subtitle: String,
    val segments: Int
)

/**
 * 一张组卡：标题/副标题在卡**上方**，下面是该组的段列（组内 2dp、组间 [AppearanceGroupGap]）。
 *
 * 为什么标题不放进卡里：段的规格只有一套（`padding 16/12` + 段底色），把标题做成段会多出
 * 第二套行规格；标题压在卡上方同样达成参考图的分区读感，且不破坏既有几何与出图门。
 */
@Composable
private fun AppearanceGroupCard(
    group: AppearanceGroup,
    /** 是否是页面里的第一组：首组不加上间距，与其它子页的首块顶边对齐。 */
    firstInPage: Boolean = false,
    content: @Composable () -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(top = if (firstInPage) 0.dp else AppearanceGroupGap)) {
        Column(Modifier.fillMaxWidth().padding(start = 16.dp, bottom = 6.dp)) {
            Text(group.title, style = MaterialTheme.typography.bodyLarge)
            // 副标题默认不显示：多数分组标题已能自明，只有少数几组需要一句说明才填（填了才渲染）。
            if (group.subtitle.isNotBlank()) {
                Text(
                    group.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) { content() }
    }
}

@Composable
private fun ThemeModeChoiceRow(themeMode: ThemeMode, onThemeModeChange: (ThemeMode) -> Unit) {
    // 主题揭示动画：把**点击位置**上报给宿主，让它从那里向外扩散。
    // 位置必须换算到**组合根**坐标（宿主据此减自身位置）：`pointerInput` 给的是本节点
    // 局部坐标，故先记下行在根中的位置，相加得到点击处在根中的坐标。
    // 不要省掉 `positionInRoot` 直接用局部坐标：设置页有段内边距与卡片圆角，
    // 局部坐标会让圆心偏到左上角（实测偏差可达整段高度）。
    val trigger = LocalThemeRevealTrigger.current
    // 系统明暗在**组合期**读一次：`onSelect` 是普通 lambda（非 @Composable），
    // 在里面调 `isSystemInDarkTheme()` 编不过；跨档判据需要它，故提到这里。
    val systemDark = isSystemInDarkTheme()
    val rowPosInRoot = remember { androidx.compose.runtime.mutableStateOf(Offset.Zero) }
    val tapInRow = remember { androidx.compose.runtime.mutableStateOf<Offset?>(null) }
    Box(
        Modifier
            .onGloballyPositioned { rowPosInRoot.value = it.positionInRoot() }
            // 用 Initial 阶段**只观察不消费**：胶囊自身的 clickable 仍需收到事件。
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(
                            androidx.compose.ui.input.pointer.PointerEventPass.Initial,
                        )
                        if (event.type == androidx.compose.ui.input.pointer.PointerEventType.Press) {
                            tapInRow.value = event.changes.first().position
                        }
                    }
                }
            },
    ) {
        AdaptiveChoiceRow(
            labels = ThemeMode.entries.map { it.label },
            selectedIndex = ThemeMode.entries.indexOf(themeMode),
            onSelect = { index ->
                val next = ThemeMode.entries[index]
                // 只在**明暗档真的变了**时才做圆形揭示。
                // 同档切换（浅色↔奶油）的颜色是 420ms tween 渐变，此时再叠一层 420ms 圆擦，
                // 圆边界两侧就一直存在色差（里面已新色、外面还旧色）—— 用户看到的是「闪一下」。
                // 跨档时颜色走 snap()，圆擦是唯一的过渡，观感干净，保留。
                // 顺带修掉「点已选中的那一档也抓一帧、跑一遍空动画」。
                if (next.resolveDark(systemDark) != themeMode.resolveDark(systemDark)) {
                    val origin = tapInRow.value?.let { rowPosInRoot.value + it }
                    if (origin != null) trigger?.invoke(origin)
                }
                onThemeModeChange(next)
            },
        )
    }
}

/**
 * 自适应多选一：均分放得下就均分，放不下（窄屏/大字阶）改走横向滚动。
 *
 * **为什么必须自适应**：320dp 内容宽 + 200% 字阶下，均分会把标签压成「…」（离线实拍复现过）。
 * 这是项目 UI 验收门的硬项，所以凡「多个等宽标签选项」都必须走这里，不各自手写一遍。
 */
@Composable
private fun AdaptiveChoiceRow(
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
) {
    // 阈值用的「左右留白」：tightPadding 后每项左右各 2dp，故按 4dp 计。
    val labelPadding = 4.dp
    // 选项之间的缝隙（2026-12-09 用户要求「主题模式的分段选择器选项间距小一点」）：
    // 收到 0（贴边），并把 16dp 的左右留白减半到 8dp；widest 的均分计算必须用同一个值，否则会算宽。
    val itemSpacing = 0.dp
    val measured = androidx.compose.ui.text.rememberTextMeasurer()
    val style = MaterialTheme.typography.bodyMedium
    // 选项文字**完整**排下所需宽度：标签真实测宽 + 左右各 8dp padding。
    // 用 TextMeasurer 而不是「字数 × 估值」：不同字体/字阶下同字数宽度不同。
    val widest = labels.maxOf { measured.measure(it, style).size.width }
    val requiredEach = with(androidx.compose.ui.platform.LocalDensity.current) { widest.toDp() } + labelPadding
    // 用 BoxWithConstraints 实测容器，而不是按屏幕宽手算（手算要扣段内边距、卡片、限宽 640dp，
    // 多一处会漂移的估算）。
    BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 2.dp)) {
        // 扣掉槽自身的左右内边距（ChoiceBlockGroup 固定 padding 4.dp × 2），否则会算宽、
        // 误判成「放不下」而退化成横向滚动（用户看到的就是最后一项被切、右侧还有渐隐）。
        val perItem = (maxWidth - 8.dp - itemSpacing * (labels.size - 1)) / labels.size
        if (perItem >= requiredEach) {
            ChoiceBlockGroup(Modifier.fillMaxWidth(), spacing = itemSpacing) {
                labels.forEachIndexed { i, label ->
                    ChoiceBlock(label, selected = i == selectedIndex, onClick = { onSelect(i) }, tightPadding = true)
                }
            }
        } else {
            // 无限宽约束里不能均分（weight 恒为 0），必须 distribute = false + itemMinWidth。
            // 两侧渐隐走统一实现 ScrollFadeBox（原先只做右侧，且用被 LiquidGlass 注释否定的
            // background(Brush) 写法——叠底色会出硬台阶）。
            val scrollState = rememberScrollState()
            // 槽底画在擦除层之外：ScrollFadeBox 的 DstOut 只应淡出选项本身，不能连槽底色一起擦掉。
            Box(
                Modifier.fillMaxWidth()
                    .clip(MaterialTheme.shapes.large)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                    .padding(4.dp),
            ) {
                ScrollFadeBox(scrollState = scrollState, fadeHeight = 44.dp) { rowModifier ->
                    ChoiceBlockGroup(
                        rowModifier,
                        spacing = itemSpacing,
                        distribute = false,
                        itemMinWidth = requiredEach,
                        drawSlot = false,
                    ) {
                        labels.forEachIndexed { i, label ->
                            ChoiceBlock(label, selected = i == selectedIndex, onClick = { onSelect(i) }, tightPadding = true)
                        }
                    }
                }
            }
        }
    }
}

/**
 * 手势组：原先默认收起（内容长、且属偶尔才调的一组）。
 *
 * 二级页本身就是收纳层，再套一层折叠是两层抽屉（用户口径同「子页不再折叠」），所以这里
 * 直接全量展开；设置项一个不少。
 */
@Composable
private fun GesturesSection(
    gestures: com.paneplay.playback.GestureSettings,
    onChange: (com.paneplay.playback.GestureSettings) -> Unit,
    // 原在「播放」组，但它描述的是**返回手势**的动效，与解码/续播无关 —— 挪到手势组
    predictiveBackEnabled: Boolean,
    onPredictiveBackEnabledChange: (Boolean) -> Unit,
) {
    // 每项一段（与参考图一致：开关行各自成段、段间 3dp 细缝）
    // 图标按「这一行管什么」选，不按手势方向猜（用户 2026-11-12：设置页每行都要有图标）
    val switches: List<SettingsSwitchItem> = listOf(
        SettingsSwitchItem(Icons.Outlined.VolumeUp, "音量手势", "右半屏上下滑动调该路音量", gestures.volumeEnabled) { onChange(gestures.copy(volumeEnabled = it)) },
        SettingsSwitchItem(Icons.Outlined.WbSunny, "亮度手势", "左半屏上下滑动调屏幕亮度", gestures.brightnessEnabled) { onChange(gestures.copy(brightnessEnabled = it)) },
        SettingsSwitchItem(Icons.Outlined.Brightness6, "记住亮度", "下次启动沿用亮度", gestures.rememberBrightness) { onChange(gestures.copy(rememberBrightness = it)) },
        SettingsSwitchItem(Icons.Outlined.SwapHoriz, "滑动进退", "左右滑动控制进度", gestures.seekEnabled) { onChange(gestures.copy(seekEnabled = it)) },
        SettingsSwitchItem(Icons.Outlined.ZoomOutMap, "双指缩放", "两根手指放大/缩小画面；放大后双击复位、其余手势暂停", gestures.pinchZoomEnabled) { onChange(gestures.copy(pinchZoomEnabled = it)) },
        SettingsSwitchItem(Icons.Outlined.DoubleArrow, "双击进退", "双击屏幕左/右边缘后退/前进", gestures.doubleTapSeekEnabled) { onChange(gestures.copy(doubleTapSeekEnabled = it)) },
    )
    AppearanceGroupCard(AppearanceGroup("手势开关", "", segments = switches.size), firstInPage = true) {
        switches.forEachIndexed { index, item ->
            SettingsSegment(index = index, count = switches.size) {
                SettingsSwitchRow(item.icon, item.title, item.hint, item.checked, item.onChange)
            }
        }
    }
    AppearanceGroupCard(AppearanceGroup("双击操作", "", segments = 2)) {
        SettingsSegment(index = 0, count = 2) {
            SettingLabel("双击时间间隔")
            // 6 档在窄屏放不下：横向滚动兜底。横向滚动里 **不能均分**（无限宽约束下 weight 恒为 0）。
            // 两侧渐隐 = 「这个方向还有档位」的提示（真机报障：只看得出 4 档、不知道后面还有）。
            // 滑到尽头那一侧渐隐自动消失，所以它不会骗人。走统一实现 ScrollFadeBox。
            val scrollState = rememberScrollState()
            ScrollFadeBox(scrollState = scrollState, fadeHeight = 40.dp) { rowModifier ->
                ChoiceBlockGroup(rowModifier, distribute = false, itemMinWidth = 72.dp) {
                    com.paneplay.playback.GestureSettings.doubleTapSeekOptionsSec.forEach { sec ->
                        ChoiceBlock(
                            "$sec 秒",
                            selected = gestures.doubleTapSeekMs == sec * 1000L,
                            onClick = { onChange(gestures.copy(doubleTapSeekMs = sec * 1000L)) },
                        )
                    }
                }
            }
        }
        SettingsSegment(index = 1, count = 2) {
            SettingsSwitchRow(
                Icons.Outlined.TouchApp,
                "双击播放/暂停",
                "双击屏幕中央切换播放/暂停",
                gestures.doubleTapPlayEnabled,
            ) { onChange(gestures.copy(doubleTapPlayEnabled = it)) }
        }
    }
    // 「返回预测」**独立成卡**：它管的是系统返回手势的动效，不是播放器手势，混在一串开关里
    // 语义不对（用户 2026-10-18 拍板）。单独一张段（count = 1 → 四角全圆），与手势组隔一段空。
    Spacer(Modifier.height(12.dp))
    SettingsSegmentColumn {
        SettingsSegment(index = 0, count = 1) {
            SettingsSwitchRow(
                Icons.Outlined.Undo,
                "返回预测",
                "返回手势中预览播放器或项目库",
                predictiveBackEnabled,
                onPredictiveBackEnabledChange,
            )
        }
    }
}

@Composable
private fun DiagnosticsSection(
    crashReportAvailable: Boolean,
    onExportCrashReport: () -> Unit,
    onExportRuntimeLog: () -> Unit,
    onExportThumbnailDiagnostic: () -> Unit,
    exportInFlight: Boolean,
    recording: Boolean,
    onRecordingChange: (Boolean) -> Unit,
    snackbarHostState: androidx.compose.material3.SnackbarHostState,
    /** 本次崩溃报告的落盘路径：二次确认弹窗的内容就是它（不写提示词）。 */
    crashReportTargetPath: String,
) {
    // 崩溃报告导出同样二次确认（与日志导出一致：都是不可撤销的清除动作）
    var confirmingCrashExport by remember { mutableStateOf(false) }
    // 「开始记录」轻提示：开关**已生效**，只用一句 Snackbar 告知适用范围，不用弹窗打断
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    // 应用内只读查看：没电脑时要看日志只能导出到 Download 再找文件管理器，这条省掉那两步
    var viewing by remember { mutableStateOf(false) }

    SettingsSegmentColumn {
        SettingsSegment(index = 0, count = 3) {
            DiagnosticRow(label = "崩溃报告") {
                // 不再显示「无记录」：按钮的亮/灰已经表达有没有东西可导（用户 2026-09-23 要求去掉）
                TextButton(
                    onClick = { confirmingCrashExport = true },
                    enabled = crashReportAvailable && !exportInFlight,
                ) { Text("导出崩溃") }
            }
        }
        // 缩略图诊断**不依赖崩溃**：它导的是面包屑里 `thumb:` 那一批读数，用于排查
        // 「不崩溃但表现异常」（如 DV 视频缩略图全黑）—— 那种情况原先没有任何导出路径，
        // 因为崩溃报告被「必须有崩溃记录」挡住。
        SettingsSegment(index = 1, count = 3) {
            DiagnosticRow(label = "缩略图") {
                TextButton(
                    onClick = onExportThumbnailDiagnostic,
                    enabled = !exportInFlight,
                ) { Text("导出诊断") }
            }
        }
        SettingsSegment(index = 2, count = 3) {
            DiagnosticRow(label = "运行日志") {
                PanePlaySwitch(
                    checked = recording,
                    // 拨开**立即生效**，同时弹一条提示告知适用范围——是「提示」不是「确认」：
                    // 日志只覆盖最近约 10.7 分钟且不跨重启，不说清楚用户会拿着残缺日志做因果推断。
                    // 不要做成「先确认再开始」：那样开关拨到位了实际没在记，状态与开关不一致。
                    // 轻提示只用四个字（用户 2026-09-23 要求）， 不附任何说明词
                    onCheckedChange = { on ->
                        onRecordingChange(on)
                        if (on) {
                            scope.launch { snackbarHostState.showReplacing("开始记录") }
                        }
                    },
                )
                // 只有一个入口：点开看内容，在弹窗里复制或导出。
                // 为什么不做「查看 + 导出日志」两个按钮：320dp 内容宽 264dp 下放不下。
                TextButton(
                    onClick = { viewing = true },
                    modifier = Modifier.padding(start = 8.dp),
                ) { Text("日志") }
            }
        }
    }

    if (viewing) {
        LogViewerDialog(
            content = RuntimeLog.dump(),
            exportInFlight = exportInFlight,
            canExport = RuntimeLog.hasContent(),
            // 日志导出**不要二次确认**（用户 2026-09-23 要求）：日志本来就要清，
            // 点按钮的意图已经明确；崩溃报告才需要确认（那份是唯一现场证据）。
            onExport = { viewing = false; onExportRuntimeLog() },
            onDismiss = { viewing = false },
        )
    }

    // 崩溃报告导出的二次确认：**只给路径，不写提示词**（用户 2026-09-23 要求）
    if (confirmingCrashExport) {
        ConfirmDialog(
            title = "崩溃报告",
            // 内容 = 报告路径（用户 2026-09-23 要求）， 不要写「导出后会清除」这类提示词
            message = crashReportTargetPath,
            confirmLabel = "导出",
            onConfirm = {
                confirmingCrashExport = false
                onExportCrashReport()
            },
            onDismiss = { confirmingCrashExport = false },
        )
    }
}

/** 二次确认弹窗（带「取消」）：用于导出这类会清空记录、不可撤销的动作。 */
@Composable
private fun ConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message, style = MaterialTheme.typography.bodyMedium) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(confirmLabel) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

/**
 * 日志窗：应用内查看 + 复制 + 导出三个入口合一。
 *
 * 为什么加查看：没电脑时唯一通道是「导出到下载 → 打开文件管理器 → 找到文件」，
 * 现场常常只想着「看一眼」或「直接粘出来」。
 * 为什么复制：真机现场最常见的是直接粘到聊天窗口发出来，导出到文件再去找是多余两步。
 * 为什么导出走这里而不是行内按钮：行内放不下（见 `DiagnosticsSection` 的按钮注释），
 * 而且「先看一眼、确认是这段、再导出」本来就是同一个动作序列。
 */
@Composable
private fun LogViewerDialog(
    content: String,
    exportInFlight: Boolean,
    canExport: Boolean,
    onExport: () -> Unit,
    onDismiss: () -> Unit,
) {
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("运行日志") },
        text = {
            if (content.isBlank()) {
                Text("还没有记录。打开上面的开关后再复现问题。", style = MaterialTheme.typography.bodyMedium)
            } else {
                androidx.compose.foundation.text.selection.SelectionContainer {
                    Text(
                        content,
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onExport,
                enabled = canExport && !exportInFlight,
            ) { Text("导出") }
        },
        dismissButton = {
            // 复制一份到剪贴板：可直接粘给别人，不用先落文件
            TextButton(
                onClick = { clipboard.setText(androidx.compose.ui.text.AnnotatedString(content)) },
                enabled = content.isNotBlank(),
            ) { Text("复制") }
        },
    )
    // 关闭只收起弹窗，**不清空**：清空只发生在导出成功后（见 RuntimeLog.clear 的调用点）
}

/**
 * 版本行：标签独占一行，值另起一行占满宽度。
 *
 * 为什么不用 [DiagnosticRow]：值是 `0.1.0 · perf · d8dee4f 10-28 18:55 · 包 11-01 21:52`
 * 这种不带权重的等宽长串，它会先按自身宽度量走，把 `weight(1f)` 的标签挤成只剩一个字、
 * 值自己再折行（2026-11-01 真机截图就是这个形态）。上下两行后两者互不争宽。
 */
@Composable
private fun VersionRow() {
    Column(Modifier.fillMaxWidth()) {
        Text("版本", style = MaterialTheme.typography.bodyLarge)
        Text(
            buildVariantLabel(),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}

/** 诊断页的“标签 + 行尾控件”行（开关与状态文字都在行尾）。 */
@Composable
private fun DiagnosticRow(label: String, trailing: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        trailing()
    }
}

/**
 * 关于页：版本 + 开源许可。
 *
 * 「开源许可」曾于 2026-09-14 整屏改造时删除（原实现是挂在设置弹窗里的 `AlertDialog`，
 * 而设置页已不是 Dialog），2026-09-15 用户要求加回 —— 这里用 [androidx.compose.ui.window.Dialog]
 * 承接：该 Composable 本来就是窗口级，挂在整屏页里与挂在弹窗里行为一致。
 *
 * 版本号同时出现在**首页页脚**（排查「手上是哪个包」要第一屏可见）。
 */

/**
 * 关于页顶部柔光背景（照 mockups/about-glow-2.html 的 B 方案）：
 * `primaryContainer` 与 `tertiaryContainer` 两团径向柔光一左一右**反向漂移**
 * （12s / 18s 往返），半径各自 ±8% 呼吸，交界处叠出更柔的过渡。
 * 纯装饰、不吃点击事件；铺在顶部「图标 + 标题 + 按钮」这块内容区的底层（高度随内容）。
 * 纯白档（[isNeutralPureWhiteScheme]）没有可用的容器强调色，改用中性灰雾，否则浅色柔光
 * 画在白底上等于看不见（2026-12-09 用户报「关于页柔光看不到」）。
 */
@Composable
private fun AboutGlowBackdrop(modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val neutral = isNeutralPureWhiteScheme(scheme)
    val glowPrimary = if (neutral) scheme.primary else scheme.primaryContainer
    val glowTertiary = if (neutral) scheme.primary else scheme.tertiaryContainer
    // 纯白档用低透明度灰雾；其余档沿用容器色的高透明度柔光。
    val alphaPrimary = if (neutral) 0.12f else 0.88f
    val alphaTertiary = if (neutral) 0.09f else 0.72f
    val transition = rememberInfiniteTransition(label = "aboutGlow")
    val drift by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 12_000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "aboutGlowDrift",
    )
    val breathePhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 18_000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "aboutGlowBreathe",
    )
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val breathe = 1f + (breathePhase - 0.5f) * 0.16f

        fun blob(cx: Float, cy: Float, radius: Float, color: Color, alpha: Float) {
            val brush = Brush.radialGradient(
                colors = listOf(color.copy(alpha = alpha), color.copy(alpha = 0f)),
                center = Offset(cx, cy),
                radius = radius,
            )
            drawCircle(brush = brush, radius = radius, center = Offset(cx, cy))
        }
        blob(w * (0.32f + drift * 0.20f), h * 0.14f, w * 0.52f * breathe, glowPrimary, alphaPrimary)
        blob(w * (0.74f - breathePhase * 0.18f), h * 0.24f, w * 0.44f / breathe, glowTertiary, alphaTertiary)
    }
}

@Composable
private fun AboutSection(about: SettingsAboutArgs) {
    var showLicenses by remember { mutableStateOf(false) }
    var showChangelog by remember { mutableStateOf(false) }
    var channelMenuOpen by remember { mutableStateOf(false) }
    // 「已是最新」反馈（2026-12-08 定方案 C）：状态变为 UpToDate 时**行尾文字淡入**，
    // 约 2 秒后淡出回箭头。原先整行染 tertiaryContainer 高亮已删除——底色会被读成
    // 「这一行被选中/可点」，且状态文案本身已经说明了结果。
    var latestFade by remember { mutableStateOf(false) }
    // 只在「本次检查刚完成」时淡入——用上一状态做**边沿**判定。直接
    // `LaunchedEffect(about.updateStatus)` 会在首次组合也触发：若上一次已查到 UpToDate，
    // 一进关于页就闪一次「已是最新」，这正是用户报的 bug。
    var lastStatus by remember { mutableStateOf<UpdateStatus?>(about.updateStatus) }
    androidx.compose.runtime.LaunchedEffect(about.updateStatus) {
        val current = about.updateStatus
        if (current is UpdateStatus.UpToDate && lastStatus !is UpdateStatus.UpToDate) {
            latestFade = true
            kotlinx.coroutines.delay(2000)
            latestFade = false
        }
        lastStatus = current
    }
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val uriHandler = LocalUriHandler.current
    val buildLabel = buildVariantLabel()

    Column(
        Modifier.fillMaxWidth().padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // 顶部柔光 + 图标/标题/副标题/按钮整块，柔光铺在这块内容区的底层。
        // 高度随内容（原先写死 heightIn(min = 280.dp)，内容只有约 200dp，多出一片空白）。
        Box(modifier = Modifier.fillMaxWidth()) {
            AboutGlowBackdrop(Modifier.matchParentSize())
            Column(
                Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier.size(84.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHigh),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Filled.PlayArrow,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(46.dp),
                    )
                }
                Text(
                    "PanePlay",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 12.dp),
                )
                Text(
                    buildVariantLabel(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontFamily = FontFamily.Monospace,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 6.dp),
                )
                Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    AboutPillButton(
                        text = "开源许可",
                        icon = Icons.Outlined.Security,
                        container = AboutPillLicensesBg,
                        content = AboutPillLicensesFg,
                        onClick = { showLicenses = true },
                    )
                    AboutPillButton(
                        text = "GitHub",
                        icon = AboutGitHubIcon,
                        container = AboutPillGitHubBg,
                        content = AboutPillGitHubFg,
                        onClick = about.onOpenGitHub,
                    )
                }
            }
        }

        AboutGroupCard("应用信息") {
            AboutRow(title = "架构", value = android.os.Build.SUPPORTED_ABIS.firstOrNull() ?: "—")
            AboutRow(
                title = "安卓版本",
                value = "${android.os.Build.VERSION.RELEASE} (API ${android.os.Build.VERSION.SDK_INT})",
                dividerAbove = true,
            )
            AboutRow(
                title = "应用日志",
                value = "运行日志、崩溃报告与导出",
                dividerAbove = true,
                onClick = about.onExportRuntimeLog,
                trailing = { SettingsRowChevron() },
            )
        }

        AboutGroupCard("更新") {
            AboutRow(
                title = "更新日志",
                value = "版本变更记录",
                onClick = { showChangelog = true },
                trailing = { SettingsRowChevron() },
            )
            val status = about.updateStatus
            val hasUpdate = status is UpdateStatus.Available ||
                status is UpdateStatus.Downloading ||
                status is UpdateStatus.Ready
            AboutRow(
                title = "检查更新",
                value = updateStatusText(status),
                onClick = if (hasUpdate) about.onShowUpdateSheet else about.onCheckUpdate,
                trailing = { UpdateStatusTrailing(about, showLatest = latestFade) },
                subtitleColor = if (status is UpdateStatus.Failed) MaterialTheme.colorScheme.error else null,
                subtitleMaxLines = if (status is UpdateStatus.Failed) 2 else 1,
            )
            AboutRow(
                title = "更新通道",
                value = about.updateChannel.label,
                dividerAbove = true,
                onClick = { channelMenuOpen = true },
                trailing = {
                    Box {
                        SettingsRowChevron()
                        AppDropdownMenu(
                            expanded = channelMenuOpen,
                            onDismissRequest = { channelMenuOpen = false },
                        ) {
                            com.paneplay.update.UpdateChannel.entries.forEach { channel ->
                                val isSelected = channel == about.updateChannel
                                androidx.compose.material3.DropdownMenuItem(
                                    leadingIcon = {
                                        RadioButton(selected = isSelected, onClick = null)
                                    },
                                    text = {
                                        Text(
                                            channel.label,
                                            fontWeight = if (isSelected) FontWeight.SemiBold else null,
                                        )
                                    },
                                    onClick = {
                                        about.onUpdateChannelChange(channel)
                                        channelMenuOpen = false
                                    },
                                )
                            }
                        }
                    }
                },
            )
            AboutRow(
                title = "启动时自动检查",
                value = "冷启动时静默检查一次",
                dividerAbove = true,
                trailing = {
                    PanePlaySwitch(checked = about.autoCheckUpdates, onCheckedChange = about.onAutoCheckUpdatesChange)
                },
            )
        }

        AboutGroupCard("反馈与致谢") {
            AboutRow(
                title = "反馈与建议",
                value = "在 GitHub Issues 提交问题或建议",
                onClick = {
                    uriHandler.openUri(
                        FeedbackIssues.newIssueUrl(
                            buildLabel = buildLabel,
                            deviceLabel = "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL} / " +
                                "Android ${android.os.Build.VERSION.RELEASE}",
                        ),
                    )
                },
                trailing = { SettingsRowChevron() },
            )
            AboutRow(
                title = "致谢",
                value = "开源组件与贡献者",
                dividerAbove = true,
                onClick = { showLicenses = true },
                trailing = { SettingsRowChevron() },
            )
        }
    }
    if (showLicenses) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showLicenses = false },
            title = { Text("开源许可") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text(
                        OPEN_SOURCE_LICENSES,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = { TextButton(onClick = { showLicenses = false }) { Text("关闭") } },
        )
    }
    if (showChangelog) {
        ChangelogDialog(onDismiss = { showChangelog = false })
    }
}

/** 关于页顶部药丸按钮的两种着色（设计稿 T2 指定色，与 mockups/about-light-5groups.html 一致）。 */
private val AboutPillLicensesBg = androidx.compose.ui.graphics.Color(0xFFEFEBFD)
private val AboutPillLicensesFg = androidx.compose.ui.graphics.Color(0xFF4B3FC0)
private val AboutPillGitHubBg = androidx.compose.ui.graphics.Color(0xFFE7F0FF)
private val AboutPillGitHubFg = androidx.compose.ui.graphics.Color(0xFF2F66C8)

/** GitHub 标志（Material 图标集不含 GitHub，按官方 mark 的 SVG path 自绘）。 */
private val AboutGitHubIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "GitHub",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).addPath(
        pathData = androidx.compose.ui.graphics.vector.addPathNodes(
            "M12 2a10 10 0 0 0-3.16 19.49c.5.09.68-.22.68-.48v-1.7c-2.78.6-3.37-1.34-3.37-1.34" +
                "-.45-1.16-1.11-1.47-1.11-1.47-.91-.62.07-.6.07-.6 1 .07 1.53 1.03 1.53 1.03" +
                ".89 1.53 2.34 1.09 2.91.83.09-.65.35-1.09.63-1.34-2.22-.25-4.55-1.11-4.55-4.94" +
                " 0-1.09.39-1.98 1.03-2.68-.1-.25-.45-1.27.1-2.65 0 0 .84-.27 2.75 1.02a9.5 9.5 0 0 1 5 0" +
                "c1.91-1.29 2.75-1.02 2.75-1.02.55 1.38.2 2.4.1 2.65.64.7 1.03 1.59 1.03 2.68 0 3.84-2.34 4.69-4.57 4.93" +
                ".36.31.68.92.68 1.85v2.74c0 .27.18.58.69.48A10 10 0 0 0 12 2Z",
        ),
        fill = androidx.compose.ui.graphics.SolidColor(androidx.compose.ui.graphics.Color.Black),
    ).build()
}

/** 关于页顶部的药丸按钮（两种着色对应识别卡的两个动作）。 */
@Composable
private fun AboutPillButton(
    text: String,
    icon: ImageVector,
    container: androidx.compose.ui.graphics.Color,
    content: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
) {
    Surface(onClick = onClick, shape = CircleShape, color = container) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(18.dp))
            Text(
                text,
                color = content,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

/** 关于页的分组卡片：卡内顶栏标题 + 行内容（T2 版式）。 */
@Composable
private fun AboutGroupCard(title: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 16.dp)) {
        Text(
            title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 8.dp),
        )
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column { content() }
        }
    }
}

/** 关于页的一行：标题 + 可选副值 + 行尾控件；[onClick] 非空时整行可点。 */
@Composable
private fun AboutRow(
    title: String,
    value: String? = null,
    dividerAbove: Boolean = false,
    onClick: (() -> Unit)? = null,
    trailing: @Composable () -> Unit = {},
    highlighted: Boolean = false,
    subtitleColor: androidx.compose.ui.graphics.Color? = null,
    subtitleMaxLines: Int = 1,
) {
    Column(
        Modifier.fillMaxWidth().then(
            if (highlighted) {
                Modifier.background(MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f))
            } else {
                Modifier
            },
        ),
    ) {
        if (dividerAbove) {
            androidx.compose.material3.HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
        Row(
            Modifier
                .fillMaxWidth()
                .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge)
                if (value != null) {
                    Text(
                        value,
                        style = MaterialTheme.typography.bodySmall,
                        color = subtitleColor ?: MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = subtitleMaxLines,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
            trailing()
        }
    }
}

private fun updateStatusText(status: UpdateStatus): String = when (status) {
    UpdateStatus.Idle -> "点击检查新版本"
    UpdateStatus.Checking -> "正在检查…"
    is UpdateStatus.Downloading -> {
        val total = status.total
        if (total > 0L) "正在下载更新… ${(status.downloaded * 100 / total).toInt()}%" else "正在下载更新…"
    }
    // 方案 C（2026-12-08 定）：检查完成的反馈只走**行尾文字淡入**，副标题保持原样不动，
    // 所以这里仍给未检查时的提示语；否则副标题「已是最新版本」会与行尾「已是最新」重复。
    is UpdateStatus.UpToDate -> "点击检查新版本"
    is UpdateStatus.Available -> "发现新版本 ${status.info.tagName}"
    is UpdateStatus.Ready -> "更新已下载，点击安装"
    // 失败文案固定为用户定稿的这句；真实的 Failed.message 只写日志，不露给用户。
    is UpdateStatus.Failed -> "检查失败：无法连接更新服务器"
}

@Composable
private fun UpdateStatusTrailing(about: SettingsAboutArgs, showLatest: Boolean = false) {
    val status = about.updateStatus
    // 「已是最新」淡入淡出（方案 C）：只在「刚查完」那 2 秒出现，随后淡回箭头。
    // 淡入 220ms / 淡出 320ms —— 出现要利落（确认感），消失要慢一点（不要闪一下就没）。
    val latestAlpha by animateFloatAsState(
        targetValue = if (showLatest && status is UpdateStatus.UpToDate) 1f else 0f,
        animationSpec = tween(durationMillis = if (showLatest) 220 else 320),
        label = "latestUpdateAlpha",
    )
    if (latestAlpha > 0.01f) {
        Text(
            "已是最新",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.alpha(latestAlpha),
        )
        return
    }
    when (status) {
        UpdateStatus.Checking, is UpdateStatus.Downloading -> CircularProgressIndicator(
            strokeWidth = 2.dp,
            modifier = Modifier.size(20.dp),
        )
        is UpdateStatus.Available, is UpdateStatus.Ready -> SettingsRowChevron()
        is UpdateStatus.Failed -> TextButton(onClick = about.onCheckUpdate) { Text("重试") }
        else -> SettingsRowChevron()
    }
}

/** 依赖清单（与 `app/build.gradle.kts` / `gradle/libs.versions.toml` 一致）。 */
private val OPEN_SOURCE_LICENSES =
    """
    本应用使用以下开源组件：

AndroidX Media3 (ExoPlayer) — Apache License 2.0
Copyright (C) The Android Open Source Project

Jetpack Compose / Material 3 — Apache License 2.0
Copyright (C) The Android Open Source Project

Kotlin & kotlinx.coroutines — Apache License 2.0
Copyright (C) JetBrains s.r.o.

AndroidX 其它组件（Activity / Lifecycle / Core）— Apache License 2.0

完整许可文本见 https://www.apache.org/licenses/LICENSE-2.0
    """.trimIndent()

/**
 * 设置行的统一几何（用户 2026-11-12 拍板：选择 / 开关 / 跳转三种行都按这一套排）。
 *
 * 图标 24 + 文字两行 + 右件 24。**行自己不加内边距**：段的 `padding(h16, v12)` 是唯一来源，
 * 行再加一层会让缩进变成 32dp、段高回到 88dp（`SettingsSegment` 的注释里那条「规格只有一套」）。
 */
private val SettingsRowIconSize = 24.dp
private val SettingsRowIconGap = 12.dp

/** 行首图标槽。同组内**要么每行都有、要么都没有**（混着排看起来像漏了两个）。 */
@Composable
private fun SettingsRowIcon(icon: ImageVector) {
    Icon(
        icon,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(SettingsRowIconSize),
    )
}

/**
 * 行尾唯一形态：指向「还有下一层」。
 *
 *不要再出现 `▾`（`Icons.Filled.ArrowDropDown`）：设置页的选择全是浮层菜单，不是就地展开。
 * 两种箭头并存时，有的转 180°、有的不转，看起来像坏了一半 —— 用户 2026-11-12 口径是「右边是向右箭头」。
 */
@Composable
private fun SettingsRowChevron() {
    Icon(
        Icons.AutoMirrored.Filled.KeyboardArrowRight,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(SettingsRowIconSize),
    )
}

/**
 * 行骨架：图标 + 标题/副标题 + 右件。
 *
 * 三种行（选择 / 开关 / 跳转）共用它，差别只在副标题装什么、右件是什么：
 * 选择行副标题是**当前值**、跳转行是**说明**、开关行是**说明**。`onClick == null` 时整行不可点
 * （少数行只做展示，点击由右件自己接管）。
 */
@Composable
private fun SettingsRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: (() -> Unit)?,
    trailing: @Composable () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .then(
                if (onClick == null) {
                    Modifier
                } else {
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onClick,
                    )
                },
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SettingsRowIcon(icon)
        Spacer(Modifier.width(SettingsRowIconGap))
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                title,
                style = ListRowTitleTextStyle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                subtitle,
                style = ListRowSubtitleTextStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        trailing()
    }
}

/** 跳转行：副标题是说明，右件是 ›，点开另一个面板/页面。 */
@Composable
private fun SettingsLinkRow(icon: ImageVector, title: String, hint: String, onClick: () -> Unit) {
    SettingsRow(icon = icon, title = title, subtitle = hint, onClick = onClick) { SettingsRowChevron() }
}

/**
 * 选择行：副标题是**当前值**，右件是 ›，点开浮层菜单（菜单里用单选圈标记）。
 *
 * 玻璃质感、展开效果、解码方式三处都走这一个 —— 锚点（只包箭头）、菜单圆角、进场动效只有一份实现。
 * 旧实现里「标题在左、值在右（主色）」的形态已废弃：320dp × 200% 字阶下值会把标题挤成省略号。
 */
@Composable
private fun <T> SettingsPickerRow(
    icon: ImageVector,
    title: String,
    options: List<T>,
    selected: T,
    optionLabel: (T) -> String,
    onSelect: (T) -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    SettingsRow(
        icon = icon,
        title = title,
        subtitle = optionLabel(selected),
        onClick = { menuOpen = true },
    ) {
        // 锚点必须**只包箭头**：`AppDropdownMenu` 锚的是父布局节点，放进整行会从行的左边缘弹出
        // （用户 2026-10-18 报「出现位置怎么不会跟随点击位置变化」）。
        Box {
            SettingsRowChevron()
            AppDropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                options.forEach { option ->
                    val isSelected = option == selected
                    DropdownMenuItem(
                        leadingIcon = {
                            // 选中一律单选圈（用户 2026-11-12）；`onClick = null` 让整行负责点击
                            RadioButton(selected = isSelected, onClick = null)
                        },
                        text = {
                            Text(
                                optionLabel(option),
                                fontWeight = if (isSelected) FontWeight.SemiBold else null,
                            )
                        },
                        onClick = {
                            onSelect(option)
                            menuOpen = false
                        },
                    )
                }
            }
        }
    }
}

/** 开关行：副标题是说明，右件是 `Switch`，整行可点。 */
@Composable
private fun SettingsSwitchRow(
    icon: ImageVector,
    title: String,
    hint: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    SettingsRow(icon = icon, title = title, subtitle = hint, onClick = { onChange(!checked) }) {
        PanePlaySwitch(checked = checked, onCheckedChange = onChange)
    }
}

/** 手势组的一行开关（图标 + 标题 + 说明 + 开关），列表化便于一次排 7 行。 */
private data class SettingsSwitchItem(
    val icon: ImageVector,
    val title: String,
    val hint: String,
    val checked: Boolean,
    val onChange: (Boolean) -> Unit,
)

@Composable
private fun SettingLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    )
}

/** 设置页宿主契约的一次性打包（候选 3：把 61 个形参从宿主边界收成一个对象）。 */
// 参数契约对象以 @Immutable 声明：内容只在构造时定型，供 Compose 编译器按其 equals 判跳过。
@androidx.compose.runtime.Immutable
class SettingsScreenArgs(
    val host: SettingsHostArgs,
    val motion: SettingsMotionArgs,
    val playback: SettingsPlaybackArgs,
    val appearance: SettingsAppearanceArgs,
    val library: SettingsLibraryArgs,
    val diagnostics: SettingsDiagnosticsArgs,
    val about: SettingsAboutArgs = SettingsAboutArgs(),
)

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(args: SettingsScreenArgs) {
    SettingsScreen(
        host = args.host,
        motion = args.motion,
        playback = args.playback,
        appearance = args.appearance,
        library = args.library,
        diagnostics = args.diagnostics,
        about = args.about,
    )
}

/**
 * 只吞「点一下空白」的抬起事件：按下与拖动都不消费，避免像 `detectTapGestures` 那样
 * 抢下 DOWN 而与内容滚动争夺手势；只有按下后位移未超过 touchSlop 的纯点击才消费 UP。
 * 子项（卡片、开关）先命中并自行处理点击，因此不受影响。
 */
private fun Modifier.swallowBlankTaps(): Modifier = pointerInput(Unit) {
    val slop = viewConfiguration.touchSlop
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        var moved = false
        var lastPos = down.position
        while (true) {
            val event = awaitPointerEvent()
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            if (change.isConsumed) break
            if ((change.position - lastPos).getDistance() > slop) moved = true
            if (change.changedToUp()) {
                if (!moved) change.consume()
                break
            }
            lastPos = change.position
        }
    }
}
