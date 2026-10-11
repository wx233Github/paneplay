package com.guanlan.compare.feature.home

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.guanlan.compare.media.library.LibraryVideo
import com.guanlan.compare.ui.glass.BottomBarHeight
import com.guanlan.compare.ui.glass.BottomBarStyle
import com.guanlan.compare.ui.glass.GlassCapsuleBar
import com.kyant.backdrop.backdrops.LayerBackdrop

/**
 * 长按选择期的悬浮选择栏（用户口径里的「docker 栏」）。
 *
 * ## 三件判据都收在这里
 * - **与底栏共用同一个档位**（`bottom_bar_style`）：选择栏就出现在底栏原本那条位置上，
 *   两处档位不同的话，切进/切出选择态会看到两种材质交替闪一下。
 * - **≥2 路才出「开始」**：不足两路给「再选一个」的读数，而不是画一个按不动的灰按钮。
 * - **每一项可移除**：去掉一个就退回选择态（不足两路时「开始」自己消失）。
 *
 * ## 采样源必须由调用方传进来
 * 玻璃档的 `backdrop` 与内容区那个录制层是**一对**（同一次 `rememberLayerBackdrop()`）。
 * 在本函数里自己建一个新实例，录的是空图层 —— 玻璃会退化成半透明底片，且白付一份开销。
 * 故 [backdrop] 是参数而不是内部 `remember`。
 */
@Composable
internal fun SelectionDock(
    style: BottomBarStyle,
    backdrop: LayerBackdrop?,
    selected: List<LibraryVideo>,
    onRemove: (LibraryVideo) -> Unit,
    onStart: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
    if (style.isGlass && backdrop != null) {
        GlassCapsuleBar(
            style = style,
            backdrop = backdrop,
            modifier = modifier,
            contentPadding = contentPadding,
        ) {
            SelectionDockContent(selected = selected, onRemove = onRemove, onStart = onStart)
        }
    } else {
        // MD3 档：不透明表面 + 胶囊形状（与 `GlassCapsuleBar` 同高，切档时高度不跳）
        Surface(
            // ⚠ 导航栏 inset 必须**放在 height 之前**：放在后面会把 64dp 内容再压一次（文字被挤），
            // 放前面才是"整条抬到手势条之上"，与 M3 `NavigationBar` 的 windowInsets 行为一致。
            // 悬浮档由调用方已加 `navigationBarsPadding()`，这里只管 MD3 停靠档（用户报"离底部导航栏太近"）。
            modifier = modifier.navigationBarsPadding().height(BottomBarHeight),
            shape = RoundedCornerShape(percent = 50),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 3.dp,
        ) {
            Row(
                Modifier.fillMaxSize().padding(contentPadding),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SelectionDockContent(selected = selected, onRemove = onRemove, onStart = onStart)
            }
        }
    }
}

/**
 * 选择栏内容：左边**可横滑**的已选胶囊，右边开始键（不足两路时是一条读数）。
 *
 * 左半用 `weight(1f)` + `horizontalScroll`：选到 3~4 路时胶囊必然超出屏宽，
 * 不给横滑就只能截断，而用户需要看得见自己选了什么才能撤掉某一个。
 */
@Composable
private fun RowScope.SelectionDockContent(
    selected: List<LibraryVideo>,
    onRemove: (LibraryVideo) -> Unit,
    onStart: () -> Unit,
) {
    Row(
        modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        selected.forEach { video ->
            InputChip(
                // 语义上它确实是「已选中」，故 selected = true；移除入口是尾部的 ✕。
                // 🚫 不用 FilterChip（全项目禁用），InputChip 才是「带移除的已输入项」那一档。
                selected = true,
                onClick = { onRemove(video) },
                label = {
                    Text(
                        video.displayName,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 132.dp),
                    )
                },
                trailingIcon = {
                    Icon(
                        Icons.Default.Close,
                        contentDescription = "移除 ${video.displayName}",
                        modifier = Modifier.size(16.dp),
                    )
                },
            )
        }
    }
    if (selected.size >= 2) {
        Button(onClick = onStart) { Text("开始") }
    } else {
        Text(
            "再选一个",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
