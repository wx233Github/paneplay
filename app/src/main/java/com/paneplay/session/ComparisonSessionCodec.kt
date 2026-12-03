package com.paneplay.session

import java.util.Base64

object ComparisonSessionCodec {
    /** 新格式的槽位名：与 [LEGACY_SLOT_NAMES] 一一对应，下标即旧格式的位置。 */
    private const val SCHEMA_PREFIX = "v2|"

    fun encode(session: ComparisonSession): String = SCHEMA_PREFIX + listOf(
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
    ).mapIndexed { index, value -> LEGACY_SLOT_NAMES[index] + ":" + value.encodeField() }
        .joinToString("|")

    /**
     * 旧格式（位置槽）的槽位名。**只用于两件事**：新格式写盘时给每格贴名、以及从命名槽回填下标。
     * 顺序即线上顺序，永不调整、永不删除——删一格会让它之后的字段整体左移。
     */
    private val LEGACY_SLOT_NAMES = listOf(
        "id",
        "name",
        "updatedAtMs",
        "videoUris",
        "referenceSource",
        "audioSource",
        "offsetsMs",
        "stepMs",
        "audioVolumePercent",
        "analysisTarget",
        "sourceRoles",
        "playbackSpeed",
        "markers",
        "frameStepMode",
        "performanceOverlayEnabled",
        "roi",
        "inspectionMode",
        "alignmentMode",
        "advancedMetricsExpanded",
        "blinkIntervalMs",
        "loopStartMs",
        "loopEndMs",
        "muted",
        "displayMode",
        "liveComparisonMode",
        "sourceVolumes",
        "perSourceMuted",
        "sourceSpeeds",
        "videoOverlayEnabled",
        "loops",
        "stepFrames",
        "lastPositions",
        "detachedSources",
        "lastPlaying",
        "autoReplay",
        "asyncMode",
        "toolbarConfig",
        "videoNames",
        "displayOrder",
        "removedSlots",
        "pairOrientation",
    )

