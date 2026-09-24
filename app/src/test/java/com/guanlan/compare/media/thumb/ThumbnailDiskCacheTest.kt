package com.guanlan.compare.media.thumb

import androidx.test.core.app.ApplicationProvider
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * 缩略图**磁盘缓存**门（Robolectric：需要真实 `Context.cacheDir` 与文件系统）。
 *
 * 为什么必须有：这是「每次进 app 都重新加载缩略图」的修复点。而它最危险的失效形态是
 * **静默不命中** —— 缓存写进去了、键却对不上，于是每次都重抓，症状与「根本没做缓存」完全一样，
 * 看代码还很容易以为已经修好了。所以这里直接断言真实文件往返。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ThumbnailDiskCacheTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        ThumbnailDiskCache.clear(context)
    }

    private fun jpeg(width: Int = 8, height: Int = 8): File {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF336699.toInt()) }
        val f = File.createTempFile("src", ".jpg", context.cacheDir)
        f.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        bmp.recycle()
        return f
    }

    private val uri = Uri.parse("content://media/video/1")

    /** 存进去必须能读出来，且尺寸一致 —— 这是「跨启动复用」的最小闭环。 */
    @Test
    fun storeThenReadReturnsSameSize() {
        val src = jpeg(16, 12)
        ThumbnailDiskCache.store(context, uri, fingerprint = "100:200", jpeg = src)
        val got = ThumbnailDiskCache.read(context, uri, "100:200")
        assertNotNull("存过就必须能读到（否则每次都重抓）", got)
        assertEquals(16, got!!.width)
        assertEquals(12, got.height)
    }

    /** 没存过必须返回 null（不能凭空造一张）。 */
    @Test
    fun readMissReturnsNull() {
        assertNull(ThumbnailDiskCache.read(context, uri, "100:200"))
    }

    /**
     * **文件变了就必须不命中** —— 缓存键带指纹的全部意义。
     *
     * 只用 URI 哈希作键的话，用户把同名视频换成另一个文件时会一直显示旧缩略图。
     */
    @Test
    fun differentFingerprintMisses() {
        ThumbnailDiskCache.store(context, uri, fingerprint = "100:200", jpeg = jpeg())
        assertNull("指纹变了必须当未命中", ThumbnailDiskCache.read(context, uri, "999:888"))
    }

    /** 不同 URI 互不串门（键含 URI）。 */
    @Test
    fun differentUriMisses() {
        ThumbnailDiskCache.store(context, uri, fingerprint = "1:2", jpeg = jpeg())
        assertNull(
            ThumbnailDiskCache.read(context, Uri.parse("content://media/video/2"), "1:2"),
        )
    }

    /**
     * 损坏/截断的文件必须被丢弃并返回 null。
     *
     * 不删的话，每次启动都会白读一遍坏文件（且永远解不出图），等于缓存永久失效却占着位置。
     */
    @Test
    fun corruptFileIsDroppedAndMisses() {
        ThumbnailDiskCache.store(context, uri, fingerprint = "5:6", jpeg = jpeg())
        // 找到缓存文件并清空内容，模拟写盘中途断电
        val dir = File(context.cacheDir, ThumbnailProtocol.CACHE_DIR)
        val cached = dir.listFiles()!!.single()
        cached.writeBytes(ByteArray(0))
        assertNull(ThumbnailDiskCache.read(context, uri, "5:6"))
        assertTrue("坏条目必须被删掉，否则每次启动都白读", !cached.exists())
    }

    /**
     * 超出上限必须淘汰（只写不删会让 cacheDir 无限增长）。
     *
     * 直接塞超过 [ThumbnailDiskCache.MAX_BYTES] 的假文件，断言总量被压回目标值以下。
     */
    @Test
    fun evictionKeepsDirectoryBounded() {
        val dir = File(context.cacheDir, ThumbnailProtocol.CACHE_DIR).apply { mkdirs() }
        val big = ByteArray(4 * 1024 * 1024)
        // 12 个 × 4MB = 48MB > 32MB 上限
        repeat(12) { i ->
            File(dir, "filler$i.jpg").apply {
                writeBytes(big)
                setLastModified(1_000L + i) // 越早越先被淘汰
            }
        }
        // 触发一次淘汰
        ThumbnailDiskCache.store(context, Uri.parse("content://media/evict"), "1:1", jpeg())
        val total = dir.listFiles()!!.sumOf { it.length() }
        assertTrue(
            "总量必须被压到目标值附近（实际 ${total / 1024 / 1024}MB）",
            total <= ThumbnailDiskCache.TARGET_BYTES + 8L * 1024 * 1024,
        )
        assertTrue("必须真的删了东西", dir.listFiles()!!.size < 13)
    }
}
