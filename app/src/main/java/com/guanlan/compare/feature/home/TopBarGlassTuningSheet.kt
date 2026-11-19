package com.guanlan.compare.feature.home

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.guanlan.compare.diagnostics.RuntimeLog
import com.guanlan.compare.feature.compare.TopBarGlassHeight
import com.guanlan.compare.ui.glass.BottomPanel
import com.guanlan.compare.ui.glass.TopBarGlassTuning
import kotlin.math.roundToInt

/**
 * 顶栏玻璃的临时调参面板（长按页头标题呼出）。
 *
 * ## 为什么是临时面板、不进设置页
 * 这些数是「对观感用的标尺」，不是用户要调的东西：真实用户只会用「顶栏模糊」的开/关。
 * 做成调试入口的原因见 [TopBarGlassTuning] 的 KDoc —— 观感差距只能靠真机实时拖出来，
 * 靠改代码重装对不出来。调定后把值写回 `TopBarGlassTuning.Companion.Default`，
 * 删掉本文件与那条长按入口。
 *
 * ## 九个维度 + 一个结构项（2026-11-16 与主流实现对齐）
 * 分三组：「模糊与厚度」= 模糊半径、白纱、底边渐隐；「颜色」= 亮度、对比、饱和度；
 * 「边缘」= 折射带宽、折射强度、内高光、内暗边。实测下来这十个量足以复刻 iOS 26 / Acrylic /
 * macOS vibrancy / 网页玻璃这四类观感。
 *
 * ## 仍然缺的两个（库没有，不在这台面板上）
 * 噪点：Acrylic 的「去色噪声」，库无对应 effect，要自己写 `runtimeShaderEffect`；
 * 色散：iOS 的 `uDispersion`（边缘分光），库同样没有。两者都要单独一轮。
 *
 * ## 为什么不显示「复制」按钮
 * 复制要走剪贴板还得处理 API 差异；关闭时把全部数值写一条 [RuntimeLog] 更直接 ——
 * 日志里 `glass:tuning …` 一行就是定稿输入。界面上也实时显示，截图一样能看。
 *
 * ## 外壳：贴底的 `BottomPanel`，且不压暗
 * 这个面板是**边看边调**的：居中的对话框正好盖住被调的顶栏，用户看不到自己拖出来的效果；
 * 压暗背景则连「背后顶栏的真实观感」也一起改掉了（用户 2026-11-15：「长按标题调参数不要有暗压」）。
 * 故复用仓库现成的底部面板外壳 [BottomPanel]：`dim = 0f` + `bottomAligned = true`。
 * 窗口级暗压（`FLAG_DIM_BEHIND`）的清零已收进 `BottomPanel`，本文件不再自己碰 window。
 *
 * 高度上限取两条约束里更小的那个：
 * - **小半屏**：屏高的 45%（按 `screenHeightDp` 比例算，不写死 dp）—— 剩下的高度留给列表，
 *   用户还看得见顶上那条带子在内容滚动时怎么变；
 * - **不盖顶栏**：屏高 − 顶栏带高（`TopBarGlassHeight` + 状态栏那一截）− 底部留白。
 *   状态栏高按窗口 inset 现算而不是写死 24dp：刘海/挖孔机型的顶部安全区差一截。
 */
