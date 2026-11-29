package com.guanlan.compare

import androidx.lifecycle.lifecycleScope
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import com.guanlan.compare.diagnostics.RuntimeLog
import com.guanlan.compare.feature.player.PlayerPipPolicy
import com.guanlan.compare.feature.player.liveProgressToRecord
import com.guanlan.compare.feature.player.mergedProgressMs
import com.guanlan.compare.feature.player.resumePositionMs
import com.guanlan.compare.ui.format.DisplayFormat
import com.guanlan.compare.feature.player.progressOnItemTransition
import com.guanlan.compare.navigation.AppDestination
import com.guanlan.compare.feature.player.PlayerRequest
import com.guanlan.compare.feature.player.PlayerQueueOrigin
import com.guanlan.compare.feature.player.playerQueueOf
import com.guanlan.compare.feature.player.playerQueueReusable
import com.guanlan.compare.media.library.LibraryVideo
import com.guanlan.compare.playback.logTracks
import com.guanlan.compare.feature.player.PlaybackService
import com.guanlan.compare.media.VideoMetadataReader
import com.guanlan.compare.session.RecentVideo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * MainActivity 的**单视频播放页**职责（阶段 6–8 的新增代码，逐字搬迁，行为不变）。
 *
 * 与 `MainActivityPlayers.kt` / `MainActivitySeekPreview.kt` 同一约定：**状态所有权留在 MainActivity**
 * （`playerRequest`/`playerMetadata`/`playerInstance`/`playerControllerFuture`/`playerProgressJob`
 * 等字段与两个生命周期回调 `onUserLeaveHint`/`onPictureInPictureModeChanged` 都还在那边），
 * 这里只放行为 —— 于是「播放页有哪些状态」在一个地方看得全，「状态怎么变」在另一个地方。
 *
 * 内容：打开/关闭播放页（连后台服务的 `MediaController`）、进度回写（退出与后台周期各一次，
 * 共用同一条路径）、画中画三函数。
 */

    /**
     * 进入画中画（用户需求 R18）。
     *
     * 比例必须经 [PlayerPipPolicy.aspectRatio] 夹进平台允许区间：`setAspectRatio` 对超出
     * `[0.4184, 2.39]` 的值**直接抛 IllegalArgumentException** —— 用户看到的是「一点 PiP 就崩」。
     */
internal fun MainActivity.enterPlayerPip() {
        if (!PlayerPipPolicy.canEnterPip(appDestination == AppDestination.PLAYER, pipSupported)) return
        runCatching { enterPictureInPictureMode(pipParams()) }
            .onFailure { RuntimeLog.log("pip:enter failed ${it.message}") }
    }

internal fun MainActivity.pipRational(): android.util.Rational {
        val ratio = PlayerPipPolicy.aspectRatio(playerMetadata?.width ?: 0, playerMetadata?.height ?: 0)
        return android.util.Rational((ratio * 1000f).toInt(), 1000)
    }

    /**
     * PiP 参数。两处共用（手动按钮与「按 Home 自动进」），故必须一起带上：
     * - `setAspectRatio`：夹过平台区间，否则直接抛 `IllegalArgumentException`；
     * - `setSourceRectHint`：画面在窗口里的矩形 —— 不给的话系统只能从整屏缩放进小窗，
     *   而给了就从视频画面处开始（Lint 的 `PictureInPictureIssue` 提醒的正是这一条）。
     *
     * 矩形为空（播放器还没建、或还没测量出画面）时不设：空的 hint 会被系统忽略，不值得为它加分支。
     */
internal fun MainActivity.pipParams(): android.app.PictureInPictureParams {
        val builder = android.app.PictureInPictureParams.Builder().setAspectRatio(pipRational())
        playerVideoBounds?.takeIf { it.width() > 0 && it.height() > 0 }?.let(builder::setSourceRectHint)
        return builder.build()
    }

    /**
     * 按 Home 自动进 PiP（API 31+ 的 `setAutoEnterEnabled`）。
     *
     * 进/出播放页时各同步一次：**只有播放页**允许自动进 —— 否则在首页按 Home 也会弹出一个
     * 没有内容的 PiP 窗口。
     */
