package com.guanlan.compare.media.library

/**
 * 视频文件改名的**纯规则**：拆基名/扩展名、判合法、判重名。
 *
 * 为什么单拎出来：这几条要在「对话框边打字边校验」的那一帧上跑（每敲一个字一次），
 * 而它们不该知道 MediaStore、Context、协程 —— 只有这样才测得动、也才不会有第二种实现。
 */
object VideoNameRules {

    /** 文件名里不允许出现的字符（Windows/FAT 与多数文件系统的交集，用户肉眼能理解的集合）。 */
    private val IllegalChars = charArrayOf('/', '\\', ':', '*', '?', '"', '<', '>', '|')

    /**
     * 可编辑的「基名」：最后一个点之后算扩展名。
     *
     * 没有点、或以点开头的隐藏文件（`.nomedia`）一律整体当基名 —— 它们没有"扩展名"这个概念，
     * 拆错了会让用户改名时莫名多出一个点。
     */
    fun baseName(displayName: String): String {
        val dot = displayName.lastIndexOf('.')
        return if (dot <= 0) displayName else displayName.substring(0, dot)
    }

    /** 扩展名（**含**前导点，如 `.mp4`）；没有扩展名时返回空串。 */
    fun extensionOf(displayName: String): String {
        val dot = displayName.lastIndexOf('.')
        return if (dot <= 0) "" else displayName.substring(dot)
    }

    /**
     * 校验新基名。
     *
     * @param base 用户输入的基名（未 trim）。
     * @param extension 原文件的扩展名（含点），会原样拼回去 —— 扩展名不让改，改成 `.mp` 就打不开了。
     * @param siblingNames 同目录下**其它**文件的显示名（不含被改名的那一个）。
     * @param selfName 被改名的文件当前显示名（与它同名不算冲突）。
     * @return null = 合法可提交。
     */
    fun validate(
        base: String,
        extension: String,
        siblingNames: Collection<String>,
        selfName: String,
    ): VideoNameError? {
        val trimmed = base.trim()
        if (trimmed.isEmpty()) return VideoNameError.EMPTY
        if (trimmed.any { it in IllegalChars }) return VideoNameError.ILLEGAL_CHARS
        // 末尾的点/空格在多数文件系统里会被静默吃掉，改完名字与输入不一致（如 "a." → "a"）
        if (trimmed.endsWith('.')) return VideoNameError.TRAILING_DOT
        val candidate = trimmed + extension
        // 与自己的当前名相同（含**只改大小写**）：允许 —— 若这里只比精确相等，
        // 「old.mp4 → Old.mp4」会被下面那条忽略大小写重名判据拦死，用户点开对话框什么都改不了。
        if (candidate.equals(selfName, ignoreCase = true)) return null
        // 重名判断与文件系统同口径：大小写不敏感（FAT 卡上 a.mp4 与 A.mp4 是同一个文件）
        if (siblingNames.any { it.equals(candidate, ignoreCase = true) }) return VideoNameError.DUPLICATE
        return null
    }
}

/** 改名校验失败的原因（每个都对应一句给用户看的话）。 */
enum class VideoNameError(val message: String) {
    EMPTY("名字不能为空"),
    ILLEGAL_CHARS("名字里不能有 / \\ : * ? \" < > |"),
    TRAILING_DOT("名字不能以点结尾"),
    DUPLICATE("同一目录下已经有同名文件了"),
}
