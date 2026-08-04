package com.example.videocompare.feedback

enum class OperationFeedback(
    val progress: String,
    val success: String,
    val failure: String,
    val cancelled: String = "",
) {
    REFERENCE_FRAME(
        progress = "正在保存参考帧…",
        success = "参考帧已保存到相册 Pictures/VideoCompare",
        failure = "保存参考帧失败，请确认视频文件仍可读取",
    ),
    DIFFERENCE_FRAME(
        progress = "正在生成差异图…",
        success = "差异图已保存到相册 Pictures/VideoCompare",
        failure = "生成差异图失败，请检查分辨率与对齐模式",
    ),
    ANALYSIS(
        progress = "正在分析当前帧…",
        success = "当前帧分析完成",
        failure = "当前帧分析失败",
    ),
    OBSERVATION(
        progress = "正在保存观察…",
        success = "观察图已保存到相册 Pictures/VideoCompare",
        failure = "保存观察失败，可能是设备内存不足",
    ),
}