internal fun MainActivity.syncPipAutoEnter() {
        if (!pipSupported || android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.S) return
        runCatching {
            setPictureInPictureParams(
                android.app.PictureInPictureParams.Builder()
                    .setAutoEnterEnabled(appDestination == AppDestination.PLAYER)
                    .setAspectRatio(pipRational())
                    .build(),
            )
        }
    }

    /**
     * 播放页在播期间的**周期性**进度回写（30 秒一次）。
     *
     * 为什么需要：`onStop` 只在退到后台那一刻存一次，而 R19 之后播放能在后台继续跑 ——
     * 后台听十分钟再被系统回收，恢复位置会落后这十分钟。30 秒把损失封在这个量级，
     * 又不至于每帧写盘（`RecentVideoStore` 每次写都是全量重放）。
     */
internal fun MainActivity.startPlayerProgressSaver() {
        playerProgressJob?.cancel()
        playerProgressJob = lifecycleScope.launch {
            while (true) {
                kotlinx.coroutines.delay(MainActivity.PROGRESS_SAVE_INTERVAL_MS)
                saveCurrentPlayerProgress()
            }
        }
        // 采样与回写**分开跑**：采样只喂内存表（供播放列表当场显示），1 秒一次也不写盘；
        // 回写仍是 30 秒一次（`RecentVideoStore` 每次写都是全量重放，不能跟着采样走）。
        playerProgressSampleJob?.cancel()
        playerProgressSampleJob = lifecycleScope.launch {
            while (true) {
                kotlinx.coroutines.delay(MainActivity.PROGRESS_SAMPLE_INTERVAL_MS)
                sampleLivePlaybackProgress()
            }
        }
        RuntimeLog.log("prog:saver start build=${getString(R.string.build_stamp)} uri=${playerRequest?.uri}")
    }

internal fun MainActivity.stopPlayerProgressSaver() {
        if (playerProgressJob != null || playerProgressSampleJob != null) {
            RuntimeLog.log("prog:saver stop uri=${playerRequest?.uri}")
        }
        playerProgressJob?.cancel()
        playerProgressJob = null
        playerProgressSampleJob?.cancel()
        playerProgressSampleJob = null
    }

/**
 * 采一拍当前进度进内存表（播放列表「已看 x%」当场就能变）。
 *
 * 只在播放页采样：对比页那几路走协调器、与最近播放无关；退到后台仍继续（后台还在播）。
 */
internal fun MainActivity.sampleLivePlaybackProgress() {
    // 采样是否真的在跑、被什么挡住，全靠这几行判定（用户 2026-11-08「进度还是不更新」取证用）
    val tick = ++playerProgressSampleTicks
    val controller = playerInstance
    val request = playerRequest
    if (controller == null || request == null || appDestination != AppDestination.PLAYER) {
        if (tick % 30 == 0) {
            RuntimeLog.log(
                "prog:sample skip dest=$appDestination ctrl=${controller != null} req=${request != null}",
            )
        }
        return
    }
    val positionMs = runCatching { controller.currentPosition }.getOrNull() ?: return
    val durationMs = runCatching { controller.duration }.getOrNull() ?: 0L
    if (tick % 10 == 0) {
        // 黑屏取证三件套（2026-11-16）：`state` 区分「解码器拒绝(IDLE+error)」「数据读不出来(BUFFERING)」
        // 「解码中但没出帧(READY)」；`buf` 与 `pos` 一起看是不是卡在同一处。采样本来就每秒跑，零新增成本。
        RuntimeLog.log(
            "prog:sample pos=$positionMs dur=$durationMs state=${playbackStateName(controller)} " +
                "pwr=${runCatching { controller.playWhenReady }.getOrNull()} " +
                "buf=${runCatching { controller.bufferedPosition }.getOrNull()} uri=${request.uri}",
        )
    }
    recordLiveProgress(request.uri.toString(), positionMs, durationMs, source = "sample")
}

