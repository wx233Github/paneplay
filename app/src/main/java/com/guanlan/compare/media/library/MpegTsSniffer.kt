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
 * 判据：MPEG-TS 是固定 188 字节的包，每个包以同步字节 `0x47` 开头。读文件头，检查前几个
 * 包边界是否都是 `0x47`。这是容器级的硬特征，文本/源码不会有这种周期性，便宜且够用。
 * 只对 `.ts` 类做一次头读，量级可以忽略。
 */
object MpegTsSniffer {

    private const val PACKET_SIZE = 188
    private const val SYNC_BYTE = 0x47

    /** 至少检查这么多个包边界，全部命中才算 TS（<=2 个太容易被误判）。 */
    private const val MIN_PACKETS = 3

    fun looksLikeMpegTs(file: File): Boolean = runCatching {
        // 至少要放得下 MIN_PACKETS 个包
        if (file.length() < PACKET_SIZE.toLong() * MIN_PACKETS) return false
        val need = PACKET_SIZE * (MIN_PACKETS + 1)
        val buffer = ByteArray(need)
        val read = FileInputStream(file).use { input ->
            var total = 0
            while (total < need) {
                val n = input.read(buffer, total, need - total)
                if (n <= 0) break
                total += n
            }
            total
        }
        if (read < PACKET_SIZE * MIN_PACKETS) return false
        var checked = 0
        var hits = 0
        var offset = 0
        while (offset + PACKET_SIZE <= read && checked < MIN_PACKETS) {
            checked++
            if ((buffer[offset].toInt() and 0xFF) == SYNC_BYTE) hits++
            offset += PACKET_SIZE
        }
        checked >= MIN_PACKETS && hits == checked
    }.getOrDefault(false)
}
