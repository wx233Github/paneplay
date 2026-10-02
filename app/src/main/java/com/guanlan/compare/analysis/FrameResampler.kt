package com.guanlan.compare.analysis

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import kotlin.math.abs
import kotlin.math.roundToInt

/** 缩放结果 + **实际**用到的滤波器名（回落时文案据实显示，不谎报）+ 是否留边。 */
data class ResampledBitmap(
    val bitmap: Bitmap,
    /** 面向用户与证据的滤波器名；界面与导出只读这里，禁止各调用点自己写死。 */
    val filterLabel: String,
    /** true = 源与目标宽高比不一致，已等比缩放并**留边**（没有拉伸像素）。 */
    val padded: Boolean,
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
    /** 宽高比容差：小于它视为同比例，直接按目标尺寸缩放（不引入无谓留边）。 */
    private const val ASPECT_EPSILON = 0.01f

    /**
     * 缩放到 [width]×[height]。
     *
     * 宽高比不一致时**等比缩放 + 居中留边**，🚫 不做非等比拉伸——拉伸是"把两路的几何差异伪装成
     * 算法差异"（真机报障 2026-10-01：16:9 参考帧被拉成 9:16 的目标尺寸，人脸整体变形）。
     */
    fun scale(source: Bitmap, width: Int, height: Int): ResampledBitmap {
        val sourceAspect = source.width.toFloat() / source.height.coerceAtLeast(1)
        val targetAspect = width.toFloat() / height.coerceAtLeast(1)
        if (abs(sourceAspect - targetAspect) <= ASPECT_EPSILON) {
            return ResampledBitmap(
                bitmap = Bitmap.createScaledBitmap(source, width, height, true),
                filterLabel = BILINEAR_LABEL,
                padded = false,
            )
        }
        val fitWidth: Int
        val fitHeight: Int
        if (sourceAspect > targetAspect) {
            fitWidth = width
            fitHeight = (width / sourceAspect).roundToInt().coerceIn(1, height)
        } else {
            fitHeight = height
            fitWidth = (height * sourceAspect).roundToInt().coerceIn(1, width)
        }
        val fitted = Bitmap.createScaledBitmap(source, fitWidth, fitHeight, true)
        val canvasBitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        Canvas(canvasBitmap).apply {
            drawColor(Color.BLACK)
            drawBitmap(fitted, (width - fitWidth) / 2f, (height - fitHeight) / 2f, null)
        }
        return ResampledBitmap(bitmap = canvasBitmap, filterLabel = BILINEAR_LABEL, padded = true)
    }

    /** 双线性显示名（唯一真源）。 */
    const val BILINEAR_LABEL: String = "双线性"

    /**
     * Lanczos 显示名（唯一真源）。由 Media3 官方 `LanczosResample` 在**抽帧管线内**完成
     * （`FramePairExtractor` 把它挂到 `FrameExtractor.Builder.setEffects`），不是本文件的 CPU 路径。
     */
    const val LANCZOS_LABEL: String = "Lanczos"
}
