package com.guanlan.compare.feature.player

/**
 * 画中画（PiP）的纯逻辑（门 `PlayerPipPolicyTest` 直接判）。
 *
 * 抽出来的是那条「设错就**抛异常**」的判据：`PictureInPictureParams.setAspectRatio` 的允许范围是
 * `[0.4184, 2.39]`（平台常量 `Activity.PICTURE_IN_PICTURE_MIN/MAX_ASPECT_RATIO`），超出即
 * `IllegalArgumentException`。竖屏短片（9:16 = 0.5625 在范围内？不在 —— 0.5625 是**在**范围内的，
 * 但 4:5 以下、或电影宽银幕 2.4:1 以上就出界）会踩到，症状是「一点 PiP 就崩」而不是降级。
 *
 * 另外两条（PiP 里不显示控件、不接手势）也都是「症状看着像卡」的类型：窗口只有巴掌大，
 * 控件会盖满画面；手势位移会被系统当成窗口拖动/缩放的候选。
 */
object PlayerPipPolicy {

    /** 平台允许的最小宽高比（`Activity.PICTURE_IN_PICTURE_MIN_ASPECT_RATIO`）。 */
    const val MIN_ASPECT_RATIO = 0.4184f

    /** 平台允许的最大宽高比（`Activity.PICTURE_IN_PICTURE_MAX_ASPECT_RATIO`）。 */
    const val MAX_ASPECT_RATIO = 2.39f

    /** 读不到元数据时的兜底比例（主流手机视频）。 */
    const val DEFAULT_ASPECT_RATIO = 16f / 9f

    /**
     * 视频宽高 → PiP 允许的宽高比。
     *
     * 宽或高读不出（≤0，元数据还在路上）→ 用 16:9 兜底；算出后再夹进平台允许区间 ——
     * **夹取不可省**：超宽/超高直接抛 `IllegalArgumentException`，用户看到的是崩溃而不是「比例不准」。
     */
    fun aspectRatio(width: Int, height: Int): Float {
        if (width <= 0 || height <= 0) return DEFAULT_ASPECT_RATIO
        return (width.toFloat() / height.toFloat()).coerceIn(MIN_ASPECT_RATIO, MAX_ASPECT_RATIO)
    }

    /** PiP 里不显示控件：窗口只有巴掌大，控件会盖满画面（系统自带展开/关闭按钮）。 */
    fun showsControls(inPictureInPicture: Boolean): Boolean = !inPictureInPicture

    /**
     * PiP 里不接手势。
     *
     * 窗口级手势（拖动窗口、双指缩放窗口）与内容手势在同一批位移上竞争，
     * 播放页那套竖滑/双击/捏合留在 PiP 里只会让窗口「抖一下然后没反应」。
     */
    fun acceptsGestures(inPictureInPicture: Boolean): Boolean = !inPictureInPicture

    /**
     * 能不能进 PiP。
     *
     * 只有播放页能进：首页/工作区没有「正在看的这一支视频」的语义，
     * 从工作区按 Home 弹一个 PiP 窗口会让用户莫名多出一个画面。
     */
    fun canEnterPip(isPlayerPage: Boolean, supported: Boolean): Boolean = isPlayerPage && supported
}