/** 把一拍进度并进内存表（覆盖写：读数跟着播放头走，见 `PlaybackProgress.kt` 的口径）。 */
internal fun MainActivity.recordLiveProgress(
    uri: String,
    positionMs: Long,
    durationMs: Long,
    source: String = "sample",
) {
    val resolved = liveProgressToRecord(positionMs, durationMs)
    if (resolved <= 0L) {
        RuntimeLog.log("prog:live src=$source pos=$positionMs dur=$durationMs ignored")
        return
    }
    // 覆盖写（不回退丢弃）：重播一支看完的片子要从 0 开始重新算，
    // 否则读数卡在旧值上不动、直到播放头越过旧值才一路跳上去（用户 2026-11-08 报的「跳着走」）
    val previous = livePlaybackProgressByUri[uri] ?: 0L
    livePlaybackProgressByUri[uri] = resolved
    RuntimeLog.log("prog:live src=$source pos=$positionMs dur=$durationMs => $resolved was=$previous")
}

    /** 从控制器读位置并回写（`onStop`、周期任务、退出播放页共用一条路径）。 */
internal fun MainActivity.saveCurrentPlayerProgress() {
        val controller = playerInstance ?: return
        savePlayerProgress(
            request = playerRequest,
            positionMs = runCatching { controller.currentPosition }.getOrNull() ?: 0L,
            durationMs = runCatching { controller.duration }.getOrNull()?.takeIf { it > 0L } ?: 0L,
        )
    }

    /**
     * 打开单视频播放页。
     *
     * 顺序刻意是「先读元数据 → 再定方向 → 再建播放器与表面」：元数据同时决定**转向**与
     * **表面类型**（SDR 走 `TextureView`、非 SDR 走 `SurfaceView`），两件事都必须在建表面之前
     * 定下来——表面类型后改要多重建一次 View（黑一下）。代价是开头几百毫秒，由播放页的进度圈承接。
     *
     * 队列只在**从别的目的地进播放页**那一刻落成 `playerQueue`；播放页内部切上一支/下一支
     * 走的是同一个函数，此时沿用已冻结的那一份（实时重建会让序列在脚下重排）。
     */
