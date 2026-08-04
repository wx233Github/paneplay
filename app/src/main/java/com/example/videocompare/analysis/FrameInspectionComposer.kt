package com.example.videocompare.analysis

object FrameInspectionComposer {
    fun overlay(reference: Int, target: Int, targetAlpha: Float): Int {
        val alpha = targetAlpha.coerceIn(0f, 1f)
        val inv = 1f - alpha
        val r = (((reference shr 16) and 0xff) * inv + ((target shr 16) and 0xff) * alpha).toInt()
        val g = (((reference shr 8) and 0xff) * inv + ((target shr 8) and 0xff) * alpha).toInt()
        val b = ((reference and 0xff) * inv + (target and 0xff) * alpha).toInt()
        return (0xff shl 24) or (r shl 16) or (g shl 8) or b
    }

    fun useTargetForX(x: Int, divider: Int, width: Int): Boolean = x < divider.coerceIn(0, width)
}
