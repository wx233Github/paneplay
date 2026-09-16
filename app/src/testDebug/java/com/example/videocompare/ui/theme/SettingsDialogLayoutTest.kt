package com.example.videocompare.ui.theme

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.example.videocompare.playback.DecoderMode
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 设置弹窗的离线出图（给人看）+ 导航门（给机器判）。
 *
 * 出图部分：首页一张 + 5 个二级页各一张，明暗两条路径都要出——**卡片底 `surfaceContainerHigh`
 * 与选项底 `surfaceContainerLowest` 在浅色主题下只差一点亮度**，明暗两套主题的对比关系不同，
 * 只看一张会漏掉「选项在卡片上看不见」这类问题。
 *
 * 导航门部分：二级页的返回语义是本次改造新引入的（原先弹窗只有一层），它由普通
 * `BackHandler` 驱动；这里断言「点开卡片 → 二级页出现」「点返回行 → 首页回来」，
 * 而不是只靠出图里有没有那条返回行（出图证明不了点击真的换了页）。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class SettingsDialogLayoutTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun setSettings(
        dark: Boolean = false,
        palette: AppPalette = AppPalette.PURPLE,
        gestureSettings: com.example.videocompare.playback.GestureSettings =
            com.example.videocompare.playback.GestureSettings(),
        exportFeedback: String? = null,
        crashReportAvailable: Boolean = false,
    ) {
        composeRule.setContent {
            VideoCompareTheme(themeMode = if (dark) ThemeMode.DARK else ThemeMode.LIGHT, palette = palette) {
                Box(Modifier.fillMaxSize()) {
                    SettingsScreen(
                        overlayVisible = true,
                        gestureSettings = gestureSettings,
                        onGestureSettingsChange = {},
                        decoderMode = DecoderMode.HARDWARE,
                        onDecoderModeChange = {},
                        resumeLastState = true,
                        onResumeLastStateChange = {},
                        predictiveBackEnabled = false,
                        onPredictiveBackEnabledChange = {},
                        themeMode = ThemeMode.SYSTEM,
                        onThemeModeChange = {},
                        palette = palette,
                        onPaletteChange = {},
                        screenOrientation = 0,
                        onScreenOrientationChange = {},
                        crashReportAvailable = crashReportAvailable,
                        onExportCrashReport = {},
                        onExportRuntimeLog = {},
                        exportFeedback = exportFeedback,
                        onDismissExportFeedback = {},
                        onDismiss = {},
                    )
                }
            }
        }
        composeRule.waitForIdle()
    }

    /** 首页 + 逐页点开、逐页出图（一个测试只能 `setContent` 一次，所以靠点击切换）。 */
    private fun shootAllPages(prefix: String) {
        composeRule.onRoot().captureRoboImage("build/roborazzi/$prefix-home.png")
        SettingsGroup.entries.forEach { group ->
            composeRule.onNodeWithText(group.title).performClick()
            composeRule.waitForIdle()
            composeRule.onRoot().captureRoboImage("build/roborazzi/$prefix-${group.name.lowercase()}.png")
            composeRule.onNodeWithContentDescription("返回设置").performClick()
            composeRule.waitForIdle()
        }
    }

    @Test
    fun allPagesLight() {
        setSettings()
        shootAllPages("settings-light")
    }

    @Test
    fun allPagesDark() {
        setSettings(dark = true)
        shootAllPages("settings-dark")
    }

    /** 诊断页两态：有记录 + 导出反馈（反馈行在二级页里，位置必须跟着这一页走）。 */
    @Test
    fun diagnosticsWithFeedback() {
        setSettings(
            crashReportAvailable = true,
            exportFeedback = "运行日志已导出\n完整路径：/storage/emulated/0/Download/guanlan-runtime-log.txt",
        )
        composeRule.onNodeWithText("诊断").performClick()
        composeRule.waitForIdle()
        // 导出反馈改成**弹窗**（用户 2026-09-15 要求）后：
        // ① 弹窗跑在**自己的窗口**里，主窗口 root 截不到它，且 `onRoot()` 会因
        //    「找到 2 个 root」直接失败——所以断言与出图都针对 `isDialog()` 那个窗口；
        // ② 这条测试的旧意图（「反馈行必须留在诊断页里」）随之作废：弹窗是窗口级宿主，
        //    位置与页无关，不再需要「跟着这一页走」。
        composeRule.onNodeWithText("导出完成").assertIsDisplayed()
        composeRule.onNode(androidx.compose.ui.test.isDialog())
            .captureRoboImage("build/roborazzi/settings-diagnostics-feedback.png")
    }

    /**
     * 导航门：首页 → 二级页 → 返回首页。
     *
     * 断言用二级页**独有的文案**（「解码方式」只在播放页、「开源许可」只在关于页），
     * 不用卡片标题（标题在首页也出现，分不出换没换页）。
     */
    @Test
    fun subPageNavAndBack() {
        setSettings()
        composeRule.onNodeWithText("解码方式").assertDoesNotExist()
        composeRule.onNodeWithText("播放").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("解码方式").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("返回设置").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("解码方式").assertDoesNotExist()
        composeRule.onNodeWithText("开源许可").assertDoesNotExist()
    }

    /** 5 个二级页都要有自己那组内容（防止「卡片点了没反应」或内容错挂到别组）。 */
    @Test
    fun everyGroupOpensItsOwnContent() {
        setSettings()
        val probe = mapOf(
            SettingsGroup.PLAYBACK to "回到上次播放状态",
            SettingsGroup.APPEARANCE to "屏幕方向",
            SettingsGroup.GESTURES to "双击时间间隔",
            SettingsGroup.DIAGNOSTICS to "崩溃报告",
            SettingsGroup.ABOUT to "版本",
        )
        // 逐页开关：每次先回首页再进下一组，确认「这一组的内容」出现且「上一组的内容」不在
        var previous: String? = null
        SettingsGroup.entries.forEach { group ->
            composeRule.onNodeWithText(group.title).performClick()
            composeRule.waitForIdle()
            val text = probe.getValue(group)
            composeRule.onNodeWithText(text).assertIsDisplayed()
            previous?.let { composeRule.onNodeWithText(it).assertDoesNotExist() }
            previous = text
            composeRule.onNodeWithContentDescription("返回设置").performClick()
            composeRule.waitForIdle()
        }
    }
}

