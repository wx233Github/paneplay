package com.guanlan.compare.feature.home

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.guanlan.compare.media.library.VideoSort
import com.guanlan.compare.media.library.VideoSortField
import org.junit.Assert.assertEquals
import com.guanlan.compare.stripComments
import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 视频库视图设置门。
 *
 * 两条判据各自挡一类真坑：
 * 1. **缺省值**——「默认列表 / 默认平铺 / 默认日期新→旧 / 隐藏目录默认关」是用户口径，
 *    改缺省会被这条抓住；
 * 2. **键名与枚举名是存档契约**——按 `name` 存，改键名或改枚举名都会让老设置**静默回落**
 *    （不报错、只是回到默认），故这里把 4 个键的字面值也钉住。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LibraryUiPreferencesTest {

    private lateinit var preferences: android.content.SharedPreferences
    private lateinit var sut: LibraryUiPreferences

    @Before
    fun setUp() {
        val context: Context = ApplicationProvider.getApplicationContext()
        preferences = context.getSharedPreferences("test_library_ui", Context.MODE_PRIVATE)
        preferences.edit().clear().commit()
        sut = LibraryUiPreferences(preferences)
    }

    @Test
    fun defaultsMatchTheAgreedInitialState() {
        assertEquals(LibraryViewMode.LIST, sut.viewMode())
        assertEquals(LibraryContentMode.FLAT, sut.contentMode())
        assertEquals(VideoSort.DEFAULT, sut.sort())
        // 「隐藏文件/目录」缺省 = **显示隐藏项**（用户 2026-11-17 反转语义：
        // 界面开关叫「隐藏文件/目录」，打开才是隐藏，故数据层缺省为 true = 包含）
        assertTrue(sut.indexHidden())
        // 「忽略 .nomedia」缺省关 —— 注意它的含义是**默认不忽略**（对齐 only_player）
        assertFalse(sut.ignoreNoMedia())
    }

    @Test
    fun everySettingRoundTripsThroughAStoryInstance() {
        sut.setViewMode(LibraryViewMode.GRID)
        sut.setContentMode(LibraryContentMode.FOLDER)
        sut.setSort(VideoSort(VideoSortField.NAME, ascending = true))
        // 往**非缺省**方向写一次，才能证明往返真的走了读写而不是「读到的正好是缺省」
        sut.setIndexHidden(false)
        sut.setIgnoreNoMedia(true)

        val reloaded = LibraryUiPreferences(preferences)

        assertEquals(LibraryViewMode.GRID, reloaded.viewMode())
        assertEquals(LibraryContentMode.FOLDER, reloaded.contentMode())
        assertEquals(VideoSort(VideoSortField.NAME, ascending = true), reloaded.sort())
        assertFalse(reloaded.indexHidden())
        assertTrue(reloaded.ignoreNoMedia())
    }

    @Test
    fun unknownStoredValuesFallBackToDefaultsInsteadOfCrashing() {
        preferences.edit()
            .putString(LibraryUiPreferences.KEY_VIEW_MODE, "CAROUSEL")
            .putString(LibraryUiPreferences.KEY_CONTENT_MODE, "TREE")
            .putString(LibraryUiPreferences.KEY_SORT_FIELD, "RANDOM")
            .commit()

        assertEquals(LibraryViewMode.DEFAULT, sut.viewMode())
        assertEquals(LibraryContentMode.DEFAULT, sut.contentMode())
        assertEquals(VideoSort.DEFAULT, sut.sort())
    }

    @Test
    fun keysArePinnedBecauseRenamingThemSilentlyResetsUserSettings() {
        assertEquals("library_view_mode", LibraryUiPreferences.KEY_VIEW_MODE)
        assertEquals("library_content_mode", LibraryUiPreferences.KEY_CONTENT_MODE)
        assertEquals("library_sort_field", LibraryUiPreferences.KEY_SORT_FIELD)
        assertEquals("library_sort_ascending", LibraryUiPreferences.KEY_SORT_ASCENDING)
        assertEquals("library_folder_view_mode", LibraryUiPreferences.KEY_FOLDER_VIEW_MODE)
        assertEquals("library_display_fields", LibraryUiPreferences.KEY_DISPLAY_FIELDS)
        // 2026-11-17 语义反转时**有意换键**：旧键存的是反义值，复用会让老存档的表现与开关标签相反
        assertEquals("library_index_hidden_v2", LibraryUiPreferences.KEY_INDEX_HIDDEN)
        assertEquals("library_ignore_nomedia", LibraryUiPreferences.KEY_IGNORE_NOMEDIA)
    }

    /**
     * 两个开关是**彼此独立**的轴：合成一条时用户没法表达「只忽略 .nomedia、但仍显示点目录」。
     *
     * 这条同时挡「把 `ignoreNoMedia` 写成 `indexHidden` 的别名」这种回退 —— 那种写法编译通过、
     * 界面上两个开关还会联动，只有这条门能判出来。
     */
    @Test
    fun theTwoHiddenFolderSwitchesAreIndependentAxes() {
        sut.setIgnoreNoMedia(true)
        assertTrue("只开「忽略 .nomedia」后它自己为真", sut.ignoreNoMedia())
        assertTrue("它不得顺手改「隐藏文件/目录」（两个轴独立，缺省仍是包含隐藏项）", sut.indexHidden())

        sut.setIndexHidden(false)
        sut.setIgnoreNoMedia(false)
        assertFalse("关掉 .nomedia 那个不得影响点目录这个", sut.indexHidden())
        assertFalse(sut.ignoreNoMedia())
    }

    /**
     * 旧的合并键 `library_include_hidden` 必须彻底消失。
     *
     * 它复活就等于两个轴又被合成一条；新键名抄错成旧键不会编译失败，只会静默回落默认值。
     */
    @Test
    fun theMergedHiddenFolderKeyStaysGone() {
        val source = File("src/main/java/com/guanlan/compare/feature/home/LibraryViewState.kt").readText()
        assertFalse(
            "旧的合并键 `library_include_hidden` 不得再出现（拆分后只应有 library_index_hidden " +
                "与 library_ignore_nomedia）。 判据必须**剥注释**：说明「旧键已删」的那段注释" +
                "本身就会带上这个名字。",
            stripComments(source).contains("library_include_hidden"),
        )
    }

    @Test
    fun viewAndContentModesAreIndependent() {
        // 两个维度正交：文件夹模式下的网格也必须能成立（合并成一个枚举会丢掉这一态）
        sut.setContentMode(LibraryContentMode.FOLDER)
        sut.setViewMode(LibraryViewMode.GRID)

        assertEquals(LibraryContentMode.FOLDER, sut.contentMode())
        assertEquals(LibraryViewMode.GRID, sut.viewMode())
    }

    @Test
    fun displayFieldsTellAbsentKeyApartFromAllOff() {
        // 键不存在 = 默认集合（与重构前的行内观感一致）
        assertEquals(LibraryDisplayField.DEFAULT, sut.displayFields())

        // **空串 = 用户把开关全关了**：与「键不存在」必须区分，否则「全关」根本表达不出来
        preferences.edit().putString(LibraryUiPreferences.KEY_DISPLAY_FIELDS, "").commit()
        assertTrue("键存在但为空 → 空集合（全关）", sut.displayFields().isEmpty())

        // 不认识的项丢弃，认识的保留（改枚举名只少一项，不让整份设置回落）
        preferences.edit().putString(LibraryUiPreferences.KEY_DISPLAY_FIELDS, "PATH,NOPE").commit()
        assertEquals(setOf(LibraryDisplayField.PATH), sut.displayFields())
    }

    @Test
    fun folderAndVideoLayoutsAreStoredIndependently() {
        sut.setViewMode(LibraryViewMode.GRID)
        sut.setFolderViewMode(LibraryViewMode.LIST)

        val reloaded = LibraryUiPreferences(preferences)

        assertEquals(LibraryViewMode.GRID, reloaded.viewMode())
        assertEquals(LibraryViewMode.LIST, reloaded.folderViewMode())
    }
}
