package com.guanlan.compare.feature.compare

object VideoZoomPolicy {
    fun clampScale(scale: Float): Float = scale.coerceIn(1f, 4f)
}
