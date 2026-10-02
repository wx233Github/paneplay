package com.guanlan.compare.ui.theme

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 滚动边缘渐隐的**接线门**（编译器管不到的那部分）。
 *
 * 危害：横滚容器漏了渐隐层照样编译通过、出图门也照样绿——真机上表现为
 * 「第一个/最后一个选项被硬切一半，用户不知道那个方向还有内容」。2026-09-25 盘点时
 * 5 处横滚里有 2 处**完全没有**渐隐、另 2 处只有右侧，且存在两套互相否定的实现
 * （被 `LiquidGlass` 注释否定的旧 `background(Brush)` 叠底色写法仍在用）。
 *
 * ⚠ 这些一律是**结构断言**：证明「接线在」，不证明「像素真的被擦了」。
 * 像素判据在 testDebug 的 `LiquidGlassToolbarTest.scrollFadeErasesToUnderlay`
 * （末端必须露出下层）与 `ScrollFadeRenderTest`（左右两侧取样）。
 */
class ScrollFadeWiringTest {

    // ⚠ 路径以 `app/` 为工作目录（与 ColorWiringTest 一致），🚫 不要写成仓库根相对路径。
    private val sources: Map<String, String> by lazy {
        listOf(
            "ScrollFade.kt",
            "SettingsDialog.kt",
            "AppearanceChoice.kt",
        ).associateWith { read("src/main/java/com/guanlan/compare/ui/theme/$it") } +
            listOf("InspectionPage.kt", "CompareScreen.kt").associateWith {
                read("src/main/java/com/guanlan/compare/feature/compare/$it")
            }
    }

    private fun read(path: String): String {
        val f = File(path)
        assertTrue("源码文件不存在（路径漂了？）：$path", f.exists())
        return f.readText()
    }

    /** 剥掉整行注释，防「注释里提到某标识符」造成假绿（本项目因此被骗过多次）。 */
    private fun code(src: String): String = src.lines().joinToString("\n") { line ->
        val t = line.trimStart()
        if (t.startsWith("//") || t.startsWith("*") || t.startsWith("/*")) "" else line
    }

    /**
     * ① 渐隐必须**两侧都判断**。
     *
     * 只判断 `canScrollForward` 时，滑到中间状态左侧同样有内容被硬切一半
     * （用户口径：「主题模式的右边做了，左边是否也需要呢」）。
     */
    @Test
    fun fadeBoxCoversBothEdges() {
        val src = code(sources.getValue("ScrollFade.kt"))
        assertTrue(
            "ScrollFadeBox 必须同时判断 canScrollForward（右缘）与 canScrollBackward（左缘）——" +
                "只做一侧时另一个方向的内容会被硬切一半",
            Regex("canScrollForward").containsMatchIn(src) &&
                Regex("canScrollBackward").containsMatchIn(src),
        )
        // 两侧都要真的挂上擦除掩码
        val masks = Regex("scrollFadeMask\\s*\\(").findAll(src).count()
        assertTrue("ScrollFadeBox 内应有两处 scrollFadeMask 调用（左右各一），实测 $masks", masks >= 2)
        // 左缘的渐变方向必须与右缘相反，否则擦的是同一侧、等于只有一侧生效
        assertTrue(
            "左缘渐隐的渐变必须是「黑→透明」（与右缘的「透明→黑」相反）",
            Regex("horizontalGradient\\s*\\(\\s*listOf\\s*\\(\\s*Color\\.Black,\\s*Color\\.Transparent")
                .containsMatchIn(src),
        )
        assertTrue(
            "右缘渐隐的渐变必须是「透明→黑」",
            Regex("horizontalGradient\\s*\\(\\s*listOf\\s*\\(\\s*Color\\.Transparent,\\s*Color\\.Black")
                .containsMatchIn(src),
        )
    }

    /**
     * ② 渐隐必须走 **DstOut 擦除**，🚫 不得回到「叠一层渐变底色」。
     *
     * 叠底色在玻璃/半透明下层上等于叠第二层表面色，且渐变末端是满 alpha 底色 →
     * 出现硬台阶，观感是「内容被竖向截断」而不是渐渐淡出（真机截图取像素确认过）。
     */
    @Test
    fun fadeErasesInsteadOfPaintingOverlay() {
        val src = code(sources.getValue("ScrollFade.kt"))
        assertTrue(
            "scrollFadeMask 必须用 BlendMode.DstOut 擦除内容",
            Regex("BlendMode\\.DstOut").containsMatchIn(src),
        )
        // 掩码色必须是 Black：擦除量只取决于渐变 alpha，用主题底色会让擦除深浅随主题变
        assertTrue(
            "掩码色必须用 Color.Black（只用其 alpha 做擦除量）",
            Regex("Color\\.Black").containsMatchIn(src),
        )
        // 🚫 不得在渐隐里叠底色
        assertTrue(
            "🚫 渐隐不得用 background(Brush) 叠底色：玻璃/半透明下层上会叠出更白的竖带 + 末端硬台阶",
            !Regex("background\\s*\\(\\s*Brush").containsMatchIn(src),
        )
    }

