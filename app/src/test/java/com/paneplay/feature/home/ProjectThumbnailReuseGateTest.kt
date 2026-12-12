package com.paneplay.feature.home

import com.paneplay.functionBody
import com.paneplay.hasSnippet
import com.paneplay.stripComments
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 会话卡缩略图「排序/换会话后不更新」的回归门（A 档：涉及状态复用、且 design-log 已有同型复发）。
 *
 * 真 bug 的机制（docs/design-log/library.md:1071）：
 * `produceState(initialValue = 缓存, key)` 的实现是 `remember{ mutableStateOf(initialValue) } + LaunchedEffect(key)`
 * ——key 变了只重启 producer，**状态对象仍是原来那个**，块内 `if (value == null)` 读到的是上一张已存在的图，
 * 于是什么都不做；会话横条 `LazyRow` 又无 key，换序/换会话后同一槽位复用旧状态 → 标题变了、缩略图不变。
 *
 * 判据是「用没用错 API、有没有给身份 key」，编译器管不到，故落源码扫描门。
 */
class ProjectThumbnailReuseGateTest {
    private val home = stripComments(
        File("src/main/java/com/paneplay/feature/home/HomeScreen.kt").readText(),
    )
    private val library = stripComments(
        File("src/main/java/com/paneplay/feature/home/VideoLibraryTab.kt").readText(),
    )
    private val activity = stripComments(
        File("src/main/java/com/paneplay/MainActivity.kt").readText(),
    )
    private val settings = stripComments(
        File("src/main/java/com/paneplay/settings/SettingsPreferences.kt").readText(),
    )
    private val settingsDialog = stripComments(
        File("src/main/java/com/paneplay/ui/theme/SettingsDialog.kt").readText(),
    )

    @Test
    fun projectThumbnailRebuildsStateByCoverUriInsteadOfProduceState() {
        val body = functionBody(home, "ProjectThumbnail")
        assertTrue(
            "缩略图状态必须按 cacheKey 重建：remember(cacheKey){ mutableStateOf(...) }，" +
                "否则换序/换会话后复用旧状态、顶着上一张图",
            body.hasSnippet("remember(cacheKey)"),
        )
        assertTrue(
            "必须用 LaunchedEffect(cacheKey) 触发加载",
            body.hasSnippet("LaunchedEffect(cacheKey)"),
        )
        assertFalse(
            "ProjectThumbnail 不得再用 produceState：key 变只重启 producer、状态对象不变 → 缩略图不更新",
            body.hasSnippet("produceState<") || body.hasSnippet("produceState("),
        )
    }

    @Test
    fun sessionsStripKeysCardsBySessionId() {
        assertTrue(
            "会话横条 LazyRow 的 items 必须按 session.id 给 key，换序后卡片缩略图状态才跟身份走",
            home.hasSnippet("key = { sessions[it].id }"),
        )
    }

    @Test
    fun allFilesAccessEntryIsRenderedInLibrary() {
        assertTrue(
            "设置 → 媒体库组必须有「所有文件访问」开关行（2026-12-13 由入口行改成常显开关）",
            settingsDialog.hasSnippet("SettingsSwitchRow(") &&
                settingsDialog.hasSnippet("\"所有文件访问\""),
        )
        assertTrue(
            "开关状态必须接真实授权态，且变化时回调宿主（Android 无应用自撤销的 API，开/关都跳系统设置）",
            settingsDialog.hasSnippet("checked = allFilesAccess") &&
                settingsDialog.hasSnippet("if (want != allFilesAccess) onRequestAllFilesAccess()"),
        )
        assertTrue(
            "副标题要说明依赖该权限的用途（隐藏目录与 .nomedia 目录的视频）",
            settingsDialog.hasSnippet("隐藏目录与 .nomedia 目录里的视频也能扫到"),
        )
        assertFalse(
            "入口不应再在视频库溢出菜单/页面里重复一条（避免同一动作两个入口）",
            library.hasSnippet("授予「所有文件访问」…") || library.hasSnippet("AllFilesAccessCard("),
        )
    }

    @Test
    fun allFilesOnboardingDialogIsShownOnceAndSharedCopy() {
        assertTrue(
            "开屏一次性弹窗必须有：标题与「去开启」按钮",
            activity.hasSnippet("允许所有文件访问") && activity.hasSnippet("去开启"),
        )
        assertTrue(
            "弹窗正文与媒体库入口共用同一句",
            activity.hasSnippet("隐藏目录和 .nomedia 目录里的视频，授权后才能扫描到。"),
        )
        assertTrue(
            "必须读一次性标记，避免每次都弹",
            activity.hasSnippet("settingsPrefs.allFilesOnboardShown()"),
        )
        assertTrue(
            "去开启/以后再说都要记为已展示",
            activity.hasSnippet("setAllFilesOnboardShown(true)"),
        )
        assertTrue(
            "点「去开启」要真的跳系统设置",
            activity.hasSnippet("requestAllFilesAccess()"),
        )
        assertTrue(
            "一次性标记要落持久化键",
            settings.hasSnippet("K_ALLFILES_ONBOARD_SHOWN"),
        )
    }
}
