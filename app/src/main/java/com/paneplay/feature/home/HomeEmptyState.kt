package com.paneplay.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import com.paneplay.ui.theme.ListRowTitleTextStyle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/**
 * 首页各子列表的空态。
 *
 * 抽出来是因为「改成并列列表」之后，**每个子列表都得自己画空态**（旧横滚条是"空表什么都不画"，
 * 那时它只是会话列表上方的一截；现在两栏并列，什么都不画就成了一片空白页）。
 * 两处（历史播放 / 收藏）文案不同、结构相同 —— 结构只写这一份。
 *
 * 图标与动作都是可选：给了才画。给的时候按「先一眼印象、再给下一步」排（图标 28dp、按钮距副标题 16dp）。
 */
@Composable
internal fun EmptyStateHint(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    /** 紧凑版：塞在分区里（如「对比会话」横条下方）时用 16dp 纵向内边距，40dp 会把下一段推太远。 */
    compact: Boolean = false,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = if (compact) 16.dp else 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(28.dp),
            )
        }
        Text(
            text = title,
            style = com.paneplay.ui.theme.ListRowTitleTextStyle,
            textAlign = TextAlign.Center,
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(10.dp))
            FilledTonalButton(onClick = onAction) { Text(actionLabel) }
        }
    }
}
