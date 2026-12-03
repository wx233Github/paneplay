package com.paneplay.feature.compare

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.unit.dp
import androidx.media3.ui.PlayerView
import com.paneplay.diagnostics.RuntimeLog
import com.paneplay.media.VideoMetadataLabel
import com.paneplay.playback.SourceRole
import com.paneplay.playback.VideoDynamicRange
import com.paneplay.ui.theme.MediaTokens
import com.paneplay.ui.theme.rememberReducedMotion

/**
 * 性能条上提量：视频标识条自带 bottom padding 10dp，性能条 Row 自带 vertical 5dp，
 * 两者叠加是 15dp 空档。上提 -(10 + 5 - 目标间隙 4) = -11dp 收敛到约 4dp 紧贴。
 * 原为 -6dp（只回收了徽章底 padding）→ 实测视觉间隙 9dp，用户报「两个条间距大」。
 */

/**
 * 顶部两层 overlay 的水平内缩（**唯一真源**）。
 *
 * 真机报障「视频标识条和性能条左侧没有对齐」：标识条内容起点由它自己的外层
 * `padding(start = 10.dp)` 决定，而性能条起点 = 自身内层 `padding(horizontal = 8.dp)`
 * 再加外层补的 `padding(start = 10.dp)`——两条各算各的，于是永远差 2dp（徽章不在时差 8dp）。
 * 现在两条都读这一个常量，任何一条改内缩都会让 `VideoBadgeLayoutTest.leftEdgesAlign` 变红。
 */
internal val OverlayHorizontalInset = 10.dp
internal val PerformanceStripOverlapOffset = (-11).dp

