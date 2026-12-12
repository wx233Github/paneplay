package com.paneplay.feature.compare

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallMerge
import androidx.compose.material.icons.automirrored.filled.CallSplit
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.BrightnessMedium
import androidx.compose.material.icons.filled.CallMerge
import androidx.compose.material.icons.filled.CallSplit
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material.icons.filled.ViewColumn
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.PopupPositionProvider
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.paneplay.diagnostics.RecompositionProbe
import com.paneplay.ui.glass.SliderGlassMode
import com.paneplay.ui.glass.ToolbarGlassMode
import com.paneplay.ui.theme.rememberReducedMotion
import com.paneplay.ui.theme.scrollFadeMask
import kotlin.math.roundToInt

/** 基准 `.popover` 定位：固定屏幕右上角（top:64 right:12）。 */
private class FixedTopEndPopoverPositionProvider(
    private val marginPx: Int,
    private val topPx: Int,
) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset = IntOffset(
        (windowSize.width - popupContentSize.width - marginPx).coerceAtLeast(marginPx),
        topPx,
    )
}

/**
 * `onGloballyPositioned` 给的 `boundsInWindow()` 是浮点 `androidx.compose.ui.geometry.Rect`，
 * 而 `PopupPositionProvider.calculatePosition` 要 `IntRect`：换算只做一次、只在这里做。
 */
internal fun androidx.compose.ui.geometry.Rect.toIntRect(): IntRect =
    IntRect(left.roundToInt(), top.roundToInt(), right.roundToInt(), bottom.roundToInt())

/** 工具栏里那两条滑块弹层（音量 / 亮度）。承载点见 [ToolbarSliderPopoverOverlay]。 */
internal enum class ToolbarSliderPopover { VOLUME, BRIGHTNESS }

internal class ToolbarPopoverPositionProvider(
    private val vertical: Boolean,
    private val gapPx: Int,
) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val x = if (vertical) {
            (anchorBounds.left - popupContentSize.width - gapPx).coerceAtLeast(gapPx)
        } else {
            ((windowSize.width - popupContentSize.width) / 2).coerceAtLeast(gapPx)
        }
        // 竖屏工具条胶囊在屏幕底部：弹层必须在按钮**上方**，往下弹会出屏
        val y = if (vertical) {
            anchorBounds.top + gapPx
        } else {
            (anchorBounds.top - popupContentSize.height - gapPx).coerceAtLeast(gapPx)
        }
        return IntOffset(x, y)
    }
}

/** 工具条胶囊（账本：胶囊化）：高 48dp + 上下外边距 8dp，脚位 64dp。 */
internal val ToolbarCapsuleMargin = 8.dp

internal val ToolbarCapsuleHeight = 48.dp

internal val ToolbarFootprint = ToolbarCapsuleHeight + ToolbarCapsuleMargin * 2

/** 胶囊宽度上限：宽屏（≥600dp）下收成居中一条，不要变成横跨页面的带子（参考实现两侧各留 50dp 的同一意图） */
internal val ToolbarCapsuleMaxWidth = 560.dp

/** 滚动布局内容底部内缩：脚位 + 一点余量，滚到底时胶囊落进空档而非压住内容。 */
internal val ToolbarScrollInset = ToolbarFootprint + 16.dp

/**
 * 胶囊外壳：`DEFAULT` 档 = 现状不透明 surfaceContainerHigh + 圆角 + 轻阴影。
 *
 * `FROSTED`/`LIQUID` 档改画玻璃（采样 [glassBackdrop] 做模糊 / 折射 / 高光 / 阴影 + 半透明表面色）。
 * **不给默认值**：默认值会让调用点漏传时静默回落成「默认档」，与用户主动选择无法区分
 * （同 `controls`/`anySourcePlaying` 的理由）。
 */
@Composable
internal fun ToolbarCapsule(
    modifier: Modifier = Modifier,
    glassMode: ToolbarGlassMode,
    glassBackdrop: LayerBackdrop?,
    content: @Composable () -> Unit,
) {
    val capsuleShape = MaterialTheme.shapes.large
    Box {
        if (!glassMode.isGlass || glassBackdrop == null) {
            Surface(
                modifier = modifier,
                shape = capsuleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 0.dp,
                // 不画投影（用户 2026-12-13）：四角那圈暗影看着像脏边；玻璃分支同样关掉（见下方 toolbarGlass）。
                shadowElevation = 0.dp,
            ) {
                content()
            }
        } else {
            // 玻璃分支：形状与默认档同一个 shapes.large（透镜要求 CornerBasedShape，RoundedCornerShape 满足）。
            // 库在测量阶段自带 clip(shape)，内容不会越出圆角，无需再套 Surface。
            Box(
                modifier = modifier.toolbarGlass(
                    mode = glassMode,
                    backdrop = glassBackdrop,
                    shape = capsuleShape,
                    surfaceColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    // 与默认档同一口径：不画投影。
                    drawShadow = false,
                ),
            ) {
                content()
            }
        }
    }
}

