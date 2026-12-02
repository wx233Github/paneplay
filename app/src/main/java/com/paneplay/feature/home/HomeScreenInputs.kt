package com.paneplay.feature.home

import com.paneplay.media.library.VideoDeleteNotice
import com.paneplay.navigation.PredictivePageBackHostState
import com.paneplay.session.ComparisonSession
import com.paneplay.session.SessionDeleteNotice
import com.paneplay.ui.glass.ToolbarGlassMode
import com.paneplay.ui.glass.TopBarGlassTuning

/**
 * 首页入参的分组。
 *
 * 为什么分组：`HomeScreen` 原先有 35 个平铺参数，调用点（宿主 + 5 个测试装置）每一处都要
 * 一字不差地列全；加一个参数就要改 7 个地方。按「它们本来就属于同一种东西」收成四组，
 * 形状与既有的 [LibraryCallbacks]、[FavoriteCallbacks] 一致。
 *
 * 分组只改**调用侧**的书写方式，函数体内部仍按原参数名读（见 `HomeScreen` 顶部的本地别名），
 * 既有接线门与行为门一个字都不用改。
 */

/** 设置整屏页与它的二级页宿主（设置是底栏第 4 个目的地，不是覆盖层）。 */
data class HomeShellInputs(
    val onOpenSettings: () -> Unit,
    /** 设置页是否开着。默认 `false` 与旧参数默认值一致。 */
    val settingsOpen: Boolean = false,
    val onCloseSettings: () -> Unit = {},
    /** 设置二级页的预测返回宿主状态，由宿主创建；底栏要与它同进度淡出。 */
    val settingsSubPageHost: PredictivePageBackHostState,
    /** 二级页是否开着：进度管画，布尔量管命中测试，两者缺一不可。 */
    val settingsSubPageOpen: Boolean,
)

/** 顶栏玻璃：档位管「开不开」，tuning 管「开的时候长什么样」。 */
data class HomeTopBarGlass(
    val topBarGlassMode: ToolbarGlassMode,
    val topBarTuning: TopBarGlassTuning,
    val onTopBarTuningChange: (TopBarGlassTuning) -> Unit,
)

/** 底部提示与两条撤销载荷（视频删除、会话删除同一套口径）。 */
data class HomeNotices(
    val statusMessage: String?,
    val onDismissStatus: () -> Unit,
    val videoDeleteNotice: VideoDeleteNotice?,
    val onUndoVideoDelete: () -> Unit,
    val sessionDeleteNotice: SessionDeleteNotice?,
    val onUndoSessionDeletes: () -> Unit,
)

/** 会话行上的动作（恢复 / 删除 / 重命名）。 */
data class HomeSessionActions(
    val onRestoreRecentSession: (ComparisonSession) -> Unit,
    val onRequestSessionDelete: (ComparisonSession) -> Unit,
    val onRenameSession: (ComparisonSession, String) -> Unit,
)
