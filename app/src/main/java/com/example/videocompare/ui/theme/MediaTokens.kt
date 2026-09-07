package com.example.videocompare.ui.theme

import androidx.compose.ui.graphics.Color
import com.example.videocompare.playback.SourceRole

/**
 * 画在真实视频像素上的覆盖层色（不随明暗主题翻转）。
 *
 * 对应 md3-live 的 `--media-*` / `--status-*` token，但保留 Android 高对比值——
 * 这些色压在视频深底上，需要比浅色背景原型的值更亮更饱和（场景不同，不照搬 md3-live）。
 */
object MediaTokens {
    // 性能状态标签（视频深底高对比）
    val statusNormal = Color(0xFF7EE2A8)
    val statusWarning = Color(0xFFFFD28A)
    val statusError = Color(0xFFFF9C9C)

    // 角色标记色（视频深底高对比；色盲安全：参考青/超分橙/补帧粉/未分配灰）
    fun roleColor(role: SourceRole): Color = when (role) {
        SourceRole.REF -> Color(0xFF4FD6C9)
        SourceRole.UPSCALE -> Color(0xFFFFB51E)
        SourceRole.INTERPOLATED -> Color(0xFFE28AC7)
        SourceRole.UNASSIGNED -> Color(0xFFC4CBD3)
    }

    // 媒体遮罩
    val mediaScrim = Color(0xB3000000)      // 分区/画布遮罩
    val mediaFullScrim = Color(0xCC000000)  // 全屏遮罩

    // 视频上角色/参数徽章底色（REF 与其他路统一黑底，压在视频上更透不挡内容）
    val mediaBadge = Color(0x73000000)

    // 视频上文本
    val mediaOn = Color(0x80FFFFFF)
    val telemetryDot = Color(0x8000FF00)

    // ROI / 检查边界 / 标记
    val roiBorder = Color(0xFFFFD179)
    val markerDot = Color(0xFFFFC107)

    // 差异图伪彩
    val diffBlue = Color(0x3300C8FF)
    val diffOrange = Color(0x33FF8C00)
    val diffRed = Color(0x66FF3B30)
}
