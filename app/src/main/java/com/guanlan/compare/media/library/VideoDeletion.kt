package com.guanlan.compare.media.library

import android.net.Uri

/**
 * 「已删除 N 个视频 · 撤销」这条提示的载荷。
 *
 * [token] 是**批次号**：撤销窗口开着时界面要显示这条提示，窗口一过（或用户撤销）宿主把
 * 通知置空 —— 界面按 token 变化重启效果器，随之把提示收起（`showSnackbar` 的协程被取消，
 * 提示自己会消失，不需要额外的关闭调用）。
 */
data class VideoDeleteNotice(
    val count: Int,
    val token: Long,
)

/**
 * 从列表里摘掉这些 uri（**乐观移除的第一步**，删除确认后立刻执行）。
 *
 * 只动内存里的这一份列表：缓存（`libraryVideoCache`）不跟着写 —— 真删失败或进程在撤销窗口内
 * 被杀时，冷启动重查还能把它们找回来。
 */
internal fun withoutUris(rows: List<LibraryVideo>, uris: Set<Uri>): List<LibraryVideo> =
    rows.filterNot { it.uri in uris }

/**
 * 按**原下标**把行插回原位（撤销、以及删除失败的兜底回滚共用）。
 *
 * 为什么不直接重查一遍：重查要走 MediaStore + 文件系统扫描，撤销这种动作必须是即时的；
 * 而且重查会把顺序交给查询结果，用户眼前那一屏会整体挪位。
 * 插回时按原下标升序处理，其余行的相对顺序保持不变；已经在列表里的行不重复插入。
 */
internal fun restoreVideoRows(
    rows: List<LibraryVideo>,
    entries: List<Pair<Int, LibraryVideo>>,
): List<LibraryVideo> {
    if (entries.isEmpty()) return rows
    val restored = rows.toMutableList()
    entries.sortedBy { it.first }.forEach { (index, video) ->
        if (restored.none { it.uri == video.uri }) {
            restored.add(index.coerceIn(0, restored.size), video)
        }
    }
    return restored
}
