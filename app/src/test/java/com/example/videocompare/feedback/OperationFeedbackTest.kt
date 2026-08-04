package com.example.videocompare.feedback

import org.junit.Assert.assertEquals
import org.junit.Test

class OperationFeedbackTest {
    @Test
    fun savingReferenceFrameHasDistinctProgressAndSuccessMessages() {
        assertEquals("正在保存参考帧…", OperationFeedback.REFERENCE_FRAME.progress)
        assertEquals("参考帧已保存到相册 Pictures/VideoCompare", OperationFeedback.REFERENCE_FRAME.success)
    }

}
