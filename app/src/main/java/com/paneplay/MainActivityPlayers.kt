package com.paneplay

import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import android.provider.OpenableColumns
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.video.VideoFrameMetadataListener
import androidx.media3.extractor.ExtractorsFactory
import com.paneplay.diagnostics.RuntimeLog
import com.paneplay.media.TsDolbyVisionProbe
import com.paneplay.media.VideoContainerMime
import com.paneplay.media.VideoMetadataReader
import com.paneplay.media.ts.DolbyVisionExtractorsFactory
import com.paneplay.media.ts.DolbyVisionSubtitleExtractorsFactory
import com.paneplay.playback.DecoderInfo
import com.paneplay.playback.DecoderMode
import com.paneplay.playback.Media3PlayerController
import com.paneplay.playback.PlaybackCoordinator
import com.paneplay.playback.PlaybackPerformanceTracker
import com.paneplay.playback.PlaybackTelemetry
import com.paneplay.playback.ReloadRestorePolicy
import com.paneplay.playback.VideoDynamicRange
import com.paneplay.playback.attachDecoderDiagnostics
import com.paneplay.playback.videoRenderersFactory
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * MainActivity 的播放器构建与生命周期职责（原 MainActivity.kt 内的成员函数，逐字搬迁）：
 * 播放器创建与缓冲配置、解码方式切换后的整体重建、单路重载与换源、
 * 播放器监听挂载、媒体项构造与 URI 查询缓存（显示名 / resolver MIME）。
 *
 * 状态所有权仍在 MainActivity：这里只放行为，字段与状态机不搬家。
 *
 * 与逐字搬迁的三处必要偏差（仅此三处，行为不变）：
 * 1. 顶层扩展函数不在 Context 继承链里，`applyDecoderMode` 里的裸 `MODE_PRIVATE`
 *    必须写成 `android.content.Context.MODE_PRIVATE`（值相同）。
 * 2. `replaceSingleVideo` 内层 lambda 里的 `this@MainActivity` 改为 `this@replaceSingleVideo`
 *    ——顶层扩展函数没有 `MainActivity` 标签，两者指向同一个实例（与
 *    MainActivityExport.kt 的 `this@saveObservation` 同一套路）。
 * 3. 原来在 MainActivity 类内引用的私有常量/字段，随搬家放宽为 `internal`
 *    （见 MainActivity.kt 内同名声明）。
 */

/**
 * 显示名缓存上限。显示名是**不变**的（与 URI 一对一），缓存与 `videoMetadata` 同寿命；
 * 上限只是防守，条数等于导入过的视频数。
 */
private val DISPLAY_NAME_CACHE_MAX = 256

/** 单路持续缓冲多久才算「该路自己跟不上」（原 MainActivity 私有 companion 常量，随监听器一并搬迁）。 */
private const val STALL_THRESHOLD_MS = 1_500L

/**
 * MPEG-TS 时长扫描窗口（字节）。
 *
 * media3 算 TS 时长的方式是「扫文件尾部取最后一个 PCR、再扫头部取第一个 PCR，两者相减」，
 * 且**只扫有限字节**。默认窗口 600 包 × 188 字节 ≈ 110 KB，对 4K 高码率 TS 太小 ——
 * PCR 扫不到时时长就是 TIME_UNSET，进度条取到 0（拖动量恒为 0 毫秒，等于拖不动）。
 * 6851 包这个值来自 androidx/media issue #1796 的实测：同一类 4K 大文件要这么大才够。
 *
 * 代价：算时长期间要缓冲这么多字节，4 路同时 prepare 的峰值约为 4 × 该窗口。
 */
private const val TS_TIMESTAMP_SEARCH_BYTES = 6851 * 188

/**
 * nextlib FFmpeg native 库是否可用（装载失败、ABI 被裁剪、包被裁剪时为 false）。
 *
 * 播放的「视频软解兜底」与「libass 字幕」都依赖它；不可用时两条路都必须退回 media3 原生实现，
 * 否则要么拿原始 ASS 喂给原生渲染器解析失败，要么视频渲染器构造直接抛异常。用 `runCatching`
 * 兜住 native 装载期的 `UnsatisfiedLinkError`（它是 `Error`，不继承 `Exception`）。
 */
private fun ffmpegLibraryAvailable(): Boolean =
    runCatching { io.github.anilbeesetti.nextlib.media3ext.ffdecoder.FfmpegLibrary.isAvailable() }
        .getOrDefault(false)

