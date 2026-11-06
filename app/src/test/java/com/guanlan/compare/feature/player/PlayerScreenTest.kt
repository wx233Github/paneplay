package com.guanlan.compare.feature.player

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import com.guanlan.compare.ui.theme.VideoCompareTheme
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 播放页骨架的行为门。
 *
 * 只覆盖**元数据与播放器就绪之前**这一态（「正在准备」），原因有二：
 * ① 真建 `ExoPlayer` 要有真实解码器与表面，Robolectric 下拿不到（工作区那些门同理，画面靠真机）；
 * ② 这一态本身有两处会错：漏了进度圈会留一块全黑（用户以为崩了）、返回键没接上就是**死页**。
 *
 * 视频面的实际渲染（SDR→TextureView / 非 SDR→SurfaceView、按比例自适应转屏、沉浸全屏）
 * 属于必须真机确认的清单。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class PlayerScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val backs = AtomicInteger()
    private val rotations = AtomicInteger()

    private val longTitle = "一部名字很长很长很长的纪录片_4K60_HDR_最终版.mkv"

    private fun show(
        title: String = "春日影像_最终版_4K60.mp4",
        inPictureInPicture: Boolean = false,
        skipTargets: PlayerSkipTargets = PlayerSkipTargets(
            hasPrevious = false,
            hasNext = false,
            onPrevious = {},
            onNext = {},
        ),
        playlist: PlayerPlaylist = PlayerPlaylist(items = emptyList(), onSelect = {}, onRemove = {}, onMove = { _, _ -> }),
    ) {
        composeRule.setContent {
            VideoCompareTheme {
                Box(Modifier.fillMaxSize()) {
                    PlayerScreen(
                        title = title,
                        metadata = null,
                        player = null,
            gestures = com.guanlan.compare.playback.GestureSettings(),
            brightness = 0.5f,
            onBrightnessChange = {},
            holdSpeed = 2f,
                        filterSettings = com.guanlan.compare.feature.player.VideoFilterSettings.DEFAULT,
                        onFilterSettingsChange = {},
                        seekTargets = PlayerSeekTargets(onPreview = {}, onCommit = {}, onCancel = {}),
                        preview = null,
                        skipTargets = skipTargets,
                        playlist = playlist,
                        onRotate = { rotations.incrementAndGet() },
                        inPictureInPicture = inPictureInPicture,
                        onBack = { backs.incrementAndGet() },
                    )
                }
            }
        }
        composeRule.waitForIdle()
    }

    private fun textCount(text: String): Int =
        composeRule.onAllNodesWithText(text).fetchSemanticsNodes().size

    /**
     * 点一下画面把控件叫出来。
     *
     * 单击要等双击窗口过去才回调（`onTap` 与 `onDoubleTap` 同时在时的必然代价），
     * 只 `waitForIdle` 不会推进那段 `withTimeout` —— 实测会看到「点了没反应」的假红。
     */
    private fun revealControls() {
        composeRule.onRoot().performTouchInput { click() }
        composeRule.mainClock.advanceTimeBy(1_000L)
        composeRule.waitForIdle()
    }

    @Test
    fun backButtonClosesThePage() {
        show()
        revealControls()

        composeRule.onNodeWithContentDescription("返回").performClick()
        composeRule.waitForIdle()

        assertEquals("返回键必须真的回调宿主（没接上就是死页，只能靠系统返回）", 1, backs.get())
    }

    /**
     * 进入播放页时**一个控件都不显示**（顶栏的返回/片名/PiP 与底栏进度条整层不在）。
     *
     * 与参考实现 marlboro-advance/mpvEx 同形：它的 `_controlsShown` 初值就是 `false`。
     * 判据取片名节点数——片名只画在控件层里，它不在即整层不在。
     */
    @Test
    fun controlsAreHiddenOnEntry() {
        show()

        assertEquals(
            "进入播放页必须直接是沉浸画面：控件（含片名与返回键）默认一个都不显示",
            0,
            textCount("春日影像_最终版_4K60.mp4"),
        )
    }

    @Test
    fun tappingRevealsTheTitleWhilePreparing() {
        show(title = longTitle)
        revealControls()

        assertEquals(
            "点一下必须叫出控件，且准备期显示片名，让用户知道自己点开的是哪一支（长名字靠省略号收，不得撑破顶栏）",
            1,
            textCount(longTitle),
        )
    }

    /**
     * PiP 里必须整层收掉控件 —— **点也不出**。
     *
     * 点击这一步不可省：控件在播放页本来就默认隐藏，不点的话这条断言与「进入即隐藏」两态同值，
     * 装置坏掉（事件根本没进来）也会绿。
     */
    @Test
    fun controlsStayHiddenInPictureInPictureEvenAfterATap() {
        show(inPictureInPicture = true)
        revealControls()

        assertEquals(
            "PiP 里必须把控件整层收掉：窗口只有巴掌大，控件会盖满画面",
            0,
            textCount("春日影像_最终版_4K60.mp4"),
        )
    }

    @Test
    fun tappingTheSurfaceTogglesTheControls() {
        show()

        revealControls()
        assertEquals(
            "点一下必须把控件叫回来（只能收不能放的话，用户就再也退不出去了）",
            1,
            textCount("春日影像_最终版_4K60.mp4"),
        )

        composeRule.onNodeWithText("春日影像_最终版_4K60.mp4").performTouchInput { click() }
        composeRule.mainClock.advanceTimeBy(1_000L)
        composeRule.waitForIdle()
        assertEquals(
            "再点一次必须收起控件（全屏观看时控件不能常驻挡着画面）",
            0,
            textCount("春日影像_最终版_4K60.mp4"),
        )
    }

    /**
     * 上一支/下一支：**可用性来自队列**，点了真的回调宿主换片。
     *
     * 这一条挡的是「照参考画了两枚图标但永远灰着」那一态 —— 门必须同时判两件事：
     * 队首的「上一支」是禁用的（队列没有上一条）、有下一条时点下去回调次数 +1。
     */
    @Test
    fun skipButtonsFollowTheQueueAndCallBack() {
        val clicks = AtomicInteger()
        show(
            skipTargets = PlayerSkipTargets(
                hasPrevious = false,
                hasNext = true,
                onPrevious = { clicks.addAndGet(100) },
                onNext = { clicks.incrementAndGet() },
            ),
        )
        revealControls()

        composeRule.onNodeWithContentDescription("上一支").assertIsNotEnabled()
        composeRule.onNodeWithContentDescription("下一支").assertIsEnabled().performClick()
        composeRule.waitForIdle()
        assertEquals("点「下一支」必须回调宿主换到队列里的下一支", 1, clicks.get())
    }

    /**
     * 右下角的三枚角落控件必须是**真的功能**（用户 2026-11-05 的口径「完整按照 Only Player 的功能实现」）。
     *
     * 这一条挡的是「照参考画了三枚图标但点了没反应」那一态：旋转要回调宿主换方向、
     * 播放列表要打开那一页并在点另一支时回调换片。
     */
    @Test
    fun cornerControlsTriggerRotateAndOpenThePlaylistPage() {
        val selections = AtomicInteger(-1)
        val removals = AtomicInteger(-1)
        val moves = java.util.concurrent.CopyOnWriteArrayList<Pair<Int, Int>>()
        show(
            playlist = PlayerPlaylist(
                items = listOf(
                    PlayerPlaylistItem(
                        uri = android.net.Uri.parse("content://test/spring.mp4"),
                        title = "春日影像_最终版_4K60.mp4",
                        isCurrent = true,
                    ),
                    PlayerPlaylistItem(
                        uri = android.net.Uri.parse("content://test/second.mp4"),
                        title = "第二支_1080p.mp4",
                        isCurrent = false,
                    ),
                ),
                onSelect = { selections.set(it) },
                onRemove = { removals.set(it) },
                onMove = { from, to -> moves.add(from to to) },
            ),
        )
        revealControls()

        composeRule.onNodeWithContentDescription("旋转").performClick()
        composeRule.waitForIdle()
        assertEquals("「旋转」必须回调宿主把屏幕方向取反", 1, rotations.get())

        composeRule.onNodeWithContentDescription("播放列表").performClick()
        composeRule.waitForIdle()
        // 标题带计量（参考实现 `now_playing_with_count`）：卡片里一次只看得见三四行。
        // 计量挂在标题右端而不是拼进标题串 —— 320dp × 200% 字阶下拼串会把标题整条吃掉
        composeRule.onNodeWithText("正在播放").assertIsDisplayed()
        // 「1 / 2」= 第 1 支 / 共 2 支：乙方案用这串数字替代「按首字分组」给位置感
        composeRule.onNodeWithText("1 / 2").assertIsDisplayed()
        // 每一行都要有缩略图（无缩略图的列表在真机上就是一片纯文字，这正是用户报的那一版）
        // 行是可点击节点，会把子树语义合并掉 —— 找缩略图必须走未合并树
        assertEquals(
            "播放列表每一行都要有缩略图",
            2,
            composeRule.onAllNodesWithTag("播放列表缩略图", useUnmergedTree = true)
                .fetchSemanticsNodes().size,
        )

        composeRule.onNodeWithText("第二支_1080p.mp4").performClick()
        composeRule.waitForIdle()
        assertEquals("点播放列表里的另一支必须回调宿主换片（下标 1）", 1, selections.get())

        // ✕ 出队：两支行尾各一枚，点第二枚要报下标 1（真删除，不是只从画面上抹掉）
        val removeButtons = composeRule.onAllNodesWithContentDescription("从播放列表移除")
        assertEquals("两支行尾各一枚删除键", 2, removeButtons.fetchSemanticsNodes().size)
        removeButtons[1].performClick()
        composeRule.waitForIdle()
        assertEquals("删除键必须报出被点的那一行的下标", 1, removals.get())
    }

    /**
     * 只剩一支时不给删除键：删完队列就空了，播放器会停在「无媒体项」上。
     *
     * 参考实现的 `canDelete = playlist.size > 1` 同一条口径。
     */
    @Test
    fun theRemoveButtonIsHiddenWhenOnlyOneItemIsQueued() {
        show(
            playlist = PlayerPlaylist(
                items = listOf(
                    PlayerPlaylistItem(
                        uri = android.net.Uri.parse("content://test/only.mp4"),
                        title = "只有这一支.mp4",
                        isCurrent = true,
                    ),
                ),
                onSelect = {},
                onRemove = {},
                onMove = { _, _ -> },
            ),
        )
        revealControls()
        composeRule.onNodeWithContentDescription("播放列表").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("正在播放").assertIsDisplayed()
        composeRule.onNodeWithText("1 / 1").assertIsDisplayed()
        assertEquals(
            "只剩一支时不能给删除键（否则队列会被删空）",
            0,
            composeRule.onAllNodesWithContentDescription("从播放列表移除").fetchSemanticsNodes().size,
        )
    }

    /** 「倍速」页：点预设要真的把倍速改掉（大号数值跟着变），返回键回根菜单。 */
    @Test
    fun speedPageChangesThePlaybackSpeedAndGoesBack() {
        show()
        revealControls()

        composeRule.onNodeWithContentDescription("倍速").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("播放速度").assertIsDisplayed()

        // 默认 1.0×：大号数值与那枚选中 chip 各一处
        assertEquals(2, composeRule.onAllNodesWithText("1.0×").fetchSemanticsNodes().size)

        composeRule.onNodeWithText("2.0×").performClick()
        composeRule.waitForIdle()
        assertEquals(
            "点 2.0× 预设后大号数值要变成 2.0×（与 chip 各一处）",
            2,
            composeRule.onAllNodesWithText("2.0×").fetchSemanticsNodes().size,
        )

        // 返回键是**关卡片回画面**，不是回「更多」页（用户 2026-11-06：子页返回落到菜单页不是他要的）
        composeRule.onNodeWithContentDescription("关闭卡片").performClick()
        composeRule.waitForIdle()
        assertEquals(
            "子页返回必须把卡片整个关掉",
            0,
            composeRule.onAllNodesWithText("播放速度").fetchSemanticsNodes().size,
        )
        assertEquals(
            "也不该落回「更多」那一页",
            0,
            composeRule.onAllNodesWithText("更多").fetchSemanticsNodes().size,
        )
    }

    /**
     * 删掉非首行时列表不能被拉回当前项（用户 2026-11-06 报障：在某一行下手，列表自己跳走）。
     *
     * 装置：10 支，**正在播的是第 3 支**（不是第 1 支 —— 正在播在第 0 位时
     * `if (current > 0) scrollToItem(current)` 本来就什么都不做，门会假绿）。滚到第 10 支、
     * 删掉它，此时应当停在第 9 支附近。
     *
     * 旧实现把 `items.size` 当 key：删行后效果重启 → 滚回正在播的第 3 支 → 此后
     * 第 9 支不在组合里，`assertIsDisplayed` 直接失败。
     */
    @Test
    fun removingARowKeepsTheScrollPosition() {
        val items = mutableStateListOf<PlayerPlaylistItem>()
        repeat(10) { index ->
            items += PlayerPlaylistItem(
                uri = android.net.Uri.parse("content://test/${index + 1}.mp4"),
                title = "第 ${index + 1} 支.mp4",
                isCurrent = index == 2,
            )
        }
        show(
            playlist = PlayerPlaylist(
                items = items,
                onSelect = {},
                onRemove = { index -> items.removeAt(index) },
                onMove = { _, _ -> },
            ),
        )
        revealControls()
        composeRule.onNodeWithContentDescription("播放列表").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("playlist_list", useUnmergedTree = true)
            .performScrollToNode(hasText("第 10 支.mp4"))
        composeRule.waitForIdle()
        composeRule.onNodeWithText("第 10 支.mp4").assertIsDisplayed()

        composeRule.onAllNodesWithContentDescription("从播放列表移除").onLast().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("第 9 支.mp4").assertIsDisplayed()
        assertEquals(
            "删除后不能把列表滚回正在播的那一行",
            0,
            composeRule.onAllNodesWithText("第 3 支.mp4").fetchSemanticsNodes().size,
        )
    }
    /**
     * 第二行读数：体积 + 已看比例；缺哪一段就不写哪一段（用户 2026-11-07「缺的话就不显示那一段」）。
     *
     * 这一条挡的是「两段都硬拼」那一态：体积为 0 时写成「 · 未看」、时长未知时把
     * 「没索引到时长」谎报成「未看」。
     */
    @Test
    fun playlistRowsShowSizeAndWatchedProgress() {
        show(
            playlist = PlayerPlaylist(
                items = listOf(
                    PlayerPlaylistItem(
                        uri = android.net.Uri.parse("content://test/a.mp4"),
                        title = "看过一半的.mp4",
                        isCurrent = true,
                        durationMs = 120_000L,
                        sizeBytes = 2_147_483_648L,
                        progressMs = 30_000L,
                    ),
                    PlayerPlaylistItem(
                        uri = android.net.Uri.parse("content://test/b.mp4"),
                        title = "没看过的.mp4",
                        isCurrent = false,
                        durationMs = 60_000L,
                        sizeBytes = 5_046_586_982L,
                    ),
                    PlayerPlaylistItem(
                        uri = android.net.Uri.parse("content://test/c.mp4"),
                        title = "体积未知的.mp4",
                        isCurrent = false,
                        durationMs = 60_000L,
                    ),
                ),
                onSelect = {},
                onRemove = {},
                onMove = { _, _ -> },
            ),
        )
        revealControls()
        composeRule.onNodeWithContentDescription("播放列表").performClick()
        composeRule.waitForIdle()

        assertEquals("体积与已看比例都要写出来", 1, textCount("2.0GB · 已看 25%"))
        assertEquals("没看过要写「未看」，不是「已看 0%」", 1, textCount("4.7GB · 未看"))
        // 体积为 0：第二行只剩已看那一段，不许留一个孤零零的「·」；时长也未知的干脆不画这一行
        assertEquals(1, textCount("未看"))
    }

    /**
     * 搜索只影响「看哪几行」，动作仍然拿原始下标 —— 否则过滤后点第 1 行会跳到全量里的第 1 支。
     */
    @Test
    fun searchingFiltersTheRowsButKeepsOriginalIndexes() {
        val selections = AtomicInteger(-1)
        val items = (1..6).map { index ->
            PlayerPlaylistItem(
                uri = android.net.Uri.parse("content://test/$index.mp4"),
                title = "第 $index 支.mp4",
                isCurrent = index == 1,
            )
        }
        show(
            playlist = PlayerPlaylist(
                items = items,
                onSelect = { selections.set(it) },
                onRemove = {},
                onMove = { _, _ -> },
            ),
        )
        revealControls()
        composeRule.onNodeWithContentDescription("播放列表").performClick()
        composeRule.waitForIdle()
        // 搜索默认折叠（一屏只有五行，搜索框就吃掉近一行）
        assertEquals(
            "搜索框默认不许展开",
            0,
            composeRule.onAllNodesWithTag("播放列表搜索框", useUnmergedTree = true)
                .fetchSemanticsNodes().size,
        )

        composeRule.onNodeWithContentDescription("搜索播放列表").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("播放列表搜索框").performTextInput("第 5")
        composeRule.waitForIdle()

        assertEquals("不匹配的行要整行消失", 0, textCount("第 1 支.mp4"))
        composeRule.onNodeWithText("第 5 支.mp4").performClick()
        composeRule.waitForIdle()
        assertEquals("过滤后点行仍要报原始下标（5 是第 5 支，下标 4）", 4, selections.get())
    }
}
