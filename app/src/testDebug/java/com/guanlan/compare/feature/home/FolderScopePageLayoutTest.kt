package com.guanlan.compare.feature.home

import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.guanlan.compare.media.library.LibraryVideo
import com.guanlan.compare.ui.theme.VideoCompareTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 显示范围页头部的**几何门**：勾选目录时，列表第一行必须停在原地。
 *
 * ## 为什么必须量几何而不是扫源码
 * 这条需求（用户 2026-10「勾选后提示行由两行变一行，UI 会跳」）的真身是**首行位移 0 px**。
 * 源码里"看起来固定"的写法有两种都会跳：`heightIn(min = …)` 里放会换行的文字、或者
 * 说明行按一行设计而黑名单页文案更长。扫字符串只能证明某个标识符还在（本项目已有过
 * 写着门却真机复现的先例），所以这里量 `getUnclippedBoundsInRoot().top`。
 *
 * ## 两态必须可区分
 * 勾选前：条带写「当前：不限范围」、顶栏没有 ✕、首行在 y0。
 * 勾选后：条带变「已选 2 个目录」、顶栏出现 ✕（纯图标）、首行**仍在 y0**（容差 0.5dp）。
 *
 * 每个测试只能调一次 [androidx.compose.ui.test.junit4.ComposeContentTestRule.setContent]，
 * 两态靠改 `mutableStateOf` 推进同一棵组合。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [30], qualifiers = "w390dp-h844dp-xhdpi")
class FolderScopePageLayoutTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val videos = listOf(
        video(1, "a.mp4", "DCIM/Camera"),
        video(2, "b.mp4", "DCIM/Camera"),
        video(3, "c.mp4", "Movies"),
    )

    private fun video(id: Long, name: String, folder: String) = LibraryVideo(
        id = id,
        uri = Uri.parse("content://media/external/video/media/$id"),
        displayName = name,
        durationMs = 1_000L,
        sizeBytes = 1_024L,
        dateModifiedMs = 1_000L,
        folderPath = folder,
        width = 1_920,
        height = 1_080,
    )

    private fun mount(
        data: List<LibraryVideo> = videos,
        selection: () -> Set<String>,
        onSelectionChange: (Set<String>) -> Unit,
        onHint: (String) -> Unit = {},
    ) {
        composeRule.setContent {
            VideoCompareTheme {
                FolderScopePage(
                    kind = FolderScopeKind.INCLUDED,
                    videos = data,
                    selected = selection(),
                    onSelectionChange = onSelectionChange,
                    onHint = onHint,
                    onCloseAnimated = {},
                )
            }
        }
    }

    @Test
    fun selectingDirectoriesDoesNotMoveTheFirstRow() {
        var selected by mutableStateOf(emptySet<String>())
        mount(selection = { selected }, onSelectionChange = { selected = it })

        val before = composeRule.onNodeWithText("DCIM").getUnclippedBoundsInRoot().top
        composeRule.onNodeWithText("当前：不限范围").assertExists()
        // 没勾选时顶栏右侧**不画** ✕（勾了才有，且顶栏定高所以出现也不改变布局）
        composeRule.onNodeWithContentDescription("清除勾选").assertDoesNotExist()

        selected = setOf("DCIM", "Movies")
        composeRule.waitForIdle()

        val after = composeRule.onNodeWithText("DCIM").getUnclippedBoundsInRoot().top
        assertEquals("勾选前后列表首行必须停在同一位置（头部高度与勾选状态无关）", before.value, after.value, 0.5f)
        composeRule.onNodeWithText("已选 2 个目录").assertExists()
        composeRule.onNodeWithContentDescription("清除勾选").assertExists()
    }

    @Test
    fun headerTextAndStatusShareOneBaseline() {
        var selected by mutableStateOf(emptySet<String>())
        mount(selection = { selected }, onSelectionChange = { selected = it })

        // 说明行与条带状态文字同一条竖线（这里就是用户报的「首字贴边」那条）
        val hintLeft = composeRule
            .onNodeWithText(FolderScopeKind.INCLUDED.hint, substring = true)
            .getUnclippedBoundsInRoot().left
        val statusLeft = composeRule.onNodeWithText("当前：不限范围").getUnclippedBoundsInRoot().left
        assertEquals("说明行与状态文字必须同左基线", hintLeft.value, statusLeft.value, 0.5f)
    }

    @Test
    fun folderRowsCarryCountsAndSubfolderCount() {
        var selected by mutableStateOf(emptySet<String>())
        mount(selection = { selected }, onSelectionChange = { selected = it })

        // DCIM 含子孙 2 个视频 + 1 个子目录；Movies 只有本级 1 个
        composeRule.onNodeWithText("2 个视频 · 1 个子目录").assertExists()
        composeRule.onNodeWithText("1 个视频").assertExists()
    }

    @Test
    fun expandAllTogglesBothWays() {
        var selected by mutableStateOf(emptySet<String>())
        mount(selection = { selected }, onSelectionChange = { selected = it })

        composeRule.onNodeWithText("展开全部").performClick()
        composeRule.waitForIdle()
        // 展开后按钮要变成反向动作（只单向改文字的实现在这里就红了）
        composeRule.onNodeWithText("折叠全部").assertExists()

        composeRule.onNodeWithText("折叠全部").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("展开全部").assertExists()
    }

    @Test
    fun emptyLibraryExplainsWhereDirectoriesComeFrom() {
        var selected by mutableStateOf(emptySet<String>())
        mount(data = emptyList(), selection = { selected }, onSelectionChange = { selected = it })

        composeRule.onNodeWithText("媒体库里还没有视频，导入后这里会出现可选目录。").assertExists()
    }

    // ── 交互：只有勾选框管勾选，整行管展开（用户 2026-10-30 明确要求） ──────────────────

    @Test
    fun tappingARowExpandsInsteadOfSelecting() {
        var selected by mutableStateOf(emptySet<String>())
        mount(selection = { selected }, onSelectionChange = { selected = it })

        composeRule.onNodeWithText("DCIM").performClick()
        composeRule.waitForIdle()

        // 行点击 = 展开：子目录露出来，但勾选集合一点没动
        composeRule.onNodeWithText("Camera").assertExists()
        assertEquals("点目录行只展开/收起，不改勾选", emptySet<String>(), selected)

        composeRule.onNodeWithText("DCIM").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Camera").assertDoesNotExist()
    }

    @Test
    fun tappingTheCheckboxSelectsTheRow() {
        var selected by mutableStateOf(emptySet<String>())
        mount(selection = { selected }, onSelectionChange = { selected = it })

        // 第一行的勾选框 = DCIM
        composeRule.onAllNodes(isToggleable())[0].performClick()
        composeRule.waitForIdle()

        assertEquals("勾选框是唯一的勾选入口", setOf("DCIM"), selected)
    }

    @Test
    fun tappingAParentClearsTheSubtreeEvenWhenOnlyAChildWasSelected() {
        // 用户报障的原现场：勾了子目录，父目录就再也清不掉
        var selected by mutableStateOf(setOf("DCIM/Camera"))
        mount(selection = { selected }, onSelectionChange = { selected = it })

        composeRule.onAllNodes(isToggleable())[0].performClick()
        composeRule.waitForIdle()

        assertEquals("父目录的第一下就要能把整棵子树清掉", emptySet<String>(), selected)
    }

    @Test
    fun aDirectoryCoveredByItsParentShowsHalfTickedAndExplainsWhy() {
        var selected by mutableStateOf(setOf("DCIM"))
        val hints = mutableListOf<String>()
        mount(selection = { selected }, onSelectionChange = { selected = it }, onHint = { hints += it })

        // 展开 DCIM，露出被包含的 Camera 行
        composeRule.onNodeWithText("DCIM").performClick()
        composeRule.waitForIdle()

        // Camera 行（第 2 个可勾选控件）是半选
        composeRule.onAllNodes(isToggleable())[1].assert(
            SemanticsMatcher.expectValue(
                SemanticsProperties.ToggleableState,
                ToggleableState.Indeterminate,
            ),
        )

        composeRule.onAllNodes(isToggleable())[1].performClick()
        composeRule.waitForIdle()

        // 点它不改状态，而是把原因说出来
        assertEquals("被上级包含的目录不能单独取消", setOf("DCIM"), selected)
        assertEquals(1, hints.size)
        assertEquals(
            "「Camera」已包含在上级勾选的目录里，要取消请先取消上级目录。",
            hints.single(),
        )
    }
}
