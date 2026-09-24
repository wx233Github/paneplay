package com.guanlan.compare

import android.content.ContentValues
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import androidx.lifecycle.lifecycleScope
import com.guanlan.compare.analysis.AnalysisOperation
import com.guanlan.compare.analysis.DifferenceImageGenerator
import com.guanlan.compare.analysis.FramePairExtractor
import com.guanlan.compare.analysis.HeatmapGenerator
import com.guanlan.compare.diagnostics.RuntimeLog
import com.guanlan.compare.export.ObservationEvidenceMetadata
import com.guanlan.compare.export.ObservationPngComposer
import com.guanlan.compare.feature.compare.InspectionMode
import com.guanlan.compare.feedback.OperationFeedback
import com.guanlan.compare.media.VideoMetadataLabel
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * MainActivity 的导出与诊断职责（原 MainActivity.kt 内的成员函数，逐字搬迁）：
 * 观察证据导出、崩溃报告与运行日志导出、内存归因读数、无障碍状态诊断日志。
 *
 * 状态所有权仍在 MainActivity：这里只放行为，字段与状态机不搬家。
 */

internal fun MainActivity.logAccessibilityState() {
    val am = getSystemService(android.view.accessibility.AccessibilityManager::class.java)
    val services = am?.getEnabledAccessibilityServiceList(
        android.accessibilityservice.AccessibilityServiceInfo.FEEDBACK_ALL_MASK,
    )?.joinToString(",") { it.resolveInfo?.serviceInfo?.name ?: "?" } ?: ""
    val contentCapture = getSystemService(android.view.contentcapture.ContentCaptureManager::class.java)
        ?.isContentCaptureEnabled == true
    RuntimeLog.log(
        "a11y: enabled=${am?.isEnabled == true} " +
            "touchExploration=${am?.isTouchExplorationEnabled == true} " +
            "contentCapture=$contentCapture services=[$services]",
    )
}

/**
 * 内存**归因**读数（每心跳一行）。
 *
 * 崩溃报告只有崩溃那一瞬的 footprint：`Failed to allocate a 40 byte allocation ...
 * <1% of heap free after GC` 说明堆被**存活对象**占满，但看不出占的是哪一类。
 * 本机无 Profiler，这里用系统自带的分类统计直接给答案：
 * - `graphics` 大 → 位图/Surface（预览帧、缩略图、PlayerView 表面）；
 * - `java` 大 → 堆对象（无界集合/状态）；
 * - `native` 大 → 解码器与原生缓冲（ExoPlayer/MediaCodec）；
 * - `a11y` 打开 → Compose 每帧给整棵语义树建快照（崩溃点正在 `updateSemanticsNodesCopyAndPanes`）。
 */
internal fun MainActivity.memoryAttributionLine(playerCount: Int): String {
    val info = android.os.Debug.MemoryInfo()
    runCatching { android.os.Debug.getMemoryInfo(info) }
    fun stat(key: String) = info.getMemoryStat(key).toLongOrNull()?.div(1024) ?: -1L
    val accessibility = runCatching {
        (getSystemService(android.content.Context.ACCESSIBILITY_SERVICE) as? android.view.accessibility.AccessibilityManager)
            ?.isEnabled == true
    }.getOrDefault(false)
    val previewBytes = seekPreviewCache.approximateByteCount() shr 20
    val thumbBytes = HomeScreenThumbnailCacheSize() shr 20
    // logQ=写盘队列积压：日志开着时这是 Java 堆增长的直接嫌疑（无界队列 + 每行一次文件开关）
    val logQueue = com.guanlan.compare.diagnostics.RuntimeLog.queueDepth()
    return "mem pss=${info.totalPss shr 10}M java=${stat("summary.java-heap")}M logQ=$logQueue " +
        "native=${stat("summary.native-heap")}M graphics=${stat("summary.graphics")}M " +
        "code=${stat("summary.code")}M a11y=$accessibility " +
        "preview=${previewBytes}M thumb=${thumbBytes}M players=$playerCount"
}

