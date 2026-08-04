package com.example.videocompare.analysis

import org.junit.Assert.assertEquals
import org.junit.Test

class FrameCaptureMessageTest {
    @Test
    fun successMessageNamesTheDestinationFolder() {
        assertEquals("参考帧已保存到相册 VideoCompare", FrameCaptureMessage.forResult(true))
    }

    @Test
    fun failureMessageExplainsThatNoImageWasWritten() {
        assertEquals("保存参考帧失败，请确认视频可读取后重试", FrameCaptureMessage.forResult(false))
    }
}