/**
 * 该路是否被判定为杜比视界。判定来自两处：系统元数据解析（MP4 的 dvcC/dvvC 配置盒），
 * 或 TS 的 PMT 描述符探测（`media/TsDolbyVisionProbe.kt`）。
 */
internal fun MainActivity.isDolbyVisionSource(index: Int): Boolean =
    selectedUris.getOrNull(index)?.let {
        videoMetadata[it.toString()]?.dynamicRange == VideoDynamicRange.DOLBY_VISION
    } == true

/** 当前选中的路里是否存在杜比视界路（决定是否需要按 DV 重建播放器）。 */
internal fun MainActivity.hasDolbyVisionSource(): Boolean =
    selectedUris.indices.any { isDolbyVisionSource(it) }

/**
 * 这一路是否需要「把杜比视界解码器排在 HEVC 之前」的兜底。
 *
 * 主路径已不依赖它：`media/ts/DolbyVisionH265Reader.java` 读到 PMT 的 `0xB0` 描述符后，会把
 * Format 的样本 mime 直接标成 `video/dolby-vision`，ExoPlayer 于是走与 MP4 完全相同的选择
 * 路径（mime 不一致的候选解码器会被丢弃，所以「标对 mime」才是关键）。
 *
 * 这里只覆盖「探到了 DOVI 信令、但解析器没能标上 mime」的残余情形：只有 registration
 * 描述符时（规范里 profile/level 只写在 `0xB0` 里，构造不出 DV 配置），Format 仍是
 * `video/hevc`，此时这层把 DV 解码器排前。**优先而非替换**：设备没有 DV 解码器时自动回退到
 * 原顺序，不会把本来能播的流变成不能播。
 */
internal fun MainActivity.dolbyVisionHintFor(index: Int): Boolean {
    if (!isDolbyVisionSource(index)) return false
    val uri = selectedUris.getOrNull(index) ?: return false
    return TsDolbyVisionProbe.cachedSignal(uri) != null
}

/**
 * 返回 `players` 中**已被 `release()`** 的下标（槽位复用前必须换掉的实例）。
 *
 * 为什么不能靠 `mediaItemCount == 0` 判「这槽还没挂过媒体」：`ExoPlayer.release()`
 * **不清 timeline**，`mediaItemCount` 仍是旧值（1.11.1 实测：release 前后都是 1）。
 * 于是「删除一路 → 撤回窗口过期（真正 release）→ 点加号补路」时，被复用的槽位
 * 会因判据恒 false 而**静默跳过挂载**，新视频永不加载（画面空白）。
 *
 * 单独抽成纯函数：判据本身可直测，不依赖整页装配。
 */
internal fun releasedPlayerSlots(players: List<ExoPlayer>): List<Int> =
    players.indices.filter { players[it].isReleased }

/**
 * 全项目 ExoPlayer 构造的**唯一实现**。
 *
 * 为什么必须唯一：这里的参数大多是「配错就崩或倒退」的 —— 缓冲不分档（见下方长注释里的 OOM 路径）、
 * TS 的杜比视界信令只在 PMT 里、显示器帧率跟随必须关。复制一份的结果是**只修了其中一处**：
 * 工作区那条路的 OOM 修好了，后台播放服务那条路还挂着 max=50s。
 *
 * 从 `MainActivity.createExoPlayer` 原样搬出来，唯一改动是把 `this` 换成 `context` ——
 * 后台服务没有 Activity，但它必须拿到与界面**逐字段相同**的播放器配置。
 */
