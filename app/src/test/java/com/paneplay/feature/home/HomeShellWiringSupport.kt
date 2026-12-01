package com.paneplay.feature.home


import com.paneplay.functionBody
import com.paneplay.stripComments
import com.paneplay.ui.theme.destinationSwitchDurationMs
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test


/**
 * 首页接线门的**源码底座**：把被扫的 7 个源文件读一次，供各个分主题的门共享。
 *
 * 拆分背景见 `docs/plans/2026-12-01-test-gate-inventory.md`：原单文件 83 个用例、80 次读源码，
 * 改任何相邻功能都要动那一个文件。判据一条没改，只是按主题分到 5 个类里。
 */
abstract class HomeShellWiringSupport {
    protected val home = File("src/main/java/com/paneplay/feature/home/HomeScreen.kt").readText()
    protected val library = File("src/main/java/com/paneplay/feature/home/VideoLibraryTab.kt").readText()
    protected val main = File("src/main/java/com/paneplay/MainActivity.kt").readText()
    protected val export = File("src/main/java/com/paneplay/MainActivityExport.kt").readText()
    protected val query = File("src/main/java/com/paneplay/media/library/VideoLibraryQuery.kt").readText()
    protected val manifest = File("src/main/AndroidManifest.xml").readText()
    protected val tree = File("src/main/java/com/paneplay/feature/home/FolderTreeList.kt").readText()
}
