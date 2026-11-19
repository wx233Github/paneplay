package com.guanlan.compare.media.library

import java.io.File
import java.io.FileInputStream

/**
 * 判断一个 `.ts` / `.m2ts` / `.mts` 文件是否**真的是** MPEG-TS 视频流。
 *
 * 为什么需要它：`.ts` 这个扩展名太泛 —— TypeScript 源码、纯文本、HLS 分片、App 缓存里
 * 伪装成 `.ts` 的杂文件都会被 `VideoContainerMime.fromFileName` 判成 `video/mp2t` 收进媒体库
 * （用户 2026-11-19 报「扫描到一些后缀是 ts 的文件，而非视频」）。MediaStore 那一路只返回
 * 真正的视频行，出问题的是「全文件访问」下的 [VolumeScanner] 全盘按扩展名收录。
 *
 * 判据：MPEG-TS 是固定包长、每包以同步字节 `0x47` 开头。**包长有两种**：
 * - `188` 字节：标准 MPEG-TS（`.ts`、HLS 分片），`0x47` 在包首；
 * - `192` 字节：BDAV/AVCHD（`.m2ts`/`.mts`），每包前多 4 字节时间戳，`0x47` 落在偏移 4。
 *
 * 只按 188 判会把真正的 `.m2ts` 误判成「假 ts」而从库里剔掉（视频消失）。故这里对两种包长
 * 都试一遍，并允许首包同步字节落在前若干字节内。这是容器级硬特征，文本/源码不会有这种
 * 周期性，便宜且够用。
 */
object MpegTsSniffer {

    private const val PACKET_SIZE_188 = 188
    private const val PACKET_SIZE_192 = 192
    private const val SYNC_BYTE = 0x47

    /** 至少连续命中这么多个包边界才算 TS（<=2 个太容易被误判）。 */
    private const val MIN_PACKETS = 3

    /** 首包同步字节最多落在前 192 字节内（192 包长时正常在偏移 4）。 */
    private const val MAX_SYNC_OFFSET = PACKET_SIZE_192

    /** 判定结果。`UNREADABLE` 与「不是 TS」必须区分：读不到时不能把视频剔掉。 */
    enum class Verdict { TS, NOT_TS, UNREADABLE }

    /**
     * 嗅探文件头。
     * @return [Verdict.TS] 确认是 MPEG-TS；[Verdict.NOT_TS] 确认不是（读得到且包边界对不上）；
     *   [Verdict.UNREADABLE] 读不到（IO/权限异常），调用方应「保留」而非剔除。
     */
    fun sniff(file: File): Verdict {
        val length = try {
            file.length()
        } catch (t: Throwable) {
            return Verdict.UNREADABLE
        }
        // 放不下 MIN_PACKETS 个 188 包，肯定不是完整 TS 头
        if (length < PACKET_SIZE_188.toLong() * MIN_PACKETS) return Verdict.NOT_TS

        val need = minOf(length, (PACKET_SIZE_192 * (MIN_PACKETS + 2)).toLong()).toInt()
        val buffer = ByteArray(need)
        val read = try {
            FileInputStream(file).use { input ->
                var total = 0
                while (total < need) {
                    val n = input.read(buffer, total, need - total)
                    if (n <= 0) break
                    total += n
                }
                total
            }
        } catch (t: Throwable) {
            return Verdict.UNREADABLE
        }
        if (read < PACKET_SIZE_188 * MIN_PACKETS) return Verdict.NOT_TS

        for (packetSize in intArrayOf(PACKET_SIZE_188, PACKET_SIZE_192)) {
            val maxStart = read - (MIN_PACKETS - 1) * packetSize
            if (maxStart < 0) continue
            val limit = minOf(MAX_SYNC_OFFSET, maxStart)
            for (syncOffset in 0..limit) {
                if ((buffer[syncOffset].toInt() and 0xFF) != SYNC_BYTE) continue
                if (hasSyncRun(buffer, read, syncOffset, packetSize)) return Verdict.TS
            }
        }
        return Verdict.NOT_TS
    }

    private fun hasSyncRun(buffer: ByteArray, read: Int, start: Int, packetSize: Int): Boolean {
        for (k in 0 until MIN_PACKETS) {
            val at = start + k * packetSize
            if (at >= read) return false
            if ((buffer[at].toInt() and 0xFF) != SYNC_BYTE) return false
        }
        return true
    }

    /** 便捷布尔：只有**确认是** TS 才为 true。读不到时为 false，调用方需要区分时用 [sniff]。 */
    fun looksLikeMpegTs(file: File): Boolean = sniff(file) == Verdict.TS
}
