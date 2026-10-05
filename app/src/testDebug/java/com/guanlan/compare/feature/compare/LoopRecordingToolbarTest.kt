package com.guanlan.compare.feature.compare

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import androidx.media3.common.util.UnstableApi
import com.guanlan.compare.ui.theme.VideoCompareTheme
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
 * 区间录制三键（A / X / B）的行为门。
 *
 * 为什么必须有这一层：源码扫描只能证明「参数传了、if 写了」，证不了
 * 「录制态下**真的**是 A/X/B 在屏幕上、而且真的**不是**滑动区的 8 个功能项」。
 * 后者正是本次改造的实质（接管而非并存），必须用真实组合断言。
 *
 * 三组判据都做双向：
 *  1. 录制态 → A/X/B 在、滑动项不在；非录制态 → 反过来
 *  2. X 的两态：A+B 有效 → 显示打勾；否则 → 显示取消（两颗图标互斥）
 *  3. 点击真的调到回调（不是"画了个按钮"）
 *
 * 跑法（**debug 变体**，quick 没有 ui-test-manifest 的 ComponentActivity）：
 * `./gradlew testDebugUnitTest --tests "*LoopRecordingToolbarTest*"`
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
@UnstableApi
class LoopRecordingToolbarTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private var startCalls = 0
    private var endCalls = 0
    private var commitCalls = 0

    @Composable
    private fun toolbar(
        phase: LoopRecordingPhase,
        draftStartMs: Long = -1L,
        draftEndMs: Long = -1L,
    ) {
        WorkspaceToolbar(
            openSliderPopover = null,
            onSliderPopoverToggle = { _, _, _ -> },
            vertical = false,
            displayMode = ComparisonDisplayMode.SPLIT,
            onDisplayModeChange = {},
            anySourcePlaying = false,
            allEnded = false,
            toolbarConfig = ToolbarConfig.DEFAULT,
            onPlayPause = {},
            allSourcesAsync = false,
            onScopeChange = {},
            onSyncRestore = {},
            autoReplay = false,
            onAutoReplayChange = {},
            audioVolumePercent = 80L,
            onAudioVolumeChange = {},
            isMuted = false,
            onMuteChange = {},
            onToggleScreenOrientation = {},
            controls = testControls(
                loopRecordPhase = phase,
                loopDraftStartMs = draftStartMs,
                loopDraftEndMs = draftEndMs,
            ),
            hScroll = rememberScrollState(),
            vScroll = rememberScrollState(),
            onOpenControl = {},
            onOpenInspect = {},
            onOpenSettings = {},
            loopRecordPhase = phase,
            loopDraftStartMs = draftStartMs,
            loopDraftEndMs = draftEndMs,
            onLoopRecordStart = { startCalls++ },
            onLoopRecordEnd = { endCalls++ },
            onLoopRecordCommit = { commitCalls++ },
        )
    }

    // ── 接管：三键在、滑动项不在（双向） ────────────────────────────────────

    /**
     * 滑动区的代表项：「控制面板」（Tune 图标，`ToolbarItem.CONTROL`）。
     * 它是默认配置里**必然出现**的一项，且 contentDescription 唯一。
     */
    private val scrollItemDescription = "打开控制面板"

    @Test
    fun recordingPhaseShowsThreeKeysAndHidesScrollItems() {
        composeRule.setContent { VideoCompareTheme { Box(Modifier.fillMaxSize()) { toolbar(LoopRecordingPhase.RECORDING) } } }

        composeRule.onNodeWithText("A").assertExists()
        composeRule.onNodeWithText("B").assertExists()
        // X 不显示文字（它是打勾/叉图标），只能按 contentDescription 找
        composeRule.onNodeWithContentDescription("取消录制").assertExists()
        composeRule.onNodeWithContentDescription(scrollItemDescription)
            .assertDoesNotExist()
    }

    @Test
    fun idlePhaseShowsScrollItemsAndHidesThreeKeys() {
        composeRule.setContent { VideoCompareTheme { Box(Modifier.fillMaxSize()) { toolbar(LoopRecordingPhase.IDLE) } } }

        composeRule.onNodeWithContentDescription(scrollItemDescription).assertExists()
        composeRule.onNodeWithText("A").assertDoesNotExist()
        composeRule.onNodeWithText("B").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("取消录制").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("确认区间并开始循环").assertDoesNotExist()
    }

    /**
     * 离场相位（EXITING）**不能把三键区从组合里摘掉**——这正是「点击确认后动画离场」
     * 能播完的前提；摘掉就会在点 X 那一刻瞬间消失。
     *
     * ⚠ 这里断言的是**结构归属**（`recordSession` 判据本身的语义），不是"动画中途三键还在屏幕上"：
     * Robolectric 会自动推进动画时钟，`runOnIdle` 之后退出动画往往已跑完（本门首版就错在
     * 用屏幕存在性去测一个测试环境里跑不住的时序）。
     * 时序的正反两态由 [LoopRecordingPolicyTest.exitingPhaseDistinguishesTheTwoPredicates]
     * 与 [LoopRecordingWiringTest] 的源码门共同把守。
     */
    @Test
    fun exitingPhaseKeepsKeysInComposition() {
        assertTrue(
            "EXITING 必须仍判定为会话进行中（三键留在组合里，退出动画才播得完）",
            LoopRecordingPolicy.isSessionActive(LoopRecordingPhase.EXITING),
        )
        // 与"交互已关"配对：留在组合 ≠ 还能再点（否则离场期会重复提交）
        assertFalse(
            "EXITING 必须已不可交互",
            LoopRecordingPolicy.isInteractive(LoopRecordingPhase.EXITING),
        )
    }

    // ── X 的两态（打勾 / 取消） ─────────────────────────────────────────────

    @Test
    fun xShowsCheckWhenBothEndpointsAreValid() {
        composeRule.setContent {
            VideoCompareTheme {
                Box(Modifier.fillMaxSize()) { toolbar(LoopRecordingPhase.RECORDING, 1_000L, 5_000L) }
            }
        }
        composeRule.onNodeWithContentDescription("确认区间并开始循环").assertExists()
        composeRule.onNodeWithContentDescription("取消录制").assertDoesNotExist()
    }

    @Test
    fun xShowsCloseWhenRangeIsIncomplete() {
        // A 已打、B 未打
        composeRule.setContent {
            VideoCompareTheme {
                Box(Modifier.fillMaxSize()) { toolbar(LoopRecordingPhase.RECORDING, 1_000L, -1L) }
            }
        }
        composeRule.onNodeWithContentDescription("取消录制").assertExists()
        composeRule.onNodeWithContentDescription("确认区间并开始循环").assertDoesNotExist()
    }

    @Test
    fun xShowsCloseWhenEndIsNotAfterStart() {
        composeRule.setContent {
            VideoCompareTheme {
                Box(Modifier.fillMaxSize()) { toolbar(LoopRecordingPhase.RECORDING, 5_000L, 5_000L) }
            }
        }
        composeRule.onNodeWithContentDescription("取消录制").assertExists()
    }

    // ── B 键可用性 ──────────────────────────────────────────────────────────

    @Test
    fun bIsDisabledUntilStartIsMarked() {
        composeRule.setContent {
            VideoCompareTheme {
                Box(Modifier.fillMaxSize()) { toolbar(LoopRecordingPhase.RECORDING, -1L, -1L) }
            }
        }
        composeRule.onNodeWithText("B").assertExists()
        composeRule.onNodeWithContentDescription("把当前位置设为区间终点").performClick()
        assertEquals("起点未打时点 B 不得触发回调（disabled）", 0, endCalls)
    }

    @Test
    fun bFiresOnceWhenStartIsMarked() {
        composeRule.setContent {
            VideoCompareTheme {
                Box(Modifier.fillMaxSize()) { toolbar(LoopRecordingPhase.RECORDING, 1_000L, -1L) }
            }
        }
        composeRule.onNodeWithContentDescription("把当前位置设为区间终点").performClick()
        assertEquals(1, endCalls)
    }

    // ── 点击真的调到回调 ────────────────────────────────────────────────────

    @Test
    fun tappingAFiresStartOnce() {
        composeRule.setContent {
            VideoCompareTheme {
                Box(Modifier.fillMaxSize()) { toolbar(LoopRecordingPhase.RECORDING) }
            }
        }
        composeRule.onNodeWithContentDescription("把当前位置设为区间起点").performClick()
        assertEquals(1, startCalls)
    }

    @Test
    fun tappingXFiresCommitOnce() {
        composeRule.setContent {
            VideoCompareTheme {
                Box(Modifier.fillMaxSize()) { toolbar(LoopRecordingPhase.RECORDING, 1_000L, 5_000L) }
            }
        }
        composeRule.onNodeWithContentDescription("确认区间并开始循环").performClick()
        assertEquals(1, commitCalls)
    }

    /**
     * 三键必须**彼此分散**、按 A→X→B 排开，而不是叠在一起。
     * 用横坐标严格递增来判：叠在一起或顺序反了都会让"先点 A 再点 B"这个流程读不通。
     */
    @Test
    fun threeKeysAreLaidOutInOrderWithoutOverlap() {
        composeRule.setContent {
            VideoCompareTheme {
                // 必须给有效草稿：否则 X 落在"取消"态、找的是打勾的语义描述（门首版即错在此）
                Box(Modifier.fillMaxSize()) { toolbar(LoopRecordingPhase.RECORDING, 1_000L, 5_000L) }
            }
        }
        val a = composeRule.onNodeWithContentDescription("把当前位置设为区间起点")
            .fetchSemanticsNode().boundsInRoot
        val x = composeRule.onNodeWithContentDescription("确认区间并开始循环")
            .fetchSemanticsNode().boundsInRoot
        val b = composeRule.onNodeWithContentDescription("把当前位置设为区间终点")
            .fetchSemanticsNode().boundsInRoot
        assertTrue("A 必须在 X 左侧：A.left=${a.left} X.left=${x.left}", a.left < x.left)
        assertTrue("X 必须在 B 左侧：X.left=${x.left} B.left=${b.left}", x.left < b.left)
    }

    // ── 离线出图（本机无设备时的视觉通道） ──────────────────────────────────

    /**
     * 录制三键的离线出图（真机到不了时唯一能看到观感的手段）。
     *
     * 三个时刻各出一张：X 取消态（只有 A）、X 打勾态（A+B 齐备）、离场中。
     * 出图在 `app/build/roborazzi/loop-record-*.png`。
     */
    @Test
    fun renderRecordKeys() {
        val phase = mutableStateOf(LoopRecordingPhase.RECORDING)
        val start = mutableStateOf(-1L)
        val end = mutableStateOf(-1L)
        composeRule.setContent {
            VideoCompareTheme {
                Box(Modifier.fillMaxSize()) {
                    toolbar(phase.value, start.value, end.value)
                }
            }
        }
        composeRule.onRoot().captureRoboImage("build/roborazzi/loop-record-idle-x.png")

        // A 已打、B 未打 → X 是叉
        composeRule.runOnIdle { start.value = 12_000L }
        composeRule.onRoot().captureRoboImage("build/roborazzi/loop-record-a-only.png")

        // A+B 齐备 → X 变打勾
        composeRule.runOnIdle { end.value = 20_000L }
        composeRule.onRoot().captureRoboImage("build/roborazzi/loop-record-commit.png")

        // 离场相位
        composeRule.runOnIdle { phase.value = LoopRecordingPhase.EXITING }
        composeRule.onRoot().captureRoboImage("build/roborazzi/loop-record-exiting.png")
    }

    // ── 真实像素门：三键的字母/图标必须**看得见** ──────────────────────────────
    //
    // 这一组来自真机报障（2026-09-27「图一是刚录制，只显示 b。图二是选中 a 点，只显示 a，
    // 逻辑有问题」）。根因是**我把"内容"和"底色"一起淡掉了**：
    // 熄灭态把 contentColor 也写成 `copy(alpha = 0f)` → 未点亮的 A/X 字母完全透明、
    // 在界面上消失；而 B 因为 `enabled = false` 走了 Compose 默认禁用色（实心灰圆），
    // 反而成了唯一看得见的一颗。用户看到的"只显示 b / 只显示 a"就是这两种形态。
    //
    // ⚠ 为什么必须是像素门：这一族的错误**不会让任何语义门变红**——
    // 节点在语义树里、contentDescription 也查得到、点击也响应，只是**画面上没有墨**。
    // 本项目已有多次"装置全绿但真机看不见"的教训，凡是"看得见吗"只能量像素。

    /** 进程内取像素（理由同 `LoopDraftTrackRenderTest`：不走 roborazzi 落盘）。 */
    private fun snapshot(): android.graphics.Bitmap {
        composeRule.waitForIdle()
        val view = composeRule.activity.window.decorView
        val bmp = android.graphics.Bitmap.createBitmap(view.width, view.height, android.graphics.Bitmap.Config.ARGB_8888)
        view.draw(android.graphics.Canvas(bmp))
        return bmp
    }

    /**
     * 数某个键的 bounds 内**有多少"深色墨"**——字母/图标就是画在这儿的深色像素。
     *
     * 判据用亮度阈值而不是精确色匹配：字色会随主题（浅/深、莫奈取色）变，
     * 但"字母比底片明显更暗"这一点恒定。阈值 0.62 是实测校准的：
     * 修好后三键的字母亮度均约 0.28（`49454E`），而"内容被淡掉"时最低也只到 0.67（`ADAAB1`）——
     * 两者之间有很宽的安全带。
     */
    private fun darkInkIn(description: String): Int {
        val bmp = snapshot()
        val node = composeRule.onNodeWithContentDescription(description).fetchSemanticsNode()
        val b = node.boundsInRoot
        var dark = 0
        for (y in b.top.toInt() until b.bottom.toInt()) {
            if (y !in 0 until bmp.height) continue
            for (x in b.left.toInt() until b.right.toInt()) {
                if (x !in 0 until bmp.width) continue
                val c = bmp.getPixel(x, y)
                val r = (c shr 16) and 0xFF
                val g = (c shr 8) and 0xFF
                val bl = c and 0xFF
                if ((0.299 * r + 0.587 * g + 0.114 * bl) / 255.0 < 0.62) dark++
            }
        }
        return dark
    }

    /**
     * **三键在录制态都必须看得见**（含尚未点亮的 A/B 与被禁用的 B）。
     *
     * 三键同时渲染是判据成立的前提：真机报障的两种形态（"只显示 b"/"只显示 a"）
     * 恰好都是**只看得见一个**，所以只要三者的墨量都在同一量级，那种形态就不可能复现。
     */
    @Test
    fun allThreeKeysAreVisibleBeforeAnyDraftIsMarked() {
        composeRule.setContent {
            VideoCompareTheme {
                Box(Modifier.fillMaxSize().background(Color(0xFFEFEFEF))) {
                    toolbar(LoopRecordingPhase.RECORDING)
                }
            }
        }
        val a = darkInkIn("把当前位置设为区间起点")
        val x = darkInkIn("取消录制")
        val b = darkInkIn("把当前位置设为区间终点")
        // B 此时被禁用（起点未打）——但它**照样必须画得出字母**，理由是禁用只是不可点，
        // 不是"从界面上消失"；用户要靠看见 B 才知道这里有个终点键。
        assertTrue("A 未点亮也必须看得见字母：ink=$a", a > 40)
        assertTrue("X 未点亮也必须看得见图标：ink=$x", x > 40)
        assertTrue(
            "B 被禁用时也必须看得见字母（禁用≠消失）：ink=$b。" +
                "若近 0，就是又走了 Compose 默认禁用色或额外淡化——" +
                "真机报障「刚录制只显示 b / 只显示 a」正是这一族的两种形态",
            b > 40,
        )
    }

    /**
     * A 点亮后，**X 与 B 不能因此看不见**。
     *
     * 真机报障的形态二：打了 A 之后屏幕上"只显示 a"——说明 A 点亮把另外两键的可见度
     * 比下去了或干脆抹掉了。这里以"点亮后的 A"为参照，要求另外两键仍在同一量级。
     */
    @Test
    fun lightingUpADoesNotHideTheOtherTwoKeys() {
        composeRule.setContent {
            VideoCompareTheme {
                Box(Modifier.fillMaxSize().background(Color(0xFFEFEFEF))) {
                    // A 已打（12s）、B 未打 → A 点亮、B 可点但未点亮、X 仍是叉
                    toolbar(LoopRecordingPhase.RECORDING, draftStartMs = 12_000L)
                }
            }
        }
        val a = darkInkIn("把当前位置设为区间起点")
        val x = darkInkIn("取消录制")
        val b = darkInkIn("把当前位置设为区间终点")
        assertTrue(
            "A 点亮后 X 仍须看得见（真机报障形态：打了 A 就只剩 a）：a=$a x=$x b=$b",
            x > 40,
        )
        assertTrue(
            "A 点亮后 B 仍须看得见：a=$a x=$x b=$b",
            b > 40,
        )
    }

    /**
     * 数某个键 bounds 内的**底色**（该区域出现最多的颜色，取 RGB 整数）。
     *
     * 用于抓真机报障的第一种形态「刚录制只显示 b」：那一态下 B 走了 Compose 默认的
     * `disabledContainerColor`，底色与 A/X 的浅底片**不是同一个值**，于是只有它看着不一样。
     */
    private fun baseColorIn(description: String): Int {
        val bmp = snapshot()
        val node = composeRule.onNodeWithContentDescription(description).fetchSemanticsNode()
        val b = node.boundsInRoot
        val hist = mutableMapOf<Int, Int>()
        for (y in b.top.toInt() until b.bottom.toInt()) {
            if (y !in 0 until bmp.height) continue
            for (x in b.left.toInt() until b.right.toInt()) {
                if (x !in 0 until bmp.width) continue
                val c = bmp.getPixel(x, y) and 0xFFFFFF
                hist[c] = (hist[c] ?: 0) + 1
            }
        }
        return hist.maxByOrNull { it.value }?.key ?: 0
    }

    /**
     * 被禁用的 B 的**底色必须与 A/X 的未点亮底色逐位相同**。
     *
     * ⚠ 判据为什么是"逐位相同"而不是"亮度接近"：本门首版写成"三者亮度极差 < 0.06"，
     * 结果**注入缺陷后仍然通过**——实测注入态 a=0.889 x=0.889 b=0.851 极差仅 0.039。
     * 原因是浅色主题下 M3 默认的 `disabledContainerColor` 本身就很淡，亮度差不足以区分。
     * 改成精确比对色值后才有区分力（修好态三键底色是同一个 `surfaceContainerHighest`，
     * 注入态 B 会变成另一个值）。
     *
     * 这条守的是真机报障形态一（「刚录制只显示 b」）：三键里只有 B 底色不同，
     * 一排看过去就像只存在一颗键。
     */
    @Test
    fun disabledKeySharesTheExactSameBaseColorAsTheOthers() {
        composeRule.setContent {
            VideoCompareTheme {
                Box(Modifier.fillMaxSize().background(Color(0xFFEFEFEF))) {
                    toolbar(LoopRecordingPhase.RECORDING)
                }
            }
        }
        // B 此刻被禁用（起点未打）
        val a = baseColorIn("把当前位置设为区间起点")
        val x = baseColorIn("取消录制")
        val b = baseColorIn("把当前位置设为区间终点")
        assertTrue(
            "被禁用的 B 底色必须与 A/X 的未点亮底色**逐位相同**：a=%06X x=%06X b=%06X。".format(a, x, b) +
                "若 B 与它们不同，说明它套用了 Compose 默认 disabledContainerColor——" +
                "这正是真机「刚录制只显示 b」的成因（三键里只有它底色不一样，看着像只剩一颗）",
            b == a && b == x,
        )
    }
}