/** 缩略图 LruCache 占用（MB）：与预览帧并列，用来分辨是哪一类位图在涨。 */
internal fun MainActivity.HomeScreenThumbnailCacheSize(): Long =
    com.guanlan.compare.feature.home.ThumbnailCache.byteCount()

internal fun MainActivity.exportCrashReport() {
    if (exportInFlight) return
    val report = crashReporter.exportableReport()
    // 用与弹窗显示一致的文件名（弹窗显示的就是这个路径）
    val name = crashReportFileName
    if (report.isBlank()) {
        statusMessage = "无崩溃记录（本次未捕获系统级异常退出）"
        return
    }
    exportInFlight = true
    lifecycleScope.launch(Dispatchers.Main) {
        val path = writeToDownloads(name, report)
        // 反馈必须走设置 Dialog 自己的 exportFeedback（Dialog 窗口内的 AlertDialog）。
        // 写 statusMessage 不行：它的宿主 TopLevelSnackbarHost 是 Popup，层级低于
        // Dialog 窗口（AGENTS 已记），设置页开着时提示被整个盖住等于没提示。
        if (path != null) {
            // 导出后清报告：否则同一份旧报告每次导出都跟着带，把「这次有没有崩」
            // 淹没（真机上连续几轮导出的都是同一条 15:35 的旧报告）。
            crashReporter.clear()
            // 面包屑随崩溃报告一起清：它只在「有崩溃要排查」时才有意义，留着会让下次导出
            // 又读到这份旧记录（与 last_report 复活是同一类问题）。注意**不能**在导出运行日志
            // 时清它（那条路 line 98 不碰）——崩溃后面包屑必须还在，报告才读得到崩在哪一步。
            com.guanlan.compare.diagnostics.CrashBreadcrumb.clear()
            crashReportAvailable = false
            // 换新文件名：下一次导出是一个新路径（弹窗显示的那个）
            crashReportFileName = newCrashReportName()
        }
        exportInFlight = false
        exportFeedback = if (path != null) {
            "崩溃报告已导出（记录已清除）\n完整路径：$path"
        } else {
            "崩溃报告导出失败"
        }
    }
}

/**
 * 写到 Download/，返回可照抄的绝对路径（挂起在 IO 线程）。
 *
 * 必须回读 DisPLAY_NAME 而不是用请求名拼路径：MediaStore 遇到同名会自动改名
 * （追加 "(1)"），拼出来的路径指向一个不存在的文件。
 */
internal suspend fun MainActivity.writeToDownloads(name: String, content: String): String? =
    withContext(Dispatchers.IO) {
        runCatching {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                put(MediaStore.MediaColumns.MIME_TYPE, "text/plain")
                put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            }
            val uri = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: return@runCatching null
            contentResolver.openOutputStream(uri)?.use { it.write(content.toByteArray()) }
            exportedFilePath(uri, name)
        }.getOrNull()
    }

@Suppress("DEPRECATION")
internal fun MainActivity.exportedFilePath(uri: Uri, fallbackName: String): String {
    val actualName = runCatching {
        contentResolver.query(
            uri,
            arrayOf(MediaStore.MediaColumns.DISPLAY_NAME),
            null,
            null,
            null,
        )?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
    }.getOrNull() ?: fallbackName
    val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
    return File(downloads, actualName).absolutePath
}


/**
 * 导出**缩略图诊断**：把面包屑里的 `thumb:` 读数写到 Downloads。
 *
 * ## 为什么需要它（2026-09-23）
 *
 * 面包屑是缩略图链路唯一的「走到哪一步、算出什么数」现场，而它原先**只能在崩溃报告里导出**
 * —— `exportCrashReport` 开头就判 `report.isBlank()` 直接返回。于是「不崩溃但有异常表现」
 * （例如 DV 视频缩略图全黑）时，用户手上没有任何导出路径，只能靠肉眼描述，排查只能靠猜。
 *
 * 只挑 `thumb:` 行：其余面包屑（播放、手势等）与本问题无关，混进来会稀释注意力。
 * 同时导出**环境头**（包信息 / 解码模式 / 缓存占用），因为「解码模式」直接影响取帧走哪个解码器。
 */
