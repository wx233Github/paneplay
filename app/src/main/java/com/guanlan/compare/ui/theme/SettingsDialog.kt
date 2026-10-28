package com.guanlan.compare.ui.theme

import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.clickable
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.automirrored.filled.ArrowForwardIos
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.launch
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.guanlan.compare.BuildConfig
import com.guanlan.compare.diagnostics.RuntimeLog
import com.guanlan.compare.playback.DecoderMode
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.RadioButton
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.guanlan.compare.ui.AppDropdownMenu
import com.guanlan.compare.navigation.predictivePageBack

/**
 * 设置弹窗是否打开（全局可见的最小状态）。
 *
 * 为什么需要它：位置轮询每 50ms 回写一次逻辑位置，会触发读该 state 的整页重组
 * （仓库已记录的面板掉帧主驱动），所以重浮层打开时要降到 250ms；但控制面板的开关
 * 在 MainActivity 手里，设置弹窗的开关却是各页面私有的 `remember`，主循环看不到，
 * 真机日志里设置页滑动段与面板段同一批热点。这里由弹窗内容自己登记开合，
 * 两个宿主页（项目库 / 对比页）共用同一份实现，弹窗关闭自动撤销。
 *
 * ⚠ 登记点必须在**弹窗最外层**（导航首页/二级页的共同父级）：挂到某一页上时，
 * 切页会把整段降频一起撤销。
 */
object SettingsVisibility {
    @Volatile
    var isOpen: Boolean = false
}

/**
 * 版本行：带上构建变体。
 *
 * 为什么必须显示它：`quick`（debuggable）与 `perf`（非 debuggable）外观、versionCode
 * 完全一致，但界面响应差 2~4 倍。不看变体就分不清手上是哪个包，性能结论会错到
 * 「拿 debug 包判卡顿」那种程度（本项目真踩过）。
 */
fun buildVariantLabel(): String {
    // 内部版本号 = 短提交 + 提交时间：排障时一眼看出「装的是哪个包」。
    // 之前只能靠包文件时间戳猜，来回确认了三轮都没落地。
    val build = listOf(BuildConfig.GIT_HASH, BuildConfig.GIT_TIME)
        .filter { it.isNotBlank() }
        .joinToString(" ")
    val suffix = if (build.isEmpty()) "" else " · $build"
    return BuildConfig.VERSION_NAME + " · " + BuildConfig.BUILD_TYPE + suffix
}

/** 设置分组：首页一张导航卡 = 一个二级页。顺序即首页顺序。 */
enum class SettingsGroup(val title: String, val summary: String, val icon: ImageVector) {
    PLAYBACK("播放", "解码方式、回到上次播放状态", Icons.Default.PlayArrow),
    // 34：把原来藏在库页 ⋮ 里的两个入口搬进设置页（参考实现也是把「扫描目录/管理文件夹」放设置里）
    LIBRARY("媒体库", "显示范围、管理文件夹", Icons.Default.VideoLibrary),
    // 副标题必须与段内**实际顺序与用词**一致：原先写「主题模式、配色方案、屏幕方向」，
    // 实际顺序是 屏幕方向 → 主题模式 → 色调，且正文里那一项叫「色调」不叫「配色方案」。
    // 新增取色三项后同步补上：仍只列设置项名，不列完整顺序（副标题是索引不是清单）。
    APPEARANCE("外观", "屏幕方向、主题模式、色调、莫奈取色、色彩风格、色彩空间", Icons.Default.Palette),
    GESTURES("手势", "音量、亮度、进退、缩放、双击、返回预测", Icons.Default.TouchApp),
    DIAGNOSTICS("诊断", "崩溃报告、运行日志", Icons.Default.BugReport),
    ABOUT("关于", "版本、开源许可", Icons.Default.Info),
}

