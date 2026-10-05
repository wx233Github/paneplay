package com.guanlan.compare.feature.compare

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 滑块条玻璃的**接线门**（源码级）。
 *
 * ## 为什么必须有它
 * 滑块条的玻璃要生效需要三处同时成立，而每一处漏掉都不报错、只表现为「看着像没效果」：
 * ① 视频区挂了录制层（`toolbarGlassLayer` 的三路判据，由 `LiquidGlassToolbarTest` 守）；
 * ② 玻璃件在**同一窗口且不在录制容器内**；
 * ③ 档位**真的传到了**那件玻璃件上（中间任何一层漏传 → 静默回落默认档，与用户的选择无法区分）。
 *
 * 本项目已有先例：手势开关漏传回调导致「开关点了没反应」，为此立了 `GestureSettingsWiringTest`。
 *
 * ⚠ 通知那一路的玻璃（`PopupGlassMode` / `popup_glass_mode`）已于 2026-10-05 整条撤除，
 * 相关门同步删除；不要在这里再为通知加断言。
 * ⚠ 否定断言一律先剥注释（见 [stripComments]）：注释里写着「不得再用 Popup」是**说明**、不是代码。
 */
class SliderGlassWiringTest {
    private fun read(path: String) = File(path).readText()

    /** 剥掉块注释与行注释：否定断言只看真代码。 */
    private fun stripComments(src: String): String {
        val noBlock = Regex("/\\*[\\s\\S]*?\\*/").replace(src, "")
        return noBlock.lines().joinToString("\n") { it.substringBefore("//") }
    }

    /** 从 `call` 的名字起找到括号配平的整段调用（从 '(' 起算，否则深度恒 0）。 */
    private fun callBlocks(src: String, call: String): List<String> {
        val blocks = mutableListOf<String>()
        var from = 0
        while (true) {
            val name = src.indexOf(call, from)
            if (name < 0) break
            from = name + call.length
            val open = name + call.length - 1
            if (src[open] != '(') continue
            // 跳过**定义处**（前面是 `fun ...`）：那不是调用点
            if (src.substring(maxOf(0, name - 40), name).contains("fun ")) continue
            var depth = 0
            val sb = StringBuilder()
            var i = open
            while (i < src.length) {
                depth += if (src[i] == '(') 1 else if (src[i] == ')') -1 else 0
                sb.append(src[i])
                i++
                if (depth == 0) break
            }
            blocks += sb.toString()
        }
        return blocks
    }

    /**
     * 两条格内音量条必须采样**本格**那一层，不能借用页面级 `toolbarGlassBackdrop`。
     *
     * 「参数传没传」由编译器保证（[PaneVolumePopover] 的两个新参数都**没有默认值**，
     * 漏传直接编译失败），所以本门只守编译器管不到的那一半：**传的是哪一个**。
     * 借用页面级那层会让音量条采到自己上一帧（自反馈拖影），而它不崩、不报错，
     * 只是拖滑杆时表面出现一圈跟不上手指的残影 —— 真机上很难归因。
     */
    @Test
    fun paneVolumePopoverSamplesItsOwnPaneLayer() {
        listOf(
            "src/main/java/com/guanlan/compare/feature/compare/CompareScreen.kt" to "paneGlassBackdrop",
            "src/main/java/com/guanlan/compare/feature/compare/ComparisonDisplaySurface.kt" to "zoneGlassBackdrop",
        ).forEach { (path, expected) ->
            val calls = callBlocks(read(path), "PaneVolumePopover(")
            assertTrue("$path 里找不到 PaneVolumePopover 的调用点", calls.isNotEmpty())
            calls.forEach { block ->
                assertTrue(
                    "$path 的音量条必须采样本格录制层（$expected）：借用页面级那一层＝采到自己上一帧（拖影）",
                    block.contains("glassBackdrop = $expected"),
                )
                assertTrue(
                    "$path 的音量条不得借用页面级 toolbarGlassBackdrop",
                    !block.contains("toolbarGlassBackdrop"),
                )
            }
        }
    }

