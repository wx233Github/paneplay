package com.paneplay.playback

import androidx.media3.exoplayer.mediacodec.MediaCodecInfo
import com.paneplay.functionBody
import com.paneplay.stripComments
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import com.paneplay.hasSnippet

class DecoderModeTest {
    @Test
    fun fromStoredValueDefaultsToHardware() {
        assertEquals(DecoderMode.HARDWARE, DecoderMode.fromStoredValue(null))
        assertEquals(DecoderMode.HARDWARE, DecoderMode.fromStoredValue(""))
        assertEquals(DecoderMode.HARDWARE, DecoderMode.fromStoredValue("unknown-mode"))
    }

    @Test
    fun fromStoredValueReadsAllThreeModes() {
        assertEquals(DecoderMode.HARDWARE, DecoderMode.fromStoredValue("hardware"))
        assertEquals(DecoderMode.HARDWARE_ONLY, DecoderMode.fromStoredValue("hardware_only"))
        assertEquals(DecoderMode.SOFTWARE, DecoderMode.fromStoredValue("software"))
    }

    /**
     * 标签是设置页显示文案，「自动」不能再写成「硬解优先」——否则用户以为它是强制档。
     * `prefValue` 才是持久化键，改文案不动存档（老存档仍回落 [DecoderMode.HARDWARE]）。
     */
    @Test
    fun labelsAreStableForUi() {
        assertEquals("自动（硬解优先）", DecoderMode.HARDWARE.label)
        assertEquals("仅硬解", DecoderMode.HARDWARE_ONLY.label)
        assertEquals("仅软解", DecoderMode.SOFTWARE.label)
    }

    // ── 行为门：测过滤规则本身，而不是文案。文案改错只是观感，规则改错会真的选错解码器。 ──

    @Test
    fun automaticKeepsSoftwareSoItCanBackUpHardware() {
        val infos = listOf(codec("c2.qti.avc.decoder", softwareOnly = false), codec("c2.android.avc.decoder", softwareOnly = true))

        assertEquals(
            "自动档必须原样返回（硬解优先的顺序由 MediaCodecSelector.DEFAULT 保证，软解要留着兜底）",
            listOf("c2.qti.avc.decoder", "c2.android.avc.decoder"),
            filterDecoderInfos(DecoderMode.HARDWARE, infos).map { it.name },
        )
    }

    @Test
    fun hardwareOnlyDropsEverySoftwareDecoder() {
        val infos = listOf(codec("c2.qti.avc.decoder", softwareOnly = false), codec("c2.android.avc.decoder", softwareOnly = true))

        val kept = filterDecoderInfos(DecoderMode.HARDWARE_ONLY, infos)

        assertEquals(listOf("c2.qti.avc.decoder"), kept.map { it.name })
        assertTrue("仅硬解不得留下任何 software-only 解码器", kept.none { it.softwareOnly })
    }

    @Test
    fun softwareOnlyDropsEveryHardwareDecoder() {
        val infos = listOf(codec("c2.qti.avc.decoder", softwareOnly = false), codec("c2.android.avc.decoder", softwareOnly = true))

        val kept = filterDecoderInfos(DecoderMode.SOFTWARE, infos)

        assertEquals(listOf("c2.android.avc.decoder"), kept.map { it.name })
        assertTrue("仅软解必须只剩 software-only 解码器", kept.all { it.softwareOnly })
    }

    /** 三档在同一份清单上必须给出**三个互不相同**的答案（防「仅硬解」漏了过滤而退化成「自动」）。 */
    @Test
    fun theThreeModesGiveThreeDifferentAnswers() {
        val infos = listOf(codec("hw", softwareOnly = false), codec("sw", softwareOnly = true))

        val automatic = filterDecoderInfos(DecoderMode.HARDWARE, infos).map { it.name }
        val hardwareOnly = filterDecoderInfos(DecoderMode.HARDWARE_ONLY, infos).map { it.name }
        val softwareOnly = filterDecoderInfos(DecoderMode.SOFTWARE, infos).map { it.name }

        assertNotEquals(automatic, hardwareOnly)
        assertNotEquals(hardwareOnly, softwareOnly)
        assertNotEquals(automatic, softwareOnly)
    }

    /**
     * 接线门：以上行为门测的是纯函数，**证不了**构造函数真的会调它——把 `selectorFor` 改成直接用
     * `MediaCodecSelector.DEFAULT` 时那些测试照样全绿，而设置里的档位会静默失效。
     */
    @Test
    fun theSelectorIsBuiltFromThePureFilter() {
        val source = stripComments(
            File("src/main/java/com/paneplay/playback/DecoderMode.kt").readText(),
        )
        val body = functionBody(source, "selectorFor")

        assertTrue("selectorFor 必须调用 filterDecoderInfos(mode, …)，实际函数体：$body", body.hasSnippet("filterDecoderInfos("))
        assertTrue(
            "过滤只能有一份实现：selectorFor 里不得自己 .filter 解码器列表，实际函数体：$body",
            !body.hasSnippet(".filter {"),
        )
    }

    /**
     * 造一个假的解码器条目前置元数据（`newInstance` 是 public static，不需要 Android 运行时）。
     *
     * 五个布尔的**实际次序**是 `(hardwareAccelerated, softwareOnly, vendor, forceDisableAdaptive,
     * forceEnableAdaptive)` —— 不是 `(adaptive, tunneling, secure, …)`：自适应那三个由 `capabilities`
     * 推出来。曾按后面的次序传，结果两个假解码器的 `softwareOnly` 全是 false，三条门一起报红。
     * 故此处**自检**：参数序再变就当场炸，而不是让下面的门静默测了个空集。
     */
    private fun codec(name: String, softwareOnly: Boolean): MediaCodecInfo {
        val info = MediaCodecInfo.newInstance(
            name,
            "video/avc",
            "video/avc",
            null,
            /* hardwareAccelerated= */ !softwareOnly,
            /* softwareOnly= */ softwareOnly,
            /* vendor= */ false,
            /* forceDisableAdaptive= */ false,
            /* forceEnableAdaptive= */ false,
        )
        assertEquals(
            "造装置失败：softwareOnly 没传进去（MediaCodecInfo.newInstance 的参数序变了？）",
            softwareOnly,
            info.softwareOnly,
        )
        return info
    }
}
