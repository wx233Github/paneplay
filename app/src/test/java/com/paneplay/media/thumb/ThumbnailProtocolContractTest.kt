package com.paneplay.media.thumb

import com.paneplay.hasSnippet
import com.paneplay.stripComments
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 跨进程契约只有一处定义。
 *
 * 这些常量错一个都**不会抛异常**：URI 键名对不上，服务端拿到 null 直接返回，界面表现是
 * 「缩略图全都不出来」；客户端先于服务端放弃，表现是「同一路视频每次滚动都重抓一遍」；
 * 传输文件名规则两侧不一致，表现是「图写出来了但主进程读不到」。
 */
class ThumbnailProtocolContractTest {
    private fun count(src: String, token: String): Int = src.split(token).size - 1

    @Test
    fun bothSidesUseTheSharedUriKey() {
        val service = stripComments(File("src/main/java/com/paneplay/media/thumb/ThumbnailService.kt").readText())
        val reader = stripComments(File("src/main/java/com/paneplay/media/VideoThumbnailReader.kt").readText())
        assertTrue("服务端必须读共享常量", service.hasSnippet("ThumbnailProtocol.KEY_URI"))
        assertTrue("客户端必须写共享常量", reader.hasSnippet("ThumbnailProtocol.KEY_URI"))
        listOf(service to "服务端", reader to "客户端").forEach { (src, who) ->
            assertEquals(
                "${who}不许再自己声明 uri 键（两侧各一份正是「缩略图全不出来」的成因）",
                0,
                count(src, "const val KEY_URI"),
            )
        }
    }

    @Test
    fun serverOutlivesTheClientByTheGracePeriod() {
        assertEquals(
            "服务端必须在客户端放弃之后才收手，否则「慢」会被记成「失败」",
            ThumbnailProtocol.GRAB_TIMEOUT_MS + ThumbnailProtocol.SERVER_GRACE_MS,
            ThumbnailProtocol.serverTimeoutMs(),
        )
        val service = stripComments(File("src/main/java/com/paneplay/media/thumb/ThumbnailService.kt").readText())
        assertTrue("服务端超时必须走 serverTimeoutMs()", service.hasSnippet("ThumbnailProtocol.serverTimeoutMs()"))
        assertEquals(
            "服务端不许再写死 + 2_000（那就是第二份契约）",
            0,
            count(service, "GRAB_TIMEOUT_MS + 2_000L"),
        )
    }

    @Test
    fun transportFilePathIsOneRule() {
        val cache = File("/tmp/cache-for-test")
        val a = ThumbnailProtocol.transportFile(cache, "content://media/video/1")
        val b = ThumbnailProtocol.transportFile(cache, "content://media/video/1")
        val c = ThumbnailProtocol.transportFile(cache, "content://media/video/2")
        assertEquals("同一 URI 必须命中同一文件（重复请求幂等）", a, b)
        assertNotEquals("换 URI 必须换文件", a, c)
        assertEquals("必须落在传输目录里", ThumbnailProtocol.TRANSPORT_DIR, a.parentFile?.name)
        assertTrue("必须是 .jpg", a.name.endsWith(".jpg"))
        assertTrue("文件名里不许出现路径分隔符", !a.name.contains('/'))
    }
}
