package com.paneplay.playback

import androidx.media3.common.Format
import androidx.media3.common.Tracks
import androidx.media3.exoplayer.DecoderReuseEvaluation
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import com.paneplay.diagnostics.RuntimeLog

/**
 * 解码链路的运行期读数（2026-11-16 起）。
 *
 * 为什么要有：用户报「4K MKV 进了播放页但黑屏」时，日志里只有位置采样，没有任何一条能区分
 * 「解码器拒绝了这条流」/「数据读不出来」/「解码成功但没有出帧」。这三类在界面上完全一样（黑屏），
 * 只能靠解码器级的回调分辨：`onVideoDecoderInitialized` 有没有来、`onRenderedFirstFrame` 有没有来、
 * `Tracks` 里视频轨的 `getTrackSupport` 是什么值。
 *
 * 读数全部走 [RuntimeLog]，一次播放只产生个位数行，不影响帧率。
 */
internal fun ExoPlayer.attachDecoderDiagnostics(tag: String) {
    addAnalyticsListener(object : AnalyticsListener {
        override fun onVideoInputFormatChanged(
            eventTime: AnalyticsListener.EventTime,
            format: Format,
            decoderReuseEvaluation: DecoderReuseEvaluation?,
        ) {
            RuntimeLog.log(
                "dec:$tag video-fmt mime=${format.sampleMimeType} codecs=${format.codecs} " +
                    "size=${format.width}x${format.height} fps=${format.frameRate} " +
                    "transfer=${format.colorInfo?.colorTransfer}",
            )
        }

        override fun onVideoDecoderInitialized(
            eventTime: AnalyticsListener.EventTime,
            decoderName: String,
            initializedTimestampMs: Long,
            initializationDurationMs: Long,
        ) {
            RuntimeLog.log("dec:$tag video-init name=$decoderName initMs=$initializationDurationMs")
        }

        override fun onVideoDecoderReleased(eventTime: AnalyticsListener.EventTime, decoderName: String) {
            RuntimeLog.log("dec:$tag video-released name=$decoderName")
        }

        override fun onRenderedFirstFrame(
            eventTime: AnalyticsListener.EventTime,
            output: Any,
            renderTimeMs: Long,
        ) {
            RuntimeLog.log("dec:$tag first-frame renderMs=$renderTimeMs")
        }

        override fun onAudioInputFormatChanged(
            eventTime: AnalyticsListener.EventTime,
            format: Format,
            decoderReuseEvaluation: DecoderReuseEvaluation?,
        ) {
            RuntimeLog.log(
                "dec:$tag audio-fmt mime=${format.sampleMimeType} codecs=${format.codecs} " +
                    "ch=${format.channelCount} sr=${format.sampleRate}",
            )
        }

        override fun onAudioDecoderInitialized(
            eventTime: AnalyticsListener.EventTime,
            decoderName: String,
            initializedTimestampMs: Long,
            initializationDurationMs: Long,
        ) {
            RuntimeLog.log("dec:$tag audio-init name=$decoderName initMs=$initializationDurationMs")
        }
    })
}

/**
 * 把 `Tracks` 摘要成一行（轨道类型 / 是否选中 / 支持度 / 编码参数）。
 *
 * [Tracks.Group.getTrackSupport] 是判「这条流本机到底能不能解」的唯一可靠读数：
 * `C.FORMAT_HANDLED` = 有解码器接得住；`C.FORMAT_UNSUPPORTED_TYPE` / `..._SUBTYPE`
 * = 没有解码器或参数不受支持 —— 黑屏时看这一位就知道该往解码器查还是往数据源查。
 */
internal fun logTracks(tag: String, tracks: Tracks) {
    if (tracks.isEmpty()) {
        RuntimeLog.log("dec:$tag tracks empty")
        return
    }
    val summary = buildString {
        tracks.groups.forEachIndexed { groupIndex, group ->
            append(" [#").append(groupIndex).append(" type=").append(group.getType())
            append(" selected=").append(group.isSelected())
            for (trackIndex in 0 until group.length) {
                val format = group.getTrackFormat(trackIndex)
                append(" {t").append(trackIndex)
                append(" support=").append(group.getTrackSupport(trackIndex))
                append(" mime=").append(format.sampleMimeType)
                append(" codecs=").append(format.codecs)
                if (format.width > 0) append(" ").append(format.width).append("x").append(format.height)
                append("}")
            }
            append("]")
        }
    }
    RuntimeLog.log("dec:$tag tracks$summary")
}
