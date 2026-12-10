package com.paneplay.feature.player

import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.systemBarsIgnoringVisibility
import androidx.compose.foundation.layout.systemGestures
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PictureInPictureAlt
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.PlaylistPlay
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material.icons.outlined.ScreenRotation
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.SkipPrevious
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.Player
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.paneplay.analysis.SeekPreviewFrames
import com.paneplay.diagnostics.RuntimeLog
import com.paneplay.feature.compare.GestureFlashLifetime
import com.paneplay.feature.compare.GestureFlashRecycler
import com.paneplay.feature.compare.LocalGestureFlashClock
import com.paneplay.media.VideoMetadata
import com.paneplay.media.videoTrackInfoFromMetadata
import com.paneplay.media.videoTrackInfoFromPlayerTracks
import com.paneplay.playback.GestureSettings
import com.paneplay.playback.VideoDynamicRange
import com.paneplay.ui.format.DisplayFormat
import com.paneplay.ui.videoinfo.PlayerVideoInfoSheetContent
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
 * 上一支 / 下一支（照参考实现的 `AppIcons.SkipPrevious` / `SkipNext`）。
 *
 * 队列由宿主持有 —— 播放页只报「上下还有没有」与「点了要哪一支」，自己不认识队列，
 * 否则「退出播放页后本轮播放序列失效」这类生命周期得在界面层再存一遍。
 *
 * 两枚按钮**常驻、不可用时只置灰**（参考实现 `PlayerCornerControls` 的 `White@0.4`）：
 * 按有无隐藏它们的话，底栏宽度会在切歌时跳一格。
 */
internal data class PlayerSkipTargets(
    val hasPrevious: Boolean,
    val hasNext: Boolean,
    val onPrevious: () -> Unit,
    val onNext: () -> Unit,
)