@Composable
internal fun WorkspaceToolbar(
    vertical: Boolean,
    displayMode: ComparisonDisplayMode,
    onDisplayModeChange: (ComparisonDisplayMode) -> Unit,
    /** 任一路在播。**不带默认值**：带默认值会让中间层漏传时静默回落到错误值（本项目 gestures 漏传六轮） */
    anySourcePlaying: Boolean,
    /**
     * 全部活动路已播完（`activePlayers` 全 `STATE_ENDED`，与 `togglePlayback`
     * 全播完分支同判据）。左固定键据此从「播放全部」切到「重播全部」——原先全播完时它仍显示
     * `PlayArrow` +「播放全部」，用户看不出点下去是从头重播。**不带默认值**，理由同上。
     */
    allEnded: Boolean,
    /** 工具栏功能项的显示与顺序（用户可在「编辑工具栏」里改） */
    toolbarConfig: ToolbarConfig,
    onPlayPause: () -> Unit,
    /** 工具条同步/异步作用域：同步档单路操作转发全局，异步档仅本路 */
    allSourcesAsync: Boolean,
    onScopeChange: (Boolean) -> Unit,
    /** 同步恢复（复位：回同步档 + 清单路速度 + 全体重对齐） */
    onSyncRestore: () -> Unit,
    /** 自动重播（autoReplay，播完回到片头；与面板的「区间循环」A-B 无关） */
    autoReplay: Boolean = false,
    onAutoReplayChange: (Boolean) -> Unit = {},
    audioVolumePercent: Long,
    onAudioVolumeChange: (Long) -> Unit,
    isMuted: Boolean,
    onMuteChange: (Boolean) -> Unit,
    /**
     * 屏幕亮度 0f~1f。**传 lambda 不传值**：手势的 pointerInput 闭包键不含 `controls`，
     * 按值捕获的数值永远停在创建那一刻（亮度手势「摆动后弹回 100%」的真根因）。
     * 传 `{ screenBrightness }` 时每次调用都读委托属性的当前值，与 `isSourcePlaying` 同构。
     */
    onToggleScreenOrientation: () -> Unit,
    /**
     * 单路控件集：亮度弹层与视频表面手势读同一份 brightness（避免两份状态漂移）。
     * **不带默认值**：带默认值会让中间层漏传时静默回落成「全惰性空控件」（本项目 gestures 漏传六轮）。
     */
    controls: PerVideoControls,
    /** 提升自页面层的滚动位置：面板开关会让胶囊离开组合，状态必须活在它之上 */
    hScroll: ScrollState,
    vScroll: ScrollState,
    onOpenControl: () -> Unit,
    onOpenInspect: () -> Unit,
    /** 横屏：打开设置弹窗（顶栏已撤，设置键在工具条顶部固定区） */
    onOpenSettings: () -> Unit = {},
    /**
     * 当前打开的工具栏滑块弹层（音量 / 亮度）。**开合状态由页面层托管**：
     * 这两条已从 `Popup` 改成页内浮层（玻璃必须在同窗口内采样视频区录制层），
     * 承载点在 `CompareScreen`，见 [ToolbarSliderPopoverOverlay]。
     */
    openSliderPopover: ToolbarSliderPopover?,
    /**
     * 点音量/亮度键：上报「点了哪一个 + 该键在窗口中的矩形 + 工具条是否竖排」。
     * 位置只能由被点的键自己量（`onGloballyPositioned`）——页面层拿不到按钮坐标；
     * 竖排与否决定弹层往**左**弹还是往**上**弹（同一个位置提供器）。
     */
    onSliderPopoverToggle: (ToolbarSliderPopover, IntRect, Boolean) -> Unit,
    /**
     * 区间录制相位。非 [LoopRecordingPhase.IDLE] 时**中间滑动区被 A/X/B 三键接管**，
     * 原本的 `toolbarConfig.scrolling` 整组让位。
     *
     * 为什么是「接管」而不是「往滚动区塞三项」：三键要居中、要彼此等距、要能整组进出，
     * 而滚动区是用户可配置且可横向滚动的（占位长度不定、初始还停在用户上次的位置）。
     * 塞进去会得到一个可能被滚出屏幕、且顺序会被用户在「编辑工具栏」里改掉的确认键。
     */
    loopRecordPhase: LoopRecordingPhase,
    loopDraftStartMs: Long,
    loopDraftEndMs: Long,
    /** A：把当前位置设为区间起点 */
    onLoopRecordStart: () -> Unit,
    /** B：把当前位置设为区间终点 */
    onLoopRecordEnd: () -> Unit,
    /** X：`canCommit` 真则加入列表并立即循环，假则丢弃（分叉在 MainActivity） */
    onLoopRecordCommit: () -> Unit,
) {
    // 音量/亮度弹层的开合与定位都不在这里了：状态提升到页面层、位置改成页内浮层
    // （谁打开的、按键在窗口里的矩形，都由下面两个按钮自己上报）
    val volumeAnchor = remember { mutableStateOf(IntRect.Zero) }
    val brightnessAnchor = remember { mutableStateOf(IntRect.Zero) }
    // 左固定：播放全部。底色用 primaryContainer 而非 primary：胶囊底是 surfaceContainerHigh
    // （淡紫），实心 primary 在这条胶囊里是唯一高饱和色块，画面抢眼
    val playButton: @Composable () -> Unit = {
        FilledIconButton(
            onClick = onPlayPause,
            colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            ),
        ) {
            Icon(
                when {
                    // 全播完 = 点下去是从头重播，图标/文案都必须说清楚（原先恒 PlayArrow+「播放全部」）
                    ReplayEntryPolicy.isGlobalReplay(allEnded, autoReplay, anySourcePlaying) -> Icons.Default.Replay
                    anySourcePlaying -> Icons.Default.Pause
                    else -> Icons.Default.PlayArrow
                },
                ReplayEntryPolicy.globalPlayLabel(allEnded, autoReplay, anySourcePlaying),
                modifier = Modifier.size(20.dp),
            )
        }
    }
    // 右固定：切换布局（点一下到下一档，四档循环）
    val nextDisplayMode = when (displayMode) {
        ComparisonDisplayMode.SPLIT -> ComparisonDisplayMode.COMPACT
        ComparisonDisplayMode.COMPACT -> ComparisonDisplayMode.SAME_CANVAS
        ComparisonDisplayMode.SAME_CANVAS -> ComparisonDisplayMode.SAME_CANVAS_FULL
        ComparisonDisplayMode.SAME_CANVAS_FULL -> ComparisonDisplayMode.SPLIT
    }
    val layoutButton: @Composable () -> Unit = {
        FilledTonalIconButton(onClick = { onDisplayModeChange(nextDisplayMode) }) {
            val icon = when (displayMode) {
                ComparisonDisplayMode.SPLIT -> Icons.Default.ViewColumn
                ComparisonDisplayMode.COMPACT -> Icons.Default.ViewAgenda
                ComparisonDisplayMode.SAME_CANVAS -> Icons.Default.GridView
                ComparisonDisplayMode.SAME_CANVAS_FULL -> Icons.Default.Dashboard
            }
            // 读屏必须说清"点下去会变成哪种"：原先四种模式恒读「切换布局」，
            // 读屏用户既不知道当前是哪种、也不知道点下去会到哪种。
            Icon(icon, "切换到${nextDisplayMode.label}", modifier = Modifier.size(20.dp))
        }
    }
    // 中间滑动区：作用域开关（合流/分流，浅底圆钮强调模式键）→ 同步恢复 → 音量 → 亮度 → 屏幕方向 → 控制 → 检查
    val midScope: @Composable () -> Unit = {
        FilledTonalIconButton(onClick = { onScopeChange(!allSourcesAsync) }) {
            Icon(
                if (allSourcesAsync) Icons.AutoMirrored.Filled.CallSplit else Icons.AutoMirrored.Filled.CallMerge,
                if (allSourcesAsync) "分流：单路操作仅本路" else "合流：单路操作带动全局",
                modifier = Modifier.size(20.dp),
                tint = if (allSourcesAsync) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    // 同步恢复：复位动作（回同步档 + 清单路速度覆盖 + 全体重新对齐）
    val midSyncRestore: @Composable () -> Unit = {
        IconButton(onClick = onSyncRestore) {
            Icon(Icons.Default.Sync, "恢复对齐：全部路重新对齐", modifier = Modifier.size(20.dp))
        }
    }

    // 自动重播（autoReplay）：播完回到片头（Replay 图标；关闭无背景、开启容器色底）。
    // 与面板里的「区间循环」（A-B）不是一件事，两者不能都叫「视频循环」
    val midAutoReplay: @Composable () -> Unit = {
        FilledTonalIconButton(
            onClick = { onAutoReplayChange(!autoReplay) },
            colors = IconButtonDefaults.filledTonalIconButtonColors(
                // 关闭=透明无背景（同 IconButton），开启=容器色底 + 容器图标色。
                // 不能用 primary 实心：胶囊底是 surfaceContainerHigh，纯主色在这条淡底上是唯一
                // 高饱和块，画面抢眼（播放键同一处根因）
                containerColor = if (autoReplay) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                contentColor = if (autoReplay) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
            ),
        ) {
            Icon(
                Icons.Default.Replay,
                if (autoReplay) "关闭自动重播" else "开启自动重播（播完回到片头）",
                modifier = Modifier.size(20.dp),
            )
        }
    }

    val midVolume: @Composable () -> Unit = {
        Box(
            // 位置由被点的键自己量：页内浮层要靠它算「弹层落在按钮正上方」
            Modifier.onGloballyPositioned { volumeAnchor.value = it.boundsInWindow().toIntRect() },
        ) {
            IconButton(onClick = {
                onSliderPopoverToggle(ToolbarSliderPopover.VOLUME, volumeAnchor.value, vertical)
            }) {
                Icon(
                    if (isMuted || audioVolumePercent == 0L) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                    "音量",
                    modifier = Modifier.size(20.dp),
                )
            }
            // 弹层本体已移到页面层（页内浮层）：Popup 是独立窗口，玻璃在那里采不到视频区录制层
        }
    }

    val midBrightness: @Composable () -> Unit = {
        Box(
            Modifier.onGloballyPositioned { brightnessAnchor.value = it.boundsInWindow().toIntRect() },
        ) {
            IconButton(onClick = {
                onSliderPopoverToggle(ToolbarSliderPopover.BRIGHTNESS, brightnessAnchor.value, vertical)
            }) {
                Icon(Icons.Default.BrightnessMedium, "屏幕亮度", modifier = Modifier.size(20.dp))
            }
            // 弹层本体已移到页面层（同音量键的说明）
        }
    }

    val midOrientation: @Composable () -> Unit = {
        IconButton(onClick = onToggleScreenOrientation) {
            Icon(Icons.Default.ScreenRotation, "切换屏幕方向", modifier = Modifier.size(20.dp))
        }
    }

    val midControl: @Composable () -> Unit = {
        IconButton(onClick = onOpenControl) {
            Icon(Icons.Default.Tune, "打开控制面板", modifier = Modifier.size(20.dp))
        }
    }

    val midInspect: @Composable () -> Unit = {
        IconButton(onClick = onOpenInspect) {
            Icon(Icons.Default.Visibility, "像素检视", modifier = Modifier.size(20.dp))
        }
    }
    // 不能 fillMaxWidth：横屏工具条在 Row 中位于视频区（weight）之后，非 weight 子项先测，
    // 单个功能项的渲染入口。**位置与出现与否完全由 toolbarConfig 决定**——这里只管"长什么样"，
    // 不再像原先那样写死「左播放 / 中八项 / 右布局」，所以用户可以自行增删与排序。
    val renderItem: @Composable (ToolbarItem) -> Unit = { item ->
        when (item) {
            ToolbarItem.PLAY_ALL -> playButton()
            ToolbarItem.LAYOUT -> layoutButton()
            ToolbarItem.SCOPE -> midScope()
            ToolbarItem.SYNC_RESTORE -> midSyncRestore()
            ToolbarItem.AUTO_REPLAY -> midAutoReplay()
            ToolbarItem.VOLUME -> midVolume()
            ToolbarItem.BRIGHTNESS -> midBrightness()
            ToolbarItem.ORIENTATION -> midOrientation()
            ToolbarItem.CONTROL -> midControl()
            ToolbarItem.INSPECT -> midInspect()
        }
    }

    // ── 区间录制三键（A / X / B）─────────────────────────────────────────────
    // 只在录制态接管中间滑动区。字母用 titleSmall（14sp/Medium，Type.kt 把「行内强调」
    // 这个角色给了它）——禁止硬编码 sp，也禁止在页面里写 fontWeight。
    //
    // 这里有两个布尔量，**分工不能合并**（合并会让离场动画晚 260ms 才开始）：
    //   `recording`  = isInteractive → 三键的**可见性**。点 X 当帧即为 false，
    //                  所以点下去立刻开始滑出。若改用它判结构，退出动画会被 state 清空打断。
    //   `recordSession` = isSessionActive → 三键是否**留在组合里**（结构分支）。
    //                  它在离场期仍为 true，正是为了让上一条的退出动画播得完。
    val recording = LoopRecordingPolicy.isInteractive(loopRecordPhase)
    val recordSession = LoopRecordingPolicy.isSessionActive(loopRecordPhase)
    val recordCanCommit = LoopRecordingPolicy.canCommit(loopDraftStartMs, loopDraftEndMs)
    val reducedMotionForRecord = rememberReducedMotion()

    // A（起点）：已打 → 容器色底点亮。底色用 primaryContainer 而非 primary，
    // 与左固定「播放全部」键同一理由：胶囊底是 surfaceContainerHigh，实心 primary
    // 在这条淡底上是唯一高饱和块，会抢画面。
    val recordA: @Composable () -> Unit = {
        val marked = loopDraftStartMs >= 0L
        val litContainer = MaterialTheme.colorScheme.primaryContainer
        // 未点亮：一层**浅色底片**（`surfaceContainerHighest`），而不是全透明。
        // 依据是本项目既有惯例（`ui/theme/ChoicePill.kt`）："纯透明的话在浅色卡面上只剩文字，
        // 成排看像散落的文字而不是一组选项"。三键是一组选择控件，同理。
        // 附带好处：底色从"可见的浅色"过渡到"点亮色"，两端都是**不透明**色，
        // 彻底绕开了「从透明黑出发经过灰」那类问题（见 `RecordKeyColorSpec` 注释）。
        val dimContainer = MaterialTheme.colorScheme.surfaceContainerHighest
        val container by animateColorAsState(
            targetValue = if (marked) litContainer else dimContainer,
            animationSpec = recordKeyColorSpec(), label = "recordAContainer",
        )
        // **内容色（字母）恒不透明**：只有底色该在点亮/熄灭间过渡。
        // 曾经把熄灭态的字母也写成 `copy(alpha = 0f)`，结果未点亮的 A/X 字母全透明、
        // 在界面上彻底消失；而 B 因为 `enabled = false` 走了 Compose 默认禁用色
        // （实心灰底 + 灰字）反而最显眼。真机反馈「刚录制只显示 b」「选中 a 只显示 a」
        // 正是这一对现象——**不是布局错位，是把"内容"和"底色"一起淡掉了**。
        val contentColor by animateColorAsState(
            targetValue = if (marked) MaterialTheme.colorScheme.onPrimaryContainer
            else MaterialTheme.colorScheme.onSurfaceVariant,
            animationSpec = recordKeyColorSpec(), label = "recordAContent",
        )
        FilledTonalIconButton(
            onClick = onLoopRecordStart,
            colors = IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = container,
                contentColor = contentColor,
            ),
        ) {
            Text(
                "A",
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.semantics { contentDescription = "把当前位置设为区间起点" },
            )
        }
    }

    // B（终点）：起点未打时禁用——`.enabled` 表达而不是隐藏，隐藏会让 A/X 位次横移
    val recordB: @Composable () -> Unit = {
        val canMarkEnd = LoopRecordingPolicy.canMarkEnd(loopDraftStartMs)
        val marked = loopDraftEndMs > loopDraftStartMs && loopDraftEndMs > 0L
        val litContainer = MaterialTheme.colorScheme.primaryContainer
        val dimContainer = MaterialTheme.colorScheme.surfaceContainerHighest
        // 禁用态**不做额外淡化**，与另外两键的未点亮态长得一样。
        //
        // 两次都错在"要让用户看出 B 不能点"这个念头上：
        //  ① 用 Compose 默认禁用色 → 画成一颗**实心灰圆**，比点亮的键还抢眼，
        //     真机截图里三键只看得见它（用户反馈「刚录制只显示 b」）；
        //  ② 改用 `DisabledAlpha = 0.38f` 淡化 → 字母变成极淡的灰，看着像"B 没了"。
        //
        // 症结在于我把 B 的禁用当成了独立的视觉状态。但它**不是**：B 的可用性完全由 A
        // 决定，而 A 打上之后 B 立刻点亮——这是一个 0.3 秒内就会消失的中间态。
        // 为它设计一套专属外观（更灰/更淡）得不偿失，反而破坏"三键是一组"的读法。
        // 正确做法是让它与 A/X 的未点亮态**完全一致**（同样的浅底片 + 同样的字色），
        // 「还不能点」由 `.enabled = false` 的不可点击行为本身表达。
        //
        // 注：`DisabledAlpha` 是给"整块区域明显不可用"的场景（如设置页整段置灰），
        // 不适用于"同组控件里暂时不可点的一个"。
        val targetContainer = if (marked) litContainer else dimContainer
        val targetContent = if (marked) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        }
        val container by animateColorAsState(
            targetValue = targetContainer,
            animationSpec = recordKeyColorSpec(), label = "recordBContainer",
        )
        val contentColor by animateColorAsState(
            targetValue = targetContent,
            animationSpec = recordKeyColorSpec(), label = "recordBContent",
        )
        FilledTonalIconButton(
            onClick = onLoopRecordEnd,
            enabled = canMarkEnd,
            colors = IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = container,
                contentColor = contentColor,
                // **必须显式把禁用槽指向同一组动画值**：否则 Compose 在 `enabled = false` 时
                // 会套用默认的 `disabledContainerColor`（实心 surfaceVariant 灰圆）盖掉上面的
                // 动画值——那正是真机截图里"三键只看得见一颗灰 B"的成因。
                disabledContainerColor = container,
                disabledContentColor = contentColor,
            ),
        ) {
            Text(
                "B",
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.semantics { contentDescription = "把当前位置设为区间终点" },
            )
        }
    }

    // X（确认 / 取消）：内容随 canCommit 在两颗图标间过渡。
    // 这是用户点名要求的动画——B 确认后打勾要"变"过去，不能是硬切。
    val recordX: @Composable () -> Unit = {
        val litContainer = MaterialTheme.colorScheme.primaryContainer
        val dimContainer = MaterialTheme.colorScheme.surfaceContainerHighest
        val container by animateColorAsState(
            // 同 A/B：未点亮用可见的浅色底片，两端都不透明（理由见 A 的注释）
            targetValue = if (recordCanCommit) litContainer else dimContainer,
            animationSpec = recordKeyColorSpec(), label = "recordXContainer",
        )
        // 同 A：内容色恒不透明。X 尤其要紧——它承载打勾/叉两枚图标，
        // 一旦淡成全透明，用户就完全看不出"能否确认"这一关键状态。
        val contentColor by animateColorAsState(
            targetValue = if (recordCanCommit) MaterialTheme.colorScheme.onPrimaryContainer
            else MaterialTheme.colorScheme.onSurfaceVariant,
            animationSpec = recordKeyColorSpec(), label = "recordXContent",
        )
        FilledTonalIconButton(
            onClick = onLoopRecordCommit,
            colors = IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = container,
                contentColor = contentColor,
            ),
        ) {
            AnimatedContent(
                targetState = recordCanCommit,
                transitionSpec = {
                    // 这里是**官方默认 spec 的形状**，并且是刻意的，不是随手抄的：
                    //
                    //   fadeIn(tween(220, delayMillis = 90)) + scaleIn(initialScale = 0.92f, 同 delay)
                    //     togetherWith fadeOut(tween(90))
                    //
                    // 核心在那两个数字：**退出 90ms，进场延后 90ms**。也就是「旧的先**全部**淡出，
                    // 新的才开始淡入」——两枚图标**不重叠**。
                    //
                    // 之前写成 `togetherWith` 两边都 150ms 同时跑，两枚图标在中间帧各占一半透明度
                    // 叠在一起，观感就是"糊了一下"。M3 官方对这一点有明确禁令
                    // (m3.material.io/styles/motion/transitions/applying-transitions)：
                    //   "Fully fade out content before fading new content in. This avoids the
                    //    overlap of partially transparent elements resulting in distracting and
                    //    messy frames."
                    // 这正是用户说的"过渡还是没处理好"。
                    //
                    // initialScale 用官方默认的 0.92（不是我之前写的 0.55）：0.55 的缩放幅度太大，
                    // 在 20dp 的小图标上读起来是"弹进来"，而图标切换需要的是**几乎察觉不到的**
                    // 体积暗示。幅度越大越像故障。
                    //
                    // 仍不用 `rotateIn`/`rotateOut`：本仓 Compose 版本里它们不存在
                    // （`scaleIn`/`scaleOut` 在 EnterExitTransitionKt，rotate 系列已移除，写了编译失败）。
                    //
                    // 延迟只在「变成打勾」这一向上叠加（用户要求"打勾比 B 的背景晚一点"）；
                    // 取消方向（打勾→叉）不再加，那是用户主动要走。
                    val checkmarkDelay = if (recordCanCommit) RECORD_KEY_CHECKMARK_DELAY_MS else 0
                    if (reducedMotionForRecord) {
                        EnterTransition.None togetherWith ExitTransition.None
                    } else {
                        (
                            fadeIn(tween(220, delayMillis = 90 + checkmarkDelay)) +
                                scaleIn(
                                    initialScale = 0.92f,
                                    animationSpec = tween(220, delayMillis = 90 + checkmarkDelay),
                                )
                        ) togetherWith fadeOut(tween(90))
                    }
                },
                label = "loopRecordCommitIcon",
            ) { commit ->
                Icon(
                    if (commit) Icons.Default.Check else Icons.Default.Close,
                    if (commit) "确认区间并开始循环" else "取消录制",
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }

    // 三键逐个错位入场：形成 A → X → B 的阅读顺序。
    // 可见性用 `recording`（点 X 当帧即 false）→ 离场立刻开始，不必等草稿清空。
    // 入场错位、离场同时走（离场逐枚延迟会让最后一枚拖在整组之后，像"漏收一个"）。
    @Composable
    fun recordKeySlot(index: Int, key: @Composable () -> Unit) {
        AnimatedVisibility(
            visible = recording,
            enter = if (reducedMotionForRecord) {
                EnterTransition.None
            } else {
                slideInVertically(tween(200, delayMillis = index * 45)) { it / 3 } +
                    fadeIn(tween(200, delayMillis = index * 45))
            },
            exit = if (reducedMotionForRecord) {
                ExitTransition.None
            } else {
                slideOutVertically(tween(LoopRecordingPolicy.EXIT_MS.toInt())) { it / 3 } +
                    fadeOut(tween(LoopRecordingPolicy.EXIT_MS.toInt()))
            },
        ) {
            key()
        }
    }

    /** 三键整组：居中排布，竖屏为横排、横屏为竖排（沿用原滑动区两端形态）。 */
    val recordKeys: @Composable (Boolean) -> Unit = { isVertical ->
        if (isVertical) {
            Column(
                Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                recordKeySlot(0) { recordA() }
                recordKeySlot(1) { recordX() }
                recordKeySlot(2) { recordB() }
            }
        } else {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                recordKeySlot(0) { recordA() }
                recordKeySlot(1) { recordX() }
                recordKeySlot(2) { recordB() }
            }
        }
    }

    // fillMaxWidth 会抢光整行宽 → 视频区 weight 分到 0 宽（横屏画面全空真机回归根因）
    if (vertical) {
        // 横屏右置纵向：上固定设置+播放，中间滑动，下固定布局（高度跟随可用空间，键多时可滑）。
        // 横屏无顶栏、无返回键（系统返回手势回项目库），设置键在顶部固定区，全布局模式一致
        Column(Modifier.fillMaxHeight().padding(top = 8.dp).width(48.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            IconButton(onClick = onOpenSettings) {
                Icon(Icons.Default.Settings, "设置", modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            toolbarConfig.pinnedLeft?.let { renderItem(it) }
            // 录制态：滑动区整组让位给 A/X/B（不挂滚动——三键固定三条，没有可滚内容，
            // 挂着反而让渐隐掩码在 canScrollForward 抖动时闪一下）
            if (recordSession) {
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    recordKeys(true)
                }
            } else {
                Box(
                    Modifier.weight(1f).graphicsLayer {
                        // 渐隐走 DstOut 擦除：必须让「图标 + 掩码」同处一个离屏图层，
                        // 擦除才只作用于这一层的内容，露出下面的玻璃/胶囊底色。
                        // 挂在掩码自己身上没用（那层里只有渐变矩形，等于自己擦自己）。
                        compositingStrategy = CompositingStrategy.Offscreen
                    },
                ) {
                    Column(
                        Modifier.fillMaxWidth().verticalScroll(vScroll),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        toolbarConfig.scrolling.forEach { renderItem(it) }
                    }
                    // 可滑动提示：滑动方向边缘渐隐（有未显示内容时才出现）。
                    // 渐隐层必须 matchParentSize——不参与父测量，否则 fillMaxHeight 会把工具条撑到全屏高
                    Box(Modifier.matchParentSize()) {
                        if (vScroll.canScrollForward) {
                            Box(
                                Modifier.fillMaxWidth().height(14.dp).align(Alignment.BottomCenter)
                                    .scrollFadeMask(Brush.verticalGradient(listOf(Color.Transparent, Color.Black))),
                            )
                        }
                        if (vScroll.canScrollBackward) {
                            Box(
                                Modifier.fillMaxWidth().height(14.dp).align(Alignment.TopCenter)
                                    .scrollFadeMask(Brush.verticalGradient(listOf(Color.Black, Color.Transparent))),
                            )
                        }
                    }
                }
            }
            toolbarConfig.pinnedRight?.let { renderItem(it) }
        }
    } else {
        // 竖屏顶部横向：左固定播放，中间滑动，右固定布局
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            toolbarConfig.pinnedLeft?.let { renderItem(it) }
            // 录制态：中间区整组让位给 A/X/B（见横屏同款注释）
            if (recordSession) {
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    recordKeys(false)
                }
            } else {
                Box(
                    Modifier.weight(1f).padding(horizontal = 2.dp).graphicsLayer {
                        // 同横屏：渐隐走 DstOut，必须让「图标 + 掩码」同处一个离屏图层，
                        // 擦除才只作用于这一层内容、露出下面胶囊的玻璃背景。
                        compositingStrategy = CompositingStrategy.Offscreen
                    },
                ) {
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(hScroll),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        toolbarConfig.scrolling.forEach { renderItem(it) }
                    }
                    // 渐隐层 matchParentSize 不参与父测量：fillMaxHeight 会把工具条 Row 撑到全屏高，
                    // 播放/布局键被垂直居中推走、视频区被挤出屏幕（真机已复现）
                    Box(Modifier.matchParentSize()) {
                        if (hScroll.canScrollForward) {
                            Box(
                                Modifier.fillMaxHeight().width(18.dp).align(Alignment.CenterEnd)
                                    .scrollFadeMask(Brush.horizontalGradient(listOf(Color.Transparent, Color.Black))),
                            )
                        }
                        if (hScroll.canScrollBackward) {
                            Box(
                                Modifier.fillMaxHeight().width(12.dp).align(Alignment.CenterStart)
                                    .scrollFadeMask(Brush.horizontalGradient(listOf(Color.Black, Color.Transparent))),
                            )
                        }
                    }
                }
            }
            toolbarConfig.pinnedRight?.let { renderItem(it) }
        }
    }
}

