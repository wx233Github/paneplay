package com.paneplay.feature.home

import com.paneplay.hasSnippet
import com.paneplay.stripComments
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 「设置 → 关于」页 + 更新/联网的接线门（源码扫描）。
 *
 * 只能靠读源码判定的点：AboutSection 是否真的渲染了三分组与新行、SettingsAboutArgs/UpdateStatus
 * 是否定义、MainActivity 是否在启动时接上静默检查、UpdateChecker/UpdateInstaller 是否存在。
 */
class UpdateWiringTest {
    private val settingsDialog = stripComments(
        File("src/main/java/com/paneplay/ui/theme/SettingsDialog.kt").readText(),
    )
    private val settingsInputs = stripComments(
        File("src/main/java/com/paneplay/ui/theme/SettingsInputs.kt").readText(),
    )
    private val mainActivity = stripComments(
        File("src/main/java/com/paneplay/MainActivity.kt").readText(),
    )
    private val update = stripComments(
        File("src/main/java/com/paneplay/update/UpdateSupport.kt").readText(),
    )

    @Test
    fun aboutSectionRendersTheThreeGroupsAndRows() {
        assertTrue("必须重写 AboutSection", settingsDialog.hasSnippet("private fun AboutSection("))
        assertTrue("必须用卡内标题分组卡", settingsDialog.hasSnippet("AboutGroupCard("))
        for (label in listOf(
            "应用信息", "更新", "反馈与致谢", "架构", "安卓版本", "应用日志",
            "检查更新", "更新通道", "启动时自动检查"
        )) {
            assertTrue("关于页缺少「$label」", settingsDialog.hasSnippet(label))
        }
    }

    @Test
    fun aboutArgsAndUpdateStatusAreDefined() {
        assertTrue(settingsInputs.hasSnippet("class SettingsAboutArgs("))
        assertTrue(settingsInputs.hasSnippet("sealed interface UpdateStatus"))
    }

    @Test
    fun mainActivityWiresStartupCheckAndChannel() {
        assertTrue(mainActivity.hasSnippet("maybeAutoCheckUpdate("))
        assertTrue(mainActivity.hasSnippet("settingsPrefs.updateChannel()"))
        assertTrue(mainActivity.hasSnippet("SettingsAboutArgs("))
    }

    @Test
    fun updateCheckerAndInstallerExist() {
        assertTrue(update.hasSnippet("object UpdateChecker"))
        assertTrue(update.hasSnippet("object UpdateInstaller"))
        assertTrue(update.hasSnippet("fun compareVersions("))
    }
}
