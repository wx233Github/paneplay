package com.example.videocompare.media

object VideoContainerMime {
    fun fromFileName(fileName: String?): String? = when (
        fileName?.substringAfterLast('.', "")?.lowercase()
    ) {
        "ts", "m2ts", "mts" -> "video/mp2t"
        "mkv" -> "video/x-matroska"
        "webm" -> "video/webm"
        "mov" -> "video/quicktime"
        "avi" -> "video/x-msvideo"
        "mpg", "mpeg", "mpe" -> "video/mpeg"
        "mp4", "m4v" -> "video/mp4"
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
