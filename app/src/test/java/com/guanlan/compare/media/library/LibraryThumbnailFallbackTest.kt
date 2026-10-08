package com.guanlan.compare.media.library

import com.guanlan.compare.stripComments
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 内嵌封面这一档（[loadLibraryThumbnail] 的第三条链路）的离线门。
 *
 * ## 为什么只门这三件
 * `MediaMetadataRetriever.embeddedPicture` 要**真实容器文件**，Robolectric 下取不到 —— 「真能读出图」
 * 只能真机确认（已记入方案文档真机清单）。离线能判的是：
 * ① 唯一会致 OOM 的那一步（抽样倍数算错 = 解码出全尺寸 4K 位图）；
 * ② 回退顺序（把内嵌封面提到系统档之前，几百行列表就每行建一次 MMR）；
 * ③ 调用点漏传 `filePath`（有默认值 ⇒ 不编译失败，只会静默失效）。
 */
class LibraryThumbnailFallbackTest {

    private val thumbnailSource =
        File("src/main/java/com/guanlan/compare/media/library/LibraryThumbnailCache.kt").readText()
    private val libraryTab =
        File("src/main/java/com/guanlan/compare/feature/home/VideoLibraryTab.kt").readText()

    /** 4K 级封面必须被抽样到接近目标尺寸 —— 这是这一档唯一会 OOM 的地方。 */
    @Test
    fun hugeArtworkIsSampledDownToAboutTheTarget() {
        // 4032×3024：/8 = 504×378（≥256，ARGB_8888 约 0.76MB）；再 /16 就掉到 252 < 256
        assertEquals(8, embeddedArtworkSampleSize(4032, 3024))
        assertEquals(8, embeddedArtworkSampleSize(3840, 2160))
        // 边界：4096/16 = 256 仍满足「不小于目标」，故取 16
        assertEquals(16, embeddedArtworkSampleSize(4096, 100))
    }

    /** 小图不得被反过来放大（`inSampleSize` 只许缩小）。 */
    @Test
    fun smallArtworkIsNeverResampled() {
        assertEquals(1, embeddedArtworkSampleSize(256, 144))
        assertEquals(1, embeddedArtworkSampleSize(200, 100))
    }

    /** 量尺寸失败（outWidth/outHeight 为 0 或负）时回 1，与「不抽样」同义。 */
    @Test
    fun unreadableBoundsFallBackToNoSampling() {
        assertEquals(1, embeddedArtworkSampleSize(0, 0))
        assertEquals(1, embeddedArtworkSampleSize(-1, 720))
    }

    /**
     * 后置条件：原图不小于目标时，抽样后的**长边**必须仍不小于目标（否则抽成马赛克），
     * 且倍数必须是 2 的幂（`inSampleSize` 只认幂）。
     */
    @Test
    fun sampledLongSideStaysAtLeastTheTargetAndSampleIsAPowerOfTwo() {
        val target = 256
        for (w in listOf(256, 300, 640, 1280, 1920, 3840, 4096, 8000)) {
            for (h in listOf(144, 480, 1080, 2160, 4320)) {
                val sample = embeddedArtworkSampleSize(w, h, target)
                assertTrue(
                    "倍数必须是 2 的幂：$w×$h 得到 $sample",
                    sample > 0 && (sample and (sample - 1)) == 0,
                )
                assertTrue(
                    "抽样后长边不得低于目标：$w×$h 抽样 $sample → ${maxOf(w, h) / sample}",
                    maxOf(w, h) / sample >= target,
                )
            }
        }
    }

    /**
     * 顺序：系统缩略图**先试**，只有它回 null 才试内嵌封面。
     *
     * 判据钉在 `?: readEmbeddedArtwork(` 这个 Elvis 回退位上 —— 只判「两者都存在」的话，
     * 把内嵌封面提到前面（每行都建一次 `MediaMetadataRetriever`）照样绿。
     */
    @Test
    fun embeddedArtworkIsOnlyTriedAfterTheSystemThumbnailFails() {
        val code = stripComments(thumbnailSource)
        val system = code.indexOf("contentResolver.loadThumbnail(")
        val fallback = code.indexOf("?: readEmbeddedArtwork(")
        assertTrue("必须真的调系统缩略图", system >= 0)
        assertTrue("内嵌封面必须挂在系统那档的回退位（`?:`）上", fallback >= 0)
        assertTrue("系统缩略图必须先试：system=$system fallback=$fallback", system < fallback)
    }

    /**
     * 调用点必须把 `filePath` 传进去。
     *
     * `filePath` 形参有默认值 null ⇒ 漏传不编译失败，只会**静默**让文件系统那一路（`file:` URI）
     * 永远拿不到内嵌封面 —— 正是「有默认值 → 静默拿默认值」那一态。
     */
    @Test
    fun theLibraryRowPassesItsFilePath() {
        assertTrue(
            "VideoLibraryTab 必须把 video.filePath 传进 loadLibraryThumbnail",
            stripComments(libraryTab)
                .contains("loadLibraryThumbnail(context, video.uri, video.filePath)"),
        )
    }
}