/** 横滑 seek 的换算基准：滑满屏幕宽度 = 这个时长。 */
internal const val SWIPE_SEEK_FULL_WIDTH_MS = 120_000L

/**
 * 录制三键 A/B/X 颜色过渡：**M3 官方 motion token 的弹簧参数**（不是自造的 `tween(毫秒)`）。
 *
 * 为什么改用官方弹簧（自造 ms 踩过的坑，详见 `design-log`）：
 *  ① 颜色过渡从 `Color.Transparent` 出发会经过**灰色**——`Transparent` 是全透明的**黑**，
 *     而 Compose 的 `lerp` 逐通道插值，于是浅紫底的按钮会先灰一下再变紫（实测浅底上
 *     呈 (190,189,191)→(172,169,176)）。用户说的"突兀"就是这一下。
 *  ② 手写 ms + easing 无法表达 M3「颜色**不允许** overshoot、位移/缩放**允许**」这层区分。
 *
 * **不能直接用 `MaterialTheme.motionScheme` 或 `MotionSchemeKeyTokens.value()`**：
 * 本项目解析到的 material3（1.4.0）里 `motionScheme` 访问器与 `MotionSchemeKeyTokens`
 * 都标着 `internal`，业务代码取不到（写了直接编译失败，实测）。
 * 因此这里引用**官方 token 的数值**并注明出处，等上游转公开后可直接换成 API 调用。
 *
 * 取值来源 `androidx.compose.material3.tokens.ExpressiveMotionTokens`（反编译核对）：
 *   FastEffects   = damping 1.0 / stiffness 3800   ← 本处使用
 *   FastSpatial   = damping 0.6 / stiffness 800
 *   DefaultEffects= damping 1.0 / stiffness 1600
 *
 * `dampingRatio = 1.0` 是**关键**：它是临界阻尼 = 完全不 overshoot，正对官方
 * 「Effects 类 token 用于颜色与透明度，不应该有任何 overshoot」这条要求
 * （[motion 总览](https://m3.material.io/styles/motion/overview/how-it-works)）。
 * stiffness 3800 是官方给「小元件（按钮/开关）颜色变化」的 fast 档速度。
 */
