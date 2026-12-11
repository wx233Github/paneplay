package com.paneplay.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** 更新通道。稳定版=只用非预发布；测试版=可含预发布。 */
enum class UpdateChannel(
    val label: String
) {
    STABLE("稳定版"),
    BETA("测试版"),
    ;

    companion object {
        fun fromStored(value: String?): UpdateChannel = entries.firstOrNull { it.name == value } ?: STABLE
    }
}

/** 一条可用更新（来自 GitHub Releases）。[versionName] 即 tag（如 v0.2.0）。 */
data class UpdateInfo(
    val tagName: String,
    val versionName: String,
    val notes: String,
    val apkUrl: String?,
    val apkSize: Long,
    val prerelease: Boolean,
    val publishedAt: String,
    val htmlUrl: String,
)

/**
 * 版本检查（GitHub Releases）与 APK 下载/安装。
 *
 * 只用 `HttpURLConnection` + `org.json`，不引入 OkHttp/Retrofit 等依赖。
 * 只做版本查询，不上传任何本地数据。语义版本比较逻辑是纯函数，可单测。
 */
object UpdateChecker {
    private const val REPO = "wx233Github/paneplay"
    private val SEMVER = Regex("""^[vV]?(\d+)\.(\d+)\.(\d+)""")

    /** 只认语义 tag（vX.Y.Z…）；CI 的 `ci-*` 时间戳 tag 不算发布版本（仅单测/兼容用，检查逻辑已改为按发布时间比较）。 */
    fun isSemanticTag(tag: String): Boolean = SEMVER.containsMatchIn(tag.trim())

    /** 把 GitHub 的 ISO-8601 `published_at` 解析为毫秒时间戳；解析失败返回 0。 */
    fun publishedAtMs(iso: String): Long =
        runCatching { java.time.Instant.parse(iso.trim()).toEpochMilli() }.getOrDefault(0L)

    /** 返回 -1(local<remote) / 0 / 1(local>remote)。非语义值按 0 处理段。 */
    fun compareVersions(local: String, remote: String): Int {
        val a = segments(local)
        val b = segments(remote)
        val n = maxOf(a.size, b.size)
        for (i in 0 until n) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return if (x < y) -1 else 1
        }
        return 0
    }

    private fun segments(v: String): List<Int> {
        val m = SEMVER.find(v.trim()) ?: return emptyList()
        return listOf(
            m.groupValues[1].toIntOrNull() ?: 0,
            m.groupValues[2].toIntOrNull() ?: 0,
            m.groupValues[3].toIntOrNull() ?: 0,
        )
    }

    /**
     * 查询最新可用版本。返回 null 表示「没有符合条件的语义版本发布会」（视为已是最新）。
     * 网络/解析错误抛出异常，由调用方转为失败态。
     */
    fun checkLatest(channel: UpdateChannel): UpdateInfo? {
        val conn = (URL("https://api.github.com/repos/$REPO/releases?per_page=30").openConnection() as HttpURLConnection).apply {
            connectTimeout = 8000
            readTimeout = 8000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "PanePlay")
        }
        try {
            val code = conn.responseCode
            if (code == 403) throw RuntimeException("GitHub 访问受限，请稍后再试")
            if (code !in 200..299) throw RuntimeException("HTTP $code")
            val text = conn.inputStream.bufferedReader().use { it.readText() }
            val arr = JSONArray(text)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                if (o.optBoolean("draft")) continue
                val pre = o.optBoolean("prerelease")
                if (channel == UpdateChannel.STABLE && pre) continue
                val tag = o.optString("tag_name")
                // 不按语义 tag 过滤：本项目发布都是 CI 的 `ci-*`，靠发布时间判新旧（见调用方）。
                var apk: String? = null
                var apkSize = 0L
                val assets = o.optJSONArray("assets")
                if (assets != null) {
                    for (j in 0 until assets.length()) {
                        val a = assets.getJSONObject(j)
                        if (a.optString("name").endsWith(".apk", ignoreCase = true)) {
                            apk = a.optString("browser_download_url")
                            apkSize = a.optLong("size")
                            break
                        }
                    }
                }
                return UpdateInfo(
                    tagName = tag,
                    versionName = tag,
                    notes = extractReleaseNotes(o.optString("body")),
                    apkUrl = apk,
                    apkSize = apkSize,
                    prerelease = pre,
                    publishedAt = o.optString("published_at"),
                    htmlUrl = o.optString("html_url"),
                )
            }
            return null
        } finally {
            conn.disconnect()
        }
    }
}

