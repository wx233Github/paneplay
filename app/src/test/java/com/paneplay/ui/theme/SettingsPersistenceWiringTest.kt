package com.paneplay.ui.theme

import com.paneplay.stripComments
import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import com.paneplay.hasSnippet

/**
 * 设置项接线门（阶段 10）。
 *
 * 本任务新增的偏好键，每一条都要能回答两个问题：**改了存了吗**、**重进读回了吗**。
 * 只写不读 =「改完设置重进又变回去」；只读不写 = 设置项是个死的 —— 两种都编译得过、
 * 都只能看症状，故用源码门把它们钉住。
 *
 * 判据一律在**剥掉注释**的源码上算（本会话反复踩到「注释里写着同样的字面量」）。
 */
class SettingsPersistenceWiringTest {

    private val main = File("src/main/java/com/paneplay/MainActivity.kt").readText()


    /**
     * 底栏观感：写与读都必须存在，且**按枚举名存**。
     *
     * 按名字存是既有口径（`ComparisonDisplayMode` 也是按 `name` 存）：改成序号的话，
     * 将来往 `BottomBarStyle` 中间插一档，老存档会静默变成相邻档位。
     */
    @Test
    fun bottomBarStyleIsWrittenReadBackAndStoredByName() {
        val code = stripComments(main)
        assertTrue(
            "改了底栏观感必须落盘（只改状态的话，重进 App 又回到默认档）",
            code.hasSnippet("putString(BOTTOM_BAR_STYLE_KEY, style.name)"),
        )
        assertTrue(
            "启动必须读回（只写不读与压根没存，用户看到的是同一个症状）",
            code.hasSnippet("getString(BOTTOM_BAR_STYLE_KEY, null)"),
        )
        assertTrue(
            "必须按**枚举名**存：按序号存的话，将来往枚举中间插一档会让老存档静默错档",
            code.hasSnippet("putString(BOTTOM_BAR_STYLE_KEY, style.name)") &&
                code.hasSnippet("BottomBarStyle.fromStoredValue("),
        )
    }

    /**
     * 视频库那 4 个设置只能经 `LibraryUiPreferences` 读写。
     *
     * 裸字面量出现在界面层 = 两处各存一份键（改一处另一处静默失效），而且第二个来源一旦写成
     * 别的 prefs 文件，用户的所有库设置会「分成两半」，看起来像随机丢失。
     */
    @Test
    fun librarySettingsGoThroughTheSingleWrapperOnTheSamePrefsFile() {
        val code = stripComments(main)
        // 清单必须是**当前**键集合：拆键/改名后若忘了同步，被删的旧键还留在这里（判据恒真），
        // 而新增的键根本没人守 —— 2026-10-07 把 `library_sort` 拆成 field + ascending、
        // 把 `library_include_hidden` 拆成两条、又新增了文件夹布局与显示项，清单同步过一次。
        for (raw in listOf(
            "library_view_mode",
            "library_folder_view_mode",
            "library_content_mode",
            "library_sort_field",
            "library_sort_ascending",
            "library_display_fields",
            "library_index_hidden",
            "library_ignore_nomedia",
        )) {
            assertFalse(
                " 界面层不得直接写偏好字面量 `$raw`：键归 `LibraryUiPreferences` 一处管，" +
                    "两处各写一份会在改键名时只改到一半",
                code.contains(raw),
            )
        }
        assertTrue(
            "必须用 Activity 自己那份 prefs（`getPreferences(MODE_PRIVATE)`）：另开一个文件会让" +
                "「主题/解码/手势/库设置」分成两半，备份与清理各管一半",
            code.hasSnippet("LibraryUiPreferences(getPreferences(MODE_PRIVATE))"),
        )
        for (readBack in listOf(
            "prefs.viewMode()",
            "prefs.folderViewMode()",
            "prefs.contentMode()",
            "prefs.sort()",
            "prefs.displayFields()",
            "prefs.indexHidden()",
            "prefs.ignoreNoMedia()",
        )) {
            assertTrue("启动必须把 `$readBack` 读回，否则首帧顶栏档位与存档不一致（要先闪一下默认档）", code.contains(readBack))
        }
        for (write in listOf(
            "setViewMode(",
            "setFolderViewMode(",
            "setContentMode(",
            "setSort(",
            "setDisplayFields(",
            "setIndexHidden(",
            "setIgnoreNoMedia(",
        )) {
            assertTrue("库设置项变更必须写盘：缺 `$write` 就是「改完重进变回去」", code.hasSnippet("libraryUiPreferences?.$write"))
        }
    }

    /**
     * 隐藏目录的**两个**开关的默认态。2026-11-17 用户反转了第一条的语义，两者不再「同为关」：
     * - 「隐藏文件/目录」界面默认**关**，对应数据层 `indexHidden` 缺省 **true（包含隐藏项）**；
     * - 「忽略 .nomedia」缺省 **false = 不忽略**（对齐 only_player）。
     *
     * 默认值在 `LibraryUiPreferences` 里，而界面文案承诺了默认态 —— 两处不一致时用户第一眼
     * 看到的就是错的状态（且这两项都会改变文件系统扫描的范围）。
     */
    @Test
    fun hiddenFolderIndexingSwitchesDefaultsArePinned() {
        val prefs = File("src/main/java/com/paneplay/feature/home/LibraryViewState.kt").readText()
        assertTrue(
            "「隐藏文件/目录」数据层必须缺省 true = 默认显示隐藏项" +
                "（界面 `checked = !indexHidden` 才是关，缺省值就在 getBoolean 第二参数）",
            prefs.hasSnippet("getBoolean(KEY_INDEX_HIDDEN, true)"),
        )
        assertTrue("设置项要能真的改到它（写入口）", prefs.hasSnippet("putBoolean(KEY_INDEX_HIDDEN"))
        assertTrue(
            "「忽略 .nomedia」缺省 false —— 它的含义是**默认不忽略**（对齐 only_player）",
            prefs.hasSnippet("getBoolean(KEY_IGNORE_NOMEDIA, false)"),
        )
        assertTrue("设置项要能真的改到它（写入口）", prefs.hasSnippet("putBoolean(KEY_IGNORE_NOMEDIA"))
        // 语义反转还要求界面那一侧真的取反：只改数据层缺省而不改 `checked`，
        // 开关会显示成「默认已隐藏」，与用户要求正好相反。
        val library = File("src/main/java/com/paneplay/feature/home/VideoLibraryTab.kt").readText()
        assertTrue(
            "菜单里的开关必须按取反显示（checked = !state.indexHidden），否则默认态是反的",
            library.hasSnippet("Switch(checked = !state.indexHidden, onCheckedChange = null)"),
        )
    }
}
