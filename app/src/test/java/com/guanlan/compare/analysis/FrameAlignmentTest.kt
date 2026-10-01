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
}
