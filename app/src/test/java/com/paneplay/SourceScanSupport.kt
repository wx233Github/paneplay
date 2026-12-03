package com.paneplay

/**
 * 源码扫描类门（`*WiringTest`）的公共件。
 *
 * ## 为什么集中在一处
 * 本会话里同一份 `stripComments` 曾在三个门里各写一遍。它踩的坑（注释里写着与代码**同样的字面量**
 * 会把断言悄悄满足）在三个门里是同一类假绿 —— 三份实现必然各自漂移，而漂移的那份不会报错，
 * 只会让某个门从「能判」退化成「恒真」。
 *
 * 三条纪律（都付过学费）：
 * 1. **否定断言一律先剥注释**（`stripComments`；只做存在判定时用弱的 `stripLineComments`）；
 * 2. **判据范围必须落进被判函数体**（[functionBody]），整文件判会被同名代码满足；
 * 3. 辅助函数遇到不认识的写法要**响亮失败**，不能静默返回一段张冠李戴的文本。
 */
internal fun stripComments(src: String): String = src
    .lineSequence()
    .map { line ->
        // 行注释：`//` 之后一律丢掉（注意不要误伤字符串里的 `//`——门扫的是自己仓库的源码，
        // 出现这种字面量时按「就在那一行」处理，宁可多剥一点也不要漏剥注释）
        val i = line.indexOf("//")
        if (i >= 0) line.substring(0, i) else line
    }
    .filterNot { line ->
        // 块注释行：以 `*` 或 `/*` 开头（KDoc 正文行）
        val t = line.trimStart()
        t.startsWith("*") || t.startsWith("/*")
    }
    .joinToString("\n")

/**
 * 只剥**行注释**，保留 KDoc 与整行块注释。
 *
 * 取向是**存在判定用弱的、否定判定用强的**：少剥一层最多少判（漏报），
 * 多剥一层会把 KDoc 里的反例片段当成真代码（误报）。故「某写法还在不在」用本函数，
 * 「代码里绝不能还有这个写法」用 [stripComments]。
 */
internal fun stripLineComments(src: String): String = src.lineSequence()
    .map { line ->
        val i = line.indexOf("//")
        if (i >= 0) line.substring(0, i) else line
    }
    .joinToString("\n")

/** 块注释：斜杠星号起、星号斜杠止，非贪婪跨行匹配。 */
private val BLOCK_COMMENT = Regex("/\\*[\\s\\S]*?\\*/")

/**
 * 块注释起始符（斜杠 + 星号）。
 *
 * 为什么不直接写字面量：Kotlin 的块注释**可嵌套**，在 KDoc 正文里写出这个两字符序列会
 * 开一层嵌套注释、把后面的代码整段吃掉（本次实测踩到：「未闭合注释」编译错）。
 */
private const val COMMENT_OPEN = "/" + "*"

/**
 * 在 [stripComments] 之上**再整段吃掉 `/* … */`**（含 KDoc、含单行内联写法）。
 *
 * ## 这是个危险工具，用之前先确认目标文件里没有字面 `/*` 的字符串
 *
 * 它靠非贪婪正则 `/*…*/` 配对：只要源码的**字符串字面量**里出现这两个字符（例如解释渲染管线的
 * 文案、或正则字面量本身），配对就会从那里开始、一路吞到下一个 `*/` —— 把中间的真代码整段吃掉，
 * 于是「代码里还有没有 X」的断言恒真、门静默失效。
 *
 * 本仓实测踩过两次：一次是本助手的首版被用在 MainActivity 上，吞掉了 `onStop` 里的
 * `if (appDestination.isCompareWorkbench) saveSession()`，让 `NavigationConvergenceTest` 报红；
 * 另一次见 `OffsetRowStabilityTest` 的 KDoc。
 *
 * 所以：**默认用 [stripComments]**（逐行、不会吞代码）；只有目标文件已确认没有该字面量、
 * 且确实需要剥掉内联块注释时才用本函数（当前仅 `ThumbnailCpuPathForbiddenTest` 与
 * `SliderGlassWiringTest` 两处，它们的判据都在自己 KDoc 里写明了这一点）。
 */
internal fun stripCommentsAndBlocks(src: String): String = src
    // 保留原有换行数：换成空串会把块前后的两行并成一行，可能**造出**本不存在的匹配
    .replace(BLOCK_COMMENT) { m -> "\n".repeat(m.value.count { it == '\n' }) }
    .let { stripComments(it) }

/**
 * 只剥**整行**注释（行首为行注释符或块注释起始符的行整行作废），**不碰行内 `//`**。
 *
 * 与 [stripLineComments] 的区别就是「碰不碰行内」：行内 `//` 很可能是字符串里的 `https://`，
 * 削掉它会改变源码文本、让判据失真。本仓有四个门各自实现了这一版，KDoc 里三次强调同一句
 * 「不碰行内 `//`」—— 所以它不是冗余，是**第三种刻意语义**，收进来而不是合并掉。
 */
