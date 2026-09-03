package com.example.videocompare.ui.theme

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup

/**
 * 窗口级顶层通知（账本 UI-21）：基准 `.snackbar z-index:40` 高于弹层 31，
 * Dialog/ModalBottomSheet 是独立窗口会盖住 Scaffold 内的 SnackbarHost，
 * 这里用 Popup 子窗口渲染，与弹窗的层级关系需真机确认。
 */
@Composable
fun TopLevelSnackbarHost(hostState: SnackbarHostState) {
    if (hostState.currentSnackbarData == null) return
    Popup(alignment = Alignment.BottomCenter) {
        SnackbarHost(hostState, Modifier.padding(bottom = 24.dp)) { data ->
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
