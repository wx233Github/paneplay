package com.guanlan.compare.feature.compare

import android.content.res.Configuration
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Difference
import androidx.compose.material.icons.filled.Gradient
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.ViewColumn
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.guanlan.compare.analysis.referenceDisplayAspect
import com.guanlan.compare.analysis.targetDisplayAspect
import com.guanlan.compare.playback.PerformanceSessionState
import com.guanlan.compare.playback.PlaybackTelemetry
import com.guanlan.compare.playback.SourceRole
import com.guanlan.compare.playback.SyncTelemetry
import com.guanlan.compare.session.ObservationMarker
import com.guanlan.compare.ui.theme.ChoicePillGroup
import com.guanlan.compare.ui.theme.ChoicePillItem
import com.guanlan.compare.ui.theme.Spacing

/** 标记行高＝M3 最小触控高度；不再额外加空气（旧版行距 61dp，两条就吃掉 122dp）。 */
private val MarkerRowHeight = 48.dp

/** 标记行的时码列最小宽：短码长度不一（`7.8s` / `1:23.4` / `1:03:21.4`），列宽定住备注才对得齐。 */
private val MarkerTimeMinWidth = 52.dp

/** 先露几条标记（默认 2 条 + 「展开全部 N 条」整行入口）。 */
private const val MarkerPreviewCount = 2

/** 空备注的占位文案：不写默认备注、也不沿用上一条，避免导出证据时把别人的话当事实读。 */
private const val MarkerNotePlaceholder = "未命名"

