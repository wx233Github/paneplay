package com.paneplay.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

/**
 * 全应用统一开关。
 *
 * 关闭态照参考视频（用户 2026-12-09 指定）：浅灰实底、**不描边**、近深色圆点靠左。
 * 不能用 M3 默认的 `outline` 滑块——在浅色/纯白档它与轨道亮度几乎相同，会「化」进轨道糊成一坨
 * （真机截图报障）；也不能取最亮档白点 + 描边（那是另一张 html 稿，与视频不符）。
 * 关闭态滑块取 `onSurfaceVariant`：浅色主题下是深灰近黑、暗色主题下是浅灰，两种主题都能分辨。
 * 关闭态轨道在 `surfaceContainerHighest` 基础上向 `onSurface` 混 8%：纯白档下略压深一档，
 * 避免比参考视频的浅灰底偏白（真机反馈「底比参考白了一些」）；暗色主题下则略微提亮，与卡片拉开。
 * 开启态沿用主色轨道 + onPrimary 白点。
 */
@Composable
fun PanePlaySwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    enabled: Boolean = true,
) {
    val colors = MaterialTheme.colorScheme
    val offTrack = lerp(colors.surfaceContainerHighest, colors.onSurface, 0.08f)
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        enabled = enabled,
        colors = SwitchDefaults.colors(
            checkedThumbColor = colors.onPrimary,
            checkedTrackColor = colors.primary,
            checkedBorderColor = Color.Transparent,
            uncheckedThumbColor = colors.onSurfaceVariant,
            uncheckedTrackColor = offTrack,
            uncheckedBorderColor = Color.Transparent,
        ),
    )
}
