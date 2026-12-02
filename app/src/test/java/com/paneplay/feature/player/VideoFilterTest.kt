package com.paneplay.feature.player

import androidx.media3.effect.Contrast
import androidx.media3.effect.HslAdjustment
import com.paneplay.hasSnippet
import com.paneplay.playback.VideoDynamicRange
import com.paneplay.stripComments
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * 滤镜纯逻辑门（参数夹取 / 恒等判定 / 效果链 / 存档编解码）。
 *
 * ## 最要紧的一条：三个底层效果的**恒等值不是同一个数**
 * `Brightness` 的 `isNoOp` 比的是单位阵（**1f 不变**），而 `Contrast` 的 `isNoOp` 是 `== 0`
 * （**0f 才不变**，它收的是增量），`HslAdjustment.adjustSaturation` 同理。
 * 照直觉把 1.0 传给 `Contrast` 会得到一个「对比拉到爆」的画面，而且**不报错** ——
 * 所以这里除了行为断言，还扫一眼那行换算是否还在。
 *
 * 必须挂 Robolectric：`Brightness`/`Contrast` 的构造会碰 `android.opengl.Matrix`，
 * 裸 JUnit 下它是 stub（`Method setIdentityM ... not mocked`）。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class VideoFilterTest {
    private val source = File("src/main/java/com/paneplay/feature/player/VideoFilter.kt").readText()

    @Test
    fun identitySettingsProduceNoEffectChainAtAll() {
        // 挂一条 no-op 的效果也会让播放器走 GL 合成路径（多一层帧拷贝），故恒等必须是**空表**
        assertTrue(VideoFilterSettings.DEFAULT.isIdentity)
        assertEquals(emptyList<Any>(), VideoFilterEffects.build(VideoFilterSettings.DEFAULT))
    }

    @Test
    fun onlyTheNonIdentityParametersMakeItIntoTheChain() {
        // 只改亮度 → 链上只有一条
        assertEquals(1, VideoFilterEffects.build(VideoFilterSettings(brightness = 1.2f)).size)
        // 只改对比 → 链上只有一条
        assertEquals(1, VideoFilterEffects.build(VideoFilterSettings(contrast = 1.2f)).size)
        // 色相与饱和共用一个 HslAdjustment：两条都改也只有一条
        val hsl = VideoFilterEffects.build(VideoFilterSettings(hueDegrees = 30f, saturation = 1.4f))
        assertEquals(1, hsl.size)
        assertTrue(hsl.single() is HslAdjustment)
        // 三个都改 → 三条
        assertEquals(
            3,
            VideoFilterEffects.build(
                VideoFilterSettings(brightness = 1.1f, contrast = 1.1f, saturation = 1.1f),
            ).size
        )
    }

    @Test
    fun contrastIsPassedAsADeltaNotAsARatio() {
        // 行为侧：只要它不是恒等就该出一条 Contrast
        assertTrue(VideoFilterEffects.build(VideoFilterSettings(contrast = 0.8f)).single() is Contrast)
        // 语义侧：换算那行必须**减 1**（1.0 传下去 = 对比拉爆且不报错）
        val code = stripComments(source)
        assertTrue(
            "对比必须按增量传给 API（`倍率 - 1`），不是直传倍率",
            code.hasSnippet("Contrast(safe.contrast - VideoFilterSettings.IDENTITY_BRIGHTNESS)"),
        )
        assertTrue(
            "饱和度同理按增量",
            code.hasSnippet("adjustSaturation(saturationDelta)"),
        )
        assertTrue(
            "亮度同理按增量（直传倍率会在 >1 时抛 IllegalArgumentException —— 一拖滑杆就崩）",
            code.hasSnippet("Brightness(safe.brightness - VideoFilterSettings.IDENTITY_BRIGHTNESS)"),
        )
    }

    @Test
    fun parametersAreClampedSoDirtyPrefsCannotWreckThePicture() {
        val wild = VideoFilterSettings(
            brightness = 99f,
            contrast = -5f,
            saturation = 99f,
            hueDegrees = 9999f,
        ).clamped()

        assertEquals(VideoFilterSettings.BRIGHTNESS_RANGE.endInclusive, wild.brightness)
        assertEquals(VideoFilterSettings.CONTRAST_RANGE.start, wild.contrast)
        assertEquals(VideoFilterSettings.SATURATION_RANGE.endInclusive, wild.saturation)
        assertEquals(VideoFilterSettings.HUE_RANGE.endInclusive, wild.hueDegrees)
    }

    @Test
    fun encodeDecodeRoundTripsAndBadDataFallsBackToDefault() {
        val settings = VideoFilterSettings(brightness = 1.2f, contrast = 0.9f, saturation = 1.3f, hueDegrees = -45f)

        assertEquals(settings, VideoFilterSettings.decode(settings.encode()))
        // 缺段 / 非数字 / 空 / 越界：一律回落（而不是抛，也不是留一个越界值）
        assertEquals(VideoFilterSettings.DEFAULT, VideoFilterSettings.decode(null))
        assertEquals(VideoFilterSettings.DEFAULT, VideoFilterSettings.decode(""))
        assertEquals(VideoFilterSettings.DEFAULT, VideoFilterSettings.decode("1.2|0.9"))
        assertEquals(VideoFilterSettings.DEFAULT, VideoFilterSettings.decode("1.2|x|0.9|0"))
        // 越界**夹回边界**（不是回落默认）：用户手改过的值仍尽量按他的意图生效
        assertEquals(
            VideoFilterSettings.BRIGHTNESS_RANGE.endInclusive,
            VideoFilterSettings.decode("9|9|9|9").brightness,
        )
        assertFalse(VideoFilterSettings.decode("9|9|9|9").isIdentity)
    }

    // ---------- 效果链能不能挂（37：杜比视界回归的判据） ----------

    private fun hdrFormat() = androidx.media3.common.Format.Builder()
        .setSampleMimeType("video/hevc")
        .setColorInfo(
            androidx.media3.common.ColorInfo.Builder()
                .setColorTransfer(androidx.media3.common.C.COLOR_TRANSFER_ST2084)
                .build(),
        )
        .build()

    private fun sdrFormat() = androidx.media3.common.Format.Builder()
        .setSampleMimeType("video/hevc")
        .setColorInfo(
            androidx.media3.common.ColorInfo.Builder()
                .setColorTransfer(androidx.media3.common.C.COLOR_TRANSFER_SDR)
                .build(),
        )
        .build()

    private val changed = VideoFilterSettings.DEFAULT.copy(brightness = 1.2f)

    @Test
    fun identityNeverAttachesEvenWhenTheRangeWouldAllowIt() {
        assertFalse(
            "恒等时绝不能挂：空表也会走到视频渲染器（ExoPlayerImpl 无空表短路、渲染器无 isEmpty 早退），" +
                "「没效果」不等于「不碰」",
            filterEffectsAllowed(VideoFilterSettings.DEFAULT, VideoDynamicRange.SDR, null),
        )
    }

    @Test
    fun nonSdrNeverAttaches() {
        for (range in listOf(
            VideoDynamicRange.DOLBY_VISION,
            VideoDynamicRange.HDR10,
            VideoDynamicRange.HLG,
        )) {
            assertFalse(
                "$range 上必须拦住：把 DV/HDR 接进 GL 合成会丢元数据（真机实测颜色不对、甚至播不了）",
                filterEffectsAllowed(changed, range, null),
            )
        }
    }

    @Test
    fun sdrAllowsTheChain() {
        assertTrue(filterEffectsAllowed(changed, VideoDynamicRange.SDR, null))
    }

    @Test
    fun unknownRangeIsTreatedAsNotHdrSoPlainFilesKeepWorking() {
        // UNKNOWN 只在 MIME 不是 video 时出现（= 没读出来），与「确定是 HDR」不是一回事；
        // 把它一并拦掉会让普通文件的滤镜被静默停用，还显示错的提示文案
        assertTrue(filterEffectsAllowed(changed, null, null))
        assertTrue(filterEffectsAllowed(changed, VideoDynamicRange.UNKNOWN, null))
    }

    @Test
    fun theLiveTrackColorInfoIsTheLastLineOfDefence() {
        assertFalse(
            "服务侧按**当前**视频轨复判：宿主那份 dynamicRange 可能根本没读到（null），" +
                "此时轨道声明 HDR 就必须拦住",
            filterEffectsAllowed(changed, null, hdrFormat()),
        )
        assertFalse(
            "即使范围说是 SDR，轨道说是 HDR 也以轨道为准",
            filterEffectsAllowed(changed, VideoDynamicRange.SDR, hdrFormat()),
        )
        assertTrue(filterEffectsAllowed(changed, VideoDynamicRange.SDR, sdrFormat()))
    }

    @Test
    fun theRangeVerdictIsSharedWithTheUi() {
        // UI 置灰与命令行判定必须是同一口径：两边各写一份迟早会漂移
        assertTrue(VideoDynamicRange.SDR.allowsFilterEffects())
        assertTrue(VideoDynamicRange.UNKNOWN.allowsFilterEffects())
        assertTrue((null as VideoDynamicRange?).allowsFilterEffects())
        assertFalse(VideoDynamicRange.DOLBY_VISION.allowsFilterEffects())
        assertFalse(VideoDynamicRange.HDR10.allowsFilterEffects())
        assertFalse(VideoDynamicRange.HLG.allowsFilterEffects())
    }
}
