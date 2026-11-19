package com.guanlan.compare.media.thumb

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * GPU 抓帧链路的**离线门**：目标尺寸、像素重排、失败熔断。
 *
 * 为什么必须有（与旧 `VideoThumbnailNv21Test` 同一动机）：下面每一处写错**都不会抛异常**，
 * 只会让缩略图**花屏、上下颠倒或永远不出来**。而本机没有 adb，真机验证一次要用户手动装包
 * 回传日志 —— 靠肉眼发现成本极高，必须离线锁住。
 *
 * 判据来自权威约定，不是猜的：
 * - `glReadPixels(GL_RGBA, GL_UNSIGNED_BYTE)` 给出字节序 **R,G,B,A**（`OpenGL ES 2.0` 规范
 *   的 pixel transfer 顺序）；直接按 int 读在小端设备上会 R/B 对调。
 * - GL 原点在**左下**、`Bitmap` 在**左上**：读回必须翻行。
 */
class ThumbnailProtocolTest {

    /** 4K 横屏 → 512 宽等比；两边必须偶数（否则纹理上传/JPEG 编码错行，右侧出现彩边）。 */
    @Test
    fun targetSizeKeepsAspectAndEvenness() {
        assertEquals(512 to 288, thumbnailTargetSize(3840, 2160))
        assertEquals(512 to 288, thumbnailTargetSize(1920, 1080))
        assertEquals(512 to 288, thumbnailTargetSize(1280, 720))
    }

    /** 竖屏视频按**高**对齐，否则按宽缩会得到一张超长的图。 */
    @Test
    fun portraitVideoAlignsByHeight() {
        val (w, h) = thumbnailTargetSize(1080, 1920)
        assertEquals("高应对齐到目标宽", 512, h)
        assertEquals(288, w)
    }

    /** 帧比目标还小时**不得放大**，且仍须偶数（曾因奇数尺寸让 JPEG 错行）。 */
    @Test
    fun smallFrameIsNotUpscaledAndStaysEven() {
        assertEquals(320 to 240, thumbnailTargetSize(320, 240))
        // 321x241 是奇数源：取偶后必须 ≤ 原尺寸且为正
        val (w, h) = thumbnailTargetSize(321, 241)
        assertTrue("不得放大：$w x $h", w <= 321 && h <= 241)
        assertTrue("必须偶数：$w x $h", w % 2 == 0 && h % 2 == 0)
    }

    /** 非法尺寸（未知帧大小）不得抛异常，给安全值即可 —— 抓帧失败比比例不对更糟。 */
    @Test
    fun degenerateSizeYieldsSafeValue() {
        assertEquals(2 to 2, thumbnailTargetSize(0, 0))
        assertEquals(2 to 2, thumbnailTargetSize(-1, 2160))
    }

    /**
     * RGBA 字节 → ARGB int：**R 与 B 不得对调**。
     *
     * 用一组 R/G/B 互不相同的像素，保证任何通道错位都能被区分（若用红/黑这类对称色，
     * R/B 对调后数值恰好相同，门会假绿）。
     */
    @Test
    fun rgbaBytesMapToArgbWithoutChannelSwap() {
        // 1x2 图：上排 (R=0x11,G=0x22,B=0x33,A=0x44)，下排 (R=0x55,G=0x66,B=0x77,A=0x88)
        // GL 读回顺序是「左下起」→ 传入时下排在前
        val glOrder = byteArrayOf(
            0x55, 0x66, 0x77, 0x88.toByte(), // GL 第 0 行 = 图像最下面一行
            0x11, 0x22, 0x33, 0x44, // GL 第 1 行 = 图像最上面一行
        )
        val argb = rgbaBytesToArgb(glOrder, width = 1, height = 2, flipVertically = true)
        assertEquals("上排应是源里最上面那行", 0x44112233, argb[0])
        // 必须 `.toInt()`：`0x88556677` 超出 Int 范围，Kotlin 会把它推成 Long，
        // 与 Int 的 `argb[1]` 比较恒不相等（实测报 expected:<2287298167> but was:<-2007669129>，
        // 两者其实是同一个位模式）。
        assertEquals("下排应是源里最下面那行", 0x88556677.toInt(), argb[1])
    }

    /** 不翻转时必须原样保留行序（对照分支：区分「翻错了」与「根本不该翻」）。 */
    @Test
    fun flipVerticallyFalseKeepsRowOrder() {
        val glOrder = byteArrayOf(0x01, 0x02, 0x03, 0x04, 0x05, 0x06, 0x07, 0x08)
        val argb = rgbaBytesToArgb(glOrder, width = 1, height = 2, flipVertically = false)
        assertEquals(0x04010203, argb[0])
        assertEquals(0x08050607, argb[1])
    }

