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
 *
 * ⚠️ 不要把本门当成「编译器已强制」而删掉：编译器强制的只是
 * **调用点必须传**（缺实参 → 编译错），它**阻止不了把默认值加回来**。
 * 而一旦带默认值，调用点漏传就回到「静默拿默认值」——测试与编译器都不出声
 * （曾以此为由删过一次，属判断错误）。
 */
class GesturePlumbingTest {
    /**
     * 透传链上所有「值参数」都不得带默认值。
     *
     * 名单是按缺陷类选的，不是按名字：这些都是**在 ≥2 层声明、且函数体内按名转发**的值参数
     * （`overlayOpacity` 5 层、`blinkIntervalMs` 4 层、`resizeMode` 5 层……）。
     * 只要中间层漏写一行转发，值就静默停在默认值，编译器不响——`gestures` 就是这么失效六轮的。
     *
     * ⚠️ 门查的是「默认值有没有被加回来」，不是「有没有漏传」：
     *   · 有人加回默认值 → 门红（保住编译期兜底不被削弱）
     *   · 中间层漏传（参数已无默认值）→ 编译器报错，不需要门
     *   · 中间层漏传（参数有默认值）→ 静默失效，正是本门要消除的状态
     */
    @Test
    fun transitValuesHaveNoDefault() {
        listOf(
            "src/main/java/com/example/videocompare/feature/compare/CompareScreen.kt",
            "src/main/java/com/example/videocompare/feature/compare/ComparisonDisplaySurface.kt",
            "src/main/java/com/example/videocompare/feature/compare/InspectionPage.kt",
            "src/main/java/com/example/videocompare/ui/theme/SettingsDialog.kt",
            "src/main/java/com/example/videocompare/feature/home/HomeScreen.kt",
        ).forEach { path ->
            val src = File(path).readText()
            // 用正则而非字面量：声明可能写成「= GestureSettings()」单行，
            // 也可能写成「=」后换行再接 GestureSettings()（本项目两种都有）。
            // 只查单行字面量会有**假阴性**——反向验证时加回多行默认值，门照样绿。
            val declaredWithDefault = Regex(
                """(gestures|gestureSettings|overlayOpacity|blinkIntervalMs|inspectionBlinkIntervalMs|resizeMode)\s*:\s*""" +
                    """[\w.]*(GestureSettings|Long|Int)\s*=\s*[\r\n ]*([\w.]+\(|[\w.]+)""",
            ).findAll(src).map { it.value.lineSequence().first().trim() }.toList()
            assertTrue(
                "$path 的透传参数不得带默认值（漏传必须编译失败，不能静默拿默认值）：$declaredWithDefault",
                declaredWithDefault.isEmpty(),
            )
        }
    }
}