internal fun buildExoPlayer(
    context: android.content.Context,
    decoderMode: DecoderMode,
    dolbyVisionHint: Boolean = false,
    diagnosticsTag: String = "ws",
    preferFfmpegAudio: Boolean = false,
): ExoPlayer {
    // 缓冲：min 10s / max 10s，**不按分辨率或长按态分档**。
    //
    // 为什么不分档：LoadControl 在 ExoPlayer.Builder 时定型、之后不可更换。首次启动时
    // `onCreate` 先建播放器（`videoMetadata` 还空着，元数据在 loadVideos 协程里异步读），
    // 所以「启动 → 播放 → 长按 4x」这条**真机崩溃路径**上判定恒为 false，保守档 10s/10s
    // 从来没生效过（只有切解码方式/换源触发的重建才可能命中，行为还不一致）。
    //
    // 而 max=50s 在倍速下会放大成灾：media3 `DefaultLoadControl.shouldContinueLoading`
    // 在 `playbackSpeed > 1` 时做 `minBufferUs = min(minBufferUs × speed, maxBufferUs)`，
    // 4x 配 max=50s 就是**朝 40s 播放量加载**（4K 15Mbps ≈ 75MB/路），两路叠加把
    // 512MB 堆顶满 → OOM（栈落在 `AsynchronousMediaCodecCallback.flush`，崩点只是
    // 「下一个倒霉的分配处」）。且 `prioritizeTimeOverSizeThresholds = true` 使
    // 这一支**完全绕过 targetBufferBytes 字节上限**，16MB 的字节约束在这个分支不生效。
    // max 收到 10s 后 4x 只加载 10s（≈19MB/路），字节上限也不再被绕过。
    //
    // 分寸：10s 缓冲对本地文件回放足够（要观察的是同步与画质，不是抗网络抖动），
    // 4K 的瓶颈本就是解码墙（3168×1440 实测 2.3fps），深缓冲无收益。
    val loadControl = DefaultLoadControl.Builder()
        .setBufferDurationsMs(10_000, 10_000, 1_000, 5_000)
        .setTargetBufferBytes(16 * 1024 * 1024)
        .setPrioritizeTimeOverSizeThresholds(true)
        .build()
    // 多路加载检查间隔调小：默认 1MB 的检查粒度在并发加载时反应迟钝，官方建议降到 KB 级
    val dataSourceFactory = DefaultDataSource.Factory(context)
    // 解复用器：TS 走「杜比视界感知」的工厂（见 media/ts/ 三个类），其余容器由官方
    // DefaultExtractorsFactory 原样产出。
    //
    // 为什么所有路都用它、而不是只给杜比视界路：DV 信令在 PMT 里，只有解复用那一刻才读得到；
    // 这个工厂对没有 0xB0 描述符的流行为与官方完全一致（逐字委托），装了等于没装，
    // 但省掉了「按探测结果分叉两条解析路径」的复杂度 —— 而且即使外部探测漏了，
    // 解析器自己也能认出 DV。
    //
    // 参数是 TS 时长扫描窗口（同 setTsExtractorTimestampSearchBytes）：默认 110 KB 对 4K 大文件
    // 不够，PCR 扫不到时时长就是未知、进度条拖不动，见 TS_TIMESTAMP_SEARCH_BYTES。
    //
    // 字幕/ASS：官方 DefaultExtractorsFactory 默认把 ASS 转码成纯文本 Cue，libass 就拿不到原始
    // 样本；而 FfmpegTextRenderer（见 FfmpegVideoRenderersFactory）需要原始 ASS。所以在 native
    // FFmpeg 可用时，换成 DolbyVisionSubtitleExtractorsFactory —— 它同时保留 MKV 内嵌字体、
    // 输出原始 ASS，并把 TS 仍走「杜比视界感知」。native 不可用时（此时字幕渲染器也回退原生
    // TextRenderer）沿用 DolbyVisionExtractorsFactory，用转码后的 Cue，行为与改造前一致。
    val extractorsFactory: ExtractorsFactory = if (ffmpegLibraryAvailable()) {
        DolbyVisionSubtitleExtractorsFactory(TS_TIMESTAMP_SEARCH_BYTES)
    } else {
        DolbyVisionExtractorsFactory(TS_TIMESTAMP_SEARCH_BYTES)
    }
    // 判定为杜比视界的那一路额外把 DV 解码器排在 HEVC 之前（见 videoRenderersFactory 的 KDoc）：
    // 正常路径下 Format 已是 video/dolby-vision、媒体解复用器自己就选对，这层只是兜底。
    val mediaSourceFactory = ProgressiveMediaSource.Factory(dataSourceFactory, extractorsFactory)
        .setContinueLoadingCheckIntervalBytes(32 * 1024)
    val player = ExoPlayer.Builder(context)
        // 关闭「显示器帧率跟随视频帧率」：media3 自 1.3 起默认开启帧率匹配，播放期会经
        // Surface.setFrameRate(fps×速度, FIXED_SOURCE) 把整屏刷新率钉到视频帧率。本项目
        // 4 路源帧率各异（24/25/27/30fps）、各自独立下发，最后一个写入者胜出 → 整个 App
        // （含全部 Compose 滑动/动画）被拖动到 24~30Hz，观感即「与手机刷新率不匹配」。
        // 比对工具要的是四路同拍呈现 + UI 跟手，不要显示器帧率匹配。
        .setVideoChangeFrameRateStrategy(C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_OFF)
        .setLoadControl(loadControl)
        .setMediaSourceFactory(mediaSourceFactory)
        .setRenderersFactory(
            videoRenderersFactory(context, decoderMode, dolbyVisionHint, preferFfmpegAudio),
        )
        .build()
    // 解码链路读数：黑屏时靠这几行区分「解码器拒绝」/「没出帧」/「数据读不出来」（见 DecoderDiagnostics）
    player.attachDecoderDiagnostics(diagnosticsTag)
    return player
}

