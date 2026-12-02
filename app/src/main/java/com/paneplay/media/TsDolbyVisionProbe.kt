package com.paneplay.media

import android.content.Context
import android.net.Uri
import com.paneplay.diagnostics.RuntimeLog

/**
 * MPEG-TS 里的杜比视界信令探测。
 *
 * 为什么需要它：杜比视界的信令位置随容器而变 —— MP4 走 `dvcC`/`dvvC` 配置盒（Android
 * 两套解析器都读得出），而 TS **只能靠 PMT 里的描述符**（Dolby《Dolby Vision Streams
 * Within the MPEG-2 Transport Stream Format》v1.2）：`DOVI` registration descriptor
 * （tag `0x05`，format_identifier = `0x444F5649`）或 DOVI Video Stream Descriptor（tag `0xB0`）。
 * **Android 的 MediaExtractor 与 media3 的 TsExtractor 都不解析这两个描述符** ——
 * 真机实测（09-20 日志）：系统解析器只认出 1 个非视频轨，ExoPlayer 把该路报成
 * `video/hevc`，于是拿普通 HEVC 解码器去解 Profile 5 的 IPTPQc2 → 画面偏色。
 *
 * 本文件只负责「读出信令」，不决定拿它做什么；判定使用点在 `VideoMetadataReader`，
 * 解码器选择在 `videoRenderersFactory`。
 *
 * 解析部分是纯函数（[TsDolbyVisionParser]），IO 只在 [probe] 里做，便于单测。
 */
internal object TsDolbyVisionParser {
    const val TS_PACKET_SIZE = 188

    private const val SYNC_BYTE = 0x47
    private const val PID_PAT = 0x0000
    private const val TABLE_ID_PAT = 0x00
    private const val TABLE_ID_PMT = 0x02
    private const val DESC_REGISTRATION = 0x05
    private const val DESC_DOVI_VIDEO = 0xB0

    /** `"DOVI"` 的 ASCII 值。 */
    private const val DOVI_FORMAT_IDENTIFIER = 0x444F5649

    /**
     * 读到的杜比视界信令。
     *
     * [profile]/[level] 为 `-1` 表示只命中了 registration descriptor —— 它能证明「这是
     * 杜比视界」，但规范里 profile 只写在 `0xB0` 描述符里。
     */
    data class Signal(
        val profile: Int,
        val level: Int,
        val via: String
    )

    /**
     * 在 [bytes] 的 `[offset, offset+length)` 区间里找第一个杜比视界信令。
     * 返回 null = 这段字节里没找到（不是杜比视界，或这段没覆盖到 PMT）。
     */
    fun find(bytes: ByteArray, offset: Int = 0, length: Int = bytes.size - offset): Signal? {
        val end = (offset + length).coerceAtMost(bytes.size)
        val start = alignToSync(bytes, offset, end) ?: return null
        val pmtPid = findPmtPid(bytes, start, end) ?: return null
        return findSignalInPmt(bytes, start, end, pmtPid)
    }

    /** TS 流可能从任意偏移开始，先推进到第一个同步字节。 */
    private fun alignToSync(bytes: ByteArray, from: Int, end: Int): Int? {
        var i = from.coerceAtLeast(0)
        while (i + TS_PACKET_SIZE <= end) {
            if ((bytes[i].toInt() and 0xFF) == SYNC_BYTE) return i
            i++
        }
        return null
    }

    /** 遍历包，从 PAT 里取第一个节目（program_number != 0）的 PMT PID。 */
    private fun findPmtPid(bytes: ByteArray, start: Int, end: Int): Int? {
        val section = collectSection(bytes, start, end, PID_PAT) ?: return null
        if ((section[0].toInt() and 0xFF) != TABLE_ID_PAT) return null
        // table_id(0) + section_length(1,2) + tsid(3,4) + version(5) + section_number(6) + last(7)
        var p = 8
        // 末尾 4 字节是 CRC32，不当成节目条目
        while (p + 4 <= section.size - 4) {
            val program = ((section[p].toInt() and 0xFF) shl 8) or (section[p + 1].toInt() and 0xFF)
            val pid = ((section[p + 2].toInt() and 0x1F) shl 8) or (section[p + 3].toInt() and 0xFF)
            if (program != 0) return pid
            p += 4
        }
        return null
    }

