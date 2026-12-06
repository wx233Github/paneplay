package com.paneplay.feature.player

import android.content.Intent
import android.os.Bundle
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlaybackException
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.paneplay.buildExoPlayer
import com.paneplay.diagnostics.RuntimeLog
import com.paneplay.playback.DecoderMode
import com.paneplay.playback.VideoDynamicRange

/**
 * 单视频**后台播放**服务（用户需求 R19）。
 *
 * ## 为什么播放器必须住在这里
 * 后台播放的本质是「界面没了还在放」。播放器若归 Activity 所有，用户切走或系统回收 Activity 时
 * 播放就断了；只有把播放器放进 `MediaSessionService`（前台服务）才能既继续播、又有系统媒体通知
 * 与锁屏控制。界面侧改连 `MediaController`，拿到的是同一个播放器的遥控器。
 *
 * ## 只服务「单视频播放页」
 * 工作区那 2~4 路播放器**不搬**：它们与 `PlaybackCoordinator` 的逻辑时间轴、表面注册表、
 * 会话存档强耦合（`AGENTS.md` §3 的「Focus 重构边界」明写播放器与同步核心保留）。
 * 两套播放路径本来就互斥（`AppDestination` 只会是其中之一）。
 *
 * ## 播放器配置必须与界面同源
 * 走 [`buildExoPlayer`]（全项目唯一实现）。这里曾是最容易出「只修一处」的地方：
 * 界面那条 BUFFERING 的 OOM 路径修了，服务这条若自己建一个播放器就还挂着老参数。
 */