    /**
     * ③ **所有横滚调用点都必须走 `ScrollFadeBox`**，🚫 不得留下裸 `horizontalScroll`。
     *
     * 裸横滚 = 用户看不见「那个方向还有内容」。`CompareScreen` 的工具栏是唯一例外：
     * 它要配合液态玻璃的 `matchParentSize` 与 `CompositingStrategy.Offscreen`，
     * 结构不同，但**已经自己做了左右两侧**（由本门单独断言其两侧都在）。
     */
    @Test
    fun everyHorizontalScrollHasFadeOnBothEdges() {
        listOf("SettingsDialog.kt", "AppearanceChoice.kt", "InspectionPage.kt").forEach { name ->
            val src = code(sources.getValue(name))
            // `ScrollFadeBox` 内部才有 horizontalScroll；调用点只应传 Modifier。
            // 判据 = 这些文件里**不得出现** horizontalScroll 调用（已全部收进 ScrollFade.kt）。
            assertTrue(
                "$name 仍有裸 horizontalScroll：横滚必须走 ScrollFadeBox，" +
                    "否则该处缺左/右边缘渐隐提示（实际命中 ${
                        Regex("horizontalScroll\\s*\\(").findAll(src).count()
                    } 处）",
                !Regex("horizontalScroll\\s*\\(").containsMatchIn(src),
            )
        }
    }

    /**
     * ④ 通用调用点都必须真的调用 `ScrollFadeBox`（防「改了实现、忘了接线」）。
     *
     * 检查页自 2026-10-02 起**退出这份名单**：检查方式从横滚胶囊改成等宽 5 格
     * （`InspectionModeToolbar`），该页已无横向滚动，自然不需要边缘渐隐——一旦它回退成横滚，
     * ③「不得裸用 horizontalScroll」会先红。
     */
    @Test
    fun fadeBoxIsActuallyUsedByScrollableSections() {
        listOf("SettingsDialog.kt", "AppearanceChoice.kt").forEach { name ->
            assertTrue(
                "$name 必须调用 ScrollFadeBox（否则该处的横滚没有边缘渐隐）",
                Regex("ScrollFadeBox\\s*\\(").containsMatchIn(code(sources.getValue(name))),
            )
        }
        // 设置页有两处横滚段（主题模式、双击间隔），两处都要接
        val dialog = code(sources.getValue("SettingsDialog.kt"))
        val uses = Regex("ScrollFadeBox\\s*\\(").findAll(dialog).count()
        assertTrue("SettingsDialog 有两处横滚段，应有两处 ScrollFadeBox，实测 $uses", uses >= 2)
    }

    /**
     * ⑤ `CompareScreen` 工具栏自己实现的渐隐必须**两侧都在**。
     *
     * 它结构特殊（玻璃 + `matchParentSize`）不复用 `ScrollFadeBox`，所以单独守。
     */
    @Test
    fun toolbarFadeCoversBothDirections() {
        val src = code(sources.getValue("CompareScreen.kt"))
        assertTrue(
            "工具栏横滚的右缘渐隐必须存在（hScroll.canScrollForward）",
            Regex("hScroll\\.canScrollForward").containsMatchIn(src),
        )
        assertTrue(
            "工具栏横滚的左缘渐隐必须存在（hScroll.canScrollBackward）——" +
                "只做右缘时左端图标被硬切一半",
            Regex("hScroll\\.canScrollBackward").containsMatchIn(src),
        )
    }

    /** ⑥ 同一个机制只允许一处实现：不得在别处再定义一份 `scrollFadeMask`。 */
    @Test
    fun fadeMaskHasSingleDefinition() {
        val single = "src/main/java/com/guanlan/compare/ui/theme/ScrollFade.kt"
        val defs = listOf(
            single,
            "src/main/java/com/guanlan/compare/feature/compare/LiquidGlass.kt",
            "src/main/java/com/guanlan/compare/feature/compare/CompareScreen.kt",
        ).filter { Regex("fun Modifier\\.scrollFadeMask").containsMatchIn(code(read(it))) }
        assertTrue(
            "scrollFadeMask 只允许定义一次（实际定义在 $defs）——两处各写一遍会改一处漏一处",
            defs == listOf(single),
        )
    }
}
