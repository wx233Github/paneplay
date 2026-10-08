package com.guanlan.compare.feature.home

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.guanlan.compare.media.library.LibraryVideo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 目录白/黑名单门（`LibraryScope` + 两个持久化键）。
 *
 * 三条判据各自挡一类真坑：
 * ① **前缀必须落在路径分隔符上** —— 用裸 `startsWith(target)` 的话排除 `A/B` 会连带排掉 `A/B2`
 *    （用户会看到「我排除的目录，旁边那个同名前缀的也没了」）；
 * ② **白名单为空 = 不限制**，而不是"什么都不显示"（否则首次进入列表就是空的）；
 * ③ **排除优先于包含** —— 一个目录同时命中两边时，排除是用户更明确的意图。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LibraryScopeTest {

    private lateinit var preferences: android.content.SharedPreferences
    private lateinit var sut: LibraryUiPreferences

    @Before
    fun setUp() {
        preferences = ApplicationProvider.getApplicationContext<Context>()
            .getSharedPreferences("library_scope_test", Context.MODE_PRIVATE)
        preferences.edit().clear().commit()
        sut = LibraryUiPreferences(preferences)
    }

    private fun video(id: Long, folder: String) = LibraryVideo(
        id = id,
        uri = android.net.Uri.parse("content://media/external/video/media/$id"),
        displayName = "v$id.mp4",
        durationMs = 0L,
        sizeBytes = 0L,
        dateModifiedMs = 0L,
        folderPath = folder,
        width = 0,
        height = 0,
    )

    private val videos = listOf(
        video(1, "A"),
        video(2, "A/B"),
        video(3, "A/B2"),
        video(4, "C"),
    )

    @Test
    fun prefixMatchStopsAtThePathSeparator() {
        assertTrue(LibraryScope.matches("A/B", "A"))
        assertTrue(LibraryScope.matches("A", "A"))
        assertFalse("`A/B2` 不是 `A/B` 的子目录", LibraryScope.matches("A/B2", "A/B"))
    }

    @Test
    fun emptyWhitelistMeansNoRestrictionWhileNonEmptyOneKeepsOnlyThatSubtree() {
        assertEquals(
            listOf("A", "A/B", "A/B2", "C"),
            LibraryScope.filter(videos, included = emptySet(), excluded = emptySet())
                .map { it.folderPath },
        )
        assertEquals(
            listOf("A", "A/B", "A/B2"),
            LibraryScope.filter(videos, included = setOf("A"), excluded = emptySet())
                .map { it.folderPath },
        )
    }

    @Test
    fun exclusionWinsWhenBothListsCoverTheSameFolder() {
        // 白名单 `A` 自己保留；`A/B2` 因为**不等于 A/B、也不以 A/B/ 开头**而留下；
        // 只有 `A/B` 被排除掉 —— 这三行一起才说明「排除优先」与「前缀落在分隔符上」两件事同时成立。
        assertEquals(
            listOf("A", "A/B2"),
            LibraryScope.filter(videos, included = setOf("A"), excluded = setOf("A/B"))
                .map { it.folderPath },
        )
    }

    @Test
    fun encodeDecodeRoundTripsAndIsOrderStable() {
        val paths = setOf("C", "A/B", "A")

        // 换行分隔（目录名可能有逗号，但不可能有换行）
        assertEquals("A\nA/B\nC", LibraryScope.encode(paths))
        assertEquals(paths, LibraryScope.decode(LibraryScope.encode(paths)))
        // 空集合编成空串，谁也解不出东西
        assertEquals(emptySet<String>(), LibraryScope.decode(LibraryScope.encode(emptySet())))
        assertEquals(emptySet<String>(), LibraryScope.decode(null))
    }

    @Test
    fun bothScopeSettingsRoundTripThroughTheSamePrefsFile() {
        sut.setScopeIncluded(setOf("A/B"))
        sut.setScopeExcluded(setOf("C"))

        val reloaded = LibraryUiPreferences(preferences)

        assertEquals(setOf("A/B"), reloaded.scopeIncluded())
        assertEquals(setOf("C"), reloaded.scopeExcluded())
        // 两条各自独立：写一条不得把另一条覆盖成空
        sut.setScopeIncluded(emptySet())
        assertEquals(emptySet<String>(), LibraryUiPreferences(preferences).scopeIncluded())
        assertEquals(setOf("C"), LibraryUiPreferences(preferences).scopeExcluded())
    }

    @Test
    fun keysArePinnedBecauseRenamingThemSilentlyResetsUserSettings() {
        assertEquals("library_scope_included", LibraryUiPreferences.KEY_SCOPE_INCLUDED)
        assertEquals("library_scope_excluded", LibraryUiPreferences.KEY_SCOPE_EXCLUDED)
    }
}