private val RecordKeyColorSpec: FiniteAnimationSpec<Color> =
    spring(dampingRatio = 1f, stiffness = 3800f)

@Composable
private fun recordKeyColorSpec(): FiniteAnimationSpec<Color> = RecordKeyColorSpec

/**
 * 打勾图标相对 B 底色亮起再**额外**等多久（毫秒）。
 *
 * B 是触发者、打勾是结果。用户口述（2026-09-27）「打勾应该需要比 B 的背景晚一点出现吧」。
 *
 * 这个 60ms 只负责"读出先后"，**不负责整体时长**——时长由官方
 * `MotionScheme.fastEffectsSpec()` 的弹簧决定。之所以在弹簧之外还要加一层固定延迟：
 * 弹簧是"同时起、各自到"，两件事都从同一刻开始动，光靠终点差异读不出因果。
 *
 * 60ms 的量级：低于约 50ms 人眼分辨不出先后，超过约 120ms 会被读成"点了没反应"。
 */
private const val RECORD_KEY_CHECKMARK_DELAY_MS = 60

/**
 * 竖滑换算基准：滑满「短边 × 这个系数」= 100% 音量/亮度。
 *
 * 调研：VLC `-(Δy/yRange)*1.25` → 0.8×短边到满；mpv `height/1.5` → 0.667；
 * CloudStream `Δy*2.0/height` → 0.5。取 VLC 的 0.8（最不灵敏、最容易精确停在某档）。
 */