/**
 * 工作区各路的构造入口：沿用全局 [MainActivity.decoderMode] 构建播放器。
 *
 * 音频与视频解耦在 [videoRenderersFactory] 内完成：允许软件解码的档（自动、仅软解）音频优先走
 * FFmpeg —— 这条 AVC 文件的 AAC 音轨会让 `MediaCodecAudioRenderer` 永远不就绪、整盘卡死，
 * 而同一文件「硬件视频 + FFmpeg 音频」能正常出画出声（见 DecoderMode 注释与 2026-12-05 日志）。
 */
internal fun MainActivity.createExoPlayer(index: Int, dolbyVisionHint: Boolean = false): ExoPlayer {
    return buildExoPlayer(this, decoderMode, dolbyVisionHint)
}

/** 切换解码方式：持久化偏好，并立即按新模式重建播放器（decoder 选择不可热替换）。 */
internal fun MainActivity.applyDecoderMode(mode: DecoderMode) {
    if (mode == decoderMode) return
    decoderMode = mode
    getPreferences(android.content.Context.MODE_PRIVATE).edit().putString(DecoderMode.PREF_KEY, mode.prefValue).apply()
    rebuildAllPlayers(rebuildNotice = "已切换${mode.label}，正在重新加载")
}

/**
 * 释放并重建全部播放器（全新 codec + surface），保留观察状态并恢复位置。
 * 用途：解码方式切换；方向变化后主动重建（SurfaceView 旋转黑屏的唯一可靠解，
 * 用户日志实证：转向后新表面不渲染、playerState 正常，重绑反而引爆 codec ERROR）。
 */
internal fun MainActivity.rebuildAllPlayers(
    rebuildNotice: String? = null,
    reloadVideos: Boolean = true,
) {
    val resumePosition = logicalPositionMs
    val detachedPositions = selectedUris.indices
        .map { "video-$it" }
        .filter { coordinator.isSourceDetached(it) }
        .associateWith { coordinator.sourcePositionMs(it) }
    coordinator.pauseAll()
    seekPreviewCache.clearAndRecycle()
    playerRoster.rebuildAll(4) { index -> createExoPlayer(index, dolbyVisionHintFor(index)) }
    playerRoster.coordinator = PlaybackCoordinator(
        players.mapIndexed { index, player ->
            Media3PlayerController("video-$index", player)
        }
    ) { message ->
        RuntimeLog.log("coord: $message")
    }
    attachPlayerListeners()
    if (reloadVideos && selectedUris.size >= 2) {
        // 工作区切换：保留观察状态（标记/ROI/偏移/角色/分析目标），仅重建播放器重载当前视频
        resetPerSourceRuntime(detachedPositions)
        players.forEachIndexed { index, player ->
            selectedUris.getOrNull(index)?.let { uri ->
                runCatching {
                    player.setMediaItem(
                        mediaItemFor(uri),
                        startPositionFor(index, resumePosition, detachedPositions),
                    )
                    player.prepare()
                }.onFailure { crashReporter.record("decoder:reload-video-$index ${it.stackTraceToString()}") }
            }
        }
        rebuildNotice?.let { statusMessage = it }
        restorePositionAfterReload(resumePosition, detachedPositions)
    }
    RuntimeLog.log("players:rebuildAll done pos=$resumePosition")
}

/**
 * 播放器整批重建 / 会话切换后，把「每路运行态」归零并重新推到新播器上。
 *
 * 顺序是本函数的全部意义，四步都得按这个次序：
 * 1. 清四张表（就绪 / 缓冲起点 / 降级 / 渲染统计）——旧播放器已停，留着就是脏读数；
 * 2. 明确「本拍还没发播放命令」；
 * 3. 重算可播集合（换了内容或解码方式后，杜比视界路的可播性可能变），再推活跃集；
 * 4. 恢复各路的独立播放状态（音量/静音/速度）——必须早于 `setMediaItem`，
 *    否则新播放器会先用默认参数起播，用户听到一瞬间满音量。
 */
