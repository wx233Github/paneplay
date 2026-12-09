package com.paneplay.ui.theme

import androidx.compose.ui.graphics.Color
import kotlin.math.pow

/** 相对亮度（WCAG 定义），用于决定叠在色块上的文字/图标用白还是深色。 */
internal fun Color.luminance(): Float {
    fun channel(v: Float): Float = if (v <= 0.03928f) v / 12.92f else ((v + 0.055f) / 1.055f).pow(2.4f)
    return 0.2126f * channel(red) + 0.7152f * channel(green) + 0.0722f * channel(blue)
}

/** 自定义色的无障碍名称：完整 hex。 */
internal fun customToneAccessibilityName(argb: Int): String = "#" + String.format("%06X", argb and 0xFFFFFF)
