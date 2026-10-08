package com.guanlan.compare.feature.player

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings

/**
 * 后台播放通知权限（`POST_NOTIFICATIONS`，Android 13+）的授权态与入口。
 *
 * ## 为什么需要它
 *
 * 后台播放挂的那条媒体通知，用户靠它才能从通知栏回到播放页、暂停或退出。Android 13+ 没有这条
 * 权限时**通知不显示**（服务照跑、声音照出），真机观感就是「后台明明在放，通知栏里找不到它」。
 *
 * ## 为什么不在起播那一刻申请
 *
 * 试过，被否掉：用户正在看视频，弹窗既打断、又与他此刻要做的事无关。现在改成**设置页给一行
 * 主动入口**（`SettingsGroup.PLAYBACK`），与「所有文件访问」同款——只给状态与出口，想开才去开。
 *
 * ## 两个参考实现都没解决这条（刻意查过）
 *
 * mpvEx 声明了该权限却**全仓没有申请代码**（只在清单与隐私政策里出现）；only_player **连声明
 * 都没有**（12 份模块清单 0 命中）。所以这里没有现成做法可抄，是第三条路。
 */
object NotificationPermission {

    /**
     * 纯函数判据（两种系统版本 × 授权与否，可逐条判，不必真机）。
     *
     * API 32 及以下它还不是运行时权限（装了就等于有），故写成「恒已授予」——否则旧系统上会
     * 恒显示「未开启」并挂一个点了也没用的「去开启」。
     */
    fun isGranted(sdkInt: Int, runtimeGranted: Boolean): Boolean =
        sdkInt < Build.VERSION_CODES.TIRAMISU || runtimeGranted

    /** 本机实际授权态。 */
    fun isGranted(context: Context): Boolean = isGranted(
        sdkInt = Build.VERSION.SDK_INT,
        runtimeGranted = androidx.core.content.ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.POST_NOTIFICATIONS,
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED,
    )

    /**
     * 系统设置里的本应用通知页。
     *
     * 先试**带包名**的通知页（直接落在本应用的通知开关上），取不到退回应用详情页 ——
     * 部分 ROM 只实现了后者。返回 null = 两条件都不成立（极罕见），调用方按「打不开」如实处理。
     */
    fun settingsIntent(context: Context): Intent? {
        val notify = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        if (context.packageManager.resolveActivity(notify, 0) != null) return notify
        val details = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
            .setData(Uri.fromParts("package", context.packageName, null))
        return details.takeIf { context.packageManager.resolveActivity(it, 0) != null }
    }
}
