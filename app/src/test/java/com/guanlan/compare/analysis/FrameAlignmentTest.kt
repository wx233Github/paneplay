package com.guanlan.compare.analysis

import android.graphics.Bitmap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 对齐策略门（用户拍板 B）：朝高分辨率对齐、禁止降采样；参考被放大用 Lanczos、目标被放大用双线性；
 * 尺寸相同则不缩放。
 *
 * 双向：两个方向都断言——只测一侧时「恒返回 Lanczos / 恒放大参考」也会变绿。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class FrameAlignmentTest {
    private fun bitmap(width: Int, height: Int) = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)

    @Test
    fun referenceLowerResolutionUpscalesReferenceWithLanczos() {
        val plan = FrameAlignment.plan(1920, 1080, 3840, 2160)!!
        assertTrue("参考分辨率更低时必须放大参考", plan.upscaleReference)
        assertEquals(AlignFilter.LANCZOS, plan.filter)
        assertEquals(3840, plan.width)
        assertEquals(2160, plan.height)
    }

    @Test
    fun targetLowerResolutionUpscalesTargetWithBilinear() {
        val plan = FrameAlignment.plan(3840, 2160, 1920, 1080)!!
        assertFalse("目标分辨率更低时必须放大目标，不许把参考降采样", plan.upscaleReference)
        assertEquals(AlignFilter.BILINEAR, plan.filter)
        assertEquals(3840, plan.width)
        assertEquals(2160, plan.height)
    }

    @Test
    fun sameSizeNeedsNoAlignment() {
        assertNull(FrameAlignment.plan(1920, 1080, 1920, 1080))
    }

    @Test
    fun cpuPathKeepsTheHigherResolutionSideNative() {
        val reference = bitmap(1920, 1080)
        val target = bitmap(3840, 2160)
        val aligned = FrameAlignment.align(reference, target)
        assertTrue("目标是最高的那一路，必须原样使用（未重采样）", aligned.target === target)
        assertEquals(3840, aligned.reference.width)
        assertEquals(2160, aligned.reference.height)
        assertEquals("参考帧 1920×1080 → 3840×2160（双线性升采样）", aligned.resampleNote)
    }

    @Test
    fun cpuPathUpscalesTheTargetWhenItIsTheLowerResolutionSide() {
        val reference = bitmap(3840, 2160)
        val target = bitmap(1920, 1080)
        val aligned = FrameAlignment.align(reference, target)
        assertTrue("参考是最高的那一路，必须原样使用", aligned.reference === reference)
        assertEquals(3840, aligned.target.width)
        assertEquals(2160, aligned.target.height)
        assertEquals("目标帧 1920×1080 → 3840×2160（双线性升采样）", aligned.resampleNote)
    }

    @Test
    fun mismatchedAspectIsLetterboxedNotStretched() {
        val reference = bitmap(1280, 720).also { it.eraseColor(android.graphics.Color.WHITE) }
        val target = bitmap(1440, 2560)
        val aligned = FrameAlignment.align(reference, target)
        assertEquals(1440, aligned.reference.width)
        assertEquals(2560, aligned.reference.height)
        val width = aligned.reference.width
        val height = aligned.reference.height
        val pixels = IntArray(width * height)
        aligned.reference.getPixels(pixels, 0, width, 0, 0, width, height)
        val contentRows = (0 until height).count { y ->
            (0 until width).any { x -> pixels[y * width + x] != android.graphics.Color.BLACK }
        }
        // 16:9 内容等比放进 9:16 画布：内容高 = 1440 / (1280/720) ≈ 810 行，上下留边；
        // 若被非等比拉伸（真机报障的形态），内容会占满 2560 行。
        assertTrue(
            "宽高比不同的帧必须等比缩放后留边（实测内容 $contentRows 行，期望约 810，拉伸会是 2560）",
            contentRows in 800..820,
        )
        assertTrue(
            "留边必须写进文案，否则看的人以为整幅都是原生像素：${aligned.resampleNote}",
            aligned.resampleNote?.contains("留边") == true,
        )
        // 留边帧的**内容**画幅必须随结果交出去：并排显示要靠它把黑边裁掉
        // （位图上看不出来——留边区就是黑的，和画面本来就有的黑边分不开）
        assertTrue(
            "留边的是参考帧，必须报出参考帧的内容画幅（16:9），不能只给共同画布比例",
            aligned.paddedSideIsReference &&
                kotlin.math.abs((aligned.paddedContentAspect ?: 0f) - 1280f / 720f) < 0.01f,
        )
    }

    /** 对照组：两帧同比例时没有留边，不得报出内容画幅（报了会让渲染层以为要裁边）。 */
    @Test
    fun matchingAspectReportsNoPaddedContentAspect() {
        val aligned = FrameAlignment.align(bitmap(1280, 720), bitmap(2560, 1440))

        assertTrue("同比例帧对齐后不得报留边内容画幅", aligned.paddedContentAspect == null)
    }
}
