package com.guanlan.compare.feature.compare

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
            "src/main/java/com/guanlan/compare/feature/compare/CompareScreen.kt",
            "src/main/java/com/guanlan/compare/feature/compare/ComparisonDisplaySurface.kt",
            "src/main/java/com/guanlan/compare/feature/compare/InspectionPage.kt",
            "src/main/java/com/guanlan/compare/ui/theme/SettingsDialog.kt",
            "src/main/java/com/guanlan/compare/feature/home/HomeScreen.kt",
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

    /**
     * `PerVideoControls` 的每个字段都必须在 MainActivity 的构造处**显式传值**。
     *
     * 字段已全部去掉默认值（漏传 = 编译错误），本门仍保留：它把「构造处写全了没有」变成一条
     * 机器判的读数，而不必等到编译器在某个调用点报错。真出过事：**亮度**整整一个版本没接线，
     * 手势成了空转，编译器不出声、既有测试也不覆盖（见 [BrightnessWiringTest]）。
     *
     * 门查的是「构造处有没有把每个字段都写上」——新增字段忘了接线 → 门红。
     * 它**管不了**「有人把默认值加回来」：那一手让编译期兜底重新失效，由
     * [perVideoControlsFieldsHaveNoDefault] 单独把守。
     */
    /**
     * 缩放态手势分派（源码级，2026-10-02 拍板「触发双指缩放后禁用其他手势、双击为清除缩放」）。
     *
     * 为什么拖动类只能做源码级：缩放层在 `scale > 1` 时消费所有单指位移 ⇒ 拖动检测器**本来**就收不到事件，
     * 「有判据」与「没判据」两态下回调都不触发（实测：摘掉判据后端到端门仍绿 = 弱装置，已删该门）。
     * 双击那条有真端到端门 `GestureBrightnessE2ETest.doubleTapClearsZoomInsteadOfPlayPause`。
     * 判据统一走纯函数 `VideoZoomPolicy.isZoomed(scale, offset)`（单测在 `VideoZoomPolicyTest`）。
     */
    @Test
    fun zoomedStateDisablesOtherGestures() {
        val raw = File("src/main/java/com/guanlan/compare/feature/compare/CompareScreen.kt").readText()
        val src = raw.replace(Regex("\\s+"), " ")
        // 拖动块已抽成共用函数 `paneDragGestures`（逐路与「裁剪/整帧」两条路径共用），
        // 故「进 key」与「整块不挂」两条判据改在**该函数体内**查；同时要求 zoomed 的值来自策略函数，
        // 不许写死常量——三条合起来与原先「key 里直接出现 isZoomed(...)」同等强度。
        val dragBlock = run {
            val start = raw.indexOf("internal fun paneDragGestures(")
            assertTrue("找不到共用的拖动块函数 paneDragGestures（它必须存在，两条路径共用）", start >= 0)
            // 取到该函数结尾（顶层收尾的 "\n}\n"）；注意不能用 balanced()，它只截参数表
            raw.substring(start).substringBefore("\n}\n").replace(Regex("\\s+"), " ")
        }
        assertTrue(
            "缩放态必须进拖动块 pointerInput 的 key（lambda 只在挂载时跑一次，不进 key 就装/卸不掉检测器）",
            dragBlock.contains(".pointerInput(video.id, gestures, zoomed)"),
        )
        assertTrue(
            "拖动块的 zoomed 必须来自 VideoZoomPolicy.isZoomed（写死常量等于永不生效）",
            src.contains("zoomed = VideoZoomPolicy.isZoomed(zoomScale, zoomOffset)"),
        )
        assertTrue(
            "缩放态必须整块不挂拖动检测器（音量/亮度/进退）",
            dragBlock.contains("if (zoomed) { return@pointerInput"),
        )
        assertTrue(
            "缩放态长按（变速快进）必须不动作",
            src.contains("VideoZoomPolicy.isZoomed(zoomScale, zoomOffset)) { return@detectTapGestures"),
        )
        assertTrue(
            "缩放态双击必须清除缩放（回 1.0x 并居中）",
            src.contains("VideoZoomPolicy.isZoomed(zoomScale, zoomOffset)) { zoomScale = 1f"),
        )
    }

    @Test
    fun perVideoControlsWiresEveryDeclaredField() {
        val screen = File("src/main/java/com/guanlan/compare/feature/compare/CompareScreen.kt").readText()
        val main = File("src/main/java/com/guanlan/compare/MainActivity.kt").readText()
        val declared = Regex("""^\s*val (\w+):""", RegexOption.MULTILINE)
            .findAll(balanced("data class PerVideoControls(", screen))
            .map { it.groupValues[1] }
            .toList()
        assertTrue("PerVideoControls 字段解析失败，只拿到 ${declared.size} 个", declared.size >= 35)
        val passed = Regex("""^\s*(\w+) =""", RegexOption.MULTILINE)
            .findAll(balanced("controls = PerVideoControls(", main))
            .map { it.groupValues[1] }
            .toSet()
        val missing = declared.filterNot { it in passed }
        assertTrue(
            "MainActivity 构造 PerVideoControls 时漏传 $missing —— 这些字段在构造处没接线" +
                "（亮度漏传过一整个版本，就是这么漏的）",
            missing.isEmpty(),
        )
    }

    /**
     * `PerVideoControls` 的字段**不得带默认值**——这是「漏传 = 编译错误」的前提。
     *
     * 一旦有人为图省事给某个字段加回默认值，编译器兜底就对该字段重新失效，
     * 而 [perVideoControlsWiresEveryDeclaredField] 只查 MainActivity 的构造处、查不出这一手。
     * 测试要少写 40 个参数 → 用 [testControls]（默认值只允许出现在那个测试助手里）。
     */
    @Test
    fun perVideoControlsFieldsHaveNoDefault() {
        val screen = File("src/main/java/com/guanlan/compare/feature/compare/CompareScreen.kt").readText()
        val withDefault = balanced("data class PerVideoControls(", screen)
            .lineSequence()
            .mapNotNull { line ->
                Regex("""^\s*val (\w+):(.*)$""").find(line)
                    // 函数类型里的 `->` 不含 `=`；出现 `=` 即带默认值
                    ?.takeIf { it.groupValues[2].contains("=") }
                    ?.groupValues?.get(1)
            }
            .toList()
        assertTrue(
            "PerVideoControls 的字段不得带默认值（漏传必须编译失败，不能静默拿默认值）：$withDefault",
            withDefault.isEmpty(),
        )
    }

    /** 取出以 [head] 开头的那段括号配平文本。 */
    private fun balanced(head: String, src: String): String {
        val start = src.indexOf(head)
        assertTrue("找不到 $head", start >= 0)
        var depth = 0
        for (i in start until src.length) {
            when (src[i]) {
                '(' -> depth++
                ')' -> {
                    depth--
                    if (depth == 0) return src.substring(start, i + 1)
                }
            }
        }
        error("括号未配平: $head")
    }
}
