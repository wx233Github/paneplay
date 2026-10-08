package com.guanlan.compare.feature.player

import androidx.media3.common.ColorInfo
import androidx.media3.common.Effect
import androidx.media3.common.Format
import com.guanlan.compare.playback.VideoDynamicRange
import androidx.media3.effect.Brightness
import androidx.media3.effect.Contrast
import androidx.media3.effect.HslAdjustment

/**
 * 单视频播放页的滤镜参数。
 *
 * ## 面向用户的语义：**1 = 不变**（色相是 0 度）
 * 界面与存档一律用「倍率」直觉（亮度 1.0、对比 1.0、饱和 1.0、色相 0°）—— 用户看滑杆就知道
 * 中间位置是原样。到底层 API 的换算全部集中在 [VideoFilterEffects] 一处。
 *
 * ## ⚠ 底层 API 收的都是**增量**，不是倍率（0 = 不变）
 * `Brightness(x)` / `Contrast(x)` / `HslAdjustment.adjustSaturation(x)` **三个都一样**：
 * `isNoOp` 的判据是「矩阵 == 4×4 单位阵」或 `x == 0`，即 **0 才是原样**，全部要传 `倍率 - 1`。
 *
 * 两个后果都不报错或报得很晚，实测都踩过：
 * - 把 1.0 直传给 `Contrast` → 画面「对比拉到爆」，**一路静默**；
 * - 把倍率直传给 `Brightness` → 一旦倍率 > 1 就 **`IllegalArgumentException: brightness value
 *   outside of range from -1f to 1f`** —— 用户一拖亮度滑杆就崩。
 *
 * ## 为什么只有 4 个参数（原定 6 个）
 * `media3-effect` 没有现成的 **Gamma** 与 **锐化** 效果（逐类清点过 AAR：有 `Brightness` /
 * `Contrast` / `HslAdjustment` / `RgbAdjustment` / `ColorLut` / `ConvolutionFunction1D`…）。
 * 后两个要用 `ColorLut`（自定义查找表）或 `ConvolutionFunction1D`（自卷核）实现，
 * 属于真做事而不是「最小验证」——先不放进参数集合，免得留下两个**接不上线的滑杆**。
 */
internal data class VideoFilterSettings(
    /** 亮度倍率，1 = 不变。 */
    val brightness: Float = IDENTITY_BRIGHTNESS,
    /** 对比倍率，1 = 不变（传给 API 时减 1）。 */
    val contrast: Float = IDENTITY_BRIGHTNESS,
    /** 饱和倍率，1 = 不变（同上）。 */
    val saturation: Float = IDENTITY_BRIGHTNESS,
    /** 色相偏移（度），0 = 不变。 */
    val hueDegrees: Float = IDENTITY_HUE,
) {
    /**
     * 是否等于原样。
     *
     * 恒等时**绝不挂效果链**（见 [VideoFilterEffects.build]）：挂一条 `isNoOp` 的效果同样会让
     * 播放器走 GL 合成路径（多一层帧拷贝、可能触发重采样），与玻璃 DEFAULT 档
     * 「不许挂录制层」是同一条纪律。
     */
    val isIdentity: Boolean
        get() = brightness == IDENTITY_BRIGHTNESS &&
            contrast == IDENTITY_BRIGHTNESS &&
            saturation == IDENTITY_BRIGHTNESS &&
            hueDegrees == IDENTITY_HUE

    /** 夹到合法区间。滑杆与存档都要过它 —— 脏存档（手改过的 prefs）不该把画面搞成一块色斑。 */
    fun clamped(): VideoFilterSettings = VideoFilterSettings(
        brightness = brightness.coerceIn(BRIGHTNESS_RANGE),
        contrast = contrast.coerceIn(CONTRAST_RANGE),
        saturation = saturation.coerceIn(SATURATION_RANGE),
        hueDegrees = hueDegrees.coerceIn(HUE_RANGE),
    )

    /**
     * 编码成 `亮度|对比|饱和|色相` 的串。
     *
     * 用 `|` 而不是逗号：与 `ComparisonSessionCodec` / `RecentVideoCodec` 的历史形态一致，
     * 且浮点的 `toString` 里不可能出现它。**追加式演进**：将来加参数就往后接一段，
     * 老存档少一段时按默认值补（见 [decode]）。
     */
    fun encode(): String = listOf(brightness, contrast, saturation, hueDegrees).joinToString("|")

    companion object {
        val DEFAULT = VideoFilterSettings()

        /**
         * 解码。**任何坏数据都回落 [DEFAULT]**：手改过的 prefs、版本回退、被截断的串，
         * 都不该让播放页开起来是一片色斑。
         */
        fun decode(raw: String?): VideoFilterSettings {
            if (raw.isNullOrBlank()) return DEFAULT
            val parts = raw.split('|')
            if (parts.size < 4) return DEFAULT
            val values = parts.take(4).map { it.toFloatOrNull() ?: return DEFAULT }
            return VideoFilterSettings(
                brightness = values[0],
                contrast = values[1],
                saturation = values[2],
                hueDegrees = values[3],
            ).clamped()
        }

        const val IDENTITY_BRIGHTNESS = 1f
        const val IDENTITY_HUE = 0f

        /** 亮度区间：低于 0.5 基本全黑、高于 1.5 一片白，再宽没有实用意义。 */
        val BRIGHTNESS_RANGE = 0.5f..1.5f

        /** 对比区间：`Contrast` 收的是增量，可用范围是 [-1, 1] ⇒ 倍率 [0, 2]，这里取保守的一半。 */
        val CONTRAST_RANGE = 0.5f..1.5f

        /** 饱和区间：`adjustSaturation` 收 [-1, 1] ⇒ 倍率 [0, 2]（0 = 全灰，2 = 双倍饱和）。 */
        val SATURATION_RANGE = 0f..2f

        /** 色相区间：±180° 已能覆盖全部色相（再多就是绕圈）。 */
        val HUE_RANGE = -180f..180f
    }
}