internal fun MainActivity.openSingleVideo(
    request: PlayerRequest,
    origin: PlayerQueueOrigin? = null,
) {
        if (appDestination == AppDestination.PLAYER && playerRequest?.uri == request.uri) return
        // 播放页里又点了另一支：先把上一支收干净（否则两个播放器同时解码）
        // 续播开关只在这里落一次：外部 app 递来一支视频时用户要的是「现在看这个」，
        // 不是「接着上次」；其余入口（库/收藏/最近/播放列表换片）都续播。
        playerResumeEnabled = origin?.key?.startsWith("external:") != true
        if (appDestination == AppDestination.PLAYER) {
            teardownPlayerInstance()
        } else {
            // 只在进入播放页时冻结队列。来源 = 用户点开那一刻**眼前那份列表**（项目库/收藏/最近播放），
            // 没给来源时退化成最近播放。
            val incoming = origin ?: PlayerQueueOrigin(key = "recent", items = recentPlayerRequests)
            // 同一来源再次进来时沿用缓存：删掉的行、拖过的顺序都还在（队列仍不写盘，进程结束即清空）
            playerQueue = if (playerQueueReusable(playerQueueOriginKey, incoming, playerQueue, request)) {
                playerQueue
            } else {
                playerQueueOf(request, incoming.items)
            }
            playerQueueOriginKey = incoming.key
        }
        playerRequest = request
        playerMetadata = null
        playerVideoIsPortrait = null
        appDestination = AppDestination.PLAYER
        updatePlayerSystemBars()
        // 这里**不**请求转向：此刻还不知道视频是竖是横，先按横屏请求再改成竖屏会转两次
        // （用户看到「先横过去再竖回来」）。转向只在下面元数据到手后请求一次。
        val uri = request.uri
        val activity = this
        playerOpenStartMs = android.os.SystemClock.elapsedRealtime()
        RuntimeLog.log("player:open-start uri=$uri")
        lifecycleScope.launch {
            val metadata = withContext(Dispatchers.IO) { VideoMetadataReader.read(activity, uri) }
            // 代际核对：读元数据期间用户可能已经返回，或已经点了另一支
            if (playerRequest?.uri != uri || appDestination != AppDestination.PLAYER) return@launch
            playerMetadata = metadata
            playerVideoIsPortrait = metadata?.let { it.height > it.width }
            applyOrientation(AppDestination.PLAYER)
            // PiP 的比例取自同一份元数据，故与转向一起在这里定下来
            syncPipAutoEnter()
            connectPlayerController(uri, request.title, metadata?.width, metadata?.height)
        }
    }

    /**
     * 连上后台播放服务并起播。
     *
     * 连接是**异步**的，故这里有两道核对：
     * ① 连接回来时比对 URI 与目的地（期间用户完全可能已经返回或点了另一支）；
     * ② 退出时把「还没连上」的那一发按掉（`playerControllerFuture`），否则会漏一个连着的会话 ——
     *    而漏掉的会话会让服务一直以为自己还有界面，前台通知也就一直挂着。
     */
internal fun MainActivity.connectPlayerController(uri: android.net.Uri, title: String, width: Int?, height: Int?) {
        PlaybackService.decoderMode = decoderMode
        val token = androidx.media3.session.SessionToken(
            this,
            PlaybackService.sessionComponent(this),
        )
        val future = androidx.media3.session.MediaController.Builder(this, token).buildAsync()
        playerControllerFuture = future
        future.addListener(
            {
                val controller = runCatching { future.get() }.getOrNull()
                if (controller == null) {
                    RuntimeLog.log("player:controller failed uri=$uri")
                    return@addListener
                }
                // 代际核对：连接期间用户可能已经返回，或已经换到另一支
                if (playerRequest?.uri != uri || appDestination != AppDestination.PLAYER) {
                    controller.release()
                    return@addListener
                }
                playerControllerFuture = null
                // 队列：进播放页那一刻冻结的那一份（`playerQueue`）。整段交给播放器之后，
                // 「点哪一行 / 删哪一行 / 拖到哪个位置」都是对播放器队列的真操作（用户 2026-11-05 拍板）。
                val queue = playerQueue
                val startIndex = queue.indexOfFirst { it.uri == uri }.coerceAtLeast(0)
                // 从上次看到的位置接着播（用户 2026-11-08 拍板「甲」）：看完的按 `resumePositionMs`
                // 退回 0（接着播只会立刻再判一次「看过」），外部 app 递过来的单支队列不续播。
                val startPositionMs = resumePositionFor(uri)
                RuntimeLog.log("prog:pending src=start ms=$startPositionMs")
                controller.setMediaItems(
                    queue.map { playerMediaItem(it.uri, it.title, it.durationMs) },
                    startIndex,
                    startPositionMs,
                )
                controller.prepare()
                if (com.guanlan.compare.settings.AutoPlayPreference.onOpen) controller.play()
                showResumeNotice(startPositionMs)
                playerInstance = controller
                controller.addListener(playerQueueListener(controller))
                updatePlayerSystemBars()
                // 滤镜同步：效果链只能挂在**服务里**的 ExoPlayer 上（界面拿到的是 MediaController，
                // 而 `setVideoEffects` 是 ExoPlayer 独有的 API），所以这里只把参数发过去。
                controller.sendCustomCommand(
                    PlaybackService.filterCommand(),
                    PlaybackService.filterArgs(videoFilterSettings, playerMetadata?.dynamicRange),
                )
                startPlayerProgressSaver()
                RuntimeLog.log("player:open size=${width}x$height portrait=$playerVideoIsPortrait uri=$uri")
            },
            androidx.core.content.ContextCompat.getMainExecutor(this),
        )
    }

    /**
     * 播放页的媒体项。
     *
     * 复用工作区那份 `mediaItemFor`（按文件名/容器写好 mimeType，TS 与杜比视界靠这一步），
     * 再补上**通知与锁屏控制要用的元数据**：不设标题，系统通知上显示的就是一串 URI。
     */