/**
 * 像素检视页（取景器 + 托盘）。
 *
 * 版面 = **一条整页滚动的内容流**（自上而下）：画面区 → 状态行 → 检视工具条 → 托盘 → 动作行。
 * 每一块都按自己的内容高度占位，页面整体滚动（`verticalScroll`），**内部不再有任何滚动容器**。
 *
 * 为什么改回整页滚动（2026-10-02 用户拍板）：固定版面的代价是「画面区与托盘互相抢高度」——
 * 画面按内容画幅取到上限时托盘只剩一条空卡，未出帧时又反过来。改成整页滚动后，各块都按内容
 * 高度铺开，谁也不挤谁；顺带解决了「画面带高度与帧盒高度口径不一致 → 两帧被裁」那条缺陷
 * （帧盒高度=画面区高度时 `pairLayerFitScale` 恒为 1，无需缩小，也不会溢出）。
 * ⚠ 代价：控件可能落在首屏之外，要看画面以外的内容必须滚动——这是用户明确选的形态，
 * 不要再退回「固定四带」（那条路径的缺陷见 `docs/design-log.md`）。
 *
 * ①**画面区**：高度由对比层自己决定（`pairLayerHeight`；未出帧时 16:9），
 *   **画面内零覆盖**：冻结时间、标识徽章、性能条一律不压在待判像素上；
 * ②**状态行**：圆点 + 提取中/失败/重采样说明，有文案时才占高度；
 * ③**检视工具条**：五种检查方式**等宽 5 格**（图标 + 短标签）——五格均分即可全可见，不再横向滚动
 *   （横滚会把最后一格推出屏外，2026-10-01 实测「热力图恒在屏外」）；
 * ④**托盘**（**常驻展开、无折叠入口、自己不滚**）：排列/目标/标记与模式参数，参数行一律
 *   「名称在左、控件在右」（复用 [SettingRow]）；
 * ⑤**动作行**：主按钮「保存观察」+ tonal「加标记」，同样在内容流里（整页滚动时随页面移动）。
 *
 * [scrollState] 是**整页**的滚动状态：滚动门据此断言「拖画面、拖托盘，动的都是同一个整页滚动」。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun InspectionPage(
    modifier: Modifier,
    /** 整页滚动的状态：默认自持；测试注入它来精确读滚动量。 */
    scrollState: ScrollState = rememberScrollState(),
    videos: List<CompareVideo>,
    isSeeking: Boolean,
    inspectionMode: InspectionMode,
    onInspectionModeChange: (InspectionMode) -> Unit,
    /** 并排对比的摆放方向：自动（竖屏上下/横屏左右）、上下、左右 */
    pairOrientation: PairOrientation,
    onPairOrientationChange: (PairOrientation) -> Unit,
    blinkIntervalMs: Long,
    onBlinkIntervalChange: (Long) -> Unit,
    overlayOpacity: Long,
    inspectionPair: com.guanlan.compare.analysis.FramePair?,
    performanceStates: Map<String, PerformanceSessionState>,
    readyStates: Map<String, Boolean>,
    playbackTelemetry: Map<String, PlaybackTelemetry>,
    syncTelemetry: Map<String, SyncTelemetry>,
    blockedStates: Map<String, String>,
    offsetsMs: Map<String, Long>,
    onReferenceSourceChange: (String) -> Unit,
    onRoleChange: (String, SourceRole) -> Unit,
    onOffsetChange: (String, Long) -> Unit,
    analysisTargetSource: String?,
    onAnalysisTargetChange: (String) -> Unit,
    onOverlayOpacityChange: (Long) -> Unit,
    inspectionPositionMs: Long,
    isFrameOperationRunning: Boolean,
    markers: List<com.guanlan.compare.session.ObservationMarker>,
    /** 在**冻结位置**建标记：位置由本页回传，存储/反馈/撤销复用 MainActivity 那套 */
    onAddMarkerAtPosition: (Long) -> Unit,
    /** 点「删除标记」：**请求**删除，宿主先进入 3.5 秒行内撤销占位，到点才真正落地 */
    onDeleteMarker: (Int) -> Unit,
    /** 已进入撤销占位、尚未落地的标记；按**实例身份**匹配 */
    pendingMarkerDeletes: List<ObservationMarker> = emptyList(),
    /** 行内占位条「撤销」：恢复到原位置，不触发删除落地 */
    onUndoMarkerDelete: (ObservationMarker) -> Unit = {},
    onUpdateMarkerNote: (Int, String) -> Unit,
    onSeekMarker: (Long) -> Unit,
    onSaveObservation: () -> Unit,
) {
    var editingMarker by remember { mutableStateOf<Pair<Int, String>?>(null) }
    // 标记列表默认只露 [MarkerPreviewCount] 条：标记多时不让它把托盘撑成一条长名单
    var markersExpanded by remember { mutableStateOf(false) }
    val referenceVideo = videos.firstOrNull { it.isReference }
    // 备注编辑态：点输入框以外的区域＝**取消**（丢弃草稿）+ 收键盘；提交仍只归 ✓ / 键盘「完成」。
    // 刻意不做「点外部即提交」——误提交一次就把备注改了，代价比多点一下高（见 MarkerEditRow 的 KDoc）。
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current

    // 检查页只呈现「参考帧 vs 目标帧」：对比层本身就把两帧画在同一格里，其余路再各自成格
    // 只会把控制区推到几屏之外。无目标时退回参考路单格，由工具条下的提示说明未选目标。
    val pairRoute = videos.firstOrNull { it.id == analysisTargetSource } ?: referenceVideo ?: videos.firstOrNull()
    val pairRoutes = listOfNotNull(pairRoute)
    // 排列方向：自动档跟随屏幕形状（竖屏上下、横屏左右）+ 画幅混搭改左右（16:9 配 9:16），显式选择优先
    val pairStacked = resolvePairStacked(
        pairOrientation,
        LocalConfiguration.current.orientation == Configuration.ORIENTATION_PORTRAIT,
        referenceAspect = inspectionPair?.referenceDisplayAspect(),
        targetAspect = inspectionPair?.targetDisplayAspect(),
    )

    // 整页一条内容流：每一块按自己的内容高度占位，内部不再有第二个滚动容器（2026-10-02 用户拍板）。
    // 画面区不再夹高度上限——帧盒高度=画面区高度，`pairLayerFitScale` 因此恒为 1，
    // 既不会溢出被裁，也不需要缩小（曾把「按内容定高的带 + 自然高的帧盒」两个口径拼在一起，真机两帧被裁）。
    Column(
        modifier.fillMaxSize().verticalScroll(scrollState)
            // 键盘避让放在**滚动内容**里（不是外层容器）：外层按键盘高度压缩会让整页被顶掉、下方留一大片空白；
            // 放在这里则页面保持整高，备注输入框照样能滚到键盘上方。
            .imePadding()
            // 只在编辑态挂点按检测，且用 detectTapGestures（只吃点击、拖动自行取消）→ 不抢整页滚动；
            // 子节点（输入框/按钮）的点击先被消费，故点输入框或 ✓ 不会被它拦成「取消」。
            .then(
                if (editingMarker != null) {
                    Modifier.pointerInput(editingMarker) {
                        detectTapGestures {
                            editingMarker = null
                            focusManager.clearFocus()
                            keyboardController?.hide()
                        }
                    }
                } else {
                    Modifier
                },
            ),
    ) {
        // ① 画面区：高度由对比层自己决定。画面内**零覆盖**：
        // 冻结时间、标识徽章、性能条一律不压在待判像素上（2026-10-02 拍板，理由见 docs/design-log.md）。
        // **必须裁剪**：活视频表面比本区大时会把画面画到状态行与工具条上（真机报障「五个对比遮住画面」）。
        Box(
            Modifier.fillMaxWidth().clipToBounds()
                .padding(horizontal = Spacing.page, vertical = Spacing.page),
            contentAlignment = Alignment.Center,
        ) {
            InspectionVisual(
                videos = pairRoutes,
                isSeeking = isSeeking,
                inspectionMode = inspectionMode,
                inspectionPair = inspectionPair,
                pairStacked = pairStacked,
                overlayOpacity = overlayOpacity,
                blinkIntervalMs = blinkIntervalMs,
                performanceStates = performanceStates,
                readyStates = readyStates,
                playbackTelemetry = playbackTelemetry,
                syncTelemetry = syncTelemetry,
                blockedStates = blockedStates,
                offsetsMs = offsetsMs,
                onReferenceSourceChange = onReferenceSourceChange,
                onRoleChange = onRoleChange,
                onOffsetChange = onOffsetChange,
                analysisTargetSource = analysisTargetSource,
            )
        }

        // ②③④⑤ 状态行 / 检视工具条 / 托盘 / 动作行：全部按内容高度铺在同一条流里。
    // 动作行**不再单独钉在屏幕底部**——用户拍板「滑动时整个页面一起动」，
    // 长标记列表把按钮推下去是这种形态的既定行为（旧版把按钮钉住是为了配合固定版面）。
            InspectionFrameStatusLine(
                pair = inspectionPair,
                isFrameOperationRunning = isFrameOperationRunning,
                modifier = Modifier.padding(horizontal = Spacing.page),
            )

            InspectionModeToolbar(
                inspectionMode = inspectionMode,
                onInspectionModeChange = onInspectionModeChange,
                modifier = Modifier.padding(horizontal = Spacing.page, vertical = Spacing.page),
            )

            InspectionTray(
                // 托盘常驻展开、无折叠入口、自己不滚：内容全铺在整页滚动里
                content = {
                    if (analysisTargetSource == null) {
                        TrayHint("未选择分析目标，检查方式无生效对象")
                    }
                    // 模式相关参数：只在当前方式需要时出现（不占常驻高度）
                    if (inspectionMode == InspectionMode.BLINK) {
                        ParamRow("闪烁间隔") {
                            ChoicePillGroup(Modifier.weight(1f)) {
                                listOf(250L, 500L, 1_000L).forEach { interval ->
                                    ChoicePill(
                                        label = "${interval}ms",
                                        selected = blinkIntervalMs == interval,
                                        onClick = { onBlinkIntervalChange(interval) },
                                    )
                                }
                            }
                        }
                    }
                    if (inspectionMode == InspectionMode.OVERLAY) {
                        // 透明度滑杆塞不进右侧（0~100% 需要一条完整拖动距离），
                        // 保留「名称左 / 数值右 + 滑杆在下」：与本页其它参数行同为「名称在左」的形态。
                        SliderRow(
                            label = "对比帧透明度",
                            value = overlayOpacity.toFloat(),
                            onValueChange = { onOverlayOpacityChange(it.toLong()) },
                            valueLabel = "${overlayOpacity}%",
                        )
                    }
                    // 只有并排需要选摆放方向：上下（竖屏默认）每帧占满内容宽，左右省纵向空间
                    if (inspectionMode == InspectionMode.SPLIT) {
                        ParamRow("排列") {
                            ChoicePillGroup(Modifier.weight(1f)) {
                                PairOrientation.entries.forEach { option ->
                                    ChoicePill(
                                        label = option.label,
                                        selected = pairOrientation == option,
                                        onClick = { onPairOrientationChange(option) },
                                    )
                                }
                            }
                        }
                    }
                    // 分析目标：决定对比哪一路（对齐恒为「朝高分辨率那一路」，没有档位可选）。
                    // 右侧最多六路，放不下就在右侧换行——不为了凑单行把选项压成点不中的窄条。
                    ParamRow("分析目标") {
                        FlowRow(
                            Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            videos.filterNot { it.isReference }.forEach { video ->
                                CompactInspectionChip(inspectionVideoLabel(video), selected = video.id == analysisTargetSource) {
                                    onAnalysisTargetChange(video.id)
                                }
                            }
                        }
                    }
                    // 观察标记：时码用**短码**（单位随时长切换，见 [formatMarkerTime]），行内只两枚动作
                    // （跳到该位置 / 删除），备注点一下就在行内改——不再开弹窗，也不再摆三枚无字图标。
                    // 标记多时先露 [MarkerPreviewCount] 条 + 「展开全部 N 条」，展开后靠托盘自身滚动。
                    TrayLabel("观察标记")
                    if (markers.isEmpty()) {
                        TrayHint("暂无标记：在冻结帧上点「加标记」钉下当前位置")
                    } else {
                        val collapsed = !markersExpanded && markers.size > MarkerPreviewCount
                        val rows = if (collapsed) {
                            markers.withIndex().take(MarkerPreviewCount).toList()
                        } else {
                            markers.withIndex().toList()
                        }
                        Column(Modifier.fillMaxWidth()) {
                            rows.forEachIndexed { rowIndex, (index, marker) ->
                                // 是否已进入撤销占位：按**实例身份**匹配（`===`），同内容的另一条不串台
                                val pendingDelete = pendingMarkerDeletes.any { it === marker }
                                // 行内撤销占位槽位：删除后原行向上平移淡出、矮条叠在同一槽位里，
                                // 高度不变（上下行逐像素不动）
                                UndoPlaceholderSlot(
                                    deleted = pendingDelete,
                                    placeholderText = "已删除标记",
                                    onUndo = { onUndoMarkerDelete(marker) },
                                ) { interactable ->
                                    if (editingMarker?.first == index && interactable) {
                                        MarkerEditRow(
                                            positionMs = marker.positionMs,
                                            initialNote = marker.note,
                                            onCommit = { note ->
                                                onUpdateMarkerNote(index, note)
                                                editingMarker = null
                                            },
                                        )
                                    } else {
                                        MarkerRow(
                                            positionMs = marker.positionMs,
                                            note = marker.note,
                                            interactable = interactable,
                                            onSeek = { onSeekMarker(marker.positionMs) },
                                            onEditNote = { editingMarker = index to marker.note },
                                            onDelete = { onDeleteMarker(index) },
                                        )
                                    }
                                }
                                if (rowIndex != rows.lastIndex) {
                                    HorizontalDivider(
                                        color = MaterialTheme.colorScheme.outlineVariant,
                                        thickness = 1.dp,
                                    )
                                }
                            }
                        }
                        if (markers.size > MarkerPreviewCount) {
                            // 整行入口（居中、40dp）：与列表行区分开——它管的是「列表多长」，不是某条标记
                            TextButton(
                                onClick = { markersExpanded = !markersExpanded },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(if (markersExpanded) "收起" else "展开全部 ${markers.size} 条")
                            }
                        }
                    }
                },
            )

        // ⑤ 动作行：主按钮「保存观察」+ 次要「加标记」，同样在内容流里（随整页滚动移动）。
        InspectionActionRow(
            onAddMarker = { onAddMarkerAtPosition(inspectionPositionMs) },
            onSaveObservation = onSaveObservation,
            saveEnabled = !isFrameOperationRunning,
        )
    }
}

