package com.paneplay.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/**
 * 全应用统一开关。
 *
 * 关闭态若直接用 M3 默认色：滑块取 `outline`、轨道取 `surfaceContainerHighest`，在浅色/纯白档
 * 两者亮度几乎相同，滑块会「化」进轨道里糊成一坨（用户 2026-12-09 真机截图报障）。
 * 这里改为：关闭态滑块取最亮档（白）、轨道取次亮档并描一道 outline 细边，与参考稿的
 * 「白圆点 + 灰轨道」一致；开启态沿用主色。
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
            uncheckedThumbColor = colors.surfaceContainerLowest,
            uncheckedTrackColor = colors.surfaceContainerHighest,
            uncheckedBorderColor = colors.outline,
        ),
    )
}