internal fun MainActivity.exportThumbnailDiagnostic() {
    if (exportInFlight) return
    exportSeq++
    val name = "guanlan-thumb-diag_" +
        SimpleDateFormat("MMdd-HHmm", Locale.US).format(Date()) + "_" + exportSeq + ".txt"
    val breadcrumb = com.guanlan.compare.diagnostics.CrashBreadcrumb.dump(maxLines = 400)
    val thumbLines = breadcrumb.lineSequence()
        .filter { it.contains("thumb:") }
        .toList()
    val content = buildString {
        appendLine("观澜缩略图诊断 ${BuildConfig.VERSION_NAME} · ${BuildConfig.BUILD_TYPE}")
        appendLine("设备: ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL} · API ${android.os.Build.VERSION.SDK_INT}")
        runCatching {
            val info = packageManager.getPackageInfo(packageName, 0)
            val installed = SimpleDateFormat("MM-dd HH:mm:ss", Locale.US).format(Date(info.lastUpdateTime))
            appendLine("包: v${info.versionName} (${info.versionCode}) · 安装于 $installed")
        }
        appendLine("解码模式: ${decoderMode.label}")
        appendLine("缓存算法版本: ${com.guanlan.compare.media.thumb.ThumbnailProtocol.CACHE_ALGORITHM_VERSION}")
        // 服务进程是否活着：它死了才会走「绑定失败/超时」，是判「GL 抓帧崩过」的关键旁证
        appendLine("最近一次抽帧读数: ${com.guanlan.compare.media.VideoThumbnailReader.lastDiagnostic}")
        appendLine("--- thumb: 读数（共 ${thumbLines.size} 行；末尾即最近一次）---")
        if (thumbLines.isEmpty()) {
            appendLine("（无。可能本次启动还没进过首页，或读数已被导出清除）")
        } else {
            thumbLines.forEach { appendLine(it) }
        }
    }
    exportInFlight = true
    lifecycleScope.launch(Dispatchers.Main) {
        val path = writeToDownloads(name, content)
        exportInFlight = false
        if (path != null) {
            // ⚠ 刻意**不清**面包屑：诊断导出可能连做几次（复现后再导出），清掉就没得导了。
            exportFeedback = "缩略图诊断已导出\n完整路径：$path"
        } else {
            exportFeedback = "缩略图诊断导出失败（写 Downloads 被拒绝）"
        }
    }
}


internal fun MainActivity.exportRuntimeLog() {
    if (exportInFlight) return
    val runtimeLog = com.guanlan.compare.diagnostics.RuntimeLog
    val buffered = runtimeLog.bufferedCount()
    val dropped = runtimeLog.droppedCount()
    exportSeq++
    // 文件名带会话序号：同一分钟内导多份时靠时间戳分不出哪份是「复现卡顿那次」
    val name = "guanlan-runtime-log_" +
        SimpleDateFormat("MMdd-HHmm", Locale.US).format(Date()) + "_" + exportSeq + ".txt"
    val content = buildString {
        appendLine("观澜运行日志 ${BuildConfig.VERSION_NAME} · ${BuildConfig.BUILD_TYPE}")
        appendLine(runtimeLogContextHeader())
        appendLine("--- 日志完整性 ---")
        appendLine("本次缓冲 $buffered 行（上限 ${runtimeLog.CAP}）；丢弃 $dropped 行")
        if (dropped > 0) {
            appendLine("⚠ 有丢行：队列积压或缓冲溢出，更早的行已被冲掉，因果链可能不完整")
        }
        appendLine("注意：日志不跨重启（每次启动清空），且只保留最近约 10.7 分钟")
        appendLine("--- 运行日志 ---")
        appendLine(runtimeLog.dump())
        // 用 exportableReport：native 崩溃/低内存被杀没有 Java 栈，回落系统级退出摘要
        crashReporter.exportableReport().takeIf { it.isNotBlank() }?.let { report ->
            appendLine("--- 崩溃报告 ---")
            appendLine(report)
        }
    }
    // 导出运行日志也清掉崩溃报告：不加这一步时，旧报告会随每一份运行日志反复出现，
    // 把「这次有没有崩」淹没（连续几份日志里的都是同一条 15:35 的旧报告，
    // 而清逻辑原先只挂在「导出崩溃报告」那条路上，那条路你从没走过）。
    val clearedCrashReport = crashReportAvailable
    if (crashReportAvailable) {
        crashReporter.clear()
        crashReportAvailable = false
    }
    exportInFlight = true
    // 落到 Download/ 固定目录（原走分享选择器，落点每次不定，脚本取不到）
    lifecycleScope.launch(Dispatchers.Main) {
        val path = writeToDownloads(name, content)
        runtimeLog.clear()
        exportInFlight = false
        exportFeedback = if (path != null) {
            buildString {
                appendLine("运行日志已导出（$buffered 行，记录已清除）")
                if (clearedCrashReport) appendLine("崩溃报告一并清除")
                append("完整路径：$path")
            }
        } else {
            "运行日志导出失败"
        }
    }
}

