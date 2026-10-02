package com.guanlan.compare.analysis

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.effect.LanczosResample
import androidx.media3.inspector.frame.FrameExtractor

/**
 * 冻结帧对比对：参考帧与目标帧（已对齐到同一尺寸）+ 重采样说明。
 *
 * [resampleNote] 必须一路带到界面与导出证据：两帧分辨率不同时，低分辨率那一路是**升采样**出来的，
 * 不说明的话看的人会把插值痕迹当成算法表现。
 */
data class FramePair(
    val reference: Bitmap,
    val target: Bitmap,
    val resampleNote: String? = null,
    /**
     * 参考帧**内容**宽高比（已扣掉为对齐而加的黑边）；null = 与位图比例相同。
     *
     * 并排显示必须按内容画幅摆放：对齐后的位图比例是「共同画布」（例如 9:16），
     * 16:9 的参考帧被塞进共同画布时会上下各留一条黑边，按位图比例摆就等于把黑边一起显示出来
     * （2026-10-02 用户报障「上下的黑边不裁剪掉吗」）。
     */
    val referenceContentAspect: Float? = null,
    /** 目标帧内容宽高比；null = 与位图比例相同。 */
    val targetContentAspect: Float? = null,
)

/** 参考帧的显示宽高比：优先内容画幅（留边已裁），其次位图比例。 */
internal fun FramePair.referenceDisplayAspect(): Float =
    referenceContentAspect ?: reference.width.toFloat() / reference.height.coerceAtLeast(1)

/** 目标帧的显示宽高比：优先内容画幅（留边已裁），其次位图比例。 */
internal fun FramePair.targetDisplayAspect(): Float =
    targetContentAspect ?: target.width.toFloat() / target.height.coerceAtLeast(1)

/**
 * 从**文件**抽帧并配对。
 *
 * 抽帧用官方一等公民 `FrameExtractor`（`media3-inspector-frame`），不再用
 * `MediaMetadataRetriever.getFrameAtTime`——官方 javadoc 明确后者「不保证该位置有帧、会返回附近
 * 一帧」，且 `OPTION_CLOSEST` 在无关键帧时开销显著更大。
 *
 * 对齐策略见 [FrameAlignment.plan]：朝高分辨率那一路对齐；**参考被放大**时让官方 `LanczosResample`
 * 在抽帧管线内完成（不自己写着色器），**目标被放大**时走 CPU 双线性；官方缩放结果尺寸不符或抽帧
 * 失败即回落到 CPU 路径，回落后 [FramePair.resampleNote] 写的是**实际**用过的手法。
 *
 * ⚠ 与播放画面的关系：本路径从文件重新解码，**不保证与 ExoPlayer 正在显示的 HDR 画面逐像素一致**
 * （Media3 官方对「HDR 抽帧 Bitmap」与「SurfaceView 播放」的一致性不作保证），界面须如实标注来源。
 *
 * 调用方必须放在 IO 线程（`getFrame(...).get()` 是阻塞等待）。
 */
object FramePairExtractor {
    fun extract(
        context: Context,
        referenceUri: Uri,
        targetUri: Uri,
        positionMs: Long,
    ): FramePair? {
        val reference = extractFrame(context, referenceUri, positionMs) ?: return null
        val target = extractFrame(context, targetUri, positionMs) ?: return null
        val plan = FrameAlignment.plan(reference.width, reference.height, target.width, target.height)
            ?: return FramePair(reference, target, resampleNote = null)

        if (plan.upscaleReference && plan.filter == AlignFilter.LANCZOS) {
            val lanczos = extractFrame(
                context = context,
                uri = referenceUri,
                positionMs = positionMs,
                effect = LanczosResample.scaleToFit(plan.width, plan.height),
            )
            // 官方 scaleToFit 保比例：尺寸不完全一致就不能进逐像素比较，此时回落 CPU 双线性
            if (lanczos != null && lanczos.width == plan.width && lanczos.height == plan.height) {
                return FramePair(
                    reference = lanczos,
                    target = target,
                    resampleNote = FrameAlignment.note(
                        "参考帧",
                        reference.width,
                        reference.height,
                        plan,
                        FrameResampler.LANCZOS_LABEL,
                    ),
                )
            }
        }

        val aligned = FrameAlignment.align(reference, target)
        return FramePair(
            reference = aligned.reference,
            target = aligned.target,
            resampleNote = aligned.resampleNote,
            referenceContentAspect = aligned.paddedContentAspect.takeIf { aligned.paddedSideIsReference },
            targetContentAspect = aligned.paddedContentAspect.takeIf { !aligned.paddedSideIsReference },
        )
    }

    private fun extractFrame(
        context: Context,
        uri: Uri,
        positionMs: Long,
        effect: Effect? = null,
    ): Bitmap? {
        val builder = FrameExtractor.Builder(context, MediaItem.fromUri(uri))
        if (effect != null) builder.setEffects(listOf(effect))
        val extractor = builder.build()
        return try {
            extractor.getFrame(positionMs).get().bitmap
        } catch (_: java.util.concurrent.ExecutionException) {
            null
        } catch (_: InterruptedException) {
            // 保留中断标志：调用方在协程里，吞掉中断会让取消语义失效
            Thread.currentThread().interrupt()
            null
        } catch (_: RuntimeException) {
            null
        } finally {
            extractor.close()
        }
    }
}