/**
 * 库/收藏里的视频 → 播放请求。
 *
 * 带上 `durationMs`：播放列表第二行的时长读数要用它，进播放页之前宿主手上只有这份元数据。
 */
internal fun LibraryVideo.toPlayerRequest(): PlayerRequest =
    PlayerRequest(
        uri = uri,
        title = displayName,
        durationMs = durationMs,
    )

internal fun MainActivity.playerMediaItem(
        uri: android.net.Uri,
        title: String,
        durationMs: Long = 0L,
    ): androidx.media3.common.MediaItem =
        mediaItemFor(uri).buildUpon()
            .setMediaId(uri.toString())
            .setMediaMetadata(
                androidx.media3.common.MediaMetadata.Builder()
                    .setTitle(title)
                    // 只为播放列表的时长角标：等播放器把时长报上来再补会先在角标位置闪一下空白
                    .setDurationMs(durationMs.takeIf { it > 0L })
                    .build(),
            )
            .build()


    /**
     * 播放器队列的镜像：队列一变就把播放器里的条目抄回 `playerQueue`（界面只读这份状态）。
     *
     * 为什么不直接让界面读 `Player`：`MediaController` 的对象不驱动 Compose 重组，
     * 拖重排完如果不抄回来，列表会停在旧位置直到下一次别的原因触发重组。
     */
/**
 * 这一支该从哪一毫秒开始播（用户 2026-11-08 拍板「甲」：有进度就接着播，看完的从头重看）。
 *
 * 进度取 `mergedProgressMs(落盘快照, 会话内实时表)` —— 实时表优先：**正在看的那一支**只有它新，
 * 落盘最多落后 30 秒。总长取队列里的那一份，判「是否已到末尾」用。
 *
 * 外部 app 递过来的单支队列不续播（用户从别的 app 点开一支视频，意图是「现在看这个」）；
 * 判据是 [playerResumeEnabled]，由 `openSingleVideo` 按来源落定。
 */
internal fun MainActivity.resumePositionFor(uri: android.net.Uri): Long {
    // 「继续播放」开关（resumeLastState）关闭时，视频库/播放列表/会话一律不续播；开启才按上次位置续播。
    // 这样「继续播放」对视频库与对比会话两条播放途径统一生效（用户 2026-11-24 报：关了视频库仍续播）。
    if (!playerResumeEnabled || !resumeLastState) return 0L
    val key = uri.toString()
    val durationMs = playerQueue.firstOrNull { it.uri == uri }?.durationMs ?: 0L
    val progressMs = mergedProgressMs(
        snapshotMs = recentProgressByUri[key] ?: -1L,
        liveMs = livePlaybackProgressByUri[key],
    )
    return resumePositionMs(progressMs, durationMs)
}

/**
 * 跳到队列里的第 [index] 支，并按「接着上次看」定位。播放列表点行、上一支/下一支共用这一个口。
 *
 * 不能再用 `seekToDefaultPosition`：media3 的「默认位置」就是条目开头，续播等于没做。
 */
