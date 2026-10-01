package com.guanlan.compare.feedback

enum class OperationFeedback(
    val progress: String,
    val success: String,
    val failure: String,
    val cancelled: String = "",
) {
    OBSERVATION(
        progress = "正在保存观察…",
        success = "观察图已保存到相册 Pictures/VideoCompare",
        failure = "保存观察失败，可能是设备内存不足",
    ),
}