/**
 * 画面层：只画对比面（状态行与冻结读数由页面另外叠），**不再自带内层 padding**——
 * 旧版页面 12dp + 画面 12dp 叠成 24dp，比其余内容各缩一圈（真机实测预览块左右比主按钮多缩 12dp）。
 */
@Composable
private fun InspectionVisual(
    videos: List<CompareVideo>,
    isSeeking: Boolean,
    inspectionMode: InspectionMode,
    inspectionPair: com.guanlan.compare.analysis.FramePair?,
    pairStacked: Boolean,
    overlayOpacity: Long,
    blinkIntervalMs: Long,
    performanceStates: Map<String, PerformanceSessionState>,
    readyStates: Map<String, Boolean>,
    playbackTelemetry: Map<String, PlaybackTelemetry>,
    syncTelemetry: Map<String, SyncTelemetry>,
    blockedStates: Map<String, String>,
    offsetsMs: Map<String, Long>,
    onReferenceSourceChange: (String) -> Unit,
    onRoleChange: (String, SourceRole) -> Unit,
    onOffsetChange: (String, Long) -> Unit,
    analysisTargetSource: String?,
) {
    SharedComparisonSurface(
        videos = videos,
        isSeeking = isSeeking,
        // 检查页固定整帧单列：工作区的滚动/同屏/裁剪分格在冻结帧对比下没有意义
        // （裁剪档会把整帧切成局部），对比层自己决定画面怎么排。
        displayMode = ComparisonDisplayMode.SPLIT,
        inspectionMode = inspectionMode,
        inspectionPair = inspectionPair,
        pairStacked = pairStacked,
        blinkIntervalMs = blinkIntervalMs,
        overlayOpacity = overlayOpacity,
        // 画面内**零覆盖**：冻结帧是待判像素，标识徽章与性能条压在上面就是压住了证据
        // （2026-10-02 拍板）。两者在这里硬关，不再由工作区的显示开关透传进来。
        isVideoOverlayEnabled = false,
        performanceOverlayEnabled = false,
        performanceStates = performanceStates,
        readyStates = readyStates,
        playbackTelemetry = playbackTelemetry,
        syncTelemetry = syncTelemetry,
        blockedStates = blockedStates,
        offsetsMs = offsetsMs,
        onReferenceSourceChange = onReferenceSourceChange,
        onRoleChange = onRoleChange,
        onOffsetChange = onOffsetChange,
        analysisTargetSource = analysisTargetSource,
        controls = PerVideoControls.disabled(),
        // 检查页只留双指缩放/平移（冻结帧要看像素级细节），其余手势显式关——
        // 不靠参数默认值：默认值会把音量/进退/双击都打开（真机报障「全关了依旧能用」
        // 的同一根因）。
        gestures = InspectionGestureSettings,
        contentScrollable = false,
        // 检查页是冻结帧观察，画面比例固定适配（原来是 SharedComparisonSurface 的默认值）
        resizeMode = androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT,
        onResizeModeChange = {},
        onReloadSource = {},
    )
}

