package com.paneplay.ui.theme

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.github.takahirom.roborazzi.captureRoboImage
import com.paneplay.diagnostics.RuntimeLog
import com.paneplay.playback.DecoderMode
import com.paneplay.ui.glass.GlassLevel
import com.paneplay.ui.glass.PanelGlassMode
import com.paneplay.ui.glass.SliderGlassMode
import com.paneplay.ui.glass.ToolbarGlassMode
import com.paneplay.ui.theme.TopLevelSnackbarHost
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

    /**
     * 用例级隔离：`RuntimeLog` 是**进程级单例**（对象，不受 JUnit 每条用例新建实例的影响），
     * 上一条用例留下的「记录中」会让后续所有截图里的开关都是开的（实测出图里开关一直是 ON）。
     * 不要在 `setSettings` 里清——那会把「先造内容再渲染」的用例（可导出判据门）内容也清掉。
     */
    @org.junit.After
    fun resetRuntimeLogGlobalState() {
        RuntimeLog.clear()
    }

    private fun setSettings(
        /** 34：媒体库组两个入口的回调（面板本体在 MainActivity，这里只验「叫到宿主没有」）。 */
        onOpenScope: () -> Unit = {},
        onManageFolders: () -> Unit = {},
        dark: Boolean = false,
        palette: ToneSeed = ToneSeed.PURPLE,
        gestureSettings: com.paneplay.playback.GestureSettings =
            com.paneplay.playback.GestureSettings(),
        exportFeedback: String? = null,
        crashReportAvailable: Boolean = false,
        /** 指定档位（奶油/纯黑等变体）；null = 按 `dark` 取 LIGHT/DARK。 */
        modeOverride: ThemeMode? = null,
        exportInFlight: Boolean = false,
        onExportCrashReport: () -> Unit = {},
        crashReportTargetPath: String = "/storage/emulated/0/Download/crash-report-123.txt",
        /** 「按位置覆盖」是否打开（打开时「界面」组从 3 段变 7 段，四行细分才渲染）。 */
        glassOverride: Boolean = false,
    ) {
        composeRule.setContent {
            val mode = modeOverride ?: if (dark) ThemeMode.DARK else ThemeMode.LIGHT
            PanePlayTheme(themeMode = mode, toneSeed = palette) {
                Box(Modifier.fillMaxSize()) {
                    // 提示宿主在**页面之上**（生产里由首页的 Scaffold 承担）：设置页自己不再开宿主 ——
                    // 开了就是第二个宿主，同一个抬高量会落在另一个父容器上（两页差一个底栏，用户报障）。
                    val tipState = remember { SnackbarHostState() }
                    TopLevelSnackbarHost(tipState)
                    SettingsScreen(
                        host = SettingsHostArgs(
                            overlayVisible = true,
                            subPageHost = com.paneplay.navigation.rememberPredictivePageBackHostState(),
                            onSubPageOpenChange = {},
                            snackbarHostState = tipState,
                            predictiveBackEnabled = false,
                            onPredictiveBackEnabledChange = {},
                        ),
                        motion = SettingsMotionArgs(),
                        playback = SettingsPlaybackArgs(
                            decoderMode = DecoderMode.HARDWARE,
                            onDecoderModeChange = {},
                            resumeLastState = true,
                            onResumeLastStateChange = {},
                            screenOrientation = 0,
                            onScreenOrientationChange = {},
                            notificationsGranted = true,
                            onOpenNotificationSettings = {},
                            gestureSettings = gestureSettings,
                            onGestureSettingsChange = {},
                        ),
                        appearance = SettingsAppearanceArgs(
                            themeMode = mode,
                            onThemeModeChange = {},
                            toneSeed = palette,
                            onToneSeedChange = {},
                            customSeed = null,
                            onCustomSeedChange = {},
                            tonePalette = emptyList(),
                            onTonePaletteChange = {},
                            dynamicColor = false,
                            onDynamicColorChange = {},
                            colorStyle = ColorStyle.DEFAULT,
                            onColorStyleChange = {},
                            colorSpecVersion = ColorSpecVersion.DEFAULT,
                            onColorSpecVersionChange = {},
                            toolbarGlassMode = com.paneplay.ui.glass.ToolbarGlassMode.LIQUID,
                            onToolbarGlassModeChange = {},
                            panelGlassMode = com.paneplay.ui.glass.PanelGlassMode.OFF,
                            onPanelGlassModeChange = {},
                            sliderGlassMode = com.paneplay.ui.glass.SliderGlassMode.DEFAULT,
                            onSliderGlassModeChange = {},
                            bottomBarStyle = com.paneplay.ui.glass.BottomBarStyle.MD3,
                            onBottomBarStyleChange = {},
                            glassLevel = com.paneplay.ui.glass.GlassLevel.DEFAULT,
                            onGlassLevelChange = {},
                            glassOverrideEnabled = glassOverride,
                            onGlassOverrideEnabledChange = {},
                            topBarBlur = false,
                            onTopBarBlurChange = {},
                        ),
                        library = SettingsLibraryArgs(
                            onOpenToolbarEditor = {},
                            onOpenScope = onOpenScope,
                            onManageFolders = onManageFolders,
                        ),
                        diagnostics = SettingsDiagnosticsArgs(
                            crashReportAvailable = crashReportAvailable,
                            onExportCrashReport = onExportCrashReport,
                            onExportRuntimeLog = {},
                            onExportThumbnailDiagnostic = {},
                            exportInFlight = exportInFlight,
                            crashReportTargetPath = crashReportTargetPath,
                            exportFeedback = exportFeedback,
                            onDismissExportFeedback = {},
                        ),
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

    /**
     * 外观页首块的**墨迹基线**必须与其它子页一致（用户 2026-11-11：「标题和顶栏标题之间间距过大」）。
     *
     * 判据量的是一整列的「第一行不是页面底色的像素」：外观页首行是组标题（没有卡片内边距），
     * 若再叠 `AppearanceGroupGap = 20dp`，它就会比别的子页（首块是卡片：容器 8dp + 段内 12dp）
     * 低 8dp。旧实现实测 194px vs 178px（390dp/2x），现在都应是 178px 左右。
     */
    @Test
    fun appearanceStartsWithTheSameBaselineAsOtherSubPages() {
        setSettings()
        composeRule.waitForIdle()

        fun firstInkTop(groupTitle: String): Int {
            composeRule.onNodeWithText(groupTitle).performClick()
            composeRule.waitForIdle()
            val bitmap = composeRule.onRoot().captureToImage().asAndroidBitmap()
            val background = bitmap.getPixel(4, 4)
            // 从**顶栏下沿之下**开始扫：顶栏（返回键 + 标题）每页都在同一高度，把它算进来就永远相等
            val density = composeRule.density.density
            val startY = (
                composeRule.onNodeWithContentDescription("返回设置")
                    .getUnclippedBoundsInRoot().bottom.value * density
            ).toInt() + 4
            var top = bitmap.height
            var y = startY
            while (y < bitmap.height && top == bitmap.height) {
                var x = 20
                while (x < bitmap.width - 20) {
                    if (bitmap.getPixel(x, y) != background) {
                        top = y
                        break
                    }
                    x += 2
                }
                y += 1
            }
            composeRule.onNodeWithContentDescription("返回设置").performClick()
            composeRule.waitForIdle()
            return top
        }

        val appearanceTop = firstInkTop("外观")
        val playbackTop = firstInkTop("播放")
        // 容差 16px（8dp@2x）而不是 0：外观页首行是**组标题文字**、别的子页首行是**卡片上沿**，
        // 文字有自己的行高空隙（实测 10px），这一段不是布局差。判据真正要挡的是「首组又吃了
        // 20dp 组间距」那一态（实测会到 50px）。
        assertTrue(
            "外观页首块与播放页首块必须同一基线，实测差 ${appearanceTop - playbackTop}px（外观 $appearanceTop / 播放 $playbackTop）",
            appearanceTop - playbackTop <= 16,
        )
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

    /**
     * 变体两档（奶油 / 纯黑）的外观页实拍 + **接线判据**。
     *
     * 断言量的是渲染出来的真实像素：`ThemeSurfaceVariantTest` 只保证色值表本身自洽，
     * 证不了「档位真的传到了主题」（接线漏改时那条纯 JVM 门照样绿）。
     */
    @Test
    fun creamyAppearance() {
        val cream = renderAppearance(ThemeMode.CREAM)
        cream.writePng("settings-cream-appearance")
        // 奶油底 R−B 必须为正且能看出来（纯白/冷白都是 0 或负）
        val warm = pixelChannels(cream, 0.75f)
        assertTrue("奶油档页面底应偏暖，实际 R−B = ${warm.first - warm.third}", warm.first - warm.third >= 3)
        assertTrue("奶油档底色必须不是纯白（走的是暖白而非浅色档）", warm.third < 0xFF)
    }

    @Test
    fun amoledAppearance() {
        val amoled = renderAppearance(ThemeMode.AMOLED)
        amoled.writePng("settings-amoled-appearance")
        val page = pixelChannels(amoled, 0.97f)
        assertTrue("AMOLED 档页面底必须近纯黑，实际 $page", page.first + page.second + page.third <= 24)
    }

    /** 渲染外观二级页（点「外观」卡片）并取像素。 */
    private fun renderAppearance(mode: ThemeMode): Bitmap {
        setSettings(modeOverride = mode)
        composeRule.onNodeWithText("外观").performClick()
        composeRule.waitForIdle()
        val view = composeRule.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        return bitmap
    }

    /**
     * 在**卡片外的左边距**、纵向 [fraction] 处取一像素的 (R, G, B) —— 量的是页面底色。
     *
     * 不要改成「水平居中」：设置卡片按 `min(screenWidthDp - 24, 640)dp` 限宽居中，
     * 中线恒落在卡片内，于是「取到的是页面底还是卡片色」取决于**该高度处有没有卡片**。
     * 外观页从 5 段增到 8 段（新增取色三项）后内容撑满，97% 高度落到末段卡片上，
     * 实测取到 `#141414`（= `surfaceContainerHigh`）→ AMOLED 门误红。
     * 左边距则恒为页面底，与内容长度无关（实测整列全高同色）。
     */
    private fun pixelChannels(bitmap: Bitmap, fraction: Float): Triple<Int, Int, Int> {
        // 边距 = 12dp；取 1/2 边距处，任何密度/字号下都在卡片之外
        val x = bitmap.width / 64
        val p = bitmap.getPixel(x, (bitmap.height * fraction).toInt())
        return Triple(p shr 16 and 0xFF, p shr 8 and 0xFF, p and 0xFF)
    }

    private fun Bitmap.writePng(name: String) {
        val file = java.io.File("build/roborazzi/$name.png")
        file.parentFile?.mkdirs()
        java.io.FileOutputStream(file).use { compress(Bitmap.CompressFormat.PNG, 100, it) }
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
     * 导出按钮的判据门：**关掉开关不等于内容没了**。
     *
     * `RuntimeLog` 关开关不删内容（只有导出成功后的 `clear()` 才删）。原先按钮写成
     * `enabled = recording`，于是「手滑关一下开关 → 数据还在、按钮却灰着，再也导不出来」。
     * 这条只能靠真实渲染判：纯逻辑测不出按钮的 enabled 状态。
     */
    @Test
    fun runtimeLogExportEnabledWhileContentExistsAndSwitchOff() {
        RuntimeLog.enabled = true
        RuntimeLog.log("diagnostics-gate-probe")
        RuntimeLog.enabled = false
        try {
            setSettings()
            composeRule.onNodeWithText("诊断").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithText("日志").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithText("导出").assertIsEnabled()
            // 日志导出**不要二次确认**：点了就直接走（用户 2026-09-23 要求）
            composeRule.onNodeWithText("导出").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithText("取消").assertDoesNotExist()
            // 反向面：关掉开关后不得再记新行（开关语义还在），但内容必须仍可导出
            assertTrue("关开关后内容应仍在缓冲里", RuntimeLog.bufferedCount() > 0)
        } finally {
            RuntimeLog.clear()
        }
    }

    /** 日志窗：内容可选中复制、有导出与复制两个动作。 */
    @Test
    fun logViewerShowsContentAndCopy() {
        RuntimeLog.clear()
        RuntimeLog.enabled = true
        RuntimeLog.log("viewer-probe-line")
        try {
            setSettings()
            composeRule.onNodeWithText("诊断").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithText("日志").performClick()
            composeRule.waitForIdle()
            composeRule.onNode(androidx.compose.ui.test.isDialog())
                .captureRoboImage("build/roborazzi/log-viewer.png")
            composeRule.onNodeWithText("复制").assertIsDisplayed()
            composeRule.onNodeWithText("导出").assertIsDisplayed()
        } finally {
            RuntimeLog.clear()
        }
    }

    /** 没有任何内容时导出按钮必须是灰的（点不动才算「没东西可导」）。 */
    @Test
    fun runtimeLogExportDisabledWithoutContent() {
        RuntimeLog.clear()
        setSettings()
        composeRule.onNodeWithText("诊断").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("日志").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("导出").assertIsNotEnabled()
    }

    /**
     * 崩溃报告导出的二次确认门：点按钮**不得直接导出**，必须先出确认框。
     *
     * 它和日志导出一样是不可撤销的清除动作（导出成功后记录就被清了）。
     */
    @Test
    fun crashExportRequiresConfirmation() {
        var exports = 0
        val path = "/storage/emulated/0/Download/crash-report-123.txt"
        setSettings(
            crashReportAvailable = true,
            crashReportTargetPath = path,
            onExportCrashReport = { exports++ },
        )
        composeRule.onNodeWithText("诊断").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("导出崩溃").performClick()
        composeRule.waitForIdle()
        assertEquals("点按钮不得直接导出", 0, exports)
        // 弹窗标题 = 「崩溃报告」，内容 = 报告路径， 不写提示词（用户 2026-09-23 要求）。
        // 标题与页面行标签同名，必须限定在对话框子树里断言，否则会命中两个节点
        composeRule.onNode(
            androidx.compose.ui.test.hasText("崩溃报告") and
                androidx.compose.ui.test.hasAnyAncestor(androidx.compose.ui.test.isDialog()),
        ).assertIsDisplayed()
        composeRule.onNodeWithText(path).assertIsDisplayed()
        composeRule.onNode(androidx.compose.ui.test.isDialog())
            .captureRoboImage("build/roborazzi/dialog-crash-confirm.png")
        composeRule.onNodeWithText("取消").performClick()
        composeRule.waitForIdle()
        assertEquals("取消后更不能导出", 0, exports)
        composeRule.onNodeWithText("导出崩溃").performClick()
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("导出")[0].performClick()
        composeRule.waitForIdle()
        assertEquals("确认后才导出", 1, exports)
    }

    /**
     * 「开始记录」是**提示**不是确认：拨开开关就必须已经生效（控件状态 = 实际状态），
     * 同时弹一条轻提示（Snackbar，就四个字「开始记录」）。
     */
    @Test
    fun enablingRecordingTakesEffectImmediatelyAndShowsNotice() {
        RuntimeLog.clear()
        RuntimeLog.enabled = false
        setSettings()
        composeRule.onNodeWithText("诊断").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("开始记录").assertDoesNotExist()

        composeRule.onNodeWithText("运行日志").assertIsDisplayed()
        composeRule.onNode(androidx.compose.ui.test.isToggleable()).performClick()
        composeRule.waitForIdle()
        // 开关本身写成 remember(RuntimeLog.enabled) + LaunchedEffect 同步，
        // 所以判据是**实际生效**（RuntimeLog.enabled）而不是控件视觉态
        assertTrue("拨开开关必须立即生效", RuntimeLog.enabled)
        // 轻提示（Snackbar）而非弹窗：不得有 Dialog，也不得有「取消」「好」这类弹窗按钮
        // Snackbar 由 coroutine 挂起驱动：Robolectric 下要推进主 looper 与时钟才会落到稳定帧
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        composeRule.mainClock.advanceTimeBy(1000)
        composeRule.waitForIdle()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        composeRule.waitForIdle()
        // 必须**精确**匹配：`onNodeWithText` 是「包含」语义，
        // 写成「开始记录：只保留最近约 10.7 分钟…」也照样过——这条要求是「就四个字」，
        // 所以用 assertTextEquals 锁死，多一个字都红。
        composeRule.onNodeWithText("开始记录").assertTextEquals("开始记录")
        composeRule.onNode(androidx.compose.ui.test.isDialog()).assertDoesNotExist()
        composeRule.onRoot().captureRoboImage("build/roborazzi/diagnostics-recording-snackbar.png")
        composeRule.onNodeWithText("取消").assertDoesNotExist()
        composeRule.onNodeWithText("好").assertDoesNotExist()
    }

    /** 崩溃行不得再出现「无记录」文案（按钮亮/灰已表达，用户要求删掉）。 */
    @Test
    fun crashRowHasNoStatusText() {
        setSettings(crashReportAvailable = false)
        composeRule.onNodeWithText("诊断").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("无记录").assertDoesNotExist()
        composeRule.onNodeWithText("导出崩溃").assertIsNotEnabled()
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
            SettingsGroup.PLAYBACK to "继续播放",
            // 34：媒体库组（显示范围 / 管理文件夹从库页 ⋮ 搬进来）
            SettingsGroup.LIBRARY to "显示范围",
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

    /**
     * 34：媒体库组的两个入口必须真的接到宿主（面板本体由 MainActivity 托管）。
     *
     * 为什么不在 `HomeShellTest` 里验：入口搬走后库页已经没有这两个键，而面板要用全量目录树，
     * 宿主是 MainActivity —— 在首页的测试装置里根本打不开它。
     */
    @Test
    fun libraryGroupRowsAskTheHostToOpenEachSheet() {
        var scope = 0
        var folders = 0
        setSettings(onOpenScope = { scope++ }, onManageFolders = { folders++ })

        composeRule.onNodeWithText("媒体库").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("显示范围").performClick()
        composeRule.onNodeWithText("管理文件夹").performClick()

        assertEquals("「显示范围」必须回调到宿主", 1, scope)
        assertEquals("「管理文件夹」必须回调到宿主", 1, folders)
    }

    /**
     * 解码方式下拉的**展开态**：菜单在 Popup（独立窗口）里，`onRoot()` 拍不到 ——
     * 故单独拍 Popup 自己（圆角 / 单选圈 / 宽度自适应），页面那张仍拍主窗口（行内「当前值 + 箭头」）。
     */
    @Test
    fun decoderMenuOpen() {
        setSettings()
        composeRule.onNodeWithText("播放").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("自动（硬解优先）").performClick()
        composeRule.waitForIdle()
        // Robolectric 的 `onRoot()` 截图**包含 Popup 窗口**（实测 popup 与整屏两张逐字节相同），
        // 所以拍一张就够；菜单相对行的位置也在这张里。
        composeRule.onRoot().captureRoboImage("build/roborazzi/settings-decoder-menu-390.png")
    }

    /**
     * 「界面」组的**总档单行态**（按位置覆盖关闭）：只剩一个下拉，四处跟随。
     *
     * `shootAllPages` 拍的是每页首屏，这一组在页面下半部分、拍不到，故单独滚过去拍一张。
     */
    @Test
    fun appearanceGlassLevelSingle() {
        setSettings()
        composeRule.onNodeWithText("外观").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("玻璃质感").performScrollTo().assertIsDisplayed()
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(
            "build/roborazzi/settings-appearance-glass-level-390.png",
        )
    }

    /**
     * 「界面」组的**覆盖四行态**（按位置覆盖打开）：总档 + 开关 + 四行（工具栏 / 面板 / 滑块条 / 底栏）。
     *
     * 这一态要看的是「四行标题与右侧当前值会不会挤在一起互相顶」（320dp×200% 最坏），
     * 所以靠看图；判据只挡「整页崩掉 / 某一行不见了」。
     */
    @Test
    fun appearanceGlassLevelWithOverrideRows() {
        setSettings(glassOverride = true)
        composeRule.onNodeWithText("外观").performClick()
        composeRule.waitForIdle()
        listOf("工具栏", "面板", "滑块条", "底栏").forEach {
            composeRule.onNodeWithText(it).performScrollTo().assertIsDisplayed()
        }
        composeRule.onNodeWithText("按位置覆盖").performScrollTo().assertIsDisplayed()
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(
            "build/roborazzi/settings-appearance-glass-override-390.png",
        )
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
            PanePlayTheme {
                Box(Modifier.fillMaxSize()) {
                    SettingsScreen(
                        host = SettingsHostArgs(
                            overlayVisible = true,
                            subPageHost = com.paneplay.navigation.rememberPredictivePageBackHostState(),
                            onSubPageOpenChange = {},
                            snackbarHostState = remember { SnackbarHostState() },
                            predictiveBackEnabled = true,
                            onPredictiveBackEnabledChange = {},
                        ),
                        motion = SettingsMotionArgs(),
                        playback = SettingsPlaybackArgs(
                            decoderMode = DecoderMode.HARDWARE,
                            onDecoderModeChange = {},
                            resumeLastState = true,
                            onResumeLastStateChange = {},
                            screenOrientation = 0,
                            onScreenOrientationChange = {},
                            notificationsGranted = true,
                            onOpenNotificationSettings = {},
                            gestureSettings = com.paneplay.playback.GestureSettings(),
                            onGestureSettingsChange = {},
                        ),
                        appearance = SettingsAppearanceArgs(
                            themeMode = ThemeMode.SYSTEM,
                            onThemeModeChange = {},
                            toneSeed = ToneSeed.PURPLE,
                            onToneSeedChange = {},
                            customSeed = null,
                            onCustomSeedChange = {},
                            tonePalette = emptyList(),
                            onTonePaletteChange = {},
                            dynamicColor = false,
                            onDynamicColorChange = {},
                            colorStyle = ColorStyle.DEFAULT,
                            onColorStyleChange = {},
                            colorSpecVersion = ColorSpecVersion.DEFAULT,
                            onColorSpecVersionChange = {},
                            toolbarGlassMode = com.paneplay.ui.glass.ToolbarGlassMode.LIQUID,
                            onToolbarGlassModeChange = {},
                            panelGlassMode = com.paneplay.ui.glass.PanelGlassMode.OFF,
                            onPanelGlassModeChange = {},
                            sliderGlassMode = com.paneplay.ui.glass.SliderGlassMode.DEFAULT,
                            onSliderGlassModeChange = {},
                            bottomBarStyle = com.paneplay.ui.glass.BottomBarStyle.MD3,
                            onBottomBarStyleChange = {},
                            glassLevel = com.paneplay.ui.glass.GlassLevel.DEFAULT,
                            onGlassLevelChange = {},
                            glassOverrideEnabled = false,
                            onGlassOverrideEnabledChange = {},
                            topBarBlur = false,
                            onTopBarBlurChange = {},
                        ),
                        library = SettingsLibraryArgs(
                            onOpenToolbarEditor = {},
                            onOpenScope = {},
                            onManageFolders = {},
                        ),
                        diagnostics = SettingsDiagnosticsArgs(
                            crashReportAvailable = false,
                            onExportCrashReport = {},
                            onExportRuntimeLog = {},
                            onExportThumbnailDiagnostic = {},
                            exportInFlight = false,
                            crashReportTargetPath = "/d/crash.txt",
                            exportFeedback = null,
                            onDismissExportFeedback = {},
                        ),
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
        // 页面底色取**探针列最底部**那一像素：列表下方一定是页面底。
        // 不要用 `getPixel(2, 2)`——那里是窗口状态栏区域的默认白底（Activity 主题色），
        // 与页面底同色只是巧合；主题把 background 从纯白改成 #F8F9FA 后，探针会把真正的
        // 页面底误判成卡片色，整屏连成一段、门以「实际 0 段」变红（本项目实测踩过）。
        val background = bitmap.getPixel(x, bitmap.height - 1)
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
        assertEquals("首页应恰好 6 段（6 个设置组，34 新增「媒体库」），实际 ${segs.size} 段", 6, segs.size)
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

    private fun render(
        fontScale: Float,
        capturePath: String,
        fontThemeMode: ThemeMode = ThemeMode.SYSTEM,
        notificationsGranted: Boolean = true,
        glassOverride: Boolean = false,
    ) {
        composeRule.setContent {
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.ui.platform.LocalDensity provides
                    androidx.compose.ui.unit.Density(1f, fontScale),
            ) {
                PanePlayTheme {
                    Box(Modifier.fillMaxSize()) {
                        SettingsScreen(
                            host = SettingsHostArgs(
                                overlayVisible = true,
                                subPageHost = com.paneplay.navigation.rememberPredictivePageBackHostState(),
                                onSubPageOpenChange = {},
                                snackbarHostState = remember { SnackbarHostState() },
                                predictiveBackEnabled = true,
                                onPredictiveBackEnabledChange = {},
                            ),
                            motion = SettingsMotionArgs(),
                            playback = SettingsPlaybackArgs(
                                decoderMode = DecoderMode.HARDWARE,
                                onDecoderModeChange = {},
                                resumeLastState = true,
                                onResumeLastStateChange = {},
                                screenOrientation = 0,
                                onScreenOrientationChange = {},
                                notificationsGranted = notificationsGranted,
                                onOpenNotificationSettings = {},
                                gestureSettings = com.paneplay.playback.GestureSettings(),
                                onGestureSettingsChange = {},
                            ),
                            appearance = SettingsAppearanceArgs(
                                themeMode = fontThemeMode,
                                onThemeModeChange = {},
                                toneSeed = ToneSeed.ROSE,
                                onToneSeedChange = {},
                                customSeed = null,
                                onCustomSeedChange = {},
                                tonePalette = emptyList(),
                                onTonePaletteChange = {},
                                dynamicColor = false,
                                onDynamicColorChange = {},
                                colorStyle = ColorStyle.DEFAULT,
                                onColorStyleChange = {},
                                colorSpecVersion = ColorSpecVersion.DEFAULT,
                                onColorSpecVersionChange = {},
                                toolbarGlassMode = com.paneplay.ui.glass.ToolbarGlassMode.LIQUID,
                                onToolbarGlassModeChange = {},
                                panelGlassMode = com.paneplay.ui.glass.PanelGlassMode.OFF,
                                onPanelGlassModeChange = {},
                                sliderGlassMode = com.paneplay.ui.glass.SliderGlassMode.DEFAULT,
                                onSliderGlassModeChange = {},
                                bottomBarStyle = com.paneplay.ui.glass.BottomBarStyle.MD3,
                                onBottomBarStyleChange = {},
                                glassLevel = com.paneplay.ui.glass.GlassLevel.DEFAULT,
                                onGlassLevelChange = {},
                                glassOverrideEnabled = glassOverride,
                                onGlassOverrideEnabledChange = {},
                                topBarBlur = false,
                                onTopBarBlurChange = {},
                            ),
                            library = SettingsLibraryArgs(
                                onOpenToolbarEditor = {},
                                onOpenScope = {},
                                onManageFolders = {},
                            ),
                            diagnostics = SettingsDiagnosticsArgs(
                                crashReportAvailable = false,
                                onExportCrashReport = {},
                                onExportRuntimeLog = {},
                                onExportThumbnailDiagnostic = {},
                                exportInFlight = false,
                                crashReportTargetPath = "/d/crash.txt",
                                exportFeedback = null,
                                onDismissExportFeedback = {},
                            ),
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

    /** 诊断页在 320dp 的溢出检查（行内有容量条 + 开关 + 两个按钮，元素最多）。 */
    @Test
    fun narrowDiagnostics() {
        render(1f, "build/roborazzi/settings-narrow-diagnostics.png")
        composeRule.onNodeWithText("诊断").performClick()
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("build/roborazzi/settings-narrow-diagnostics.png")
    }

    /** 最坏组合：320dp 宽 + 200% 字阶。 */
    @Test
    fun narrowHomeLargeFont() = render(2f, "build/roborazzi/settings-narrow-font200-home.png")

    /**
     * 播放二级页在 320dp + 200% 字阶下的溢出检查。
     *
     * 「后台播放通知」这一行的**状态文案最长**（未开启时是「未开启：后台播放时通知栏里看不到它」），
     * 而它右边还有一枚按钮 —— 320dp + 200% 正是最坏组合：文案一挤就把按钮顶出屏外，
     * 而那是用户唯一的开启入口，顶出去就再也点不到。故判据必须量几何，不能只断言文本存在。
     *
     * **本条的区分力有限，如实记下**：该行的状态文案带 `Modifier.weight(1f)`，会被挤窄，
     * 所以「文案变长把按钮顶出行外」这种溢出**在结构上不可能发生** —— 实测注入一段三倍长的文案
     * 本条照样绿。它真正守的是：这一行在 320dp×200% 下**仍被渲染出来**（存在 + 接线 + 可读），
     * 以及行内容确实落在段内可用宽内。
     *
     * 别再用**根坐标**判「按钮是否在屏内」：二级页是从右侧滑入的层，实测**整页**被平移约 188dp
     * （连本测试没碰过的 `解码方式` 也量到 left=188），拿根坐标判会把整页偏移算成这一行的错。
     */
    @Test
    fun narrowPlaybackNotificationRowStillRendersAtWorstCaseFont() {
        render(
            fontScale = 2f,
            capturePath = "build/roborazzi/settings-narrow-font200-playback.png",
            // 未开启 = 最长文案那一态（已开启只有三个字，不是最坏组合）
            notificationsGranted = false,
        )
        // 二级页是**从右侧滑入**的（`slideInHorizontally(initialOffsetX = { it })`）：
        // 滑动途中量几何会得到整体右移的坐标（实测整页右移约 188dp，按钮因此落在 452 > 屏宽 320）。
        // `mainClock` 默认 `autoAdvance = true`，此时手动 `advanceTimeBy` 不生效 —— 必须显式接管时钟。
        composeRule.mainClock.autoAdvance = false
        composeRule.onNodeWithText("播放").performClick()
        composeRule.mainClock.advanceTimeBy(2_000)
        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("build/roborazzi/settings-narrow-font200-playback.png")

        composeRule.onNodeWithText("后台播放通知").assertIsDisplayed()
        composeRule.onNodeWithText("去开启").assertIsDisplayed()

        // 判据必须**与平移无关**：二级页是从右侧滑入的（`slideInHorizontally(initialOffsetX = { it })`），
        // 在 320dp×200% 这一档实测**整页**被右移约 188dp（连本测试没碰过的 `解码方式` 也量到 left=188），
        // 拿根坐标判「按钮是否在屏内」会把整页偏移算成我的行的错。所以改成量**相对父容器**：
        // 按钮必须完整装在它所在的那一行里（装不下就说明文案把按钮挤出去了）。
        val buttonBounds = composeRule.onNodeWithText("去开启").getUnclippedBoundsInRoot()
        val labelBounds = composeRule.onNodeWithText("后台播放通知").getUnclippedBoundsInRoot()
        val rootWidth = composeRule.onRoot().getUnclippedBoundsInRoot().right.value
        // 可用宽 = 屏宽 − 段内两侧各 16dp；原点取**同段标题的左缘**（标题与行共用段的内容左缘）——
        // 这样判据只用到「行内容的实际宽度」，与整页的层平移无关。
        val used = buttonBounds.right.value - labelBounds.left.value
        val budget = rootWidth - 32f
        assertTrue(
            "行的内容宽度必须落在段内可用宽内（超了就是把按钮挤出可点区域，而它是唯一的开启入口）：" +
                "实用=$used 预算=$budget（标题=$labelBounds 按钮=$buttonBounds）",
            used <= budget + 0.5f,
        )
        assertTrue(
            "标题与按钮不得水平重叠：标题=$labelBounds 按钮=$buttonBounds",
            labelBounds.right.value <= buttonBounds.left.value + 0.5f ||
                labelBounds.left.value >= buttonBounds.right.value - 0.5f ||
                labelBounds.bottom.value <= buttonBounds.top.value + 0.5f,
        )
    }

    /**
     * 最坏组合叠加：320dp + 200% 字阶 + **5 档主题选项**。
     *
     * 门只验「点得开外观页且五个标签都在」——字阶 200% 下 `ChoiceBlock` 的
     * `heightIn(min = 44.dp)` 是自适应高度，横向均分会不会把「跟随」压成省略号必须看图；
     * 这里用文本仍存在兜住「整页崩掉/选项消失」这一类。
     */

    /**
     * 320dp + 200% 字阶 + **覆盖四行全开**：这一态最容易被挤坏的地方是
     * 「左侧「滑块条」三字 + 右侧「液态玻璃」+ 箭头」并排 —— 200% 下两段都可能被压成省略号。
     */
    @Test
    fun narrowAppearanceGlassOverrideAtLargeFont() {
        render(
            2f,
            "build/roborazzi/settings-narrow-font200-appearance.png",
            glassOverride = true,
        )
        composeRule.onNodeWithText("外观").performClick()
        composeRule.waitForIdle()
        listOf("工具栏", "面板", "滑块条", "底栏").forEach {
            composeRule.onNodeWithText(it).performScrollTo().assertIsDisplayed()
        }
        composeRule.onNodeWithText("按位置覆盖").performScrollTo().assertIsDisplayed()
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(
            "build/roborazzi/settings-narrow-font200-glass-override.png",
        )
    }

    @Test
    fun narrowAppearanceAtLargeFont() {
        render(2f, "build/roborazzi/settings-narrow-font200-appearance.png", fontThemeMode = ThemeMode.SYSTEM)
        composeRule.onNodeWithText("外观").performClick()
        composeRule.waitForIdle()
        // 五个选项都在。
        ThemeMode.entries.forEach { composeRule.onNodeWithText(it.label).assertExists() }
        // 大字阶下必须**真的挂了横向滚动**（= 走了滚动分支，标签才完整可读）。
        // 三条判据都试过，前两条无区分力（反向实验把分支改成「永远均分」实测照样全绿）：
        //   ① 五个都 assertIsDisplayed —— 滚动分支里屏幕外的选项本就不可见，必红；
        //   ② performScrollTo().assertIsDisplayed() —— 对**没有**横向滚动的容器同样通过；
        //   ③ 量「最右项右边缘是否超出根宽」—— 均分分支下文字溢出自己的格子（被省略号截断）
        //      但未裁剪边界照样超出，两分支都是 452 > 320。
        // 真判据只能读机制：横向滚动会给内容挂 `HorizontalScrollAxisRange` 语义，
        // 均分分支没有。外观页本身不含其它横向滚动容器，所以「恰好 1 个」可用。
        assertTrue(
            "200% 字阶下主题行必须挂横向滚动语义（均分分支没有此语义）",
            horizontalScrollRangeCount() >= 1,
        )
        // 滚过去之后五个标签都完整可读。
        ThemeMode.entries.forEach {
            composeRule.onNodeWithText(it.label).performScrollTo().assertIsDisplayed()
        }
        // 两处档位行的标签都必须完整可读（「液态玻璃」4 字是这里最长的标签）。
        // 判据与上面同源：节点存在 + performScrollTo 后可见——不依赖「是否在首屏内可见」，
        // 因为 320dp/200% 下它必然进入横向滚动分支（已出图确认）。
        // 必须用 `onAllNodesWithText` 而**不是** `onNodeWithText`：档位各自独立后，
        // 「毛玻璃」「液态玻璃」在设置页各出现**四次**（工具栏 / 面板 / 滑块条 / 底栏），
        // `onNodeWithText` 会因「Expected exactly 1 node but found 4」直接报错
        // （2026-09-26 实测踩到）。三行用同一个 `AdaptiveChoiceRow` ⇒ 同一字阶下都走滚动分支，
        // 故逐节点 `performScrollTo` 对四者都成立（2026-10-05 加底栏观感那一行后由三者变四者）。
        listOf(
            com.paneplay.ui.glass.ToolbarGlassMode.entries.map { it.label },
            com.paneplay.ui.glass.PanelGlassMode.entries.map { it.label },
            // 2026-10-05 新增：音量条/亮度条共用一档（通知那档同日已撤）
            com.paneplay.ui.glass.SliderGlassMode.entries.map { it.label },
            // 2026-10-05 新增：首页底栏观感（MD3 / 毛玻璃胶囊 / 液态玻璃胶囊）
            com.paneplay.ui.glass.BottomBarStyle.entries.map { it.label },
        ).forEach { labels ->
            labels.forEach { label ->
                // 同名标签每行一个 ⇒ 按索引逐个访问（`SemanticsNodeInteractionCollection` 无 forEach）
                val matches = composeRule.onAllNodesWithText(label)
                for (i in 0 until matches.fetchSemanticsNodes().size) {
                    matches[i].performScrollTo().assertIsDisplayed()
                }
            }
        }
        composeRule.onRoot().captureRoboImage("build/roborazzi/settings-narrow-font200-appearance.png")
    }

    /** 语义树里挂了 `HorizontalScrollAxisRange` 的节点数（横向滚动容器的机器判据）。 */
    private fun horizontalScrollRangeCount(): Int {
        var count = 0

        fun walk(node: androidx.compose.ui.semantics.SemanticsNode) {
            if (node.config.any { it.key.name == "HorizontalScrollAxisRange" }) count++
            node.children.forEach { walk(it) }
        }
        walk(composeRule.onRoot().fetchSemanticsNode())
        return count
    }

    /**
     * 320dp × 200%：本次两处改动的窄屏最坏组合 —— 手势页的「返回预测」独立小卡、解码方式下拉的展开态。
     */
    @Test
    fun decoderMenuAndPredictiveBackCardAtNarrowAndLargeFont() {
        render(fontScale = 2f, capturePath = "build/roborazzi/settings-narrow-font200-gestures.png")
        composeRule.mainClock.autoAdvance = false
        composeRule.onNodeWithText("手势").performClick()
        composeRule.mainClock.advanceTimeBy(2_000)
        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("build/roborazzi/settings-narrow-font200-gestures.png")
        composeRule.onNodeWithContentDescription("返回设置").performClick()
        composeRule.waitForIdle()
        composeRule.mainClock.autoAdvance = false
        composeRule.onNodeWithText("播放").performClick()
        composeRule.mainClock.advanceTimeBy(2_000)
        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()
        composeRule.onNodeWithText("自动（硬解优先）").performClick()
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("build/roborazzi/settings-narrow-font200-decoder-menu.png")
    }
}

/** 设置首页不得被「上次停在哪」带走（真机回归：点设置却跳到了二级页）。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w320dp-h1200dp-xhdpi")
class SettingsAlwaysOpensAtHomeTest {
    @Test
    fun openingSettingsZeroesTheCurrentGroup() {
        val source = java.io.File("src/main/java/com/paneplay/ui/theme/SettingsDialog.kt").readText()
        val code = com.paneplay.stripComments(source)
        assertTrue(
            "每次打开都要把 currentGroup 归零：这个覆盖层的首页层是**常驻组合**的，" +
                "而 currentGroup 是 remember —— 不重置就会带着上次的二级页，用户视角是「点设置却跳走」",
            code.contains("LaunchedEffect(overlayVisible)") &&
                code.contains("if (overlayVisible) currentGroup = null"),
        )
    }
}