/**
 * 设置**整屏页**（首页 = 分类列表 → 二级页），项目库与播放器共用的唯一设置实现。
 *
 * 形态（2026-09-14 二次改造）：官方 [Android 设置指引](https://developer.android.com/design/ui/mobile/guides/patterns/settings)
 * 明确「15 项以上要收进二级页」「用容器分组而不是靠留白分隔」，AOSP 指引则写明
 * 「字段多时用 **full-screen dialog**」——所以这不是「弹窗调大」，是**整屏页面**：
 * 铺满全屏、顶部 `TopAppBar`（首页 =「设置」+ 关闭；二级页 =「← 组名」）、
 * 内容在宽屏上限宽居中（官方：「不要让单栏设置项拉满全宽」）。
 * 🚫 不要退回 520dp 浮层：20 项设置塞进浮层必然要滚动 + 底部固定按钮，是两层壳。
 *
 * 形态 2026-09-14 按参考图重做：导航首页 → 二级页；组内容装在 `surfaceContainerHigh`
 * 圆角卡里（原先是无框小标题靠留白分段）。当时外壳：520dp 宽度上限、88dvh 内滚（**现已改整屏页**，见上方 🚫）、
 * `shapes.extraLarge` 圆角、底部固定「完成」。
 *
 * **手势分组原先「默认收起」是被删掉的**：那把长内容压进单页的权宜之计；二级页本身就是
 * 收纳层，再套一层折叠是两层抽屉，所以 `gesturesExpanded` 及其动画一并删除（设置项一项不少）。
 *
 * ⚠ 参数表是这个页面与 `MainActivity` 之间的完整契约，**注释已压缩**：每项归属哪个二级页
 * 见 `SettingsGroup`，逐项含义见各 Section 实现（`PlaybackSection`/`AppearanceSection`/
 * `GesturesSection`/`DiagnosticsSection`/`AboutSection`），不要在这里再抄一遍。
 * 宿主调用点：`HomeScreen:191`、`CompareScreen:1050`。
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    /** 覆盖层是否仍然可见（= MainActivity 的 `settingsOpen`）。 */
    overlayVisible: Boolean,
    /**
     * 关闭整个设置页。**根层（分组列表）的预测返回**要用它 —— 宿主那条普通 BackHandler
     * 被 `!predictiveBackEnabled` 挡掉，这里不接管就会落到系统默认（退出 App）。
     */
    onCloseSettings: () -> Unit,
    /** 菜单展开动效档位（用户 2026-10-21 要求做成 App 内可选项）。默认取宿主下发的档位。 */
    menuMotion: com.guanlan.compare.ui.MenuMotion = com.guanlan.compare.ui.MenuMotion.DEFAULT,
    /** 切换菜单动效档位。宿主必须传（接线由 `HomeShellWiringTest` 钉住）。 */
    onMenuMotionChange: (com.guanlan.compare.ui.MenuMotion) -> Unit = {},
    /** 打开「编辑工具栏」弹窗（弹窗本体托管在 MainActivity）。 */
    onOpenToolbarEditor: () -> Unit,
    /**
     * 打开「显示范围」/「管理文件夹」弹窗。
     *
     * 同样**由 MainActivity 托管弹窗本体**（与「编辑工具栏」一个先例）：那两个面板要用到视频库
     * 的全量目录树，而 `ui/theme` 不该反向依赖 `feature/home`。不可给默认值：漏传必须编译失败。
     */
    onOpenScope: () -> Unit,
    onManageFolders: () -> Unit,
    decoderMode: DecoderMode,
    onDecoderModeChange: (DecoderMode) -> Unit,
    resumeLastState: Boolean,
    onResumeLastStateChange: (Boolean) -> Unit,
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
    tonePalette: List<Int>,
    onTonePaletteChange: (List<Int>) -> Unit,
    screenOrientation: Int,
    onScreenOrientationChange: (Int) -> Unit,
    /** 工具栏液态玻璃开关（外观页）。不可给默认值：漏传必须编译失败 */
    toolbarGlassMode: com.guanlan.compare.feature.compare.ToolbarGlassMode,
    onToolbarGlassModeChange: (com.guanlan.compare.feature.compare.ToolbarGlassMode) -> Unit,
    /** 控制面板玻璃（外观页，**独立于工具栏档位**）。不可给默认值：漏传必须编译失败 */
    panelGlassMode: com.guanlan.compare.feature.compare.PanelGlassMode,
    onPanelGlassModeChange: (com.guanlan.compare.feature.compare.PanelGlassMode) -> Unit,
    /** 滑块条（音量条/亮度条）观感（外观页，音量与亮度共用一个键）。不可给默认值：漏传必须编译失败 */
    sliderGlassMode: com.guanlan.compare.feature.compare.SliderGlassMode,
    onSliderGlassModeChange: (com.guanlan.compare.feature.compare.SliderGlassMode) -> Unit,
    /** 首页底栏观感（MD3 或两档胶囊玻璃）。不可给默认值：漏传必须编译失败 */
    bottomBarStyle: com.guanlan.compare.ui.glass.BottomBarStyle,
    onBottomBarStyleChange: (com.guanlan.compare.ui.glass.BottomBarStyle) -> Unit,
    /** 视频表面手势开关（全局偏好，与解码方式同库）；不可给默认值：漏传必须编译失败 */
    gestureSettings: com.guanlan.compare.playback.GestureSettings,
    onGestureSettingsChange: (com.guanlan.compare.playback.GestureSettings) -> Unit,
    /** 莫奈取色（跟随系统壁纸）。不可给默认值：漏传必须编译失败 */
    dynamicColor: Boolean,
    onDynamicColorChange: (Boolean) -> Unit,
    /** 色彩风格（强调色生成算法）。不可给默认值：漏传必须编译失败 */
    colorStyle: ColorStyle,
    onColorStyleChange: (ColorStyle) -> Unit,
    /** 色彩空间（规范版本）。不可给默认值：漏传必须编译失败 */
    colorSpecVersion: ColorSpecVersion,
    onColorSpecVersionChange: (ColorSpecVersion) -> Unit,
    crashReportAvailable: Boolean,
    onExportCrashReport: () -> Unit,
    onExportRuntimeLog: () -> Unit,
    onExportThumbnailDiagnostic: () -> Unit,
    /** 导出进行中（写 MediaStore 是异步的）：禁用两个导出按钮，拦连点。 */
    exportInFlight: Boolean,
    /** 本次崩溃报告的落盘路径（确认弹窗显示它，不写提示词）。 */
    crashReportTargetPath: String,
    exportFeedback: String?,
    onDismissExportFeedback: () -> Unit,
    onDismiss: () -> Unit,
    /**
     * 贴底轻提示的抬高量（由宿主按底栏档位算好传进来）。
     *
     * ⚠ 不要在这里写死：设置页曾经**无条件**抬 `BottomTipLift`，
     * 于是停靠档下它比首页的收藏提示高出一截（用户报「两处高度要统一」）。
     */
    snackbarBottomOffset: androidx.compose.ui.unit.Dp = 24.dp,
    /**
     * 悬浮（玻璃）底栏的**内容底部预留**：底栏不占布局位、浮在内容之上，
     * 不留这一截就会出现"滑到底最后一条仍被胶囊压住"（用户报障）。停靠档传 0。
     */
    contentBottomInset: androidx.compose.ui.unit.Dp = 0.dp,
    /**
     * 提示宿主 state：**由首页传入**（全应用只有首页那一处 `TopLevelSnackbarHost`）。
     * 🚫 不许在这里自建 —— 自建就是第二个宿主，同一个抬高量会落在另一个父容器上（两页高度差一个底栏）。
     */
    snackbarHostState: androidx.compose.material3.SnackbarHostState,
) {
    // 位置轮询降频门控（见 SettingsVisibility 注释）：挂在最外层，切子页不撤销
    DisposableEffect(Unit) {
        SettingsVisibility.isOpen = true
        onDispose { SettingsVisibility.isOpen = false }
    }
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
    // ⚠ 只在二级页注册：回到首页这一层的返回由 MainActivity 统一管（它要按「返回预测」开关
    // 决定走预测返回动效还是直接关页）。这里若常驻注册，按 Compose 返回回调的 LIFO 顺序，
    // 它会比 MainActivity 后注册而**吃掉预测返回手势** → 动效永远不播。
    // ⚠ `predictiveBackEnabled` 只决定「走不走动效」，**不能**用来决定「注册不注册」：
    // 关掉返回预测时这个 BackHandler 与下面那个 PredictiveBackHandler 都还在，而设置页
    // 一旦被关闭（`settingsOpen=false`）覆盖层仍在做 300ms 淡出、这个 composable 还活着，
    // 此时系统返回会命中这里的处理器 → 只把 currentGroup 置空（用户看不到任何变化）
    // → 表现就是「按返回没反应 / 回不到项目库、只能一直循环」。
    // 让位条件与 MainActivity 那两处保持一致：`settingsOpen && ...`（由宿主传入）。
    BackHandler(enabled = overlayVisible && currentGroup != null && !predictiveBackEnabled) {
        currentGroup = null
    }

    // 二级页的预测返回：动效作用在**二级页内容**上（离场的是子页，顶栏不动），落地 = 回首页。
    // 与 MainActivity 那个「关设置页」的处理器按 enabled 互斥：本页在 CompositionLocal 树里
    // 更深、注册更晚，两者同时 enabled 时由本处理器先接管（Compose 返回回调是 LIFO）。
    // 这也正是「二级页返回走子页动效、首页返回才关整页」能不加参数就成立的原因。
    val subProgress = remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    val subFling = remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    // 是否处于「点击进入子页」的动画中：进入走首页淡出（参考实现 fadeOut），
    // 不走 scrim；离场才走 scrim。两者同时开会让首页被压暗两次。
    val subEntering = remember { androidx.compose.runtime.mutableStateOf(false) }
    val density = androidx.compose.ui.platform.LocalDensity.current.density
    PredictiveBackHandler(enabled = overlayVisible && currentGroup != null && predictiveBackEnabled) { events ->
        if (subCommitAnimating) {
            // 提交补间进行中：吞掉这一发（连按两次返回 = 想退两层，不是取消上一层）
            events.collect { }
            return@PredictiveBackHandler
        }
        try {
            // 打断语义：从子页**当前的实际位移**续上，不回到 identity（否则已飞走的子页被拽回）
            val from0 = com.guanlan.compare.navigation.PredictiveBackMotion.interruptStart(
                subProgress.floatValue, subFling.floatValue,
            )
            subFling.floatValue = 0f
            subProgress.floatValue = from0
            events.collect {
                subProgress.floatValue = com.guanlan.compare.navigation.PredictiveBackMotion
                    .applyGestureProgress(from0, it.progress)
            }
            // 同页面级/设置页：落地复核「还在这一组」再回首页。补间跑 900ms，
            // 期间用户可能已经点了别的组（`currentGroup` 变了）——无条件置 null 会把新页关掉。
            val departure = currentGroup
            // 同页面级/设置页：置位「已提交」，此后 catch 不得撤销它
            animateSubPage(subProgress, subFling, 1f) {
                if (currentGroup == departure) currentGroup = null
            }
        } catch (e: java.util.concurrent.CancellationException) {
            // 能走到这里的必是「本发被新手指打断」——滑回原位。
            // 旧写法靠一个「已提交」标志挡「上一发的提交」，但本发自己的取消也被它挡住；
            // 而标志只在 onDone 里清、onDone 在被取消时不执行 → 一旦被取消就永久为真，
            // 此后每次取消都不滑回，progress 卡在半路（同页面级那个 bug）。
            animateSubPage(subProgress, subFling, 0f)
        }
    }

    // ── 根层（分组列表）的预测返回：关闭整个设置页 ─────────────────────────────
    // 为什么必须在这里：MainActivity 那条「关设置页」的 BackHandler 带 `!predictiveBackEnabled`，
    // 开关打开后它就整条让位；而上面那条只认 currentGroup != null。两处都不接管时，
    // 停在分组列表按返回会落到系统默认（退出 App）—— 功能性缺口，不是观感问题。
    // 动效：整页**淡 + 轻微缩小**（与二级页/首页的整窗后退一致），不做水平位移。
    val rootProgress = remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    val rootFling = remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    val rootMotion = com.guanlan.compare.navigation.PredictiveBackMotion
    // 提交补间进行中：吞掉新手势（连按两次返回 = 想退两层，不是取消上一层）
    var rootCommitAnimating by remember { androidx.compose.runtime.mutableStateOf(false) }
    PredictiveBackHandler(enabled = overlayVisible && currentGroup == null && predictiveBackEnabled) { events ->
        if (rootCommitAnimating) {
            events.collect { }
            return@PredictiveBackHandler
        }
        // 告诉下层（首页 tab 内容）：第 1 层正在返回 → 它开始补位/被压暗
        com.guanlan.compare.navigation.OverlayBackBackdrop.begin(1, 0, rootProgress, rootFling)
        // 打断起步：从页面**当前实际位移**续上（硬清成 0 会让已飞走的页面被拽回 = 可见跳变）
        val from0 = com.guanlan.compare.navigation.PredictiveBackMotion.interruptStart(
            rootProgress.floatValue, rootFling.floatValue,
        )
        rootFling.floatValue = 0f
        rootProgress.floatValue = from0
        try {
            events.collect {
                rootProgress.floatValue = com.guanlan.compare.navigation.PredictiveBackMotion
                    .applyGestureProgress(from0, it.progress)
                com.guanlan.compare.navigation.logGestureProgress(
                    "settings-root", rootProgress.floatValue,
                )
            }
            // 落地复核：补间期间用户可能已点进某个分组，那就不是「关整页」了
            rootCommitAnimating = true
            animateSubPage(rootProgress, rootFling, 1f) {
                rootCommitAnimating = false
                com.guanlan.compare.navigation.OverlayBackBackdrop.end()
                if (currentGroup == null) onCloseSettings()
            }
        } catch (e: java.util.concurrent.CancellationException) {
            animateSubPage(rootProgress, rootFling, 0f) {
                rootCommitAnimating = false
                com.guanlan.compare.navigation.OverlayBackBackdrop.end()
            }
        }
    }

    // 二级页返回动效作用在**整页**（含顶栏）上，不是只作用在内容列上。
    // 只动内容列时顶栏原地不动，观感是「只有内容在缩放」；主页面那套（CompareScreen 的
    // flipModifier）本来就是套在 Scaffold 上的，这里对齐同一层级。
    // 圆角必须带**设备真实窗口圆角**（这里原先漏了第二个参数，落成 32dp 常量回退值，
    // 而工作区/设置页用的是设备圆角 → 同一次返回里三个页面的圆角不一样 = 用户说的「没统一」）
    val subDeviceCorner = com.guanlan.compare.navigation.rememberDeviceCornerRadiusDp()
    val subFlip = Modifier.graphicsLayer {
        val p = subProgress.floatValue
        val f = subFling.floatValue
        val motion = com.guanlan.compare.navigation.PredictiveBackMotion
        // 进入动画中（子页正在滑入）不缩放：参考 `LyraVoid/FolkPatch` 的
        // `slideInHorizontally(initialOffsetX = { it })` 是**纯位移、无缩放**。
        // 返回/手势路径才缩到 0.9。区分两者靠 subEntering。
        val scale = if (subEntering.value) 1f else motion.foregroundScale(p)
        scaleX = scale
        scaleY = scale
        val shift = motion.foregroundShiftPx(p, size.width)
        translationX = shift + f * (motion.flingTargetPx(size.width) - shift)
        alpha = 1f
        shape = androidx.compose.foundation.shape.RoundedCornerShape(
            motion.foregroundCornerRadiusDp(p, subDeviceCorner).dp,
        )
        clip = true
    }
    // 两层结构（与项目库「底层常驻 + 前景飞走」同一套路）：
    //   底层 = 首页整屏（含自己的顶栏），**恒常驻**；
    //   顶层 = 二级页整屏（含自己的顶栏），离场动效作用在这一整层上。
    // 为什么必须分两层：原实现只有一层 Scaffold、底下什么都没有，离场动效把 alpha 推到 0 后
    // 露出的是更外层 Surface 的底色 = 一整屏空白，也就是用户报的「二级页返回先白屏一下」。
    val rootDeviceCorner = com.guanlan.compare.navigation.rememberDeviceCornerRadiusDp()
    Box(
        // 与设置页二级页**同一套离场变换**（位移 + 缩 0.9 + 设备圆角）：曾一处淡出、一处位移，
        // 用户直接指出「返回效果和设置页的不一样」→ 收进 PredictiveBackMotion.predictivePageBack。
        Modifier.fillMaxSize()
            .predictivePageBack(rootProgress, rootFling, rootDeviceCorner),
    ) {
        // 底层（首页）也要参与推进：手势期间从左侧滑入补位。
        // ⚠ 必须**只在手势期间**挂变换——`backgroundShiftPx(0f, W) = −W`（完全在屏外），
        // 静止时挂上会把首页整页推到屏幕左边（出图门实测：卡片色一个都找不到）。
        // 与工作区那一侧同款（那边也是包在 `if (predictiveFlipOn ...)` 里）。
        val subActive = subProgress.floatValue > 0f || subFling.floatValue > 0f
        val homeShift = if (subActive) {
            Modifier.graphicsLayer {
                val motion = com.guanlan.compare.navigation.PredictiveBackMotion
                val fg = motion.foregroundShiftPx(subProgress.floatValue, size.width) +
                    subFling.floatValue * (motion.flingTargetPx(size.width) -
                        motion.foregroundShiftPx(subProgress.floatValue, size.width))
                translationX = motion.backgroundShiftPx(fg, size.width)
                // 首页自身 alpha **只在点击进入时**淡出（参考实现 `LyraVoid/FolkPatch` 的
                // `NavTransitions.kt`：非底栏路由进入时 `slideOutHorizontally(-it/4) + fadeOut()`）。
                // 返回/手势路径不淡——那条路径靠 scrim 压暗（实测首页亮度 = 1 − 0.5(1−p)，
                // 即首页 alpha 恒 1）。两条通路同时开会双倍压暗。
                alpha = if (subEntering.value) motion.mergedProgress(subProgress.floatValue, subFling.floatValue) else 1f
            }
        } else {
            Modifier
        }
        SettingsLayer(
            contentBottomInset = contentBottomInset,
            title = "设置",
            modifier = homeShift,
        ) {
            SettingsHome(
                onOpen = {
                    // 作废还在跑的补间：只清 progress 不够——上一发补间下一帧就会把它顶回 1
                    // （子页立刻又飞出屏，表现为「点了没反应」）
                    subSettleGeneration++
                    subSettle?.cancel()
                    subSettle = null
                    subFling.floatValue = 0f
                    // 点击进入的动画（参考 `LyraVoid/FolkPatch` 的 `NavTransitions.kt`）：
                    //   子页 `slideInHorizontally(initialOffsetX = { it })` —— 从右缘整屏滑入
                    //   首页 `slideOutHorizontally(targetOffsetX = { -it / 4 }) + fadeOut()`
                    // `subProgress` 的语义是「子页离场进度」（0=子页盖满，1=子页完全离场），
                    // 所以进入 = 从 1 动画到 0：起点子页在屏外右侧（x=W）、首页归位；
                    // 终点子页盖满（x=0）、首页左移 1/4 屏并淡出。
                    subProgress.floatValue = 1f
                    subEntering.value = true
                    currentGroup = it
                    animateSubPage(subProgress, subFling, 0f, entering = true) {
                        subEntering.value = false
                    }
                },
            )
        }
        // 导出反馈弹窗（用户 2026-09-15 要求：日志导出用弹窗通知）。
        // 宿主是本覆盖层自己，不是 MainActivity 的 statusMessage（它的宿主是 Popup，
        // 设置页开着时会被整个盖住等于没提示）。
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
        // 二级页的底层暗化：子页叠在首页之上，离场时首页要被压暗。
        // 与工作区→项目库、工作区→检查页同源（`backgroundScrimAlpha`）——缺这层时
        // 子页飞走、底下首页是全亮的，观感比播放页返回差一档（用户报「底层没有阴影效果」）。
        // scrim 与「首页自身 alpha」是**两条互斥通路**，同时开会双倍压暗：
        //   实测（用户截图两点拟合）返回路径首页亮度 = 1 − 0.5(1−p)，即首页 alpha 保持 1、
        //   只靠 scrim 压暗；而参考实现的点击进入是 `fadeOut()`（首页自己淡），不叠 scrim。
        // 进入段由 subEntering 分流——⚠ 这个标志曾因 onDone 只在 target>=1 回调而永卡 true，
        // 直接导致「其它地方的暗度和播放页回项目页不一致」（scrim 被永久跳过）。
        if (subActive && !subEntering.value) {
            Box(
                Modifier.fillMaxSize().graphicsLayer {
                    alpha = com.guanlan.compare.navigation.PredictiveBackMotion
                        .backgroundScrimAlpha(
                            com.guanlan.compare.navigation.PredictiveBackMotion.mergedProgress(
                                subProgress.floatValue, subFling.floatValue,
                            )
                        )
                }.background(androidx.compose.ui.graphics.Color.Black),
            )
        }
        currentGroup?.let { group ->
            SettingsLayer(
                contentBottomInset = contentBottomInset,
                title = group.title,
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                iconDescription = "返回设置",
                onIconClick = {
                    val departure = currentGroup
                    animateSubPage(subProgress, subFling, 1f) { if (currentGroup == departure) currentGroup = null }
                },
                modifier = subFlip
                    // 顶层要吞掉落在空白处的点击：底层的首页卡片就在同一位置，
                    // 不吞就会「点子页的空白 → 打开了另一个设置组」。
                    // 子项先命中，所以卡片/开关自己的点击不受影响。
                    .pointerInput(Unit) { detectTapGestures { } },
            ) {
                SettingsSubPage(
                    group = group,
                    menuMotion = menuMotion,
                    onMenuMotionChange = onMenuMotionChange,
                    onOpenToolbarEditor = onOpenToolbarEditor,
                    onOpenScope = onOpenScope,
                    onManageFolders = onManageFolders,
                    decoderMode = decoderMode,
                    onDecoderModeChange = onDecoderModeChange,
                    resumeLastState = resumeLastState,
                    onResumeLastStateChange = onResumeLastStateChange,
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
                    gestureSettings = gestureSettings,
                    onGestureSettingsChange = onGestureSettingsChange,
                    dynamicColor = dynamicColor,
                    onDynamicColorChange = onDynamicColorChange,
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
                )
                // 导出反馈不在这里渲染：用户要求用弹窗通知（见下面 exportFeedback 的 AlertDialog）。
            }
        }
    }
}