internal fun MainActivity.seekToQueueItem(index: Int) {
    val controller = playerInstance ?: return
    if (index !in 0 until controller.mediaItemCount) return
    val uri = controller.getMediaItemAt(index).mediaId
        .takeIf { it.isNotEmpty() }
        ?.let(android.net.Uri::parse)
    val positionMs = uri?.let { resumePositionFor(it) } ?: 0L
    RuntimeLog.log("prog:pending src=seekTo index=$index ms=$positionMs")
    controller.seekTo(index, positionMs)
    showResumeNotice(positionMs)
}

/** 续播时给一句提示（顶部文字胶囊）；没有续播就什么都不说。显示一次由界面清空。 */
internal fun MainActivity.showResumeNotice(positionMs: Long) {
    if (positionMs <= 0L) return
    val text = DisplayFormat.duration(positionMs) ?: return
    playerResumeNotice = "从 $text 继续"
}

/** 播放状态的可读名（日志用）。 */
private fun stateName(state: Int): String = when (state) {
    Player.STATE_IDLE -> "IDLE"
    Player.STATE_BUFFERING -> "BUFFERING"
    Player.STATE_READY -> "READY"
    Player.STATE_ENDED -> "ENDED"
    else -> "UNKNOWN($state)"
}

/** 从控制器读状态名：`MediaController` 的读也可能抛（远端已断开），一律当未知。 */
private fun playbackStateName(player: Player): String =
    runCatching { stateName(player.playbackState) }.getOrDefault("UNKNOWN")

internal fun MainActivity.syncPlayerQueue(player: Player) {
        val items = buildList {
            for (index in 0 until player.mediaItemCount) {
                val item = player.getMediaItemAt(index)
                val uri = item.mediaId.takeIf { it.isNotEmpty() }?.let(android.net.Uri::parse) ?: continue
                add(
                    PlayerRequest(
                        uri = uri,
                        title = item.mediaMetadata.title?.toString().orEmpty(),
                        durationMs = item.mediaMetadata.durationMs ?: 0L,
                    ),
                )
            }
        }
        playerQueue = items
    }

    /**
     * 播放器队列/当前项的监听：换片、删除、重排都从播放器这一侧通知回来。
     *
     * 换片时**当前这一支**要跟着变（`playerRequest`），否则进度会写回上一支；
     * 元数据（宽高、动态范围）也要重读 —— 转向、PiP 比例与滤镜效果链都以新这一支为准。
     */
