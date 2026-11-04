package com.guanlan.compare.feature.home

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * 缩略图贴底的「看到哪儿了」进度条：视频库与历史播放**共用这一份**。
 *
 * 为什么抽出来：两页原本各写一遍（历史页内联 `LinearProgressIndicator`、视频库手搓两层 Box），
 * 高度、轨道色、贴哪条边都会慢慢走偏（用户 2026-11-02 要求「播放进度改成缩略图里的进度条」时，
 * 两页必须长得一样）。高度 3dp：104×64 的块高下约 5%，看得出来又不抢缩略图本身。
 *
 * @param watched 0..1 的观看比例，调用方负责换算与合法性（见 [thumbnailProgressFraction]）。
 */
@Composable
internal fun ThumbnailProgressBar(watched: Float, modifier: Modifier = Modifier) {
    LinearProgressIndicator(
        progress = { watched.coerceIn(0f, 1f) },
        modifier = modifier.fillMaxWidth().height(ThumbnailProgressHeight),
    )
}

/** 进度条高度。两页共用， 不许在调用点再写字面量。 */
internal val ThumbnailProgressHeight = 3.dp
