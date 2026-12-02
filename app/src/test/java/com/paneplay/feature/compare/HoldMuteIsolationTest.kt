package com.paneplay.feature.compare

import com.paneplay.functionBody
import com.paneplay.hasSnippet
import com.paneplay.stripComments
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 长按变速**不得写全局静音状态**（源码级接线门）。
 *
 * 为什么需要它：`isMuted` 是用户可见、随会话存档持久化的状态，而长按只需要「关掉音轨」
 * （ExoPlayer 无音频时钟即走 drop-to-keyframe）。原先 `startHoldStep` 在同步档额外写了
 * `isMuted = true` + `setMuted(true)`，两个后果都是真的：
 *  · `55873fa` 把长按收进同步集合后，长按**一路**会静音**所有同步路**；
 *  · `endHoldStep` 有一条在恢复之前就 `return` 的路径（`holdWasPlaying` 缺失），
 *    静音因此永久残留——而旧 UI 里静音会把音量滑杆一并禁用，用户被卡在不可交互的弹层。
 *
 * 行为层的正门是 `MutedVolumeSliderE2ETest`（真实触摸）；本门兜住另一面：
 * 只要有人把静音写回长按路径，这里立刻红。
 */
class HoldMuteIsolationTest {
    private val main = File("src/main/java/com/paneplay/MainActivity.kt").readText()

    @Test
    fun startHoldDoesNotTouchGlobalMute() {
        val body = stripComments(functionBody(main, "startHoldStep"))
        assertTrue(
            "长按不得写 isMuted（会持久化 + 放大到全部同步路），实际函数体：\n$body",
            !Regex("""\bisMuted\s*=""").containsMatchIn(body),
        )
        assertTrue(
            "长按不得调用 setMuted（同上，改用 setAudioRenderingDisabledForSync）",
            !body.hasSnippet("setMuted("),
        )
    }

    @Test
    fun holdStillDisablesAudioRendering() {
        // 反向保证：确实关掉了音轨（否则长按变速会退化回「带音频时钟变速 → 转圈」）
        val body = stripComments(functionBody(main, "startHoldStep"))
        assertTrue(
            "同步档长按必须关音轨渲染（无音频时钟 → drop-to-keyframe），实际：\n$body",
            body.hasSnippet("setAudioRenderingDisabledForSync()"),
        )
        assertTrue(
            "独立路长按必须单路静音（只影响该路，不写全局）",
            body.hasSnippet("setSourceMuted(sourceId, true)"),
        )
    }
}