internal fun MainActivity.playerQueueListener(player: Player): Player.Listener {
        val host = this
        return object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (host.playerInstance === player) host.updatePlayerSystemBars()
            }

            override fun onRenderedFirstFrame() {
                // 进播放页到首帧的耗时（用户 2026-11-29 要对比预热/并行前后）
                if (host.playerOpenStartMs > 0L) {
                    RuntimeLog.log(
                        "player:firstframe dt=${android.os.SystemClock.elapsedRealtime() - host.playerOpenStartMs}ms " +
                            "uri=${host.playerRequest?.uri}",
                    )
                    host.playerOpenStartMs = 0L
                }
            }

            override fun onTimelineChanged(timeline: Timeline, reason: Int) {
                host.syncPlayerQueue(player)
            }

            override fun onTracksChanged(tracks: androidx.media3.common.Tracks) {
                // 轨道表与「本机能不能解这条流」的支持度（`FORMAT_HANDLED` / `FORMAT_UNSUPPORTED_*`）：
                // 视频轨被禁用时这里会写明，比黑屏本身有用得多。
                logTracks("single", tracks)
            }

            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                // 单播这条路径以前**没有任何错误出口**（多路与 :thumb 都有）：解码器拒绝、
                // 数据源读不动都只表现为黑屏，日志里也查不到。2026-11-16 用户报 4K 黑屏时补上。
                RuntimeLog.log("player:single error=${error.errorCodeName} ${error.message}")
                host.crashReporter.record("player:single error=${error.errorCodeName} ${error.message}")
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                // 每个状态**变化**打一行：黑屏时这一行是判「有没有走到 READY」的唯一依据
                RuntimeLog.log("prog:state ${stateName(playbackState)} uri=${host.playerRequest?.uri}")
                // 播到尾：把这一支记满（内存表 + 落盘）。播完会自动换下一支，
                // 换片那条路径只知道「上一支最后采到的位置」，缺这个分支就会差最后这一拍。
                if (playbackState != Player.STATE_ENDED) return
                val request = host.playerRequest ?: return
                val durationMs = runCatching { player.duration }.getOrNull()
                    ?.takeIf { it > 0L } ?: request.durationMs
                RuntimeLog.log("prog:ended uri=${request.uri} dur=$durationMs")
                if (durationMs <= 0L) return
                host.recordLiveProgress(request.uri.toString(), durationMs, durationMs, source = "ended")
                host.savePlayerProgress(request, durationMs, durationMs)
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                // 换片前把**上一支**的进度落地：`playerRequest` 马上就要被改成新这一支，
                // 之后再也没有「上一支是谁、看到哪」的信息（用户报的「看完跳下一支变未看」）。
                // 记多少由 `reason` 决定：自然播完（AUTO / REPEAT）按总长记满，手动换片只用最后采样值。
                val previous = host.playerRequest
                if (previous != null) {
                    val uri = previous.uri.toString()
                    val sampledMs = host.livePlaybackProgressByUri[uri] ?: 0L
                    val positionMs = progressOnItemTransition(reason, previous.durationMs, sampledMs)
                    RuntimeLog.log(
                        "prog:transition reason=$reason prevUri=$uri dur=${previous.durationMs} " +
                            "sampled=$sampledMs chosen=$positionMs",
                    )
                    if (positionMs > 0L) {
                        host.recordLiveProgress(uri, positionMs, previous.durationMs, source = "transition")
                        host.savePlayerProgress(previous, positionMs, previous.durationMs)
                    }
                }
                host.syncPlayerQueue(player)
                val uri = mediaItem?.mediaId?.takeIf { it.isNotEmpty() }?.let(android.net.Uri::parse) ?: return
                // 自然连播到下一支：那一支要是看过一半，也接着上次看（与手动换片同一口径）。
                // `_SEEK` 不进来 —— 那是我们自己用 `seekTo` 做的定位，已经站在正确位置上了。
                if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
                    val resumeMs = host.resumePositionFor(uri)
                    RuntimeLog.log("prog:pending src=auto ms=$resumeMs")
                    if (resumeMs > 0L) {
                        player.seekTo(player.currentMediaItemIndex, resumeMs)
                        host.showResumeNotice(resumeMs)
                    }
                }
                val title = mediaItem.mediaMetadata.title?.toString().orEmpty()
                host.playerRequest = PlayerRequest(
                    uri = uri,
                    title = title,
                    durationMs = mediaItem.mediaMetadata.durationMs ?: 0L,
                )
                host.lifecycleScope.launch {
                    val metadata = withContext(Dispatchers.IO) { VideoMetadataReader.read(host, uri) }
                    if (host.playerRequest?.uri != uri || host.appDestination != AppDestination.PLAYER) {
                        return@launch
                    }
                    host.playerMetadata = metadata
                    host.playerVideoIsPortrait = metadata?.let { it.height > it.width }
                    host.applyOrientation(AppDestination.PLAYER)
                    host.syncPipAutoEnter()
                    host.playerInstance?.sendCustomCommand(
                        PlaybackService.filterCommand(),
                        PlaybackService.filterArgs(host.videoFilterSettings, metadata?.dynamicRange),
                    )
                }
            }
        }
    }

    /**
     * 退出播放页：存回播放进度 → 复位方向与系统栏 → 释放播放器。
     *
     * **释放必须等表面交回去**：先把 `appDestination` 落回首页让组合拆掉 `PlayerView`
     * （它的 `onRelease` 会 `pv.player = null`），下一帧才 `release()`。顺序反了就是
     * 「解码器往一个正在解绑的表面里写」（`docs/rules-playback.md`「表面释放顺序不可颠倒」）。
     */