/**
 * 检查页画面区的状态行（画面与工具条之间），只在**两个异常态**出现：
 *
 * - 提取中（pair 为空且操作在跑）→「正在提取对比帧…」
 * - 提取失败（pair 为空且操作已停）→ 明确失败态 + 原因。**必须与上一态分开**：
 *   旧实现在画面内只写死「正在提取对比帧…」，抽帧失败时 pair 恒为 null，界面就永久停在这一句，
 *   用户看到的是一次不存在的中转等待，而不是失败。
 * - 已就绪 → **什么都不显示**（用户 2026-10-02 拍板去掉「目标帧 1280×720 → 1440×2560（双线性升采样，
 *   宽高比不同已留边）」这类提示：正常看图时它只是一行噪声）。对齐与重采样说明仍写进证据 PNG 头部
 *   （`ObservationEvidenceMetadata.resampleLine`）——那是留档该用的地方，不在屏幕上。
 */
@Composable
private fun InspectionFrameStatusLine(
    pair: com.guanlan.compare.analysis.FramePair?,
    isFrameOperationRunning: Boolean,
    modifier: Modifier = Modifier,
) {
    val text: String
    val isFailure: Boolean
    when {
        pair == null && isFrameOperationRunning -> {
            text = "正在提取对比帧…"
            isFailure = false
        }
        pair == null -> {
            text = "无法提取对比帧：两路视频必须能抽取该时刻的帧"
            isFailure = true
        }
        // 就绪态：不显示任何说明（见上方 KDoc）
        else -> return
    }
    // 状态圆点：进行中用主色、失败用错误色（不只靠文字颜色区分状态）
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(if (isFailure) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary),
        )
        Text(
            text,
            Modifier.padding(start = 6.dp),
            style = MaterialTheme.typography.labelSmall,
            color = if (isFailure) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * 检查页的手势开关：**只留双指缩放/平移**。
 *
 * 冻结帧要看清晰度与伪影，必须能放大到像素级；两帧画在同一格里，缩放天然同步
 * （放大参考帧时目标帧跟到同一区域），因此不需要另做联动开关。
 * 音量/亮度/进退/双击属播放期工具，这里**显式关掉而不是靠默认值**——默认值恰好把
 * 音量/进退/双击都打开，这正是「设置里全关了依旧能用」那个 bug 的同源陷阱。
 */
private val InspectionGestureSettings = com.guanlan.compare.playback.GestureSettings(
    volumeEnabled = false,
    brightnessEnabled = false,
    seekEnabled = false,
    pinchZoomEnabled = true,
    doubleTapSeekEnabled = false,
    doubleTapPlayEnabled = false,
    // 双击在播放页被进退/播放占用；本页两者都关，双击空闲 → 用它复位缩放（回 1.0x 居中），
    // 否则捏大了只能反向捏回（像素级检视没有复位入口等于没有退出手段）。
)

/**
 * 检视工具条：五种检查方式**等宽 5 格**，每格图标 + 短标签。
 *
 * 为什么不是横滚胶囊（旧形态）：320dp 屏下 5 × 76dp + 间隙必然超宽，最后一格被推出屏外
 * （真机实测「热力图恒在屏外」）。等宽 5 格把五种方式一次摆全，代价是标签只能用 2 字
 * （[shortLabel]），200% 字阶下仍放得下。
 * 选中态同时用**填色 + 描边**表达，不只靠颜色（可访问性要求：状态不能只用颜色区分）。
 */
@Composable
private fun InspectionModeToolbar(
    inspectionMode: InspectionMode,
    onInspectionModeChange: (InspectionMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        InspectionMode.entries.forEach { mode ->
            val selected = inspectionMode == mode
            val shape = MaterialTheme.shapes.small
            Column(
                Modifier
                    .weight(1f)
                    .height(56.dp)
                    .clip(shape)
                    .background(
                        if (selected) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceContainerHighest,
                    )
                    .then(
                        if (selected) Modifier.border(1.dp, MaterialTheme.colorScheme.primary, shape)
                        else Modifier,
                    )
                    .clickable { onInspectionModeChange(mode) },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(
                    imageVector = modeIcon(mode),
                    contentDescription = null,
                    tint = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    mode.shortLabel(),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    }
}

/** 工具条格子的短标签：**2 字**——5 格均分 320dp 屏、200% 字阶下也不截断。 */
private fun InspectionMode.shortLabel(): String = when (this) {
    InspectionMode.SPLIT -> "并排"
    InspectionMode.BLINK -> "闪烁"
    InspectionMode.OVERLAY -> "叠加"
    InspectionMode.DIFF -> "差异"
    InspectionMode.HEATMAP -> "热力"
}

/** 工具条格子的图标：示意当前方式看的是什么（都是 `material-icons-extended` 现成图标）。 */
private fun modeIcon(mode: InspectionMode): ImageVector = when (mode) {
    // 两列并排
    InspectionMode.SPLIT -> Icons.Default.ViewColumn
    // 左右交替闪烁
    InspectionMode.BLINK -> Icons.Default.SwapHoriz
    // 两帧叠加
    InspectionMode.OVERLAY -> Icons.Default.Layers
    // 逐像素差异
    InspectionMode.DIFF -> Icons.Default.Difference
    // 差异热力分布
    InspectionMode.HEATMAP -> Icons.Default.Gradient
}

/**
 * 托盘：模式参数 / 排列 / 分析目标 / 观察标记。**常驻展开、没有折叠入口、自己也滚动不了**
 * （2026-10-02 拍板）。
 *
 * 为什么去掉折叠：折叠态只剩一行摘要（排列/目标/标记数），而这三个状态在展开态本来就一眼可见；
 * 收起一次的收益是「多看点画面」，代价是多一个状态、多一条「折叠态把画面压没」的缺陷路径
 * （`InspectionPage` 内层 `fillMaxSize` 曾把画面区挤成 0，真机报障 2026-10-02）。
 *
 * 为什么内容不再自己滚：整页已经是一条滚动流（用户拍板「滑动时整个页面都移动」），
 * 托盘里再套一层同向滚动就会出现「滑这里不动、滑那里才动」的两套手感。
 * 面板高度因此完全由内容决定（wrap-content），标记多时页面变长而不是面板内部滚。
 *
 * 内容顶部留 10dp：托盘是圆角卡片，第一行贴着圆角会被切出缺口。
 */
@Composable
private fun InspectionTray(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth().padding(horizontal = Spacing.page),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            Modifier.padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            content = content,
        )
    }
}

/**
 * 托盘参数行：**名称在左、控件在右**（与控制面板/设置页的 [SettingRow] 同一形态）。
 *
 * 为什么复用它而不是另写一份：这就是项目里「名称左 / 控件右」的唯一实现，另写一份迟早漂移
 * （行高、标签列宽随字阶变宽、200% 字阶下标签折行的处理都在那里）。上下各 4dp 让行高到 48dp。
 */
@Composable
private fun ParamRow(label: String, content: @Composable RowScope.() -> Unit) {
    SettingRow(label, Modifier.padding(vertical = 4.dp), content)
}

/**
 * 托盘内的行标签（分组标题用：全项目只有检查页曾把它染成 primary，语义比其他页重一档）。
 */
@Composable
private fun TrayLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 4.dp),
    )
}

