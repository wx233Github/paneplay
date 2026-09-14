package com.example.videocompare.feature.home

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 手势开关接线门（源码级）：**设置页的唯一渲染点必须传 `onGestureSettingsChange`**。
 *
 * 2026-09-14 设置页从「两个宿主各自弹 Dialog」改成「MainActivity 顶层整屏覆盖层」，
 * 于是宿主从 `HomeScreen`/`CompareScreen` 两个变成 `SettingsScreen` 一个——本门跟着改，
 * **不是把门删掉**：参数少了哪一环依旧是「开关点了没反应」这一类真机缺陷的成因。
 *
 * 真机报障「设置页面手势各个功能无法打开关闭」：`MainActivity → HomeScreen` 只传了
 * `gestureSettings`（值）、漏了 `onGestureSettingsChange`（回调），HomeScreen 落到
 * 「默认空实现」→ 点开关调用的是 `{}`，状态永不变化、开关弹回。
 *
 * 危害链：`brightnessEnabled` 默认 false → 开关打不开 → 亮度手势必然「没生效」，
 * 而 `volumeEnabled` 默认 true → 不用打开就能用，于是症状呈现为
 * 「同一模式里音量手势能用、亮度手势不能用」——这个不对称把前几轮排查全带偏了。
 *
 * 两道防线：① 宿主必须传回调；② 可组合函数不得给该参数默认空实现（去掉默认值后
 * 漏传会直接编译失败，属编译期兜底）。
 */
class GestureSettingsWiringTest {
    private fun read(path: String) = File(path).readText()

    @Test
    fun everySettingsHostPassesGestureCallback() {
        val main = read("src/main/java/com/example/videocompare/MainActivity.kt")
        listOf("SettingsScreen(").forEach { host ->
            // 必须从 '(' 起算：从名字首字母起算括号深度恒 0，会当成长度 1 的空块
            val start = main.indexOf(host) + host.length - 1
            assertTrue("MainActivity 里找不到 $host 调用", start > 0 && main[start] == '(')
            var depth = 0
            var block = ""
            for (i in start until main.length) {
                depth += if (main[i] == '(') 1 else if (main[i] == ')') -1 else 0
                block += main[i]
                if (depth == 0) break
            }
            assertTrue(
                "$host 调用必须传 onGestureSettingsChange，否则设置页手势开关点不动",
                block.contains("onGestureSettingsChange"),
            )
        }
    }

    @Test
    fun gestureCallbackHasNoDefaultEmptyImpl() {
        listOf(
            // 设置页是唯一还带这个参数的宿主；页面层已不再持有它（见类注释）
            "src/main/java/com/example/videocompare/ui/theme/SettingsDialog.kt",
        ).forEach { path ->
            val src = read(path)
            assertTrue(
                "$path 不得给 onGestureSettingsChange 默认空实现——漏传必须在编译期暴露",
                !src.contains("onGestureSettingsChange: (com.example.videocompare.playback.GestureSettings) -> Unit = {}"),
            )
        }
    }
}
