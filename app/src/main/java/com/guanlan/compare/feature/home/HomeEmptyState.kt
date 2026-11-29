package com.guanlan.compare.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.guanlan.compare.ui.theme.ListRowTitleTextStyle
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
 */
@Composable
internal fun EmptyStateHint(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = title,
            style = com.guanlan.compare.ui.theme.ListRowTitleTextStyle,
            textAlign = TextAlign.Center,
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}
