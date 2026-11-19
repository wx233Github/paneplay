package com.guanlan.compare.media.library

import android.graphics.Bitmap
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 缩略图读取链路的**逐档降级**必须真的成立。
 *
 * 背景（用户 2026-11-15）：「缩略图左上角的刷新图标按了也没有啥作用，反而我切到了历史页缩略图就出来了」。
 * 根因不是刷新按钮坏了，而是列表走的链路比历史页少一档 —— 录屏这类既没有内嵌封面、系统媒体库又给不出
 * 缩略图的文件，列表永远拿不到图。修法是**同一个入口逐档降级**，于是「第几档先试、失败了降到哪一档、
 * 什么时候不再试」就成了必须锁住的行为：写错不会崩，只会让某些片子永远显示占位。
 *
 * 三档用注入的假实现（真实现分别要系统媒体库、`MediaMetadataRetriever`、跨进程抓帧，JVM 造不出）。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LibraryThumbnailChainTest {

    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val uri = Uri.parse("content://media/external/video/media/7")

    @Before
    @After
    fun reset() {
        LibraryThumbnailCache.evictAll()
        clearGrabFailuresForTest()
    }

    /** 一张「有内容」的图：白底（黑底会被链路当成黑场跳过去，见 [isNearlyBlack] 的语义）。 */
    private fun bitmap(): Bitmap = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888).apply {
        eraseColor(android.graphics.Color.WHITE)
    }

    /** 纯黑帧：片头黑场、全黑 DEMO 片这类。 */
    private fun blackBitmap(): Bitmap = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888).apply {
        eraseColor(android.graphics.Color.BLACK)
    }

    @Test
    fun cheapTiersWinAndTheGrabNeverRuns() = runBlocking {
        var artCalls = 0
        var systemCalls = 0
        var grabCalls = 0
        val art = bitmap()
        val got = loadLibraryThumbnail(
            context,
            uri,
            artworkTier = { artCalls++; art },
            systemTier = { systemCalls++; bitmap() },
            grabTier = { grabCalls++; bitmap() },
        )
        assertSame("第一档（内嵌封面）拿到就直接用", art, got)
        assertEquals("拿到图就不该再往下试", 0, systemCalls)
        assertEquals("更不该去抓帧", 0, grabCalls)
        assertSame("结果要进缓存，同一 URI 只付一次", art, LibraryThumbnailCache.get(uri.toString()))
    }

    @Test
    fun systemThumbnailIsTheSecondTier() = runBlocking {
        var grabCalls = 0
        val system = bitmap()
        val got = loadLibraryThumbnail(
            context,
            uri,
            artworkTier = { null },
            systemTier = { system },
            grabTier = { grabCalls++; bitmap() },
        )
        assertSame("没有内嵌封面时退回系统缩略图", system, got)
        assertEquals("第二档成功也不许抓帧", 0, grabCalls)
    }

    @Test
    fun grabIsTheLastResortAndItsResultIsCached() = runBlocking {
        var grabCalls = 0
        val grabbed = bitmap()
        val first = loadLibraryThumbnail(
            context,
            uri,
            artworkTier = { null },
            systemTier = { null },
            grabTier = { grabCalls++; grabbed },
        )
        assertSame("前两档都没有时，第三档（跨进程抓帧）必须兜住", grabbed, first)
        assertEquals(1, grabCalls)

        val second = loadLibraryThumbnail(
            context,
            uri,
            artworkTier = { null },
            systemTier = { null },
            grabTier = { grabCalls++; bitmap() },
        )
        assertSame("第二次直接命中缓存", grabbed, second)
        assertEquals("抓帧结果只付一次代价", 1, grabCalls)
    }

    @Test
    fun aFailedGrabIsNotRetriedWithinTheTtl() = runBlocking {
        var grabCalls = 0
        repeat(3) {
            val got = loadLibraryThumbnail(
                context,
                uri,
                artworkTier = { null },
                systemTier = { null },
                grabTier = { grabCalls++; null },
            )
            assertNull("三档全失败 = 占位图", got)
        }
        assertEquals(
            "抓帧一次要等 8 秒超时，失败后在 TTL 内不许再试（否则滚动经过就再付一次）",
            1,
            grabCalls,
        )
    }

    @Test
    fun clearingTheFailureMemoryLetsItTryAgain() = runBlocking {
        var grabCalls = 0
        loadLibraryThumbnail(
            context,
            uri,
            artworkTier = { null },
            systemTier = { null },
            grabTier = { grabCalls++; null },
        )
        assertEquals(1, grabCalls)
        // 等价于 TTL 到期：文件可能刚被写完，或 :thumb 进程刚被回收
        clearGrabFailuresForTest()
        loadLibraryThumbnail(
            context,
            uri,
            artworkTier = { null },
            systemTier = { null },
            grabTier = { grabCalls++; null },
        )
        assertEquals("过期后必须允许再试一次", 2, grabCalls)
    }

    @Test
    fun aBlackSystemThumbnailIsSkippedForALighterGrab() = runBlocking {
        var grabCalls = 0
        val brighter = bitmap()
        val got = loadLibraryThumbnail(
            context,
            uri,
            artworkTier = { blackBitmap() },
            systemTier = { blackBitmap() },
            grabTier = { grabCalls++; brighter },
        )
        assertSame("前两档只有黑帧时不许就地收工，必须继续降到抓帧档", brighter, got)
        assertEquals(1, grabCalls)
        assertSame("拿到的亮帧要进缓存", brighter, LibraryThumbnailCache.get(uri.toString()))
    }

    @Test
    fun aBlackArtworkFallsThroughToTheSystemThumbnail() = runBlocking {
        var systemCalls = 0
        val brighter = bitmap()
        val got = loadLibraryThumbnail(
            context,
            uri,
            artworkTier = { blackBitmap() },
            systemTier = { systemCalls++; brighter },
            grabTier = { error("系统缩略图拿到亮帧就不该再抓帧") },
        )
        assertSame(brighter, got)
        assertEquals(1, systemCalls)
    }

    @Test
    fun allBlackFramesStillYieldAnImageInsteadOfAPlaceholder() = runBlocking {
        val got = loadLibraryThumbnail(
            context,
            uri,
            artworkTier = { blackBitmap() },
            systemTier = { blackBitmap() },
            grabTier = { blackBitmap() },
        )
        assertTrue("全档只有黑帧时给黑图，不给空占位（空占位与「读不到」长得一样）", got != null)
        assertNotNull("黑图要有缓存，否则每次滚动都重跑一遍链路再付一次 8 秒超时", LibraryThumbnailCache.get(uri.toString()))
    }
}