internal fun MainActivity.resetPerSourceRuntime(detachedPositions: Map<String, Long>) {
    readyStates.clear()
    bufferStartsAtMs.clear()
    clearDegraded()
    renderTrackers.clear()
    playCommandIssued = false
    refreshPlayableSources()
    restorePerSourcePlaybackState(detachedPositions)
}

internal fun MainActivity.reloadSource(videoId: String) {
    val index = videoId.substringAfterLast('-').toIntOrNull() ?: return
    if (index !in players.indices || index !in selectedUris.indices) return
    // 统一恢复链：先清错误态与降级集合，重载后由 READY 回调重新纳入就绪集合
    setDegraded(videoId, false)
    playbackTelemetry.remove(videoId)
    readyStates[videoId] = false
    bufferStartsAtMs.remove(videoId)
    // 重载前记住该路位置：原先 reload 不记账，重载后播放器回到 0——
    // 参考路归零会把逻辑位置拖回 0（表现为"参考路重载后从头播放"），
    // 非参考路则被纠偏按逻辑轴 reseek 拉回（表现为"缓冲很久"）。两者同一根因。
    val resumeAtMs = players[index].currentPosition
    val wasPlaying = players[index].isPlaying
    runCatching {
        val player = players[index]
        player.stop()
        player.setMediaItem(mediaItemFor(selectedUris[index]), resumeAtMs)
        player.prepare()
    }.onFailure { crashReporter.record("reload-video-$index ${it.stackTraceToString()}") }
    // 等该路自己 READY 后 seek 回原位（只动这一路，不触发全体 seek）：
    // 复用 rebuildAllPlayers 的"等就绪再回写"思路，但作用域限本路
    lifecycleScope.launch {
        val startedAt = SystemClock.elapsedRealtime()
        while (true) {
            val elapsed = SystemClock.elapsedRealtime() - startedAt
            if (ReloadRestorePolicy.shouldRestore(players[index].playbackState, elapsed)) {
                players[index].seekTo(ReloadRestorePolicy.targetPositionMs(resumeAtMs, players[index].duration))
                if (wasPlaying) players[index].play() else players[index].pause()
                RuntimeLog.log("reload:seekTo src=$videoId pos=$resumeAtMs")
                return@launch
            }
            if (elapsed > ReloadRestorePolicy.TIMEOUT_MS) break
            delay(ReloadRestorePolicy.POLL_MS)
        }
        RuntimeLog.log("reload:seekTo timeout src=$videoId pos=$resumeAtMs")
    }
    statusMessage = "第 ${index + 1} 路已重新加载（回到 ${resumeAtMs / 1000}s）"
}

