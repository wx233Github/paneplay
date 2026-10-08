package com.guanlan.compare.feature.player

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPicture
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.guanlan.compare.analysis.SeekPreviewFrames
import com.guanlan.compare.feature.compare.GestureFlashLifetime
import com.guanlan.compare.feature.compare.GestureFlashRecycler
import com.guanlan.compare.feature.compare.LocalGestureFlashClock
import com.guanlan.compare.media.VideoMetadata
import com.guanlan.compare.media.videoTrackInfoFromMetadata
import com.guanlan.compare.media.videoTrackInfoFromPlayerTracks
import com.guanlan.compare.ui.videoinfo.PlayerVideoInfoSheetContent
import com.guanlan.compare.playback.GestureSettings
import com.guanlan.compare.playback.VideoDynamicRange
import kotlinx.coroutines.delay

/** 进度条的三个落地动作（与手势层同样打成一包，免得调用点分不清哪个是哪个）。 */
internal data class PlayerSeekTargets(
    /** 拖动中：只发预览，不动播放器（每帧一次真实 seek 会风暴） */
    val onPreview: (Long) -> Unit,
    /** 抬手/松手：真正 seek */
    val onCommit: (Long) -> Unit,
    /** 手势取消：只收预览 */
    val onCancel: () -> Unit,
)

/**
 * 画中画的落地动作。
 *
 * 为什么要带上画面矩形：`PictureInPictureParams.setSourceRectHint` 需要「画面在窗口里的位置」，
 * 系统据此把进 PiP 的转场从**视频画面**开始放大 —— 不给的话它只能从整屏缩，观感明显更差
 * （Lint 的 `PictureInPictureIssue` 正是在提醒 targetSdk ≥ 31 且声明 PiP 时这两件事都要做）。
 */
internal data class PlayerPipTargets(
    val onEnterPip: () -> Unit,
    /** 画面在**窗口坐标**里的矩形；由宿主随 `PictureInPictureParams` 一起交出去。 */
    val onVideoBoundsChange: (androidx.compose.ui.geometry.Rect) -> Unit,
)

/**
 * 单视频的「是否正在播放」判据（**纯函数**，门 `SingleVideoPlayStateTest` 直接判）。
 *
 * 与工作区同一口径（`docs/rules-playback.md`「播放与同步」那条）：
 * - 🚫 不读 `ExoPlayer.isPlaying`：它表示**正在出帧**，缓冲期为 false → 按钮会闪回「播放」；
 * - ⚠ 只读 `playWhenReady` 也不行：它是「播放意图」，`STATE_ENDED` 之后仍为 true →
 *   播完的片子会一直显示「暂停」，点一下什么都不会发生。
 */
internal fun isSingleVideoPlaying(playWhenReady: Boolean, playbackState: Int): Boolean =
    playWhenReady && playbackState != Player.STATE_ENDED

/**
 * 单视频全屏播放页。
 *
 * ## 分层（自下而上，指针事件同序）
 * ① 视频面（`graphicsLayer` 承载缩放/平移）→ ② 手势层（[PlayerGestureLayer]，透明、铺满）
 * → ③ 手势提示（读数胶囊 / 倍速徽章，不可交互）→ ④ 控件层（返回、播放暂停）。
 * 手势层夹在中间是有意的：控件是它的**兄弟且在上层**，按钮先命中，其余区域才落到手势层。
 *
 * ## 表面类型与工作区同源
 * SDR → `TextureView`，非 SDR（HDR/DV）→ `SurfaceView`；**未知时按 `TextureView` 回退**
 * （工作区在这条上踩过「metadata 为 null 时算出 true → 给 SDR 建了 SurfaceView」）。
 * 本页在**拿到 metadata 之后才建播放器与表面**（见 `MainActivity.openSingleVideo`），
 * 所以到这里 metadata 已是确定值；`key(useSurfaceView)` 仍保留，防将来改成增量更新。
 *
 * ## 不做的事
 * 不登记进 `WorkspaceSurfaceRegistry`：那一套是**工作区与检查页抢同一批 player** 时的表面归还
 * 协议；本页的播放器是私有的、退出即 `release()`，不存在第二个持有者。
 */