    /**
     * 页面层必须**真的提供**滑块条档位。
     *
     * 格内浮层读的是 `LocalSliderGlassMode`（它带 `DEFAULT` 兜底）：生产路径不提供时不会崩、
     * 也不报错，只是音量条永远停在默认档——本门就是拦这一态。
     */
    @Test
    fun pageProvidesSliderGlassMode() {
        val src = read("src/main/java/com/guanlan/compare/feature/compare/CompareScreen.kt")
        assertTrue(
            "CompareScreen 必须在工作区入口提供 LocalSliderGlassMode，否则逐路音量条的玻璃永不生效",
            src.contains("LocalSliderGlassMode provides sliderGlassMode"),
        )
    }

    /**
     * 工具栏两条滑块弹层：两个键都要上报「点了哪一个 + 位置 + 是否竖排」。
     *
     * 位置只能由被点的键自己量（`onGloballyPositioned`）——页面层拿不到按钮坐标，
     * 漏了就得到「弹层永远弹在屏幕左上角」。
     */
    @Test
    fun bothToolbarSliderButtonsReportAnchor() {
        val src = stripComments(
            read("src/main/java/com/guanlan/compare/feature/compare/CompareScreen.kt"),
        )
        assertTrue(
            "音量键必须上报位置与种类",
            src.contains("onSliderPopoverToggle(ToolbarSliderPopover.VOLUME, volumeAnchor.value, vertical)"),
        )
        assertTrue(
            "亮度键必须上报位置与种类",
            src.contains("onSliderPopoverToggle(ToolbarSliderPopover.BRIGHTNESS, brightnessAnchor.value, vertical)"),
        )
        val overlay = callBlocks(src, "ToolbarSliderPopoverOverlay(")
        assertTrue("工具栏滑块弹层必须在页面层渲染", overlay.isNotEmpty())
        assertTrue(
            "弹层必须采样视频区录制层（否则只能画出半透明壳）",
            overlay.any { it.contains("backdrop = toolbarGlassBackdrop") },
        )
    }

    /** 两条弹层**不得再用 `Popup` 承载**（独立窗口采不到视频区录制层）。 */
    @Test
    fun toolbarSlidersAreNotHostedInPopup() {
        val src = stripComments(read("src/main/java/com/guanlan/compare/feature/compare/CompareScreen.kt"))
        assertTrue(
            "工具栏里不得再给滑块弹层用 Popup 定位（Popup 是独立窗口，玻璃在那边采不到下层视频）；" +
                "弹层本体已移到页面层的 ToolbarSliderPopoverOverlay",
            !src.contains("popupPositionProvider = popoverPositionProvider"),
        )
    }

    /**
     * 设置页必须点名这一行，且段数与行数一致（本项目纪律：给版面加行必须同步点名该行的门）。
     *
     * 行存在还不够：必须接上回调，否则「选了不生效」——与 `GestureSettingsWiringTest` 拦的是同一类缺陷。
     */
    @Test
    fun settingsPageHasSliderGlassRowAndWiring() {
        val src = read("src/main/java/com/guanlan/compare/ui/theme/SettingsDialog.kt")
        assertTrue("设置页缺「滑块条观感」行", src.contains("SettingLabel(\"滑块条观感\")"))
        assertTrue(
            "「滑块条观感」行必须接上 onSliderGlassModeChange",
            src.contains("onSelect = { onSliderGlassModeChange(sliderModes[it]) }"),
        )
        // 段数 = 行数：外观卡从 3 段扩到 4 段（工具栏 / 面板 / 滑块条 / 编辑工具栏）
        assertTrue("外观卡段数必须是 4", src.contains("segments = 4"))
        (0..3).forEach { index ->
            assertTrue(
                "外观卡第 $index 段的 count 必须与段数 4 一致（否则进场动画会漏/多算一段）",
                src.contains("SettingsSegment(index = $index, count = 4)"),
            )
        }
    }

    /** 新键必须**既写又读**：写得进、读不回 = 重启后档位丢失（退化成默认档）。 */
    @Test
    fun sliderGlassKeyIsPersistedAndReadBack() {
        val src = read("src/main/java/com/guanlan/compare/MainActivity.kt")
        assertTrue("SLIDER_GLASS_KEY 必须落盘（putString）", src.contains("putString(SLIDER_GLASS_KEY,"))
        assertTrue(
            "SLIDER_GLASS_KEY 必须在启动时读回（getString + fromStoredValue），否则重启后档位丢失",
            src.contains("getString(SLIDER_GLASS_KEY, null)"),
        )
    }
}