internal const val GESTURE_VERTICAL_FULL_SWEEP = 0.8f

@Composable
internal fun RepeatStepButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    onStep: () -> Unit,
    /** 着手(down)即刻抑制自动隐藏：hold 生效前 350ms 内控制层不被 2s 倒计时收走 */
    onPressStart: (() -> Unit)? = null,
    onPressEnd: (() -> Unit)? = null,
) {
    val latestOnStep by rememberUpdatedState(onStep)
    val latestPressStart by rememberUpdatedState(onPressStart)
    val latestPressEnd by rememberUpdatedState(onPressEnd)

    // 长按反馈（B 站式倍率徽章）**不画在按钮上**，画在视频区居中顶部（见 VideoPane 里的
    // HoldSpeedBadge 调用）。放按钮上时徽章比按钮宽，会把这一行的按钮间距推开；
    // 而且参考图里它本来就在画面顶部的正中。
    //
    // 弃进度环的理由：环表达「还要按多久才生效」（倒计时），长按语义是「按住期间一直处于
    // 快进态」（状态）——两者不是一回事。

    Box(
        Modifier
            .size(34.dp)
            .semantics {
                this.contentDescription = contentDescription
                role = Role.Button
                onClick { latestOnStep(); true }
            }
            .pointerInput(Unit) {
                // **只做轻点单步**——长按已移除（用户拍板）：长按反馈的入口统一改为
                // 「长按视频画面任意位置 = 变速快进」，步进键不再承担长按（它只有 34dp，
                // 且长按时的进度环/徽章会把这一行按钮间距推开）。
                //
                // 随之移除的还有「暂停态长按逐跳前进/回看」：同一条长按路径，语义上
                // 应与视频区长按一致（变速），不再保留一套只服务暂停态的隐藏行为。
                detectTapGestures(
                    onPress = {
                        latestPressStart?.invoke()
                        tryAwaitRelease()
                        latestPressEnd?.invoke()
                    },
                    onTap = { latestOnStep() },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription, tint = Color.White, modifier = Modifier.size(18.dp))
    }
}

/**
 * 长按提示徽章（B 站「▶▶ 倍速播放中」的形态）：深色胶囊 + 白色三角符号 + 倍率文字。
 *
 * 只服务「长按＝变速快进」这一条路径（长按入口已收拢到视频画面一处，后退回看与
 * 暂停态降级逐跳均已删除），所以不再有「回看中」分支。
 */
@Composable
internal fun HoldSpeedBadge(speed: Float) {
    Row(
        Modifier
            .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        // ▸▸ 用两个小三角画，避免为这一个图标引入新依赖；白色，跟随文字色
        repeat(2) {
            Canvas(Modifier.size(7.dp)) {
                val path = androidx.compose.ui.graphics.Path().apply {
                    moveTo(0f, 0f)
                    lineTo(size.width, size.height / 2f)
                    lineTo(0f, size.height)
                    close()
                }
                drawPath(path, Color.White)
            }
        }
        Text(
            text = "倍速播放中 ${"%.1f".format(speed)}x",
            color = Color.White,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
        )
    }
}

/** 倍速显示：面板与进度条共用同一份（原先两文件各写一份，改一处就会两边显示不一致）。 */
internal fun formatSpeed(value: Float): String = "%.1fx".format(value)

/** popover 进入动画：淡入+轻缩放（150ms；退出随 Popup 移除瞬时，平台同类行为） */
@Composable
private fun PopoverEnterAnimation(content: @Composable () -> Unit) {
    val reducedMotion = rememberReducedMotion()
    AnimatedVisibility(
        visible = true,
        enter = if (reducedMotion) androidx.compose.animation.EnterTransition.None
        else fadeIn(tween(150)) + scaleIn(initialScale = 0.92f, animationSpec = tween(180)),
        exit = androidx.compose.animation.ExitTransition.None,
    ) { content() }
}

/**
 * 工具栏滑块弹层（音量 / 亮度）的**页内**承载。
 *
 * ## 为什么不再是 `Popup`
 * 玻璃要在**同一个窗口**内采样视频区录制层；`Popup` 在 Android 上走 `WindowManager` 独立窗口
 * （`AndroidPopup_androidKt` 引用 `WindowManager$LayoutParams` 已核实），采样不到下层视频
 * ⇒ 挂上去只剩半透明表面色 + 高光，与不挂玻璃几乎一样。故改成页内浮层。
 *
 * ## 与原来 Popup 的逐项等价性（改之前核对过）
 * - 位置：仍用 [ToolbarPopoverPositionProvider]，只是把窗口坐标换成本浮层的局部坐标
 *   （浮层自己 `boundsInWindow` 取原点，不假设它一定贴在窗口左上角）；
 * - 外点收起：Popup 靠 `PopupProperties(focusable = true)`，这里用全屏透明点击层；
 * - 返回键收起：这里用 [BackHandler]（`focusable` 的 Popup 同样吃返回键）；
 * - 进场动画：同一个 [PopoverEnterAnimation]。
 */
@Composable
internal fun ToolbarSliderPopoverOverlay(
    kind: ToolbarSliderPopover,
    anchorBounds: IntRect,
    vertical: Boolean,
    glassMode: SliderGlassMode,
    backdrop: LayerBackdrop,
    positionProvider: PopupPositionProvider,
    audioVolumePercent: Long,
    onAudioVolumeChange: (Long) -> Unit,
    isMuted: Boolean,
    onMuteChange: (Boolean) -> Unit,
    controls: PerVideoControls,
    onDismiss: () -> Unit,
) {
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    var origin by remember { mutableStateOf(IntOffset.Zero) }
    BackHandler { onDismiss() }
    BoxWithConstraints(
        Modifier.fillMaxSize().onGloballyPositioned {
            val topLeft = it.boundsInWindow().topLeft
            origin = IntOffset(topLeft.x.roundToInt(), topLeft.y.roundToInt())
        },
    ) {
        // 外点收起层：铺满且**在内容之下**（先声明即在下层），等价于 Popup 的 focusable 外点收起
        Box(Modifier.matchParentSize().pointerInput(Unit) { detectTapGestures { onDismiss() } })
        val barWidth = 320.dp.coerceAtMost(maxWidth - 16.dp)
        val contentSize = with(density) { IntSize(barWidth.roundToPx(), SliderShellHeight.roundToPx()) }
        val windowSize = with(density) { IntSize(maxWidth.roundToPx(), maxHeight.roundToPx()) }
        val position = positionProvider.calculatePosition(
            anchorBounds = anchorBounds,
            windowSize = windowSize,
            layoutDirection = layoutDirection,
            popupContentSize = contentSize,
        )
        Box(Modifier.offset { IntOffset(position.x - origin.x, position.y - origin.y) }.width(barWidth)) {
            PopoverEnterAnimation {
                SliderGlassShell(
                    glassMode = glassMode,
                    backdrop = backdrop,
                    surfaceColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                    shape = RoundedCornerShape(12.dp),
                ) {
                    when (kind) {
                        ToolbarSliderPopover.VOLUME -> PopoverSliderBar(
                            icon = {
                                // 裸 Icon 只有 20dp：默认涟漪按这个方形铺开 → 点一下闪一块方角暗色，
                                // 而工具栏其余按钮都是 IconButton（圆形裁剪）所以看不出问题。
                                // 外套 40dp 圆形触控区 + 关掉默认反馈（与视频表面控件同规矩）
                                Box(
                                    Modifier.size(40.dp).clip(CircleShape)
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null,
                                        ) { onMuteChange(!(isMuted || audioVolumePercent == 0L)) },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        if (isMuted || audioVolumePercent == 0L) {
                                            Icons.AutoMirrored.Filled.VolumeOff
                                        } else {
                                            Icons.AutoMirrored.Filled.VolumeUp
                                        },
                                        if (isMuted || audioVolumePercent == 0L) "取消静音" else "静音",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            },
                            value = audioVolumePercent.toFloat().coerceIn(0f, 100f),
                            // 拖动滑杆就在改音量 = 用户想听到声音：顺带解除静音。
                            // 静音不再禁用滑杆（原 `enabled = !isMuted` 会让静音后整条滑杆不可交互，
                            // 而静音会经长按变速与会话存档持久化 → 用户被锁死在静音里）。
                            onValueChange = {
                                if (isMuted) onMuteChange(false)
                                onAudioVolumeChange(it.toLong())
                            },
                            valueRange = 0f..100f,
                            valueLabel = if (isMuted) "静音" else "$audioVolumePercent%",
                        )

                        ToolbarSliderPopover.BRIGHTNESS -> PopoverSliderBar(
                            icon = {
                                Icon(
                                    Icons.Default.BrightnessMedium,
                                    "屏幕亮度",
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            },
                            value = controls.brightness,
                            onValueChange = { controls.onBrightnessChange(it) },
                            valueRange = 0.1f..1f,
                            valueLabel = "${(controls.brightness * 100).roundToInt()}%",
                        )
                    }
                }
            }
        }
    }
}

/** 共享横条（单路音量/全局音量/信息亮度的内联 slider 条）：圆角12、高40、padding 12、间距10，对齐 md3-live source-volume-inline/compact-slider-popover */
@Composable
internal fun PopoverSliderBar(
    icon: @Composable () -> Unit,
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    valueLabel: String,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    Row(
        // 高度取常量 SliderShellHeight（不是字面量 40）：玻璃的折射带判据由它算出半高，
        // 两处必须同源，改高时门会自动跟着变（见 LiquidGlass.kt 的 GlassSpec 说明）
        modifier = modifier.padding(horizontal = 12.dp).height(SliderShellHeight),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        icon()
        SlimSlider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            enabled = enabled,
            modifier = Modifier.weight(1f),
        )
        Text(
            valueLabel,
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.bodySmall,
            fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
            modifier = Modifier.width(42.dp),
            maxLines = 1,
            textAlign = androidx.compose.ui.text.style.TextAlign.End,
        )
    }
}

/** 细轨道 Slider，对齐基准 tile-range/--range-value：3dp 渐变轨道 + 14dp 主色 thumb */
@Composable
private fun SlimSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val fraction = ((value - valueRange.start) / (valueRange.endInclusive - valueRange.start)).coerceIn(0f, 1f)
    BoxWithConstraints(
        // 自绘滑杆原先零语义：TalkBack 看不见它，自动化测试也拿不到可拖动的节点
        // （只能量到旁边的文案，拖文案不触发任何手势）。补 ProgressBarRangeInfo 后
        // 可访问性与可测性一并解决。不可用时用 disabled() 如实告知。
        modifier = modifier
            .height(24.dp)
            .semantics {
                progressBarRangeInfo = ProgressBarRangeInfo(value, valueRange)
                if (!enabled) disabled()
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                val slop = 6.dp.toPx()
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = true)
                    val startX = down.position.x

                    fun posFor(x: Float): Float {
                        val f = (x / size.width).coerceIn(0f, 1f)
                        return valueRange.start + (valueRange.endInclusive - valueRange.start) * f
                    }
                    onValueChange(posFor(startX))
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull() ?: break
                        if (change.changedToUp()) break
                        if (change.pressed && kotlin.math.abs(change.position.x - startX) >= slop) {
                            onValueChange(posFor(change.position.x))
                            change.consume()
                        }
                    }
                }
            },
    ) {
        Box(Modifier.fillMaxWidth().height(3.dp).align(Alignment.Center).background(MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(2.dp)))
        Box(Modifier.fillMaxWidth(fraction).height(3.dp).align(Alignment.CenterStart).background(MaterialTheme.colorScheme.primary, RoundedCornerShape(2.dp)))
        Box(
            Modifier.size(14.dp).align(Alignment.CenterStart).offset(x = maxWidth * fraction - 7.dp)
                .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(50)),
        )
    }
}

