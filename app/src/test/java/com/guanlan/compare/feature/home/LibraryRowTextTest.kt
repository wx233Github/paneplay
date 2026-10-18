package com.guanlan.compare.feature.home

import com.guanlan.compare.media.library.LibraryVideo
import com.guanlan.compare.ui.format.DisplayFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.junit.Test

/**
 * 行副标题合成门（`libraryRowSubtitle`）。
 *
 * 两条最要紧的判据：
 * ① **顺序固定**：`Set` 的迭代顺序是插入序，而插入序取决于用户点开关的先后 ——
 *    不钉住顺序的话，同样一组开关在不同机型上会排出不同的副标题。
 * ② **全关时返回 null**（而不是空串）：空串会让调用方画一行空 `Text`，行高忽高忽低。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LibraryRowTextTest {

    private fun video(
        name: String = "movie.mp4",
        size: Long = 1_000_000L,
        date: Long = 1_700_000_000_000L,
        duration: Long = 65_000L,
        folder: String = "Movies",
        width: Int = 1920,
        height: Int = 1080,
    ) = LibraryVideo(
        id = 1,
        uri = android.net.Uri.parse("content://media/external/video/media/1"),
        displayName = name,
        durationMs = duration,
        sizeBytes = size,
        dateModifiedMs = date,
        folderPath = folder,
        width = width,
        height = height,
    )

    @Test
    fun defaultFieldsProduceTheSameTextAsBeforeTheRefactor() {
        val v = video()

        // 默认集合 = 缩略图 + 时长 + 大小 + 日期；副标题只有后两项参与
        assertEquals(
            "${DisplayFormat.size(v.sizeBytes)} · ${DisplayFormat.date(v.dateModifiedMs)}",
            libraryRowSubtitle(v, LibraryDisplayField.DEFAULT),
        )
    }

    @Test
    fun allFieldsOffYieldsNullRatherThanAnEmptyString() {
        assertNull(libraryRowSubtitle(video(), emptySet()))
    }

    @Test
    fun orderIsFixedRegardlessOfSetIterationOrder() {
        val v = video()
        val a = linkedSetOf(
            LibraryDisplayField.PATH,
            LibraryDisplayField.RESOLUTION,
            LibraryDisplayField.SIZE,
            LibraryDisplayField.DATE,
        )
        val b = linkedSetOf(
            LibraryDisplayField.DATE,
            LibraryDisplayField.SIZE,
            LibraryDisplayField.PATH,
            LibraryDisplayField.RESOLUTION,
        )

        val text = libraryRowSubtitle(v, a)
        assertEquals("插入顺序不同不得改变输出", text, libraryRowSubtitle(v, b))
        assertTrue(text!!.startsWith(DisplayFormat.size(v.sizeBytes)!!))
    }

    @Test
    fun extensionResolutionAndPathComeFromTheRowItself() {
        val v = video(name = "clip.MKV", folder = "A/B", width = 3840, height = 2160)

        assertEquals(
            "MKV · 3840×2160 · A/B",
            libraryRowSubtitle(
                v,
                setOf(
                    LibraryDisplayField.EXTENSION,
                    LibraryDisplayField.RESOLUTION,
                    LibraryDisplayField.PATH,
                ),
            ),
        )
    }

    @Test
    fun nameWithoutExtensionContributesNothing() {
        assertNull(
            libraryRowSubtitle(
                video(name = "no-extension", size = 0L, date = 0L),
                setOf(LibraryDisplayField.EXTENSION),
            ),
        )
    }

    @Test
    fun progressAppearsOnlyWhenThereIsARealPosition() {
        val v = video(duration = 65_000L)
        val withProgress = libraryRowSubtitle(
            v,
            setOf(LibraryDisplayField.PROGRESS),
            progressMs = 30_000L,
        )
        // 时长格式沿用 `DisplayFormat.duration` 的既有口径（分不补零：`0:30`、`1:05`），
        // 与缩略图角标同一份实现 —— 不另造一套补零写法。
        assertEquals("已看 0:30 / 1:05", withProgress)

        // 没看过（null）与 0 位置都不出一项 —— 否则每行都挂一句「已看 00:00」
        assertNull(libraryRowSubtitle(v, setOf(LibraryDisplayField.PROGRESS), progressMs = null))
        assertNull(libraryRowSubtitle(v, setOf(LibraryDisplayField.PROGRESS), progressMs = 0L))
    }

    @Test
    fun emptyFolderPathFallsBackToTheStorageRootName() {
        assertEquals(
            "内部存储",
            libraryRowSubtitle(video(folder = ""), setOf(LibraryDisplayField.PATH)),
        )
    }

    /**
     * 帧率文案：整档去小数、非整档保留两位 —— **不把 23.976 抹成 24**。
     *
     * 抹平会掩盖「这片不是整 24」这个事实，而补帧/超分判读恰恰要看它；用户要的「24.000 去小数」
     * 只对真整档成立。
     */
    @Test
    fun frameRateKeepsFractionalRatesAndDropsTrailingZerosOnExactOnes() {
        assertEquals("24fps", frameRateText(24f))
        assertEquals("25fps", frameRateText(25f))
        assertEquals("30fps", frameRateText(30f))
        assertEquals("24fps", frameRateText(24.0004f))
        assertEquals("23.98fps", frameRateText(23.976f))
        assertEquals("29.97fps", frameRateText(29.97f))
        assertEquals("59.94fps", frameRateText(59.94f))
        assertEquals("23.5fps", frameRateText(23.5f))
    }

    /** 读不到帧率时**整项不显示**（与「播放进度」同一口径），不是画一个空位。 */
    @Test
    fun unknownFrameRateContributesNothing() {
        val fields = setOf(LibraryDisplayField.FRAME_RATE)
        assertNull(libraryRowSubtitle(video(), fields, frameRate = null))
        assertNull(libraryRowSubtitle(video(), fields, frameRate = 0f))
        assertNull(libraryRowSubtitle(video(), fields, frameRate = -24f))
        assertNull(libraryRowSubtitle(video(), fields, frameRate = Float.NaN))
        assertEquals("24fps", libraryRowSubtitle(video(), fields, frameRate = 24f))
    }

    /** 帧率的位置在**日期之后**（用户给的示例：`292.3MB · 2026/9/25 · 24fps`）。 */
    @Test
    fun frameRateSitsRightAfterTheDate() {
        val v = video()
        assertEquals(
            "${DisplayFormat.size(v.sizeBytes)} · ${DisplayFormat.date(v.dateModifiedMs)} · 24fps",
            libraryRowSubtitle(
                v,
                setOf(
                    LibraryDisplayField.SIZE,
                    LibraryDisplayField.DATE,
                    LibraryDisplayField.FRAME_RATE,
                ),
                frameRate = 24f,
            ),
        )
    }
}
