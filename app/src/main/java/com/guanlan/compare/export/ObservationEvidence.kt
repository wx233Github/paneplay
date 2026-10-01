package com.guanlan.compare.export

/** 观察证据头部/界面共用的文案构造：复合 PNG 与检查页只写「有没有被重采样」这一行事实。 */
object ObservationEvidenceMetadata {
    /**
     * 证据头部/界面共用的缩放说明行：重采样过就照抄 [resampleNote]（含方向、尺寸与滤波器名），
     * 没重采样就如实写「两帧同为 W×H，未缩放」。
     *
     * 复合 PNG 不含原始码流，这一行是看图的人判断「这张图能不能当像素证据」的唯一依据；
     * [width]/[height] 取配对帧（= 合成时的帧尺寸），不是被降采样后的导出图尺寸。
     */
    fun resampleLine(resampleNote: String?, width: Int, height: Int): String =
        resampleNote ?: "两帧同为 ${width}×${height}，未缩放"

    /**
     * 证据头部。原 `roiLabel` 参数与 `ROI：` 行已删（2026-10-01）：ROI 框选入口随检查页收窄移除，
     * 框永远是空的，写一行恒缺省的标注只会在看图时误导（`resampleLine` 与其余头部规则不变）。
     */
    fun summary(
        positionMs: Long,
        referenceLabel: String,
        compareLabel: String,
        mode: String,
        resampleNote: String?,
        frameWidth: Int,
        frameHeight: Int,
        performanceLabel: String? = null,
        decoderLabel: String? = null,
    ): String = buildString {
        append("REF：$referenceLabel\n")
        append("CMP：$compareLabel\n")
        append("时间：${positionMs}ms\n")
        append("检查：$mode\n")
        decoderLabel?.let { append("解码：$it\n") }
        performanceLabel?.let { append("性能：$it\n") }
        append(resampleLine(resampleNote, frameWidth, frameHeight))
    }
}