internal fun stripWholeLineComments(src: String): String = src.lines().joinToString("\n") { line ->
    val t = line.trimStart()
    if (t.startsWith("//") || t.startsWith("*") || t.startsWith(COMMENT_OPEN)) "" else line
}

/**
 * 剥掉 XML 注释块（manifest 用）。
 *
 * 与 [stripComments] 是两个东西：manifest 的说明注释里**同样写着** `smallestScreenSize`、
 * `FOREGROUND_SERVICE_MEDIA_PLAYBACK` 这些关键字，不剥的话断言会被注释满足 ——
 * 于是「把那行真代码删掉」照样绿（实测踩到，两条 manifest 判据当时都没真正被验证）。
 */
internal fun stripXmlComments(src: String): String =
    src.replace(Regex("<!--.*?-->", RegexOption.DOT_MATCHES_ALL), "")

/**
 * 取函数体（大括号配对逐层计数）。
 *
 * 支持扩展函数写法 `fun MainActivity.xxx(...)` 与 `override fun xxx()`：只找 `fun xxx(` 的版本
 * 定位不到扩展函数（那一次的假红就是这么来的）。
 *
 * **表达式体**（`fun f() = expr`）会显式失败：它没有花括号，`indexOf('{')` 会跳到**下一个函数**
 * 的括号，于是门判的是别处的代码 —— 这是最难发现的假绿。遇到这种函数请改用文本判据。
 */
internal fun functionBody(source: String, name: String): String {
    val match = Regex("""fun\s+(?:[A-Za-z_][\w.]*\.)?$name\s*\(""").find(source)
    check(match != null) { "必须能定位到函数 $name（改名/搬走后对应的门要同步改）" }
    val open = source.indexOf('{', match!!.range.first)
    check(open >= 0) { "函数 $name 必须有函数体" }
    // 判断 `=` 时要跳过参数表里的默认值（`fun f(x: Int = 1) {`），故只在括号深度 0 处认。
    // 初始深度为 **1**：子串从参数表的 `(` **之后**开始，此刻正在参数表里面；
    // 起始写成 0 的话，默认值会被当成表达式体（实测踩到）。
    var parenDepth = 1
    var expressionBody = false
    for (ch in source.substring(match.range.last + 1, open)) {
        when (ch) {
            '(', '[' -> parenDepth++
            ')', ']' -> parenDepth--
            '=' -> if (parenDepth <= 0) expressionBody = true
        }
    }
    check(!expressionBody) {
        "函数 $name 是**表达式体**，`functionBody` 会读到下一个函数的花括号 —— 请改用文本判据"
    }
    var depth = 0
    for (i in open until source.length) {
        when (source[i]) {
            '{' -> depth++
            '}' -> {
                depth--
                if (depth == 0) return source.substring(open, i + 1)
            }
        }
    }
    error("函数 $name 的大括号不配对")
}

/**
 * 空白无关的源码片段匹配。
 *
 * 为什么需要：接线门钉的是源码**原文片段**（`contains("controls = PerVideoControls(")`），
 * 而格式化工具会把同一行折成两行 —— 2026-12-02 实测 `ktlint --format` 让 33 枚门一次全红，
 * 全是「排版变了、片段匹配不到」，而接线本身一个字没动。
 *
 * 判据不变（还是「这段代码在不在」），只是比较前把**连续空白压成一个空格**。
 * 由此带来的宽松：不再能断言换行位置与缩进宽度 —— 那类判据本来就该用像素门或常量断言，
 * 不该靠源码扫描（见 AGENTS「落门分档」B 档）。
 */
internal fun String.hasSnippet(snippet: String): Boolean =
    squashWhitespace().contains(snippet.squashWhitespace())

private fun String.squashWhitespace(): String =
    trim().lineSequence()
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .joinToString(" ")
        .replace(Regex(" {2,}"), " ")

/**
 * 对比页的**四个源文件**（2026-12-03 从单个 `CompareScreen.kt` 按职责拆出）：
 * 入口与状态 · 工具栏 · 画格 · 覆盖层。
 *
 * 接线门原先只读 `CompareScreen.kt`，拆分后必须按「对比页整包」读——判据是「这段接线在不在」，
 * 不该因为文件搬家而红（`hasSnippet` 已经是空白无感，这里同样按内容不按位置）。
 * 顺序固定：入口 → 工具栏 → 画格 → 覆盖层，跨文件的位置比较才有稳定含义。
 */
internal fun compareSources(root: String = ""): String = listOf(
    "CompareScreen.kt",
    "CompareToolbar.kt",
    "ComparePane.kt",
    "CompareOverlays.kt",
).joinToString("\n") { java.io.File("${root}src/main/java/com/paneplay/feature/compare/$it").readText() }
