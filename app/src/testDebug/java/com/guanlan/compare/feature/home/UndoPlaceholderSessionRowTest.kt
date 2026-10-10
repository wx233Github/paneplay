package com.guanlan.compare.feature.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.guanlan.compare.session.ComparisonSession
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
 * 项目库会话行接入行内撤销占位条的**行为门**：装真 `HomeScreen`，量用户能看到 / 能点的东西。
 *
 * 为什么不能只靠源码门（`UndoTipMotionWiringTest.sessionRowStagesDeleteInPlaceWithoutDialog`）：
 * 源码扫描只证明「`enabled = interactable` 写在那儿」，证不了**装进页面之后**：
 *  ① 点「删除」真的只走请求回调（落地回调已从本页签名里整块拿掉——有确认弹窗的版本会当帧真删）；
 *  ② 占位期 `会话一` 那一行点不动、长按也弹不出菜单，而另一行照常可点（对照组：区分装置坏与分支对）；
 *  ③ 行数不变（占位期不减行、行不移位——数据从未改动，落地要等 3.5 秒窗口走满）；
 *  ④ 撤销回调真的接上了，恢复后那一行重新可点。
 *
 * ④ 的「宿主摘暂存」在本门里就是 [pendingState] 置空（宿主侧是 `undoSessionDelete`），
 * 与 `UndoPlaceholderVideoRowTest` 同一手法（`setContent` 每个测试只能调一次）。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class UndoPlaceholderSessionRowTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val requestDeletes = AtomicInteger()
    private val undos = AtomicInteger()
    private val opens = AtomicInteger()

    /** 宿主收到的暂存态（`pendingSessionDeletes` 的原样）：撤销 = 摘掉 id 后重新喂进来。 */
    private var pendingState by mutableStateOf<Set<String>>(emptySet())

    /**
     * `videoUris` 刻意留空：首页缩略图会经 `VideoThumbnailReader` 走跨进程抓帧 + 磁盘缓存，
     * 单元测试里没有可用的 content provider（`activeVideoCount` 对空列表安全）。
     */
    private fun session(id: String, name: String, updatedAtMs: Long) = ComparisonSession(
        id = id,
        name = name,
        updatedAtMs = updatedAtMs,
        videoUris = emptyList(),
        referenceSource = "video-0",
        audioSource = "video-0",
        offsetsMs = emptyList(),
        stepMs = 500L,
        audioVolumePercent = 100L,
    )

    private val sessions = listOf(
        session("one", "会话一", 2L),
        session("two", "会话二", 1L),
    )

    private fun showHome(pending: Set<String>) {
        pendingState = pending
        composeRule.setContent {
            VideoCompareTheme {
                Box(Modifier.fillMaxSize()) {
                    HomeScreen(
                        sessions = sessions,
                        onRestoreRecentSession = { opens.incrementAndGet() },
                        onRequestSessionDelete = { requestDeletes.incrementAndGet() },
                        pendingSessionDeleteIds = pendingState,
                        onUndoSessionDelete = { undos.incrementAndGet() },
                        onRenameSession = { _, _ -> },
                        statusMessage = null,
                        onDismissStatus = {},
                        onOpenSettings = {},
                        predictiveBackEnabled = false,
                        library = LibraryUiState(),
                        libraryCallbacks = testLibraryCallbacks(),
                        favorites = emptyList(),
                                            favoriteCallbacks = testFavoriteCallbacks(),
                                            onFavoriteVideos = {},
                                            
                        bottomBarStyle = com.guanlan.compare.ui.glass.BottomBarStyle.MD3,
                        onStartComparison = {},
                        recentVideos = emptyList(),
                        onRemoveRecentVideo = {},
                        onOpenRecentVideo = {},
                    )
                }
            }
        }
        composeRule.waitForIdle()
        // 会话列表现在住在底栏第二个 tab（「历史播放」）的**第二个子栏**里，默认 tab 是视频库。
        // 本门量的是会话行，故先切底栏、再切子栏 —— 顺带证明这两个入口都真的接上了。
        // 底栏读的是**短标签**（320dp×200% 下长标签会被截断，见 `HomeTab.bottomBarLabel`）；
        // 而且必须按 `Role = Tab` 过滤 —— `hasText` 是子串匹配，切过去后顶栏标题「历史播放」也会命中。
        composeRule.onAllNodes(
            hasText("历史") and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab),
        )[0].performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("全部").performClick()
        composeRule.waitForIdle()
    }

    private fun rowCount(): Int =
        composeRule.onAllNodesWithContentDescription("打开会话").fetchSemanticsNodes().size

    private fun countWithText(text: String): Int =
        composeRule.onAllNodesWithText(text).fetchSemanticsNodes().size

    /**
     * 会话**行**的选择器：横条上的会话卡也叫同一个名字，必须按「有长按动作」把两者分开
     * —— 行是 `combinedClickable`（带菜单），卡只有普通点击。
     */
    private fun sessionRow(name: String) = composeRule.onNode(
        hasText(name) and SemanticsMatcher("这一行有长按动作（行是 combinedClickable，卡不是）") { node ->
            node.config.contains(androidx.compose.ui.semantics.SemanticsActions.OnLongClick)
        },
    )

    @Test
    fun deleteMenuOnlyRequestsInsteadOfDeletingOnTheSpot() {
        showHome(pending = emptySet())

        sessionRow("会话一").performTouchInput { longClick() }
        composeRule.waitForIdle()
        assertEquals(
            "装置前提：长按必须打开行菜单（打不开的话下面「点删除只请求」就是假绿）",
            1,
            countWithText("删除"),
        )

        composeRule.onNodeWithText("删除").performClick()
        composeRule.waitForIdle()

        assertEquals(
            "点「删除」必须**只请求宿主暂存**：本页已无确认弹窗、也没有任何当帧落地的回调可走",
            1,
            requestDeletes.get(),
        )
        assertEquals(
            "「删除会话？」确认弹窗必须整块消失（有弹窗的版本会停在等确认，撤销窗口也就不存在）",
            0,
            countWithText("删除会话？"),
        )
        assertEquals("点删除当帧行数不变：两行都还在", 2, rowCount())
        assertEquals("点删除当帧不得顺手打开会话", 0, opens.get())
    }

    @Test
    fun pendingRowStaysInPlaceAndIsInertUntilUndo() {
        showHome(pending = setOf("one"))

        assertEquals(
            "占位行必须出现行内矮条（文案「已删除会话」）",
            1,
            countWithText("已删除会话"),
        )
        assertEquals(
            "占位期行数不得变：三/两行仍在（删除要等 3.5 秒窗口走满才落地，行是撤销入口的承载位）",
            2,
            rowCount(),
        )

        // 占位期整行不可点：打开会话与长按菜单（改名入口）一并关掉
        sessionRow("会话一").performTouchInput { click() }
        sessionRow("会话一").performTouchInput { longClick() }
        composeRule.waitForIdle()
        assertEquals("占位期点该行不得打开会话", 0, opens.get())
        assertEquals(
            "占位期长按不得弹出「会话操作」菜单（改名就在那个菜单里，不能对一条等着提交的行生效）",
            0,
            countWithText("会话操作"),
        )

        // 对照组：另一行照常可点——否则上一条的「点不动」是装置没把手势送进去
        sessionRow("会话二").performClick()
        assertEquals("对照组：非占位行必须照常打开（实测 opens=${opens.get()}）", 1, opens.get())
        // 点会话会**先关掉本页再跳**（用户要求：不能像 Dialog 那样盖在上面、要按返回才露出对比页）
        // → 重新打开页面，继续量撤销窗口
        composeRule.onNodeWithText("全部").performClick()
        composeRule.waitForIdle()

        assertEquals(
            "占位期恰好一枚可点的「撤销」（行内那枚）",
            1,
            countWithText("撤销"),
        )
        composeRule.onNodeWithText("撤销").performClick()
        assertEquals("点行内「撤销」必须回调宿主（宿主据此摘暂存，不落地删除）", 1, undos.get())

        // 宿主摘掉暂存（undoSessionDelete）→ 首页收到空集
        pendingState = emptySet()
        composeRule.mainClock.advanceTimeBy(1_000L)
        composeRule.waitForIdle()

        assertEquals("撤销后矮条必须消失（原行回位）", 0, countWithText("已删除会话"))
        assertEquals("撤销后行数仍是两行", 2, rowCount())
        sessionRow("会话一").performClick()
        assertEquals(
            "撤销后该行必须真的能点（此时应再 +1）",
            2,
            opens.get(),
        )
    }
}