    /** 2x2 检查横向也不串位（1 宽的用例抓不到列偏移）。 */
    @Test
    fun multiColumnRowsDoNotShift() {
        val bytes = ByteArray(2 * 2 * 4)
        fun put(pixel: Int, r: Int, g: Int, b: Int, a: Int) {
            bytes[pixel * 4] = r.toByte()
            bytes[pixel * 4 + 1] = g.toByte()
            bytes[pixel * 4 + 2] = b.toByte()
            bytes[pixel * 4 + 3] = a.toByte()
        }
        // GL 行 0（图像下排）：左=红右=绿；GL 行 1（图像上排）：左=蓝右=白
        put(0, 0xFF, 0x00, 0x00, 0xFF)
        put(1, 0x00, 0xFF, 0x00, 0xFF)
        put(2, 0x00, 0x00, 0xFF, 0xFF)
        put(3, 0xFF, 0xFF, 0xFF, 0xFF)
        val argb = rgbaBytesToArgb(bytes, 2, 2, flipVertically = true)
        assertEquals("左上", 0xFF0000FF.toInt(), argb[0])
        assertEquals("右上", 0xFFFFFFFF.toInt(), argb[1])
        assertEquals("左下", 0xFFFF0000.toInt(), argb[2])
        assertEquals("右下", 0xFF00FF00.toInt(), argb[3])
    }

    /** 字节数不足必须显式报错，而不是读到越界（这正是旧 CPU 路径崩掉的那类错误）。 */
    @Test(expected = IllegalArgumentException::class)
    fun insufficientBytesIsRejected() {
        rgbaBytesToArgb(ByteArray(3), width = 1, height = 1)
    }

    /**
     * 熔断：连败 [ThumbnailProtocol.FAILURE_LIMIT] 次后必须停止请求。
     *
     * 为什么锁这条：`:thumb` 是独立进程，抓帧失败后首页每次重组都会再发一次请求 → 反复拉起
     * 进程、反复崩。没有熔断，用户看到的是「首页一直卡顿」，比缩略图缺失更糟。
     */
    @Test
    fun guardOpensAfterConsecutiveFailures() {
        val guard = ThumbnailFailureGuard()
        val uri = "content://video/1"
        assertTrue("首次应允许", guard.shouldAttempt(uri))
        guard.recordFailure(uri)
        assertTrue("失败 1 次仍允许重试", guard.shouldAttempt(uri))
        guard.recordFailure(uri)
        assertFalse("达到上限后必须熔断", guard.shouldAttempt(uri))
        assertEquals(ThumbnailProtocol.FAILURE_LIMIT, guard.failureCount(uri))
    }

    /** 成功必须清零：换到能用的流/设备恢复后，不该被旧失败挡住。 */
    @Test
    fun guardResetsOnSuccess() {
        val guard = ThumbnailFailureGuard()
        val uri = "content://video/2"
        repeat(ThumbnailProtocol.FAILURE_LIMIT) { guard.recordFailure(uri) }
        assertFalse(guard.shouldAttempt(uri))
        guard.recordSuccess(uri)
        assertTrue("成功后应恢复", guard.shouldAttempt(uri))
        assertEquals(0, guard.failureCount(uri))
    }

    /**
     * 熔断只关一个窗口，不是永久：窗口过了必须自动再试。
     *
     * 为什么必须是门：一次偶发失败（`:thumb` 进程忙）会把这条视频永久钉在占位图上，用户看不到
     * 「过一会儿自己好了」这条出路 —— 2026-11-15 报的「缩略图点了也不出来」一半原因就是永久熔断。
     * 时钟注入，不真等 60 秒。
     */
    @Test
    fun guardReopensAfterItsWindow() {
        var now = 1_000L
        val guard = ThumbnailFailureGuard(clock = { now })
        val uri = "content://video/retry"
        repeat(ThumbnailProtocol.FAILURE_LIMIT) { guard.recordFailure(uri) }
        assertFalse("窗口内必须继续短路", guard.shouldAttempt(uri))
        now += ThumbnailProtocol.FAILURE_WINDOW_MS - 1
        assertFalse("差 1ms 仍算窗口内", guard.shouldAttempt(uri))
        now += 1
        assertTrue("窗口到期必须放行一次", guard.shouldAttempt(uri))
        assertEquals("放行时顺手清掉失败记录，不然后半段又把记录累回去", 0, guard.failureCount(uri))
        assertTrue("其它 URI 不受影响", guard.shouldAttempt("content://video/other"))
    }

    /** 熔断按 URI 独立：一条坏流不能把首页其它缩略图一起挡掉。 */
    @Test
    fun guardIsPerUri() {
        val guard = ThumbnailFailureGuard()
        val bad = "content://video/bad"
        val good = "content://video/good"
        repeat(ThumbnailProtocol.FAILURE_LIMIT) { guard.recordFailure(bad) }
        assertFalse(guard.shouldAttempt(bad))
        assertTrue("其它 URI 不受影响", guard.shouldAttempt(good))
    }
}
