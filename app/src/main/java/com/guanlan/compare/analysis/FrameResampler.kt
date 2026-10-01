package com.guanlan.compare.analysis

import android.graphics.Bitmap

/** 缩放结果 + **实际**用到的滤波器名（回落时文案据实显示，不谎报）。 */
data class ResampledBitmap(
    val bitmap: Bitmap,
    /** 面向用户与证据的滤波器名；界面与导出只读这里，禁止各调用点自己写死。 */
    val filterLabel: String,
)

/**
 * 帧缩放唯一入口（对齐两帧尺寸时都经过这里）。
 *
 * **现状（2026-10-01）**：本文件只提供 CPU 双线性路径（`Bitmap.createScaledBitmap(filter = true)`，
 * Android 官方文档明确其就是 bilinear filtering）。
 *
 * **更锐的放大不在这里**：走 Media3 官方 `LanczosResample`（`FramePairExtractor` 把它挂到
 * `FrameExtractor.Builder.setEffects`，由抽帧管线在 GPU 内完成）。为什么不自己写 AGSL `RuntimeShader`：
 * 本机 Robolectric 编译不了 AGSL、离线无法验证着色器正确性（画面偏移/过冲这类错看不出来，本项目
 * 液态玻璃已有同类先例）。方向分工（参考被放大用 Lanczos、目标被放大用双线性）见 [FrameAlignment.plan]。
 *
 * 调用方必须传**升采样**目标尺寸：降采样会把要判的细节直接抹掉（见 [FrameAlignment.align]）。
 */
object FrameResampler {
    fun scale(source: Bitmap, width: Int, height: Int): ResampledBitmap = ResampledBitmap(
        bitmap = Bitmap.createScaledBitmap(source, width, height, true),
        filterLabel = BILINEAR_LABEL,
    )

    /** 双线性显示名（唯一真源）。 */
    const val BILINEAR_LABEL: String = "双线性"

    /**
     * Lanczos 显示名（唯一真源）。由 Media3 官方 `LanczosResample` 在**抽帧管线内**完成
     * （`FramePairExtractor` 把它挂到 `FrameExtractor.Builder.setEffects`），不是本文件的 CPU 路径。
     */
    const val LANCZOS_LABEL: String = "Lanczos"
}
