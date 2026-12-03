package com.paneplay.feature.compare

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.paneplay.analysis.FramePair
import com.paneplay.analysis.SeekPreviewFrames
import com.paneplay.analysis.referenceDisplayAspect
import com.paneplay.analysis.targetDisplayAspect
import com.paneplay.diagnostics.RecompositionProbe
import com.paneplay.diagnostics.RuntimeLog
import com.paneplay.playback.BufferingIndicatorPolicy
import com.paneplay.playback.GestureZone
import com.paneplay.playback.GestureZonePolicy
import com.paneplay.playback.SourceRole
import com.paneplay.playback.VideoDynamicRange
import com.paneplay.ui.AppDropdownMenu
import com.paneplay.ui.gesture.VideoZoomPolicy
import com.paneplay.ui.glass.SliderGlassMode
import com.paneplay.ui.glass.paneGlassRecorder
import com.paneplay.ui.theme.MediaTokens
import com.paneplay.ui.theme.needsUndoTipHost
import com.paneplay.ui.theme.rememberReducedMotion
import com.paneplay.ui.theme.rememberUndoTipVisible
import com.paneplay.ui.theme.undoTipEnter
import com.paneplay.ui.theme.undoTipExit
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

@Composable
private fun ProgressTrack(
    positionMs: Long,
    durationMs: Long,
    markers: List<com.paneplay.session.ObservationMarker>,
    /** 拖动中的位置回传给控制条时间文本；null=未拖动 */
    onDisplayPositionChange: (Long?) -> Unit,
    onSeekPreview: (Long) -> Unit,
    onSeekCommit: (Long) -> Unit,
    onSeekStart: () -> Unit,
    onSeekEnd: () -> Unit,
    onSeekCancel: () -> Unit,
    loopStartMs: Long,
    loopEndMs: Long,
    /**
     * 录制中正在打点的草稿区间（A 已打则非 -1）。
     *
     * 与上面已激活的 [loopStartMs]/[loopEndMs] 分开传，而不是调用方二选一合并：
     * 两者可以**同时存在**——用户在录一个新区间时，上一条循环可能还在跑。
     * 合并成一个入参就表达不了"旧的也在、新的在录"这一态。
     */
    draftStartMs: Long,
    draftEndMs: Long,
    /** 录制进行中（含离场）：决定草稿区间是否参与绘制。 */
    recording: Boolean,
    modifier: Modifier = Modifier,
) {
    val dragPositionMs = remember { mutableStateOf<Long?>(null) }
    // 拖动中拇指跟手（预览不即时 commit），未拖动时显示实际播放位置
    val displayPositionMs = dragPositionMs.value ?: positionMs
    val fraction = if (durationMs > 0) (displayPositionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    BoxWithConstraints(
        modifier.padding(vertical = 6.dp).pointerInput(durationMs) {
            val dragSlopPx = 10.dp.toPx()
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)

                fun positionFor(x: Float): Long =
                    (durationMs * (x / size.width)).toLong().coerceIn(0L, durationMs)

                onSeekStart()
                var latestPosition = positionFor(down.position.x)
                // 位移超过阈值才算拖动：点击（无移动）不请求预览图，只直接 seek
                var previewRequested = false
                var completed = false
                try {
                    var finished = false
                    while (!finished) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull() ?: break
                        when {
                            change.changedToUp() -> {
                                onSeekCommit(latestPosition)
                                onSeekEnd()
                                completed = true
                                finished = true
                            }
                            change.pressed -> {
                                if (kotlin.math.abs(change.position.x - down.position.x) >= dragSlopPx) {
                                    previewRequested = true
                                }
                                if (previewRequested) {
                                    latestPosition = positionFor(change.position.x)
                                    dragPositionMs.value = latestPosition
                                    onDisplayPositionChange(latestPosition)
                                    onSeekPreview(latestPosition)
                                }
                                change.consume()
                            }
                            else -> finished = true
                        }
                    }
                } finally {
                    dragPositionMs.value = null
                    onDisplayPositionChange(null)
                    if (!completed) onSeekCancel()
                }
            }
        },
    ) {
        Box(Modifier.fillMaxWidth().height(3.dp).align(Alignment.Center).background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(50)))
        Box(Modifier.fillMaxWidth(fraction).height(3.dp).align(Alignment.CenterStart).background(MaterialTheme.colorScheme.primary, RoundedCornerShape(50)))
        Box(
            Modifier.size(12.dp).align(Alignment.CenterStart).offset(x = maxWidth * fraction - 6.dp)
                .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(50)),
        )
        if (loopStartMs >= 0L && loopEndMs > loopStartMs && durationMs > 0L) {
            // A-B 循环区间：半透明高亮 + 起止边界竖线
            val startFraction = (loopStartMs.toFloat() / durationMs).coerceIn(0f, 1f)
            val endFraction = (loopEndMs.toFloat() / durationMs).coerceIn(startFraction, 1f)
            Box(
                Modifier.fillMaxHeight()
                    .align(Alignment.CenterStart)
                    .offset(x = maxWidth * startFraction)
                    .width(maxWidth * (endFraction - startFraction))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)),
            )
            Box(Modifier.size(2.dp, 12.dp).align(Alignment.CenterStart).offset(x = maxWidth * startFraction - 1.dp).background(MaterialTheme.colorScheme.primary))
            Box(Modifier.size(2.dp, 12.dp).align(Alignment.CenterStart).offset(x = maxWidth * endFraction - 1.dp).background(MaterialTheme.colorScheme.primary))
        }
        // ── 录制中的草稿区间（本次新增的反馈）────────────────────────────────
        // 用户口述（2026-09-27）：「a-b 的选中的时间没有看到是选中哪哪一段，没有反馈」。
        // 根因是打点过程中**时间轴上什么都没有**：原先只有「按 X 确认后」的已激活区间才会
        // 画在这里（上面那一块），而草稿 A/B 从来没进过这条进度条。
        //
        // 与已激活态的区别用**视觉层次**表达，不是靠文字说明：
        //   已激活：alpha 0.15 的整段高亮 + 两端实心竖线（"正在循环这一段"）
        //   录制中：alpha 0.28 的高亮（更实，因为它是当前操作对象）+ 两端竖线
        //           A 已打但 B 未打时，高亮只到"当前播放位置"（跟着画面长），表达"还在录"
        // 两者叠加时录制态画在上面，用户看到的是"我正在划的这段"压过"上次那条"。
        if (recording && durationMs > 0L && draftStartMs >= 0L) {
            // B 未打 → tail 取当前播放位置（区间还在长，"我录到哪了"）
            // B 已打 → tail 取 draftEndMs（区间已定）
            // 比例钳制与零宽保护统一走 draftBand，不在绘制代码里再写一份
            val tailMs = if (draftEndMs > draftStartMs) draftEndMs else positionMs
            val draft = LoopRecordingPolicy.draftBand(draftStartMs, tailMs, durationMs)
            if (draft != null) {
                Box(
                    Modifier.fillMaxHeight()
                        .align(Alignment.CenterStart)
                        .offset(x = maxWidth * draft.start)
                        .width(maxWidth * (draft.endInclusive - draft.start))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
                )
                // A 点：加粗竖线（起点是确定的；终点还没定时只画起点，不画一个会乱跑的假终点）
                Box(
                    Modifier.size(3.dp, 14.dp).align(Alignment.CenterStart)
                        .offset(x = maxWidth * draft.start - 1.5.dp)
                        .background(MaterialTheme.colorScheme.primary),
                )
                if (draftEndMs > draftStartMs) {
                    Box(
                        Modifier.size(3.dp, 14.dp).align(Alignment.CenterStart)
                            .offset(x = maxWidth * draft.endInclusive - 1.5.dp)
                            .background(MaterialTheme.colorScheme.primary),
                    )
                }
            }
        }
        markers.filter { it.positionMs in 0L..durationMs && durationMs > 0L }.forEach { marker ->
            val markerFraction = marker.positionMs.toFloat() / durationMs.toFloat()
            Box(
                Modifier.size(8.dp)
                    .align(Alignment.CenterStart)
                    .offset(x = maxWidth * markerFraction - 4.dp)
                    .background(MaterialTheme.colorScheme.tertiary, RoundedCornerShape(50)),
            )
        }
    }
}

@Composable
private fun PreviewFrame(bitmap: android.graphics.Bitmap, label: String, modifier: Modifier) {
    Box(modifier.aspectRatio(16f / 9f).clip(MaterialTheme.shapes.small)) {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = "$label 预览帧",
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
        )
        Text(
            label,
            modifier = Modifier.padding(4.dp),
            color = Color.White,
            style = MaterialTheme.typography.labelSmall,
        )
    }
}

/**
 * 单路内嵌音量条（长按静音键弹出）：逐路与「裁剪/整帧」共用同一份。
 * 点击该格任意处或音量条自身收起；左侧图标本身可切静音（原先点它只是关掉音量条，观感是"点了没用"）。
 */
