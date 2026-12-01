package com.paneplay.feature.home

import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import com.paneplay.media.library.LibraryVideo
import com.paneplay.session.FavoriteItem
import com.paneplay.session.FavoriteKind
import com.paneplay.ui.theme.PanePlayTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 收藏页行基线的**几何门**（用户 2026-10-30/31 两轮报障的机器判据）。
 *
 * ## 判据从需求来，不从实现来
 * 需求原话：「失联行文字要跟上面几行一样齐」「列表回到 16dp，和标题一条线」。两条都能换成数字：
 *
 * - 失联行与找得到的行，**标题左边缘必须相等**（容差 0.5dp）。
 *   改前实测差 80dp —— 失联行只摆一枚 24dp 星形，缩略图是 104dp。
 * - 行内容左边缘必须等于 **页面留白 16dp**，所以标题左边缘 = 16 + 缩略图 104 + 间距 10 = **130dp**。
 *   改前是 12(留白) + 12(行内) + 104 + 10 = 138dp；加成 16 留白而忘了行内那 12 时是 142dp。
 *
 * 每个测试只能调一次 `setContent`：两态（搜索前/后）靠改 `mutableStateOf` 推进同一棵组合。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [30], qualifiers = "w390dp-h844dp-xhdpi")
class FavoritesLayoutTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val found = LibraryVideo(
        id = 1,
        uri = Uri.parse("content://media/external/video/media/1"),
        displayName = "找得到的片子.mp4",
        durationMs = 62_000L,
        sizeBytes = 351_500_000L,
        dateModifiedMs = 1_700_000_000_000L,
        folderPath = "DCIM/Camera",
        // 收藏按**绝对路径**存身份（`favoriteKeyOf` = filePath ?: uri）：不给 filePath 时
        // 库里这条的身份是 content:// 串，测试里写上路径才能造出"找得到"的那一行
        filePath = "/storage/emulated/0/DCIM/Camera/找得到的片子.mp4",
        width = 3_840,
        height = 2_160,
    )

    private val items = listOf(
        FavoriteItem(id = 10, parentId = null, kind = FavoriteKind.FOLDER, targetKey = "", title = "动画", addedAtMs = 1L),
        FavoriteItem(
            id = 11,
            parentId = null,
            kind = FavoriteKind.VIDEO,
            targetKey = "/storage/emulated/0/DCIM/Camera/找得到的片子.mp4",
            title = found.displayName,
            addedAtMs = 2L,
        ),
        FavoriteItem(
            id = 12,
            parentId = null,
            kind = FavoriteKind.VIDEO,
            targetKey = "/gone/已经删掉的片子.mp4",
            title = "已经删掉的片子.mp4",
            addedAtMs = 3L,
        ),
    )

    private var query by mutableStateOf("")

    private fun mount() {
        composeRule.setContent {
            PanePlayTheme {
                Box(Modifier.fillMaxSize()) {
                    FavoritesTab(
                        items = items,
                        videos = listOf(found),
                        callbacks = testFavoriteCallbacks(),
                        bottomInset = 0.dp,
                        searchQuery = query,
                        newFolderDialogOpen = false,
                        onNewFolderDialogOpenChange = {},
                        levelId = null,
                        onOpenFolder = {},
                        onJumpToLevel = {},
                        onGoToLibrary = {},
                    )
                }
            }
        }
    }

    /**
     * 取**文字节点自己**的左边缘。
     *
     * 必须 `useUnmergedTree = true`：行根是一个 `clickable` 的 `Row`（合并语义），
     * 默认树上 `onNodeWithText` 拿到的是**整行**的节点，它的 left 永远是页面留白 16dp ——
     * 那样量出来的"对齐"是行的对齐，测不出缩略图宽度变化（第一版就是这么假绿的：实测 16.0）。
     */
    private fun leftOf(text: String): Float =
        composeRule.onNodeWithText(text, useUnmergedTree = true).getUnclippedBoundsInRoot().left.value

    /** 失联行（找不到文件）与正常行必须共用同一条文字竖线。 */
    @Test
    fun lostRowKeepsTheSameTextBaselineAsFoundRows() {
        mount()
        val foundLeft = leftOf("找得到的片子.mp4")
        val lostLeft = leftOf("已经删掉的片子.mp4")
        assertEquals("失联行的文字左边缘必须与正常行相同", foundLeft, lostLeft, 0.5f)
    }

    /** 行内容落在 16dp 页留白上：标题左边缘 = 16(留白) + 104(缩略图) + 10(间距)。 */
    @Test
    fun rowsStartOnTheLexiconLeftBaselineOfSixteenDp() {
        mount()
        val expected = 16f + 104f + 10f
        assertEquals("行内容必须从 16dp 起（与顶栏标题同一条竖线）", expected, leftOf("找得到的片子.mp4"), 0.5f)
        assertEquals("文件夹行同一条竖线", expected, leftOf("动画"), 0.5f)
    }

    /** 「新建收藏夹」不再是列表首行的一张卡（入口在顶栏 ＋）。 */
    @Test
    fun theNewFolderEntryIsNoLongerAListRow() {
        mount()
        composeRule.onNodeWithText("新建收藏夹").assertDoesNotExist()
        // 行本身还在：列表首行就是那个收藏夹
        composeRule.onNodeWithText("动画").assertExists()
    }

    /** 搜索只过滤当前这一层的行：命中留下的仍在同一条竖线上。 */
    @Test
    fun searchFiltersRowsWithoutMovingThem() {
        mount()
        val before = leftOf("找得到的片子.mp4")
        query = "已经删掉"
        composeRule.waitForIdle()
        composeRule.onNodeWithText("找得到的片子.mp4").assertDoesNotExist()
        composeRule.onNodeWithText("动画").assertDoesNotExist()
        assertEquals("过滤后剩下的行不许挪位", before, leftOf("已经删掉的片子.mp4"), 0.5f)
        // 空态文案要能区分「搜不到」与「还没收藏」
        query = "不存在的关键字"
        composeRule.waitForIdle()
        composeRule.onNodeWithText("没有匹配的收藏").assertExists()
        assertTrue(true)
    }
}
