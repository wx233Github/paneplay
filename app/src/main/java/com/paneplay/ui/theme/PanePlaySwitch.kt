package com.paneplay.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/**
 * 全应用统一开关。
 *
 * 关闭态照参考视频（用户 2026-12-09 指定）：浅灰实底、**不描边**、近深色圆点靠左。
 * 不能用 M3 默认的 `outline` 滑块——在浅色/纯白档它与轨道亮度几乎相同，会「化」进轨道糊成一坨
 * （真机截图报障）；也不能取最亮档白点 + 描边（那是另一张 html 稿，与视频不符）。
 * 关闭态滑块取 `onSurfaceVariant`：浅色主题下是深灰近黑、暗色主题下是浅灰，两种主题都能分辨。
 * 开启态沿用主色轨道 + onPrimary 白点。
 */
@Composable
fun PanePlaySwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    enabled: Boolean = true,
) {
    val colors = MaterialTheme.colorScheme
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        enabled = enabled,
        colors = SwitchDefaults.colors(
            checkedThumbColor = colors.onPrimary,
            checkedTrackColor = colors.primary,
            checkedBorderColor = Color.Transparent,
            uncheckedThumbColor = colors.onSurfaceVariant,
            uncheckedTrackColor = colors.surfaceContainerHighest,
            uncheckedBorderColor = Color.Transparent,
        ),
    )
}
