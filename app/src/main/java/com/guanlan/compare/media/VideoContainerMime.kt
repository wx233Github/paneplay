package com.guanlan.compare.media

object VideoContainerMime {
    /**
     * 扩展名 → 容器 MIME。
     *
     * ⚠ 这个值**不参与解析器选择**：media3 1.11 的 `ExtractorsFactory` 只有
     * `createExtractors()` 与 `createExtractors(uri, headers)`，没有按 MIME 取 extractor 的重载
     * （读依赖 jar 的字节码得出）。它只做两件事：`isVideoUri` 准入，以及避免被
     * `DefaultMediaSourceFactory` 判成流媒体（那里只认 HLS/DASH/SS 的 MIME）。容器识别由
     * ExoPlayer 自己嗅探，所以这里写错 MIME 不会导致解码器选不到。
     *
     * 🚫 不得添加 wmv / asf / rm / rmvb / mxf：ExoPlayer 没有对应 extractor，
     * 加了只会让这些文件通过准入、到播放才失败，比直接不收更难排查。
     */
    fun fromFileName(fileName: String?): String? = when (
        fileName?.substringAfterLast('.', "")?.lowercase()
    ) {
        "ts", "m2ts", "mts" -> "video/mp2t"
        "mkv" -> "video/x-matroska"
        "webm" -> "video/webm"
        "mov" -> "video/quicktime"
        "avi" -> "video/x-msvideo"
        "mpg", "mpeg", "mpe", "vob", "mpv", "m2p" -> "video/mpeg"
        "mp4", "m4v", "f4v" -> "video/mp4"
        "flv" -> "video/x-flv"
        "ogv" -> "video/ogg"
        "3gp" -> "video/3gpp"
        "3g2" -> "video/3gpp2"
        else -> null
    }

    fun preferFor(fileName: String?, resolverMime: String?): String? {
        val extensionMime = fromFileName(fileName)
        return when {
            extensionMime != null -> extensionMime
            resolverMime?.startsWith("video/") == true -> resolverMime
            else -> null
        }
    }
}
