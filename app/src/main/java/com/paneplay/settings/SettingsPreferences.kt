package com.paneplay.settings

import android.content.SharedPreferences
import com.paneplay.feature.player.VideoFilterSettings
import com.paneplay.ui.theme.ColorSpecVersion
import com.paneplay.ui.theme.ColorStyle
import com.paneplay.ui.theme.ToneSeed
import com.paneplay.update.UpdateChannel

/**
 * 应用级设置的**偏好存储深模块**（候选 3）：把「用哪个 SharedPreferences 文件、键叫什么、
 * 存成什么形态、缺省取什么」全部收在这一个类里，调用方只看到取值 / 写值的方法。
 *
 * 为什么要有它：此前这些键散落在 `MainActivity` 的多个 companion 里，读取点直接
 * `getPreferences(MODE_PRIVATE).getXxx(键常量, 缺省)`，写入点各写一段 `edit().putXxx(...).apply()`。
 * 键名、缺省、编码形态（枚举按 `name`、色调按 16 进制串、滤镜按 encode）一旦分散，
 * 改一处很容易漏掉另一处（本项目已多次踩过「读用了新缺省、写还在旧键」）。
 *
 * 边界（与需求对齐）：
 * - **仍然用同一份 `SharedPreferences` 文件、同一批键名**，不迁 DataStore、不改键名 —— 老存档零影响；
 * - 只做「持久化」，不改 UI 状态：状态字段仍由宿主在写入后自行更新（调 [setXxx] 之前/之后改状态）。
 *
 * 说明：本模块只收「应用级」设置；视频库那一批在 [com.paneplay.feature.home.LibraryUiPreferences]，
 * 两者互不重叠、各管各的键，不会出现同一个键被两处写。
 */
