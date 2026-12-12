package com.paneplay.feature.home

import com.paneplay.media.library.LibraryVideo
import com.paneplay.ui.format.DisplayFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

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
    /** 把条目拼成一行（实现里只有 `libraryRowSubtitleItems` 一份数据，行文本只是它的拼接形式）。 */
    private fun flatSubtitle(
        video: LibraryVideo,
        fields: Set<LibraryDisplayField>,
        frameRate: Float? = null,
        resolution: Pair<Int, Int>? = null,
    ): String? = libraryRowSubtitleItems(video, fields, frameRate, resolution)
        .takeIf { it.isNotEmpty() }
        ?.joinToString(" ") { it.text }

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

    /** 标题默认只显示文件名（去掉扩展名）；开了「扩展名」才在标题后面补一个浅色尾巴。 */
    @Test
    fun titleDropsExtensionByDefaultAndAppendsItWhenEnabled() {
        val v = video(name = "存在感 07.mkv")

        assertEquals("默认标题只留文件名", "存在感 07", libraryRowTitle(v, LibraryDisplayField.DEFAULT).text)

        val withExtension = libraryRowTitle(v, LibraryDisplayField.DEFAULT + LibraryDisplayField.EXTENSION)
        assertEquals("扩展名直接接在标题后（不加空格）", "存在感 07.MKV", withExtension.text)
    }

    /** 图标排版（方案 H）按同一份条目渲染：字段与文案一一对应，顺序与枚举声明一致。 */
    @Test
    fun iconStyleItemsFollowTheDeclaredOrder() {
        val v = video(name = "clip.mkv", folder = "A/B")
        val items = libraryRowSubtitleItems(
            v,
            setOf(
                LibraryDisplayField.PATH,
                LibraryDisplayField.RESOLUTION,
                LibraryDisplayField.SIZE,
                LibraryDisplayField.FRAME_RATE,
                LibraryDisplayField.DATE,
            ),
            frameRate = 24f,
            resolution = 3840 to 2160,
        )
        assertEquals(
            listOf(
                LibraryDisplayField.SIZE,
                LibraryDisplayField.DATE,
                LibraryDisplayField.FRAME_RATE,
                LibraryDisplayField.RESOLUTION,
                LibraryDisplayField.PATH,
            ),
            items.map { it.field },
        )
        // 文案与顺序一起钉住：分段方式变了，信息量不能变
        assertEquals(
            listOf(
                DisplayFormat.size(v.sizeBytes),
                DisplayFormat.date(v.dateModifiedMs),
                "24fps",
                "3840×2160",
                "A/B",
            ),
            items.map { it.text },
        )
    }

    /** 扩展名从副标题搬到标题后：副标题里不得再出现它，否则同一个文件说两遍。 */
    @Test
    fun extensionIsNoLongerPartOfTheSubtitle() {
        val v = video(name = "movie.mkv")
        val subtitle = flatSubtitle(v, setOf(LibraryDisplayField.EXTENSION))
        assertNull("只开扩展名时副标题应为空", subtitle)
    }

    @Test
    fun defaultFieldsProduceTheSameTextAsBeforeTheRefactor() {
        val v = video()

        // 默认集合 = 缩略图 + 时长 + 大小 + 日期；副标题只有后两项参与
        assertEquals(
            "${DisplayFormat.size(v.sizeBytes)} ${DisplayFormat.date(v.dateModifiedMs)}",
            flatSubtitle(v, LibraryDisplayField.DEFAULT),
        )
    }

    @Test
    fun allFieldsOffYieldsNullRatherThanAnEmptyString() {
        assertNull(flatSubtitle(video(), emptySet()))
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

        val text = flatSubtitle(v, a)
        assertEquals("插入顺序不同不得改变输出", text, flatSubtitle(v, b))
        assertTrue(text!!.startsWith(DisplayFormat.size(v.sizeBytes)!!))
    }

    @Test
    fun extensionResolutionAndPathComeFromTheRowItself() {
        val v = video(name = "clip.MKV", folder = "A/B", width = 3840, height = 2160)

        // 扩展名已搬到标题后面（用户 2026-12-12），副标题只剩分辨率与路径。
        assertEquals(
            "3840×2160 A/B",
            flatSubtitle(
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
            flatSubtitle(
                video(name = "no-extension", size = 0L, date = 0L),
                setOf(LibraryDisplayField.EXTENSION),
            ),
        )
    }

    /**
     * 「播放进度」显示项**不进副标题**（2026-11-02 用户拍板）：它改画成缩略图里的进度条，
     * 换算在 [thumbnailProgressFraction]。这里守的是两半：副标题不再出「已看…」，
     * 比例只在「真的看过」且「时长可用」时才非空。
     */
    @Test
    fun progressIsDrawnAsABarInsteadOfSubtitleText() {
        val v = video(duration = 65_000L)
        // 哪怕开了「播放进度」这一项，副标题里也不该再出现「已看」——那会与进度条重复
        assertNull(
            "副标题不再承载播放进度（改画缩略图进度条）",
            flatSubtitle(v, setOf(LibraryDisplayField.PROGRESS)),
        )

        assertEquals(0.5f, thumbnailProgressFraction(30_000L, 60_000L)!!, 0.001f)
        // 没看过（null）与 0 位置都不画条 —— 否则每格都挂一条空轨道
        assertNull(thumbnailProgressFraction(null, 65_000L))
        assertNull(thumbnailProgressFraction(0L, 65_000L))
        // 时长读不到时算不出比例：不画，而不是画满格骗人
        assertNull(thumbnailProgressFraction(30_000L, 0L))
        // 越界保护：位置比总时长还大时按满格画
        assertEquals(1f, thumbnailProgressFraction(90_000L, 65_000L)!!, 0.001f)
    }

    @Test
    fun emptyFolderPathFallsBackToTheStorageRootName() {
        assertEquals(
            "内部存储",
            flatSubtitle(video(folder = ""), setOf(LibraryDisplayField.PATH)),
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
        assertNull(flatSubtitle(video(), fields, frameRate = null))
        assertNull(flatSubtitle(video(), fields, frameRate = 0f))
        assertNull(flatSubtitle(video(), fields, frameRate = -24f))
        assertNull(flatSubtitle(video(), fields, frameRate = Float.NaN))
        assertEquals("24fps", flatSubtitle(video(), fields, frameRate = 24f))
    }

    /** 帧率的位置在**日期之后**（用户给的示例：`292.3MB 2026/9/25 24fps`，分隔符已由 `·` 改空格）。 */
    @Test
    fun frameRateSitsRightAfterTheDate() {
        val v = video()
        assertEquals(
            "${DisplayFormat.size(v.sizeBytes)} ${DisplayFormat.date(v.dateModifiedMs)} 24fps",
            flatSubtitle(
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