/** 导出头：设备/系统/会话上下文，让日志脱离手机也能读因果 */
internal fun MainActivity.runtimeLogContextHeader(): String {
    val b = StringBuilder()
    b.appendLine("设备: " + android.os.Build.MANUFACTURER + " " + android.os.Build.MODEL +
        " (" + android.os.Build.VERSION.RELEASE + " API " + android.os.Build.VERSION.SDK_INT + ")")
    // 包标识：versionName + 安装时间——每次覆盖安装都会变，日志一眼判定新旧包（旧包排查成本过高）
    runCatching {
        val info = packageManager.getPackageInfo(packageName, 0)
        val installed = java.text.SimpleDateFormat("MM-dd HH:mm:ss", java.util.Locale.CHINA)
            .format(java.util.Date(info.lastUpdateTime))
        b.appendLine("包: v" + info.versionName + " (" + info.versionCode + ") · " + BuildConfig.BUILD_TYPE + " · 安装于 " + installed)
    }
    b.appendLine("布局: $displayMode · 异步: $allSourcesAsync · 音频: 全部出水 · " +
        "速度: " + "%.1f".format(playbackSpeed) + "x · 长按: " + "%.1f".format(holdSpeed) + "x")
    b.appendLine("参考路: $referenceSource · 方向: $screenOrientationPref · 工具栏自动循环: " + if (autoReplay) "开" else "关")
    b.appendLine("解码: ${decoderMode.label} · 步进: ${if (stepMode == com.guanlan.compare.playback.StepMode.TIME) "${stepMs}ms" else "${stepFrames}帧/参考帧"} · A-B循环: ${activeLoopRange?.let { "[${it.startMs},${it.endMs}]" } ?: "关"}")
    b.appendLine("会话:")
    selectedUris.forEachIndexed { i, uri ->
        val m = videoMetadata[uri.toString()]
        val dim = if (m != null) "${m.width}x${m.height} ${m.dynamicRange}" else "?"
        val fps = m?.frameRate?.let { "%.1f".format(it) + "fps" } ?: "?"
        b.appendLine("  video-$i ${m?.displayName ?: "?"} $dim $fps ${m?.codecString ?: ""}")
    }
    return b.toString()
}