/**
 * 单视频的「是否正在播放」判据（**纯函数**，门 `SingleVideoPlayStateTest` 直接判）。
 *
 * 与工作区同一口径（`docs/rules-playback.md`「播放与同步」那条）：
 * - 不读 `ExoPlayer.isPlaying`：它表示**正在出帧**，缓冲期为 false → 按钮会闪回「播放」；
 * - 只读 `playWhenReady` 也不行：它是「播放意图」，`STATE_ENDED` 之后仍为 true →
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
    /**
     * 上一支 / 下一支的动作与可用性（队列在宿主）。
     *
     * 刻意不给默认值：漏传会静默变成「两枚灰键」，而那正是本轮要消灭的形态。
     */
    skipTargets: PlayerSkipTargets,
    /**
     * 播放列表（右下角「播放列表」那一页的内容与换片出口）。
     *
     * 队列在宿主冻结，本页只读。刻意不给默认值：漏传会静默变成「空列表」。
     */
    playlist: PlayerPlaylist,
    /** 旋转：把屏幕方向按当前方向取反（与参考实现的 `RotationState.rotate()` 同义） */
    onRotate: () -> Unit,
    onBack: () -> Unit,
    /**
     * 续播提示（宿主定，「从 0:31 继续」）。显示一次后回调 [onResumeNoticeShown] 清空 ——
     * 提示归界面，判定归宿主（它才知道这一支从哪一毫秒开始）。
     */
    resumeNotice: String?,
    onResumeNoticeShown: () -> Unit,
    modifier: Modifier = Modifier,
    /** 进出场过渡时对整页做圆角裁剪（仅 SDR/TextureView 路径生效；SurfaceView 挖孔层裁不到）。 */
    roundedCornersEnabled: Boolean = false,
    /** 是否处在系统托管的画中画窗口里（进 PiP 后收掉控件与手势） */
    inPictureInPicture: Boolean = false,
    /** 画中画的两个动作；null = 本设备不支持（不画按钮） */
    pipTargets: PlayerPipTargets? = null,
    /** 控件显隐变化回调：宿主据此同步系统状态栏（控件显示=状态栏显示，隐藏=沉浸）。 */
    onControlsVisibleChange: (Boolean) -> Unit = {},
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
    // 进入时是否已「显示控件」：
    // - 自动播放开 → 沉浸隐藏（播放开始后由 LaunchedEffect(playing) 显示、3 秒后收起）；
    // - 自动播放关 → 进入即暂停，用户需要看到控件去点播放，故初始就显示。
    var controlsVisible by remember {
        mutableStateOf(!com.paneplay.settings.AutoPlayPreference.onOpen)
    }
    var filterSheetOpen by remember { mutableStateOf(false) }
    // 浮动卡片当前停在哪一页（null = 关闭）与它里面的「视频信息」：两级，各自独立开关
    // （关掉卡片再开面板，免得两级叠在一起）
    var panelRoute by remember { mutableStateOf<PlayerPanelRoute?>(null) }
    var videoInfoOpen by remember { mutableStateOf(false) }
    // 倍速：右下角角落控件的「播放速度」页改它；转屏/进 PiP 回来不该被重置
    var playbackSpeed by rememberSaveable { mutableFloatStateOf(1f) }
    var playing by remember(player) { mutableStateOf(false) }
    // 双击中央播放/暂停的提示（用户 2026-11-07 定：中央胶囊、停留 600ms、只由双击触发）。
    // 用自增序号而不是布尔：连按两次「暂停→播放」时值不同、动画能重新跑；序号变了才重启计时。
    var playCapsuleSeq by remember { mutableIntStateOf(0) }
    var playCapsulePaused by remember { mutableStateOf(false) }
    // 单视频音量：私有播放器自带音量，不必走协调器那套 `applyAudioSelection`
    var volumePercent by remember { mutableStateOf(100) }
    // 缩放态：**唯一一份**，与手势层共用（见 `PlayerZoomState` KDoc：两个 Float 形参会带来
    // 一拍的快照窗口，放大后的单指位移就会被判成亮度/音量）。限位也由手势层用自己的 size 夹，
    // 这里不再需要一份跨层复制的 `paneSize`。
    val zoom = remember { PlayerZoomState() }
    var holdActive by remember { mutableStateOf(false) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    // 上一次换片的时刻：判定「刚换片」与「远期抖动」靠它
    var itemChangeAtMs by remember { mutableLongStateOf(0L) }
    // 换片时要落地的目标位置。**不再从宿主状态读**：宿主写 state 到重组合落地有 1~4ms 的窗口，
    // 而换片回调就落在那个窗口里（2026-11-10 日志 `prog:pending src=seekTo ms=16374` 之后 4ms
    // 就打出 `prog:pos src=transition reported=0 pending=0`）—— 读到的是上一版：要么 0，
    // 要么上一支的目标。目标改由**队列条目自己的记录**算（`resumeTargetFor`），不依赖时序。
    var pendingTargetMs by remember { mutableLongStateOf(0L) }
    val latestPlaylist by rememberUpdatedState(playlist)

    /** 换片目标：用那一条自己的进度算，与宿主 `resumePositionFor` 同一判据（[resumePositionMs]）。 */
    fun resumeTargetFor(mediaId: String): Long {
        if (mediaId.isEmpty()) return 0L
        val item = latestPlaylist.items.firstOrNull { it.uri.toString() == mediaId } ?: return 0L
        return resumePositionMs(item.progressMs.coerceAtLeast(0L), item.durationMs)
    }

    /**
     * `positionMs` 的**唯一写入口**。
     *
     * 三个来源（轮询、换片、位置不连续）都能报假 0，分散着写就会各漏一处；
     * 判据收在 [positionAfterReport] 里，门 `PlaybackProgressTest` 直接判它。
     */
    fun applyReportedPosition(reportedMs: Long, source: String) {
        val before = positionMs
        val since = SystemClock.elapsedRealtime() - itemChangeAtMs
        val applied = positionAfterReport(
            reportedMs = reportedMs,
            shownMs = before,
            pendingTargetMs = pendingTargetMs,
            sinceItemChangeMs = since,
        )
        positionMs = applied
        if (reportedMs > 0L) pendingTargetMs = 0L
        // 取证（用户 2026-11-09「还是闪」）：判据已经过两轮修改仍复现，不再靠读代码猜。
        // 只在「显示值真的变了」或「报来的就是 0」时记，否则 500ms 轮询会把日志灌满。
        if (applied != before || reportedMs == 0L) {
            RuntimeLog.log(
                "prog:pos src=$source reported=$reportedMs pending=$pendingTargetMs " +
                    "since=$since before=$before applied=$applied",
            )
        }
    }
    // 进度条拖动：锚点/预览开关/当前位置都收在状态机里（点一下不得冒预览图，见 PlayerSeekDragSession）
    val seekSession = remember { PlayerSeekDragSession() }
    var dragPositionMs by remember { mutableStateOf<Long?>(null) }
    var previewShown by remember { mutableStateOf(false) }
    // 时间第一行显示的到底是「当前位置」还是「剩余」：点一下切换（参考实现同一点法）。
    // 用 rememberSaveable —— 转屏/进 PiP 回来不该把用户选的口径重置掉。
    var showRemaining by rememberSaveable { mutableStateOf(false) }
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

                override fun onMediaItemTransition(mediaItem: androidx.media3.common.MediaItem?, reason: Int) {
                    // 换片瞬间**直接顶上续播目标**，不清零：清零会让新行先闪一帧 `0:00`
                    // （用户 2026-11-09「来回切时间的数字会闪一下」）；目标是宿主算好要 seek 的位置，
                    // 定位落地后 `onPositionDiscontinuity` 会用播放器的真值覆盖它。
                    itemChangeAtMs = SystemClock.elapsedRealtime()
                    pendingTargetMs = resumeTargetFor(mediaItem?.mediaId.orEmpty())
                    positionMs = pendingTargetMs
                    RuntimeLog.log(
                        "prog:pos src=transition reported=$pendingTargetMs pending=$pendingTargetMs " +
                            "before=- applied=$positionMs",
                    )
                    // 总长不清零：清零会让底栏与那一行在"已知 0:23"和"未知"之间闪一下
                    // （新一支的总长最多晚一拍到，保留旧值不影响任何判据）
                }

                override fun onPositionDiscontinuity(
                    oldPosition: Player.PositionInfo,
                    newPosition: Player.PositionInfo,
                    reason: Int,
                ) {
                    // 位置不连续（换片、seek、续播定位）**当场**校正读数：轮询 500ms 一拍，
                    // 光靠它会把「0:00」挂在那一行上直到下一拍才跳到真实位置
                    // （用户 2026-11-09「切换时先显示 00:xx 再跳到 xx:xx」）。
                    // 这里不读 `newPosition` 之外的东西：总长仍归轮询管（`PositionInfo` 没有时长）。
                    // 落地前播放器会先报一次 0，那种抖动不许画上去（见 `positionAfterReport`）。
                    applyReportedPosition(newPosition.positionMs.coerceAtLeast(0L), source = "discontinuity")
                }
            }
            target.addListener(listener)
            playing = isSingleVideoPlaying(target.playWhenReady, target.playbackState)
            onDispose { target.removeListener(listener) }
        }
    }

    // 位置/时长：双击与横滑的进退目标要用它。500ms 一次（与工作区遥测同频）。
    // 不每帧读：高频 state 每帧写会连带失效整棵读它的重组作用域。
    LaunchedEffect(player) {
        val target = player ?: return@LaunchedEffect
        while (true) {
            // 轮询同样走单一写入口：换片后这一拍读到的很可能是落地前的 0
            // （`seekTo` 要过 Binder 才生效），照写就是那一下闪烁。
            applyReportedPosition(runCatching { target.currentPosition }.getOrDefault(0L), source = "poll")
            val reportedDuration = runCatching { target.duration }.getOrDefault(0L).coerceAtLeast(0L)
            // 读不到时长时**不要把已知的总长抹成 0**：底栏会从「0:12 / 0:23」退化成「0:12」再跳回来
            if (reportedDuration > 0L) durationMs = reportedDuration
            delay(500L)
        }
    }

    // 音量的**唯一出口**：长按静音也在这里表达（`if (holdActive) 0f`）。
    // 两处各写一次 `player.volume` 会互相覆盖（长按结束后恢复成错的音量）。
    LaunchedEffect(player, volumePercent, holdActive) {
        player?.volume = if (holdActive) 0f else volumePercent / 100f
    }

    // 长按倍速的开始与结束都收在这一处：开始提速、抬手/取消回落用户选的倍速（默认 1x）。
    // 不写全局 `isMuted`（用户可见、随会话存档持久化）；本页用私有播放器的音量表达静音。
    // 倍速面板改的是 `playbackSpeed`，与长按共用这一个出口 —— 两处各写一次会互相覆盖。
    LaunchedEffect(player, holdActive, playbackSpeed, holdSpeed) {
        player?.setPlaybackSpeed(if (holdActive) holdSpeed else playbackSpeed)
    }

    // 播放中控件自动收起（3 秒）：不收起就不是播放器了，顶栏与进度条会一直压在画面上
    // （真机报障「播放时控件不会自动隐藏」）。暂停时不收 —— 那会儿用户正要操作。
    // 进度条拖动中（dragPositionMs 非空）必须**暂停**自动收起：否则手指还按在进度条上，
    // 3 秒计时一到整层控件被抽走（用户报「拖动进度条会被自动收起」）。抬手后本效应重跑、重新起算 3 秒。
    LaunchedEffect(controlsVisible, playing, holdActive, dragPositionMs) {
        if (controlsVisible && playing && !holdActive && dragPositionMs == null) {
            delay(3000L)
            controlsVisible = false
        }
    }

    // 开始播放时自动显示控件（与对比播放界面一致），随后由上一条 3 秒计时自动收起。
    // 初始（尚未播放）仍保持沉浸隐藏，满足「进入即沉浸、点一下才叫出」的既有语义。
    LaunchedEffect(playing) {
        if (playing) controlsVisible = true
    }

    // 控件显隐联动系统状态栏：控件显示时露出状态栏，隐藏时进入沉浸。
    LaunchedEffect(controlsVisible) { onControlsVisibleChange(controlsVisible) }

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

    // 续播提示：宿主定好文案（「从 0:31 继续」），这里显示一次就回调清空 —— 否则
    // 转屏/进 PiP 回来会再弹一遍（那个状态还挂在那里）。放在 `flashOnce` 之后才拿得到它。
    LaunchedEffect(resumeNotice) {
        if (resumeNotice != null) {
            flashOnce(resumeNotice)
            onResumeNoticeShown()
        }
    }

    // 播放/暂停的唯一动作：底栏播放键与双击中央共用（两处各写一遍必然漂移）。
    // 胶囊提示**不**放在这里面：底栏按播放键不该弹中央提示（用户 2026-11-07 的口径）。
    val togglePlay: () -> Unit = {
        player?.let { target ->
            if (isSingleVideoPlaying(target.playWhenReady, target.playbackState)) {
                target.pause()
            } else {
                // 播完态点「播放」= 从头重播（否则 paused 停在片尾，点了没反应）
                if (target.playbackState == Player.STATE_ENDED) target.seekTo(0L)
                target.play()
            }
        }
    }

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
            // 文案取**动作前**的播放态：正在播 → 这一下把它暂停 →「已暂停」
            val wasPlaying = player?.let { isSingleVideoPlaying(it.playWhenReady, it.playbackState) } == true
            togglePlay()
            playCapsulePaused = wasPlaying
            playCapsuleSeq++
        },
        onHoldStart = { holdActive = true },
        // 长按结束必须**同样结束提示的生命周期**：`onFlashDuringGesture` 起的是「不设截止时间」的
        // 常显态，只有 `endGesture()` 才会开始收尾计时。漏了它 = 倍速徽章永久挂在画面上
        // （真机报障第 10/12 条「倍数胶囊不会收起」）。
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

    // 进出场圆角：进场从 22dp 收到 0（露出满屏），退场（metadata 置空那一刻）从 0 涨回 22dp。
    // 只对 SDR(TextureView) 生效；页面静止时圆角为 0，满屏不留缝。
    val playerCornerDp = remember {
        androidx.compose.animation.core.Animatable(if (roundedCornersEnabled) 22f else 0f)
    }
    // 评审 2026-11-29：进场首帧 metadata 尚为 null，若退场分支只判 `metadata == null` 会与进场
    // 的 animateTo(0) 抢同一个 Animatable，圆角可能卡在 22dp。改为记录「曾经有过 metadata」，
    // 只有真正退场（曾经有、现在又为 null）才涨回 22dp。
    var cornerHadMetadata by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (roundedCornersEnabled) {
            playerCornerDp.animateTo(
                0f,
                androidx.compose.animation.core.tween(380, easing = androidx.compose.animation.core.FastOutSlowInEasing),
            )
        }
    }
    LaunchedEffect(metadata) {
        if (metadata != null) {
            cornerHadMetadata = true
        } else if (roundedCornersEnabled && cornerHadMetadata) {
            playerCornerDp.animateTo(
                22f,
                androidx.compose.animation.core.tween(320, easing = androidx.compose.animation.core.FastOutLinearInEasing),
            )
        }
    }
    Box(
        modifier
            .fillMaxSize()
            .onGloballyPositioned { rootOrigin = it.boundsInWindow().topLeft }
            // 评审 2026-11-29：圆角值改在 graphicsLayer 绘制期读取，避免组合期读 Animatable.value
            // 导致进出场每帧重组整个播放页（手势层/面板/播放列表都是重内容）。
            .graphicsLayer {
                val v = playerCornerDp.value
                shape = RoundedCornerShape(v.dp)
                clip = v > 0.5f
            }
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
                            com.paneplay.R.layout.view_player_surface
                        } else {
                            com.paneplay.R.layout.view_player_texture
                        }
                        android.view.LayoutInflater.from(context)
                            .inflate(layout, null, false)
                            .let { it as PlayerView }
                            .apply {
                                setPlayer(activePlayer)
                                setShutterBackgroundColor(android.graphics.Color.BLACK)
                                // 「适配」：整帧可见（可含黑边）。这一页的用途就是看清这一支，不做裁剪
                                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                                useController = false
                                setEnableComposeSurfaceSyncWorkaround(true)
                                // 字幕：接管内嵌/系统样式，消掉「白字 + 不透明黑底」（2026-11-16）。
                                //
                                // 根因：media3 的 `CaptionStyleCompat.DEFAULT` 背景取自系统无障碍字幕设置，
                                // 那个默认值是不透明黑，于是任何内嵌字幕都套着一块黑板；用户对照的
                                // Only Player 用 libass 自渲染，所以是「黄白字 + 描边 + 透明底」。
                                // 这一步只能修掉黑底与颜色被覆盖；还原 ASS 的定位/字号/动画要 libass（另项）。
                                subtitleView?.apply {
                                    setStyle(
                                        androidx.media3.ui.CaptionStyleCompat(
                                            android.graphics.Color.WHITE,
                                            android.graphics.Color.TRANSPARENT,
                                            android.graphics.Color.TRANSPARENT,
                                            androidx.media3.ui.CaptionStyleCompat.EDGE_TYPE_OUTLINE,
                                            android.graphics.Color.BLACK,
                                            null,
                                        ),
                                    )
                                    setApplyEmbeddedStyles(true)
                                    setApplyEmbeddedFontSizes(true)
                                }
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

        // 双击播放/暂停的中央胶囊（形态与计时都在 `PlayPauseCapsule` 里，
        // 对比页的切片/整帧格用的是同一份）
        PlayPauseCapsule(seq = playCapsuleSeq, paused = playCapsulePaused)

        // 控件层：整屏一层 **0.3 黑遮罩**，控件本身**没有底条** ——
        // 参考实现 only_player 在画面之上只叠这一层 scrim，顶栏/底栏都是透明贴边。
        AnimatedVisibility(
            visible = controlsVisible && PlayerPipPolicy.showsControls(inPictureInPicture),
            enter = fadeIn(tween(PlayerControlsFadeMs)),
            exit = fadeOut(tween(PlayerControlsFadeMs)),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = PlayerControlsScrimAlpha)),
            ) {
                Column(Modifier.fillMaxSize()) {
                    PlayerControlsTopBar(
                        title = title,
                        onBack = onBack,
                        pipTargets = pipTargets,
                        onOpenMore = {
                            // 参考实现打开面板时先把手势控件收掉（`hideControls()` 再改路由），
                            // 否则顶栏会压在卡片上方抢同一块画面
                            panelRoute = PlayerPanelRoute.Menu
                            controlsVisible = false
                        },
                    )
                    Spacer(Modifier.weight(1f))
                    PlayerControlsBottomBar(
                        positionMs = dragPositionMs ?: positionMs,
                        durationMs = durationMs,
                        playing = playing,
                        playEnabled = activePlayer != null,
                        ended = activePlayer?.playbackState == Player.STATE_ENDED,
                        showRemaining = showRemaining,
                        onToggleRemaining = { showRemaining = !showRemaining },
                        // 底栏播放键走 `togglePlay`（不带中央胶囊）：用户 2026-11-07 的口径是
                        // 「胶囊只由双击触发」——底栏按键本来就压在画面上，再弹一层提示是噪音
                        onTogglePlay = togglePlay,
                        skipTargets = skipTargets,
                        onRotate = onRotate,
                        onOpenPlaylist = {
                            panelRoute = PlayerPanelRoute.Playlist
                            controlsVisible = false
                        },
                        onOpenPlaybackSpeed = {
                            panelRoute = PlayerPanelRoute.PlaybackSpeed
                            controlsVisible = false
                        },
                        onSeekValueChange = { fraction ->
                            val target = PlayerSeekPolicy.positionForFraction(fraction, durationMs)
                            previewShown = seekSession.onValueChanged(target)
                            dragPositionMs = target
                            if (previewShown) seekTargets.onPreview(target)
                        },
                        onSeekFinished = {
                            seekSession.finish()?.let(seekTargets.onCommit)
                            dragPositionMs = null
                            previewShown = false
                        },
                        onSliderBounds = { next ->
                            if (next != sliderBounds) sliderBounds = next
                        },
                    )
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

        // 播放页的面板：屏内浮动卡片，挂在根 Box 里而不是 Popup/模态弹层 ——
        // 参考实现就是把它当画面之上的一层叠上去（`MenuOverlayView` → `FloatingPlayerPanel`）。
        // 关掉卡片再把控件放回来（参考实现：关菜单 `showControls()`），否则用户关掉菜单后
        // 顶栏还是不见的，像页面卡住了。
        PlayerPanel(
            route = panelRoute,
            playlist = playlist,
            // 当前这一支的「已看 x%」跟着进度走：最近播放里存的是上一次落盘的位置
            currentPositionMs = positionMs,
            speed = playbackSpeed,
            onSpeedChange = { playbackSpeed = it },
            onDismiss = {
                panelRoute = null
                controlsVisible = true
            },
            onOpenVideoInfo = {
                panelRoute = null
                videoInfoOpen = true
            },
            // 滤镜归在菜单里（参考实现 `DefaultMenuControls` 含 `VIDEO_FILTERS`），
            // 顶栏不再为它单开一枚键
            onOpenFilter = {
                panelRoute = null
                filterSheetOpen = true
            },
        )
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

/**
 * 控件读数（照参考实现 only_player 的播放页取数）：
 * 触点 40dp / 图标 24dp、播放暂停图标 28dp、进度轨 4dp、拇指 14dp、轨端离屏边 30dp。
 */
private val PlayerControlsButtonSize = 40.dp
private val PlayerControlsIconSize = 24.dp
private val PlayerPlayPauseIconSize = 28.dp
private val PlayerProgressTrackHeight = 4.dp
private val PlayerProgressThumbSize = 14.dp

/**
 * 进度轨两端让出的**额外**内边距：8dp（底栏容器）+ 15dp（这里）+ 7dp（拇指半径）= 30dp，
 * 与参考实现 `playerProgressHorizontalPadding(containerHorizontalPadding = 8.dp, trackEdgeInset = 7.dp)`
 * 的算式 `(30 - 8 - 7)` 同值 —— 拇指滑到两端时不该半颗压在屏边外。
 */
private val PlayerProgressSideInset = 15.dp

/** 整屏遮罩透明度（参考实现 `Color.Black.copy(alpha = 0.3f)`）。 */
private const val PlayerControlsScrimAlpha = 0.3f

/** 控件层淡入淡出时长（参考实现的显隐是 `AnimatedVisibility` 的默认淡入淡出）。 */
private const val PlayerControlsFadeMs = 150

/** 双击播放/暂停胶囊：40dp 高、圆角 20dp、黑 0.6 底、20dp 图标 + 14sp 白字，停留 600ms。 */

/** 不可用控件的白色透明度（参考实现 `PlayerCornerControls` 的 `Color.White.copy(alpha = 0.4f)`）。 */
private const val PlayerControlsDisabledAlpha = 0.4f

/** 方向键的字形比另两枚更满，缩到 20dp 才与它们等重（用户 2026-11-05「旋转图标太大了吧」）。 */
private val PlayerCornerRotateIconSize = 20.dp

/**
 * 控件层顶栏：透明贴边、无底条 —— 参考实现 only_player 的 `ControlsTopModernView`
 * 就是「返回 / 片名（占满剩余宽度）/ 右侧一串 40dp 触点」直接压在画面上。
 *
 * 右侧只放「画中画（设备支持时才有）+ 菜单键」：参考实现的顶栏右侧是
 * `topRightControls`（默认空）+ `AppIcons.Menu`，其余功能键走菜单磁贴或底栏右下角的角落组。
 * 用户在 2026-11-05 明确「pip 放右上角」，所以它留在这里；滤镜按参考的功能归类收进菜单。
 */
@Composable
private fun PlayerControlsTopBar(
    title: String,
    onBack: () -> Unit,
    pipTargets: PlayerPipTargets?,
    onOpenMore: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            // 播放页顶栏**不画玻璃**（2026-11-17 用户定：「播放界面不要用顶栏模糊效果」）。
            // 与参考实现一致：控件是直接压在画面上的，靠下方整屏遮罩（[PlayerControlsScrimAlpha]）
            // 保证白字可读；加一层模糊等于给画面顶部盖一条雾带，反而抢走视频本身。
            // 系统栏 / 挖孔 inset：沉浸时一般为 0（进页即隐藏），但用户上滑唤出系统栏、
            // 或横屏有刘海的那一刻，按钮不该被盖住、片名不该钻到挖孔里
            .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 参考实现是「圆圈里一支箭头」（`AppIcons.ArrowBack = MingCuteArrowLeftCircle`），
        // 不是裸箭头：描边圆圈同时给了这枚按钮一个可读的触区边界
        PlayerControlsButton(
            onClick = onBack,
            contentDescription = "返回",
            // MD3 顶栏的导航图标就是无圈箭头（用户 2026-11-05 问「返回按钮是 md3 的样式吗」并选「只换图形」）
            icon = Icons.AutoMirrored.Outlined.ArrowBack,
        )
        Text(
            title,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
        )
        // 画中画放右上角（用户 2026-11-05 指定）：设备不支持时不画这枚键，片名自然占回宽度
        if (pipTargets != null) {
            PlayerControlsButton(
                onClick = pipTargets.onEnterPip,
                contentDescription = "画中画",
                icon = Icons.Outlined.PictureInPictureAlt,
            )
        }
        // 参考实现的菜单键是三横线（`AppIcons.Menu = MingCuteMenu`），不是三点
        PlayerControlsButton(
            onClick = onOpenMore,
            contentDescription = "更多",
            icon = Icons.Outlined.Menu,
        )
    }
}

/** 控件层的一枚触点：40dp 区域 + 24dp 图标，不可用时白 0.4（参考实现同色）。 */
@Composable
private fun PlayerControlsButton(
    onClick: () -> Unit,
    contentDescription: String,
    icon: ImageVector,
    enabled: Boolean = true,
    iconSize: Dp = PlayerControlsIconSize,
) {
    // 显式钉成 40dp：320dp 宽 + 200% 字阶时底栏是「播放键 + 两行时间 + 上一支 + 下一支 + 角落键」，
    // M3 默认的 48dp 会把两行时间挤成省略号（`PlayerControlsLayoutTest` 锁这个尺寸，
    // 出图 `player-preparing-320-font200.png` 对照）
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.size(PlayerControlsButtonSize),
    ) {
        Icon(
            icon,
            contentDescription = contentDescription,
            tint = if (enabled) Color.White else Color.White.copy(alpha = PlayerControlsDisabledAlpha),
            modifier = Modifier.size(iconSize),
        )
    }
}

