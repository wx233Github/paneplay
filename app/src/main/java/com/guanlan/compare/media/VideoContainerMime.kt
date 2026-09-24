package com.guanlan.compare.media

object VideoContainerMime {

    /** MPEG-TS 容器的 MIME。见 [isMpegTs] 与 [fromFileName]。 */
    const val MPEG_TS = "video/mp2t"

    /**
     * 该文件名是否为 **MPEG-TS** 容器（`.ts` / `.m2ts` / `.mts`）。
     *
     * 为什么要单独提供这个判定、而不是让调用方自己比 MIME 字符串：MPEG-TS 有一类**已知且稳定**
     * 的行为 —— 系统 `MediaMetadataRetriever` 读不出它的元数据。真机实测（2026-09-24）：
     * 每次必然走到 `no metadata, defer to thumb process`，而那次尝试要花约 **2.2 秒**扫描。
     * 调用方（缩略图读取）据此可以**直接跳过那次必然失败的探测**。
     *
     * 依据文件名而非探测：这是**容器级属性**，与具体文件内容无关。
     */
    fun isMpegTs(fileName: String?): Boolean = fromFileName(fileName) == MPEG_TS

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
        "ts", "m2ts", "mts" -> MPEG_TS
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
