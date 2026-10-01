package com.guanlan.compare.session

import java.util.Base64

object ComparisonSessionCodec {
    fun encode(session: ComparisonSession): String = listOf(
        session.id.encodeField(),
        session.name.encodeField(),
        session.updatedAtMs.toString(),
        session.videoUris.joinToString(",") { it.encodeField() },
        session.referenceSource.encodeField(),
        // 恒为 "all"：单路出声入口已移除，本槽仅为不打乱位置索引而保留
        session.audioSource.encodeField(),
        session.offsetsMs.joinToString(","),
        session.stepMs.toString(),
        session.audioVolumePercent.toString(),
        session.analysisTarget?.encodeField().orEmpty(),
        session.sourceRoles.joinToString(",") { it.encodeField() },
        session.playbackSpeed.toString(),
        session.markers.joinToString(";") { "${it.positionMs},${it.label.encodeField()},${it.note.encodeField()},${it.sourceId.encodeField()}" },
        session.frameStepMode.toString(),
        session.performanceOverlayEnabled.toString(),
        session.roi?.joinToString(",").orEmpty(),
        session.inspectionMode.encodeField(),
        // legacy 位置槽（offset+14）：检查页对齐已恒为「朝高分辨率自动对齐」、没有档位，
        // 本字段读出后不参与任何逻辑。**保留不删**——codec 按下标读写，删掉中间这一格会把
        // 它之后的字段全部左移，老存档整体错位（`loadAll` 的 runCatching 会让它们被静默丢弃）。
        session.alignmentMode.encodeField(),
        session.advancedMetricsExpanded.toString(),
        session.blinkIntervalMs.toString(),
        session.loopStartMs.toString(),
        session.loopEndMs.toString(),
        session.muted.toString(),
        session.displayMode.encodeField(),
        session.liveComparisonMode.encodeField(),
        session.sourceVolumes.joinToString(","),
        session.perSourceMuted.joinToString(","),
        session.sourceSpeeds.joinToString(","),
        session.videoOverlayEnabled.toString(),
        session.loops.joinToString(";") { "${it.startMs}:${it.endMs}:${it.target ?: ""}:${it.note.encodeField()}" },
        session.stepFrames.toString(),
        session.lastPositions.joinToString(","),
        session.detachedSources.joinToString(","),
        session.lastPlaying.toString(),
        session.autoReplay.toString(),
        session.asyncMode.toString(),
        session.toolbarConfig,
        // 追加（勿插入！）：老存档按 offset 取字段，中间插一个会让所有已存会话整体错位。
        // videoNames 按身份存、displayOrder 是座位表；两者都允许空串（=未命名/自然顺序）。
        session.videoNames.joinToString(",") { it.encodeField() },
        session.displayOrder.joinToString(","),
        // 已删除的槽位（身份序号）；空串 = 没有任何路被删除
        session.removedSlots.joinToString(","),
        // 追加（offset+37）：检查页并排对比摆放方向；老存档读不到 → 回落 AUTO
        session.pairOrientation.encodeField(),
    ).joinToString("|")

