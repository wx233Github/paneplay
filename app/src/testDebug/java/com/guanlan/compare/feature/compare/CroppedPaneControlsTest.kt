package com.guanlan.compare.feature.compare

import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import com.guanlan.compare.analysis.SeekPreviewFrame
import com.guanlan.compare.analysis.SeekPreviewFrames
import com.guanlan.compare.media.VideoMetadata
import com.guanlan.compare.playback.GestureSettings
import com.guanlan.compare.playback.SourceRole
import com.guanlan.compare.ui.theme.VideoCompareTheme
import java.lang.reflect.Proxy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 裁剪/整帧路径的**控件档位与摆位**门（用户 2026-10-04 拍板）。
 *
 * 口径：**手机上切片/横屏整帧只显示「进度条 + 播放键」**（其余控件在该档不出现）；
 * **平板/大屏照常**（倍速/时间/静音/进退都在）。两条走的是同一渲染分支，只差 `isPhone`
 * （`smallestScreenWidthDp < 600`），故平板那条同时是否定判据的区分力对照——若控件压根画不出来，
 * 它会红。
 *
 * **摆位也进门**：控制条必须落在该格**下方**（必须比中心播放键更靠下）。曾经的真实缺陷是
 * `PaneControlBar` 声明了 `modifier` 却没用它 ⇒ 调用方给的 `align(BottomCenter)` 从未生效，
 * 控制条被当第一个子节点顶到格顶（真机截图一眼可见）。只判「控件在不在」的门抓不到这类摆位回归。
 *
 * 走真实 [SharedComparisonSurface]（线上那条渲染路径），不手搭镜像装置。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
