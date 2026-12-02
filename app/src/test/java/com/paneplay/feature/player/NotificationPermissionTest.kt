package com.paneplay.feature.player

import android.os.Build
import com.paneplay.functionBody
import com.paneplay.stripComments
import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import com.paneplay.hasSnippet

/**
 * 后台播放通知权限：纯函数判据 + 设置页接线门。
 *
 * ## 为什么值得一条门
 *
 * 两处都会静默坏：
 * - 判据若写成裸 `checkSelfPermission`，API 32 及以下会恒判「未开启」—— 旧系统上永远挂着一个
 *   点了也没用的「去开启」；
 * - 设置页那一行若把按钮写成「未开启才画」，就违反了项目的「行内控件不得随值出现/消失」
 *   （盘面会随值跳一下），而这种写法编译完全通过。
 */
class NotificationPermissionTest {

    @Test
    fun belowApi33ItCountsAsGrantedWithoutAnyRuntimePermission() {
        assertTrue(
            "API 32 及以下 `POST_NOTIFICATIONS` 还不是运行时权限（装了就有），必须算已授予 —— " +
                "否则旧系统上恒显示「未开启」并挂一个点不动的按钮",
            NotificationPermission.isGranted(Build.VERSION_CODES.S_V2, runtimeGranted = false),
        )
    }

    @Test
    fun fromApi33ItFollowsTheRuntimeGrant() {
        assertFalse(
            "API 33 起没给就是没给（真机观感：后台在放，通知栏里找不到它）",
            NotificationPermission.isGranted(Build.VERSION_CODES.TIRAMISU, runtimeGranted = false),
        )
        assertTrue(
            "API 33 起给了才算已开启",
            NotificationPermission.isGranted(Build.VERSION_CODES.TIRAMISU, runtimeGranted = true),
        )
    }

    /**
     * 设置页接线门（源码级）：这一行必须在播放组里，且按钮只能置灰、不能整颗消失。
     */
    @Test
    fun theSettingsRowKeepsItsButtonAndOnlyDisablesIt() {
        val source = File("src/main/java/com/paneplay/ui/theme/SettingsDialog.kt").readText()
        val body = functionBody(source, "PlaybackSection")

        assertTrue(
            "播放设置组里必须有「后台播放通知」这一行（否则用户没有任何地方知道要开它）",
            body.hasSnippet("\"后台播放通知\""),
        )
        assertTrue(
            "未开启时按钮要用 `enabled = !notificationsGranted` 置灰",
            body.hasSnippet("enabled = !notificationsGranted"),
        )
        assertFalse(
            "不得写成未开启才画按钮（行内控件随值显隐是项目明令禁止的，盘面会随值跳）。" +
                "本条要剥注释：解释这条禁令的注释本身会带上该写法。",
            stripComments(body).hasSnippet("if (!notificationsGranted)"),
        )
    }

    /**
     * 接线门：宿主必须把授权态与出口真的接上（只画不接 = 点了没反应）。
     */
    @Test
    fun theHostWiresTheGrantStateAndTheSettingsExit() {
        val main = File("src/main/java/com/paneplay/MainActivity.kt").readText()
        val onResume = functionBody(main, "onResume")

        assertTrue(
            "回到前台必须重读通知权限（它只能从系统设置改，没有 onActivityResult）",
            onResume.hasSnippet("syncNotificationPermission()"),
        )
        assertTrue(
            "设置页要拿到实时授权态与出口",
            main.hasSnippet("notificationsGranted = notificationsGranted") &&
                main.hasSnippet("onOpenNotificationSettings = ::openNotificationSettings"),
        )
        assertTrue(
            "出口必须真的去开系统设置页（拿不到就记日志，不能静默什么都不做）",
            main.hasSnippet("NotificationPermission.settingsIntent(this)"),
        )
    }
}