internal fun MainActivity.replaceSingleVideo(index: Int, newUri: Uri) {
    if (index !in selectedUris.indices) return
    clearInspectionEvidence()
    val resumePosition = logicalPositionMs
    val detachedPositions = selectedUris.indices
        .map { "video-$it" }
        .filter { coordinator.isSourceDetached(it) }
        .associateWith { coordinator.sourcePositionMs(it) }
    val oldUri = selectedUris.getOrNull(index)
    runCatching {
        contentResolver.takePersistableUriPermission(newUri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }.onFailure { crashReporter.record("uri:persist-replace ${it.javaClass.simpleName}") }
    lifecycleScope.launch {
        val meta = withContext(kotlinx.coroutines.Dispatchers.IO) {
            VideoMetadataReader.read(this@replaceSingleVideo, newUri)
        }
        if (meta != null) videoMetadata[newUri.toString()] = meta
        if (oldUri != null && oldUri != newUri) videoMetadata.remove(oldUri.toString())
        selectedUris[index] = newUri
        coordinator.pauseAll()
        seekPreviewCache.clearAndRecycle()
        playerRoster.rebuildAll(4) { index -> createExoPlayer(index, dolbyVisionHintFor(index)) }
        playerRoster.coordinator = PlaybackCoordinator(
            players.mapIndexed { i, player ->
                Media3PlayerController("video-$i", player)
            }
        ) { message ->
            RuntimeLog.log("coord: $message")
        }
        attachPlayerListeners()
        resetPerSourceRuntime(detachedPositions)
        players.forEachIndexed { i, player ->
            val u = selectedUris.getOrNull(i)
            if (u != null) {
                runCatching {
                    player.setMediaItem(mediaItemFor(u), startPositionFor(i, resumePosition, detachedPositions))
                    player.prepare()
                }.onFailure { crashReporter.record("replace:reload-video-$i ${it.stackTraceToString()}") }
            }
        }
        statusMessage = "第 ${index + 1} 路已替换（保留角色与偏移）"
        restorePositionAfterReload(resumePosition, detachedPositions)
        saveSession()
    }
}

internal fun MainActivity.attachPlayerListeners() {
    players.forEachIndexed { index, player ->
        val sourceId = "video-$index"
        renderTrackers[sourceId] = PlaybackPerformanceTracker()
        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                if (isSeeking) return
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                // 附带当前变速/缓存态：区分「解码墙 vs 多路 AudioTrack 写回压」（G17 缓冲振荡判定）
                val srcIndex = sourceId.substringAfterLast('-').toIntOrNull()
                val srcSpeed = srcIndex?.let { players.getOrNull(it)?.playbackParameters?.speed } ?: 0f
                RuntimeLog.log(
                    "player:$sourceId state=$playbackState speed=${"%.1f".format(srcSpeed)}"
                )
                crashReporter.record("player:$sourceId state=$playbackState")
                readyStates[sourceId] = playbackState == Player.STATE_READY
                if (playbackState == Player.STATE_READY && allActiveSourcesReady()) {
                    mediaPreparationPending = false
                }
                if (playbackState == Player.STATE_READY || playbackState == Player.STATE_ENDED) {
                    val bufferingStartedAt = bufferStartsAtMs.remove(sourceId)
                    if (bufferingStartedAt != null) {
                        // 一次缓冲结束：累计次数与时长（仅真实播放缓冲，seek 对齐期不含）
                        val duration = (SystemClock.elapsedRealtime() - bufferingStartedAt).coerceAtLeast(0L)
                        // 显式缓冲结束日志：spinner=本次是否真被用户看到转圈（与 BufferingIndicatorPolicy 同源），附加解码上下文
                        RuntimeLog.log(
                            "buffer:end src=$sourceId dur=${duration}ms spinner=${spinnerVisible()} ${decCtx(sourceId)}",
                        )
                    }
                    // 码率：每次 READY（含 ENDED 重看期间）若还没算过就按文件字节×8000/时长算一次，
                    // 覆盖容器 `KEY_BIT_RATE` 声明固定值。此 listener 已被证实在实机稳定触发（buffer 日志同源）。
                    if (liveBitrateBps[sourceId] == null && sourceId !in bitrateInFlight) {
                        computeBitrateAtReady(sourceId, player)
                    }
                } else if (playbackState == Player.STATE_BUFFERING) {
                    bufferStartsAtMs.getOrPut(sourceId) { SystemClock.elapsedRealtime() }
                    // 显式缓冲开始日志：与 onPlaybackStateChanged 同帧判定，spinner=转圈、seekAligned=seek 对齐期；附解码上下文
                    RuntimeLog.log(
                        "buffer:start src=$sourceId spinner=${spinnerVisible()} seekAligned=$isSeeking ${decCtx(sourceId)}",
                    )
                }
                val sustainedBuffer = playbackState == Player.STATE_BUFFERING &&
                    userWantsPlaying &&
                    !isSeeking &&
                    !coordinator.hasPendingSeek &&
                    (SystemClock.elapsedRealtime() - (bufferStartsAtMs[sourceId] ?: Long.MAX_VALUE)) >= STALL_THRESHOLD_MS &&
                    activePlayers.any { it !== player && it.isPlaying }
                if (sustainedBuffer) {
                    if (sourceId != referenceSource) {
                        setDegraded(sourceId, true)
                    }
                }
                if (playbackState == Player.STATE_READY && userWantsPlaying) {
                    setDegraded(sourceId, false)
                    if (!playCommandIssued &&
                        allActiveSourcesReady() &&
                        com.paneplay.settings.AutoPlayPreference.onOpen
                    ) {
                        playCommandIssued = true
                        coordinator.playAt(logicalPositionMs, SystemClock.elapsedRealtime())
                    } else if (
                        playCommandIssued &&
                        !player.isPlaying &&
                        !coordinator.hasPendingSeek &&
                        !coordinator.isSeekResumePending
                    ) {
                        // 仅在非 seek 对齐期才单路重入：seek 后各路就绪时间不同，若先就绪的路
                        // 用 playSource 去追“此刻逻辑位置”（移动目标）会反复 seek → 转圈。
                        // seek 对齐期统一由位置循环在全部就绪后 playAt。
                        coordinator.playSource(sourceId, logicalPositionMs, SystemClock.elapsedRealtime())
                    }
                }
                refreshReferenceTimeline()
                updatePlaybackState(sourceId, playbackState == Player.STATE_BUFFERING, null)
                if (playbackState == Player.STATE_ENDED && selectedUris.size >= 2) {
                    if (autoReplay) {
                        // 自动重播：播完回到片头（按路节流，防多路连续 ENDED 互吞触发）。
                        // 异步档/独立路：每路播完各自回开头重播（长短不一互不等待，不误转 detached）；
                        // 同步档：同步集合全部非独立路都 ENDED 才整体回开头重播
                        val now2 = SystemClock.elapsedRealtime()
                        if (now2 - (lastAutoReplayAtMs[sourceId] ?: 0L) > 800L) {
                            lastAutoReplayAtMs[sourceId] = now2
                            if (allSourcesAsync || coordinator.isSourceDetached(sourceId)) {
                                coordinator.replaySource(sourceId, now2)
                            } else {
                                // 基数用活跃身份（隐藏/已删除的槽不参与「同步集合全部播完」判定）
                                val syncAllEnded = activeIdentities.all { i ->
                                    coordinator.isSourceDetached("video-$i") ||
                                        players.getOrNull(i)?.playbackState == Player.STATE_ENDED
                                }
                                if (syncAllEnded) {
                                    userWantsPlaying = true
                                    isPlaying = true
                                    seek(0L, resume = true)
                                }
                            }
                        }
                    } else {
                        // 重置播放态：否则 tile/工具栏播放键的 toggle 取反基于过期
                        // isPlaying=true，第一次点击走暂停分支表现为「无法重播」
                        val allEnded = activePlayers.all { it.playbackState == Player.STATE_ENDED }
                        if (allEnded) {
                            userWantsPlaying = false
                            isPlaying = false
                        }
                    }
                }
            }

            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                RuntimeLog.log("player:$sourceId error=${error.errorCodeName} ${error.message}")
                crashReporter.record("player:$sourceId error=${error.message}")
                readyStates[sourceId] = false
                mediaPreparationPending = false
                if (sourceId != referenceSource) {
                    setDegraded(sourceId, true)
                }
                updatePlaybackState(sourceId, false, error.message ?: "解码失败")
            }
        })
        player.setVideoFrameMetadataListener(
            VideoFrameMetadataListener { _, _, _, _ ->
                renderTrackers[sourceId]?.record(SystemClock.elapsedRealtime())
            }
        )
        // 说明：换 surface 后 ExoPlayer 会把当前帧重新渲染一遍，上面的逐帧元数据回调
        // 随之触发 → 返回预测的「等工作区出帧」门控就用它作信号（时刻统一 elapsedRealtime）
        player.addAnalyticsListener(object : AnalyticsListener {
            override fun onDroppedVideoFrames(
                eventTime: AnalyticsListener.EventTime,
                droppedFrames: Int,
                elapsedMs: Long,
            ) {
                renderTrackers[sourceId]?.setDroppedFrames(droppedFrames.toLong())
            }

            /**
             * 音频欠载（破音的直接证据）：AudioTrack 没拿到足够 PCM 就会重复/丢弃采样，
             * 听感即咔哒或破音。多路高码率（4K HDR）下解码挤占 CPU 时最容易发生。
             * 这个回调是**直接读数**——有没有欠载、多久一次，不再靠推测；
             * 若长时间不出现该行，说明破音来自参数变更时的音频管线排空（见 applyDriftSpeed）。
             */
            override fun onAudioUnderrun(
                eventTime: AnalyticsListener.EventTime,
                bufferSize: Int,
                bufferSizeMs: Long,
                elapsedSinceLastFeedMs: Long,
            ) {
                audioUnderruns += 1
                RuntimeLog.log(
                    "audio:underrun src=$sourceId n=$audioUnderruns " +
                        "buffer=${bufferSizeMs}ms sinceFeed=${elapsedSinceLastFeedMs}ms",
                )
            }

            override fun onVideoDecoderInitialized(
                eventTime: AnalyticsListener.EventTime,
                decoderName: String,
                decoderInitializationDurationMs: Long,
            ) {
                val current = playbackTelemetry[sourceId] ?: PlaybackTelemetry()
                playbackTelemetry[sourceId] = current.copy(
                    decoderName = decoderName,
                    isHardwareDecoder = DecoderInfo.isHardware(decoderName),
                )
            }

            /**
             * 容器解析出的真实视频格式。
             *
             * 元数据路径（系统 `MediaExtractor`）与播放器路径（ExoPlayer）是两套独立实现，
             * DV/HDR 判定只吃前者时，`.ts` 这类容器会整条失效（真机：DV 读不出 → 按 SDR 播 → 偏色）。
             * 这条读数回答「播放器自己认成了什么」，是判断「改用播放器判定」是否可行的唯一依据。
             */
            override fun onVideoInputFormatChanged(
                eventTime: AnalyticsListener.EventTime,
                format: androidx.media3.common.Format,
                decoderReuseEvaluation: androidx.media3.exoplayer.DecoderReuseEvaluation?,
            ) {
                val color = format.colorInfo
                // csd 读数：杜比视界解码器按 AOSP HDR 文档要求「接受 Dolby 定义的 codec-specific
                // data（含 profile/level）」。两路 csd 规模不同就说明 TS 缺这份配置，与 RPU 丢失
                // 是两种不同的病，必须靠读数区分而不是猜。
                val csdTotal = format.initializationData.sumOf { it.size }
                RuntimeLog.log(
                    "video:format src=$sourceId mime=${format.sampleMimeType} codecs=${format.codecs} " +
                        "size=${format.width}x${format.height} transfer=${color?.colorTransfer} " +
                        "space=${color?.colorSpace} hdrStatic=${color?.hdrStaticInfo != null} " +
                        "csd=${format.initializationData.size}件/${csdTotal}B",
                )
            }
        })
    }
}