    /**
     * 解析一条会话存档。
     *
     * 两种格式并存：`v2|` 开头是按名存的新格式，其余按位置槽解析（老存档原样可读）。
     * 新增字段只需在写入侧追加一格 + 在 [LEGACY_SLOT_NAMES] 追加一个名，
     * 读取侧仍按下标取，老存档读不到就是 `null` → 回落默认值。
     */
    fun decode(raw: String): ComparisonSession {
        val named = if (raw.startsWith(SCHEMA_PREFIX)) {
            raw.removePrefix(SCHEMA_PREFIX)
                .split("|")
                .mapNotNull { entry ->
                    val cut = entry.indexOf(':')
                    if (cut <= 0) null else entry.substring(0, cut) to entry.substring(cut + 1).decodeField()
                }
                .toMap()
        } else {
            null
        }
        val parts = raw.split("|")

        /** 取一格原始值（新格式按名字取并解码，旧格式按下标取）。 */
        fun slot(index: Int): String? =
            if (named != null) named[LEGACY_SLOT_NAMES.getOrNull(index) ?: return null] else parts.getOrNull(index)
        // 只校验**下界**（旧会话缺字段由下面的 getOrNull 兜底）。上界原先硬编码成 36，
        // 与 encode 的字段数**正好相等**——追加一个字段而忘了同步抬高上界，decode 会抛
        // require 失败，而 ComparisonSessionStore.loadAll 是 runCatching{}.getOrNull()，
        // 于是**整条会话被静默丢弃**（用户看到的是「项目库里的会话无故消失」）。
        // 上界还挡不住真正的坏数据（随便一个多余分隔符就能绕过），所以直接去掉它。
        if (named == null) require(parts.size >= 6) { "Invalid comparison session." }
        val hasMetadata = named != null || parts.size >= 9
        val offset = if (hasMetadata) 3 else 0
        val legacyLoopStart = slot(offset + 17)?.toLongOrNull() ?: -1L
        val legacyLoopEnd = slot(offset + 18)?.toLongOrNull() ?: -1L
        val parsedLoops = slot(offset + 26)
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
            id = if (hasMetadata) slot(0).orEmpty().decodeField() else "latest",
            name = if (hasMetadata) slot(1).orEmpty().decodeField() else "视频对比",
            updatedAtMs = if (hasMetadata) slot(2).orEmpty().toLong() else System.currentTimeMillis(),
            videoUris = slot(offset).orEmpty().split(",").filter(String::isNotEmpty).map { it.decodeField() },
            referenceSource = slot(offset + 1).orEmpty().decodeField(),
            audioSource = slot(offset + 2).orEmpty().decodeField(),
            offsetsMs = slot(offset + 3).orEmpty().split(",").filter(String::isNotEmpty).map(String::toLong),
            stepMs = slot(offset + 4).orEmpty().toLong(),
            audioVolumePercent = slot(offset + 5).orEmpty().toLong(),
            analysisTarget = slot(offset + 6)?.takeIf(String::isNotEmpty)?.decodeField(),
            sourceRoles = slot(offset + 7)?.split(",")?.filter(String::isNotEmpty)?.map { it.decodeField() } ?: emptyList(),
            playbackSpeed = slot(offset + 8)?.toFloatOrNull() ?: 1f,
            markers = slot(offset + 9)?.split(";")?.filter(String::isNotEmpty)?.map { entry ->
                val fields = entry.split(",", limit = 4)
                ObservationMarker(
                    positionMs = fields.getOrNull(0)?.toLongOrNull() ?: 0L,
                    label = fields.getOrNull(1)?.decodeField().orEmpty(),
                    note = fields.getOrNull(2)?.decodeField().orEmpty(),
                    // 旧会话无第 4 段 = 全局标记
                    sourceId = fields.getOrNull(3)?.decodeField().orEmpty(),
                )
            } ?: emptyList(),
            frameStepMode = slot(offset + 10)?.toBooleanStrictOrNull() ?: false,
            performanceOverlayEnabled = slot(offset + 11)?.toBooleanStrictOrNull() ?: false,
            roi = slot(offset + 12)?.takeIf(String::isNotEmpty)?.split(",")?.mapNotNull(String::toFloatOrNull)
                ?.takeIf { it.size == 4 },
            inspectionMode = slot(offset + 13)?.takeIf(String::isNotEmpty)?.decodeField() ?: "SPLIT",
            // legacy 槽位：仅照位取值、不做任何分支（对齐恒为朝高分辨率自动对齐）
            alignmentMode = slot(offset + 14)?.takeIf(String::isNotEmpty)?.decodeField() ?: "STRICT",
            advancedMetricsExpanded = slot(offset + 15)?.toBooleanStrictOrNull() ?: false,
            blinkIntervalMs = slot(offset + 16)?.toLongOrNull()?.coerceIn(200L, 2_000L) ?: 500L,
            loopStartMs = legacyLoopStart,
            loopEndMs = legacyLoopEnd,
            loops = loops,
            muted = slot(offset + 19)?.toBooleanStrictOrNull() ?: false,
            displayMode = slot(offset + 20)?.takeIf(String::isNotEmpty)?.decodeField() ?: "SPLIT",
            liveComparisonMode = slot(offset + 21)?.takeIf(String::isNotEmpty)?.decodeField() ?: "SYNC",
            sourceVolumes = slot(offset + 22)?.split(",")?.filter(String::isNotEmpty)?.mapNotNull(String::toIntOrNull) ?: emptyList(),
            perSourceMuted = slot(offset + 23)?.split(",")?.filter(String::isNotEmpty)?.map { it == "true" } ?: emptyList(),
            sourceSpeeds = slot(offset + 24)?.split(",")?.filter(String::isNotEmpty)?.mapNotNull(String::toFloatOrNull) ?: emptyList(),
            videoOverlayEnabled = slot(offset + 25)?.toBooleanStrictOrNull() ?: false,
            stepFrames = slot(offset + 27)?.toIntOrNull()?.coerceAtLeast(1) ?: 1,
            lastPositions = slot(offset + 28)?.split(",")?.filter(String::isNotEmpty)?.mapNotNull(String::toLongOrNull) ?: emptyList(),
            detachedSources = slot(offset + 29)?.split(",")?.filter(String::isNotEmpty) ?: emptyList(),
            lastPlaying = slot(offset + 30)?.toBooleanStrictOrNull() ?: false,
            autoReplay = slot(offset + 31)?.toBooleanStrictOrNull() ?: false,
            asyncMode = slot(offset + 32)?.toBooleanStrictOrNull() ?: false,
            toolbarConfig = slot(offset + 33)?.takeIf(String::isNotEmpty) ?: "",
            // 追加槽位（offset+34 / +35）：老存档读不到 → 空表 → 未命名/自然顺序
            videoNames = slot(offset + 34)
                ?.takeIf(String::isNotEmpty)
                ?.split(",")
                ?.map { it.decodeField() }
                ?: emptyList(),
            // 路数以 videoUris 为准（displayOrder 的合法性判据，不依赖名称个数）
            displayOrder = VideoDisplayOrder.deserialize(
                slot(offset + 35),
                count = slot(offset).orEmpty().split(",").count(String::isNotEmpty),
            ),
            // 追加槽位（offset+36）：老存档读不到 → 空表 → 没有任何路被删除
            removedSlots = slot(offset + 36)
                ?.split(",")
                ?.filter(String::isNotEmpty)
                ?.mapNotNull(String::toIntOrNull)
                ?: emptyList(),
            // 追加槽位（offset+37）：老存档读不到 → AUTO（竖屏上下、横屏左右）
            pairOrientation = slot(offset + 37)?.takeIf(String::isNotEmpty)?.decodeField() ?: "AUTO",
        )
    }

    private fun String.encodeField(): String = Base64.getUrlEncoder().withoutPadding().encodeToString(toByteArray())

    private fun String.decodeField(): String = String(Base64.getUrlDecoder().decode(this))
}