class PlaybackService : MediaSessionService() {
    private var player: ExoPlayer? = null
    private var session: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        val exo = createPlayer(decoderModeProvider())
        player = exo
        session = MediaSession.Builder(this, exo)
            .setCallback(filterCallback)
            // 点通知回到本应用（用户报障：通知点不动、没有回 App 的入口）。
            // 单例 + Immutable：媒体会话的会话活动必须是稳定实例，每次新 PendingIntent 会让
            // 系统通知里的点击目标失效（API 31+ 还强制要求显式 mutability）。
            .setSessionActivity(openAppIntent())
            .build()
    }

    /**
     * 按给定解码档位新建一台播放器，并把它配置成「后台播放」需要的样子。
     *
     * 抽出来是因为**失败重试要重建一台**（见 [retryWithSoftwareDecoder]），两处配置必须逐字一致：
     * 少配一条（音频焦点/唤醒锁/噪声处理）会让重试后的播放行为与正常播放不一样。
     */
    private fun createPlayer(mode: DecoderMode, preferFfmpegAudio: Boolean = false): ExoPlayer {
        val exo = buildExoPlayer(
            this, mode,
            diagnosticsTag = "single",
            preferFfmpegAudio = preferFfmpegAudio || mode.softwareOnly,
        )
        // 音频焦点交给系统（切走/来电时自动让路）。工作区那几路**不设**：它们的音量由
        // `PlaybackCoordinator.applyAudioSelection` 统一管，抢焦点会让多路各自被暂停。
        exo.setAudioAttributes(AudioAttributes.DEFAULT, /* handleAudioFocus= */ true)
        // 息屏继续解码：不给唤醒锁时 CPU 进休眠会掐断后台播放（这也是 media3-session 清单里
        // 那条 WAKE_LOCK 的用途 —— 声明了就要真的用上，否则它只是个多余的能力声明）。
        exo.setWakeMode(C.WAKE_MODE_LOCAL)
        // 耳机拔出/蓝牙断开即暂停：这也是「让路」的一部分 —— 设备切换时不该继续大声外放
        exo.setHandleAudioBecomingNoisy(true)
        exo.addListener(hardwareFailureListener)
        return exo
    }

    /**
     * 硬解失败后自动换软解重播的监听器。
     *
     * ## 为什么必须在服务侧做
     * 界面拿到的是 `MediaController`，没有 `setRenderersFactory` 这类 API —— 只有持有真播放器
     * 的地方能重建它。界面侧那条 `onPlayerError` 只打日志（`player:single error=…`），拿不到
     * 「换一台再试」的能力。
     *
     * ## 判据与上限
     * 只认 [isHardwareVideoDecoderError]（渲染器级 + 视频轨 + 解码失败/初始化失败），
     * 且同一支媒体只重试**一次**（`softwareRetriedFor`）—— 软解也解不动的文件不能无限重建，
     * 那会变成「播放器反复自杀」。
     */
    private val hardwareFailureListener = object : Player.Listener {
        override fun onPlayerError(error: PlaybackException) {
            // 不能在播放器**自己的回调里**释放它（media3 明确要求 listener 回调期间不得 release
            // 该实例，否则可能落到已释放的内部状态上）。重试是「换一台播放器」，含释放旧的一台，
            // 故投递到下一轮主线程消息再执行。
            mainHandler.post { retryWithSoftwareDecoder(error) }
        }
    }

    private val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())

    /** 已经因为硬解失败而换过软解的媒体项（按 mediaId 记账，同一支只重试一次）。 */
    private val softwareRetriedFor = mutableSetOf<String>()

    /**
     * 判断这条错误是不是「硬解不支持这个文件」。
     *
     * 2026-11-17 的 4K 黑屏日志是典型样本：`MediaCodecVideoRenderer error … format_supported=NO_EXCEEDS_CAPABILITIES`
     * → `ERROR_CODE_DECODING_FAILED`。这类错误的共同点是**渲染器级**（`type == TYPE_RENDERER`）
     * 且作用在视频轨上；把它与「文件损坏」「网络/IO 错误」区分开，否则会对不可恢复的错误反复重试。
     */
    private fun isHardwareVideoDecoderError(error: PlaybackException): Boolean {
        if (error.errorCode != PlaybackException.ERROR_CODE_DECODING_FAILED &&
            error.errorCode != PlaybackException.ERROR_CODE_DECODER_INIT_FAILED
        ) {
            return false
        }
        val cause = error.cause
        if (cause !is ExoPlaybackException) return false
        if (cause.type != ExoPlaybackException.TYPE_RENDERER) return false
        val mime = cause.rendererFormat?.sampleMimeType ?: return false
        return mime.startsWith("video/")
    }

    /**
     * 用「仅软解」档重建播放器并让会话接管它。
     *
     * 顺序不能颠倒：先把媒体项与位置搬到新播放器，再 `session.setPlayer`，最后释放旧的 ——
     * 反序会让会话短暂指向一台已释放的播放器（通知/锁屏控件会拿到空状态）。
     */
    private fun retryWithSoftwareDecoder(error: PlaybackException) {
        if (!isHardwareVideoDecoderError(error)) return
        val old = player ?: return
        val mediaId = old.currentMediaItem?.mediaId.orEmpty()
        if (!softwareRetriedFor.add(mediaId)) return
        RuntimeLog.log("dec:retry-software mediaId=$mediaId error=${error.errorCodeName}")

        val replacement = try {
            createPlayer(DecoderMode.SOFTWARE)
        } catch (t: Throwable) {
            // 软解档重建若抛异常（如解组件分配失败），不能让它从 mainHandler 的 Runnable 里炸到主线程。
            // 保持原播放器不动、记录日志；softwareRetriedFor 已记过该 mediaId，不会陷入重试风暴（评审 P3-7）。
            RuntimeLog.log("dec:retry-software createPlayer failed: ${t.javaClass.simpleName} ${t.message}")
            return
        }
        val position = old.currentPosition
        val playWhenReady = old.playWhenReady
        // 把整条媒体项列表搬过去（单视频页通常只有一项，但按列表搬不会在将来出错）
        val items = ArrayList<MediaItem>()
        repeat(old.mediaItemCount) { items += old.getMediaItemAt(it) }
        replacement.setMediaItems(items, old.currentMediaItemIndex, position)
        replacement.playWhenReady = playWhenReady
        replacement.prepare()

        player = replacement
        session?.setPlayer(replacement)
        // 滤镜是「播放中即时生效」的状态，换播放器后要重新挂一次，否则重试成功但滤镜丢了
        lastFilterSettings?.let { replacement.setVideoEffects(VideoFilterEffects.build(it)) }
        old.removeListener(hardwareFailureListener)
        old.release()
    }

    /**
     * 滤镜命令的会话回调。
     *
     * ## 为什么效果链只能在**这里**挂
     * 播放页拿到的是 `MediaController`（`Player` 接口），而 `setVideoEffects` 是 `ExoPlayer`
     * 独有的 API —— 界面侧根本没有可调用的对象。所以界面只负责**发参数**，由持有真播放器的
     * 服务把效果链挂上去。
     *
     * ## 为什么用自定义命令而不是静态字段
     * 解码方式那种「连接前一次性配置」可以放静态字段；滤镜要**播放中即时生效**，
     * 静态字段没有「变了」这个事件。自定义命令是官方为此准备的通路，且能把参数带过去。
     */
    private val filterCallback = object : MediaSession.Callback {
        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): MediaSession.ConnectionResult = MediaSession.ConnectionResult.AcceptedResultBuilder(session)
            // **在默认集合之上**加我们这一条（整份替换会把默认会话命令也砍掉）
            .setAvailableSessionCommands(
                MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon()
                    .add(filterCommand())
                    .build(),
            )
            .setAvailablePlayerCommands(MediaSession.ConnectionResult.DEFAULT_PLAYER_COMMANDS)
            .build()

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle,
        ): ListenableFuture<SessionResult> {
            if (customCommand.customAction == FILTER_ACTION) {
                applyFilter(
                    settings = VideoFilterSettings.decode(args.getString(ARG_FILTER)),
                    dynamicRange = args.getString(ARG_RANGE)?.let {
                        runCatching { VideoDynamicRange.valueOf(it) }.getOrNull()
                    },
                )
            } else {
                RuntimeLog.log("filter:unknown-command action=${customCommand.customAction}")
            }
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }
    }

    /**
     * 上一次是否**真的挂过**效果链。
     *
     * 没挂过就一个 API 都别调 —— 「摘掉效果」也得调 `setVideoEffects`，而那个调用本身就会走到
     * 视频渲染器（见 [filterEffectsAllowed] 的 KDoc），对 DV/HDR 内容就是接进 GL 合成的开关。
     */
    private var filterAttached = false

    /**
     * 上一次**真正挂上**的滤镜参数。
     *
     * 换播放器重试（[retryWithSoftwareDecoder]）后要按它重新挂一次 —— 只记一个 `filterAttached`
     * 布尔不够：重建出来的播放器上没有任何效果链，不补这一步就会出现「软解成功但滤镜没了」。
     */
    private var lastFilterSettings: VideoFilterSettings? = null

    /**
     * 按 [filterEffectsAllowed] 决定挂/摘。
     *
     * 范围由**宿主**随命令带过来（它开播前就读到了 `dynamicRange`），服务侧再用**当前**视频轨的
     * 色彩信息复判一次 —— 因为命令是在 `prepare` 之前发的，那时 `player.videoFormat` 还是 null。
     */
    private fun applyFilter(settings: VideoFilterSettings, dynamicRange: VideoDynamicRange?) {
        val exo = player ?: return
        val allowed = filterEffectsAllowed(settings, dynamicRange, exo.videoFormat)
        if (!allowed && !filterAttached) return
        exo.setVideoEffects(if (allowed) VideoFilterEffects.build(settings) else emptyList())
        filterAttached = allowed
        lastFilterSettings = if (allowed) settings else null
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    /**
     * 点媒体通知的落地意图。
     *
     * 刻意**只指向 `MainActivity`、不携带任何播放页参数**：播放页的播放器与入参是进程内的，
     * 进程被杀后没有可复原的目标（`AppDestination.PLAYER` 本来就排除在 instance state 恢复之外），
     * 所以这里保证的是「回到 App」，具体落到哪一页交给宿主的既有导航逻辑。
     */
    private fun openAppIntent(): android.app.PendingIntent {
        val intent = Intent(this, com.paneplay.MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return android.app.PendingIntent.getActivity(
            this,
            0,
            intent,
            android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    /**
     * 用户从最近任务里划掉整个 App 时：
     * - 正在播 → 继续播（这正是后台播放的意义，通知与锁屏控制仍在）；
     * - 没在播 → 收掉服务（否则会留一个空通知）。
     */
    override fun onTaskRemoved(rootIntent: Intent?) {
        val current = player
        if (current == null || !current.playWhenReady) {
            stopSelf()
        }
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        // 顺序不可颠倒：先解绑会话再释放播放器（会话持有 player 引用，反序会让通知回调落到已释放对象）
        session?.release()
        session = null
        player?.release()
        player = null
        super.onDestroy()
    }

    private fun decoderModeProvider(): DecoderMode = decoderMode

    companion object {
        /**
         * 解码方式由**界面侧**在连接前写入（它是设置项，存在 Activity 级偏好里）。
         *
         * 为什么不让服务自己读偏好：`Activity.getPreferences()` 用的是 `getLocalClassName()`
         * （≈「MainActivity」），服务端复刻这个名字等于把**实现细节**当契约 ——
         * 改个 Activity 类名就静默换回默认解码方式，而且没有任何编译或运行时提示。
         * 同一进程内一次性配置，故用静态字段即可（不跨进程、不跨重启）。
         */
        @Volatile
        internal var decoderMode: DecoderMode = DecoderMode.HARDWARE

        /**
         * 滤镜命令的动作名。**带包名**：自定义动作是全局字符串，裸名（如 `"filter"`）会与
         * 其它应用的命令撞名，而撞名时系统只会静默不投递。
         */
        internal const val FILTER_ACTION = "com.paneplay.action.SET_VIDEO_FILTER"

        internal const val ARG_FILTER = "filter"

        /** 随命令带过来的动态范围（`VideoDynamicRange` 的 name；读不到就是 null）。 */
        internal const val ARG_RANGE = "range"

        internal fun filterCommand(): SessionCommand = SessionCommand(FILTER_ACTION, Bundle.EMPTY)

        internal fun filterArgs(settings: VideoFilterSettings, dynamicRange: VideoDynamicRange?): Bundle =
            Bundle().apply {
                putString(ARG_FILTER, settings.encode())
                // 开播前读到的动态范围随命令一起带过去：服务侧发命令时还没 prepare，
                // `player.videoFormat` 是 null，只靠轨道自查会把 DV 漏过去
                putString(ARG_RANGE, dynamicRange?.name)
            }

        /** 供界面侧读取：本服务的组件名（构造 `SessionToken` 用）。 */
        internal fun sessionComponent(context: android.content.Context) =
            android.content.ComponentName(context, PlaybackService::class.java)
    }
}