/** 设置页的一层（整屏）：自己的顶栏 + 限宽居中的可滚动内容。 */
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
    content: @Composable () -> Unit,
) {
    Scaffold(
        modifier = modifier,
        // 设置页现在是**根层整窗页**（表面铺满窗口、含状态栏与导航栏区域）——
        // 所以窗口 inset 必须由**它自己**吃（默认值即可）：归零是"宿主已吃过一次"时的修法，
        // 那时它被收在 Scaffold 内容区里，表面只到状态栏下沿/导航栏上沿（预测返回带不动那两条，用户报障）。
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = snackbarHost,
        topBar = {
            TopAppBar(
                // 字重不在这里定：`Type.kt` 是唯一真源，titleLarge = 22sp/Bold。
                title = { Text(title) },
                navigationIcon = {
                    if (icon != null) {
                        IconButton(onClick = onIconClick) {
                            Icon(icon, iconDescription, modifier = Modifier.size(20.dp))
                        }
                    }
                },
            )
        },
    ) { insets ->
        // 宽屏限宽居中：官方「不要让单栏设置项拉满全宽」；竖屏不足 640 自然回退原宽
        Row(
            Modifier.fillMaxSize().padding(insets),
            horizontalArrangement = Arrangement.Center,
        ) {
            Column(
                Modifier
                    .fillMaxHeight()
                    .width((LocalConfiguration.current.screenWidthDp - 24).dp.coerceAtMost(640.dp))
                    .verticalScroll(rememberScrollState())
                    // 悬浮底栏不占布局位：不留这一截，滚到底最后一条仍被胶囊压住
                    .padding(bottom = contentBottomInset),
            ) {
                content()
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

/**
 * 二级页的返回预测补间：提交滑出 [PredictiveBackMotion.FLING_DURATION_MS] 后 onDone，
 * 取消滑回 [PredictiveBackMotion.CANCEL_DURATION_MS]。与 MainActivity 那套同源同曲线。
 */
/**
 * 二级页进出补间。
 *
 * ⚠ 必须带**代际号 + cancel 句柄**，与设置页那发补间同款（`settingsSettleGeneration`）：
 * 用户「返回设置页然后立即点击设置」时，上一发补间**仍在跑**，下一帧它会把刚清零的
 * progress 顶回 1（页面立刻飞出屏），末尾还要执行它捕获的 `onDone()`（把刚打开的又关掉）。
 * 表现就是「点了没反应」。设置页那处修过同样的坑，这里漏了——同类缺陷一并收口。
 */
private var subSettleGeneration = 0
private var subSettle: android.animation.ValueAnimator? = null

/**
 * 子页提交补间进行中：吞掉新手势。
 *
 * 「连按两次返回」的真实意图是退两层，不是取消上一层；让第二发顶掉第一发的补间，
 * 第一发的导航（onDone）就被丢弃 → 表现为「返回循环、退不出去」。
 * 生命周期**绑在动画本身**（开始置位、结束/取消都清零），不会被取消卡住——
 * 这正是已退役的「已提交标志」（只在 onDone 里清）栽的地方。
 */
private var subCommitAnimating = false

private fun animateSubPage(
    progress: androidx.compose.runtime.MutableFloatState,
    fling: androidx.compose.runtime.MutableFloatState,
    target: Float,
    entering: Boolean = false,
    onDone: () -> Unit = {},
) {
    val from = progress.floatValue
    val duration = when {
        target >= 1f -> com.guanlan.compare.navigation.PredictiveBackMotion.FLING_DURATION_MS
        entering -> com.guanlan.compare.navigation.PredictiveBackMotion.ENTER_DURATION_MS
        else -> com.guanlan.compare.navigation.PredictiveBackMotion.CANCEL_DURATION_MS
    }
    // 作废还在跑的那一发（否则它下一帧顶回 progress、末尾还会执行旧 onDone）
    subSettleGeneration++
    val generation = subSettleGeneration
    subSettle?.cancel()
    subSettle = android.animation.ValueAnimator.ofFloat(0f, 1f).apply {
        this.duration = duration
        // 与工作区/设置页同一真源，不另写一条曲线（用户要求「统一用播放页返回项目页的效果」）
        interpolator = if (target >= 1f) {
            com.guanlan.compare.navigation.PredictiveBackMotion.commitInterpolator()
        } else if (entering) {
            com.guanlan.compare.navigation.PredictiveBackMotion.enterInterpolator()
        } else {
            com.guanlan.compare.navigation.PredictiveBackMotion.cancelInterpolator()
        }
        if (target >= 1f) subCommitAnimating = true
        var cancelled = false
        addUpdateListener { anim ->
            if (generation != subSettleGeneration) return@addUpdateListener
            val t = anim.animatedValue as Float
            progress.floatValue = from + (target - from) * t
            if (target >= 1f) fling.floatValue = t
        }
        addListener(object : android.animation.AnimatorListenerAdapter() {
            override fun onAnimationCancel(animation: android.animation.Animator) { cancelled = true }
            override fun onAnimationEnd(animation: android.animation.Animator) {
                // ⚠ 标记清零必须在代际检查**之前**：代际不匹配就 return 会让「提交中」永久为真，
                // 此后子页返回手势全被吞掉（再也退不回首页）。
                if (target >= 1f) subCommitAnimating = false
                if (cancelled) {
                    // 提交被接管：子页还在台上，两个量都归零——scrim 的条件是
                    // `subActive && !subEntering`（subActive 就是「两个量任一 > 0」），
                    // 留着就会在黑罩下露出已半滑出的子页。与页面级/设置页同口径。
                    progress.floatValue = 0f
                    fling.floatValue = 0f
                    return
                }
                // 被新手势/新补间接管时丢掉收尾，否则会拿旧目标莫名切页
                if (generation != subSettleGeneration) return
                progress.floatValue = target
                fling.floatValue = if (target >= 1f) 1f else 0f
                // ⚠ 这里**不复位**。`graphicsLayer {}` 的块是**绘制期**求值（不是重组期），
                // 同一拍里「把 progress 清 0」与「移除子页层」会让绘制跑在重组之前，
                // 画出一帧 identity 的子页盖在首页上 = 用户报的「从二级页返回会闪一下」。
                // 复位改到**下次打开子页时**（见下面 SettingsHome 的 onOpen），配对成立。
                // ⚠ onDone 必须**无条件**调：原来写成 `if (target >= 1f) onDone()`，
                // 而「点击进入」那发补间 target=0f → 回调永不执行 → `subEntering` 卡在 true
                // → 首页 alpha 恒 0（返回时先闪一帧空白）+ scrim 被 `!subEntering` 永久关掉
                // （用户报的「其它地方的暗度和播放页回项目页不一致」）。
                onDone()
            }
        })
        start()
    }
}

/** 设置首页：一段一类的分段列表，整段可点。标题在顶栏，页内不再重复。 */
@Composable
private fun SettingsHome(onOpen: (SettingsGroup) -> Unit) {
    // ⚠ 必须走 SettingsSegmentColumn（带 3dp 段间距）：直接塞进普通 Column 时段与段相连，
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
                            Text(group.title, style = MaterialTheme.typography.bodyLarge)
                            Text(
                                group.summary,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowForwardIos,
                            null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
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
    menuMotion: com.guanlan.compare.ui.MenuMotion,
    onMenuMotionChange: (com.guanlan.compare.ui.MenuMotion) -> Unit,
    onOpenToolbarEditor: () -> Unit,
    onOpenScope: () -> Unit,
    onManageFolders: () -> Unit,
    decoderMode: DecoderMode,
    onDecoderModeChange: (DecoderMode) -> Unit,
    resumeLastState: Boolean,
    onResumeLastStateChange: (Boolean) -> Unit,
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
    tonePalette: List<Int>,
    onTonePaletteChange: (List<Int>) -> Unit,
    screenOrientation: Int,
    onScreenOrientationChange: (Int) -> Unit,
    toolbarGlassMode: com.guanlan.compare.feature.compare.ToolbarGlassMode,
    onToolbarGlassModeChange: (com.guanlan.compare.feature.compare.ToolbarGlassMode) -> Unit,
    /** 控制面板玻璃（外观页，**独立于工具栏档位**）。不可给默认值：漏传必须编译失败 */
    panelGlassMode: com.guanlan.compare.feature.compare.PanelGlassMode,
    onPanelGlassModeChange: (com.guanlan.compare.feature.compare.PanelGlassMode) -> Unit,
    sliderGlassMode: com.guanlan.compare.feature.compare.SliderGlassMode,
    onSliderGlassModeChange: (com.guanlan.compare.feature.compare.SliderGlassMode) -> Unit,
    /** 首页底栏观感（MD3 或两档胶囊玻璃）。不可给默认值：漏传必须编译失败 */
    bottomBarStyle: com.guanlan.compare.ui.glass.BottomBarStyle,
    onBottomBarStyleChange: (com.guanlan.compare.ui.glass.BottomBarStyle) -> Unit,
    gestureSettings: com.guanlan.compare.playback.GestureSettings,
    onGestureSettingsChange: (com.guanlan.compare.playback.GestureSettings) -> Unit,
    dynamicColor: Boolean,
    onDynamicColorChange: (Boolean) -> Unit,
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
) {
    Column(Modifier.padding(top = 8.dp)) {
        when (group) {
            SettingsGroup.PLAYBACK -> PlaybackSection(
                decoderMode, onDecoderModeChange,
                resumeLastState, onResumeLastStateChange,
                notificationsGranted, onOpenNotificationSettings,
            )
            SettingsGroup.LIBRARY -> LibrarySection(
                onOpenScope = onOpenScope,
                onManageFolders = onManageFolders,
            )
            SettingsGroup.APPEARANCE -> AppearanceSection(
                menuMotion = menuMotion,
                onMenuMotionChange = onMenuMotionChange,
                themeMode = themeMode, onThemeModeChange = onThemeModeChange,
                toneSeed, onToneSeedChange, customSeed, onCustomSeedChange,
                tonePalette, onTonePaletteChange,
                screenOrientation, onScreenOrientationChange,
                toolbarGlassMode, onToolbarGlassModeChange,
                panelGlassMode, onPanelGlassModeChange,
                sliderGlassMode, onSliderGlassModeChange,
                bottomBarStyle, onBottomBarStyleChange,
                onOpenToolbarEditor = onOpenToolbarEditor,
                dynamicColor = dynamicColor, onDynamicColorChange = onDynamicColorChange,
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
            SettingsGroup.ABOUT -> AboutSection()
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
private fun LibrarySection(onOpenScope: () -> Unit, onManageFolders: () -> Unit) {
    SettingsSegmentColumn {
        SettingsSegment(index = 0, count = 2) {
            ScopeEntryRow("显示范围", "只显示指定目录里的视频", onOpenScope)
        }
        SettingsSegment(index = 1, count = 2) {
            ScopeEntryRow("管理文件夹", "排除不想在媒体库里看到的目录", onManageFolders)
        }
    }
}

/** 打开面板的一行：主标题 + 副标题 + 右箭头（与目录树的展开行同形）。 */
@Composable
private fun ScopeEntryRow(title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 16.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(
            Icons.Default.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun PlaybackSection(
    decoderMode: DecoderMode,
    onDecoderModeChange: (DecoderMode) -> Unit,
    resumeLastState: Boolean,
    onResumeLastStateChange: (Boolean) -> Unit,
    /** 后台播放通知权限是否已开启（Android 13+ 才有这条运行时权限）。不可给默认值：漏传必须编译失败 */
    notificationsGranted: Boolean,
    /** 打开系统设置的本应用通知页。不可给默认值：漏传必须编译失败 */
    onOpenNotificationSettings: () -> Unit,
) {
    // 每项各自一段：段与段之间只有 3dp，等同参考图里「一条列表被细缝分成若干段」
    SettingsSegmentColumn {
        SettingsSegment(index = 0, count = 3) {
            SettingLabel("解码方式")
            // **下拉（Exposed Dropdown 形态）**：平时只显示**当前值**，点一下才把选项弹出来挑。
            // 为什么不用 `ExposedDropdownMenuBox`：那是实验 API，收益（只是外观）不足以引入；
            // 用稳定版 `DropdownMenu` + 一个可点行，形态与语义一致。
            // 为什么改：原来的 `ChoiceBlockGroup` 是分段选择器 —— 三个选项**全摊在明面上**，
            // 用户说「现在是展开的，我要点一下才弹出来」（2026-10-18）。
            var decoderMenuOpen by remember { mutableStateOf(false) }
            // 箭头展开时转 180°：动画规格走 Motion.kt 的纪律（减动效当帧到位）
            val chevronRotation by animateFloatAsState(
                targetValue = if (decoderMenuOpen) 180f else 0f,
                animationSpec = rememberContentSwitchSpec(),
                label = "decoderChevron",
            )
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.small)
                    .clickable { decoderMenuOpen = true }
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    decoderMode.label,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                // ⚠ 锚点必须**只包箭头**：`DropdownMenu` 锚的是父布局节点，把它放进整行
                // `fillMaxWidth` 的容器里，菜单会从**行的左边缘**弹出（用户 2026-10-18 报
                // 「出现位置怎么不会跟随点击位置变化」）。包住行尾这一小块 → 菜单贴着右侧向下展开。
                Box {
                    Icon(
                        Icons.Filled.ArrowDropDown,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .size(24.dp)
                            .rotate(chevronRotation),
                    )
                    AppDropdownMenu(
                        expanded = decoderMenuOpen,
                        onDismissRequest = { decoderMenuOpen = false },
                    ) {
                        DecoderMode.entries.forEach { mode ->
                            val selected = mode == decoderMode
                            DropdownMenuItem(
                                leadingIcon = {
                                    // 当前值型下拉用单选圈表达选中（参考图 1262）；`onClick = null`
                                    // 让整行负责点击，圆圈只是指示，不是第二个点击目标
                                    RadioButton(selected = selected, onClick = null)
                                },
                                text = {
                                    Text(
                                        mode.label,
                                        fontWeight = if (selected) FontWeight.SemiBold else null,
                                    )
                                },
                                onClick = {
                                    onDecoderModeChange(mode)
                                    decoderMenuOpen = false
                                },
                            )
                        }
                    }
                }
            }
        }
        SettingsSegment(index = 1, count = 3) {
            SettingsSwitchRow("回到上次播放状态", "重开会话时恢复到上次播放位置与独立态", resumeLastState, onResumeLastStateChange)
        }
        SettingsSegment(index = 2, count = 3) {
            SettingLabel("后台播放通知")
            Row(
                Modifier.fillMaxWidth().padding(top = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (notificationsGranted) "已开启" else "未开启：后台播放时通知栏里看不到它",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                // 行内控件不随值出现/消失（docs/rules-ui.md）：不可用只能用 `enabled = false` 表达，
                // 不得写成 `if (!notificationsGranted) { TextButton(...) }`
                TextButton(onClick = onOpenNotificationSettings, enabled = !notificationsGranted) {
                    Text("去开启")
                }
            }
        }
    }
}

@Composable
private fun AppearanceSection(
    menuMotion: com.guanlan.compare.ui.MenuMotion,
    onMenuMotionChange: (com.guanlan.compare.ui.MenuMotion) -> Unit,
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
    toneSeed: ToneSeed,
    onToneSeedChange: (ToneSeed) -> Unit,
    customSeed: Int?,
    onCustomSeedChange: (Int?) -> Unit,
    tonePalette: List<Int>,
    onTonePaletteChange: (List<Int>) -> Unit,
    screenOrientation: Int,
    onScreenOrientationChange: (Int) -> Unit,
    toolbarGlassMode: com.guanlan.compare.feature.compare.ToolbarGlassMode,
    onToolbarGlassModeChange: (com.guanlan.compare.feature.compare.ToolbarGlassMode) -> Unit,
    /** 控制面板玻璃（外观页，**独立于工具栏档位**）。不可给默认值：漏传必须编译失败 */
    panelGlassMode: com.guanlan.compare.feature.compare.PanelGlassMode,
    onPanelGlassModeChange: (com.guanlan.compare.feature.compare.PanelGlassMode) -> Unit,
    sliderGlassMode: com.guanlan.compare.feature.compare.SliderGlassMode,
    onSliderGlassModeChange: (com.guanlan.compare.feature.compare.SliderGlassMode) -> Unit,
    /** 首页底栏观感（MD3 或两档胶囊玻璃）。不可给默认值：漏传必须编译失败 */
    bottomBarStyle: com.guanlan.compare.ui.glass.BottomBarStyle,
    onBottomBarStyleChange: (com.guanlan.compare.ui.glass.BottomBarStyle) -> Unit,
    onOpenToolbarEditor: () -> Unit,
    dynamicColor: Boolean,
    onDynamicColorChange: (Boolean) -> Unit,
    colorStyle: ColorStyle,
    onColorStyleChange: (ColorStyle) -> Unit,
    colorSpecVersion: ColorSpecVersion,
    onColorSpecVersionChange: (ColorSpecVersion) -> Unit,
) {
    // 分组（用户要求「功能组做出分区」）：**每组一张卡**，组标题在卡上方。
    // 组 = 「同一类设置」；组内段间距 2dp（沿用原规格），组间距 GroupGap 明显更大——
    // 分区感来自「卡片边界 + 更大留白」，而不是只靠标题文字。
    // ⚠ 段序号必须在**组内**重新计数（index/count 按组算），否则组内首段拿不到 16dp 外角、
    //    整页会读成「一条被细缝切开的列表」而不是「若干张卡」。
    val monetAvailable = monetSupported()
    // 莫奈开启时色调置灰（2-a / 本轮 Q3=B：**保持置灰、不隐藏**）。
    // ⚠ 色彩风格**不再**随之置灰：壁纸色只是换个种子，风格算法照样生效
    //   （用户实测「开启莫奈取色时色彩风格用不了」——那是多余限制，已取消）。
    val dynamicOn = dynamicColor && monetAvailable

    AppearanceGroupCard(AppearanceGroup("深浅色模式", "快速切换浅色和深色", segments = 2)) {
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

    AppearanceGroupCard(AppearanceGroup("主题颜色", "调整动态取色、主题色和色彩规范", segments = 2)) {
        SettingsSegment(index = 0, count = 2) {
            // API < 31 无 Monet：置灰明示「需要 Android 12」，而不是给一个看着能用、
            // 点了没反应的开关（本项目纪律：设置项开关必须真的有效）。
            Column(Modifier.alpha(if (monetAvailable) 1f else DisabledAlpha)) {
                SettingsSwitchRow(
                    title = "莫奈取色",
                    hint = if (monetAvailable) "取系统壁纸主色作为色调，自动跟随壁纸变化"
                    else "需要 Android 12 及以上系统",
                    checked = dynamicOn,
                    // 不支持的机型上🈲 不写 onChange：写了就等于留一条静默失效的路径
                    onChange = { if (monetAvailable) onDynamicColorChange(it) },
                )
            }
        }
        SettingsSegment(index = 1, count = 2) {
            SettingLabel("色调")
            ToneSection(
                toneSeed = toneSeed,
                onToneSeedChange = onToneSeedChange,
                customSeed = customSeed,
                onCustomSeedChange = onCustomSeedChange,
                tonePalette = tonePalette,
                onTonePaletteChange = onTonePaletteChange,
                // 色点必须显示**当前档位**下的主色，🚫 不读 isSystemInDarkTheme()
                isDark = themeMode.resolveDark(isSystemInDarkTheme()),
                colorStyle = colorStyle,
                colorSpecVersion = colorSpecVersion,
                enabled = !dynamicOn,
            )
        }
    }

    AppearanceGroupCard(AppearanceGroup("色彩风格", "整套配色的生成算法，动态取色时也生效", segments = 1)) {
        SettingsSegment(index = 0, count = 1) {
            // 横排可滚动胶囊（照参考实现 FolkPatch 的 ColorStylePicker）：9 种全放、一眼扫完。
            // 为什么不用纵向列表：9 项会把设置页撑得很长，而每项只需两字标签即可自明。
            ChoiceScrollRow(
                labels = ColorStyle.entries.map { it.label },
                selectedIndex = ColorStyle.entries.indexOf(colorStyle),
                // ⚠ 不随莫奈置灰：风格在莫奈下仍生效
                enabled = true,
                onSelect = { onColorStyleChange(ColorStyle.entries[it]) },
            )
        }
    }

    AppearanceGroupCard(AppearanceGroup("色彩空间", "Material 色彩规范版本", segments = 1)) {
        SettingsSegment(index = 0, count = 1) {
            // 两格并排分段（照参考实现 FolkPatch 的 ColorStandardSelector）。
            // 只两项且不需要副标题，用均分块式即可；走 ChoiceBlockGroup 复用统一几何。
            ChoiceBlockGroup(Modifier.fillMaxWidth().padding(top = 2.dp)) {
                ColorSpecVersion.entries.forEach { spec ->
                    ChoiceBlock(
                        label = spec.label,
                        selected = spec == colorSpecVersion,
                        onClick = { onColorSpecVersionChange(spec) },
                        icon = if (spec == ColorSpecVersion.SPEC_2025) Icons.Default.AutoAwesome
                        else Icons.Default.Build,
                    )
                }
            }
        }
    }

    AppearanceGroupCard(AppearanceGroup("界面", "工具栏、面板、滑块条与底栏观感、内容编辑", segments = 5)) {
        SettingsSegment(index = 0, count = 5) {
            SettingLabel("工具栏观感")
            // 走 AdaptiveChoiceRow：320dp + 200% 字阶下「液态玻璃」4 字均分会被压成「…」，
            // 该组件会自动改走横向滚动（与主题模式同一套，不重复实现）。
            val modes = com.guanlan.compare.feature.compare.ToolbarGlassMode.entries
            AdaptiveChoiceRow(
                labels = modes.map { it.label },
                selectedIndex = modes.indexOf(toolbarGlassMode),
                onSelect = { onToolbarGlassModeChange(modes[it]) },
            )
        }
        SettingsSegment(index = 1, count = 5) {
            // 面板玻璃：与工具栏**各自独立**三档（用户 2026-09-26 拍板）。
            // 同样走 AdaptiveChoiceRow：320dp + 200% 字阶下「液态玻璃」4 字均分会被压成「…」。
            SettingLabel("面板观感")
            val panelModes = com.guanlan.compare.feature.compare.PanelGlassMode.entries
            AdaptiveChoiceRow(
                labels = panelModes.map { it.label },
                selectedIndex = panelModes.indexOf(panelGlassMode),
                onSelect = { onPanelGlassModeChange(panelModes[it]) },
            )
        }
        SettingsSegment(index = 2, count = 5) {
            // 滑块条（音量条 + 亮度条**共用**这一档，用户 2026-10-05 拍板）。
            // 同样走 AdaptiveChoiceRow：320dp + 200% 字阶下「液态玻璃」4 字均分会被压成「…」。
            SettingLabel("滑块条观感")
            val sliderModes = com.guanlan.compare.feature.compare.SliderGlassMode.entries
            AdaptiveChoiceRow(
                labels = sliderModes.map { it.label },
                selectedIndex = sliderModes.indexOf(sliderGlassMode),
                onSelect = { onSliderGlassModeChange(sliderModes[it]) },
            )
        }
        SettingsSegment(index = 3, count = 5) {
            // 与 SettingsSwitchRow 同构：说明在左、控件在右（整行也可点，图标只是视觉入口）
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { onOpenToolbarEditor() },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f).padding(end = 16.dp)) {
                    Text("编辑工具栏", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "选择底部工具栏显示哪些功能，长按可拖动排序",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Icon(Icons.Default.Edit, null, modifier = Modifier.size(20.dp))
            }
        }
        SettingsSegment(index = 4, count = 5) {
            // 首页底栏：默认 MD3 标准 NavigationBar（不透明、占位），另两档是**悬浮胶囊**玻璃。
            // 与工具条/面板/滑块条共用同一套玻璃基础设施，但底栏高 64dp，折射带按高度 25% 取 16dp
            // —— 照抄别处的绝对值会让折射带只占 19%，退化成一条发丝。
            SettingLabel("底栏观感")
            val barStyles = com.guanlan.compare.ui.glass.BottomBarStyle.entries
            AdaptiveChoiceRow(
                labels = barStyles.map { it.label },
                selectedIndex = barStyles.indexOf(bottomBarStyle),
                onSelect = { onBottomBarStyleChange(barStyles[it]) },
            )
        }
    }

    // ── 菜单动效（用户 2026-10-21 要求做成 App 内可选项）─────────────────────────
    // 原型 mockups/menu-expand-effects.html 里 ⑤~⑧ 四种效果 × 640/920 两档；
    // 退场时长按 3A 取展开的 60%（展开很慢时收回不能一样慢）。
    AppearanceGroupCard(AppearanceGroup("菜单动效", "下拉菜单展开的效果与时长", segments = 1)) {
        SettingsSegment(index = 0, count = 1) {
            SettingLabel("展开效果")
            var motionMenuOpen by remember { mutableStateOf(false) }
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.small)
                    .clickable { motionMenuOpen = true }
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    menuMotion.label,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                // 锚点只包箭头（见 rules-ui「下拉菜单统一观感」）
                Box {
                    Icon(
                        Icons.Filled.ArrowDropDown,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(24.dp),
                    )
                    AppDropdownMenu(
                        expanded = motionMenuOpen,
                        onDismissRequest = { motionMenuOpen = false },
                    ) {
                        com.guanlan.compare.ui.MenuMotion.entries.forEach { option ->
                            val selected = option == menuMotion
                            DropdownMenuItem(
                                leadingIcon = { RadioButton(selected = selected, onClick = null) },
                                text = {
                                    Text(
                                        option.label,
                                        fontWeight = if (selected) FontWeight.SemiBold else null,
                                    )
                                },
                                onClick = {
                                    onMenuMotionChange(option)
                                    motionMenuOpen = false
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

/** 组间距：明显大于组内段间距 2dp，分区感主要来自它。 */
private val AppearanceGroupGap = 20.dp

/** 外观页的一个分组：标题 + 副标题 + 段数（段数用于在组内算首末圆角）。 */
private data class AppearanceGroup(val title: String, val subtitle: String, val segments: Int)

/**
 * 一张组卡：标题/副标题在卡**上方**，下面是该组的段列（组内 2dp、组间 [AppearanceGroupGap]）。
 *
 * 为什么标题不放进卡里：段的规格只有一套（`padding 16/12` + 段底色），把标题做成段会多出
 * 第二套行规格；标题压在卡上方同样达成参考图的分区读感，且不破坏既有几何与出图门。
 */
@Composable
private fun AppearanceGroupCard(group: AppearanceGroup, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = AppearanceGroupGap)) {
        Column(Modifier.fillMaxWidth().padding(start = 16.dp, bottom = 6.dp)) {
            Text(group.title, style = MaterialTheme.typography.bodyLarge)
            Text(
                group.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) { content() }
    }
}

@Composable
private fun ThemeModeChoiceRow(themeMode: ThemeMode, onThemeModeChange: (ThemeMode) -> Unit) {
    // 主题揭示动画：把**点击位置**上报给宿主，让它从那里向外扩散。
    // 位置必须换算到**组合根**坐标（宿主据此减自身位置）：`pointerInput` 给的是本节点
    // 局部坐标，故先记下行在根中的位置，相加得到点击处在根中的坐标。
    // 🚫 不要省掉 `positionInRoot` 直接用局部坐标：设置页有段内边距与卡片圆角，
    // 局部坐标会让圆心偏到左上角（实测偏差可达整段高度）。
    val trigger = LocalThemeRevealTrigger.current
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
                val origin = tapInRow.value?.let { rowPosInRoot.value + it }
                if (origin != null) trigger?.invoke(origin)
                onThemeModeChange(ThemeMode.entries[index])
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
    val labelPadding = 16.dp
    val measured = androidx.compose.ui.text.rememberTextMeasurer()
    val style = MaterialTheme.typography.bodyMedium
    // 选项文字**完整**排下所需宽度：标签真实测宽 + 左右各 8dp padding。
    // 用 TextMeasurer 而不是「字数 × 估值」：不同字体/字阶下同字数宽度不同。
    val widest = labels.maxOf { measured.measure(it, style).size.width }
    val requiredEach = with(androidx.compose.ui.platform.LocalDensity.current) { widest.toDp() } + labelPadding
    // 用 BoxWithConstraints 实测容器，而不是按屏幕宽手算（手算要扣段内边距、卡片、限宽 640dp，
    // 多一处会漂移的估算）。
    BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 2.dp)) {
        val perItem = (maxWidth - 4.dp * (labels.size - 1)) / labels.size
        if (perItem >= requiredEach) {
            ChoiceBlockGroup(Modifier.fillMaxWidth()) {
                labels.forEachIndexed { i, label ->
                    ChoiceBlock(label, selected = i == selectedIndex, onClick = { onSelect(i) })
                }
            }
        } else {
            // 无限宽约束里🚫 不能均分（weight 恒为 0），必须 distribute = false + itemMinWidth。
            // 两侧渐隐走统一实现 ScrollFadeBox（原先只做右侧，且用被 LiquidGlass 注释否定的
            // background(Brush) 写法——叠底色会出硬台阶）。
            val scrollState = rememberScrollState()
            ScrollFadeBox(scrollState = scrollState, fadeHeight = 44.dp) { rowModifier ->
                ChoiceBlockGroup(rowModifier, distribute = false, itemMinWidth = requiredEach) {
                    labels.forEachIndexed { i, label ->
                        ChoiceBlock(label, selected = i == selectedIndex, onClick = { onSelect(i) })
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
    gestures: com.guanlan.compare.playback.GestureSettings,
    onChange: (com.guanlan.compare.playback.GestureSettings) -> Unit,
    // 原在「播放」组，但它描述的是**返回手势**的动效，与解码/续播无关 —— 挪到手势组
    predictiveBackEnabled: Boolean,
    onPredictiveBackEnabledChange: (Boolean) -> Unit,
) {
    // 每项一段（与参考图一致：开关行各自成段、段间 3dp 细缝）
    val switches: List<Triple<String, String, Pair<Boolean, (Boolean) -> Unit>>> = listOf(
        Triple("音量手势", "右半屏上下滑动调该路音量", gestures.volumeEnabled to { v: Boolean -> onChange(gestures.copy(volumeEnabled = v)) }),
        Triple("亮度手势", "左半屏上下滑动调屏幕亮度", gestures.brightnessEnabled to { v: Boolean -> onChange(gestures.copy(brightnessEnabled = v)) }),
        Triple("记住亮度", "下次启动沿用亮度", gestures.rememberBrightness to { v: Boolean -> onChange(gestures.copy(rememberBrightness = v)) }),
        Triple("滑动进退", "左右滑动控制进度", gestures.seekEnabled to { v: Boolean -> onChange(gestures.copy(seekEnabled = v)) }),
        Triple("双指缩放", "两根手指放大/缩小画面；放大后双击复位、其余手势暂停", gestures.pinchZoomEnabled to { v: Boolean -> onChange(gestures.copy(pinchZoomEnabled = v)) }),
        Triple("双击进退", "双击屏幕左/右边缘后退/前进", gestures.doubleTapSeekEnabled to { v: Boolean -> onChange(gestures.copy(doubleTapSeekEnabled = v)) }),
    )
    val total = switches.size + 2
    SettingsSegmentColumn {
        switches.forEachIndexed { index, (title, hint, state) ->
            SettingsSegment(index = index, count = total) {
                SettingsSwitchRow(title, hint, state.first, state.second)
            }
        }
        SettingsSegment(index = switches.size, count = total) {
            SettingLabel("双击时间间隔")
            // 6 档在窄屏放不下：横向滚动兜底。横向滚动里 **不能均分**（无限宽约束下 weight 恒为 0）。
            // 两侧渐隐 = 「这个方向还有档位」的提示（真机报障：只看得出 4 档、不知道后面还有）。
            // 滑到尽头那一侧渐隐自动消失，所以它不会骗人。走统一实现 ScrollFadeBox。
            val scrollState = rememberScrollState()
            ScrollFadeBox(scrollState = scrollState, fadeHeight = 40.dp) { rowModifier ->
                ChoiceBlockGroup(rowModifier, distribute = false, itemMinWidth = 72.dp) {
                    com.guanlan.compare.playback.GestureSettings.doubleTapSeekOptionsSec.forEach { sec ->
                        ChoiceBlock(
                            "$sec 秒",
                            selected = gestures.doubleTapSeekMs == sec * 1000L,
                            onClick = { onChange(gestures.copy(doubleTapSeekMs = sec * 1000L)) },
                        )
                    }
                }
            }
        }
        SettingsSegment(index = switches.size + 1, count = total) {
            SettingsSwitchRow(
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
                // 🚫 不再显示「无记录」：按钮的亮/灰已经表达有没有东西可导（用户 2026-09-23 要求去掉）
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
                Switch(
                    checked = recording,
                    // 拨开**立即生效**，同时弹一条提示告知适用范围——是「提示」不是「确认」：
                    // 日志只覆盖最近约 10.7 分钟且不跨重启，不说清楚用户会拿着残缺日志做因果推断。
                    // 🚫 不要做成「先确认再开始」：那样开关拨到位了实际没在记，状态与开关不一致。
                    // 轻提示只用四个字（用户 2026-09-23 要求），🚫 不附任何说明词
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
            // 内容 = 报告路径（用户 2026-09-23 要求），🚫 不要写「导出后会清除」这类提示词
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
    // ⚠ 关闭只收起弹窗，**不清空**：清空只发生在导出成功后（见 RuntimeLog.clear 的调用点）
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
 * ⚠ 版本号同时出现在**首页页脚**（排查「手上是哪个包」要第一屏可见）。
 */
@Composable
private fun AboutSection() {
    var showLicenses by remember { mutableStateOf(false) }
    SettingsSegmentColumn {
        SettingsSegment(index = 0, count = 2) {
            DiagnosticRow(label = "版本") {
                Text(
                    buildVariantLabel(),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontFamily = FontFamily.Monospace,
                )
            }
        }
        SettingsSegment(index = 1, count = 2) {
            DiagnosticRow(label = "开源许可") {
                TextButton(onClick = { showLicenses = true }) { Text("查看") }
            }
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
}

/** 依赖清单（与 `app/build.gradle.kts` / `gradle/libs.versions.toml` 一致）。 */
private val OPEN_SOURCE_LICENSES = """本应用使用以下开源组件：

AndroidX Media3 (ExoPlayer) — Apache License 2.0
Copyright (C) The Android Open Source Project

Jetpack Compose / Material 3 — Apache License 2.0
Copyright (C) The Android Open Source Project

Kotlin & kotlinx.coroutines — Apache License 2.0
Copyright (C) JetBrains s.r.o.

AndroidX 其它组件（Activity / Lifecycle / Core）— Apache License 2.0

完整许可文本见 https://www.apache.org/licenses/LICENSE-2.0""".trimIndent()

/** 设置页的「标题 + 说明 + 开关」行。 */
@Composable
private fun SettingsSwitchRow(
    title: String,
    hint: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            // 不设 heightIn(min)：段内 12dp×2 + 标题/副标题两行已达 65dp，远高于 48dp 触控目标；
            // 留着它会让开关行（48+24=72dp）比导航卡（41.5+24=65.5dp）高一档，同屏两种高度
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) { onChange(!checked) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 16.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Spacer(Modifier.height(4.dp))
            Text(
                hint,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun SettingLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    )
}