/**
 * 设置列表**分段几何门**：段间距 3dp；首段上两角 ≈16dp、中间段四角 ≈8dp、末段下两角 ≈16dp。
 *
 * 为什么必须量像素：这三个数是照参考图实测定的（参考图 3x：段间距 8px、首末角 55px、
 * 中间角 18px），而「首末大圆角 + 中间小圆角」在代码里只体现为 [segmentShape] 的两个分支——
 * 把 `index == 0` 写成 `index >= 0`、或忘了给末段传 `count`，画面就退回「5 张各自圆角的浮卡」，
 * 出图能看出来，但测试不看图就永远绿。这里用「同一段的上/下角半径不同」当判据：
 * 只有首末两段才允许出现「上角 ≥12dp 而下角 ≤10dp」这种不对称。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class SettingsSegmentGeometryTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun renderHome(): Bitmap {
        composeRule.setContent {
            VideoCompareTheme {
                Box(Modifier.fillMaxSize()) {
                    SettingsScreen(
                        overlayVisible = true,
                        gestureSettings = com.example.videocompare.playback.GestureSettings(),
                        onGestureSettingsChange = {},
                        decoderMode = DecoderMode.HARDWARE,
                        onDecoderModeChange = {},
                        resumeLastState = true,
                        onResumeLastStateChange = {},
                        predictiveBackEnabled = true,
                        onPredictiveBackEnabledChange = {},
                        themeMode = ThemeMode.SYSTEM,
                        onThemeModeChange = {},
                        palette = AppPalette.PURPLE,
                        onPaletteChange = {},
                        screenOrientation = 0,
                        onScreenOrientationChange = {},
                        crashReportAvailable = false,
                        onExportCrashReport = {},
                        onExportRuntimeLog = {},
                        exportFeedback = null,
                        onDismissExportFeedback = {},
                        onDismiss = {},
                    )
                }
            }
        }
        composeRule.waitForIdle()
        val view = composeRule.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        return bitmap
    }

    /**
     * 段 = 卡片色在某一列上的连续区段。
     *
     * 卡片色不硬编码：取该列上出现的、**出现次数最多且不等于页面背景**的那个颜色
     * （背景 = 弹窗外的页面色，段间缝 = 弹窗体面色，两者都可能是近白，用「非背景」判定
     * 会把 3dp 缝当成没有缝 → 实测 5 段被并成 1 段）。
     */
    private fun segments(bitmap: Bitmap): List<IntRange> {
        val d = composeRule.density.density
        // 探针列取 42dp：卡片左缘在 12dp、首末段圆角 16dp，靠太左会落进圆角里。
        // 卡内文字（图标/标题）会盖住这一列，所以判定不能只看「是不是卡色」，还要允许
        // **被文字覆盖的像素**：段边界 = 「卡色或该行的其它像素都不属于背景」。
        // （改成只认严格卡色后，一行里的图标与文字把段切成好几节，5 段被数成 10 段。）
        val x = (42 * d).toInt()
        val counts = HashMap<Int, Int>()
        for (y in 0 until bitmap.height) {
            val c = bitmap.getPixel(x, y)
            counts[c] = (counts[c] ?: 0) + 1
        }
        val background = bitmap.getPixel(2, 2)
        val card = counts.entries
            .filter { it.key != background }
            .maxByOrNull { it.value }?.key ?: error("这一列上找不到卡片色")
        val out = mutableListOf<IntRange>()
        var start = -1
        for (y in 0 until bitmap.height) {
            // 段内 = 该行「横向有卡色像素」：文字把探针列涂成其它颜色时，同一行其它位置仍有卡色
            var rowHasCard = false
            for (px in 0 until bitmap.width) {
                if (bitmap.getPixel(px, y) == card) { rowHasCard = true; break }
            }
            if (rowHasCard && start < 0) start = y
            if (!rowHasCard && start >= 0) {
                if (y - start > 16) out += start until y
                start = -1
            }
        }
        return out
    }

    /** 圆角半径（px）：沿上/下边界量「边到满宽」的收敛行数，再按圆拟合。 */
    private fun cornerRadius(bitmap: Bitmap, seg: IntRange, top: Boolean): Double {
        // 卡片色 = 该段纵向中点、水平中线上取到的颜色（此时一定在卡内）
        val card = bitmap.getPixel(bitmap.width / 2, (seg.first + seg.last) / 2)
        fun leftEdge(y: Int): Int {
            for (x in 0 until bitmap.width) if (bitmap.getPixel(x, y) == card) return x
            return -1
        }
        val mid = (seg.first + seg.last) / 2
        val fullLeft = leftEdge(mid)
        if (fullLeft < 0) return -1.0
        val pts = mutableListOf<Pair<Int, Int>>()
        for (d in 0 until 70) {
            val y = if (top) seg.first + d else seg.last - d
            if (y !in 0 until bitmap.height) break
            val l = leftEdge(y)
            if (l < 0) continue
            pts += d to (l - fullLeft)
        }
        var best = -1 to Double.MAX_VALUE
        for (r in 4..140) {
            var err = 0.0
            var n = 0
            for ((dy, dx) in pts) {
                if (dy > r || dx > r) continue
                val pred = r - kotlin.math.sqrt((r * r - (r - dy) * (r - dy)).toDouble())
                err += (pred - dx) * (pred - dx)
                n++
            }
            if (n > 5 && err / n < best.second) best = r to err / n
        }
        return best.first.toDouble()
    }

    @Test
    fun segmentsAreSplitWithOuterCornersOnly() {
        val bitmap = renderHome()
        val d = composeRule.density.density
        val segs = segments(bitmap)
        assertEquals("首页应恰好 5 段（5 个设置组），实际 ${segs.size} 段", 5, segs.size)
        val gaps = segs.zipWithNext { a, b -> (b.first - a.last - 1) / d }
        assertTrue("段间距应约 3dp（参考图实测 2.7dp），实际 $gaps dp", gaps.all { it in 2f..4f })
        val first = segs.first()
        val last = segs.last()
        val firstTop = cornerRadius(bitmap, first, top = true) / d
        val firstBottom = cornerRadius(bitmap, first, top = false) / d
        val lastBottom = cornerRadius(bitmap, last, top = false) / d
        val lastTop = cornerRadius(bitmap, last, top = true) / d
        assertTrue("首段上角应 ≥12dp（大圆角），实际 ${"%.1f".format(firstTop)}dp", firstTop >= 12f)
        assertTrue("首段下角应 ≤10dp（小圆角），实际 ${"%.1f".format(firstBottom)}dp", firstBottom <= 10f)
        assertTrue("末段下角应 ≥12dp（大圆角），实际 ${"%.1f".format(lastBottom)}dp", lastBottom >= 12f)
        assertTrue("末段上角应 ≤10dp（小圆角），实际 ${"%.1f".format(lastTop)}dp", lastTop <= 10f)
        // 中间段：四角都小（这里只量第 3 段的上角，代表性最强）
        val middle = segs[2]
        val middleTop = cornerRadius(bitmap, middle, top = true) / d
        assertTrue("中间段上角应 ≤10dp（小圆角），实际 ${"%.1f".format(middleTop)}dp", middleTop <= 10f)
    }
}

