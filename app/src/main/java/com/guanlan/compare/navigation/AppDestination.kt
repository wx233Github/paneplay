package com.guanlan.compare.navigation

/**
 * 页面目的地。**不是「哪个页面可见」的唯一真源**——设置页是顶层覆盖层，不进这里
 * （见 `docs/rules-ui.md`「页面与布局结构」）。
 */
enum class AppDestination {
    /** 常驻底层首页（视频库 / 最近播放两个 tab）。 */
    PROJECTS,
    COMPARE,
    INSPECT,

    /**
     * 单视频全屏播放页（首页点一支视频的落点）。
     *
     * 与 [COMPARE] 同属覆盖页，但**不共用播放器与表面**：它自己建一个 `ExoPlayer`、退出即
     * `release()`，不参与同步核心（没有逻辑时间轴、没有漂移纠偏、没有降级）。
     */
    PLAYER,
    ;

    /**
     * 是否属于**比较工作台**（工作区 + 检查页）。
     *
     * 判据必须同源：检查页用的是工作区那一批播放器与表面（瞬时表面 + 归还链），
     * 所以「该不该组合 `CompareScreen`」「该不该走工作区的预测返回翻页」都只能按这个集合判。
     * 原先写作 `!= PROJECTS` —— 新增播放页后那个写法会把播放页也算进工作台，
     * 于是它同时被 `CompareScreen` 与播放页两套表面去绑同一个窗口。
     */
    val isCompareWorkbench: Boolean get() = this == COMPARE || this == INSPECT

    /** 是否覆盖在常驻首页之上（底栏被盖住即可，不需要额外的隐藏逻辑）。 */
    val isOverlayPage: Boolean get() = this != PROJECTS
}