/** 托盘内的一行提示（未选目标、暂无标记）。 */
@Composable
private fun TrayHint(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/**
 * 动作行：唯一常驻主按钮 + 一个次要动作。
 *
 * 旧版「加标记」与「保存观察」同为主按钮、权重相同（截图里加标记甚至更宽），
 * 这里把「加标记」降为 tonal 次要动作，「保存观察」独占剩余宽度且常驻拇指区。
 */
@Composable
private fun InspectionActionRow(
    onAddMarker: () -> Unit,
    onSaveObservation: () -> Unit,
    saveEnabled: Boolean,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier.fillMaxWidth().padding(horizontal = Spacing.page, vertical = Spacing.page),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 建标记不依赖帧操作成败，不加 enabled 门
        FilledTonalButton(onClick = onAddMarker, modifier = Modifier.height(48.dp)) {
            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Text("加标记", Modifier.padding(start = 6.dp))
        }
        Button(
            onClick = onSaveObservation,
            enabled = saveEnabled,
            modifier = Modifier.weight(1f).height(48.dp),
        ) {
            Text("保存观察")
        }
    }
}

@Composable
private fun CompactInspectionChip(label: String, selected: Boolean, onClick: () -> Unit) {
    // 统一到全项目选择器形态（原 M3 FilterChip：带描边的胶囊，选中态靠描边+浅底区分）
    ChoicePillItem(label = label, selected = selected, onClick = onClick)
}