internal fun MainActivity.closeSingleVideo() {
        stopPlayerProgressSaver()
        // 同上：lambda 里要用 Context，先捕获接收者
        val activity = this
        val request = playerRequest
        val player = playerInstance
        // 位置要在 release 之前取（released 的播放器读位置没有意义）
        val positionMs = runCatching { player?.currentPosition }.getOrNull() ?: 0L
        val durationMs = runCatching { player?.duration }.getOrNull()?.takeIf { it > 0L } ?: 0L

        playerRequest = null
        playerMetadata = null
        playerVideoIsPortrait = null
        playerInstance = null
        playerInPip = false
        appDestination = AppDestination.PROJECTS
        applyOrientation(AppDestination.PROJECTS)
        setSystemBarsHidden(false)
        // 关掉「按 Home 自动进 PiP」：不改回来的话回到首页按 Home 也会弹一个空窗口
        syncPipAutoEnter()

        savePlayerProgress(request, positionMs, durationMs)

        playerControllerFuture?.let { pending ->
            // 还没连上就退出了：这一发连上后没人用，直接按掉（否则服务会留一个连着的会话）
            playerControllerFuture = null
            runCatching { pending.cancel(true) }
        }
        if (player != null) {
            // **不能**用 `withFrameNanos`：它要求协程上下文里有 MonotonicFrameClock，而
            // `lifecycleScope` 没有 —— 会抛 IllegalStateException，现象就是「从播放页返回直接退出 app」
            // （真机报障，第 9/15/19 三条同源）。改用主线程消息队列推一帧：场景要求只是「等组合先跑完
            // 这一帧的拆解（PlayerView.onRelease 里 pv.player = null）」，与帧时钟无关。
            mainHandler.post {
                runCatching {
                    player.stop()
                    // 队列**不写盘**（用户 2026-11-05 拍板）：退出即清空，否则下次开别的视频会带着上一轮的队列
                    player.clearMediaItems()
                    player.release()
                    stopService(android.content.Intent(activity, PlaybackService::class.java))
                }.onFailure { RuntimeLog.log("player:close failed ${it.message}") }
                RuntimeLog.log("player:closed pos=$positionMs uri=${request?.uri}")
            }
        }
    }

    /**
     * 把当前播放页的进度写回「最近播放」。
     *
     * 两个调用点：退出播放页（`closeSingleVideo`）与**退到后台**（`onStop`）——
     * R19 起播放页会继续在后台播，不存的话系统回收进程就丢掉进度。
     * 位置必须在断开控制器**之前**取（R19 起播放器归服务所有，断开后就不该再读它）。
     */
internal fun MainActivity.savePlayerProgress(request: PlayerRequest?, positionMs: Long, durationMs: Long) {
        if (request == null) return
        RuntimeLog.log("prog:save uri=${request.uri} pos=$positionMs dur=$durationMs")
        recentVideoStore.record(
            RecentVideo(
                uri = request.uri.toString(),
                displayName = request.title,
                lastPlayedAtMs = System.currentTimeMillis(),
                durationMs = durationMs,
                positionMs = positionMs,
            ),
        )
        recentRevision++
    }

    /** 断开当前播放页的控制器（换片与 `onDestroy` 共用）。播放器本体的释放归服务。 */
internal fun MainActivity.teardownPlayerInstance() {
        stopPlayerProgressSaver()
        playerControllerFuture?.let { pending ->
            playerControllerFuture = null
            runCatching { pending.cancel(true) }
        }
        val controller = playerInstance ?: return
        playerInstance = null
        runCatching {
            controller.stop()
            controller.clearMediaItems()
            controller.release()
        }
    }