/**
 * 把参数拼成 media3 的效果链。
 *
 * 纯构造（不碰 GL、不碰播放器）：GL 上下文是**播放器**的事，这里只产出对象，便于离线判门。
 * 真正挂上去是 `ExoPlayer.setVideoEffects(List<Effect>)`。
 */
/**
 * 效果链**能不能挂** —— **一处判定**，宿主（发命令）与服务（挂链）共用。
 *
 * 三个输入各挡一类事故：
 * - `settings.isIdentity`：**白挂**。`setVideoEffects` 即使收到空表也会走到视频渲染器
 *   （`ExoPlayerImpl` 的字节码里没有空表短路，直接 `sendRendererMessage`；
 *   `MediaCodecVideoRenderer.setVideoEffects` 也没有 `isEmpty` 早退），所以「没效果」不等于「不碰」。
 * - `dynamicRange`（开播前由 `VideoMetadataReader` 读到）：**非 SDR 绝不能挂** —— 把 DV/HDR 接进
 *   GL 合成会丢掉杜比视界元数据，真机实测表现为**画面颜色不对、甚至播不了**。
 * - `videoFormat`（服务侧看**当前**视频轨）：`ColorInfo.isTransferHdr` 为真就不挂，这是最后一道保险。
 *
 * ⚠ `dynamicRange == null`（元数据没读到）时这一层**放行**，靠 `videoFormat` 那层兜底 ——
 * 两者都取不到才允许挂，避免普通文件上滤镜静默失效。
 */
internal fun filterEffectsAllowed(
    settings: VideoFilterSettings,
    dynamicRange: VideoDynamicRange?,
    videoFormat: Format?,
): Boolean {
    if (settings.isIdentity) return false
    if (!dynamicRange.allowsFilterEffects()) return false
    val colorInfo = videoFormat?.colorInfo
    if (colorInfo != null && ColorInfo.isTransferHdr(colorInfo)) return false
    return true
}

/**
 * 这一档动态范围**允许挂效果链**吗 —— UI 置灰与命令行判定**共用同一口径**。
 *
 * `null` 与 `UNKNOWN` 都表示「没读出来」（检测器只在 MIME 不是 video 时才给 UNKNOWN），
 * 与「确定是 HDR」不是一回事：把它们一并拦掉会让普通文件的滤镜被静默停用、还会显示错的提示文案。
 * 这两种情况由服务侧按当前视频轨的色彩信息兜底。
 */
internal fun VideoDynamicRange?.allowsFilterEffects(): Boolean =
    this == null || this == VideoDynamicRange.SDR || this == VideoDynamicRange.UNKNOWN

internal object VideoFilterEffects {

    /**
     * 恒等 → **空表**（不是"挂一条 no-op"）。
     *
     * 逐项只加非恒等的效果：链越短，帧处理越省。
     */
    fun build(settings: VideoFilterSettings): List<Effect> {
        val safe = settings.clamped()
        if (safe.isIdentity) return emptyList()
        return buildList {
            if (safe.brightness != VideoFilterSettings.IDENTITY_BRIGHTNESS) {
                // ⚠ 增量：0 才是不变（直传倍率会在 >1 时抛 IllegalArgumentException）
                add(Brightness(safe.brightness - VideoFilterSettings.IDENTITY_BRIGHTNESS))
            }
            if (safe.contrast != VideoFilterSettings.IDENTITY_BRIGHTNESS) {
                // ⚠ 增量：0 才是不变
                add(Contrast(safe.contrast - VideoFilterSettings.IDENTITY_BRIGHTNESS))
            }
            val saturationDelta = safe.saturation - VideoFilterSettings.IDENTITY_BRIGHTNESS
            if (saturationDelta != 0f || safe.hueDegrees != VideoFilterSettings.IDENTITY_HUE) {
                add(
                    HslAdjustment.Builder()
                        .adjustHue(safe.hueDegrees)
                        .adjustSaturation(saturationDelta)
                        .build(),
                )
            }
        }
    }
}