@Composable
internal fun TopBarGlassTuningSheet(
    tuning: TopBarGlassTuning,
    onChange: (TopBarGlassTuning) -> Unit,
    onClose: () -> Unit,
) {
    // 状态栏那一截只有宿主窗口的 inset 拿得到；在进 `BottomPanel` 之前取，
    // 拿到的是首页窗口的 inset（`Dialog` 子组合里读到的是对话框自己的）。
    val statusBarInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val screenHeight = LocalConfiguration.current.screenHeightDp.dp
    val maxHeight = minOf(
        screenHeight * 0.45f,
        // 面板上沿必须停在顶栏带之下（+16dp 是卡片与顶栏之间的空隙）
        screenHeight - TopBarGlassHeight - statusBarInset - 16.dp,
    )
    BottomPanel(
        title = "顶栏玻璃（临时）",
        onDismiss = onClose,
        dim = 0f,
        bottomAligned = true,
        maxHeight = maxHeight,
    ) {
        // `BottomPanel` 内部已是滚动视口（`verticalScroll` + 底部渐隐），这里只负责排版；
        // 再挂一个同向 `verticalScroll` 会在无限高约束下直接抛异常。
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
            Text(
                "长按页头标题呼出。拖完关闭，全部数值会写进运行日志（glass:tuning）。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(14.dp))

            // 一键切换主流参数（2026-11-16）：滑块是标尺，预设是「别人已经调好的刻度」。
            // 数值来源见 `TopBarGlassTuning.Presets` 的 KDoc。
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TopBarGlassTuning.Presets.forEach { preset ->
                    FilterChip(
                        selected = tuning == preset.tuning,
                        onClick = {
                            onChange(preset.tuning)
                            RuntimeLog.log("glass:tuning preset=${preset.label}")
                        },
                        label = { Text(preset.label) },
                    )
                }
            }
            Spacer(Modifier.height(12.dp))

            TuningSection("模糊与厚度")
            TuningSlider(
                label = "模糊半径",
                value = tuning.blurDp,
                range = 0f..30f,
                readout = "${tuning.blurDp.roundToInt()} dp",
                hint = "0 = 不模糊；>30 滚动时边缘会拖影",
                onChange = { onChange(tuning.copy(blurDp = it)) },
            )
            TuningSlider(
                label = "白纱",
                value = tuning.veilAlpha,
                range = 0f..0.9f,
                readout = "${(tuning.veilAlpha * 100).roundToInt()}%",
                hint = "越低越透；>85% 就看不出下面还在滚",
                onChange = { onChange(tuning.copy(veilAlpha = it)) },
            )
            TuningSlider(
                label = "底边渐隐",
                value = tuning.fadeFraction,
                range = 0f..0.8f,
                readout = "${(tuning.fadeFraction * 100).roundToInt()}%",
                hint = "占页头高度的比例；0 = 下沿一条硬线",
                onChange = { onChange(tuning.copy(fadeFraction = it)) },
            )

            TuningSection("颜色")
            TuningSlider(
                label = "模糊后亮度",
                value = tuning.brightness,
                range = -0.2f..0.2f,
                readout = "${(tuning.brightness * 100).roundToInt()}%",
                hint = "在模糊结果上加的偏移；>20% 会洗成一片白",
                onChange = { onChange(tuning.copy(brightness = it)) },
            )
            TuningSlider(
                label = "模糊后对比",
                value = tuning.contrast,
                range = 0.6f..1.6f,
                readout = "${(tuning.contrast * 100).roundToInt()}%",
                hint = "100% = 原样；<60% 会把内容压成灰板",
                onChange = { onChange(tuning.copy(contrast = it)) },
            )
            TuningSlider(
                label = "模糊后饱和度",
                value = tuning.saturation,
                range = 0f..2f,
                readout = "${(tuning.saturation * 100).roundToInt()}%",
                hint = "100% = 原色；0% = 全灰（InstallerX 那种雾面）；网页玻璃常用 180%",
                onChange = { onChange(tuning.copy(saturation = it)) },
            )

            TuningSection("边缘")
            TuningSlider(
                label = "折射带宽",
                value = tuning.lensBandDp,
                range = 0f..24f,
                readout = "${tuning.lensBandDp.roundToInt()} dp",
                hint = "边缘做透镜的带宽；顶栏半高是 32dp，>24 会把整条拉糊",
                onChange = { onChange(tuning.copy(lensBandDp = it)) },
            )
            TuningSlider(
                label = "折射强度",
                value = tuning.lensAmountDp,
                range = 0f..48f,
                readout = "${tuning.lensAmountDp.roundToInt()} dp",
                hint = "采样位移量；带宽为 0 时这个数不起作用",
                onChange = { onChange(tuning.copy(lensAmountDp = it)) },
            )
            TuningSlider(
                label = "内高光",
                value = tuning.rimAlpha,
                range = 0f..0.8f,
                readout = "${(tuning.rimAlpha * 100).roundToInt()}%",
                hint = "顶部一条亮边，让带子读成玻璃而不是色块；>40% 像贴膜",
                onChange = { onChange(tuning.copy(rimAlpha = it)) },
            )
            TuningSlider(
                label = "内暗边",
                value = tuning.innerShadowAlpha,
                range = 0f..0.3f,
                readout = "${(tuning.innerShadowAlpha * 100).roundToInt()}%",
                hint = "底沿一条暗边，给带子厚度；>20% 变成一条灰线",
                onChange = { onChange(tuning.copy(innerShadowAlpha = it)) },
            )

            Spacer(Modifier.height(6.dp))
            Text(
                "当前：${tuning.blurDp.roundToInt()}dp / " +
                    "${(tuning.veilAlpha * 100).roundToInt()}% / " +
                    "${(tuning.brightness * 100).roundToInt()}% / " +
                    "${(tuning.contrast * 100).roundToInt()}% / " +
                    "${(tuning.saturation * 100).roundToInt()}% / " +
                    "${tuning.lensBandDp.roundToInt()}+${tuning.lensAmountDp.roundToInt()}dp / " +
                    "${(tuning.rimAlpha * 100).roundToInt()}% / " +
                    "${(tuning.innerShadowAlpha * 100).roundToInt()}% / " +
                    "${(tuning.fadeFraction * 100).roundToInt()}%",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.Start,
            )
            Spacer(Modifier.height(10.dp))

            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = {
                        onChange(TopBarGlassTuning.Default)
                        RuntimeLog.log("glass:tuning reset")
                    },
                ) { Text("恢复默认") }
                Spacer(Modifier.width(4.dp))
                TextButton(onClick = onClose) { Text("关闭") }
            }
        }
    }
}

/** 分组小标题：十个滑块挤在一起看不出哪几个是同族的。 */
@Composable
private fun TuningSection(title: String) {
    Spacer(Modifier.height(10.dp))
    Text(
        title,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary,
    )
    Spacer(Modifier.height(2.dp))
}

/** 一行滑块：标题 + 当前值 + 一句边界说明。 */
@Composable
private fun TuningSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    readout: String,
    hint: String,
    onChange: (Float) -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            Text(
                readout,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Slider(value = value, onValueChange = onChange, valueRange = range)
        Text(
            hint,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