/** 播放键的三种形态（播完是「重播」：点一下从头放，不是「播放」）。 */
private enum class PlayButtonState { Play, Pause, Replay }

/**
 * 控件层底栏：进度条**独占一行**，第二行是「播放键 + 两行时间 + 上一支/下一支 + 右下角落控件」。
 *
 * 参考实现（only_player `ControlsBottomModernView`）把时间拆成两行竖排 —— 当前 / 总长，
 * 点一下第一行切成剩余；两行都贴左上角，播放器读数不再是「一条被进度条挤扁的行」。
 * 第二行的元素顺序也照抄：播放键 → 时间 → 上一支 → 下一支 → 弹性空隙 → 角落控件组。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun PlayerControlsBottomBar(
    positionMs: Long,
    durationMs: Long,
    playing: Boolean,
    playEnabled: Boolean,
    ended: Boolean,
    showRemaining: Boolean,
    onToggleRemaining: () -> Unit,
    onTogglePlay: () -> Unit,
    skipTargets: PlayerSkipTargets,
    onRotate: () -> Unit,
    onOpenPlaylist: () -> Unit,
    onOpenPlaybackSpeed: () -> Unit,
    onSeekValueChange: (Float) -> Unit,
    onSeekFinished: () -> Unit,
    onSliderBounds: (androidx.compose.ui.geometry.Rect) -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            // 左右：只让开横向挖孔（横屏刘海）与可见系统栏的侧边
            .windowInsetsPadding(
                WindowInsets.systemBars
                    .union(WindowInsets.displayCutout)
                    .only(WindowInsetsSides.Horizontal),
            )
            // 底部：播放页是沉浸式（`setSystemBarsHidden(true)`），此时 `systemBars` 的 bottom 恒为 0，
            // 全面屏手势条正好压在这排按钮上（用户 2026-11-05 报「没有给出手机全面屏手势的间距」）。
            // 所以底部按「即使系统栏被藏起来也占着的位置」∪「系统手势区」取最大值（union 取各边最大，不叠高）。
            .windowInsetsPadding(
                WindowInsets.systemBars
                    .union(WindowInsets.systemBarsIgnoringVisibility)
                    .union(WindowInsets.systemGestures)
                    .union(WindowInsets.displayCutout)
                    .only(WindowInsetsSides.Bottom),
            )
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        // 进度条：拖动只发预览、抬手才提交（工作区同一条口径）
        // material3 1.5 的值重载不再收 track/thumb，只能走 state 重载；播放推进与拖动预览都从
        // `dragPositionMs ?: positionMs` 来，故非拖动时把状态同步过去，拖动中不插手（否则会抢回拇指）。
        val seekFraction = PlayerSeekPolicy.fractionFor(positionMs, durationMs)
        val seekSliderState = rememberSliderState(
            value = seekFraction,
            steps = 0,
            trackRange = 0f..1f,
        )
        androidx.compose.runtime.SideEffect {
            if (!seekSliderState.isDragging && seekSliderState.value != seekFraction) {
                seekSliderState.value = seekFraction
            }
        }
        Slider(
            state = seekSliderState,
            onValueChange = onSeekValueChange,
            onValueChangeFinished = onSeekFinished,
            enabled = durationMs > 0L,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = PlayerProgressSideInset)
                // 预览弹窗要按拇指位置定位，故必须知道滑轨在窗口里的位置
                .onGloballyPositioned { onSliderBounds(it.boundsInWindow()) },
            // 拇指：白 2dp 描边 + 主色实心（参考实现 `ModernSeekbar` 的 14dp 圆）
            thumb = {
                Box(
                    Modifier
                        .size(PlayerProgressThumbSize)
                        .border(2.dp, Color.White, CircleShape)
                        .padding(2.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                )
            },
            track = { state ->
                SliderDefaults.Track(
                    sliderState = state,
                    modifier = Modifier.height(PlayerProgressTrackHeight),
                    colors = SliderDefaults.colors(
                        activeTrackColor = MaterialTheme.colorScheme.primary,
                        inactiveTrackColor = Color.White.copy(alpha = 0.3f),
                    ),
                    // 拇指与轨道之间不留缝：留了会在拇指两侧露出两段白边
                    thumbTrackGapSize = 0.dp,
                    drawStopIndicator = null,
                )
            },
        )
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            val playState = when {
                ended -> PlayButtonState.Replay
                playing -> PlayButtonState.Pause
                else -> PlayButtonState.Play
            }
            // 纯图标、无底片：参考实现那枚播放键就是 28dp 图标直接压在画面上，
            // 加一层 `FilledTonalButton` 底片等于在画面上多一块矩形容器
            IconButton(
                onClick = onTogglePlay,
                enabled = playEnabled,
                modifier = Modifier.size(PlayerControlsButtonSize),
            ) {
                Crossfade(
                    targetState = playState,
                    animationSpec = tween(120),
                    label = "player-play-icon",
                ) { state ->
                    val (icon, description) = when (state) {
                        PlayButtonState.Play -> Icons.Outlined.PlayArrow to "播放"
                        PlayButtonState.Pause -> Icons.Outlined.Pause to "暂停"
                        PlayButtonState.Replay -> Icons.Outlined.Replay to "重播"
                    }
                    Icon(
                        imageVector = icon,
                        contentDescription = description,
                        tint = Color.White,
                        modifier = Modifier.size(PlayerPlayPauseIconSize),
                    )
                }
            }
            PlayerTimeColumn(
                positionMs = positionMs,
                durationMs = durationMs,
                showRemaining = showRemaining,
                onToggle = onToggleRemaining,
            )
            // 上一支 / 下一支：常驻，没有就置灰（参考实现 `enabled = hasPrevious` + `White@0.4`）
            PlayerControlsButton(
                onClick = skipTargets.onPrevious,
                contentDescription = "上一支",
                icon = Icons.Outlined.SkipPrevious,
                enabled = skipTargets.hasPrevious,
            )
            PlayerControlsButton(
                onClick = skipTargets.onNext,
                contentDescription = "下一支",
                icon = Icons.Outlined.SkipNext,
                enabled = skipTargets.hasNext,
            )
            Spacer(Modifier.weight(1f))
            // 右下角控件组（参考实现 `PlayerCornerControls(bottomRightControls)`）
            PlayerCornerControls(
                onRotate = onRotate,
                onOpenPlaylist = onOpenPlaylist,
                onOpenPlaybackSpeed = onOpenPlaybackSpeed,
            )
        }
    }
}

/**
 * 底栏右下角的角落控件组。
 *
 * 照参考实现的 `PlayerControlSlot.BOTTOM_RIGHT` 默认值搬三枚：`[ROTATE, PLAYLIST, PLAYBACK_SPEED]`
 * —— 参考里这三枚分别执行「屏幕方向取反」、打开「正在播放」面板、打开「播放速度」面板
 * （`ui/PlayerControlBindings.kt` 的 `ROTATE → Execute(onRotate)`、`PLAYLIST/PLAYBACK_SPEED → OpenPanel(route)`）。
 * 画中画按用户 2026-11-05 的口径挪去了顶栏右上角。
 */
