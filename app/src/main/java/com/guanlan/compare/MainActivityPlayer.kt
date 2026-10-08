package com.guanlan.compare

import androidx.lifecycle.lifecycleScope
import com.guanlan.compare.diagnostics.RuntimeLog
import com.guanlan.compare.feature.player.PlayerPipPolicy
import com.guanlan.compare.navigation.AppDestination
import com.guanlan.compare.feature.player.PlayerRequest
import com.guanlan.compare.feature.player.PlaybackService
import com.guanlan.compare.media.VideoMetadataReader
import com.guanlan.compare.session.RecentVideo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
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
    }

internal fun MainActivity.stopPlayerProgressSaver() {
        playerProgressJob?.cancel()
        playerProgressJob = null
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
     */
internal fun MainActivity.openSingleVideo(request: PlayerRequest) {
        if (appDestination == AppDestination.PLAYER && playerRequest?.uri == request.uri) return
        // 播放页里又点了另一支：先把上一支收干净（否则两个播放器同时解码）
        if (appDestination == AppDestination.PLAYER) teardownPlayerInstance()
        playerRequest = request
        playerMetadata = null
        playerVideoIsPortrait = null
        appDestination = AppDestination.PLAYER
        setSystemBarsHidden(true)
        // ⚠ 这里**不**请求转向：此刻还不知道视频是竖是横，先按横屏请求再改成竖屏会转两次
        // （用户看到「先横过去再竖回来」）。转向只在下面元数据到手后请求一次。
        val uri = request.uri
        // 扩展函数里没有 `this@MainActivity` 这种类标签，而 `launch` 的 lambda 里 `this` 是 CoroutineScope ——
        // 先捕获接收者，后面的 Context 用法就没有歧义
        val activity = this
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
                controller.setMediaItem(playerMediaItem(uri, title))
                controller.prepare()
                controller.play()
                playerInstance = controller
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
internal fun MainActivity.playerMediaItem(uri: android.net.Uri, title: String): androidx.media3.common.MediaItem =
        mediaItemFor(uri).buildUpon()
            .setMediaId(uri.toString())
            .setMediaMetadata(
                androidx.media3.common.MediaMetadata.Builder()
                    .setTitle(title)
                    .build(),
            )
            .build()

    /**
     * 退出播放页：存回播放进度 → 复位方向与系统栏 → 释放播放器。
     *
     * ⚠ **释放必须等表面交回去**：先把 `appDestination` 落回首页让组合拆掉 `PlayerView`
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
            // ⚠ **不能**用 `withFrameNanos`：它要求协程上下文里有 MonotonicFrameClock，而
            // `lifecycleScope` 没有 —— 会抛 IllegalStateException，现象就是「从播放页返回直接退出 app」
            // （真机报障，第 9/15/19 三条同源）。改用主线程消息队列推一帧：场景要求只是「等组合先跑完
            // 这一帧的拆解（PlayerView.onRelease 里 pv.player = null）」，与帧时钟无关。
            mainHandler.post {
                runCatching {
                    player.stop()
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
            controller.release()
        }
    }
