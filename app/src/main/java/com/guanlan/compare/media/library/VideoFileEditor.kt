package com.guanlan.compare.media.library

import android.content.ContentResolver
import android.content.ContentValues
import android.net.Uri
import android.provider.MediaStore

/**
 * 对**真实媒体文件**的写操作：改名、删除的那一底层动作。
 *
 * 只包 ContentResolver 这一层。权限确认（API 30+ 的 `createDeleteRequest` / `createWriteRequest`）
 * 与提示文案归宿主：那两个要传 Activity 去起系统弹窗，放进来这个对象就没法在单测里跑。
 */
object VideoFileEditor {

    /**
     * 把显示名改成 [newDisplayName]（扩展名由调用方拼好，这里不碰）。
     *
     * 改 `DISPLAY_NAME` 只改名字，**不动 URI** —— 所以会话、最近播放、缩略图缓存里存的 URI 都仍然有效，
     * 唯一需要跟着迁的是按**绝对路径**存身份的收藏（见 `FavoriteStore.retarget`）。
     *
     * @return 是否真的改到了行（false = 这条记录已经不在了）。
     */
    fun rename(resolver: ContentResolver, uri: Uri, newDisplayName: String): Boolean {
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, newDisplayName)
        }
        return resolver.update(uri, values, null, null) > 0
    }

    /**
     * 直接删除。返回删掉的行数。
     *
     * API 29 走这条路；30+ 的正常路径是系统确认弹窗（宿主 `MediaStore.createDeleteRequest`），
     * 只有在用户已经在系统弹窗里点了允许之后才可能落到这里。
     */
    fun delete(resolver: ContentResolver, uris: List<Uri>): Int =
        uris.sumOf { uri -> resolver.delete(uri, null, null) }
}