@Composable
internal fun PlayerScreen(
    title: String,
    metadata: VideoMetadata?,
    /**
     * 播放器。类型是 `Player` 而不是 `ExoPlayer`：后台播放（R19）之后界面拿到的是
     * `MediaController`（远端的遥控器），它同样实现 `Player` —— 本页用到的
     * `volume`/`setPlaybackSpeed`/`seekTo`/`play`/`pause`/`playbackState` 全在这个接口上。
     */
    player: Player?,
    gestures: GestureSettings,
    /** 当前屏幕亮度（0.01~1）：竖滑的起始基准，由宿主持有（它是窗口属性） */
    brightness: Float,
    onBrightnessChange: (Float) -> Unit,
    /** 长按倍速（设置项，默认 2x） */
    holdSpeed: Float,
    /** 进度条的预览/提交动作（复用工作区那条 seek 预览链路） */
    seekTargets: PlayerSeekTargets,
    /** 宿主送来的预览帧（null = 还没有或已收起） */
    preview: SeekPreviewFrames?,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    /** 是否处在系统托管的画中画窗口里（进 PiP 后收掉控件与手势） */
    inPictureInPicture: Boolean = false,
    /** 画中画的两个动作；null = 本设备不支持（不画按钮） */
    pipTargets: PlayerPipTargets? = null,
    /**
     * 滤镜参数（宿主持有并已挂到播放器上）。本页只负责**改**它 —— 挂效果链是宿主的事
     * （`ExoPlayer.setVideoEffects` 只能在持有播放器的那一层调）。
     *
     * 刻意不给默认值：漏传会静默变成「面板上改了但画面不动」。
     */
    filterSettings: VideoFilterSettings,
    onFilterSettingsChange: (VideoFilterSettings) -> Unit,
) {
    // 进入即**全隐藏**（顶栏的返回/片名/PiP 与底栏的进度条一起收掉）：默认就是不挡画面的沉浸画面，
    // 点一下才叫出来。与参考实现 marlboro-advance/mpvEx 同形 —— 它的
    // `PlayerViewModel._controlsShown = MutableStateFlow(false)`，单击在
    // `GestureHandler.kt` 里 `if (controlsShown) hideControls() else showControls()`（同样是切换）。
    var controlsVisible by remember { mutableStateOf(false) }
    var filterSheetOpen by remember { mutableStateOf(false) }
    // 「更多」面板与它里面的「视频信息」：两级弹层，各自独立开关（关掉菜单再开面板，
    // 免得两层 ModalBottomSheet 叠在一起）
    var moreSheetOpen by remember { mutableStateOf(false) }
    var videoInfoOpen by remember { mutableStateOf(false) }
    var playing by remember(player) { mutableStateOf(false) }
    // 单视频音量：私有播放器自带音量，不必走协调器那套 `applyAudioSelection`
    var volumePercent by remember { mutableStateOf(100) }
    // 缩放态：**唯一一份**，与手势层共用（见 `PlayerZoomState` KDoc：两个 Float 形参会带来
    // 一拍的快照窗口，放大后的单指位移就会被判成亮度/音量）。限位也由手势层用自己的 size 夹，
    // 这里不再需要一份跨层复制的 `paneSize`。
    val zoom = remember { PlayerZoomState() }
    var holdActive by remember { mutableStateOf(false) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    // 进度条拖动：锚点/预览开关/当前位置都收在状态机里（点一下不得冒预览图，见 PlayerSeekDragSession）
    val seekSession = remember { PlayerSeekDragSession() }
    var dragPositionMs by remember { mutableStateOf<Long?>(null) }
    var previewShown by remember { mutableStateOf(false) }
    // 预览弹窗要两个几何：滑轨在窗口里的位置、以及父容器原点（Popup 的 offset 相对父布局）
    var sliderBounds by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    var rootOrigin by remember { mutableStateOf(Offset.Zero) }

    // 播放态必须经 Player.Listener 镜像成可观察量：裸 ExoPlayer 状态不驱动 Compose 重组
    DisposableEffect(player) {
        val target = player
        if (target == null) {
            playing = false
            onDispose { }
        } else {
            val listener = object : Player.Listener {
                override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                    playing = isSingleVideoPlaying(playWhenReady, target.playbackState)
                }

                override fun onPlaybackStateChanged(playbackState: Int) {
                    playing = isSingleVideoPlaying(target.playWhenReady, playbackState)
                }
            }
            target.addListener(listener)
            playing = isSingleVideoPlaying(target.playWhenReady, target.playbackState)
            onDispose { target.removeListener(listener) }
        }
    }

    // 位置/时长：双击与横滑的进退目标要用它。500ms 一次（与工作区遥测同频）。
    // 🚫 不每帧读：高频 state 每帧写会连带失效整棵读它的重组作用域。
    LaunchedEffect(player) {
        val target = player ?: return@LaunchedEffect
        while (true) {
            positionMs = runCatching { target.currentPosition }.getOrDefault(0L)
            durationMs = runCatching { target.duration }.getOrDefault(0L).coerceAtLeast(0L)
            delay(500L)
        }
    }

    // 音量的**唯一出口**：长按静音也在这里表达（`if (holdActive) 0f`）。
    // 两处各写一次 `player.volume` 会互相覆盖（长按结束后恢复成错的音量）。
    LaunchedEffect(player, volumePercent, holdActive) {
        player?.volume = if (holdActive) 0f else volumePercent / 100f
    }

    // 长按倍速的开始与结束都收在这一处：开始提速、抬手/取消回落 1x。
    // 🚫 不写全局 `isMuted`（用户可见、随会话存档持久化）；本页用私有播放器的音量表达静音。
    LaunchedEffect(player, holdActive) {
        player?.setPlaybackSpeed(if (holdActive) holdSpeed else 1f)
    }

    // 播放中控件自动收起（3 秒）：不收起就不是播放器了，顶栏与进度条会一直压在画面上
    //（真机报障「播放时控件不会自动隐藏」）。暂停时不收 —— 那会儿用户正要操作。
    LaunchedEffect(controlsVisible, playing, holdActive) {
        if (controlsVisible && playing && !holdActive) {
            delay(3000L)
            controlsVisible = false
        }
    }

    // 拖到一半离场（返回/换片）：把预览收掉。不收的话弹窗与「正在预览」的状态会留给下一页
    // （`appDestination` 变了而这条链路停在拖动中）。
    DisposableEffect(Unit) {
        onDispose {
            if (seekSession.active) seekTargets.onCancel()
        }
    }

    // 手势提示：与工作区**共用同一份生命周期实现**（手势中常显、抬手延时收；tick 驱动重组与计时）
    val flashClock = LocalGestureFlashClock.current
    val flashLifetime = remember { GestureFlashLifetime(clock = flashClock) }
    var flashTick by remember { mutableIntStateOf(0) }
    val flashDuringGesture: (String) -> Unit = { text ->
        flashLifetime.showDuringGesture(text)
        flashTick++
    }
    val flashOnce: (String) -> Unit = { text ->
        flashLifetime.showOnce(text)
        flashTick++
    }
    GestureFlashRecycler(flashLifetime, flashTick) { flashTick++ }

    val targets = PlayerGestureTargets(
        onBrightnessChange = onBrightnessChange,
        onVolumeChange = { volumePercent = it },
        onSeekTo = { target ->
            player?.let {
                it.seekTo(target)
                positionMs = target
            }
        },
        onTogglePlay = {
            player?.let { target ->
                if (isSingleVideoPlaying(target.playWhenReady, target.playbackState)) {
                    target.pause()
                } else {
                    // 播完态点「播放」= 从头重播（否则 paused 停在片尾，点了没反应）
                    if (target.playbackState == Player.STATE_ENDED) target.seekTo(0L)
                    target.play()
                }
            }
        },
        onHoldStart = { holdActive = true },
        // ⚠ 长按结束必须**同样结束提示的生命周期**：`onFlashDuringGesture` 起的是「不设截止时间」的
        // 常显态，只有 `endGesture()` 才会开始收尾计时。漏了它 = 倍速徽章永久挂在画面上
        //（真机报障第 10/12 条「倍数胶囊不会收起」）。
        onHoldEnd = {
            holdActive = false
            flashLifetime.endGesture()
            flashTick++
        },
        onFlashDuringGesture = flashDuringGesture,
        onFlashOnce = flashOnce,
        onGestureEnd = {
            flashLifetime.endGesture()
            flashTick++
        },
        onTap = { controlsVisible = !controlsVisible },
    )

    Box(
        modifier
            .fillMaxSize()
            .onGloballyPositioned { rootOrigin = it.boundsInWindow().topLeft }
            .background(Color.Black, RectangleShape),
    ) {
        val activePlayer = player
        if (activePlayer == null) {
            // 空窗（读元数据 + 连后台服务，几百毫秒）**刻意什么都不画**：纯黑即与两家参考一致 ——
            // mpvEx 的控件层全由 `controlsShown &&` 门控；only_player 的进度圈只在
            // `hasRenderedFirstFrame` 之后出现，首帧之前同样不画。
            // 用户口径 2026-10-07：准备期不留进度指示。门见
            // `PlayerWiringTest.thePreparingWindowDrawsNothing`。**不要在这里补回进度圈**。
        } else {
            val useSurfaceView = metadata?.dynamicRange?.let { it != VideoDynamicRange.SDR } == true
            key(useSurfaceView) {
                AndroidView(
                    factory = { context ->
                        val layout = if (useSurfaceView) {
                            com.guanlan.compare.R.layout.view_player_surface
                        } else {
                            com.guanlan.compare.R.layout.view_player_texture
                        }
                        android.view.LayoutInflater.from(context)
                            .inflate(layout, null, false)
                            .let { it as PlayerView }
                            .apply {
                                setPlayer(activePlayer)
                                // 「适配」：整帧可见（可含黑边）。这一页的用途就是看清这一支，不做裁剪
                                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                                useController = false
                                setEnableComposeSurfaceSyncWorkaround(true)
                            }
                    },
                    onRelease = { view ->
                        // 先与 player 断绑：旧表面的销毁回调若落在新表面绑定之后，会把 surface 清成 null
                        view.player = null
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        // 上报画面矩形：宿主用它算 setSourceRectHint（进 PiP 的转场从画面处开始）
                        .onGloballyPositioned { pipTargets?.onVideoBoundsChange(it.boundsInWindow()) }
                        .graphicsLayer {
                            // 缩放/平移只作用于画面：控件层与手势层是它的兄弟，不跟着变形
                            scaleX = zoom.scale
                            scaleY = zoom.scale
                            translationX = zoom.offset.x
                            translationY = zoom.offset.y
                        },
                )
            }
        }

        // PiP 里不接手势：窗口只有巴掌大，且窗口级拖动/缩放会与内容手势抢同一批位移
        if (PlayerPipPolicy.acceptsGestures(inPictureInPicture)) {
        PlayerGestureLayer(
            gestures = gestures,
            brightness = brightness,
            volumePercent = volumePercent,
            positionMs = positionMs,
            durationMs = durationMs,
            zoom = zoom,
            isPlaying = playing,
            holdSpeed = holdSpeed,
            targets = targets,
            modifier = Modifier.fillMaxSize(),
        )
        }

        // 手势读数 / 倍速徽章：不可交互（不挡手势），画在控件层之下
        flashLifetime.text?.let { text ->
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                Text(
                    text,
                    color = Color.White,
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier
                        .padding(top = 72.dp)
                        .clip(MaterialTheme.shapes.small)
                        .background(Color.Black.copy(alpha = 0.55f))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }

        if (controlsVisible && PlayerPipPolicy.showsControls(inPictureInPicture)) {
            Column(Modifier.fillMaxSize()) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.35f))
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回", tint = Color.White)
                    }
                    Text(
                        title,
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(start = 4.dp),
                    )
                    IconButton(onClick = { filterSheetOpen = true }) {
                        Icon(
                            Icons.Default.Tune,
                            "滤镜",
                            tint = Color.White,
                        )
                    }
                    // 只在支持 PiP 的设备上画（不支持时传 null）：点了没反应比没有按钮更差
                    pipTargets?.let { pip ->
                        IconButton(onClick = pip.onEnterPip) {
                            Icon(
                                Icons.Default.PictureInPicture,
                                "画中画",
                                tint = Color.White,
                            )
                        }
                    }
                    // 「更多」放最右端：与参考实现 only_player 的菜单键同位置
                    // （`ControlsTopModernView` 的 `btn_menu`，contentDescription = 菜单）
                    IconButton(onClick = { moreSheetOpen = true }) {
                        Icon(
                            Icons.Default.MoreVert,
                            "更多",
                            tint = Color.White,
                        )
                    }
                }
                Box(Modifier.weight(1f))
                // 进度条：拖动只发预览、抬手才提交（工作区同一条口径）。
                // 时间读数用 DisplayFormat（与视频库列表同一份时长格式化，不另写一份）。
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.35f))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        PlayerSeekPolicy.timeText(dragPositionMs ?: positionMs, durationMs),
                        color = Color.White,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                    )
                    Slider(
                        value = PlayerSeekPolicy.fractionFor(dragPositionMs ?: positionMs, durationMs),
                        onValueChange = { fraction ->
                            val target = PlayerSeekPolicy.positionForFraction(fraction, durationMs)
                            previewShown = seekSession.onValueChanged(target)
                            dragPositionMs = target
                            if (previewShown) seekTargets.onPreview(target)
                        },
                        onValueChangeFinished = {
                            seekSession.finish()?.let(seekTargets.onCommit)
                            dragPositionMs = null
                            previewShown = false
                        },
                        enabled = durationMs > 0L,
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = MaterialTheme.colorScheme.primary,
                            inactiveTrackColor = Color.White.copy(alpha = 0.3f),
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 8.dp)
                            // 预览弹窗要按拇指位置定位，故必须知道滑轨在窗口里的位置
                            .onGloballyPositioned { coords ->
                                val next = coords.boundsInWindow()
                                if (next != sliderBounds) sliderBounds = next
                            },
                    )
                    FilledTonalButton(
                        onClick = { targets.onTogglePlay() },
                        enabled = activePlayer != null,
                    ) {
                        val ended = activePlayer?.playbackState == Player.STATE_ENDED
                        Icon(
                            imageVector = when {
                                ended -> Icons.Default.Replay
                                playing -> Icons.Default.Pause
                                else -> Icons.Default.PlayArrow
                            },
                            contentDescription = if (playing) "暂停" else "播放",
                        )
                    }
                }
            }
        }

        // seek 预览：窗口级 Popup（不被视频面裁剪）。offset **相对父布局**，
        // 而滑轨位置是窗口坐标 —— 必须减父容器原点，否则分屏/带 inset 时整体偏移。
        val previewFrame = preview?.frames?.firstOrNull()
        val previewPosition = dragPositionMs
        val track = sliderBounds
        if (previewShown && previewFrame != null && previewPosition != null && track != null) {
            val density = LocalDensity.current
            val cfg = LocalConfiguration.current
            val popupWidth = 200.dp
            val offset = PlayerSeekPolicy.previewPopupOffset(
                thumbXInWindow = track.left + track.width *
                    PlayerSeekPolicy.fractionFor(previewPosition, durationMs),
                trackTopInWindow = track.top,
                trackBottomInWindow = track.bottom,
                parentOriginX = rootOrigin.x,
                parentOriginY = rootOrigin.y,
                popupWidthPx = with(density) { popupWidth.toPx() },
                popupHeightPx = with(density) { (popupWidth * 9 / 16).toPx() },
                gapPx = with(density) { 8.dp.toPx() },
                windowWidthPx = with(density) { cfg.screenWidthDp.dp.toPx() },
            )
            androidx.compose.ui.window.Popup(
                alignment = Alignment.TopStart,
                offset = IntOffset(offset.x.toInt(), offset.y.toInt()),
                properties = androidx.compose.ui.window.PopupProperties(focusable = false),
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.92f),
                ) {
                    Column(Modifier.width(popupWidth)) {
                        Image(
                            bitmap = previewFrame.bitmap.asImageBitmap(),
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f),
                        )
                        Text(
                            PlayerSeekPolicy.timeText(previewPosition, durationMs),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }
            }
        }
    }

    if (filterSheetOpen) {
        FilterSheet(
            settings = filterSettings,
            onSettingsChange = onFilterSettingsChange,
            onDismiss = { filterSheetOpen = false },
            // 非 SDR 不挂效果链（会把 DV/HDR 接进 GL 合成，丢元数据 → 颜色不对甚至播不了）。
            // 这里只负责**置灰与说明**；真正「挂不挂」的判定在 filterEffectsAllowed（宿主与服务共用），
            // 元数据读不到（null）时与那边口径一致：当 SDR 放行，由服务侧的轨道色彩信息兜底。
            enabled = metadata?.dynamicRange.allowsFilterEffects(),
        )
    }

    if (moreSheetOpen) {
        PlayerMoreSheet(
            onDismiss = { moreSheetOpen = false },
            onOpenVideoInfo = {
                moreSheetOpen = false
                videoInfoOpen = true
            },
        )
    }

    if (videoInfoOpen) {
        PlayerVideoInfoSheetContent(
            videoTitle = title,
            metadata = metadata,
            // 优先**正在播的那条流**（自适应换档后它才是对的）；播放器还没给出轨道时退回
            // 开播前读到的元数据 —— 手上明明有数据却画「读不到轨道信息」是骗用户
            info = videoTrackInfoFromPlayerTracks(player?.currentTracks)
                ?: videoTrackInfoFromMetadata(metadata),
            onDismiss = { videoInfoOpen = false },
        )
    }
}