@Composable
internal fun VideoMetadataOverlay(
    video: CompareVideo,
    onRoleChange: (String, SourceRole) -> Unit,
    interactive: Boolean = true,
    detached: Boolean = false,
    /** 只显示「独立」标记（视频标识关闭时）：省略参数详情，徽章只占角色点+独立 */
    hideDetails: Boolean = false,
    /** 连角色圆点也省掉（只有性能条陪同的那一档不需要角色信息，只报独立状态） */
    markOnly: Boolean = false,
    /**
     * 切片/整帧路径的单行形态：**只报分辨率**、不补水平内缩与行宽（由外层单行 Row 统一给），
     * 纵向收到 6dp。用户拍板「标识只保留分辨率、漂移」——编码/帧率/码率/动态范围在这一档不显示。
     */
    compact: Boolean = false,
) {
    var showRoleDialog by remember(video.id) { mutableStateOf(false) }
    val allDetails = if (compact) {
        video.metadata?.let { "${it.width}×${it.height}" }
            ?: video.player.videoSize.let { if (it.width > 0 && it.height > 0) "${it.width}×${it.height}" else null }
            ?: ""
    } else {
        video.metadata?.let { m ->
            val base = VideoMetadataLabel.format(
                m.width, m.height, m.mimeType, m.frameRate,
                // 只用容器元数据声明码率（用户拍板：不做实时/平均覆盖）
                m.bitrateBps,
            )
            // 动态范围标注：非 SDR/UNKNOWN 时显式标出（观察工具对信号档位敏感）
            val rangeLabel = when (m.dynamicRange) {
                VideoDynamicRange.DOLBY_VISION -> " · 杜比视界"
                VideoDynamicRange.HDR10 -> " · HDR10"
                VideoDynamicRange.HLG -> " · HLG"
                else -> ""
            }
            (base + rangeLabel)
        }
            ?: video.player.videoSize.height.takeIf { it > 0 }?.let { "${it}p" }
            ?: ""
    }
    val details = if (hideDetails) "" else allDetails
    // 徽标统一●；色系区分角色：参考青/超分橙/补帧粉/未分配灰（参考不再有文字，靠色系+固定位呈现）
    Row(
        // compact 档不自己补水平内缩、也不撑满行宽——单行排版由外层 Row 统一给（否则两条各补一次会错位）
        if (compact) {
            Modifier
        } else {
            Modifier.fillMaxWidth().padding(
                start = OverlayHorizontalInset,
                top = 6.dp,
                end = OverlayHorizontalInset,
                bottom = 10.dp,
            )
        },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 左侧信息徽章：● 圆点 + 角色 + 参数；点击可分配角色
        Surface(
            modifier = Modifier
                .then(if (interactive) Modifier.clickable { showRoleDialog = true } else Modifier),
            shape = RoundedCornerShape(6.dp),
            color = MediaTokens.mediaBadge,
        ) {
            Row(Modifier.padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                if (!markOnly) {
                    Text("●", color = MediaTokens.roleColor(video.role), style = MaterialTheme.typography.labelSmall)
                }
                if (details.isNotEmpty()) {
                    Text(" · $details", color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.labelSmall)
                }
                // 独立标记并入标识条同一行；淡入淡出避免整条徽章跳（开关/控件显隐时）
                androidx.compose.animation.AnimatedVisibility(
                    visible = detached,
                    enter = androidx.compose.animation.fadeIn(
                        animationSpec = androidx.compose.animation.core.tween(180),
                    ) + androidx.compose.animation.expandHorizontally(
                        animationSpec = androidx.compose.animation.core.tween(180),
                    ),
                    exit = androidx.compose.animation.fadeOut(
                        animationSpec = androidx.compose.animation.core.tween(140),
                    ) + androidx.compose.animation.shrinkHorizontally(
                        animationSpec = androidx.compose.animation.core.tween(140),
                    ),
                ) {
                    Text(
                        // markOnly（只开性能条那一档）时省掉前置的分隔点
                        if (markOnly) "独立" else " · 独立",
                        color = Color.White.copy(alpha = 0.9f),
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
        }
    }
    if (showRoleDialog) {
        AlertDialog(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            onDismissRequest = { showRoleDialog = false },
            title = { Text("选择角色") },
            text = {
                Column {
                    SourceRole.entries.forEach { role ->
                        // REF 路不可清除（锚恒定）；非 REF 可选"未分配"清除已分配角色
                        val disabled = video.isReference && role == SourceRole.UNASSIGNED
                        TextButton(
                            modifier = Modifier.fillMaxWidth(),
                            enabled = !disabled,
                            onClick = { onRoleChange(video.id, role); showRoleDialog = false },
                        ) {
                            Text(
                                role.label,
                                modifier = Modifier.fillMaxWidth(),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Start,
                            )
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { showRoleDialog = false }) { Text("取消") } },
        )
    }
}

@Composable
internal fun PerformanceStrip(
    performance: com.paneplay.playback.PerformanceSessionState?,
    telemetry: com.paneplay.playback.PlaybackTelemetry,
    sync: com.paneplay.playback.SyncTelemetry,
    sourceFrameRate: Float?,
    isReady: Boolean,
    isPlaying: Boolean,
    /** 独立标记并入本行（「只开性能条」那一档；独立路且视频标识关时），落在**末位** */
    trailingDetached: Boolean = false,
    /**
     * 切片/整帧路径的单行形态：不撑满行宽、不补水平内缩（外层单行 Row 统一给），纵向收到 6dp。
     * 与 [driftOnly] 配套使用。
     */
    compact: Boolean = false,
    /** 只报漂移（切片/整帧的单行标识；用户拍板「只保留分辨率、漂移」，fps/掉帧在这一档不显示） */
    driftOnly: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val display = com.paneplay.playback.PerformanceDisplayPolicy.build(
        performance,
        telemetry,
        sync,
        sourceFrameRate,
        isReady,
        isPlaying,
    )
    // 长按导航有明确动作标签（快进/回看/前进）时整行冻结为单胶囊，免 fps/漂移每 350ms 横跳（「徽章横跳」真身）；
    // 纯 seek/步进/纠偏这类无动作标签的短导航不冻结——直接显示实时徽章（很快，不引入「定位中」僵停观感）
    // 长按提示已统一由**视频居中的倍率徽章**承担（HoldSpeedBadge）；性能条不再重复显示
    // 同一件事——原先前者把 fps/掉帧/漂移整行顶掉，等于一条提示换掉三条读数。
    val liveDriftMs = kotlin.math.abs(sync?.driftMs ?: 0L)
    val statusColor = when {
        telemetry.errorMessage != null -> MediaTokens.statusError
        liveDriftMs >= 100L -> MediaTokens.statusWarning
        else -> Color.White
    }
    // 漂移/状态色平滑过渡：播放中颜色瞬跳刺眼（300ms 标准过渡；减动效用 snap 直切）
    val colorSpec: androidx.compose.animation.core.FiniteAnimationSpec<Color> =
        if (rememberReducedMotion()) androidx.compose.animation.core.snap() else androidx.compose.animation.core.tween(300)
    val animatedFpsColor by androidx.compose.animation.animateColorAsState(statusColor, colorSpec, label = "perfFps")
    // 左内缩取共享常量，使首枚胶囊与标识条左边缘齐平（改前是 8dp，比标识条少 2dp）
    Row(
        // compact 档（切片/整帧单行）不撑满行宽、不补水平内缩：由外层 Row 统一补一次，
        // 否则徽章与性能条各补一次、两条左缘会错开
        modifier = if (compact) {
            modifier
        } else {
            modifier.fillMaxWidth().padding(
                start = OverlayHorizontalInset,
                top = 5.dp,
                end = 8.dp,
                bottom = 5.dp,
            )
        },
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        // driftOnly 档只报漂移（用户拍板：切片/整帧的标识只保留「分辨率 · 漂移」）
        if (!driftOnly) {
            PerfCapsule("${display.actualFps} fps", animatedFpsColor)
            if (display.droppedFrames != "--") PerfCapsule("掉帧 ${display.droppedFrames}", Color.White)
        }
        // seek/缓冲期间 liveSync 断开会让漂移与 "--" 互切：保留最后已知字串和
        // 稳定不透明度；缓冲只是状态胶囊的职责，不再驱动漂移文字/颜色闪烁
        val lastDriftText = remember { mutableStateOf("--") }
        if (display.drift != "--") lastDriftText.value = display.drift
        val stableDriftColor by androidx.compose.animation.animateColorAsState(
            targetValue = when {
                telemetry.errorMessage != null -> MediaTokens.statusError
                liveDriftMs >= 100L -> MediaTokens.statusWarning
                else -> MediaTokens.statusNormal
            },
            animationSpec = colorSpec,
            label = "stableDrift",
        )
        PerfCapsule("漂移 ${lastDriftText.value}", stableDriftColor)
        // 「独立」并入本行**末位**（用户拍板：只在性能条陪同那一档出现）：
        // 与「视频标识开」时那枚同样走淡入淡出/水平展开，形态一致。
        androidx.compose.animation.AnimatedVisibility(
            visible = trailingDetached,
            enter = androidx.compose.animation.fadeIn(
                animationSpec = androidx.compose.animation.core.tween(180),
            ) + androidx.compose.animation.expandHorizontally(
                animationSpec = androidx.compose.animation.core.tween(180),
            ),
            exit = androidx.compose.animation.fadeOut(
                animationSpec = androidx.compose.animation.core.tween(140),
            ) + androidx.compose.animation.shrinkHorizontally(
                animationSpec = androidx.compose.animation.core.tween(140),
            ),
        ) {
            PerfCapsule("独立", Color.White.copy(alpha = 0.9f))
        }
    }
}

@Composable
private fun PerfCapsule(
    text: String,
    contentColor: Color,
) {
    Surface(shape = RoundedCornerShape(6.dp), color = MediaTokens.mediaBadge) {
        Text(
            text,
            Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
            style = MaterialTheme.typography.labelSmall,
            color = contentColor,
            fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
        )
    }
}

/** 工作区 PlayerView 登记表（videoId→view，主线程访问）：瞬态表面拆除时把 player 归还给它 */
internal object WorkspaceSurfaceRegistry {
    val views = mutableMapOf<String, androidx.media3.ui.PlayerView>()

    /** 瞬态表面（检查页/全屏预览）登记表：用于在返回手势提交时提前收回表面所有权 */
    val transientViews = mutableMapOf<String, androidx.media3.ui.PlayerView>()

    /**
     * 把 player 从瞬态表面收回工作区表面。**必须在提交滑出一开始调用**：
     * 等到瞬态 View 自己销毁时（真机日志实锤比换页晚 69ms）工作区已经露出，
     * 那一下「清 surface + 重绑」就是检查页返回的闪。
     * 收回后瞬态 View 的 player 字段已是 null，其 onRelease 与迟到的表面销毁回调
     * 都被 PlayerView.setPlayer 的同实例守卫早退（1.11.0 字节码 this.player == player → return，升级后已复核），
     * 不会再二次清 surface。
     */
    /** 已提前收回工作区的瞬态路（取消手势时要还回去，否则检查页画面空白） */
    private val reclaimed = mutableSetOf<String>()

    /**
     * 预热记录：重绑之后解码器要重新出帧（真机抽帧实测约 150ms，暂停态亦然，
     * 因为换 surface 会 flush 解码器并从关键帧重解）。这段时间工作区格子是**纯黑**，
     * 所以滑出动画必须等这些路真的画出新帧才能起跳，否则露出来的就是黑块。
     */
    var warmSinceMs = 0L
        private set
    var warmIds: List<String> = emptyList()
        private set

    /** 把检查页瞬态表面的 player 收回工作区 View（幂等：已收回的路直接跳过） */
    fun reclaimToWorkspace() {
        val queue = ArrayDeque<String>()
        for ((videoId, transientView) in transientViews.entries) {
            if (videoId in reclaimed) continue
            val player = transientView.player ?: views[videoId]?.player ?: continue
            transientView.player = null // 断绑瞬态表面（同实例守卫使后续拆除回调早退）
            reclaimed.add(videoId)
            queue.addLast(videoId)
            RuntimeLog.log("pv:$videoId reclaim")
        }
        if (queue.isEmpty()) return
        // 重绑**按帧分摊**：4 路在同一帧内 clear+rebind 会让提交动画开头掉 2~4 帧
        // （真机日志实锤：reclaim 后 300ms 内 jank 33/33/82ms）。瞬态表面已先全部断绑，
        // 工作区 SurfaceView 仍显示各自最后一帧，且此刻被检查页盖着 → 逐帧重绑不可见
        val choreographer = android.view.Choreographer.getInstance()
        object : android.view.Choreographer.FrameCallback {
            override fun doFrame(frameTimeNanos: Long) {
                val videoId = queue.removeFirstOrNull() ?: return
                views[videoId]?.let { workspaceView ->
                    val player = workspaceView.player
                    if (player != null) {
                        workspaceView.player = null // 绕开同实例早退，强制走完整 setPlayer 重绑
                        workspaceView.player = player
                    }
                }
                if (!queue.isEmpty()) choreographer.postFrameCallback(this)
            }
        }.also { choreographer.postFrameCallback(it) }
        warmSinceMs = android.os.SystemClock.elapsedRealtime()
        warmIds = queue.toList()
    }

    /** 该路是否已提前收回（true=已收回，拆除时不必再归还一次） */
    fun takeReclaimed(videoId: String): Boolean = reclaimed.remove(videoId)

    /** 提交滑出被新手势取消：检查页还要继续显示，把表面还给瞬态 View */
    fun reacquireTransient() {
        warmSinceMs = 0L
        warmIds = emptyList()
        for (videoId in reclaimed.toList()) {
            reclaimed.remove(videoId)
            val transientView = transientViews[videoId]
            val player = views[videoId]?.player
            // 两个前置条件任一不满足，表面就还不回去——检查页会停在旧帧/空白，
            // 而这是「取消返回手势」才走到的路径（难复现）。原先 continue 无声，
            // 现场只剩「画面黑了」这一个观测；补一行日志让这条分支可取证。
            if (transientView == null || player == null) {
                RuntimeLog.log(
                    "pv:$videoId reacquire-skip transient=${transientView != null} player=${player != null}",
                )
                continue
            }
            transientView.player = null
            transientView.player = player
            RuntimeLog.log("pv:$videoId reacquire")
        }
    }
}
