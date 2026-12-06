package com.paneplay.playback

import com.paneplay.functionBody
import com.paneplay.hasSnippet
import com.paneplay.stripComments
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * FFmpeg 软解兜底的接线门。
 *
 * ## 为什么要门
 * 这条链路有几处**编译能过、行为却全错**的地方：
 * - 视频与字幕都要挂，但**字幕必须换成 libass**（`FfmpegTextRenderer` + `NextTextRenderer`）：
 *   2026-11-17 用户确认续做 libass，ASS 的定位/动画要还原只能靠它；漏装或只装一半会静默回退。
 * - 硬解渲染器必须先铺、FFmpeg 追加在后（插到最前会让所有文件都走软解，多路同框直接卡死）；
 * - 「仅硬解」档不挂 FFmpeg 视频（挂了就等于把「硬解不行就别播」退化成「自动」）；
 * - 字幕解复用必须**关掉文本轨转码**并换 `SubtitleMatroskaExtractor`，否则拿不到原始 ASS。
 *
 * 这些都只能靠读源码判定（接线是否传参、是否换了正确的工厂），且都能用一次「改一行」反向验证。
 */
class FfmpegFallbackWiringTest {
    private val factory = stripComments(
        File("src/main/java/com/paneplay/playback/FfmpegVideoRenderersFactory.kt").readText(),
    )
    private val decoderMode = stripComments(
        File("src/main/java/com/paneplay/playback/DecoderMode.kt").readText(),
    )
    private val service = stripComments(
        File("src/main/java/com/paneplay/feature/player/PlaybackService.kt").readText(),
    )
    private val players = stripComments(
        File("src/main/java/com/paneplay/MainActivityPlayers.kt").readText(),
    )
    private val subtitleExtractors = stripComments(
        File("src/main/java/com/paneplay/media/ts/DolbyVisionSubtitleExtractorsFactory.kt").readText(),
    )

    @Test
    fun theFactoryWiresBothVideoAndTextRenderers() {
        assertTrue(
            "必须覆写 buildVideoRenderers：这是唯一能挂上 FFmpeg 视频解码器的位置",
            factory.hasSnippet("override fun buildVideoRenderers("),
        )
        assertTrue(
            "必须覆写 buildTextRenderers：字幕改走 libass（用户 2026-11-17 确认续做）",
            factory.hasSnippet("override fun buildTextRenderers("),
        )
        val textBody = functionBody(factory, "buildTextRenderers")
        assertTrue(
            "字幕渲染器表必须含 FfmpegTextRenderer（libass 逐帧渲染 ASS）",
            textBody.hasSnippet("FfmpegTextRenderer("),
        )
        assertTrue(
            "字幕渲染器表必须含 NextTextRenderer（兜住纯文本字幕）",
            textBody.hasSnippet("NextTextRenderer("),
        )
        // 允许覆写 buildAudioRenderers 挂 FFmpeg 音频（2026-12-05 用户拍板：为救「AAC 音轨卡死」
        // 的文件，音频必要时可走 FFmpeg）。但真破音根因是「自建 AudioSink / 套 AudioProcessor 重做
        // 音频管线」，故这里锁死：必须复用入参 audioSink、不得自建 AudioSink / 套 AudioProcessor、
        // 纠偏改速仍走应用层（不得开 AudioTrack 原生变速）。
        val audioBody = functionBody(factory, "buildAudioRenderers")
        assertTrue(
            "音频 FFmpeg 渲染器必须复用入参 audioSink（不得自建 AudioSink，否则倍速破音复现）",
            audioBody.hasSnippet("FfmpegAudioRenderer(eventHandler, eventListener, audioSink)"),
        )
        assertFalse(
            "不得在工厂里自建 AudioSink / 套 AudioProcessor（会重做音频管线导致倍速破音）",
            audioBody.hasSnippet("DefaultAudioSink(") || audioBody.hasSnippet("AudioProcessor"),
        )
        assertTrue(
            "纠偏改速仍必须走应用层（不得开启 AudioTrack 原生变速）",
            decoderMode.hasSnippet("setEnableAudioOutputPlaybackParameters(false)"),
        )
    }

    @Test
    fun theFactoryForwardsViewportToLibass() {
        assertTrue(
            "必须覆写 createRenderers 做视口透传：ASS 尺寸/定位依赖 MSG_SET_VIEWPORT",
            factory.hasSnippet("override fun createRenderers("),
        )
        val body = functionBody(factory, "createRenderers")
        assertTrue(
            "createRenderers 必须筛出所有 FfmpegTextRenderer 并用转发壳包裹文本渲染器",
            body.hasSnippet("filterIsInstance<FfmpegTextRenderer>") && body.hasSnippet("TextViewportForwarder("),
        )
        assertTrue(
            "转发壳必须按视口消息 id（TEXT_VIEWPORT_MESSAGE=14，即 nextlib 内部的 MSG_SET_VIEWPORT）转发给所有 FfmpegTextRenderer",
            factory.hasSnippet("messageType == TEXT_VIEWPORT_MESSAGE") && factory.hasSnippet("ffmpegTexts.forEach"),
        )
    }

