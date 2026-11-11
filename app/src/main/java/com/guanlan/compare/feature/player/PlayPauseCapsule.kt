package com.guanlan.compare.feature.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/**
 * 双击播放/暂停的中央胶囊：一次性提示，[PlayerPlayCapsuleHoldMs] 之后自收。
 *
 * 两颗使用者共用同一份形态：单视频播放页（双击画面中间）与对比页的切片/整帧格
 * （双击格内中间）。放在画面正中而不是顶部 —— 双击的语义是「现在停/播了」，视线本来就在
 * 画面中央；顶部那条留给亮度/音量/进退那些拖动中的连续读数。
 *
 * 用法：把 [seq] 每次加一就是「再弹一次」（同一秒内连点也重新计时），[paused] 取**动作前**
 * 的播放态（`true` 显示「已暂停」，即这一下把画面停住了）。
 */
@Composable
internal fun PlayPauseCapsule(
    seq: Int,
    paused: Boolean,
    modifier: Modifier = Modifier,
) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(seq) {
        if (seq == 0) return@LaunchedEffect
        visible = true
        delay(PlayerPlayCapsuleHoldMs)
        visible = false
    }
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(PlayerPlayCapsuleFadeMs)),
        exit = fadeOut(tween(PlayerPlayCapsuleFadeMs)),
        modifier = modifier.fillMaxSize(),
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Row(
                modifier = Modifier
                    .height(PlayerPlayCapsuleHeight)
                    .clip(RoundedCornerShape(PlayerPlayCapsuleCorner))
                    .background(Color.Black.copy(alpha = PlayerPlayCapsuleScrimAlpha))
                    .padding(horizontal = PlayerPlayCapsuleHorizontalPadding),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = if (paused) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(PlayerPlayCapsuleIconSize),
                )
                Spacer(Modifier.width(PlayerPlayCapsuleIconGap))
                Text(
                    text = if (paused) "已暂停" else "已播放",
                    color = Color.White,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

internal val PlayerPlayCapsuleHeight = 40.dp
internal val PlayerPlayCapsuleCorner = 20.dp
internal val PlayerPlayCapsuleIconSize = 20.dp
internal val PlayerPlayCapsuleIconGap = 8.dp
internal val PlayerPlayCapsuleHorizontalPadding = 20.dp
internal const val PlayerPlayCapsuleScrimAlpha = 0.6f
internal const val PlayerPlayCapsuleHoldMs = 600L
internal const val PlayerPlayCapsuleFadeMs = 160
