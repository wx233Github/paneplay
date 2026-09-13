package com.example.videocompare.feature.compare

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 手势设置透传门（源码级）：**传递路径上任何一层都不得给 `gestures` 默认值**。
 *
 * 真机报障两条症状同一根因：`VideoWorkspace` 收了 `gestures` 却没传给
 * `SharedComparisonSurface` → 下游全落到默认 `GestureSettings()`
 * （volume/seek/pinch/双击 = true、brightness = false）。后果：
 *  · 设置页把其他手势全关了依旧能用（下游根本没读设置）
 *  · 亮度手势无论开关都不生效（下游恒为 false）
 *
 * 去掉默认值后，「中间层漏传」变成编译错误——比任何源码扫描都可靠，
 * 本门是第二道保险（防止有人图省事把默认值加回来）。
 */
class GesturePlumbingTest {
    @Test
    fun gesturesParametersHaveNoDefault() {
        listOf(
            "src/main/java/com/example/videocompare/feature/compare/CompareScreen.kt",
            "src/main/java/com/example/videocompare/feature/compare/ComparisonDisplaySurface.kt",
            "src/main/java/com/example/videocompare/feature/compare/InspectionPage.kt",
        ).forEach { path ->
            val src = File(path).readText()
            assertTrue(
                "$path 的 gestures 参数不得带默认值——中间层漏传必须编译失败，不能被默认值掩盖",
                !src.contains("gestures: com.example.videocompare.playback.GestureSettings = "),
            )
        }
    }
}
