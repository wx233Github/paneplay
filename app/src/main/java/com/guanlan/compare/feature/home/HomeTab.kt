package com.guanlan.compare.feature.home

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * 常驻首页的底栏 tab。
 *
 * 用户口径：「首页改成直接显示所有视频」（[VIDEOS]），**旧首页（项目库）改名「历史播放」放到底栏**
 * （[RECENT]），另加 [FAVORITES]。设置是底栏的**第 4 项、但不是 tab**（设置是**顶层覆盖层**而不是页面，
 * 见 `docs/rules-ui.md`「组件复用与约束」，做成 tab 就得把覆盖层改成 AppDestination）。
 *
 * [DEFAULT] 刻意是 [VIDEOS]：进 App 第一眼是设备上的全部视频（旧首页的会话列表退到第二项）。
 *
 * ⚠ 常量名是**持久化键**：`activeTab` 走 `rememberSaveable`，枚举按 `name` 存。
 * 改「历史播放」只许改 [label]（显示文案），改常量名会让「进程被杀后恢复」回落默认 tab。
 */
enum class HomeTab(val label: String, val icon: ImageVector) {
    VIDEOS("视频", Icons.Default.VideoLibrary),
    RECENT("历史播放", Icons.Default.History),
    FAVORITES("收藏", Icons.Default.Star),
    ;

    /**
     * **底栏那一项**用的短标签。
     *
     * 为什么与 [label] 分开：320dp × 200% 字阶下，四项底栏里 4 个字的「历史播放」会被**截断**
     * （出图 `home-list-320-font200.png` 实测只显示到「历史播」）。页标题空间够，仍用 [label]。
     * 其余两项本来就两字，保持一致。
     */
    val bottomBarLabel: String
        get() = when (this) {
            VIDEOS -> "视频"
            RECENT -> "历史"
            FAVORITES -> "收藏"
        }
    ;

    companion object {
        val DEFAULT = VIDEOS
    }
}