/**
 * 窄屏 + 字阶变体：本仓库验收门要求 320dp 与 125/150/200% 字阶。
 *
 * 字阶只能用 `LocalDensity` 覆盖（见 `ControlPanelLayoutTest.renderAtFontScale`），
 * 覆盖 `LocalConfiguration` 改 fontScale 无效。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w320dp-h1200dp-xhdpi")
class SettingsDialogNarrowLayoutTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun render(fontScale: Float, capturePath: String) {
        composeRule.setContent {
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.ui.platform.LocalDensity provides
                    androidx.compose.ui.unit.Density(1f, fontScale),
            ) {
                VideoCompareTheme {
                    Box(Modifier.fillMaxSize()) {
                        SettingsScreen(
                            overlayVisible = true,
                            gestureSettings = com.example.videocompare.playback.GestureSettings(),
                            onGestureSettingsChange = {},
                            decoderMode = DecoderMode.HARDWARE,
                            onDecoderModeChange = {},
                            resumeLastState = true,
                            onResumeLastStateChange = {},
                            predictiveBackEnabled = true,
                            onPredictiveBackEnabledChange = {},
                            themeMode = ThemeMode.SYSTEM,
                            onThemeModeChange = {},
                            palette = AppPalette.ROSE,
                            onPaletteChange = {},
                            screenOrientation = 0,
                            onScreenOrientationChange = {},
                            crashReportAvailable = false,
                            onExportCrashReport = {},
                            onExportRuntimeLog = {},
                            exportFeedback = null,
                            onDismissExportFeedback = {},
                                onDismiss = {},
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(capturePath)
    }

    @Test
    fun narrowHome() = render(1f, "build/roborazzi/settings-narrow-home.png")

    /** 最坏组合：320dp 宽 + 200% 字阶。 */
    @Test
    fun narrowHomeLargeFont() = render(2f, "build/roborazzi/settings-narrow-font200-home.png")
}
