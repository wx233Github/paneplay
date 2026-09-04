package com.example.videocompare.feature.home

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.videocompare.media.VideoMetadata
import com.example.videocompare.media.VideoMetadataLabel
import com.example.videocompare.media.VideoMetadataReader
import com.example.videocompare.media.VideoThumbnailReader
import com.example.videocompare.playback.SourceRole
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoImportConfirmationSheet(
    uris: List<Uri>,
    roles: List<SourceRole>,
    onRoleChange: (Int, SourceRole) -> Unit,
    onReorder: (Int, Int) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var metadata by remember { mutableStateOf<List<VideoMetadata?>>(emptyList()) }
    LaunchedEffect(uris) {
        metadata = uris.map { uri -> withContext(Dispatchers.IO) { VideoMetadataReader.read(context, uri) } }
    }
    var dragIndex by remember { mutableStateOf<Int?>(null) }
    var dragOffsetY by remember { mutableStateOf(0f) }
    var targetIndex by remember { mutableStateOf<Int?>(null) }
    var rowHeightPx by remember { mutableStateOf(0f) }
    // 其他行让位：被拖行跨过某行中心时，该行向被拖行方向平移一个行高（dnd-kit 让位模型，拖动期间不改列表顺序）
    fun letRowOffset(index: Int): Float {
        val d = dragIndex ?: return 0f
        val t = targetIndex ?: return 0f
        if (index == d || rowHeightPx <= 0f) return 0f
        return when {
            d < t && index in (d + 1)..t -> -rowHeightPx
            d > t && index in t until d -> rowHeightPx
            else -> 0f
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("导入并确认角色", style = MaterialTheme.typography.titleLarge)
            Text(
                "参考路（REF）决定逻辑时间轴锚点，其余路按各自偏移对齐。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
            uris.forEachIndexed { index, uri ->
                val meta = metadata.getOrNull(index)
                val thumb by produceState<Bitmap?>(initialValue = null, uri) {
                    value = withContext(Dispatchers.IO) { VideoThumbnailReader.read(context, uri) }
                }
                val dragging = dragIndex == index
                val letOffset by animateFloatAsState(
                    targetValue = if (dragging) 0f else letRowOffset(index),
                    animationSpec = tween(220),
                    label = "letRow",
                )
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp)
                        .onSizeChanged { if (rowHeightPx <= 0f) rowHeightPx = it.height.toFloat() }
                        .graphicsLayer {
                            translationY = if (dragging) dragOffsetY else letOffset
                        }
                        .then(if (dragging) Modifier.zIndex(1f) else Modifier),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        Modifier.size(52.dp).clip(RoundedCornerShape(6.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (thumb != null) {
                            Image(
                                bitmap = thumb!!.asImageBitmap(),
                                contentDescription = null,
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop,
                            )
                        }
                    }
                    Column(Modifier.weight(1f)) {
                        Text(
                            meta?.displayName ?: "视频 ${index + 1}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            meta?.let { VideoMetadataLabel.format(it.width, it.height, it.mimeType, it.frameRate, it.bitrateBps) } ?: "未知媒体信息",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    RoleDropdown(roles.getOrNull(index) ?: SourceRole.REF) { role -> onRoleChange(index, role) }
                    Box(
                        Modifier
                            .size(36.dp)
                            .pointerInput(index) {
                                detectDragGestures(
                                    onDragStart = { dragIndex = index; dragOffsetY = 0f; targetIndex = index },
                                    onDrag = { change, drag ->
                                        change.consume()
                                        dragOffsetY += drag.y
                                        val d = dragIndex ?: return@detectDragGestures
                                        val crossed = (abs(dragOffsetY) / rowHeightPx).roundToInt()
                                        val dir = if (dragOffsetY > 0) 1 else if (dragOffsetY < 0) -1 else 0
                                        targetIndex = (d + crossed * dir).coerceIn(0, uris.lastIndex)
                                    },
                                    onDragEnd = {
                                        val d = dragIndex
                                        val t = targetIndex ?: d
                                        if (d != null && t != null && t != d) onReorder(d, t)
                                        dragIndex = null
                                        dragOffsetY = 0f
                                        targetIndex = null
                                    },
                                    onDragCancel = {
                                        dragIndex = null
                                        dragOffsetY = 0f
                                        targetIndex = null
                                    },
                                )
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Default.DragIndicator, "拖动排序", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                TextButton(onClick = onDismiss, modifier = Modifier.weight(1f)) { Text("取消") }
                Button(onClick = onConfirm, modifier = Modifier.weight(1f)) { Text("开始对比") }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RoleDropdown(current: SourceRole, onSelect: (SourceRole) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = !expanded }) {
        OutlinedTextField(
            value = current.label,
            onValueChange = {},
            readOnly = true,
            singleLine = true,
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier
                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                .width(100.dp)
                .height(44.dp),
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            SourceRole.entries.forEach { role ->
                DropdownMenuItem(
                    text = { Text(role.label, style = MaterialTheme.typography.bodyMedium) },
                    onClick = { onSelect(role); expanded = false },
                )
            }
        }
    }
}
