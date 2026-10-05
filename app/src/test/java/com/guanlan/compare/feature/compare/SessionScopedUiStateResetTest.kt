package com.guanlan.compare.feature.compare

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 跨会话残留清理的**接线门**（源码级）。
 *
 * 真机报障：竖屏整帧长按静音键后返回主页、再进另一个会话，**音量条还在**。
 * 根因：这批状态挂在 Activity 上（`MainActivity.kt` 约 415 行起），而底层工作区是常驻组合
 * （项目不上 NavHost，为的是播放器表面不搬迁）⇒ 切会话时它们不会被清；新会话的视频 id
 * 又是 `video-0` 这种按下标派生的可复用 id，于是接着显示。修法：在 `setContent` 里按
 * `currentSessionId` 清掉这一批（音量条开关 / 预览来源 / 长按态 / 面板消息与动作 /
 * 状态提示 / 导出反馈）。
 *
 * ⚠️ **能力边界（务必不要误读本门）**：
 *  · 它**只证明"清理那几行还写在会话切换处"**；
 *  · 它**不证明清理真的被执行**，也**不证明这些状态真的会反映到界面上**；
 *  · 真实效果由真机人工验收兜底（本条 bug 正是用户真机发现并复验的）。
 *
 * 之所以仍要它：这段接线**编译器管不到**（漏写一行照样编译通过），而最可能发生的回归
 * 恰恰是"有人把清理删了、或只删了其中一行"——那种情况本门必红。
 * 判据里先把行尾注释剥掉，避免注释里出现同名赋值造成**假绿**。
 */
class SessionScopedUiStateResetTest {

    private val main = File("src/main/java/com/guanlan/compare/MainActivity.kt").readText()

    /** 会话切换处必须把这一批残留状态逐个清掉（少一个 → 那一类残留会被带进新会话）。 */
    @Test
    fun sessionSwitchClearsEveryResidualUiState() {
        val anchor = "LaunchedEffect(currentSessionId) {"
        assertTrue(
            "切会话时必须在 `$anchor` 处做清理（找不到该锚点）",
            main.contains(anchor),
        )
        // 取锚点后 16 行、剥掉行尾注释再判定：注释里的同名赋值不算数
        val block = main.substringAfter(anchor).lineSequence()
            .take(16)
            .joinToString("\n")
            .lineSequence()
            .joinToString("\n") { it.substringBefore("//") }

        listOf(
            "sourceVolumeOpenFor = null",
            "sourceSeekPreviewSource = null",
            "holdSourceState = null",
            "panelMessage = null",
            "panelMessageAction = null",
            "statusMessage = null",
            "exportFeedback = null",
        ).forEach { assignment ->
            assertTrue(
                "会话切换清理里缺少 `$assignment` —— 这一类残留会跟着进新会话（真机报障的那条路径）",
                block.contains(assignment),
            )
        }
    }
}
