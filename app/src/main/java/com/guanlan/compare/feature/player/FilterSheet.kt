package com.guanlan.compare.feature.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * 滤镜面板：4 条滑杆 + 重置。
 *
 * ## 为什么是弹层而不是常驻控制层
 * 播放页的控件层要「3 秒自动收起」，把 4 条滑杆塞进去会让它反复被收起/展开；
 * 弹层打开期间也不受那个计时影响（与 PiP、手势提示同一取舍）。
 *
 * ## 为什么滑杆即时生效、没有「确定」
 * 滤镜是**看着画面调**的东西，草稿式就得反复「调—确定—看—再调」。即时生效 + 一键重置
 * 代价更低（与本页其它设置一致）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FilterSheet(
    settings: VideoFilterSettings,
    onSettingsChange: (VideoFilterSettings) -> Unit,
    onDismiss: () -> Unit,
    enabled: Boolean,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text(
                    "滤镜",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    onClick = { onSettingsChange(VideoFilterSettings.DEFAULT) },
                    enabled = !settings.isIdentity,
                ) {
                    Text("重置")
                }
            }
            Text(
                "只影响这一路的画面观感，不改原始文件。锐化与 Gamma 暂无官方效果，未纳入。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            // 不可用时**置灰 + 说明**，不隐藏（行内控件不得随值出现/消失）：
            // 非 SDR 挂效果链会丢杜比视界元数据，真机实测画面颜色不对甚至播不了
            if (!enabled) {
                Text(
                    "这条是 HDR / 杜比视界，滤镜会破坏它的画面，已停用。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            FilterSlider(
                enabled = enabled,
                label = "亮度",
                value = settings.brightness,
                range = VideoFilterSettings.BRIGHTNESS_RANGE,
                onValueChange = { onSettingsChange(settings.copy(brightness = it)) },
            )
            FilterSlider(
                enabled = enabled,
                label = "对比",
                value = settings.contrast,
                range = VideoFilterSettings.CONTRAST_RANGE,
                onValueChange = { onSettingsChange(settings.copy(contrast = it)) },
            )
            FilterSlider(
                enabled = enabled,
                label = "饱和度",
                value = settings.saturation,
                range = VideoFilterSettings.SATURATION_RANGE,
                onValueChange = { onSettingsChange(settings.copy(saturation = it)) },
            )
            FilterSlider(
                enabled = enabled,
                label = "色相",
                value = settings.hueDegrees,
                range = VideoFilterSettings.HUE_RANGE,
                onValueChange = { onSettingsChange(settings.copy(hueDegrees = it)) },
            )
        }
    }
}

/** 一条滑杆：左侧名字、右侧读数、下面 `Slider`。读数用百分比/度数，比裸浮点好读。 */
@Composable
private fun FilterSlider(
    enabled: Boolean,
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth()) {
            Text(
                label,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
            Text(
                if (range == VideoFilterSettings.HUE_RANGE) {
                    "%.0f°".format(value)
                } else {
                    "%.0f%%".format(value * 100f)
                },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Slider(
            enabled = enabled,
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
        )
    }
}
