package com.guanlan.compare.analysis

import android.graphics.Bitmap

/**
 * 两帧对齐结果：统一尺寸后的两帧 + 是否发生重采样。
 *
 * [resampleNote] 为空 = 两帧原生尺寸一致、未做任何缩放；非空 = 已重采样，文案带上方向、尺寸与
 * 手法名——查看页面的人和事后翻证据的人都据此判断「这张图能不能当像素证据」。
 */
data class AlignedFrames(
    val reference: Bitmap,
    val target: Bitmap,
    val resampleNote: String?,
    /**
     * 因宽高比不同而留边的那一帧，其**内容**宽高比（即该帧缩放前的比例）；null = 没有留边。
     *
     * 留边只为「两帧落在同一像素网格」（差异图/热力图/叠加要逐像素对上）；并排显示时按内容画幅摆放
     * 才能把黑边裁掉（2026-10-02 用户报障「上下的黑边不裁剪掉吗」），所以这个数必须传出去——
     * 位图上看不出来（留边区就是黑的，和画面本来就有的黑边分不开，靠扫像素猜不可靠）。
     */
    val paddedContentAspect: Float? = null,
    /** 留边的是参考帧（true）还是目标帧（false）；仅 [paddedContentAspect] 非空时有意义。 */
    val paddedSideIsReference: Boolean = true,
)

/** 升采样用哪种手法，见 [FrameAlignment.plan] 的策略。 */
enum class AlignFilter(val label: String) {
    /** Media3 官方 `LanczosResample`，在抽帧管线内完成（GPU）。 */
    LANCZOS(FrameResampler.LANCZOS_LABEL),

    /** `Bitmap.createScaledBitmap(filter = true)`（CPU）。 */
    BILINEAR(FrameResampler.BILINEAR_LABEL),
}

/**
 * 对齐计划（纯数据，供 `FrameAlignmentTest` 离线判定）。
 *
 * @param upscaleReference true = 被放大的是参考帧（参考分辨率更低）；false = 被放大的是目标帧
 */
data class AlignPlan(
    val upscaleReference: Boolean,
    val width: Int,
    val height: Int,
    val filter: AlignFilter,
)

object FrameAlignment {
    /**
     * 决定朝哪边对齐、用哪种升采样手法。纯函数，无副作用。
     *
     * 策略（2026-10-01 用户拍板）：
     * - 朝**高分辨率**那一路对齐，**禁止降采样**——把 4K 目标压回 1080p 会把要判的超分细节直接
     *   抹掉（旧实现恒定把目标缩到参考尺寸，正是这个缺陷）。依据：Netflix VMAF FAQ「把低分辨率那路
     *   升采样到高分辨率」、NTIRE 超分评测在超分输出分辨率下与 HR ground truth 比较。
     * - 被放大的是**参考** → Lanczos：标准答案更清楚不吃亏。
     * - 被放大的是**目标** → 双线性：待检验的那一路不注入新振铃，免得把插值痕迹判成算法伪影。
     *   ffmpeg 的 psnr/ssim 滤镜硬要求两路同尺寸，所以「先缩放再比」是行业流程，不是「尺寸不同就不比」。
     *
     * @return null = 两帧原生同尺寸，无需任何缩放
     */
    fun plan(referenceWidth: Int, referenceHeight: Int, targetWidth: Int, targetHeight: Int): AlignPlan? {
        if (referenceWidth == targetWidth && referenceHeight == targetHeight) return null
        val referencePixels = referenceWidth.toLong() * referenceHeight
        val targetPixels = targetWidth.toLong() * targetHeight
        return if (targetPixels > referencePixels) {
            AlignPlan(
                upscaleReference = true,
                width = targetWidth,
                height = targetHeight,
                filter = AlignFilter.LANCZOS,
            )
        } else {
            AlignPlan(
                upscaleReference = false,
                width = referenceWidth,
                height = referenceHeight,
                filter = AlignFilter.BILINEAR,
            )
        }
    }

    /**
     * CPU 双线性对齐路径：目标被放大时的正路，也是 Lanczos 不可用、或官方缩放结果尺寸不符时的回落。
     */
    fun align(reference: Bitmap, target: Bitmap): AlignedFrames {
        val plan = plan(reference.width, reference.height, target.width, target.height)
            ?: return AlignedFrames(reference, target, resampleNote = null)
        return if (plan.upscaleReference) {
            val scaled = FrameResampler.scale(reference, plan.width, plan.height)
            AlignedFrames(
                reference = scaled.bitmap,
                target = target,
                resampleNote = note("参考帧", reference.width, reference.height, plan, scaled.filterLabel, scaled.padded),
                paddedContentAspect = reference.contentAspectIfPadded(scaled.padded),
                paddedSideIsReference = true,
            )
        } else {
            val scaled = FrameResampler.scale(target, plan.width, plan.height)
            AlignedFrames(
                reference = reference,
                target = scaled.bitmap,
                resampleNote = note("目标帧", target.width, target.height, plan, scaled.filterLabel, scaled.padded),
                paddedContentAspect = target.contentAspectIfPadded(scaled.padded),
                paddedSideIsReference = false,
            )
        }
    }

    /** 只有真留边时才需要额外告诉调用方「内容画幅」；没留边时位图比例就是内容比例。 */
    private fun Bitmap.contentAspectIfPadded(padded: Boolean): Float? =
        if (padded) width.toFloat() / height.coerceAtLeast(1) else null

    /**
     * 统一文案：谁被放大、从多大到多大、用什么手法（宽高比不一致时补一句「留边」）。
     * 界面与导出证据共用，禁止各调用点自己拼一串。
     */
    fun note(
        subject: String,
        fromWidth: Int,
        fromHeight: Int,
        plan: AlignPlan,
        filterLabel: String,
        padded: Boolean = false,
    ): String = buildString {
        append("$subject ${fromWidth}×${fromHeight} → ${plan.width}×${plan.height}（${filterLabel}升采样")
        if (padded) append("，宽高比不同已留边")
        append("）")
    }
}