    fun decode(raw: String): ComparisonSession {
        val parts = raw.split("|")
        // 只校验**下界**（旧会话缺字段由下面的 getOrNull 兜底）。上界原先硬编码成 36，
        // 与 encode 的字段数**正好相等**——追加一个字段而忘了同步抬高上界，decode 会抛
        // require 失败，而 ComparisonSessionStore.loadAll 是 runCatching{}.getOrNull()，
        // 于是**整条会话被静默丢弃**（用户看到的是「项目库里的会话无故消失」）。
        // 上界还挡不住真正的坏数据（随便一个多余分隔符就能绕过），所以直接去掉它。
        require(parts.size >= 6) { "Invalid comparison session." }
        val hasMetadata = parts.size >= 9
        val offset = if (hasMetadata) 3 else 0
        val legacyLoopStart = parts.getOrNull(offset + 17)?.toLongOrNull() ?: -1L
        val legacyLoopEnd = parts.getOrNull(offset + 18)?.toLongOrNull() ?: -1L
        val parsedLoops = parts.getOrNull(offset + 26)
            ?.split(";")
            ?.filter(String::isNotEmpty)
            ?.mapNotNull { entry ->
                val fields = entry.split(":", limit = 4)
                val start = fields.getOrNull(0)?.toLongOrNull() ?: return@mapNotNull null
                val end = fields.getOrNull(1)?.toLongOrNull() ?: return@mapNotNull null
                LoopRange(
                    startMs = start,
                    endMs = end,
                    target = fields.getOrNull(2)?.takeIf(String::isNotEmpty),
                    note = fields.getOrNull(3)?.decodeField().orEmpty(),
                )
            } ?: emptyList()
        // 解析为空（旧会话无循环或无 loops 字段，且 legacy 单区间已迁）也回退 legacy 单区间迁移
        val loops = if (parsedLoops.isNotEmpty()) parsedLoops
            else listOfNotNull(
                if (legacyLoopStart >= 0L && legacyLoopEnd > legacyLoopStart) LoopRange(legacyLoopStart, legacyLoopEnd) else null,
            )
            // 旧会话（codec ≤29）单组区间迁移为首项
            ?: listOfNotNull(
                if (legacyLoopStart >= 0L && legacyLoopEnd > legacyLoopStart) LoopRange(legacyLoopStart, legacyLoopEnd) else null,
            )
        return ComparisonSession(
            id = if (hasMetadata) parts[0].decodeField() else "latest",
            name = if (hasMetadata) parts[1].decodeField() else "视频对比",
            updatedAtMs = if (hasMetadata) parts[2].toLong() else System.currentTimeMillis(),
            videoUris = parts[offset].split(",").filter(String::isNotEmpty).map { it.decodeField() },
            referenceSource = parts[offset + 1].decodeField(),
            audioSource = parts[offset + 2].decodeField(),
            offsetsMs = parts[offset + 3].split(",").filter(String::isNotEmpty).map(String::toLong),
            stepMs = parts[offset + 4].toLong(),
            audioVolumePercent = parts[offset + 5].toLong(),
            analysisTarget = parts.getOrNull(offset + 6)?.takeIf(String::isNotEmpty)?.decodeField(),
            sourceRoles = parts.getOrNull(offset + 7)?.split(",")?.filter(String::isNotEmpty)?.map { it.decodeField() } ?: emptyList(),
            playbackSpeed = parts.getOrNull(offset + 8)?.toFloatOrNull() ?: 1f,
            markers = parts.getOrNull(offset + 9)?.split(";")?.filter(String::isNotEmpty)?.map { entry ->
                val fields = entry.split(",", limit = 4)
                ObservationMarker(
                    positionMs = fields.getOrNull(0)?.toLongOrNull() ?: 0L,
                    label = fields.getOrNull(1)?.decodeField().orEmpty(),
                    note = fields.getOrNull(2)?.decodeField().orEmpty(),
                    // 旧会话无第 4 段 = 全局标记
                    sourceId = fields.getOrNull(3)?.decodeField().orEmpty(),
                )
            } ?: emptyList(),
            frameStepMode = parts.getOrNull(offset + 10)?.toBooleanStrictOrNull() ?: false,
            performanceOverlayEnabled = parts.getOrNull(offset + 11)?.toBooleanStrictOrNull() ?: false,
            roi = parts.getOrNull(offset + 12)?.takeIf(String::isNotEmpty)?.split(",")?.mapNotNull(String::toFloatOrNull)
                ?.takeIf { it.size == 4 },
            inspectionMode = parts.getOrNull(offset + 13)?.takeIf(String::isNotEmpty)?.decodeField() ?: "SPLIT",
            // legacy 槽位：仅照位取值、不做任何分支（对齐恒为朝高分辨率自动对齐）
            alignmentMode = parts.getOrNull(offset + 14)?.takeIf(String::isNotEmpty)?.decodeField() ?: "STRICT",
            advancedMetricsExpanded = parts.getOrNull(offset + 15)?.toBooleanStrictOrNull() ?: false,
            blinkIntervalMs = parts.getOrNull(offset + 16)?.toLongOrNull()?.coerceIn(200L, 2_000L) ?: 500L,
            loopStartMs = legacyLoopStart,
            loopEndMs = legacyLoopEnd,
            loops = loops,
            muted = parts.getOrNull(offset + 19)?.toBooleanStrictOrNull() ?: false,
            displayMode = parts.getOrNull(offset + 20)?.takeIf(String::isNotEmpty)?.decodeField() ?: "SPLIT",
            liveComparisonMode = parts.getOrNull(offset + 21)?.takeIf(String::isNotEmpty)?.decodeField() ?: "SYNC",
            sourceVolumes = parts.getOrNull(offset + 22)?.split(",")?.filter(String::isNotEmpty)?.mapNotNull(String::toIntOrNull) ?: emptyList(),
            perSourceMuted = parts.getOrNull(offset + 23)?.split(",")?.filter(String::isNotEmpty)?.map { it == "true" } ?: emptyList(),
            sourceSpeeds = parts.getOrNull(offset + 24)?.split(",")?.filter(String::isNotEmpty)?.mapNotNull(String::toFloatOrNull) ?: emptyList(),
            videoOverlayEnabled = parts.getOrNull(offset + 25)?.toBooleanStrictOrNull() ?: false,
            stepFrames = parts.getOrNull(offset + 27)?.toIntOrNull()?.coerceAtLeast(1) ?: 1,
            lastPositions = parts.getOrNull(offset + 28)?.split(",")?.filter(String::isNotEmpty)?.mapNotNull(String::toLongOrNull) ?: emptyList(),
            detachedSources = parts.getOrNull(offset + 29)?.split(",")?.filter(String::isNotEmpty) ?: emptyList(),
            lastPlaying = parts.getOrNull(offset + 30)?.toBooleanStrictOrNull() ?: false,
            autoReplay = parts.getOrNull(offset + 31)?.toBooleanStrictOrNull() ?: false,
            asyncMode = parts.getOrNull(offset + 32)?.toBooleanStrictOrNull() ?: false,
            toolbarConfig = parts.getOrNull(offset + 33)?.takeIf(String::isNotEmpty) ?: "",
            // 追加槽位（offset+34 / +35）：老存档读不到 → 空表 → 未命名/自然顺序
            videoNames = parts.getOrNull(offset + 34)
                ?.takeIf(String::isNotEmpty)
                ?.split(",")
                ?.map { it.decodeField() }
                ?: emptyList(),
            // 路数以 videoUris 为准（displayOrder 的合法性判据，不依赖名称个数）
            displayOrder = VideoDisplayOrder.deserialize(
                parts.getOrNull(offset + 35),
                count = parts[offset].split(",").count(String::isNotEmpty),
            ),
            // 追加槽位（offset+36）：老存档读不到 → 空表 → 没有任何路被删除
            removedSlots = parts.getOrNull(offset + 36)
                ?.split(",")
                ?.filter(String::isNotEmpty)
                ?.mapNotNull(String::toIntOrNull)
                ?: emptyList(),
            // 追加槽位（offset+37）：老存档读不到 → AUTO（竖屏上下、横屏左右）
            pairOrientation = parts.getOrNull(offset + 37)?.takeIf(String::isNotEmpty)?.decodeField() ?: "AUTO",
        )
    }

    private fun String.encodeField(): String = Base64.getUrlEncoder().withoutPadding().encodeToString(toByteArray())
    private fun String.decodeField(): String = String(Base64.getUrlDecoder().decode(this))
}