internal class SettingsPreferences(
    private val prefs: SharedPreferences
) {
    // ---- 播放：回到上次播放状态 / 预测性返回 ----

    fun resumeLastState(): Boolean = prefs.getBoolean(K_RESUME_LAST_STATE, false)

    fun setResumeLastState(value: Boolean) =
        prefs.edit().putBoolean(K_RESUME_LAST_STATE, value).apply()

    /**
     * 是否记住用户手动选择的屏幕方向（用户 2026-11-22 要求做成可关开关）。
     * 关闭时：改方向只临时生效、不落盘，重启按默认（跟随设备）。
     */
    // 默认关（用户 2026-12-01）：方向不落盘，重开按默认；显式开关后仍按上次存的走。
    fun rememberOrientation(): Boolean = prefs.getBoolean(K_REMEMBER_ORIENTATION, false)

    fun setRememberOrientation(value: Boolean) =
        prefs.edit().putBoolean(K_REMEMBER_ORIENTATION, value).apply()

    /**
     * 打开视频/会话时是否自动开始播放（用户 2026-11-25 要求做成可关开关）。
     * 关闭后：视频库单播进入播放页、对比会话进入工作区都默认停在第 0 帧，需手动点播放。
     * 缺省 true ＝ 保持原有「打开即播放」行为。
     */
    fun autoPlayOnOpen(): Boolean = prefs.getBoolean(K_AUTO_PLAY_ON_OPEN, true)

    fun setAutoPlayOnOpen(value: Boolean) =
        prefs.edit().putBoolean(K_AUTO_PLAY_ON_OPEN, value).apply()

    fun predictiveBack(): Boolean = prefs.getBoolean(K_PREDICTIVE_BACK, false)

    fun setPredictiveBack(value: Boolean) =
        prefs.edit().putBoolean(K_PREDICTIVE_BACK, value).apply()

    /** 「所有文件访问」开屏一次性引导是否已经展示过（看过的用户不再弹）。 */
    fun allFilesOnboardShown(): Boolean = prefs.getBoolean(K_ALLFILES_ONBOARD_SHOWN, false)

    fun setAllFilesOnboardShown(value: Boolean) =
        prefs.edit().putBoolean(K_ALLFILES_ONBOARD_SHOWN, value).apply()

    /** 「主色调」总开关：开启=品牌主色（按所选色调生成），关闭=清爽中性白。缺省关。 */
    fun mainToneEnabled(): Boolean = prefs.getBoolean(K_MAIN_TONE, false)

    fun setMainTone(enabled: Boolean) =
        prefs.edit().putBoolean(K_MAIN_TONE, enabled).apply()

    /** 「着色强度」0..1：主色调混入背景/表面的比例系数（默认 1 = 最强）。 */
    fun toneStrength(): Float = prefs.getFloat(K_TONE_STRENGTH, 1f)

    fun setToneStrength(value: Float) =
        prefs.edit().putFloat(K_TONE_STRENGTH, value.coerceIn(0f, 1f)).apply()

    // ---- 外观：色调（种子 / 自定义色 / 自定义调色板，三者共一套语义） ----

    fun toneSeed(): ToneSeed = ToneSeed.fromStoredValue(prefs.getString(K_TONE_SEED, null))

    /** 选固定色调：写入种子并清掉自定义色（两者互斥，不能既选固定色又让自定义色生效）。 */
    fun setToneSeed(seed: ToneSeed) {
        prefs.edit().putString(K_TONE_SEED, seed.name).remove(K_TONE_CUSTOM).apply()
    }

    fun customSeed(): Int? = prefs.getInt(K_TONE_CUSTOM, -1).takeIf { it >= 0 }

    fun setCustomSeed(argb: Int?) {
        prefs.edit().apply {
            if (argb == null) remove(K_TONE_CUSTOM) else putInt(K_TONE_CUSTOM, argb)
        }.apply()
    }

    fun tonePalette(): List<Int> =
        prefs.getString(K_TONE_PALETTE, null)
            ?.split(',')?.mapNotNull { it.toIntOrNull(16) } ?: emptyList()

    fun setTonePalette(colors: List<Int>) {
        prefs.edit()
            .putString(K_TONE_PALETTE, colors.joinToString(",") { Integer.toHexString(it) })
            .apply()
    }

    // ---- 外观：莫奈取色 / 色彩风格 / 色彩空间 ----

    fun dynamicColor(): Boolean = prefs.getBoolean(K_DYNAMIC_COLOR, false)

    fun setDynamicColor(enabled: Boolean) =
        prefs.edit().putBoolean(K_DYNAMIC_COLOR, enabled).apply()

    fun colorStyle(): ColorStyle = ColorStyle.fromStoredValue(prefs.getString(K_COLOR_STYLE, null))

    fun setColorStyle(style: ColorStyle) =
        prefs.edit().putString(K_COLOR_STYLE, style.name).apply()

    fun colorSpecVersion(): ColorSpecVersion =
        ColorSpecVersion.fromStoredValue(prefs.getString(K_COLOR_SPEC_VERSION, null))

    fun setColorSpecVersion(version: ColorSpecVersion) =
        prefs.edit().putString(K_COLOR_SPEC_VERSION, version.name).apply()

    // ---- 播放：滤镜参数 / 长按倍速 ----

    fun videoFilter(): VideoFilterSettings =
        VideoFilterSettings.decode(prefs.getString(K_VIDEO_FILTER, null))

    fun setVideoFilter(settings: VideoFilterSettings) =
        prefs.edit().putString(K_VIDEO_FILTER, settings.encode()).apply()

    fun holdSpeed(): Float = prefs.getFloat(K_HOLD_SPEED, DEFAULT_HOLD_SPEED)

    fun setHoldSpeed(value: Float) =
        prefs.edit().putFloat(K_HOLD_SPEED, value).apply()

    // ---- 「更换视频」面板的功能档位 ----

    fun replaceSourceTier(): ReplaceSourceTier =
        ReplaceSourceTier.fromStoredValue(prefs.getString(K_REPLACE_SOURCE_TIER, null))

    fun setReplaceSourceTier(tier: ReplaceSourceTier) =
        prefs.edit().putString(K_REPLACE_SOURCE_TIER, tier.name).apply()

    fun updateChannel(): UpdateChannel = UpdateChannel.fromStored(prefs.getString(K_UPDATE_CHANNEL, null))

    fun setUpdateChannel(channel: UpdateChannel) =
        prefs.edit().putString(K_UPDATE_CHANNEL, channel.name).apply()

    fun autoCheckUpdates(): Boolean = prefs.getBoolean(K_AUTO_CHECK_UPDATES, true)

    fun setAutoCheckUpdates(enabled: Boolean) =
        prefs.edit().putBoolean(K_AUTO_CHECK_UPDATES, enabled).apply()

    fun lastUpdateCheckMs(): Long = prefs.getLong(K_LAST_UPDATE_CHECK, 0L)

    fun setLastUpdateCheckMs(ms: Long) = prefs.edit().putLong(K_LAST_UPDATE_CHECK, ms).apply()

    private companion object {
        const val K_RESUME_LAST_STATE = "resume_last_state"
        const val K_REMEMBER_ORIENTATION = "remember_orientation"
        const val K_AUTO_PLAY_ON_OPEN = "auto_play_on_open"
        const val K_PREDICTIVE_BACK = "predictive_back"
        const val K_TONE_SEED = "tone_seed"
        const val K_TONE_CUSTOM = "tone_custom"
        const val K_TONE_PALETTE = "tone_palette"
        const val K_TONE_STRENGTH = "tone_strength"
        const val K_DYNAMIC_COLOR = "dynamic_color"
        const val K_MAIN_TONE = "main_tone"
        const val K_COLOR_STYLE = "color_style"
        const val K_COLOR_SPEC_VERSION = "color_spec_version"
        const val K_VIDEO_FILTER = "video_filter"
        const val K_HOLD_SPEED = "hold_speed"
        const val K_REPLACE_SOURCE_TIER = "replace_source_tier"
        const val K_ALLFILES_ONBOARD_SHOWN = "allfiles_onboard_shown"
        const val K_UPDATE_CHANNEL = "update_channel"
        const val K_AUTO_CHECK_UPDATES = "auto_check_updates"
        const val K_LAST_UPDATE_CHECK = "last_update_check_ms"

        /** 与 `MainActivity.DEFAULT_HOLD_SPEED` 同值（2.0×）；两处都是常量，不会漂移。 */
        const val DEFAULT_HOLD_SPEED = 2.0f
    }
}

