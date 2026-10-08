package com.guanlan.compare.media.library

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings

/**
 * 「所有文件访问」（`MANAGE_EXTERNAL_STORAGE`）的授权态与入口。
 *
 * ## 为什么需要它
 *
 * MediaStore 看不到隐藏目录里的视频（AOSP 扫描期就把它们写成 `media_type=0`，只在 `files` 表里，
 * 且真机实测第三方查询取不到），`.nomedia` 目录更是整棵不扫。两个参考播放器
 *（mpvEx / only_player）能做「全盘扫描」都不是靠 MediaStore，而是申请这条权限后**直接遍历文件系统**。
 *
 * ## 为什么不是一个 `requestPermissions` 调用
 *
 * 这条权限**不走运行时权限弹窗**：必须把用户送到系统设置页
 *（`ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION`），回来再查 `Environment.isExternalStorageManager()`。
 * 故本文件给的是「查状态」与「拿设置页 Intent」两件事，不含启动器。
 *
 * ⚠ 这条权限是 Google Play 严格限制的一类（一般只批给文件管理器/杀毒等）。本项目是自用工具、
 * 不上架，故按用户明确要求引入；代价写在这里，避免以后被当成「顺手加的权限」。
 */
object AllFilesAccess {

    /**
     * 是否已拿到「所有文件访问」。
     *
     * - API 30+：直接读系统状态 `Environment.isExternalStorageManager()`；
     * - API 29：那会儿还没有这条权限，`READ_EXTERNAL_STORAGE` 就等于全盘读（legacy 外部存储）。
     */
    fun isGranted(context: Context, isReadMediaGranted: Boolean = false): Boolean =
        hasAllFilesAccess(
            sdkInt = Build.VERSION.SDK_INT,
            isExternalStorageManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Environment.isExternalStorageManager()
            } else {
                false
            },
            // API 29 上「有读外部存储」即等价于全盘可读；30+ 上这条不再代表全盘
            isLegacyReadGranted = isReadMediaGranted || VideoLibraryQuery.hasReadPermission(context),
        )

    /**
     * 纯函数判据（三态可逐条判，不必真机）。
     *
     * @param isExternalStorageManager API 30+ 的系统状态位
     * @param isLegacyReadGranted API 29 上代表「可读全盘」的运行时权限
     */
    fun hasAllFilesAccess(
        sdkInt: Int,
        isExternalStorageManager: Boolean,
        isLegacyReadGranted: Boolean,
    ): Boolean = if (sdkInt >= Build.VERSION_CODES.R) {
        isExternalStorageManager
    } else {
        isLegacyReadGranted
    }

    /**
     * 系统设置里的「所有文件访问」页。
     *
     * 先试**带包名**的那条（直接落在本应用的开关上），失败退回列表页 —— 部分 ROM 只实现了后者。
     * 返回 null 表示两条件都不成立（极罕见），调用方按「打不开」处理并如实提示。
     */
    fun settingsIntent(context: Context): Intent? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        val perApp = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION)
            .setData(Uri.fromParts("package", context.packageName, null))
        val resolved = context.packageManager.resolveActivity(perApp, 0)
        if (resolved != null) return perApp
        val list = Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
        return list.takeIf { context.packageManager.resolveActivity(it, 0) != null }
    }
}
