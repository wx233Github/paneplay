package com.example.videocompare.ui.theme

import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 窗口级顶层通知（账本 UI-21）：基准 `.snackbar z-index:40` 高于弹层 31，
 * Dialog/ModalBottomSheet 是独立窗口会盖住 Scaffold 内的 SnackbarHost。
 *
 * 视觉规格与页面内 Snackbar 一致：M3 默认下 maxWidth 约 600dp 且宽度只按内容撑，
 * 在窄屏看是「短条浮在屏幕中下部」；这里显式给它**贴屏幕两侧 + 至少 1/2 屏宽**，
 * 靠近底部控制区，读起来像系统级提示而不是页面内小气泡。
 *
 * @param bottomOffset 底部避让：对比页传工具条胶囊脚位，避免压住胶囊。
 *   必须落在 **Popup 自身的 offset** 上、不能写成内容内部的 padding——Popup 窗口按内容尺寸量，
 *   内容带内边距时窗口会把那片空白也盖住，变成吞触摸的死区（真机现象：提示在屏时工具条点不动）。
 */
@Composable
fun TopLevelSnackbarHost(hostState: SnackbarHostState, bottomOffset: androidx.compose.ui.unit.Dp = 24.dp) {
    val snackbarData = hostState.currentSnackbarData ?: return
    var dragX by remember(snackbarData) { mutableFloatStateOf(0f) }
    val liftPx = with(androidx.compose.ui.platform.LocalDensity.current) { bottomOffset.roundToPx() }
    // 贴底 + 左右留白：Popup 内先按至少半个屏宽铺开，SnackbarHost 再在其内定位
    val minWidth = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp / 2
    Popup(alignment = Alignment.BottomCenter, offset = IntOffset(0, -liftPx)) {
        SnackbarHost(
            hostState,
            Modifier
                .widthIn(min = minWidth.dp)
                .padding(horizontal = 16.dp)
                .offset { IntOffset(dragX.roundToInt(), 0) }
                .pointerInput(snackbarData) {
                    detectHorizontalDragGestures(
                        onHorizontalDrag = { change, amount ->
                            change.consume()
                            dragX += amount
                        },
                        onDragEnd = {
                            if (abs(dragX) >= 96f) snackbarData.dismiss() else dragX = 0f
                        },
                        onDragCancel = { dragX = 0f },
                    )
                },
        ) { data ->
            Snackbar(
                snackbarData = data,
                shape = MaterialTheme.shapes.small,
                containerColor = MaterialTheme.colorScheme.inverseSurface,
                contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                actionColor = MaterialTheme.colorScheme.primary,
            )
        }
    }
}