    /** 在指定 PMT PID 的 section 里逐条 ES 找杜比视界描述符。 */
    private fun findSignalInPmt(bytes: ByteArray, start: Int, end: Int, pmtPid: Int): Signal? {
        val section = collectSection(bytes, start, end, pmtPid) ?: return null
        if ((section[0].toInt() and 0xFF) != TABLE_ID_PMT) return null
        if (section.size < 12) return null
        // table_id(0) + section_length(1,2) + program_number(3,4) + version(5) + section_number(6)
        // + last_section_number(7) + PCR_PID(8,9) + program_info_length(10,11)
        val programInfoLength = ((section[10].toInt() and 0x0F) shl 8) or (section[11].toInt() and 0xFF)
        var p = 12 + programInfoLength
        // 末尾 4 字节 CRC32
        while (p + 5 <= section.size - 4) {
            // stream_type(1) + elementary_PID(2) + ES_info_length(2) + descriptors
            val esInfoLength = ((section[p + 3].toInt() and 0x0F) shl 8) or (section[p + 4].toInt() and 0xFF)
            val descStart = p + 5
            val descEnd = (descStart + esInfoLength).coerceAtMost(section.size)
            readDescriptors(section, descStart, descEnd)?.let { return it }
            p = descEnd
        }
        return null
    }

    /** 在一条 ES 的描述符链里找 `0xB0`（优先）或 `DOVI` registration。 */
    private fun readDescriptors(section: ByteArray, start: Int, end: Int): Signal? {
        var p = start
        var registrationDovi = false
        while (p + 2 <= end) {
            val tag = section[p].toInt() and 0xFF
            val len = section[p + 1].toInt() and 0xFF
            val body = p + 2
            val bodyEnd = (body + len).coerceAtMost(end)
            when (tag) {
                DESC_DOVI_VIDEO -> {
                    // dv_version_major(1) + dv_version_minor(1) + 16 位打包字段：
                    // dv_profile(7) dv_level(6) rpu(1) el(1) bl(1)（位序同 ffmpeg lavf/mpegts）
                    if (bodyEnd - body >= 4) {
                        val packed = ((section[body + 2].toInt() and 0xFF) shl 8) or
                            (section[body + 3].toInt() and 0xFF)
                        return Signal(
                            profile = (packed shr 9) and 0x7F,
                            level = (packed shr 3) and 0x3F,
                            via = "b0",
                        )
                    }
                }
                DESC_REGISTRATION -> {
                    if (bodyEnd - body >= 4) {
                        val id = ((section[body].toInt() and 0xFF) shl 24) or
                            ((section[body + 1].toInt() and 0xFF) shl 16) or
                            ((section[body + 2].toInt() and 0xFF) shl 8) or
                            (section[body + 3].toInt() and 0xFF)
                        if (id == DOVI_FORMAT_IDENTIFIER) registrationDovi = true
                    }
                }
            }
            // descriptor_length 理论上不会为 0，为 0 时也能正常推进（走 2 字节头）
            p = body + len
        }
        return if (registrationDovi) Signal(profile = -1, level = -1, via = "registration") else null
    }

    /**
     * 拼出 [targetPid] 的一个完整 PSI section（支持跨包）。
     *
     * 同一 PID 的第一个带 payload_unit_start 的包给出 section 总长；不足时继续收同 PID 的
     * 后续包，拼够了就返回。遇到下一个 start 包则重开（前一个 section 残缺，丢弃）。
     */
    private fun collectSection(bytes: ByteArray, start: Int, end: Int, targetPid: Int): ByteArray? {
        val chunks = ArrayList<ByteArray>(2)
        var expected = -1
        var p = start
        while (p + TS_PACKET_SIZE <= end) {
            if (readPid(bytes, p) == targetPid) {
                val payload = packetPayload(bytes, p, end)
                if (payload != null && payload.isNotEmpty()) {
                    if (payloadUnitStart(bytes, p)) {
                        // PSI 从 pointer_field 之后开始
                        val pointer = payload[0].toInt() and 0xFF
                        val sectionStart = 1 + pointer
                        if (sectionStart + 3 <= payload.size) {
                            val sectionLength = ((payload[sectionStart + 1].toInt() and 0x0F) shl 8) or
                                (payload[sectionStart + 2].toInt() and 0xFF)
                            val total = 3 + sectionLength
                            chunks.clear()
                            if (sectionStart + total <= payload.size) {
                                return payload.copyOfRange(sectionStart, sectionStart + total)
                            }
                            chunks.add(payload.copyOfRange(sectionStart, payload.size))
                            expected = total
                        }
                    } else if (expected > 0) {
                        chunks.add(payload)
                        val joined = joinChunks(chunks)
                        if (joined.size >= expected) return joined.copyOfRange(0, expected)
                    }
                }
            }
            p += TS_PACKET_SIZE
        }
        return null
    }