/**
 * 从 Release body 提取展示用的更新条目：优先取以 `- ` 开头的行（最多 6 条，
 * 与 CI 写入的「自动汇总 + CHANGELOG」双来源格式对应）；没有条目时回退整段原文。
 */
private fun extractReleaseNotes(body: String): String {
    if (body.isBlank()) return ""
    val bullets = body.lineSequence()
        .map { it.trim() }
        .filter { it.startsWith("- ") }
        .take(6)
        .toList()
    return if (bullets.isEmpty()) body else bullets.joinToString("\n")
}

/** APK 下载到缓存 + 拉起系统安装器。 */
object UpdateInstaller {
    private const val APK_NAME = "paneplay-update.apk"

    /**
     * 下载 APK 到缓存，边下边回报进度（[onProgress] 的 total 取响应 Content-Length，
     * 拿不到时为 0，由调用方回退到 `UpdateInfo.apkSize`）。
     *
     * 协程取消时抛 [kotlinx.coroutines.CancellationException] 并删掉写了一半的文件，
     * 调用方据此回到「发现新版本」态（不能把取消当失败处理）。
     */
    suspend fun downloadToCache(
        context: Context,
        url: String,
        onProgress: (downloaded: Long, total: Long) -> Unit = { _, _ -> },
    ): File? = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        val out = File(dir, APK_NAME)
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15000
            readTimeout = 30000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "PanePlay")
            setRequestProperty("Accept", "application/octet-stream")
        }
        try {
            if (conn.responseCode !in 200..299) return@withContext null
            val total = conn.contentLengthLong.takeIf { it > 0L } ?: 0L
            var downloaded = 0L
            conn.inputStream.use { input ->
                out.outputStream().use { output ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val n = input.read(buf)
                        if (n < 0) break
                        output.write(buf, 0, n)
                        downloaded += n
                        onProgress(downloaded, total)
                    }
                }
            }
            if (out.length() <= 0L) null else out
        } catch (e: kotlinx.coroutines.CancellationException) {
            out.delete()
            throw e
        } catch (e: Exception) {
            out.delete()
            null
        } finally {
            conn.disconnect()
        }
    }

    /** 用系统安装器打开 APK；首次需用户在系统里允许「安装未知应用」。 */
    fun install(context: Context, apk: File) {
        val uri: Uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apk)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}

/** 一条发布记录（「关于 → 更新日志」用，直接来自 GitHub Releases）。 */
data class ReleaseNote(
    val tagName: String,
    val publishedAt: String,
    val body: String
)

/**
 * 拉取发布列表（新→旧）。与 [UpdateChecker] 同源、同 User-Agent；只取渲染需要的三个字段。
 * 网络或解析失败直接抛异常，由调用方回退到 APK 内置的 CHANGELOG。
 */
object ReleaseNotesApi {
    fun fetch(limit: Int = 12): List<ReleaseNote> {
        val conn = (URL("https://api.github.com/repos/wx233Github/paneplay/releases?per_page=$limit").openConnection() as HttpURLConnection).apply {
            connectTimeout = 8000
            readTimeout = 8000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "PanePlay")
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) throw RuntimeException("HTTP $code")
            val arr = JSONArray(conn.inputStream.bufferedReader().use { it.readText() })
            val out = ArrayList<ReleaseNote>(arr.length())
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                if (o.optBoolean("draft")) continue
                out += ReleaseNote(
                    tagName = o.optString("tag_name"),
                    publishedAt = o.optString("published_at"),
                    body = o.optString("body"),
                )
            }
            return out
        } finally {
            conn.disconnect()
        }
    }
}