private fun inspectionVideoLabel(video: CompareVideo): String = video.displayLabelWithRole()

/**
 * 标记列表的短时码：**单位随时长切换**，截断到 0.1 秒（不四舍五入）。
 *
 * 时长 < 1 分钟 → `7.8s`；1 分钟 – 1 小时 → `1:23.4`；≥ 1 小时 → `1:03:21.4`。
 *
 * 为什么截断而不是四舍五入：59.96 秒若进位成 `1:00.0`，就等于把「不到一分钟」说成一分钟。
 * 为什么列表不用毫秒：列表是**索引**（找到那条、跳过去），点一下就跳，毫秒在存档与导出证据里；
 * 全毫秒的 `00:07.804` 里 5 个字符是精度装饰，宽度是备注的 3 倍，反而成了视觉主体。
 * 存档与导出证据仍用毫秒原始值，只有这里改显示。
 */
internal fun formatMarkerTime(positionMs: Long): String {
    val tenths = positionMs.coerceAtLeast(0L) / 100L
    val hours = tenths / 36_000L
    val minutes = (tenths / 600L) % 60L
    val seconds = (tenths / 10L) % 60L
    val tenth = tenths % 10L
    return when {
        hours > 0L -> "%d:%02d:%02d.%d".format(hours, minutes, seconds, tenth)
        minutes > 0L -> "%d:%02d.%d".format(minutes, seconds, tenth)
        else -> "%d.%ds".format(seconds, tenth)
    }
}