    private fun joinChunks(chunks: List<ByteArray>): ByteArray {
        val out = ByteArray(chunks.sumOf { it.size })
        var at = 0
        chunks.forEach { chunk ->
            chunk.copyInto(out, at)
            at += chunk.size
        }
        return out
    }

    /** 包载荷（自动跳过 adaptation field）；无载荷返回 null。 */
    private fun packetPayload(bytes: ByteArray, packetOffset: Int, end: Int): ByteArray? {
        val packetEnd = minOf(packetOffset + TS_PACKET_SIZE, end)
        val adaptationFieldControl = (bytes[packetOffset + 3].toInt() shr 4) and 0x03
        if (adaptationFieldControl == 0 || adaptationFieldControl == 2) return null
        var p = packetOffset + 4
        if (adaptationFieldControl == 3) {
            if (p >= packetEnd) return null
            p += 1 + (bytes[p].toInt() and 0xFF)
        }
        if (p >= packetEnd) return null
        return bytes.copyOfRange(p, packetEnd)
    }

    private fun readPid(bytes: ByteArray, offset: Int): Int =
        ((bytes[offset + 1].toInt() and 0x1F) shl 8) or (bytes[offset + 2].toInt() and 0xFF)

    private fun payloadUnitStart(bytes: ByteArray, offset: Int): Boolean =
        (bytes[offset + 1].toInt() and 0x40) != 0
}

/**
 * 从内容 URI 读 TS 字节并探测杜比视界信令。IO 线程调用。
 *
 * 探测窗口 [PROBE_BYTES] 是权衡结果：PMT 按规范必须在流起始处（PAT 之后）出现，
 * 但文件可能带非 TS 前缀，且外层 `reader` 的 fd 可能从偏移开始，所以留足余量。
 * 边读边试：多数文件第一次读完窗口就命中，避免为一次缩略图读满 8 MB。
 */
internal object TsDolbyVisionProbe {
    private const val PROBE_BYTES = 8 * 1024 * 1024
    private const val CHUNK_BYTES = 512 * 1024

    /**
     * 探测结果缓存（URI → 信令）。
     *
     * 有两个消费点：`VideoMetadataReader` 判断这路是不是杜比视界；解码器链路生成 DV 的
     * codec 字符串（`dvhe.<profile>.<level>`，见 `media/ts/DolbyVisionH265Reader.java`）。两者发生在
     * 不同时序（元数据读取 vs 建播放器），重新扫一遍文件既慢又没必要，命中过就复用。
     */
    private val cache = java.util.concurrent.ConcurrentHashMap<String, TsDolbyVisionParser.Signal>()

    fun probe(context: Context, uri: Uri, path: String? = uri.lastPathSegment): TsDolbyVisionParser.Signal? {
        cache[uri.toString()]?.let { return it }
        val signal = runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                val buffer = ByteArray(PROBE_BYTES)
                var read = 0
                while (read < buffer.size) {
                    val n = input.read(buffer, read, minOf(CHUNK_BYTES, buffer.size - read))
                    if (n <= 0) break
                    read += n
                    TsDolbyVisionParser.find(buffer, 0, read)?.let { found ->
                        RuntimeLog.log(
                            "dv:probe seg=$path profile=${found.profile} level=${found.level} " +
                                "via=${found.via} scanned=$read",
                        )
                        return@use found
                    }
                }
                RuntimeLog.log("dv:probe seg=$path 未找到 DOVI 信令 scanned=$read")
                null
            }
        }.getOrNull() ?: return null
        cache[uri.toString()] = signal
        return signal
    }

    /** 已探测到的信令；没探过、或不是杜比视界时返回 null。 */
    fun cachedSignal(uri: Uri): TsDolbyVisionParser.Signal? = cache[uri.toString()]
}
