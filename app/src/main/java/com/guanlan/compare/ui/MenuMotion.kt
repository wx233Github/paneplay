package com.guanlan.compare.ui


/**
 * 菜单展开动效的**效果**（时长另由 [MenuMotion] 决定）。
 *
 * 用户 2026-10-21 拍板：把原型里 ⑤~⑧ 四种效果 × 640/920 两档做成 App 内可选项。
 * 所有效果都只改**绘制层**（高度 / 位移 / 内容透明度），不改布局尺寸 —— 位置依赖尺寸是
 * 前几轮「跳动、偏移」的根，见 `docs/rules-ui.md`「下拉菜单统一观感」。
 */
enum class MenuEffect(val label: String) {
    /** ⑤ 两段式：先 45% 时间走完 75%，剩余时间慢慢补齐。 */
    TWO_STAGE("两段式"),

    /** ⑥ 落位：边长大边从上方 6dp 落到最终位置。 */
    DROP("落位"),

    /** ⑦ 滑入：从锚点方向横向滑入 8dp。 */
    SLIDE("滑入"),

    /** ⑧ 逐项浮现：高度先长，内容延后淡入（近似“一项项出现”）。 */
    FADE("逐项浮现"),

    /**
     * 参考 App 的原样：**单段强减速**长高 + **慢淡入**（240ms 一起浮出来，边亮边长）。
     *
     * 用户 2026-10-22 从录屏里量出来的规格（顶边固定、前 3 帧走完约 80%），
     * 用来替掉原来那 4 个「很慢」的 920ms 档 —— 920ms 实测太拖，没有使用价值。
     */
    STANDARD("标准"),

    /** 瞬开（无障碍/排障用）。 */
    INSTANT("无动画"),
}

/**
 * 「设置 → 外观 → 菜单动效」的可选档位：4 种效果 × 640ms + **标准 420ms** + 关闭。
 *
 * 420ms 那档是参考 App 的原样（用户 2026-10-22 从录屏量出来后拍板加进来），
 * 同时**替掉原来的 4 个 920ms 档**（实测太拖、没人会用）。
 * 退场：标准档 0.7×（参考 App 实测），其余 0.6×（用户 2026-10-21 拍板 3A）。
 */
enum class MenuMotion(
    val label: String,
    val enterMs: Int,
    val effect: MenuEffect,
) {
    TWO_STAGE_640("两段式 · 640ms", 640, MenuEffect.TWO_STAGE),
    DROP_640("落位 · 640ms", 640, MenuEffect.DROP),
    SLIDE_640("滑入 · 640ms", 640, MenuEffect.SLIDE),
    FADE_640("逐项浮现 · 640ms", 640, MenuEffect.FADE),
    STANDARD_420("标准 · 420ms", 420, MenuEffect.STANDARD),
    OFF("关闭（瞬开）", 0, MenuEffect.INSTANT),
    ;

    /** 收回时长：标准档按 0.7×（参考 App 实测），其余 0.6×（用户 2026-10-21 拍板 3A）。 */
    val exitMs: Int
        get() = if (enterMs <= 0) 0
        else if (effect == MenuEffect.STANDARD) (enterMs * 7) / 10
        else (enterMs * 6) / 10

    companion object {
        const val PREF_KEY = "menu_motion"

        /** 默认档：**标准 · 420ms**（参考 App 的原样，实测最自然）。 */
        val DEFAULT = STANDARD_420

        /** 按 `name` 存（老存档/未知值一律落回默认，不崩）。 */
        fun fromStored(raw: String?): MenuMotion =
            entries.firstOrNull { it.name == raw } ?: DEFAULT
    }
}

/**
 * 当前生效的档位。宿主（MainActivity）读写它，菜单在**组合时**读取。
 *
 * 为什么不用 `CompositionLocalProvider`：那要在主题内容外再包一层 lambda，
 * 而 `SettingsOverlayPlacementTest` 用「前缀未闭合块数」判定「设置覆盖层没被条件包住」，
 * 多一层就会误报（那枚门守的是真机报过的「项目库页打不开设置」）。菜单是**每次展开时重新组合**的，
 * 所以在组合期读这个全局值足够 —— 改设置时不会有菜单正开着。
 */
object MenuMotionState {
    var current: MenuMotion = MenuMotion.DEFAULT
}

/**
 * ⚠ 不要用 CompositionLocal 传档位：它的默认值只求值一次并缓存，用户改设置后菜单读到的还是旧值
 * （真机 2026-10-22 报「菜单动效切换设置没用」）。统一读 [MenuMotionState]。
 */
