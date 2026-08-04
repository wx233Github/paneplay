package com.example.videocompare.analysis

object FrameCaptureMessage {
    fun forResult(saved: Boolean): String = if (saved) {
        "参考帧已保存到相册 VideoCompare"
    } else {
        "保存参考帧失败，请确认视频可读取后重试"
    }
}
