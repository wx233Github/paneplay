package com.guanlan.compare.media

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 「MMR 读不出元数据就不许再取帧」的回归门 —— 真机 native 崩溃（2026-09-22）。
 *
 * ## 缺陷形态
 *
 * `VideoThumbnailReader.readWithRetriever` 原先把「`extractMetadata` 读不出宽高」当成
 * 「退回原尺寸取帧」的兜底，于是对 MPEG-TS 调用 `MediaMetadataRetriever.getFrameAtTime()`。
 * 结果：**native 崩溃**（SIGSEGV），整个 app 挂掉。Java 的 `runCatching` 拦不住，
 * 因为崩在 native 层。
 *
 * ## 实测证据（面包屑 `CrashBreadcrumb`）
 *
 * ```
 * 21:05:53.539 thumb:read seg=.../Dolby OnOff.ts
 * 21:05:55.668 thumb:mmr size=null x null        ← 最后一行，其后进程死亡
 * ```
 *
 * 6 个流里 5 个读出了尺寸（720x1280 / 3840x2160 / 1920x1080 …）并全部 `ok(retriever)`；
 * **唯一读出 `null` 的正是 .ts，唯一崩的也是它**。
 *
 * ## 反证（排除「只是 Java 异常」）
 *
 * 那行本就在 `runCatching` 内：若是 Java 异常会被吞掉、继续走 `readWithExoPlayer`，
 * 而后者首行必打 `thumb:attach*` 埋点 —— 实测**一条都没有**。故进程在到达它之前就死了。
 *
 * ## 为什么用源码扫描而不是行为测试
 *
 * 触发条件是「MMR 对该容器返回 null 元数据」，而 MMR 是**系统组件**，Robolectric 里
 * 造不出「读得出/读不出」的真实两态（shadow 恒为空实现），无法在 JVM 侧复现 native 崩溃。
 * 因此退而锁「调用结构」：判据必须是「元数据有效才调用取帧」，
 * 而不是原来的「无效则退回取帧」——后者是可被机器否证的形状。
 */
class MmrFrameRequiresMetadataTest {

    private fun readerSource(): String =
        File("app/src/main/java/com/guanlan/compare/media/VideoThumbnailReader.kt")
            .let { if (it.exists()) it else File("src/main/java/com/guanlan/compare/media/VideoThumbnailReader.kt") }
            .readText()

    /**
     * 剥掉行注释。
     *
     * 必须剥：本文件的注释里**故意写着** `getFrameAtTime()`（解释「原实现这么调才崩的」），
     * 不剥就会把注释文字当成真实调用，门恒红且理由错误 —— 这正是源码扫描门的经典陷阱。
     * 只剥行注释足够：本文件没有块注释里的代码样例。
     */
    private fun stripLineComments(code: String): String =
        code.lines().joinToString("\n") { line -> line.substringBefore("//") }

    /**
     * 取帧调用必须位于 `width == null … return null` 这一支的 **else** 里。
     *
     * 判据形状：`getScalingFrameAtTime`/`getFrameAtTime` 不得出现在「元数据为空」的分支中。
     * 用「空值分支内是否有取帧调用」来判断 —— 原缺陷形态正是「空值分支里调了 getFrameAtTime」。
     */
    @Test
    fun nullMetadataBranchMustNotRetrieveFrame() {
        val source = stripLineComments(readerSource())
        val start = source.indexOf("private fun readWithRetriever")
        assertTrue("找不到 readWithRetriever", start >= 0)
        val end = source.indexOf("private fun readWithThumbnailProcess", start)
        assertTrue("找不到 readWithThumbnailProcess（用于界定范围）", end > start)
        val body = source.substring(start, end)

        // 判据按**该 if 的配对 else** 取：`if (... width == null ...) {` 之后，第一个
        // `} else {` 之前的内容即「元数据为空」分支。注意必须从 `if (` 起找，不能直接从
        // `width == null` 起 —— 那样第一个 `} else {` 会匹配到外层 `use { }` 的闭合。
        val ifAt = body.indexOf("if (width == null")
        assertTrue("readWithRetriever 里应有对 width == null 的显式判定", ifAt >= 0)
        val elseAt = body.indexOf("} else {", ifAt)
        assertTrue("width == null 判定后应有 else 分支", elseAt > ifAt)
        val nullBranch = body.substring(ifAt, elseAt)

        assertTrue(
            "「元数据为空」的分支里不得调用取帧：MMR 读不出该容器的元数据就说明不支持它，" +
                "强取帧会在 native 层崩（2026-09-22 真机实证）。分支内容=\n$nullBranch",
            !nullBranch.contains("getFrameAtTime"),
        )
        assertTrue(
            "该分支必须显式返回 null，把流交给 `:thumb` 进程路径",
            nullBranch.contains("null"),
        )
    }

    /** 反向对照：元数据**有效**时仍必须取帧（别为了修崩而把正常路径也砍掉）。 */
    @Test
    fun validMetadataBranchStillRetrievesFrame() {
        val source = stripLineComments(readerSource())
        val start = source.indexOf("private fun readWithRetriever")
        val end = source.indexOf("private fun readWithThumbnailProcess", start)
        val body = source.substring(start, end)
        val ifAt = body.indexOf("if (width == null")
        val elseAt = body.indexOf("} else {", ifAt)
        val validBranch = body.substring(elseAt)
        assertTrue(
            "元数据有效时必须取帧，否则所有缩略图都会消失",
            validBranch.contains("getScaledFrameAtTime") || validBranch.contains("getFrameAtTime"),
        )
    }

    /** 面包屑必须留在 retriever 边界上：下次若仍崩，报告要能区分「崩在内部」与「正常返回」。 */
    @Test
    fun readerMarksRetrieverBoundary() {
        val source = stripLineComments(readerSource())
        assertTrue(
            "read() 必须埋「retriever returned」边界标记，否则无法区分崩在内部还是已返回",
            source.contains("thumb:retriever returned"),
        )
    }
}