/**
 * 标记行：等宽短时码 + 备注（点一下就地改）+ 两枚动作（跳到该位置 / 删除），行高＝最小触控 48dp。
 *
 * 整行可点＝跳到该位置；备注自己那一层可点＝就地编辑（内层优先，不会误触跳转）。
 * 备注空时显示灰字「未命名」——不写默认备注，也不沿用上一条（否则导出证据时容易被当成事实）。
 *
 * @param interactable 该行是否处于可交互态；进入撤销占位时传 false，行内跳转/编辑/删除三处点击
 *   **全部关闭**（`enabled = false` 后语义上标 Disabled，且不再消费点击）
 */
@Composable
private fun MarkerRow(
    positionMs: Long,
    note: String,
    interactable: Boolean,
    onSeek: () -> Unit,
    onEditNote: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = MarkerRowHeight)
            .clickable(enabled = interactable, onClick = onSeek),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MarkerTimecode(positionMs)
        Text(
            note.ifBlank { MarkerNotePlaceholder },
            Modifier
                .weight(1f)
                .clickable(enabled = interactable, onClick = onEditNote)
                .padding(start = 8.dp, end = 4.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodyMedium,
            color = if (note.isBlank()) {
                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
            } else {
                MaterialTheme.colorScheme.onSurface
            },
        )
        // 「跳转」用文字按钮：一行里放两枚无字图标时，◎（定位）与 ✕（关闭）都要靠猜
        TextButton(onClick = onSeek, enabled = interactable) {
            Text("跳转", style = MaterialTheme.typography.labelLarge)
        }
        IconButton(onClick = onDelete, enabled = interactable) {
            Icon(
                Icons.Default.Delete,
                "删除标记",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/** 标记行的时码列：等宽 + 次级色（备注才是主体），列宽用 [MarkerTimeMinWidth] 定住以便备注对齐。 */
@Composable
private fun MarkerTimecode(positionMs: Long) {
    Text(
        formatMarkerTime(positionMs),
        Modifier.widthIn(min = MarkerTimeMinWidth),
        style = MaterialTheme.typography.bodySmall,
        fontFamily = FontFamily.Monospace,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/**
 * 备注就地编辑行：输入框自动获焦（否则点开还要再点一次输入框），✓ 保存。
 * 不做「点其它地方即提交」——误提交一次就把备注改了，代价比多点一下 ✓ 高。
 */
@Composable
private fun MarkerEditRow(positionMs: Long, initialNote: String, onCommit: (String) -> Unit) {
    var draft by remember(initialNote) { mutableStateOf(initialNote) }
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }
    Row(
        Modifier.fillMaxWidth().heightIn(min = MarkerRowHeight),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MarkerTimecode(positionMs)
        OutlinedTextField(
            value = draft,
            onValueChange = { draft = it },
            Modifier.weight(1f).padding(start = 8.dp).focusRequester(focusRequester),
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyMedium,
            placeholder = { Text(MarkerNotePlaceholder, style = MaterialTheme.typography.bodyMedium) },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onCommit(draft) }),
        )
        IconButton(onClick = { onCommit(draft) }) {
            Icon(
                Icons.Default.Check,
                "保存备注",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

/** 检查方式数值滑杆行：label 左、mono 百分比右，与控制面板行风格一致 */
@Composable
private fun SliderRow(label: String, value: Float, onValueChange: (Float) -> Unit, valueLabel: String) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
            Text(valueLabel, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
        }
        Slider(value = value, onValueChange = onValueChange, valueRange = 0f..100f)
    }
}
