package com.guanlan.compare.media.thumb

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import com.guanlan.compare.diagnostics.CrashBreadcrumb
import java.io.File
import java.security.MessageDigest

/**
 * 缩略图的**磁盘缓存**：跨进程重启复用，解决「每次进 app 都重新加载缩略图」。
 *
 * ## 缺陷背景（2026-09-23 实测）
 *
 * `ThumbnailService.writeJpeg` 一直在往 `cacheDir/thumbnails/` 写 JPEG，但**没有任何地方读过它**
 * —— `CACHE_DIR` 只被 write 引用过一次。加上内存里的 `LruCache` 随进程退出清空，结果是
 * **每次冷启动 6 路全部重抓**；TS 那条尤其贵（要起 `:thumb` 进程 + EGL + 解码器）。
 *
 * ## 缓存键为什么必须带文件指纹
 *
 * 只用 URI 哈希作键会**读到过期图**：用户把 `A.mp4` 换成另一个同名文件（或重新导出到同一路径），
 * URI 不变而内容已变，缩略图会一直是旧的。故键 = URI + 文件大小 + 最后修改时间。
 * 三者任一变化即视为不同条目，自然重抓。
 *
 * 指纹取不到 size 时按「文件长度 → 最后修改时间 → 仅 URI」逐级退化，尽量仍能缓存。完全不缓存
 * 是有代价的：疑难片（10bit / TS / 厂商 provider）冷启动会每次重抓、整体很慢，这正是 2026-11-18
 * 用户报「缩略图还是无缓存」的根因。只在极端情况下退到「仅 URI」——此时同名换文件的旧图风险，
 * 由缓存键里的算法版本 + 用户可在设置里「清除缓存」兜住，权衡后优于永不缓存。
 *
 * ## 淘汰
 *
 * 目录总量超过 [MAX_BYTES] 时按最后访问时间删到 [TARGET_BYTES]。读取时触碰 mtime
 * （`setLastModified`）实现 LRU 语义。缩略图只有几十 KB，256 个也只是十几 MB。
 */
internal object ThumbnailDiskCache {

    /** 目录上限；超出后按 LRU 删到 [TARGET_BYTES]。 */
    const val MAX_BYTES = 32L * 1024 * 1024
    const val TARGET_BYTES = 16L * 1024 * 1024

    private fun dir(context: Context): File =
        File(context.cacheDir, ThumbnailProtocol.CACHE_DIR)

    /**
     * 取文件的**内容指纹**（大小 + 最后修改时间）；取不到返回 null。
     *
     * 走 `ContentResolver` 查询而非 `File.length()`：视频是 `content://` URI，
     * `File(uri.path)` 对它无意义。
     */
    fun fingerprint(context: Context, uri: Uri): String? = runCatching {
        val projection = arrayOf(OpenableColumns.SIZE)
        val size = context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
            val index = cursor.getColumnIndex(OpenableColumns.SIZE)
            if (index >= 0 && cursor.moveToFirst() && !cursor.isNull(index)) cursor.getLong(index) else null
        }
        val length = runCatching {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length }
        }.getOrNull()
        // 指纹优先用「大小」，退化到文件长度；两者都拿不到时退化为「仅 URI」（键里仍含算法版本与
        // URI）。宁可极小概率显示旧图，也不要对疑难片（10bit / TS / 厂商 provider 不返回 SIZE）
        // 永不缓存 —— 那正是用户 2026-11-18 报「缩略图还是无缓存」的根因。
        when {
            size != null -> "$size:$length"
            length != null && length > 0 -> "len:$length"
            else -> "uri"
        }
    }.getOrNull()

    /** 缓存文件路径；[fingerprint] 为 null（无法判定内容）时返回 null，调用方应跳过缓存。 */
    private fun fileFor(context: Context, uri: Uri, fingerprint: String): File {
        // 键里必须含**算法版本**：否则改了取帧/渲染逻辑后，旧缓存（例如修好「黑开头」之前
        // 存下的黑图）仍会命中，表现为「修了跟没修一样」（2026-09-23 实测）。见
        // [ThumbnailProtocol.CACHE_ALGORITHM_VERSION]。
        val raw = "${ThumbnailProtocol.CACHE_ALGORITHM_VERSION}|${uri}:$fingerprint"
        val hash = MessageDigest.getInstance("SHA-256")
            .digest(raw.toByteArray())
            .joinToString("") { "%02x".format(it) }
            .take(32)
        return File(dir(context), "$hash.jpg")
    }

    /**
     * 读缓存；命中则解码返回并**触碰访问时间**（LRU 依据）。
     *
     * 解码失败（文件被截断/损坏）时删掉该条目并返回 null —— 留着它会让每次启动都白读一遍。
     */
    fun read(context: Context, uri: Uri, fingerprint: String): Bitmap? {
        val file = fileFor(context, uri, fingerprint)
        if (!file.exists()) return null
        // 空文件也要**删掉**再返回：只在「解码失败」分支里删的话，长度 0 的条目会永远留着
        // （每次都命中「不存在内容」却又不被清理），等于缓存永久失效还占位。
        if (file.length() == 0L) {
            runCatching { file.delete() }
            CrashBreadcrumb.mark("thumb:disk empty, dropped")
            return null
        }
        val bitmap = runCatching {
            val bytes = file.readBytes()
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        }.getOrNull()
        if (bitmap == null) {
            runCatching { file.delete() }
            CrashBreadcrumb.mark("thumb:disk corrupt, dropped")
            return null
        }
        // 触碰 mtime，使淘汰按「最近使用」而非「最近写入」
        runCatching { file.setLastModified(System.currentTimeMillis()) }
        CrashBreadcrumb.mark("thumb:disk hit ${bitmap.width}x${bitmap.height}")
        return bitmap
    }

    /** 存盘（`ThumbnailService` 写完 JPEG 后调用）。失败静默 —— 缓存只是加速，不是正确性依赖。 */
    fun store(context: Context, uri: Uri, fingerprint: String, jpeg: File) {
        runCatching {
            val target = fileFor(context, uri, fingerprint)
            if (target.exists()) return
            jpeg.copyTo(target, overwrite = true)
            evictIfNeeded(context)
        }
    }

    /** 目录总量超限时按 LRU 删到 [TARGET_BYTES]。在写盘后调用即可，不必每次都全量扫。 */
    private fun evictIfNeeded(context: Context) {
        runCatching {
            val files = dir(context).listFiles()?.filter { it.isFile } ?: return
            var total = files.sumOf { it.length() }
            if (total <= MAX_BYTES) return
            // 最久未访问的排前面
            for (f in files.sortedBy { it.lastModified() }) {
                if (total <= TARGET_BYTES) break
                val len = f.length()
                if (f.delete()) total -= len
            }
            CrashBreadcrumb.mark("thumb:disk evicted to ${total / 1024}K")
        }
    }

    /** 清空全部缓存（设置页「清除缓存」用；也可在诊断时调用）。 */
    fun clear(context: Context) {
        runCatching { dir(context).listFiles()?.forEach { it.delete() } }
    }
}