internal fun MainActivity.saveObservation() {
    if (!AnalysisOperation.canStart(isFrameOperationRunning)) return
    val referenceIndex = referenceSource.substringAfterLast('-').toIntOrNull() ?: return
    val targetIndex = analysisTargetSource?.substringAfterLast('-')?.toIntOrNull() ?: return
    val referenceUri = selectedUris.getOrNull(referenceIndex) ?: return
    val targetUri = selectedUris.getOrNull(targetIndex) ?: return
    val positionMs = if (frameInspectionPair != null) frameInspectionPositionMs else currentEvidencePositionMs()
    val selectedRoi = roiRect?.toNormalizedRoi()
    val selectedRoiRect = roiRect?.let { android.graphics.RectF(it) }
    val selectedAlignmentMode = alignmentMode
    val selectedInspectionMode = inspectionMode
    val selectedReferenceSource = referenceSource
    val selectedTargetSource = analysisTargetSource ?: return
    val cachedPair = frameInspectionPair
    val selectedMetrics = analysisMetricSnapshot
    val selectedPerformanceOverlayEnabled = performanceOverlayEnabled
    val selectedPerformanceStates = performanceStates.toMap()
    val selectedDecoderLabel = decoderMode.label
    val referenceMetadata = videoMetadata[referenceUri.toString()]
    val targetMetadata = videoMetadata[targetUri.toString()]
    isFrameOperationRunning = true
    activeOperation = OperationFeedback.OBSERVATION
    lifecycleScope.launch(Dispatchers.IO) {
        val saved = runCatching {
            val pair = cachedPair ?: FramePairExtractor.extract(
                this@saveObservation,
                referenceUri,
                targetUri,
                positionMs,
                selectedAlignmentMode,
            ) ?: return@runCatching false
            val matchingMetrics = selectedMetrics?.forObservation(
                positionMs = positionMs,
                referenceSource = selectedReferenceSource,
                compareSource = selectedTargetSource,
                roi = selectedRoi?.let(::roiKey),
                alignmentMode = selectedAlignmentMode.name,
            )
            val performanceLabel = if (selectedPerformanceOverlayEnabled) {
                val referenceState = selectedPerformanceStates[selectedReferenceSource]
                val targetState = selectedPerformanceStates[selectedTargetSource]
                "REF 平均 ${referenceState?.averageActualFps?.let { "%.1f".format(it) } ?: "--"}fps / 掉帧 ${referenceState?.totalDroppedFrames ?: 0} · " +
                    "CMP 平均 ${targetState?.averageActualFps?.let { "%.1f".format(it) } ?: "--"}fps / 掉帧 ${targetState?.totalDroppedFrames ?: 0}"
            } else {
                null
            }
            val exportReference = ObservationPngComposer.downscale(pair.reference)
            val exportTarget = ObservationPngComposer.downscale(pair.target)
            val composed = ObservationPngComposer.compose(
                reference = exportReference,
                compare = exportTarget,
                roi = selectedRoiRect,
                difference = if (selectedInspectionMode == InspectionMode.HEATMAP) {
                    HeatmapGenerator.create(exportReference, exportTarget, selectedRoi)
                } else {
                    DifferenceImageGenerator.create(exportReference, exportTarget)
                },
                metadata = ObservationEvidenceMetadata.summary(
                    positionMs = positionMs,
                    referenceLabel = "${referenceMetadata?.displayName ?: "未命名视频"} · ${VideoMetadataLabel.format(referenceMetadata?.width ?: 0, referenceMetadata?.height ?: 0, referenceMetadata?.mimeType, referenceMetadata?.frameRate, referenceMetadata?.bitrateBps).ifEmpty { "未知规格" }}",
                    compareLabel = "${targetMetadata?.displayName ?: "未命名视频"} · ${VideoMetadataLabel.format(targetMetadata?.width ?: 0, targetMetadata?.height ?: 0, targetMetadata?.mimeType, targetMetadata?.frameRate, targetMetadata?.bitrateBps).ifEmpty { "未知规格" }}",
                    mode = selectedInspectionMode.label,
                    roiLabel = selectedRoi?.let(::roiKey),
                    metrics = matchingMetrics,
                    performanceLabel = performanceLabel,
                    decoderLabel = selectedDecoderLabel,
                ),
            )
            composed?.let {
                ObservationPngComposer.save(this@saveObservation, it, positionMs, referenceMetadata?.displayName)
            } == true
        }.getOrElse { error ->
            crashReporter.record("observation:save ${error.stackTraceToString()}")
            false
        }
        withContext(Dispatchers.Main) {
            statusMessage = if (saved) OperationFeedback.OBSERVATION.success else OperationFeedback.OBSERVATION.failure
            isFrameOperationRunning = false
            activeOperation = null
        }
    }
}
