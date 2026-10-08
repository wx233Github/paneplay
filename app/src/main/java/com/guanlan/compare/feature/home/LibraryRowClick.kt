package com.guanlan.compare.feature.home

import com.guanlan.compare.media.library.LibraryVideo

/**
 * 点一下视频行该干什么 —— **列表/网格与树形必须共用这一份**。
 *
 * 选择态里点 = **切换选中**（此时点开播放会让用户永远选不完）；非选择态点 = 播放（长按进选择态）。
 *
 * ## 为什么单独抽出来（真机回归 32）
 * 树形那条路曾经自己写了一份 `onClick = { onOpenVideo(video) }`，**漏了 `selecting` 判断** ——
 * 真机表现是「已经长按选中一个，再点第二个视频就直接播了」。同一判定写两份迟早漂移，
 * 所以收敛到这里，并由 `HomeShellWiringTest` 的门钉住两个调用点都走它。
 */
internal fun libraryRowClick(
    selecting: Boolean,
    video: LibraryVideo,
    onOpenVideo: (LibraryVideo) -> Unit,
    onToggleSelect: (LibraryVideo) -> Unit,
) {
    if (selecting) onToggleSelect(video) else onOpenVideo(video)
}