    @Test
    fun ffmpegIsAppendedAfterTheHardwareRenderers() {
        val body = functionBody(factory, "buildVideoRenderers")
        val superCall = body.indexOf("super.buildVideoRenderers(")
        val addCall = body.indexOf("out.add(")
        assertTrue("必须先调 super 铺原生（硬解 + 系统软解）", superCall >= 0)
        assertTrue("必须把 FFmpeg 渲染器 add 进 out", addCall >= 0)
        assertTrue(
            "FFmpeg 必须**追加**在原生渲染器之后：DefaultTrackSelector 按表序挑第一个支持者，" +
                "插到最前会让所有文件都走软解（4 路同框直接卡死）。实际顺序 super=$superCall add=$addCall",
            superCall < addCall,
        )
        assertTrue(
            "add 必须是单参形式（追加），不得用 out.add(index, renderer) 插队",
            body.hasSnippet("out.add(\n") || body.hasSnippet("out.add(") && !body.hasSnippet("out.add(0,"),
        )
    }

    @Test
    fun theHardwareOnlyModeDoesNotGetFfmpeg() {
        assertTrue(
            "工厂的开关必须直接绑在 allowsSoftware 上：「仅硬解」档语义就是硬解不行就别播",
            decoderMode.hasSnippet("FfmpegVideoRenderersFactory(") &&
                decoderMode.hasSnippet("allowFfmpegVideo = mode.allowsSoftware"),
        )
        assertTrue(
            "工厂里开关关掉时必须提前 return（不能只是不 add 却仍加载 native）",
            factory.hasSnippet("if (!allowFfmpegVideo) return"),
        )
    }

    @Test
    fun theServiceRetriesOnceWithSoftwareAfterHardwareFailure() {
        assertTrue(
            "服务必须在 onPlayerError 里判「硬解不支持」并换软解重播 —— 界面拿的是 MediaController，" +
                "没有 setRenderersFactory，这条只能服务侧做",
            service.hasSnippet("override fun onPlayerError(error: PlaybackException)"),
        )
        assertTrue(
            "重试必须重建播放器并交给会话接管（MediaSession.setPlayer）",
            service.hasSnippet("createPlayer(DecoderMode.SOFTWARE)") && service.hasSnippet("session?.setPlayer(replacement)"),
        )
        assertTrue(
            "同一支媒体只许重试一次：软解也解不动的文件不能无限重建播放器",
            service.hasSnippet("softwareRetriedFor.add(mediaId)") && service.hasSnippet("if (!softwareRetriedFor.add(mediaId)) return"),
        )
        assertTrue(
            "判据必须限定渲染器级 + 视频轨：否则文件损坏/IO 错误也会被当成「硬解不支持」反复重试",
            service.hasSnippet("ExoPlaybackException.TYPE_RENDERER") && service.hasSnippet("mime.startsWith(\"video/\")"),
        )
        assertTrue(
            "释放顺序：先换会话再释放旧播放器，反序会让通知/锁屏拿到一台已释放的播放器",
            service.indexOf("session?.setPlayer(replacement)") < service.indexOf("old.release()"),
        )
    }

    @Test
    fun thePlaybackUsesSubtitleAwareExtractorWhenFfmpegAvailable() {
        assertTrue(
            "native FFmpeg 可用时必须用 DolbyVisionSubtitleExtractorsFactory（不转码、换 SubtitleMatroskaExtractor），" +
                "否则 ASS 被转成纯文本 Cue，libass 拿不到原始样本",
            players.hasSnippet("DolbyVisionSubtitleExtractorsFactory(TS_TIMESTAMP_SEARCH_BYTES)"),
        )
        assertTrue(
            "native 不可用时必须回退 DolbyVisionExtractorsFactory（配原生 TextRenderer，用转码后的 Cue）",
            players.hasSnippet("DolbyVisionExtractorsFactory(TS_TIMESTAMP_SEARCH_BYTES)"),
        )
        assertTrue(
            "分支判据必须是 ffmpegLibraryAvailable()（内部 runCatching 兜 native 装载的 UnsatisfiedLinkError）",
            players.hasSnippet("if (ffmpegLibraryAvailable())"),
        )
        assertTrue(
            "字幕工厂必须显式关掉文本轨转码",
            subtitleExtractors.hasSnippet("experimentalSetTextTrackTranscodingEnabled(false)"),
        )
        assertTrue(
            "字幕工厂必须把 TS 仍走杜比视界感知（替换 TsExtractor）",
            subtitleExtractors.hasSnippet("is TsExtractor") && subtitleExtractors.hasSnippet("DolbyVisionTsPayloadReaderFactory()"),
        )
    }
}