/**
 * 「打开即自动播放」的全局可观察偏好。
 *
 * 为什么做成全局单例而不是逐层传参：这个开关要同时影响两条起播途径
 * （视频库单播 / 对比会话工作区），而 `SettingsScreen` 到 `PlaybackSection` 中间隔着
 * 三层参数表（`SettingsScreenArgs` → `SettingsScreen` → `SettingsSubPage`）。只为多加一个
 * 布尔开关就加宽这三级签名，收益不抵成本（同 `MenuMotionState` 的取舍）。
 *
 * 宿主 `MainActivity` 启动时调 [bind] 从 `SettingsPreferences` 播种；设置页开关直接写
 * [onOpen]（setter 内落盘）；起播点读 [onOpen]。
 */
internal object AutoPlayPreference {
    private var prefs: SettingsPreferences? = null
    private val state = androidx.compose.runtime.mutableStateOf(true)

    /** 打开视频/会话是否自动开始播放。 */
    var onOpen: Boolean
        get() = state.value
        set(value) {
            state.value = value
            prefs?.setAutoPlayOnOpen(value)
        }

    /** 宿主启动时绑定持久化存储并播种当前值。 */
    fun bind(settingsPreferences: SettingsPreferences) {
        prefs = settingsPreferences
        state.value = settingsPreferences.autoPlayOnOpen()
    }
}