internal fun formatTime(timeMs: Long): String {
    if (timeMs == Long.MAX_VALUE) return "--:--"
    val totalSeconds = timeMs / 1_000L
    val hours = totalSeconds / 3_600L
    val minutes = (totalSeconds % 3_600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0) "%d:%02d:%02d".format(hours, minutes, seconds) else "%02d:%02d".format(minutes, seconds)
}

/** 总时长显示：未知/未就绪（≤0）用 --:--，与播放中占位区分。 */
internal fun formatDuration(durationMs: Long): String =
    if (durationMs > 0L) formatTime(durationMs) else "--:--"

/**
 * 坐标查询计时（诊断）：[positionInWindow] / [boundsInWindow] 会沿祖先图层链触发
 * `GraphicsLayerOwnerLayer.mapBounds → getMatrix → updateMatrix`（每次 `new` 两个 float[16]
 * 并跑全套 rotate/scale/timesAssign）。真机采样里这条链在滑动期占 20~40% 主线程样本，
 * 但来源有两家（Compose 语义机器 / 我们自己的 onGloballyPositioned），需要读数分开。
 */
internal inline fun <T> timedCoords(block: () -> T): T {
    val startedAt = System.nanoTime()
    val result = block()
    com.paneplay.diagnostics.RecompositionProbe
        .recordTime("coords", System.nanoTime() - startedAt)
    return result
}
