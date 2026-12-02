package com.paneplay.feature.home

import com.paneplay.hasSnippet
import com.paneplay.stripComments
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 删除视频的「乐观移除 + 可撤销窗口」接线门（用户 2026-11-04 拍板「乙」）。
 *
 * 这条链路的每一步都在不同的地方，编译器只能保证参数传了，保证不了**顺序**与**归宿**：
 * 先摘行再等窗口（否则还是"点了没反应"）、窗口过后才真删、撤销把行插回原位、
 * 删成功只做静默对账（不亮转圈）、失败/系统框取消都要还原。
 *
 * 反向实验见各条消息。
 */
class VideoDeletionWiringTest {
    private val activity = stripComments(
        File("src/main/java/com/paneplay/MainActivity.kt").readText(),
    )
    private val home = stripComments(
        File("src/main/java/com/paneplay/feature/home/HomeScreen.kt").readText(),
    )
    private val deletion = stripComments(
        File("src/main/java/com/paneplay/media/library/VideoDeletion.kt").readText(),
    )

    private fun body(name: String, stopAt: String): String {
        val start = activity.indexOf("fun $name(")
        assertTrue("MainActivity 里找不到 $name（改名要同步这枚门）", start >= 0)
        val end = activity.indexOf(stopAt, start)
        assertTrue("$name 的切片锚点失效：找不到 $stopAt", end > start)
        return activity.substring(start, end)
    }

    @Test
    fun rowsDisappearBeforeTheUndoWindowEvenStarts() {
        val request = body("requestDeleteVideos", "private fun commitStagedVideoDeletion()")
        val removeAt = request.indexOf("libraryVideos = withoutUris(libraryVideos, uris)")
        val delayAt = request.indexOf("delay(UndoPlaceholderWindowMs)")
        assertTrue(
            "删除确认后必须**先**把行从列表里摘掉（libraryVideos = withoutUris(...)），再等撤销窗口：" +
                "先等窗口就是不乐观移除，用户看到的还是「点了没反应」",
            removeAt >= 0 && delayAt >= 0 && removeAt < delayAt,
        )
        assertTrue(
            "窗口必须是那个共享常量（delay(UndoPlaceholderWindowMs)，与会话删除同一个 3.5s 口径）：" +
                "随手写个更短的数字等于把「还能反悔」变成「来不及反悔」",
            request.hasSnippet("delay(UndoPlaceholderWindowMs)"),
        )
        assertTrue(
            "撤销窗口开着时必须下发提示（videoDeleteNotice = VideoDeleteNotice(...)），" +
                "否则用户没有任何「还能反悔」的入口",
            request.indexOf("videoDeleteNotice = VideoDeleteNotice(") in 0 until delayAt,
        )
    }

    @Test
    fun filesAreDeletedOnlyAfterTheWindowCloses() {
        val commit = body("commitStagedVideoDeletion", "internal fun undoStagedVideoDeletion()")
        assertTrue(
            "窗口到点才真删：commit 里必须先取走暂存、再 performVideoDeletion(staged)",
            commit.indexOf("val staged = stagedVideoDeletion ?: return") >= 0 &&
                commit.indexOf("performVideoDeletion(staged)") > commit.indexOf("stagedVideoDeletion = null"),
        )
        val request = body("requestDeleteVideos", "private fun commitStagedVideoDeletion()")
        assertFalse(
            "撤销窗口开着时不许真删文件（requestDeleteVideos 里出现 VideoFileEditor.delete 就是把窗口做没了）",
            request.hasSnippet("VideoFileEditor.delete"),
        )
    }

    @Test
    fun undoPutsTheRowsBackInPlace() {
        val undo = body("undoStagedVideoDeletion", "private fun performVideoDeletion(")
        assertTrue(
            "撤销必须按原位插回：libraryVideos = restoreVideoRows(libraryVideos, staged.entries)",
            undo.hasSnippet("libraryVideos = restoreVideoRows(libraryVideos, staged.entries)"),
        )
        assertTrue(
            "撤销必须先取消提交作业，否则窗口到点仍然把文件删了",
            undo.hasSnippet("staged.commitJob?.cancel()"),
        )
        assertFalse(
            "撤销不许清空列表或重查（会把用户眼前那一屏整体挪位）",
            undo.hasSnippet("refreshLibrary("),
        )
    }

    @Test
    fun failedOrCancelledDeletesRestoreTheRows() {
        val direct = body("deleteVideosWithoutPrompt", "private val deleteVideosLauncher")
        assertTrue(
            "真删失败必须把行插回原位（行在确认那一刻就消失了，不还原就是凭空少一条）",
            direct.hasSnippet("libraryVideos = restoreVideoRows(libraryVideos, staged.entries)"),
        )
        val launcher = activity.substringAfter("private val deleteVideosLauncher")
        assertTrue(
            "系统删除框被取消时同样要还原",
            launcher.substringBefore("@Composable").hasSnippet(
                "libraryVideos = restoreVideoRows(libraryVideos, staged.entries)",
            ),
        )
        assertTrue(
            "删成功后只做静默对账：refreshLibrary(showIndicator = false)（转圈会让「已删完」看起来还没完）",
            activity.hasSnippet("refreshLibrary(showIndicator = false)"),
        )
        assertFalse(
            "旧的「等重查才算数」路径必须彻底消失（pendingDeleteUris 是它的标记）",
            activity.hasSnippet("pendingDeleteUris"),
        )
    }

    @Test
    fun theSnackbarOffersUndoAndIsDrivenByTheHostNotice() {
        assertTrue(
            "提示必须带「撤销」动作，并一直挂着直到宿主把通知置空：" +
                "业务侧走 helper `showActionReplacing(actionLabel = \"撤销\")`，" +
                "Indefinite 由 helper 的默认值钉住（避免每处调用点各写一遍时长）",
            home.hasSnippet("showActionReplacing(") &&
                home.hasSnippet("actionLabel = \"撤销\"") &&
                File("src/main/java/com/paneplay/ui/theme/TopLevelSnackbar.kt").readText()
                    .hasSnippet("SnackbarDuration.Indefinite"),
        )
        assertTrue(
            "点「撤销」要真的回调宿主（onUndoVideoDelete）",
            home.hasSnippet("if (result == SnackbarResult.ActionPerformed) onUndoVideoDelete()"),
        )
        assertTrue(
            "提示按宿主下发的批次号重启效果器（置空即收起），不能靠定时器猜",
            home.hasSnippet("LaunchedEffect(videoDeleteNotice?.token)"),
        )
        assertTrue(
            "两条纯逻辑必须落在 VideoDeletion.kt 这一处（withoutUris / restoreVideoRows）",
            deletion.hasSnippet("internal fun withoutUris(") &&
                deletion.hasSnippet("internal fun restoreVideoRows("),
        )
    }
}
