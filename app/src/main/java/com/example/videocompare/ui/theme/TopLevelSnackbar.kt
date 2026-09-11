package com.example.videocompare.ui.theme

import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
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
 * @param bottomOffset 底部避让：对比页传工具条胶囊脚位，避免压住胶囊。
 *   必须落在 **Popup 自身的 offset** 上、不能写成内容内部的 padding——Popup 窗口按内容尺寸量，
 *   内容带内边距时窗口会把那片空白也盖住，变成吞触摸的死区（真机现象：提示在屏时工具条点不动）。
 */
@Composable
fun TopLevelSnackbarHost(hostState: SnackbarHostState, bottomOffset: androidx.compose.ui.unit.Dp = 24.dp) {
    val snackbarData = hostState.currentSnackbarData ?: return
    var dragX by remember(snackbarData) { mutableFloatStateOf(0f) }
    val liftPx = with(androidx.compose.ui.platform.LocalDensity.current) { bottomOffset.roundToPx() }
    Popup(alignment = Alignment.BottomCenter, offset = IntOffset(0, -liftPx)) {
        SnackbarHost(
            hostState,
            Modifier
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