@Composable
private fun PlayerCornerControls(
    onRotate: () -> Unit,
    onOpenPlaylist: () -> Unit,
    onOpenPlaybackSpeed: () -> Unit,
) {
    PlayerControlsButton(
        onClick = onOpenPlaylist,
        contentDescription = "播放列表",
        icon = Icons.Outlined.PlaylistPlay,
    )
    PlayerControlsButton(
        onClick = onRotate,
        contentDescription = "旋转",
        icon = Icons.Outlined.ScreenRotation,
        // `ScreenRotation` 的字形几乎顶满 24dp 画布，与另两枚并排时视觉上大一圈（用户 2026-11-05）
        iconSize = PlayerCornerRotateIconSize,
    )
    PlayerControlsButton(
        onClick = onOpenPlaybackSpeed,
        contentDescription = "倍速",
        icon = Icons.Outlined.Speed,
    )
}

/** 两行时间读数：第一行「当前 / 剩余」可切，第二行恒为总长（与参考实现同形）。 */
@Composable
private fun PlayerTimeColumn(
    positionMs: Long,
    durationMs: Long,
    showRemaining: Boolean,
    onToggle: () -> Unit,
) {
    val firstLine = if (showRemaining) {
        PlayerSeekPolicy.remainingText(positionMs, durationMs) ?: PlayerSeekPolicy.positionText(positionMs)
    } else {
        PlayerSeekPolicy.positionText(positionMs)
    }
    val totalLine = DisplayFormat.duration(durationMs)
    Column(
        Modifier
            .clip(MaterialTheme.shapes.extraSmall)
            // 点一下在第一行上切「当前位置 / 剩余」：不加涟漪（底下是画面，涟漪像画面自己在闪）
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onToggle,
            )
            .padding(horizontal = 4.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            firstLine,
            color = Color.White,
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
        )
        // 总长读不出就不画第二行：编一个 0:00 是假读数
        if (totalLine != null) {
            Text(
                totalLine,
                color = Color.White.copy(alpha = 0.6f),
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
            )
        }
    }
}
