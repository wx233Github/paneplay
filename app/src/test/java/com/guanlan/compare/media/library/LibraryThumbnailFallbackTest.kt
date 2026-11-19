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
        // 目标 = ThumbnailProtocol.TARGET_WIDTH(512)（2026-11-17 三档统一后的唯一尺寸真源）。
        // 4032×3024：/4 = 1008×756（≥512）；再 /8 就掉到 504 < 512
        assertEquals(4, embeddedArtworkSampleSize(4032, 3024))
        // 3840×2160：/4 = 960×540（≥512）；再 /8 = 480 < 512
        assertEquals(4, embeddedArtworkSampleSize(3840, 2160))
        // 边界：4096/8 = 512 仍满足「不小于目标」，故取 8
        assertEquals(8, embeddedArtworkSampleSize(4096, 100))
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
        val target = com.guanlan.compare.media.thumb.ThumbnailProtocol.TARGET_WIDTH
        for (w in listOf(256, 300, 640, 1280, 1920, 3840, 4096, 8000)) {
            for (h in listOf(144, 480, 1080, 2160, 4320)) {
                val sample = embeddedArtworkSampleSize(w, h, target)
                assertTrue(
                    "倍数必须是 2 的幂：$w×$h 得到 $sample",
                    sample > 0 && (sample and (sample - 1)) == 0,
                )
                if (maxOf(w, h) < target) {
                    // 原图本身就比目标小：只许不抽样（inSampleSize 不许放大）
                    assertEquals("原图小于目标时不得抽样：$w×$h", 1, sample)
                } else {
                    assertTrue(
                        "抽样后长边不得低于目标：$w×$h 抽样 $sample → ${maxOf(w, h) / sample}",
                        maxOf(w, h) / sample >= target,
                    )
                }
            }
        }
    }

    /**
     * **内嵌封面优先、系统缩略图兜底**（2026-10-14 用户拍板「甲」，第 36 条真机验证的依据）。
     *
     * 判据读源码里两处的**先后**：前两档必须写成 `keep(artworkTier()) ?: keep(systemTier())`（封面在前；
     * `keep` 是黑图兜底记录器，只拦黑图不改顺序），且默认实现里 `readEmbeddedArtwork` 必须先于 `systemThumbnail`。
     * 反向实验：写回老的 `system ?: readEmbeddedArtwork(...)` 实测变红 —— 老口径的门就是那样写的，
     * 本次一并改判（它当时防的是"每行都建一次 MMR"的性能，改口径后靠缓存 + IO 线程 + 只加载可见行挡）。
     */
    @Test
    fun embeddedCoverArtWinsOverTheSystemThumbnail() {
        val code = stripComments(thumbnailSource)
        val cover = code.indexOf("val cheap = keep(artworkTier()) ?: keep(systemTier())")
        val system = code.indexOf("contentResolver.loadThumbnail(")
        assertTrue(
            "封面必须优先（写成 systemTier() ?: artworkTier() 就会先显示视频帧，带封面的片子看起来就是错的）",
            cover >= 0,
        )
        assertTrue("系统缩略图仍要保留（没有封面时兜底）", system >= 0)
        assertTrue(
            "第 1 档的默认实现必须是内嵌封面、第 2 档才是系统缩略图（两处默认 lambda 的先后）",
            code.indexOf("readEmbeddedArtwork(context, uri, filePath)") in 0..<code.indexOf("systemThumbnail(context, uri) }"),
        )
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