@Composable
internal fun BoxScope.PaneVolumePopover(
    video: CompareVideo,
    controls: PerVideoControls,
    bottomOffset: androidx.compose.ui.unit.Dp = 72.dp,
    /** 滑块条观感档（音量/亮度共用一份设置）。**不给默认值**：漏传会静默回落默认档，与用户选择无法区分 */
    glassMode: SliderGlassMode,
    /**
     * 本格的采样源（格内小录制层）。null = 这一格没挂录制层（默认档，或不支持采样的表面）。
     * **不能传页面级那个 backdrop**：本浮层在录制容器内部，采样外层＝采到自己上一帧（拖影）。
     */
    glassBackdrop: LayerBackdrop?,
) {
    // 全格透明点击层：本格任意位置点击即收起（不依赖点击穿透）
    Box(
        Modifier.matchParentSize().pointerInput(video.id) {
            detectTapGestures { controls.onSourceVolumeOpenChange(null) }
        },
    )
    SliderGlassShell(
        glassMode = glassMode,
        backdrop = glassBackdrop,
        surfaceColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.align(Alignment.BottomCenter).padding(horizontal = 8.dp).offset(y = -bottomOffset)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                controls.onSourceVolumeOpenChange(null)
            },
    ) {
        val muted = controls.isSourceMuted(video.id)
        PopoverSliderBar(
            icon = {
                Box(
                    Modifier.size(40.dp).clip(CircleShape).clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { controls.onToggleMute(video.id) },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        if (muted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                        if (muted) "取消静音" else "静音",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            },
            value = controls.sourceVolume(video.id).toFloat().coerceIn(0f, 100f),
            onValueChange = { controls.onSourceVolumeChange(video.id, it.toInt()) },
            valueRange = 0f..100f,
            valueLabel = if (muted) "静音" else "${controls.sourceVolume(video.id)}%",
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/**
 * 拖动进度条的预览帧浮层：逐路与「裁剪/整帧」共用同一份。
 * 帧未提取完成前不渲染占位框；尺寸按拖动起始冻结，屏顶放不下时等比缩小。
 *
 * @param trackBounds 进度条在窗口中的矩形（调用方用 onTrackBounds 记录）
 * @param paneOrigin  该格/该路在窗口中的原点（Popup 偏移要按原点换算）
 */
@Composable
internal fun PaneSeekPreviewPopup(
    video: CompareVideo,
    controls: PerVideoControls,
    trackBounds: androidx.compose.ui.geometry.Rect?,
    paneOrigin: Offset,
) {
    if (controls.sourceSeekPreviewFor != video.id) return
    val previewFrame = controls.sourceSeekPreview?.frames?.firstOrNull() ?: return
    val tr = trackBounds ?: return
    val density = LocalDensity.current
    val cfg = LocalConfiguration.current
    val geo = remember(controls.sourceSeekPreviewFor, video.id, cfg) {
        val gapPx = with(density) { 10.dp.toPx() }
        val availAbove = (tr.top - gapPx).coerceAtLeast(0f)
        val fitWdp = availAbove / density.density * (200f / 112f)
        val pw = minOf(340f, fitWdp).toInt().dp.coerceIn(120.dp, 340.dp)
        val sw = with(density) { cfg.screenWidthDp.dp.toPx() }
        val pxW = with(density) { pw.toPx() }
        val pxH = pxW * 112f / 200f
        val winX = (sw / 2f - pxW / 2f).coerceIn(0f, (sw - pxW).coerceAtLeast(0f))
        val winY = (tr.top - pxH - gapPx).coerceAtLeast(0f)
        Triple(pw, (winX - paneOrigin.x).toInt(), (winY - paneOrigin.y).toInt())
    }
    val (previewW, ox, oy) = geo
    androidx.compose.ui.window.Popup(
        alignment = Alignment.TopStart,
        offset = androidx.compose.ui.unit.IntOffset(ox, oy),
        properties = androidx.compose.ui.window.PopupProperties(focusable = false),
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.92f),
            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            PreviewFrame(previewFrame.bitmap, previewFrame.label, Modifier.width(previewW))
        }
    }
}

data class PerVideoControls(
    val enabled: Boolean,
    val isMuted: Boolean,
    /** 长按快进目标倍率（仅用于长按提示徽章显示） */
    val holdSpeed: Float,
    /** 正在长按快进（全局任一 tile 长按前进） */
    val holdActive: Boolean,
    /** 当前长按目标路（只在该路画徽章，多路同框时不会同时出现多个） */
    val holdSourceId: String?,
    /** 屏幕亮度 0f~1f（手势闭包经 `latestControls` 读，见 VideoPane 里的说明） */
    val brightness: Float,
    val onBrightnessChange: (Float) -> Unit,
    val markers: List<com.paneplay.session.ObservationMarker>,
    val loopStartMs: Long,
    val loopEndMs: Long,
    /**
     * 区间录制相位 + **未 gate 的草稿**（卡片顶部 A→当前进度带用）。
     *
     * 走 `controls` 透传链路而不是另开页面级参数，理由同上面的 `autoReplay`：
     * 本项目为「透传漏传」付过六轮代价，链越长越危险，能搭既有链路就不另铺一条。
     *
     * 与传给 `ControlDrawerPanel` 的那份**取值不同**是有意的：面板只认真正录制中的
     * 草稿（离场期传 -1，避免闪一下残影），而进度带必须在离场期继续读到真实几何值才谈得上
     * 淡出——传 -1 会让它先塌成零宽再消失。
     */
    val loopRecordPhase: LoopRecordingPhase,
    val loopDraftStartMs: Long,
    val loopDraftEndMs: Long,
    val onPlayPause: () -> Unit,
    val isSourcePlaying: (String) -> Boolean,
    val onToggleSourcePlay: (String) -> Unit,
    val isEnded: (String) -> Boolean,
    /**
     * 工具栏「自动重播」开关（autoReplay）。放进本控件集而不是另开参数：它只被 VideoPane 的
     * 「播完露出重播」判据读，走既有 `controls` 透传链路最省且不会漏传——本项目为
     * 「gestures 漏传六轮」付过代价，透传链越长越危险（见本文件里相关注释）。
     */
    val autoReplay: Boolean,
    val onSourceSeekCommit: (String, Long) -> Unit,
    val onSourceSeekPreview: (String, Long) -> Unit,
    val onSourceSeekStart: (String) -> Unit,
    val onSourceSeekEnd: (String) -> Unit,
    val onSourceSeekCancel: (String) -> Unit,
    /** 当前拖动预览归属的路；null=无拖动。 */
    val sourceSeekPreviewFor: String?,
    /** 拖动中已提取的预览帧（单路）；null=尚未提取完成。 */
    val sourceSeekPreview: SeekPreviewFrames?,
    val sourcePositionMs: (String) -> Long,
    val sourceDurationMs: (String) -> Long,
    val onToggleMute: (String) -> Unit,
    val isSourceMuted: (String) -> Boolean,
    val sourceVolume: (String) -> Int,
    val onSourceVolumeChange: (String, Int) -> Unit,
    /** 单路音量条页面级互斥：同一时间最多一个 tile 展开（null=全收起）。 */
    val sourceVolumeOpenFor: String?,
    val onSourceVolumeOpenChange: (String?) -> Unit,
    val onAddMarker: () -> Unit,
    val onStep: (String, Long) -> Unit,
    /** 步进键点按后的反馈文案（如「10 秒」「3 帧」），由上游按当前模式/步长算好 */
    val stepFeedbackLabel: () -> String,
    /** 长按开始（forward=前进变速快进 / 后退临时暂停），松手回调恢复原状 */
    /** 长按视频 = 变速快进（仅此一种；回看走双击左半屏） */
    val onHoldStart: (String) -> Unit,
    val onHoldEnd: (String) -> Unit,
    val sourceSpeed: (String) -> Float,
    val onSourceSpeedChange: (String, Float) -> Unit,
    /** 该路是否处于异步（独立）态：控制进度条取自身位置、徽章「·独立」、菜单切换文案 */
    val isSourceDetached: (String) -> Boolean,
    /** 显式转入异步（位置保持当前，不 seek） */
    val onSourceDetach: (String) -> Unit,
    /** 回归同步：清速度覆盖、对齐到逻辑位置并恢复播放状态 */
    val onSourceReattach: (String) -> Unit,
) {
    companion object {
        /**
         * 「全惰性」控件集：只读冻结帧场景（检查页）用，逐路交互全部失效。
         *
         * 为什么收成工厂而不是让调用点只传 `enabled = false`：本类全部字段**不带默认值**
         * （漏传必须编译失败，门见 [GesturePlumbingTest.perVideoControlsWiresEveryDeclaredField]），
         * 调用点必须写满 40 个字段。检查页的取值是固定的（不播放、不回调、数值取中性值），
         * 收在一处定义，避免调用点各抄一份易漂移的默认值。
         */
        fun disabled(): PerVideoControls = PerVideoControls(
            enabled = false,
            isMuted = false,
            holdSpeed = 1f,
            holdActive = false,
            holdSourceId = null,
            brightness = 1f,
            onBrightnessChange = {},
            markers = emptyList(),
            loopStartMs = -1L,
            loopEndMs = -1L,
            loopRecordPhase = LoopRecordingPhase.IDLE,
            loopDraftStartMs = -1L,
            loopDraftEndMs = -1L,
            onPlayPause = {},
            isSourcePlaying = { false },
            onToggleSourcePlay = {},
            isEnded = { false },
            autoReplay = false,
            onSourceSeekCommit = { _, _ -> },
            onSourceSeekPreview = { _, _ -> },
            onSourceSeekStart = {},
            onSourceSeekEnd = {},
            onSourceSeekCancel = {},
            sourceSeekPreviewFor = null,
            sourceSeekPreview = null,
            sourcePositionMs = { 0L },
            sourceDurationMs = { 0L },
            onToggleMute = {},
            isSourceMuted = { false },
            sourceVolume = { 100 },
            onSourceVolumeChange = { _, _ -> },
            sourceVolumeOpenFor = null,
            onSourceVolumeOpenChange = {},
            onAddMarker = {},
            onStep = { _, _ -> },
            stepFeedbackLabel = { "" },
            onHoldStart = {},
            onHoldEnd = {},
            sourceSpeed = { 1f },
            onSourceSpeedChange = { _, _ -> },
            isSourceDetached = { false },
            onSourceDetach = {},
            onSourceReattach = {},
        )
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
/**
 * 逐格底部控制条：倍速 | 进度条 | 时间 | 静音 |（可选）「更多」⋮。
 *
 * 逐路路径（[VideoPane]）与「裁剪/整帧」路径（`CroppedVideoPane`）共用这一份实现，
 * 避免同一条控制条两处各写一遍。裁剪/整帧按用户 2026-10-04 口径传 [showMoreMenu] = false：
 * 去掉 ⋮ 后，「回到同步 / 独立播放 / 添加标记 / 重新加载 / 全屏播放」五个入口在该档不再出现。
 *
 * @param showMoreMenu 是否渲染 ⋮「更多」；裁剪/整帧档传 false（用户拍板：去 ⋮）
 * @param speedMenuOpen 倍速菜单开合；[VideoPane] 按 Esc 时要能一并收起，故状态留在调用方
 * @param moreMenuOpen 「更多」菜单开合；同上
 * @param onTrackBounds 进度条在窗口中的位置（手势层的 seek 预览浮层按它定位）
 * @param onFullscreen 「更多 → 全屏播放」；全屏态由调用方持有
 */
/**
 * 逐格中央控制键：两侧进退 + 中央大播放键（重播/暂停/播放三态）。
 *
 * 逐路路径（[VideoPane]）与「裁剪/整帧」路径（`CroppedVideoPane`）共用这一份实现。
 *
 * @param showSurfaceControls 控制层是否可见（由调用方按自己的显隐规则给：逐路是 controlsVisible、
 *   裁剪/整帧是「点选该格」）
 * @param onStepTick 步进发生（调用方据此续期自动隐藏计时）
 * @param onPressActiveChange 长按进行中（变速期间不得自动隐藏）
 * @param onFlash 一次性提示（如「◂◂ 0.5 秒」）
 * @param fullscreen 全屏态不画中央键（逐路全屏走的是独立 Dialog）
 * @param onRequestControlsVisible 步进时把控制层续显（自动隐藏计时重新起算）
 */
/**
 * 单指拖动手势：竖滑 = 音量（右半）/亮度（左半），横滑 = 进退（抬手才提交 seek）。
 *
 * 逐路路径（[VideoPane]）与「裁剪/整帧」路径（`CroppedVideoPane`）共用这一份实现。
 * 手势内部状态（起始点、轴向锁、累计比例、起始音量/亮度、寻道累计）就地持有；
 * 跨块共享的（多指态、提示生命周期、控件快照）由调用方透传。
 *
 * 缩放态或三个拖动类手势全关时**不挂检测器**：`detectDragGestures` 一旦运行就会消费单指拖动，
 * 与内部判据无关（真机报障「只能从屏幕边缘滑动」的根因），故两条守卫都写在这里。
 * `controls` 每拍重建，不能当 `pointerInput` 的 key（拖动中会重启手势），故函数内重新
 * `rememberUpdatedState`：闭包必须读**最新**的值型字段，否则亮度会「摆动后弹回」。
 */
@Composable
internal fun paneDragGestures(
    video: CompareVideo,
    controls: PerVideoControls,
    gestures: com.paneplay.playback.GestureSettings,
    zoomed: Boolean,
    multiTouchActive: Boolean,
    flashLifetime: GestureFlashLifetime,
    onFlashTick: () -> Unit,
    onFlashDuringGesture: (String) -> Unit,
): Modifier {
    val latestControls by rememberUpdatedState(controls)
    // 手势状态：单指拖动要分「竖滑（音量/亮度）」与「横滑（seek）」，靠首个有效位移
    // 锁定轴向（touchSlop 级），锁定后本次手势不再改判——否则斜着滑会两条路都触发。
    var dragStartPos by remember(video.id) { mutableStateOf<Offset?>(null) }
    // 平台触摸抖动阈值（AOSP TOUCH_SLOP = 8dp；3x 屏约 24px）。不在 pointerInput 闭包里
    // 读 LocalViewConfiguration（那里不是 @Composable 上下文）。
    val axisLockSlopPx = androidx.compose.ui.platform.LocalViewConfiguration.current.touchSlop

    /** null=未锁定，true=竖滑（音量/亮度），false=横滑（seek） */
    var dragVerticalAxis by remember(video.id) { mutableStateOf<Boolean?>(null) }
    var gestureSeekAccumMs by remember(video.id) { mutableStateOf(0L) }

    /**
     * 竖滑用「**手势起始值 + 浮点累计比例**」，不能每帧从「当前值 + 本帧位移」重算。
     *
     * 两个坑都出在这个重算上：
     *  · 音量是 Int 百分比，`(当前 + 0.2).toInt()` **截断向零** → 上滑时每帧都回到原整数
     *    （正增量永不进位），下滑时每帧都能减 1。真机现象正是「下滑流畅、上滑丢失/停顿」。
     *  · 亮度每帧读「当前亮度」，而写盘值被去重过，基准与显示值会互相追不上。
     *
     * 累计用浮点、只在最后取整，两侧就对称了。
     */
    var gestureAccumFraction by remember(video.id) { mutableStateOf(0f) }
    var gestureStartVolume by remember(video.id) { mutableStateOf(0f) }
    var gestureStartBrightness by remember(video.id) { mutableStateOf(1f) }
    return Modifier.pointerInput(video.id, gestures, zoomed) {
        // 缩放态**不挂拖动检测器**：放大后单指位移必须全部归平移
        // （2026-10-02 拍板「触发双指缩放后禁用其他手势」）；要调音量/亮度/进度先双击复位。
        // 判据必须进 key：`pointerInput` 的 lambda 只在挂载时跑一次，
        // 只有 key 变了才会真正装上/卸下检测器。
        if (zoomed) {
            return@pointerInput
        }
        // 三个拖动类手势（音量/亮度/进退）全关时**不挂拖动检测器**：
        // `detectDragGestures` 一旦运行就会消费单指拖动，与内部
        // `seekEnabled/volumeEnabled/brightnessEnabled` 判据无关。检查页正是三者全关
        // （只留捏合/双击复位），于是它把整页滚动吃掉 —— 真机报障「只能从屏幕边缘滑动」。
        if (!gestures.seekEnabled && !gestures.volumeEnabled && !gestures.brightnessEnabled) {
            return@pointerInput
        }
        // 竖滑=音量（右半）/亮度（左半），横滑=seek。竖滑必须限定纵向为主轴，
        // 否则与横滑抢手势（两者都是单指拖动）。
        detectDragGestures(
            onDragStart = { offset ->
                dragStartPos = offset
                dragVerticalAxis = null
                gestureSeekAccumMs = 0L
                gestureAccumFraction = 0f
                gestureStartVolume = latestControls.sourceVolume(video.id).toFloat()
                gestureStartBrightness = latestControls.brightness
            },
            onDragEnd = {
                // 横滑结束才提交 seek：拖动中只更新提示，避免每次位移都下一次 seek
                if (dragStartPos != null && gestureSeekAccumMs != 0L) {
                    val base = latestControls.sourcePositionMs(video.id)
                    val duration = latestControls.sourceDurationMs(video.id)
                    val target = (base + gestureSeekAccumMs).coerceIn(0L, duration.coerceAtLeast(1L))
                    latestControls.onSourceSeekCommit(video.id, target)
                }
                latestControls.onSourceSeekEnd(video.id)
                // 抬手：开始收尾计时（手势中一直是常显）
                flashLifetime.endGesture()
                onFlashTick()
                dragStartPos = null
                dragVerticalAxis = null
                gestureSeekAccumMs = 0L
                gestureAccumFraction = 0f
            },
            onDragCancel = {
                flashLifetime.endGesture()
                onFlashTick()
                dragStartPos = null
                dragVerticalAxis = null
                gestureSeekAccumMs = 0L
                gestureAccumFraction = 0f
            },
            onDrag = { change, dragAmount ->
                val start = dragStartPos ?: return@detectDragGestures
                // 两指落下的那一刻起，本次手势交给捏合缩放，单指分支不再动作
                // （否则放大/缩小会顺带把进度拖走）
                if (multiTouchActive) return@detectDragGestures
                if (dragVerticalAxis == null) {
                    val dx = kotlin.math.abs(change.position.x - start.x)
                    val dy = kotlin.math.abs(change.position.y - start.y)
                    // 位移太小还判不出方向：不锁、也不动作（touchSlop 由父层保证）
                    if (dx < axisLockSlopPx && dy < axisLockSlopPx) {
                        return@detectDragGestures
                    }
                    dragVerticalAxis = dy > dx
                    // 锁定为横滑即开 seek 会话（与进度条拖动同一条链路：
                    // onSeekStart → Preview → Commit → End），使预览帧有归属的 gestureId
                    if (dragVerticalAxis == false) latestControls.onSourceSeekStart(video.id)
                }
                if (dragVerticalAxis == false) {
                    if (gestures.seekEnabled && size.width > 0) {
                        gestureSeekAccumMs += ((dragAmount.x / size.width.toFloat()) * SWIPE_SEEK_FULL_WIDTH_MS).toLong()
                        val seconds = gestureSeekAccumMs / 1000L
                        onFlashDuringGesture(
                            if (seconds >= 0) "+${seconds}s" else "${seconds}s",
                        )
                        // 拖动中让画面跟着走：发 seek 预览（现有链路会抽帧显示，
                        // 拖动期间不真正 seek，抬手才提交——VLC/CloudStream 同）
                        val start = dragStartPos
                        if (start != null) {
                            val base = latestControls.sourcePositionMs(video.id)
                            val duration = latestControls.sourceDurationMs(video.id)
                            latestControls.onSourceSeekPreview(
                                video.id,
                                (base + gestureSeekAccumMs).coerceIn(0L, duration.coerceAtLeast(1L)),
                            )
                        }
                    }
                } else if (size.height > 0) {
                    // 上滑增大：屏幕 y 向下为正，故取负。
                    // 基准用**短边**：竖屏 tíle 是 16:9，用 height 会让灵敏度随
                    // 布局模式变化；VLC/mpv 也都用短边（`yRange`=短边 + 系数）。
                    // 上滑增大：屏幕 y 向下为正，故取负。
                    // 基准用**短边**：tile 是 16:9 宽扁容器，用 height 会让灵敏度
                    // 随布局模式变化；VLC/mpv 也都用短边（`yRange` + 系数）。
                    val verticalBasis = minOf(size.width, size.height).toFloat() * GESTURE_VERTICAL_FULL_SWEEP
                    gestureAccumFraction += -dragAmount.y / verticalBasis
                    // 音量为右半屏、亮度为左半屏——用**手势起点**判定，不能在拖动中按
                    // 当前位置重判：手指从右半滑到左半会让「音量」中途变成「亮度」。
                    if (start.x > size.width / 2f) {
                        if (gestures.volumeEnabled) {
                            // 从起始值 + 累计比例取整（不要从「当前 Int + 本帧位移」重算：
                            // 正的小增量会被 toInt() 截断吞掉，上滑就不动）
                            val next = (gestureStartVolume + gestureAccumFraction * 100f)
                                .roundToInt().coerceIn(0, 100)
                            latestControls.onSourceVolumeChange(video.id, next)
                            onFlashDuringGesture("音量 $next%")
                        }
                    } else {
                        if (gestures.brightnessEnabled) {
                            val next = (gestureStartBrightness + gestureAccumFraction)
                                .coerceIn(0.01f, 1f)
                            latestControls.onBrightnessChange(next)
                            onFlashDuringGesture("亮度 ${(next * 100).roundToInt()}%")
                        }
                    }
                }
            },
        )
    }
}

@Composable
internal fun PaneCenterControls(
    video: CompareVideo,
    controls: PerVideoControls,
    latestControls: PerVideoControls,
    showSurfaceControls: Boolean,
    reducedMotion: Boolean,
    hideControlsImmediately: Boolean,
    // 手机档只留播放键：去掉两侧进退（用户拍板）
    playOnly: Boolean = false,
    /** 播放键尺寸：按格高自适应（竖屏切片格矮，固定 50dp 会显得过大） */
    keySize: androidx.compose.ui.unit.Dp = 50.dp,
    fullscreen: Boolean = false,
    modifier: Modifier = Modifier,
    onStepTick: () -> Unit = {},
    onPressActiveChange: (Boolean) -> Unit = {},
    onFlash: (String) -> Unit = {},
    onRequestControlsVisible: () -> Unit = {},
) {
    // 播放态**不是** Compose 可观察状态：宿主给的是 `coordinator.isSourcePlaying(id)` 这类查询，
    // 宿主不重组时图标会一直停在旧值（真机复测：工具条已是暂停、格内仍是「播放」）→ 本组件自己轮询。
    var playingNow by remember(video.id) { mutableStateOf(controls.isSourcePlaying(video.id)) }
    var endedNow by remember(video.id) { mutableStateOf(controls.isEnded(video.id)) }
    LaunchedEffect(video.id) {
        while (true) {
            playingNow = controls.isSourcePlaying(video.id)
            endedNow = controls.isEnded(video.id)
            kotlinx.coroutines.delay(400L)
        }
    }
// 中央大播放键 + 两侧进退（Box+clickable 突破 IconButton 48dp 最小触控，中央大、两侧明显小）
    if (!fullscreen) {
        Box(
            modifier,
            contentAlignment = Alignment.Center,
        ) {
            androidx.compose.animation.AnimatedVisibility(
                visible = showSurfaceControls,
                enter = if (reducedMotion) androidx.compose.animation.EnterTransition.None else fadeIn(tween(400)),
                exit = if (reducedMotion || hideControlsImmediately) androidx.compose.animation.ExitTransition.None else fadeOut(tween(400)),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (!playOnly) {
                        RepeatStepButton(
                            icon = Icons.Default.FastRewind,
                            contentDescription = "后退",
                            onStep = {
                                onRequestControlsVisible()
                                onStepTick()
                                controls.onStep(video.id, -1L)
                                // 与手势同款反馈：点按步进也浮出「−10 秒」提示，
                                // 否则按键点击与双击/横滑是两套观感（用户要求统一）
                                val label = latestControls.stepFeedbackLabel()
                                if (label.isNotEmpty()) onFlash("◂◂ $label")
                            },
                            onPressStart = { onPressActiveChange(true) },
                            onPressEnd = { onPressActiveChange(false) },
                        )
                        Spacer(Modifier.width(16.dp))
                    }
                    Box(
                        Modifier.size(keySize).background(Color.Black.copy(alpha = 0.28f), androidx.compose.foundation.shape.CircleShape)
                            // 无涟漪：圆形按钮上的默认方形涟漪与这一层的观感不符（同静音键）
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) { controls.onToggleSourcePlay(video.id) },
                        contentAlignment = Alignment.Center,
                    ) {
                        val icon = when {
                            endedNow -> Icons.Default.Replay
                            playingNow -> Icons.Default.Pause
                            else -> Icons.Default.PlayArrow
                        }
                        // 读屏随状态：播完读「重播」、在播读「暂停」、否则读「播放」。
                        // 原先恒读「播放/暂停」，播完那一刻读屏说的动作与实际相反。
                        Icon(
                            icon,
                            when {
                                endedNow -> "重播"
                                playingNow -> "暂停"
                                else -> "播放"
                            },
                            tint = Color.White,
                            modifier = Modifier.size(keySize * 0.52f),
                        )
                    }
                    Spacer(Modifier.width(16.dp))
                    if (!playOnly) {
                        RepeatStepButton(
                            icon = Icons.Default.FastForward,
                            contentDescription = "前进",
                            onStep = {
                                onRequestControlsVisible()
                                onStepTick()
                                controls.onStep(video.id, 1L)
                                val label = latestControls.stepFeedbackLabel()
                                if (label.isNotEmpty()) onFlash("$label ▸▸")
                            },
                            onPressStart = { onPressActiveChange(true) },
                            onPressEnd = { onPressActiveChange(false) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun PaneControlBar(
    video: CompareVideo,
    controls: PerVideoControls,
    modifier: Modifier = Modifier,
    showMoreMenu: Boolean = true,
    // 手机档只留进度条（用户拍板：手机上切片/横屏整帧只显示进度条和播放键）
    progressOnly: Boolean = false,
    // 格高不足时压缩控制条（短格不溢出边界，用户 2026-10-04 第 4 步）
    compressed: Boolean = false,
    speedMenuOpen: Boolean = false,
    onSpeedMenuOpenChange: (Boolean) -> Unit = {},
    moreMenuOpen: Boolean = false,
    onMoreMenuOpenChange: (Boolean) -> Unit = {},
    onTrackBounds: (androidx.compose.ui.geometry.Rect) -> Unit = {},
    onReloadSource: (String) -> Unit = {},
    onFullscreen: () -> Unit = {},
    onStepTick: () -> Unit = {},
    onPressActiveChange: (Boolean) -> Unit = {},
    onFlash: (String) -> Unit = {},
) {
    var dragTimeMs by remember(video.id) { mutableStateOf<Long?>(null) }
    // 传输键必须自己跟上播放态：宿主给的是 coordinator 查询、不是 Compose 状态（与中央键同一处理）
    var playingNow by remember(video.id) { mutableStateOf(controls.isSourcePlaying(video.id)) }
    var endedNow by remember(video.id) { mutableStateOf(controls.isEnded(video.id)) }
    LaunchedEffect(video.id) {
        while (true) {
            playingNow = controls.isSourcePlaying(video.id)
            endedNow = controls.isEnded(video.id)
            kotlinx.coroutines.delay(400L)
        }
    }
    Column(
        modifier.fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    0f to Color.Transparent,
                    0.32f to Color.Black.copy(alpha = 0.26f),
                    1f to Color.Black.copy(alpha = 0.40f),
                )
            )
            .padding(horizontal = 4.dp, vertical = 2.dp)
            // 用户要求：轨道与上行按键**整体下移** 6dp（上一版我错把轨道单独上移，方向反了）
            .offset(y = 6.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (progressOnly) {
                Text(
                    formatTime(dragTimeMs ?: controls.sourcePositionMs(video.id)),
                    color = Color.White,
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace),
                )
                Spacer(Modifier.weight(1f))
                Text(
                    formatDuration(controls.sourceDurationMs(video.id)),
                    color = Color.White,
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace),
                )
            } else {
                // 等权三格：左时间（1f）· 中传输键 · 右三枚（1f，末端对齐）。
                // 两侧等权 ⇒ 中间自然落在真正的中线上，且三格互不重叠（覆盖层的做法会在窄宽度下叠字）。
                Box(Modifier.weight(1f)) {
                    Text(
                        "${formatTime(dragTimeMs ?: controls.sourcePositionMs(video.id))} / ${formatDuration(controls.sourceDurationMs(video.id))}",
                        color = Color.White,
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace),
                    )
                }
                RepeatStepButton(
                    icon = Icons.Default.FastRewind,
                    contentDescription = "后退",
                    onStep = {
                        onStepTick()
                        controls.onStep(video.id, -1L)
                        val label = controls.stepFeedbackLabel()
                        if (label.isNotEmpty()) onFlash("◂◂ $label")
                    },
                    onPressStart = { onPressActiveChange(true) },
                    onPressEnd = { onPressActiveChange(false) },
                )
                Box(
                    Modifier.size(34.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { controls.onToggleSourcePlay(video.id) },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        when {
                            endedNow -> Icons.Default.Replay
                            playingNow -> Icons.Default.Pause
                            else -> Icons.Default.PlayArrow
                        },
                        when {
                            endedNow -> "重播"
                            playingNow -> "暂停"
                            else -> "播放"
                        },
                        tint = Color.White,
                        modifier = Modifier.size(22.dp),
                    )
                }
                RepeatStepButton(
                    icon = Icons.Default.FastForward,
                    contentDescription = "前进",
                    onStep = {
                        onStepTick()
                        controls.onStep(video.id, 1L)
                        val label = controls.stepFeedbackLabel()
                        if (label.isNotEmpty()) onFlash("$label ▸▸")
                    },
                    onPressStart = { onPressActiveChange(true) },
                    onPressEnd = { onPressActiveChange(false) },
                )
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box {
                            Box(
                                Modifier.size(32.dp).clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                ) { onSpeedMenuOpenChange(true); controls.onSourceVolumeOpenChange(null) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text("${formatSpeed(controls.sourceSpeed(video.id))}", color = Color.White.copy(alpha = 0.92f), style = MaterialTheme.typography.labelSmall.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace))
                            }
                            AppDropdownMenu(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                                expanded = speedMenuOpen, onDismissRequest = { onSpeedMenuOpenChange(false) }
                            ) {
                                listOf(0.5f, 1f, 1.5f, 2f).forEach { s ->
                                    DropdownMenuItem(text = { Text(formatSpeed(s)) }, onClick = { onSpeedMenuOpenChange(false); controls.onSourceSpeedChange(video.id, s) })
                                }
                            }
                        }
                        Box(
                            Modifier.size(32.dp)
                                .combinedClickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = { controls.onToggleMute(video.id) },
                                    onLongClick = {
                                        controls.onSourceVolumeOpenChange(video.id)
                                        onMoreMenuOpenChange(false)
                                        onSpeedMenuOpenChange(false)
                                    },
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                if (controls.isSourceMuted(video.id)) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                                if (controls.isSourceMuted(video.id)) "取消静音" else "静音",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        if (showMoreMenu) {
                            Box {
                                Box(
                                    Modifier.size(32.dp).clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                    ) { onMoreMenuOpenChange(true); controls.onSourceVolumeOpenChange(null) },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Default.MoreVert, "更多", tint = Color.White, modifier = Modifier.size(20.dp))
                                }
                                AppDropdownMenu(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                                    expanded = moreMenuOpen, onDismissRequest = { onMoreMenuOpenChange(false) }
                                ) {
                                    if (controls.isSourceDetached(video.id)) {
                                        DropdownMenuItem(text = { Text("回到同步") }, onClick = { onMoreMenuOpenChange(false); controls.onSourceReattach(video.id) })
                                    } else {
                                        DropdownMenuItem(text = { Text("独立播放") }, onClick = { onMoreMenuOpenChange(false); controls.onSourceDetach(video.id) })
                                    }
                                    DropdownMenuItem(text = { Text("添加标记") }, onClick = { onMoreMenuOpenChange(false); controls.onAddMarker() })
                                    DropdownMenuItem(text = { Text("重新加载") }, onClick = { onMoreMenuOpenChange(false); onReloadSource(video.id) })
                                    DropdownMenuItem(text = { Text("全屏播放") }, onClick = { onMoreMenuOpenChange(false); onFullscreen() })
                                }
                            }
                        }
                    }
                }
            }
        }
        Box(
            Modifier.fillMaxWidth().height(if (compressed) 22.dp else 32.dp)
                // 用户要求：上行按键不动，**轨道再上移 2dp**
                .offset(y = (-2).dp)
                .onGloballyPositioned { onTrackBounds(timedCoords { it.boundsInWindow() }) },
        ) {
            ProgressTrack(
                controls.sourcePositionMs(video.id),
                controls.sourceDurationMs(video.id).coerceAtLeast(1L),
                controls.markers,
                { dragTimeMs = it },
                { controls.onSourceSeekPreview(video.id, it) },
                { controls.onSourceSeekCommit(video.id, it) },
                { controls.onSourceSeekStart(video.id) },
                { controls.onSourceSeekEnd(video.id) },
                { controls.onSourceSeekCancel(video.id) },
                controls.loopStartMs,
                controls.loopEndMs,
                controls.loopDraftStartMs,
                controls.loopDraftEndMs,
                LoopRecordingPolicy.isSessionActive(controls.loopRecordPhase),
                Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
internal fun VideoPane(
    video: CompareVideo,
    modifier: Modifier,
    onReferenceSourceChange: (String) -> Unit,
    onRoleChange: (String, SourceRole) -> Unit,
    offsetMs: Long,
    onOffsetChange: (String, Long) -> Unit,
    isSeeking: Boolean,
    isGrid: Boolean,
    onReplaceSource: (String) -> Unit,
    controls: PerVideoControls,
    /** 视频表面手势开关（设置页「手势」分组，默认全开） */
    gestures: com.paneplay.playback.GestureSettings,
    isVideoOverlayEnabled: Boolean,
    errorMessage: String? = null,
    performanceOverlayEnabled: Boolean = false,
    performanceState: com.paneplay.playback.PerformanceSessionState? = null,
    isReady: Boolean = false,
    blockedMessage: String? = null,
    telemetry: com.paneplay.playback.PlaybackTelemetry = com.paneplay.playback.PlaybackTelemetry(),
    syncTelemetry: com.paneplay.playback.SyncTelemetry = com.paneplay.playback.SyncTelemetry(),
    forceTextureView: Boolean = false,
    isInspectionTarget: Boolean = false,
    /** 检查页瞬态表面：拆除时把 player 归还给工作区（防落地闪） */
    transientSurface: Boolean = false,
    inspectionMode: InspectionMode? = null,
    /** 检查页 pair：非空时在冻结目标 tile 上按 [inspectionMode] 渲染对比层（五种方式共用） */
    inspectionPair: com.paneplay.analysis.FramePair? = null,
    /** 检查页并排对比是否上下排列：帧盒高度按两行算（见 `pairLayerHeight`/`PairStackGap`） */
    pairStacked: Boolean = false,
    inspectionOverlayOpacity: Long,
    inspectionBlinkIntervalMs: Long,
    stretch: Boolean = false,
    resizeMode: Int,
    onResizeModeChange: (Int) -> Unit = {},
    onReloadSource: (String) -> Unit = {},
) {
    com.paneplay.diagnostics.RecompositionProbe.hit("pane")
    var zoomScale by remember(video.id) { mutableStateOf(1f) }

    /**
     * 手势闭包必须读**最新**的 `controls`。
     *
     * 闭包挂在下述 `pointerInput` 里，而那些块的 key 只有 `video.id/gestures`——
     * **没有 `controls`**（它每拍都重建，若当 key 会让手势在拖动中被反复重启）。
     * 于是闭包按值捕获的是创建那一刻的整个 `controls` 快照：
     *  · `brightness`（值型）永远停在初始值 → 亮度手势「摆动后弹回 100%」
     *  · `sourceVolumeOpenFor`（值型）永远为 null → 点画面时无法收起音量浮层
     *  · `sourceVolume`/`isSourcePlaying` 是 lambda，每次调用读实时 state，所以一直正常
     * 这正是「音量手势好、亮度手势坏」不对称的来源。
     *
     * 用 `rememberUpdatedState` 是这类问题的通行解法（Compose 官方推荐用法），
     * 一处覆盖全部值型字段，不必逐个把字段改成 lambda。
     */
    val latestControls by rememberUpdatedState(controls)
    // 多指监视：捏合与单指拖动是两条独立手势通道，两个手指落下时
    // 单指拖动仍会继续跟踪第一根手指——两指张开/并拢天然带横向分量，就被判成「滑动进退」。
    // 调研里 Accepted 的解法是按 pointer 数量分流（SO 79795135）：两指及以上时单指分支放弃。
    // 捏合本身已改为自建手势（`VideoZoomPolicy.shouldConsumeGesture` 决定谁消费位移，见下方 pointerInput），
    // 不再用 `Modifier.transformable`：它在整页滚动容器里会被滚动抢走。
    var multiTouchActive by remember(video.id) { mutableStateOf(false) }

    /**
     * 本格的采样源：**只录这一格的视频画面**，供本格音量条做玻璃。
     *
     * 不能复用页面级 `toolbarGlassBackdrop`：本格音量条在页面录制容器**内部**，
     * 采样外层那个 layer 会采到它自己上一帧的画面（自反馈拖影）。
     * 挂载见下面的 `paneGlassRecorder` 门：只有（本格音量条打开 + 档位要玻璃）时才付录制开销。
     */
    val paneGlassBackdrop = rememberLayerBackdrop()
    val paneSliderGlassMode = LocalSliderGlassMode.current
    // 竖滑/双击的瞬时提示（音量百分比、亮度百分比、进退秒数）
    /** 视频区长按（变速快进）进行中：抬手时用它触发 hold-end */
    var gestureHoldActive by remember { mutableStateOf(false) }

    /**
     * 提示生命周期由 [GestureFlashLifetime] 管：**手势中常显、松手后延时收**。
     *
     * 不能用「每帧重开计时」近似——手指按住不动就不再刷新，计时反而先到
     * （真机报障：上滑亮度持续久一点，提示先被收了）。
     */
    // 时间源经 CompositionLocal 注入：生产是真实时钟，门里换成虚拟时钟以验证延时收起
    val gestureFlashClock = LocalGestureFlashClock.current
    val flashLifetime = remember { GestureFlashLifetime(clock = gestureFlashClock) }

    /** 每次内容变化递增，驱动重组与计时 effect */
    var gestureFlashTick by remember { mutableIntStateOf(0) }

    /** 手势进行中的提示（音量/亮度/横滑）：跟着手势走，抬手才起收尾计时 */
    val flashDuringGesture: (String) -> Unit = { text ->
        flashLifetime.showDuringGesture(text)
        gestureFlashTick++
    }

    /** 一次性提示（双击进退）：立刻起短计时 */
    val flashOnce: (String) -> Unit = { text ->
        flashLifetime.showOnce(text)
        gestureFlashTick++
    }
    // 计时只认 deadline：手势进行中 deadline 为 null（不回收、无限等），
    // 抬手/双击时才设置截止时间。因此「手指按住不动」不会让提示先消失。
    // 提示的配套回收机制：与裁剪/整帧共用同一份实现（只搬 UI 不搬它 → 提示永不消失）
    GestureFlashRecycler(flashLifetime, gestureFlashTick) { gestureFlashTick++ }
    var zoomOffset by remember(video.id) { mutableStateOf(Offset.Zero) }
    var fullscreen by remember(video.id) { mutableStateOf(false) }
    var controlsVisible by remember(video.id) { mutableStateOf(false) }
    var hideControlsImmediately by remember(video.id) { mutableStateOf(false) }
    val density = androidx.compose.ui.platform.LocalDensity.current
    // 进度条容器窗口坐标：窗口级 Popup 预览跟随拖动拇指定位，且不被视频 clip 限制
    var trackBounds by remember(video.id) { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    // 帧 Box 窗口原点：预览 Popup 用 TopStart + 相对 offset，锚在帧 Box（稳定，不随轨道宽度变化）
    var paneOrigin by remember(video.id) { mutableStateOf(androidx.compose.ui.unit.IntOffset.Zero) }
    // 单路音量条页面级互斥：状态提升到 Activity，同一时间最多一个 tile 展开
    val sourceVolOpen = controls.sourceVolumeOpenFor == video.id
    var moreMenuOpen by remember(video.id) { mutableStateOf(false) }
    var speedMenuOpen by remember(video.id) { mutableStateOf(false) }
    var dragTimeMs by remember(video.id) { mutableStateOf<Long?>(null) }
    // 步进（含长按重复）刷新自动隐藏计时：长按期间控制层不消失
    var stepTick by remember(video.id) { mutableStateOf(0) }
    // 长按进行中（变速不触发 stepTick，需单独抑制自动隐藏，否则控制层隐身→手势取消→变速中断）
    var holdActive by remember(video.id) { mutableStateOf(false) }
    // 着手(down→up)期间抑制自动隐藏：早于 350ms hold 生效，持按全程控制层常驻
    var pressingActive by remember(video.id) { mutableStateOf(false) }
    var tileFocused by remember(video.id) { mutableStateOf(false) }
    val tileInteractionSource = remember(video.id) { MutableInteractionSource() }
    val tileHovered by tileInteractionSource.collectIsHoveredAsState()
    val showSurfaceControls = controls.enabled &&
        (
            controlsVisible ||
                tileFocused ||
                tileHovered ||
                // 播完强制露出：否则控制层已自动隐藏时，中央那枚重播键（isEnded -> Replay）
                // 根本不在屏幕上 —— 用户看不到任何重播入口。判据见 ReplayEntryPolicy。
                ReplayEntryPolicy.shouldRevealControlsOnEnded(controls.isEnded(video.id), controls.autoReplay)
        )
    val reducedMotion = rememberReducedMotion()
    LaunchedEffect(video.id, controls.isSourcePlaying(video.id), stepTick, controlsVisible, holdActive, pressingActive, isSeeking, controls.sourceSeekPreviewFor) {
        // 拖动进度条（本路是 seek 预览目标）期间不自动隐藏——否则拖到一半控制条被收走
        if (controls.isSourcePlaying(video.id) && !holdActive && !pressingActive && !isSeeking && controls.sourceSeekPreviewFor != video.id) {
            delay(2000)
            controlsVisible = false
        }
    }
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            // 检查目标不再画外框（2026-10-02 用户拍板④：不要外框），桌面/工作区都不再出现琥珀描边
            .then(if (isInspectionTarget && inspectionMode == InspectionMode.OVERLAY) Modifier.graphicsLayer(alpha = 0.55f) else Modifier)
            .onFocusChanged { tileFocused = it.isFocused }
            .hoverable(tileInteractionSource, enabled = controls.enabled)
            .focusable(enabled = controls.enabled)
            .onPreviewKeyEvent { event ->
                when {
                    event.key == Key.Spacebar && event.type == KeyEventType.KeyDown -> {
                        controls.onToggleSourcePlay(video.id)
                        true
                    }
                    event.key == Key.Escape && event.type == KeyEventType.KeyDown -> {
                        latestControls.onSourceVolumeOpenChange(null)
                        moreMenuOpen = false
                        speedMenuOpen = false
                        true
                    }
                    else -> false
                }
            },
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 1.dp,
    ) {
        Column(Modifier.fillMaxWidth().then(if (stretch) Modifier.fillMaxHeight() else Modifier)) {
            // Measure the frame height from the card width so every card gets the same stable slot.
            BoxWithConstraints(Modifier.fillMaxWidth().then(if (stretch) Modifier.fillMaxHeight() else Modifier)) {
                // 帧盒高度按**对比层真实几何**算，不再恒按 16:9：并排两帧时按各帧**内容**画幅算
                // （宽高比不同的那一帧在共同画布上留了黑边，并排显示时黑边已裁掉），其余方式两帧
                // 叠在同一张共同画布上，按画布比例算。pair 未就绪时退回原行为。
                val pair = inspectionPair
                val pairCanvasAspect = pair?.reference?.let { it.width.toFloat() / it.height.coerceAtLeast(1) }
                val frameHeight = when {
                    pair == null || pairCanvasAspect == null || pairCanvasAspect <= 0f ->
                        if (stretch) maxHeight else maxWidth * 0.5625f
                    inspectionMode == null -> maxWidth / pairCanvasAspect
                    else -> pairLayerHeight(
                        width = maxWidth,
                        mode = inspectionMode,
                        stacked = pairStacked,
                        referenceAspect = pair.referenceDisplayAspect(),
                        targetAspect = pair.targetDisplayAspect(),
                        canvasAspect = pairCanvasAspect,
                    )
                }
                Box(
                    Modifier.fillMaxWidth().height(frameHeight)
                        .onGloballyPositioned {
                            paneOrigin = timedCoords {
                                androidx.compose.ui.unit.IntOffset(
                                    it.positionInWindow().x.toInt(),
                                    it.positionInWindow().y.toInt(),
                                )
                            }
                        }
                        .then(
                            if (gestures.pinchZoomEnabled) {
                                // 不用 Modifier.transformable：本页在整页 verticalScroll 里，两者会互相抢
                                // （官方 transformable 文档自己写明「canPan = { scale != 1f } 才能在可滚动容器里
                                // 正常工作」，且 1.4 起有过 transform 与 scroll 互吃的已知问题）。自建手势：
                                // **两指在手才 consume**（捏合与平移都归两指），单指一律不 consume——
                                // 真机报障「只能从屏幕边缘滑动」就是旧判据在放大后仍让单指平移造成的。
                                Modifier.pointerInput(video.id) {
                                    awaitEachGesture {
                                        awaitFirstDown(requireUnconsumed = false)
                                        do {
                                            val event = awaitPointerEvent()
                                            val pressed = event.changes.count { it.pressed }
                                            if (VideoZoomPolicy.shouldConsumeGesture(pressed, zoomScale)) {
                                                val zoomChange = event.calculateZoom()
                                                val panChange = event.calculatePan()
                                                if (zoomChange != 1f) {
                                                    zoomScale = VideoZoomPolicy.clampScale(zoomScale * zoomChange)
                                                    // 缩放改变可平移余量：立即收紧（捏小后旧偏移可能已超界）
                                                    zoomOffset = VideoZoomPolicy.clampOffset(
                                                        zoomOffset,
                                                        boxWidth = size.width.toFloat(),
                                                        boxHeight = size.height.toFloat(),
                                                        scale = zoomScale,
                                                    )
                                                }
                                                if (zoomScale > 1f) {
                                                    // 平移限位：内容必须始终盖住帧盒（用户 2026-10-02 拍板：
                                                    // 之前能把画面整幅拖出框外）。余量 = (scale−1)×边长/2。
                                                    zoomOffset = VideoZoomPolicy.clampOffset(
                                                        zoomOffset + panChange,
                                                        boxWidth = size.width.toFloat(),
                                                        boxHeight = size.height.toFloat(),
                                                        scale = zoomScale,
                                                    )
                                                } else {
                                                    zoomOffset = Offset.Zero
                                                }
                                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                                            }
                                        } while (event.changes.any { it.pressed })
                                    }
                                }
                            } else {
                                Modifier
                            },
                        )
                        .pointerInput(video.id, gestures) {
                            detectTapGestures(
                                onTap = {
                                    if (latestControls.sourceVolumeOpenFor != null) {
                                        latestControls.onSourceVolumeOpenChange(null)
                                    } else {
                                        hideControlsImmediately = controlsVisible
                                        controlsVisible = !controlsVisible
                                    }
                                },
                                onLongPress = { offset ->
                                    // 长按视频任意位置 = 变速快进（用户拍板：替代原先只有步进键才有的长按）。
                                    // 回看走双击左半屏（见 onDoubleTap）。
                                    //
                                    // **暂停态不进入**：暂停时长按没有任何可感知效果（不改位置、不播放），
                                    // 只会在画面上留一个假的「倍速播放中」徽章（用户报障）。
                                    // YouTube 的长按快进同样只在播放态有意义。
                                    //
                                    // 缩放态禁用长按（2026-10-02 拍板「触发双指缩放后禁用其他手势」）：
                                    // 放大后位移全部归平移，要变速先双击复位。
                                    if (VideoZoomPolicy.isZoomed(zoomScale, zoomOffset)) {
                                        return@detectTapGestures
                                    }
                                    if (!latestControls.isSourcePlaying(video.id)) {
                                        return@detectTapGestures
                                    }
                                    latestControls.onHoldStart(video.id)
                                    holdActive = true
                                    gestureHoldActive = true
                                    flashLifetime.endGesture()
                                    gestureFlashTick++
                                },
                                onDoubleTap = { offset ->
                                    // 缩放态：双击＝**清除缩放**（回 1.0x 并居中），所有页面通用。
                                    // 早期这一支只在像素检视页由设置开关打开，播放页双击被
                                    // 进退/播放占用 ⇒ 放大后没有一键复位的路（2026-10-02 拍板统一）。
                                    if (VideoZoomPolicy.isZoomed(zoomScale, zoomOffset)) {
                                        zoomScale = 1f
                                        zoomOffset = Offset.Zero
                                        return@detectTapGestures
                                    }
                                    // 未缩放时：双击语义照主流播放器的分区做法（左 1/3 退、右 1/3 进、中 1/3 播放暂停），
                                    // 由设置页手势分组控制。
                                    when (GestureZonePolicy.zoneOf(offset.x, size.width.toFloat())) {
                                        GestureZone.LEFT -> if (gestures.doubleTapSeekEnabled) {
                                            // 原先只闪提示、不真的跳——用户报「有提示但不生效」。
                                            val base = latestControls.sourcePositionMs(video.id)
                                            latestControls.onSourceSeekCommit(
                                                video.id,
                                                (base - gestures.doubleTapSeekMs).coerceAtLeast(0L),
                                            )
                                            flashOnce("◂◂ ${gestures.doubleTapSeekMs / 1000} 秒")
                                        }
                                        GestureZone.RIGHT -> if (gestures.doubleTapSeekEnabled) {
                                            val base = latestControls.sourcePositionMs(video.id)
                                            val duration = latestControls.sourceDurationMs(video.id)
                                            latestControls.onSourceSeekCommit(
                                                video.id,
                                                (base + gestures.doubleTapSeekMs).coerceIn(0L, duration.coerceAtLeast(1L)),
                                            )
                                            flashOnce("${gestures.doubleTapSeekMs / 1000} 秒 ▸▸")
                                        }
                                        GestureZone.CENTER ->
                                            if (gestures.doubleTapPlayEnabled) latestControls.onToggleSourcePlay(video.id)
                                    }
                                },
                            )
                        }
                        .pointerInput(video.id) {
                            // 只做一件事：实时维护「当前是否多指」。不消费事件，不参与判定。
                            awaitPointerEventScope {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val pressed = event.changes.count { it.pressed }
                                    multiTouchActive = pressed > 1
                                }
                            }
                        }
                        .pointerInput(video.id, gestureHoldActive) {
                            // 长按收尾：`detectTapGestures` 的 onLongPress 触发后不会再有回调，
                            // 必须另挂一个 pointerInput 等抬手/取消来发 hold-end（否则速度永久停在
                            // holdSpeed、音频永久静音——项目里踩过这个漏发 hold-end 的坑）。
                            if (!gestureHoldActive) return@pointerInput
                            awaitPointerEventScope {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    if (event.changes.all { !it.pressed }) {
                                        latestControls.onHoldEnd(video.id)
                                        holdActive = false
                                        gestureHoldActive = false
                                        break
                                    }
                                }
                            }
                        }
                        .then(
                            paneDragGestures(
                                video = video,
                                controls = controls,
                                gestures = gestures,
                                zoomed = VideoZoomPolicy.isZoomed(zoomScale, zoomOffset),
                                multiTouchActive = multiTouchActive,
                                flashLifetime = flashLifetime,
                                onFlashTick = { gestureFlashTick++ },
                                onFlashDuringGesture = { flashDuringGesture(it) },
                            ),
                        ),
                ) {
                    // 格内小录制层：**只录视频画面本身**（本格音量条的采样源）。
                    // 单独包一层 Box 而不是挂在整格上：音量条自己就在这一格内部，
                    // 挂整格＝把音量条也录进去 ⇒ 采样到自己上一帧（拖影）。
                    // 已知道的边界：冻结帧对比层（检查页，见下方 `inspectionPair` 分支）不在本子树内，
                    // 该状态下音量条退化成半透明表面色（不崩、不拖影）。
                    Box(
                        Modifier.fillMaxSize().paneGlassRecorder(
                            enabled = sourceVolOpen && paneSliderGlassMode.isGlass,
                            backdrop = paneGlassBackdrop,
                        ),
                    ) {
                        // 冻结帧对比层就绪后不再画活视频表面：两者画幅不同（例如 16:9 参考 vs 9:16 目标），
                        // 冻结帧没盖到的地方会露出活画面，看着像「目标路重复出现在另一格里」
                        // （2026-10-02 真机报障）。抽取中（pair 为空）仍显示活画面作为过渡。
                        if (!fullscreen && !(isInspectionTarget && inspectionPair != null)) {
                            VideoPreview(
                                video,
                                // 捏合缩放层的条件化：identity（未缩放）时不挂 graphicsLayer。
                                // 真机主线程采样实测：滑动时 60~70% 的时间花在
                                // GraphicsLayerOwnerLayer.mapBounds→updateMatrix（图层变换矩阵重算），
                                // 而它正比于「命中测试路径上带 graphicsLayer 的节点数」。
                                // 每路 tile 常驻一个 identity layer 只是白付这笔钱，无缩放时视觉完全一致。
                                Modifier.fillMaxSize().then(
                                    if (zoomScale != 1f || zoomOffset != Offset.Zero) {
                                        Modifier.graphicsLayer(
                                            scaleX = zoomScale,
                                            scaleY = zoomScale,
                                            translationX = zoomOffset.x,
                                            translationY = zoomOffset.y,
                                        )
                                    } else {
                                        Modifier
                                    },
                                ),
                                forceTextureView = forceTextureView,
                                resizeMode = resizeMode,
                                transientSurface = transientSurface,
                            )
                        }
                    } // 格内小录制层结束（音量条必须在这一层之外，见上面的说明）
                    if (!isInspectionTarget && showSurfaceControls) {
                        IconButton(
                            onClick = { onReplaceSource(video.id) },
                            modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).size(44.dp),
                        ) {
                            Box(
                                Modifier.size(40.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Default.FolderOpen, "更换该路视频", tint = Color.White, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                    // 非手机档的画面中央键已按「变体 4」移到控制条上（播放/后退/前进），此处不再渲染，避免两份入口。
                    // 内嵌单路音量横条（基准 source-volume-inline：控制条上方浅色横条）
                    if (sourceVolOpen) {
                        // 配套浮层与逐路共用（抽共用组件 → 配套机制一并迁移）
                        PaneVolumePopover(
                            video = video,
                            controls = controls,
                            glassMode = paneSliderGlassMode,
                            glassBackdrop = paneGlassBackdrop,
                        )
                    }
                    Box(
                        Modifier.align(Alignment.BottomCenter).pointerInput(video.id) {
                            detectTapGestures {
                                if (controls.sourceVolumeOpenFor != null) {
                                    controls.onSourceVolumeOpenChange(null)
                                } else {
                                    hideControlsImmediately = controlsVisible
                                    controlsVisible = !controlsVisible
                                }
                            }
                        }
                    ) {
                        Crossfade(
                            targetState = showSurfaceControls,
                            animationSpec = if (reducedMotion || hideControlsImmediately) snap() else tween(400),
                        ) { vis ->
                            if (vis) {
                                // 底部控制条：速度 | 进度条 | 时间 | 静音 | 更多
                                PaneControlBar(
                                    video = video,
                                    controls = controls,
                                    modifier = Modifier.fillMaxWidth(),
                                    // 逐路/同屏＝全功能档，保留 ⋮「更多」
                                    showMoreMenu = true,
                                    onStepTick = { stepTick++ },
                                    onPressActiveChange = { pressingActive = it },
                                    onFlash = { flashOnce(it) },
                                    speedMenuOpen = speedMenuOpen,
                                    onSpeedMenuOpenChange = { speedMenuOpen = it },
                                    moreMenuOpen = moreMenuOpen,
                                    onMoreMenuOpenChange = { moreMenuOpen = it },
                                    onTrackBounds = { trackBounds = it },
                                    onReloadSource = onReloadSource,
                                    onFullscreen = { fullscreen = true },
                                )
                                if (fullscreen) {
                                    Dialog(
                                        onDismissRequest = { fullscreen = false },
                                        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
                                    ) {
                                        Box(Modifier.fillMaxSize().background(Color.Black)) {
                                            VideoPreview(
                                                video,
                                                Modifier.fillMaxSize().then(
                                                    if (zoomScale != 1f || zoomOffset != Offset.Zero) {
                                                        Modifier.graphicsLayer(
                                                            scaleX = zoomScale,
                                                            scaleY = zoomScale,
                                                            translationX = zoomOffset.x,
                                                            translationY = zoomOffset.y,
                                                        )
                                                    } else {
                                                        Modifier
                                                    },
                                                ),
                                                forceTextureView = forceTextureView,
                                                resizeMode = resizeMode,
                                                transientSurface = true,
                                            )
                                            IconButton(
                                                onClick = { fullscreen = false },
                                                modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).background(Color.Black.copy(alpha = 0.5f)),
                                            ) {
                                                Icon(Icons.Default.FullscreenExit, "退出全屏", tint = Color.White)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    // 徽章与性能条同处顶部 Column：性能条天然贴徽章底流动（弃硬编码 top=30 对位，
                    // 徽章显隐/高度变化都能自动跟随；单开性能条时紧贴顶部）
                    val badgeShown = VideoOverlayPolicy.shouldShow(isEnabled = isVideoOverlayEnabled)
                    // 独立路单独一枚（标识关时跟控件显隐，与徽章同一条淡入淡出）：见 VideoOverlayPolicy
                    // 安全网：无论宿主是否透传，交互/显隐一律按「标识开或独立标记在」判定
                    val overlayActive = badgeShown ||
                        VideoOverlayPolicy.shouldShowDetachedBadge(
                            isEnabled = false,
                            detached = controls.isSourceDetached(video.id),
                            controlsVisible = showSurfaceControls,
                        )
                    // 「只显独立（不铺开参数）」= 上面那条判定成立但完整标识没开
                    val detachedOnlyShown = overlayActive && !badgeShown
                    val overlayAlpha by androidx.compose.animation.core.animateFloatAsState(
                        targetValue = if (overlayActive) 1f else 0f,
                        animationSpec = if (reducedMotion) androidx.compose.animation.core.snap()
                        else androidx.compose.animation.core.tween(180),
                        label = "detachedBadgeAlpha",
                    )
                    // 标识条与性能条**同处一个顶部 Column**：这样性能条自然贴着标识条底边流动
                    // （不需要硬编码 top 对位，标识条显隐/高度变化都能自动跟随）。
                    //
                    // 但 alpha **只加在标识条自己身上**，不能加在这个 Column 上：
                    // `overlayAlpha` 的判据是「视频标识开或该路是独立路」，加在 Column 上会把
                    // 性能条也一起隐掉（真机报障「视频标识关掉后性能标识打不开」）。
                    //
                    // 独立徽章的渲染条件（真机报障：只开性能条时独立徽章不见了）：
                    //  - `overlayActive` = 视频标识开 **或** 该路独立 → 覆盖「标识开」「标识关但独立且控件可见」
                    //  - 或 `performanceOverlayEnabled` → 覆盖「标识关、控件不可见、但性能条开着」
                    //    这一档：此时列里只有性能条，独立徽章必须挨着它一起出现，否则用户
                    //    开了性能条却看不到独立状态。
                    val isDetachedSource = latestControls.isSourceDetached(video.id)
                    // 顶部标识层的显隐/形态判定收进 VideoOverlayPolicy（可单测）：
                    // 三个开关独立，且「只开性能条」这一档也必须画出独立徽章。
                    val overlayVisibility = VideoOverlayPolicy.resolve(
                        videoOverlayEnabled = isVideoOverlayEnabled,
                        performanceOverlayEnabled = performanceOverlayEnabled,
                        detached = isDetachedSource,
                        controlsVisible = showSurfaceControls,
                    )
                    Column(Modifier.align(Alignment.TopStart)) {
                        // markOnly 档（只有性能条陪同）不渲染本行：「独立」并入性能条首枚，见下面 trailingDetached
                        if (overlayVisibility.badgeRowRendered) {
                            // 只在「完全靠 overlayActive 撑起」时套 alpha；只开性能条那一档要实心显示
                            Box(
                                Modifier.graphicsLayer {
                                    alpha = if (overlayActive) overlayAlpha else 1f
                                },
                            ) {
                                VideoMetadataOverlay(
                                    video,
                                    onRoleChange,
                                    // 淡出中不让点击穿透到角色弹窗
                                    interactive = latestControls.enabled && overlayAlpha > 0.5f,
                                    // 标识条开着时并入同一行；只显独立时该行只剩「● · 独立」
                                    // （「只有性能条」这一档也只显示独立标记，不铺开参数）
                                    detached = isDetachedSource,
                                    hideDetails = detachedOnlyShown || !badgeShown,
                                    markOnly = overlayVisibility.markOnly,
                                )
                            }
                        }
                        if (performanceOverlayEnabled) {
                            PerformanceStrip(
                                performance = performanceState,
                                telemetry = telemetry.copy(errorMessage = errorMessage ?: telemetry.errorMessage),
                                sync = syncTelemetry,
                                sourceFrameRate = video.metadata?.frameRate,
                                isReady = isReady,
                                // 本路是否真在播，不是全局意图位：异步档单路在播时全局位=false，
                                // 该路性能条会错显「暂停」（用户报「图标不联动」同类）
                                isPlaying = latestControls.isSourcePlaying(video.id),
                                // 标识条在时上提叠住其底边（重叠量见 PerformanceStripOverlapOffset）；
                                // 标识条不在时性能条自己就是顶部，不需上提
                                trailingDetached = overlayVisibility.markOnly,
                                modifier = Modifier.then(
                                    // 只补**垂直**上提（叠加量见 PerformanceStripOverlapOffset）。
                                    // 水平内缩由 PerformanceStrip 自己按 OverlayHorizontalInset 管理，
                                    // 这里再补一次会加两次（真机报障过「左侧没对齐」+ 位置随显隐跳）。
                                    // 判定键只看「上方那行徽章**实际有没有占位**」：
                                    // 不能用含 controlsVisible 的量（控件一显隐性能条就上下跳），
                                    // 也不能用 badgeShown（markOnly 档不渲染徽章行，上提会悬空）。
                                    if (overlayVisibility.badgeRowRendered) {
                                        Modifier.offset(y = PerformanceStripOverlapOffset)
                                    } else {
                                        Modifier
                                    },
                                ),
                            )
                        }
                    }
                    // 长按反馈：**视频区居中顶部**（参考图位置），不是按钮上方。
                    // 由 controls.holdActive 驱动（全局长按状态实时下发），只在本路是该长按的
                    // 目标时才显示——多路同框时长按只作用于一路，画在每一路上会同时出现多个。
                    androidx.compose.animation.AnimatedVisibility(
                        visible = controls.holdActive && controls.holdSourceId == video.id,
                        enter = if (reducedMotion) {
                            androidx.compose.animation.EnterTransition.None
                        } else {
                            fadeIn(tween(140)) + androidx.compose.animation.expandVertically()
                        },
                        exit = if (reducedMotion) {
                            androidx.compose.animation.ExitTransition.None
                        } else {
                            fadeOut(tween(140)) + androidx.compose.animation.shrinkVertically()
                        },
                        modifier = Modifier.align(Alignment.TopCenter).padding(top = 12.dp),
                    ) {
                        HoldSpeedBadge(speed = controls.holdSpeed)
                    }
                    // 手势瞬时提示（音量/亮度百分比、横滑进退秒数）：主流播放器的做法是
                    // 在屏幕中央浮一条小胶囊，滑到哪显示到哪，700ms 淡出。
                    flashLifetime.text?.let { text ->
                        PaneGestureHint(text, Modifier.align(Alignment.Center))
                    }
                    if (blockedMessage != null || errorMessage != null) {
                        Surface(
                            modifier = Modifier.fillMaxSize(),
                            color = MediaTokens.mediaFullScrim,
                        ) {
                            Column(
                                Modifier.fillMaxSize().padding(16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                Text(if (blockedMessage != null) "无法播放" else "加载失败", color = Color.White, style = MaterialTheme.typography.titleMedium)
                                Text(blockedMessage ?: errorMessage.orEmpty(), color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
                                TextButton(
                                    onClick = {
                                        if (blockedMessage == null) {
                                            onReloadSource(video.id)
                                        } else {
                                            // 设备不解码（如 Dolby Vision）：重载无效，真实动作是换源
                                            onReplaceSource(video.id)
                                        }
                                    },
                                    modifier = Modifier.padding(top = 12.dp),
                                ) {
                                    Text(if (blockedMessage == null) "重试" else "更换视频", color = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    } else if (BufferingIndicatorPolicy.shouldShow(latestControls.isSourcePlaying(video.id), isSeeking, video.player.playbackState)) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(32.dp).align(Alignment.Center),
                            color = MaterialTheme.colorScheme.primary,
                            strokeWidth = 3.dp,
                        )
                    }
                    if (zoomScale > 1f) {
                        Text(
                            "${"%.1f".format(zoomScale)}x",
                            modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp),
                            color = Color.White,
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                    // 检查页帧对比层：五种方式（含并排=参考帧/目标帧双帧并排）都渲染 pair。
                    // 「正在提取 / 提取失败」两态不在这里画：它是**画面区**的状态行，由检查页统一
                    // 渲染（`InspectionPage` 的 `InspectionFrameStatusLine`）——写在这里会与
                    // 「提取失败」永久停在「正在提取…」那一态同源（pair 恒为 null 时无法区分两态）。
                    if (isInspectionTarget && inspectionPair != null && inspectionMode != null) {
                        FrameInspectionImage(
                            reference = inspectionPair.reference,
                            target = inspectionPair.target,
                            // 内容画幅（留边已扣）：并排必须按它摆，否则 16:9 参考帧上下各一条黑边
                            referenceAspect = inspectionPair.referenceDisplayAspect(),
                            targetAspect = inspectionPair.targetDisplayAspect(),
                            mode = inspectionMode,
                            overlayOpacity = inspectionOverlayOpacity,
                            stacked = pairStacked,
                            // 缩放/平移图层必须挂**冻结帧对比层**：视频表面被这一层整块盖住，
                            // 挂在它上面时捏合缩的是看不见的那层（2026-10-01 报障根因）。
                            // identity 时不挂图层——与 VideoPreview 同一份性能契约。
                            modifier = Modifier.fillMaxSize().then(
                                if (zoomScale != 1f || zoomOffset != Offset.Zero) {
                                    Modifier.graphicsLayer(
                                        scaleX = zoomScale,
                                        scaleY = zoomScale,
                                        translationX = zoomOffset.x,
                                        translationY = zoomOffset.y,
                                    )
                                } else {
                                    Modifier
                                },
                            ),
                            blinkIntervalMs = inspectionBlinkIntervalMs,
                        )
                    }
                    // 单路 seek 预览：锚在帧 Box（TopStart + 相对 offset）。帧 Box 尺寸/位置拖动期间不变，
                    // 右侧时间文本宽度变化不再带动弹窗左右抖动；屏顶放不下时等比缩小；
                    // 帧未提取完成前不渲染占位框（用户拍板：不要先占位），缓存命中秒出、未命中提取完再出
                    PaneSeekPreviewPopup(
                        video, controls, trackBounds,
                        Offset(paneOrigin.x.toFloat(), paneOrigin.y.toFloat()),
                    )
                }
            }
        }
    }
}

@Composable
internal fun VideoPreview(
    video: CompareVideo,
    modifier: Modifier,
    forceTextureView: Boolean = false,
    resizeMode: Int,
    cropRegion: com.paneplay.analysis.NormalizedRoi? = null,
    /**
     * 瞬态表面（检查页/全屏 Dialog）：不登记进 WorkspaceSurfaceRegistry。
     * 检查页与工作区两套 PlayerView 同时绑同一批 player，检查页拆除时
     * onRelease 清 surface 曾把工作区画面清黑一帧（落地闪实测根因）——
     * 现拆绑后立刻把 player 归还给登记的工作区 PlayerView，工作区不丢帧。
     */
    transientSurface: Boolean = false,
) {
    val rm = resizeMode
    // 方向变化作强制重绑信号：反复切方向时 TextureView 的 SurfaceTexture 销毁重建，
    // 同一 player 实例再赋值会被 PlayerView.setPlayer 早退、不重绑 surface → 黑屏
    val orientationKey = LocalConfiguration.current.orientation
    var boundKey by remember { mutableStateOf(Int.MIN_VALUE) }
    var playerViewRef by remember { mutableStateOf<PlayerView?>(null) }
    var paneSize by remember { mutableStateOf(androidx.compose.ui.geometry.Size.Zero) }
    var lastCropSig by remember { mutableStateOf("") }
    // 反复切方向后部分路黑屏（进度推进但无帧）：TextureView 的 SurfaceTexture 销毁重建后，
    // 同实例 setPlayer 被 PlayerView 早退不重绑。方向变化后延迟强制走 surface API 重绑
    Box(
        modifier.background(Color.Black, RectangleShape).onSizeChanged { paneSize = androidx.compose.ui.geometry.Size(it.width.toFloat(), it.height.toFloat()) },
    ) {
        // 表面类型必须在 metadata 就绪后才定，且 metadata 到达时要能重选：
        // loadVideos 里 selectedUris 是同步填充的，元数据却在 IO 协程之后才写回 videoMetadata，
        // 所以首帧组合时 video.metadata 恒为 null；原条件 `metadata?.dynamicRange != SDR` 在 null 时
        // 算出 true → 给 SDR 视频建了 SurfaceView，而 AndroidView 的 factory 不会重跑 →
        // 整场会话都用错表面（真机日志 pv:…factory surfaceClass=SurfaceView × 4 路 SDR 即此）。
        // 未知时先按 TextureView 回退（同 forceTextureView 路径）；metadata 到达后仅非 SDR 会切换一次，
        // 此时播放器尚未 setMediaItem，无画面可闪。
        val useSurfaceView = video.metadata?.dynamicRange?.let { it != VideoDynamicRange.SDR } == true
        key(useSurfaceView) {
            AndroidView(
                factory = { context ->
                    val layout = when {
                        forceTextureView -> com.paneplay.R.layout.view_player_texture
                        useSurfaceView -> com.paneplay.R.layout.view_player_surface
                        else -> com.paneplay.R.layout.view_player_texture
                    }
                    android.view.LayoutInflater.from(context)
                        .inflate(layout, null, false)
                        .let { it as PlayerView }
                        .also { playerViewRef = it }
                        .apply {
                            player = video.player
                            // 裁剪模式走 FILL：视频铺满表面（无黑边），便于 TextureView 矩阵按区域缩放
                            setResizeMode(if (cropRegion != null) AspectRatioFrameLayout.RESIZE_MODE_FILL else rm)
                            // Media3 1.5.1 官方开关：Compose 中 SurfaceView 旋转/布局变化的
                            // surface 同步 bug（用户日志实锤：非 SDR 路走 SurfaceView，
                            // 转向后黑屏、playerState 正常）。用 API 34 SurfaceSyncGroup 协调切换
                            setEnableComposeSurfaceSyncWorkaround(true)
                            if (transientSurface) {
                                WorkspaceSurfaceRegistry.transientViews[video.id] = this
                            } else {
                                WorkspaceSurfaceRegistry.views[video.id] = this
                            }
                            RuntimeLog.log(
                                "pv:${video.id} factory playerState=${player?.playbackState} orient=$orientationKey " +
                                    "dyn=${video.metadata?.dynamicRange} surfaceClass=${videoSurfaceView?.javaClass?.simpleName}",
                            )
                        }
                },
                onRelease = { pv ->
                    // 销毁时先与 player 断绑：旧 view 的 SurfaceTexture 销毁回调若在新 view
                    // 绑定后才到达，会把 player 的 surface 清成 null（反复转向黑屏真因）。
                    // 断绑后回调进来时 PlayerView.player==null，不再触碰 player 的 surface
                    RuntimeLog.log(
                        "pv:${video.id} release playerState=${video.player?.playbackState} transient=$transientSurface",
                    )
                    pv.player = null
                    if (playerViewRef == pv) playerViewRef = null
                    if (WorkspaceSurfaceRegistry.views[video.id] === pv) {
                        WorkspaceSurfaceRegistry.views.remove(video.id)
                    } else if (transientSurface &&
                        WorkspaceSurfaceRegistry.transientViews.remove(video.id) === pv &&
                        !WorkspaceSurfaceRegistry.takeReclaimed(video.id)
                    ) {
                        // 瞬态表面（检查页）拆除：把 player 归还给工作区 PlayerView。
                        // 必须先置 null 再赋值——PlayerView.setPlayer 对同一实例直接早退
                        // （1.10.1 字节码：this.player == player → return），
                        // 早退就不走 setVideoSurfaceView/TextureView，player 的 surface 停在
                        // 上面断绑时被清成 null 的状态 → 落地后工作区黑一帧（=用户看到的闪，
                        // 与本文件 orientationKey 注释记录的同款「重绑早退」坑）
                        WorkspaceSurfaceRegistry.views[video.id]?.let { workspaceView ->
                            val target = workspaceView.player ?: video.player
                            workspaceView.player = null
                            workspaceView.player = target
                            RuntimeLog.log("pv:${video.id} handback rebound=$target")
                        }
                    }
                },
                update = { it.player = video.player; it.resizeMode = if (cropRegion != null) AspectRatioFrameLayout.RESIZE_MODE_FILL else resizeMode },
                modifier = Modifier.fillMaxSize()
                    // 布局期兑底：onGloballyPositioned 在每次布局后触发（尺寸保证有效），确保切片矩阵始终被应用
                    .onGloballyPositioned {
                        val cr = cropRegion ?: return@onGloballyPositioned
                        val tv = (playerViewRef?.videoSurfaceView as? android.view.TextureView) ?: return@onGloballyPositioned
                        applyCropMatrix(tv, cr)
                        val sig = "${video.id} w=${tv.width} h=${tv.height} l=${cr.left} t=${cr.top}"
                        if (sig != lastCropSig) {
                            lastCropSig = sig
                            RuntimeLog.log("crop:$sig")
                        }
                    },
            )
        }
        // 裁剪模式：用 TextureView.setTransform 硬件矩阵做对齐切片裁剪（替代父 clip／叠层）
        if (cropRegion != null) {
            val cr = cropRegion
            LaunchedEffect(paneSize, cr, boundKey, orientationKey, video.id) {
                // 等一帧确保布局未定、TextureView 尺寸有效后再设矩阵（反复切布局时旧时序会漏设驱动左上角）
                androidx.compose.runtime.withFrameNanos { }
                val tv = (playerViewRef?.videoSurfaceView as? android.view.TextureView) ?: return@LaunchedEffect
                applyCropMatrix(tv, cr)
            }
        }
    }
}

/** 把归一化区域映射到 TextureView：矩阵平移单位是像素（此前传归一化值≈-1px 等于没平移 → 四块全显左上区域） */
private fun applyCropMatrix(tv: android.view.TextureView, cr: com.paneplay.analysis.NormalizedRoi) {
    val w = tv.width
    val h = tv.height
    if (w <= 0 || h <= 0) return
    val m = android.graphics.Matrix()
    m.setValues(cropMatrixValues(cr, w, h))
    tv.setTransform(m)
}

/** 区域→视图映射矩阵：view = scale×buffer + translate；translate 单位像素 = -region起点×view尺寸/区域尺寸 */
internal fun cropMatrixValues(
    cr: com.paneplay.analysis.NormalizedRoi,
    viewW: Int,
    viewH: Int,
): FloatArray {
    val dw = cr.right - cr.left
    val dh = cr.bottom - cr.top
    if (dw <= 0f || dh <= 0f || viewW <= 0 || viewH <= 0) return FloatArray(9)
    return floatArrayOf(
        1f / dw, 0f, -cr.left * viewW / dw,
        0f, 1f / dh, -cr.top * viewH / dh,
        0f, 0f, 1f,
    )
}

/**
 * 「已恢复上次播放状态」撤销气泡（5 秒倒计时，独成一路、不挤 `statusMessage` 链）。
 *
 * 底部避让只能走 **Popup 自身的 offset**：写成内容 padding 会把底部胶囊那片也圈进窗口，
 * 提示在屏时工具条既不能滑也不能点（真机已复现）。
 *
 * 进出场与顶层 Snackbar 同源（从底升起 ↔ 反向落回，见 `ui/theme/Motion.kt`）：
 * `seconds` 归零即开始退场，宿主留到退场跑完才拆、退场帧沿用上一条非零读数；
 * **退场期不可点**——窗口已经关了，那一下再点「撤销」会平白 seek 回开头、
 * 点气泡本体也会白收一次。
 *
 * @param seconds 剩余秒数；`<= 0` 表示已收起（此时只画退场帧）
 * @param bottomOffset 底部避让（对比页传工具条胶囊脚位）
 * @param onUndo 点「撤销」：回到开头并暂停
 * @param onDismiss 点气泡本体：只收起提示，不撤销
 */
@Composable
internal fun ResumeUndoBubble(
    seconds: Int,
    bottomOffset: Dp,
    onUndo: () -> Unit,
    onDismiss: () -> Unit,
) {
    val state = rememberUndoTipVisible(seconds > 0)
    if (!state.needsUndoTipHost()) return
    val liftPx = with(LocalDensity.current) { bottomOffset.roundToPx() }
    val interactable = seconds > 0
    Popup(alignment = Alignment.BottomCenter, offset = IntOffset(0, -liftPx)) {
        AnimatedVisibility(
            visibleState = state,
            enter = undoTipEnter(),
            exit = undoTipExit(),
        ) {
            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.clickable(enabled = interactable) { onDismiss() },
            ) {
                Row(
                    Modifier.height(48.dp).padding(start = 16.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "已恢复上次播放状态",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    // 不再显示秒数读数、也不再用 M3 `TextButton`：TextButton 最小高 48dp 会把气泡顶到 56dp；
                    // 这里自绘可点文本（视觉只有文字，命中高度＝气泡的 48dp ≥44dp）。
                    Box(
                        Modifier.fillMaxHeight()
                            .clickable(enabled = interactable) { onUndo() }
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "撤销",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }
    }
}

/**
 * 手势瞬时提示胶囊（音量/亮度百分比、横滑进退秒数）：滑到哪显示到哪，松手后按
 * [GestureFlashLifetime] 延时淡出。逐路与「裁剪/整帧」共用这一份样式（用户第 1 步）。
 *
 * @param modifier 由调用方定位置：逐路在画面正中；裁剪/整帧放在播放键上方，避免遮挡播放键与进度条。
 */
@Composable
internal fun PaneGestureHint(text: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = androidx.compose.foundation.shape.RoundedCornerShape(50),
        color = Color.Black.copy(alpha = 0.62f),
    ) {
        Text(
            text,
            color = Color.White,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
        )
    }
}

/**
 * 提示回收驱动器（逐路与「裁剪/整帧」共用）：手势进行中不回收；抬手/一次性提示按 [lifetime]
 * 的截止时间延时，到点清空并回调 [onExpired]（调用方据此自增展示用 tick，触发重组隐藏提示）。
 *
 * 这是「手势提示」的配套机制，不是可选装饰：只把提示 UI 抽成共用组件、不把本驱动器一起搬，
 * 提示会永不消失（真机已踩）。[tickKey] 与展示提示的 tick 同源，变化即重进循环、重读截止时间。
 */
@Composable
internal fun GestureFlashRecycler(
    lifetime: GestureFlashLifetime,
    tickKey: Int,
    onExpired: () -> Unit,
) {
    val latestLifetime by rememberUpdatedState(lifetime)
    val latestExpired by rememberUpdatedState(onExpired)
    LaunchedEffect(tickKey) {
        while (true) {
            val delayMs = latestLifetime.remainingDelayMs() ?: break
            if (delayMs > 0L) delay(delayMs)
            if (latestLifetime.tick()) {
                latestExpired()
                break
            }
        }
    }
}

/**
 * [CompareScreen] 的参数契约：把 129 个平铺参数收成一个对象，调用点只传一个 [CompareScreenArgs]。
 * 逐项含义见 [CompareScreen] 原签名注释；本类只承载参数，不做逻辑。
 */
// 参数契约对象以 @Immutable 声明：内容只在构造时定型，供 Compose 编译器按其 equals 判跳过。
