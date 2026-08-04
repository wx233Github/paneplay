package com.example.videocompare.feature.compare

object VideoZoomPolicy {
    fun clampScale(scale: Float): Float = scale.coerceIn(1f, 4f)
}