@UnstableApi
class CroppedPaneControlsTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val toggledPlays = mutableListOf<String>()

    private fun fakePlayer(): Player = Proxy.newProxyInstance(
        Player::class.java.classLoader,
        arrayOf(Player::class.java),
    ) { proxy, method, args ->
        when (method.name) {
            "equals" -> proxy === args?.getOrNull(0)
            "hashCode" -> System.identityHashCode(proxy)
            "toString" -> "FakePlayer@${Integer.toHexString(System.identityHashCode(proxy))}"
        }
        if (method.name == "getApplicationLooper") return@newProxyInstance android.os.Looper.getMainLooper()
        when (method.returnType) {
            Boolean::class.javaPrimitiveType -> false
            Int::class.javaPrimitiveType -> 0
            Long::class.javaPrimitiveType -> 0L
            Float::class.javaPrimitiveType -> 0f
            else -> null
        }
    } as Player

    private fun videos(): List<CompareVideo> = listOf(0, 1).map { index ->
        CompareVideo(
            id = "video-$index",
            uri = Uri.parse("content://fake/v$index.mp4"),
            player = fakePlayer(),
            isReference = index == 0,
            metadata = VideoMetadata(
                width = 1920,
                height = 1080,
                mimeType = "video/avc",
                codecString = "avc1.640028",
                frameRate = 30f,
                displayName = "sample-$index.mp4",
                bitrateBps = 8_000_000L,
            ),
            role = if (index == 0) SourceRole.REF else SourceRole.UNASSIGNED,
        )
    }

    @Composable
    private fun Surface(
        mode: ComparisonDisplayMode = ComparisonDisplayMode.SAME_CANVAS,
        isPlayingProvider: () -> Boolean = { false },
        controlsOverride: PerVideoControls? = null,
    ) {
        VideoCompareTheme {
            Box(Modifier.fillMaxSize()) {
                SharedComparisonSurface(
                    videos = videos(),
                    isSeeking = false,
                    displayMode = mode,
                    inspectionMode = null,
                    overlayOpacity = 50L,
                    blinkIntervalMs = 500L,
                    isVideoOverlayEnabled = true,
                    performanceOverlayEnabled = true,
                    performanceStates = emptyMap(),
                    readyStates = emptyMap(),
                    playbackTelemetry = emptyMap(),
                    syncTelemetry = emptyMap(),
                    blockedStates = emptyMap(),
                    offsetsMs = emptyMap(),
                    onReferenceSourceChange = {},
                    onRoleChange = { _, _ -> },
                    onOffsetChange = { _, _ -> },
                    analysisTargetSource = null,
                    controls = controlsOverride ?: testControls(
                        isSourcePlaying = { isPlayingProvider() },
                        onToggleSourcePlay = { id -> toggledPlays += id },
                    ),
                    gestures = GestureSettings(),
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT,
                )
            }
        }
    }

    private fun hasText(text: String): Boolean =
        composeRule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()

    private fun hasIcon(description: String): Boolean =
        composeRule.onAllNodesWithContentDescription(description, substring = true)
            .fetchSemanticsNodes().isNotEmpty()

    private fun centerY(description: String): Float =
        composeRule.onAllNodesWithContentDescription(description, substring = true).onFirst()
            .fetchSemanticsNode().boundsInRoot.center.y

    /** 点选某一格（控制层是「点选该格才出现」）：点位取标识行正下方，稳在同一格内。 */
    /**
     * 点选某一格。
     *
     * 单击要**推进虚拟时钟**才生效：格子里同时挂了 `onTap` 与 `onDoubleTap`（用户 2026-11-08
     * 定「甲」），`detectTapGestures` 必须等双击窗口过去才回调 `onTap`；只 `waitForIdle`
     * 不会推进那段计时，现象是「点了没反应」（所有裁剪档用例一起红）。
     */
    private fun tapZone() {
        val row = composeRule.onAllNodesWithText("1920×1080", substring = true).onFirst()
            .fetchSemanticsNode().boundsInRoot
        composeRule.onRoot().performTouchInput { click(Offset(row.center.x, row.bottom + 60f)) }
        composeRule.mainClock.advanceTimeBy(1_000L)
        composeRule.waitForIdle()
    }

    // ── 手机档：只留「进度条 + 播放键」 ────────────────────────────────────────
    @Test
    fun phoneZoneKeepsOnlyProgressBarAndPlayKey() {
        composeRule.setContent { Surface() }
        composeRule.waitForIdle()
        tapZone()
        assertTrue("手机档必须有播放键", hasIcon("播放"))
        assertTrue("手机档进度条必须带时间码（用户 2026-10-04：进度条把时间也加上）", hasText("--:--"))
        assertFalse("手机档不应有倍速读数（只留进度条+播放键）", hasText("1.0x"))
        assertFalse("手机档不应有静音键", hasIcon("静音"))
        assertFalse("手机档不应有两侧进退", hasIcon("前进") || hasIcon("后退"))
        assertFalse("手机档不应有「更多设置」⋮", hasIcon("更多"))
        assertFalse("手机档不应有「倍速播放中」徽章类残留", hasText("倍速播放中"))
    }

    /** 横屏整帧与切片同一档（同一分支、同一 isPhone 判据）。 */
    @Test
    @Config(sdk = [34], qualifiers = "w844dp-h390dp-xhdpi")
    fun landscapeFullFramePhoneZoneAlsoKeepsOnlyProgressAndPlay() {
        composeRule.setContent { Surface(mode = ComparisonDisplayMode.SAME_CANVAS_FULL) }
        composeRule.waitForIdle()
        tapZone()
        assertTrue("横屏整帧手机档必须有播放键", hasIcon("播放"))
        assertFalse("横屏整帧手机档不应有倍速读数", hasText("1.0x"))
        assertFalse("横屏整帧手机档不应有「更多设置」⋮", hasIcon("更多"))
    }

    // ── 平板档：控件齐全 + 摆位（控制条必须在中心键下方） ──────────────────────
    @Test
    @Config(sdk = [34], qualifiers = "w800dp-h1280dp-xhdpi")
    fun tabletZoneKeepsFullControlsWithBarBelowTheBadge() {
        composeRule.setContent { Surface() }
        composeRule.waitForIdle()
        tapZone()
        assertTrue("平板档应保留倍速读数", hasText("1.0x"))
        assertTrue("平板档应保留静音键", hasIcon("静音"))
        assertTrue("平板档应保留「更多设置」⋮", hasIcon("更多"))
        assertTrue("平板档应保留两侧进退（变体 4：它们在控制条上）", hasIcon("前进") && hasIcon("后退"))
        // 摆位：标识行在格顶、控制条在格底 ⇒ 控制条 y 必须明显大于标识 y（原先 align 失效时控制条顶到格顶，两者几乎同高）
        val barY = composeRule.onAllNodesWithText("1.0x", substring = true).onFirst()
            .fetchSemanticsNode().boundsInRoot.center.y
        val badgeY = composeRule.onAllNodesWithText("1920×1080", substring = true).onFirst()
            .fetchSemanticsNode().boundsInRoot.center.y
        assertTrue(
            "控制条必须落在该格下方；实测控制条 y=$barY、标识 y=$badgeY" +
                " —— 若两者接近说明 align(BottomCenter) 没生效、控制条顶到了格顶",
            barY > badgeY + 100f,
        )
        // 变体 4：播放/后退/前进已移到控制条上，画面中央不得再有第二份（真机报障前实测节点数 2）
        assertEquals(
            "非手机档的画面中央键应下线：播放键只应有一处（控制条上）",
            1,
            composeRule.onAllNodesWithContentDescription("播放", substring = true).fetchSemanticsNodes().size,
        )
    }

    // ── 播放态与交互（查「播放键不变化」「播放不自动隐藏」两条真机报障） ────────
    @Test
    fun playingStateShowsPauseIconOnCroppedPlayKey() {
        composeRule.setContent { Surface(isPlayingProvider = { true }) }
        composeRule.waitForIdle()
        tapZone()
        assertTrue("该路在播时，裁剪格的播放键必须显示「暂停」", hasIcon("暂停"))
        assertFalse("该路在播时不应再显示「播放」", hasIcon("播放"))
    }

    /** 真源是**普通字段**（不是 Compose state）：宿主参数一个都没变，只有轮询能发现播放态变了。 */
    private var plainPlaying = false

    @Test
    fun croppedPlayIconFollowsPlaybackStateWithoutRecomposition() {
        plainPlaying = false
        composeRule.setContent { Surface(isPlayingProvider = { plainPlaying }) }
        composeRule.waitForIdle()
        tapZone()
        assertTrue("初始应为「播放」", hasIcon("播放"))
        plainPlaying = true // 只改这个纯字段：不触发任何重组，模拟 coordinator 查询
        composeRule.mainClock.autoAdvance = false
        composeRule.mainClock.advanceTimeBy(1_200L)
        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()
        assertTrue(
            "宿主不重组时播放键也必须自己跟上播放态（真机报障：工具条已是暂停、格内仍是播放）",
            hasIcon("暂停"),
        )
    }

    /** 音量条门：裁剪档也必须浮出音量条（此前只在逐路渲染 → 竖屏整帧长按静音键没反应）。 */
    @Test
    fun volumePopoverShowsInCroppedZoneWhenOpen() {
        composeRule.setContent {
            Surface(controlsOverride = testControls(sourceVolumeOpenFor = "video-0"))
        }
        composeRule.waitForIdle()
        assertTrue(
            "音量条打开时，裁剪档必须浮出音量条（含百分比读数）",
            hasText("100%"),
        )
    }

    @Test
    fun volumePopoverHiddenWhenNotOpenInCroppedZone() {
        composeRule.setContent { Surface() }
        composeRule.waitForIdle()
        assertFalse("未打开音量条时不该显示它", hasText("100%"))
    }

    /** 预览帧门：拖动进度条时必须浮出预览帧浮层（此前裁剪档只请求、没有渲染）。 */
    @Test
    fun seekPreviewPopupShowsWhenPreviewFrameAvailable() {
        val bitmap = android.graphics.Bitmap.createBitmap(4, 4, android.graphics.Bitmap.Config.ARGB_8888)
        val frames = SeekPreviewFrames(listOf(SeekPreviewFrame("k", "视频 1", bitmap)))
        composeRule.setContent {
            Surface(
                controlsOverride = testControls(
                    sourceSeekPreviewFor = "video-0",
                    sourceSeekPreview = frames,
                ),
            )
        }
        composeRule.waitForIdle()
        // 前置：正在拖动 ⇒ 该格控制条必然可见；控制条可见才有轨道矩形，浮层才有定位依据
        tapZone()
        assertTrue("有预览帧时必须浮出预览浮层", hasIcon("预览帧"))
    }

    @Test
    fun tappingCroppedPlayKeyTogglesThatSourcePlayback() {
        toggledPlays.clear()
        composeRule.setContent { Surface() }
        composeRule.waitForIdle()
        tapZone()
        composeRule.onAllNodesWithContentDescription("播放", substring = true).onFirst().performClick()
        composeRule.waitForIdle()
        assertTrue(
            "点裁剪格的播放键必须切该路播放（实测回调 0 次）",
            toggledPlays.isNotEmpty(),
        )
    }

    @Test
    fun croppedControlsAutoHideThreeSecondsAfterPlaybackStarts() {
        composeRule.setContent { Surface(isPlayingProvider = { true }) }
        composeRule.waitForIdle()
        tapZone()
        assertTrue("起播后控制层应还在（3 秒还没到）", hasIcon("暂停"))
        composeRule.mainClock.autoAdvance = false
        composeRule.mainClock.advanceTimeBy(4_000L)
        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()
        assertFalse("起播 3 秒后控制层必须自动收起（真机报障：一直不隐藏）", hasIcon("暂停"))
    }
}
