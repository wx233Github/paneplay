package com.guanlan.compare.media.library

import android.content.ContentResolver
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore

/**
 * 媒体库内容变更的监听与去抖（从 `MainActivity` 抽出的「媒体库刷新编排」第一块）。
 *
 * 监听外部卷 `MediaStore` 的新增/删除/改名，收到变更后并入一批，静默 [windowMs] 毫秒再由
 * [onBatch] 统一上报一次，避免批量写入时反复刷新。回调拿到的是「这一批里变更的视频 `_ID` 集合」
 * 和一个「说不清是哪条、只能整表重查」的标记（`full = true`）。
 *
 * 抽出来的动机（评审候选 2）：这段逻辑与 Activity 的状态无关，只是「监视 → 去抖 → 回调」，
 * 留在 `MainActivity` 里既占篇幅、又让媒体库刷新编排和 Activity 生命周期缠在一起。
 *
 * 线程：`ContentObserver` 与去抖都挂在主线程 `Handler` 上，[ids]/[full] 只在主线程读写，无需加锁。
 */
internal class MediaStoreChangeWatcher(
    private val contentResolver: ContentResolver,
    private val windowMs: Long = 250L,
    private val handler: Handler = Handler(Looper.getMainLooper()),
    private val onBatch: (ids: Set<Long>, full: Boolean) -> Unit,
) : ContentObserver(handler) {

    private val ids = HashSet<Long>()
    private var full = false

    private val fire = Runnable {
        val pending = ids.toSet()
        ids.clear()
        val wasFull = full
        full = false
        onBatch(pending, wasFull)
    }

    override fun onChange(selfChange: Boolean, uri: Uri?) {
        val id = uri?.lastPathSegment?.toLongOrNull()
        if (uri == null || id == null) full = true else ids.add(id)
        handler.removeCallbacks(fire)
        handler.postDelayed(fire, windowMs)
    }

    /** 开始监听外部卷（注册到 `MediaStore.Files`，覆盖非媒体类型目录的变更）。 */
    fun start() {
        contentResolver.registerContentObserver(
            MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL),
            true,
            this,
        )
    }

    /** 停止监听并清掉待触发的去抖回调（`onDestroy` 调用，避免泄漏 Activity）。 */
    fun stop() {
        runCatching { contentResolver.unregisterContentObserver(this) }
        // 本类持有私有的 handler，清掉它的全部待办即取消未执行的去抖批次；不影响其它组件的消息。
        handler.removeCallbacksAndMessages(null)
    }
}