internal fun MainActivity.mediaItemFor(uri: Uri): MediaItem {
    val name = displayNameFor(uri)
    val mimeType = VideoContainerMime.preferFor(name, resolverMimeFor(uri))
    return MediaItem.Builder()
        .setUri(uri)
        .apply { mimeType?.let(::setMimeType) }
        .build()
}

internal fun MainActivity.isVideoUri(uri: Uri): Boolean {
    val name = displayNameFor(uri)
    val resolverMime = resolverMimeFor(uri)
    return VideoContainerMime.fromFileName(name) != null || resolverMime?.startsWith("video/") == true
}

/**
 * 预热：在 `withContext(Dispatchers.IO)` 里调，把两次 binder 往返都挪出主线程。
 *
 * 两个事实一起预热是有意的——只预热一个，`mediaItemFor` 里剩下的那次仍是主线程往返。
 */
internal fun MainActivity.warmUriQueries(uris: List<Uri>) {
    uris.forEach { uri ->
        displayNameFor(uri)
        resolverMimeFor(uri)
    }
}

/** 上限只是防守：条数等于导入过的视频数，正常远低于此。 */
internal fun MainActivity.displayNameFor(uri: Uri): String? {
    val key = uri.toString()
    // 用 containsKey 而不是「查出来是 null 就重查」：显示名**允许**为 null
    // （`uri.lastPathSegment` 也可能是 null），那样写等于 null 永远不进缓存、
    // 每次调用照旧一次 binder 查询，缓存形同虚设。
    synchronized(displayNameCache) {
        if (displayNameCache.containsKey(key)) return displayNameCache[key]
    }
    val name = queryDisplayName(uri)
    if (displayNameCache.size > DISPLAY_NAME_CACHE_MAX) displayNameCache.clear()
    displayNameCache[key] = name
    return name
}

/** [displayNameFor] 的同款缓存，对 `ContentResolver.getType`（另一次 binder 往返）。 */
internal fun MainActivity.resolverMimeFor(uri: Uri): String? {
    val key = uri.toString()
    synchronized(resolverMimeCache) {
        if (resolverMimeCache.containsKey(key)) return resolverMimeCache[key]
    }
    val mime = runCatching { contentResolver.getType(uri) }.getOrNull()
    if (resolverMimeCache.size > DISPLAY_NAME_CACHE_MAX) resolverMimeCache.clear()
    resolverMimeCache[key] = mime
    return mime
}

internal fun MainActivity.queryDisplayName(uri: Uri): String? = runCatching {
    contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) cursor.getString(0) else null
    }
}.getOrNull() ?: uri.lastPathSegment
