package com.paneplay.media.thumb

import com.paneplay.hasSnippet
import com.paneplay.stripCommentsAndBlocks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 「缩略图抓帧禁止回退到 CPU 平面读取」的**架构回归门**。
 *
 * ## 缺陷形态（2026-09-22 ~ 09-23，连续五轮真机 native 崩溃）
 *
 * 曾用 `ImageReader` 接住解码器投出的帧，再在 CPU 侧把 YUV 平面拼成 NV21。这条路对本机的
 * 杜比视界 TS 是**死的，且两条分支都崩在 CPU 侧**：
 * - 配 `YCBCR_P010`：`getPlanes()` 能过（`isPossiblyYUV(P010) == false`，绕开厂商
 *   `lockAsyncYCbCr`），但读平面数据时 SIGSEGV；
 * - 配 `YUV_420_888`：`isPossiblyYUV(0x7fa30c09)` 落 `default: return true`，于是**去调厂商对
 *   私有 10bit 格式的 `lockAsyncYCbCr`** → `getPlanes()` 当场 SIGSEGV。
 *
 * 真机面包屑（13:52 那轮，`fmt=35` 即 YUV）最后一行是 `thumb:cvt step=6`，而下一行
 * `thumb:cvt planes` 从未出现 —— 证明崩在 `getPlanes()` 本身，不是索引写错。
 *
 * **结论**：这块厂商私有 10bit 缓冲在 CPU 侧不可访问（GPU 侧正常，因为同一流能正常播放）。
 * 因此抓帧必须走 GPU（`SurfaceTexture` + EGL + `glReadPixels`），且必须跑在 `:thumb` 独立进程里。
 *
 * ## 为什么用源码扫描而不是行为测试
 *
 * 触发条件是「厂商 10bit 缓冲的 CPU 映射不可访问」，这是**设备实现层**的事实：
 * Robolectric 造不出 `ImageReader` 的真实投帧，更复现不了 native SIGSEGV。
 * 因此退而锁「调用结构」——判据是「抓帧链路上不得出现 `ImageReader` / 平面读取」，
 * 这是可被机器否证的形状。
 */
class ThumbnailCpuPathForbiddenTest {
    private val mainRoot = File("app/src/main/java/com/paneplay").let {
        if (it.exists()) it else File("src/main/java/com/paneplay")
    }

    private fun read(relative: String): String {
        val f = File(mainRoot, relative)
        assertTrue("找不到源文件 ${f.path}（工作目录=${File(".").absolutePath}）", f.exists())
        return f.readText()
    }

    /** 抓帧链路整体不得出现 `ImageReader` 与 CPU 平面读取。 */
    @Test
    fun thumbnailReaderMustNotUseCpuPlaneReadback() {
        val code = stripCommentsAndBlocks(read("media/VideoThumbnailReader.kt"))
        assertFalse(
            "VideoThumbnailReader 不得再使用 ImageReader：厂商 10bit 缓冲的 CPU 映射不可访问，" +
                "配 P010 与配 YUV 两条分支都已在真机 SIGSEGV（2026-09-23 第五轮实证）",
            code.hasSnippet("ImageReader"),
        )
        assertFalse("不得直接读 Image 的平面", code.hasSnippet("getPlanes"))
        assertFalse("不得再拼 NV21（CPU 通路已整块废弃）", code.hasSnippet("packNv21"))
        assertFalse("不得再按位深挑抓帧格式（GPU 通路不需要）", code.hasSnippet("frameFormatCandidates"))
    }

    /**
     * 抓帧必须**经 GPU**：`GlFrameGrabber` 里要有真实的 `SurfaceTexture` 与 `glReadPixels` **调用**。
     *
     * 判据必须是 `GLES20.glReadPixels(`（带类名前缀的调用），不能只判 `glReadPixels` 这个词：
     * 该词在本文件的 KDoc 里出现多次（解释为什么不能用窗口表面读），只判词的话**把调用删掉
     * 门仍是绿的**（反向验证实测：替换掉调用后门未变红）。这类「判据被说明文字满足」的
     * 弱断言是本仓已记录的坑。
     */
    @Test
    fun grabberUsesGpuReadback() {
        val code = stripCommentsAndBlocks(read("media/thumb/GlFrameGrabber.kt"))
        assertTrue("必须用 SurfaceTexture 接帧", code.hasSnippet("SurfaceTexture("))
        assertTrue(
            "必须真实调用 glReadPixels 读回（判据带类名前缀，防止被注释文字满足）",
            code.hasSnippet("GLES20.glReadPixels("),
        )
        assertTrue("必须真实调用 glGenFramebuffers（窗口表面不允许 glReadPixels）", code.hasSnippet("GLES20.glGenFramebuffers("))
    }

    /**
     * 抓帧服务必须声明在**独立进程**上。
     *
     * 这是崩溃隔离的**唯一**手段：native SIGSEGV 绕过所有 Java 兜底，进程内 `try/catch`
     * 完全无效。少了 `android:process`，五轮前的崩溃会原样重现。
     * 判据读 Manifest 而不是源码 —— 该约束只由 manifest 决定。
     */
    @Test
    fun serviceRunsInSeparateProcess() {
        val manifest = File("app/src/main/AndroidManifest.xml").let {
            if (it.exists()) it else File("src/main/AndroidManifest.xml")
        }
        assertTrue("找不到 AndroidManifest.xml", manifest.exists())
        val text = manifest.readText()
        val serviceAt = text.indexOf("ThumbnailService")
        assertTrue("Manifest 必须登记 ThumbnailService", serviceAt >= 0)
        // 取该 <service .../> 元素全文（到下一个 '>' 为止），判它带 process 属性
        val elementEnd = text.indexOf('>', serviceAt)
        assertTrue("ThumbnailService 元素不完整", elementEnd > serviceAt)
        val elementStart = text.lastIndexOf("<service", serviceAt)
        val element = text.substring(elementStart, elementEnd + 1)
        assertTrue(
            "ThumbnailService 必须跑在独立进程（android:process=\":thumb\"），否则抓帧崩溃会带走主进程。元素=\n$element",
            element.hasSnippet("android:process=\":thumb\""),
        )
    }

    /**
     * 抓帧必须走与播放器**同一套** TS 解析链。
     *
     * 官方 `TsExtractor` 不解析 PMT 里的杜比视界描述符，且把 RPU（NAL 62）/增强层（NAL 63）
     * 排除在样本外 —— 于是视频轨一个样本都拿不到、一帧都不渲染，表现为「永远超时」。
     */
    @Test
    fun serviceUsesDolbyVisionExtractorsFactory() {
        val code = stripCommentsAndBlocks(read("media/thumb/ThumbnailService.kt"))
        assertTrue(
            "抓帧必须用 DolbyVisionExtractorsFactory，否则杜比视界 TS 拿不到视频样本",
            code.hasSnippet("DolbyVisionExtractorsFactory"),
        )
        assertFalse(
            "不得用裸 ExoPlayer.Builder(ctx).build()（那样拿不到 DV 样本）",
            code.hasSnippet("ExoPlayer.Builder(applicationContext).build()"),
        )
    }

    /**
     * 抓帧器**不得提供阻塞式等待接口**（死锁教训）。
     *
     * `SurfaceTexture` 的帧回调投递到**创建它的线程的 Looper**（AOSP 已核：`mCreatorLooper`）。
     * 若在该线程上阻塞等待帧到达，回调永远排不进来 → 必然死锁到超时。
     * 因此 [GlFrameGrabber] 的接口必须是回调式（`onFrameAvailable` + `captureFrame`），
     * 判据就是：**不得出现 `CountDownLatch`**（阻塞等待的典型形态）。
     */
    @Test
    fun grabberMustNotBlockOnFrameCallback() {
        val code = stripCommentsAndBlocks(read("media/thumb/GlFrameGrabber.kt"))
        assertFalse(
            "抓帧器不得用 CountDownLatch 阻塞等待帧回调：帧回调投递到创建线程的 Looper，" +
                "在同一线程阻塞会让它永远排不进来（必然死锁到超时）。应改为 onFrameAvailable 回调式",
            code.hasSnippet("CountDownLatch"),
        )
        assertTrue(
            "必须暴露帧到达回调（回调式接口）",
            code.hasSnippet("onFrameAvailable"),
        )
    }

    /**
     * 服务端超时必须**晚于**客户端超时。
     *
     * 反了的话客户端先放弃并把「慢」记成「失败」，几次之后触发熔断 → 表现为「只有第一张
     * 缩略图出得来」。判据：服务端 `GRAB_TIMEOUT_MS + 2000`，客户端 `GRAB_TIMEOUT_MS`。
     */
    @Test
    fun serviceTimeoutIsLaterThanClient() {
        val service = stripCommentsAndBlocks(read("media/thumb/ThumbnailService.kt"))
        // 判据从「字面量 + 2_000」改成「走共享常量」：那条余量现在只有一处定义
        // （`ThumbnailProtocol.serverTimeoutMs()`），再允许字面量就等于允许第二份契约。
        assertTrue(
            "服务端超时必须走 ThumbnailProtocol.serverTimeoutMs()（比客户端多留一段写盘时间）",
            service.hasSnippet("ThumbnailProtocol.serverTimeoutMs()"),
        )
        val reader = stripCommentsAndBlocks(read("media/VideoThumbnailReader.kt"))
        assertTrue(
            "客户端应直接等 GRAB_TIMEOUT_MS（比服务端早 2s 放弃）",
            reader.hasSnippet("ThumbnailProtocol.GRAB_TIMEOUT_MS, TimeUnit.MILLISECONDS"),
        )
    }

    /**
     * `:thumb` 是独立进程，**不会执行 `MainActivity.onCreate`** —— 必须在 Service 里
     * 自己初始化 `CrashBreadcrumb`。
     *
     * 少这一句，本进程所有埋点静默失效（`mark` 在未 init 时直接 return），抓帧崩溃时
     * 报告里什么都看不到，等于又回到「只有一句 Native崩溃」。
     */
    @Test
    fun serviceInitializesCrashBreadcrumb() {
        val code = stripCommentsAndBlocks(read("media/thumb/ThumbnailService.kt"))
        assertTrue(
            "ThumbnailService 必须自己调 CrashBreadcrumb.init（独立进程不执行 MainActivity.onCreate）",
            code.hasSnippet("CrashBreadcrumb.init(applicationContext)"),
        )
    }

    /**
     * **磁盘缓存必须被读**，不能只写不读。
     *
     * 这正是「每次进 app 都重新加载缩略图」的缺陷形态：`writeJpeg` 一直在往
     * `cacheDir/` 写，而**没有任何地方读过它**（`CACHE_DIR` 只被 write 引用过一次），
     * 加上内存 `LruCache` 随进程退出清空 → 每次冷启动 6 路全部重抓。
     *
     * 判据是「读取路径上出现了磁盘缓存查询」，而不是「存在 ThumbnailDiskCache 类」——
     * 后者在缺陷状态下同样成立（类写了但没接线）。
     */
    @Test
    fun readerConsultsDiskCacheBeforeGrabbing() {
        // 候选 1 后，磁盘缓存统一由 LibraryThumbnailCache 负责；断言从「读取器内部」改到
        // 「模块入口」。判据仍旧是：读取路径上必须查盘、且查盘排在昂贵抓帧之前。
        val facade = stripCommentsAndBlocks(read("media/library/LibraryThumbnailCache.kt"))
        assertTrue(
            "缩略图模块入口必须先查磁盘缓存（否则每次冷启动都重抓）",
            facade.hasSnippet("ThumbnailDiskCache.read("),
        )
        assertTrue(
            "抓到图后要落盘，供下次启动复用",
            facade.hasSnippet("ThumbnailDiskCache.store("),
        )
        // 顺序：缓存查询必须在取帧之前，否则缓存毫无加速意义
        val cacheAt = facade.indexOf("ThumbnailDiskCache.read(")
        val grabAt = facade.indexOf("grabGate.withPermit")
        assertTrue(
            "缓存查询必须排在昂贵抓帧之前（先查缓存再解码），实际 cacheAt=$cacheAt grabAt=$grabAt",
            cacheAt in 0 until grabAt,
        )
        // 读取器不再各查一遍盘（否则就是重复的两套缓存/熔断）。
        val reader = stripCommentsAndBlocks(read("media/VideoThumbnailReader.kt"))
        assertFalse("读取器不应再自带磁盘缓存查询", reader.hasSnippet("ThumbnailDiskCache.read("))
        assertFalse("读取器不应再自带磁盘缓存写入", reader.hasSnippet("ThumbnailDiskCache.store("))
    }

    /**
     * 取帧时间点**不得再固定为 0ms**，且必须用 `OPTION_CLOSEST`（不是 `OPTION_CLOSEST_SYNC`）。
     *
     * 片头黑场/淡入是常见剪辑手法，固定取第 0 帧必然得到全黑缩略图。
     *
     * `OPTION_CLOSEST_SYNC` 取的是**关键帧**（AOSP `MediaMetadataRetriever.java` 原文：
     * 「a sync frame that has a timestamp closest to …」）。关键帧间隔常超过 3 秒，于是
     * 0/1/2/3 秒四个候选**全部返回同一个关键帧**、亮度完全相同 —— 多候选筛选形同虚设。
     * 这正是 2026-09-23 真机「黑开头没变化」的根因。
     */
    @Test
    fun frameTimeIsNotHardcodedToZero() {
        val code = stripCommentsAndBlocks(read("media/VideoThumbnailReader.kt"))
        val policy = stripCommentsAndBlocks(read("media/thumb/ThumbnailFramePolicy.kt"))
        assertTrue(
            "取帧时间点必须来自策略（时长×比例的目标时间戳），而不是写死 0L",
            code.hasSnippet("policy.targetTimestampsMs("),
        )
        assertFalse(
            "VideoThumbnailReader 不得再写死 listOf(0L) 作为取帧时间点",
            code.hasSnippet("listOf(0L)"),
        )
        assertTrue(
            "时长未知时要退回候选时间点扫描（候选表由策略提供）",
            policy.hasSnippet("ThumbnailFrameSelection.candidateTimestampsMs()"),
        )
        assertTrue(
            "必须按亮度选帧（黑首帧才有人救）",
            code.hasSnippet("ThumbnailFrameSelection.selectFrameIndex("),
        )
        assertTrue(
            "取完要算亮度",
            code.hasSnippet("ThumbnailFrameSelection.averageLuminance("),
        )
        // 判据必须**带逗号**：`MediaMetadataRetriever.OPTION_CLOSEST` 是
        // `MediaMetadataRetriever.OPTION_CLOSEST_SYNC` 的前缀，不带逗号会被后者误命中。
        assertTrue(
            "最终取帧必须用 OPTION_CLOSEST（最接近该时刻的帧，不必是关键帧）。" +
                "探测阶段可用 _SYNC 省解码，但交付给用户的必须是 CLOSEST 精取的那一帧",
            code.hasSnippet("MediaMetadataRetriever.OPTION_CLOSEST,"),
        )
    }

    /**
     * MMR 取帧**必须用 `BitmapParams` 指定 `ARGB_8888`**。
     *
     * 为什么（2026-09-23 真机「DV 视频缩略图全黑」的重点嫌疑）：HDR/DV 流取帧时系统可能返回
     * `Config#HARDWARE`（或 F16）位图，而 `Bitmap.getPixels()` 对 HARDWARE 位图**直接抛
     * `IllegalStateException`**（AOSP `Bitmap.java`：
     * `checkHardware("unable to getPixels(), pixel access is not supported on Config#HARDWARE bitmaps")`）。
     * 亮度计算正走 `getPixels`，异常被 `runCatching` 吞掉 → 亮度恒为 0 → 每一帧都被判成
     * 「黑帧」→ 选帧逻辑等于失效。
     *
     * 判据：必须出现 `setPreferredConfig` 与 `Bitmap.Config.ARGB_8888`。只判前者不够——
     * 传别的 config 同样过不了 `getPixels`。
     */
    @Test
    fun mmrRequestsSoftwareReadableBitmap() {
        val code = stripCommentsAndBlocks(read("media/VideoThumbnailReader.kt"))
        assertTrue(
            "必须用 BitmapParams.setPreferredConfig 指定位图配置（HDR/DV 取帧可能返回 HARDWARE 位图，" +
                "getPixels 对它抛异常 → 亮度恒 0 → 误判黑帧）",
            code.hasSnippet("setPreferredConfig("),
        )
        assertTrue(
            "必须指定 Bitmap.Config.ARGB_8888（软件可读）",
            code.hasSnippet("Bitmap.Config.ARGB_8888"),
        )
    }

    /**
     * 磁盘缓存键的算法版本必须**大于等于 3**。
     *
     * 版本 2 对应「改了选帧逻辑但忘了递增版本号」那一版 —— 用户机器上已缓存的黑色缩略图
     * 继续命中，表现就是「修了跟没修一样」。这条断言防的是同一类失误再犯：
     * 只要动了取帧/渲染逻辑，版本就必须往上走。
     */
    @Test
    fun cacheAlgorithmVersionBumpedPastBrokenRelease() {
        val code = read("media/thumb/ThumbnailProtocol.kt")
        val match = Regex("CACHE_ALGORITHM_VERSION\\s*=\\s*(\\d+)").find(code)
        assertTrue("找不到 CACHE_ALGORITHM_VERSION 的数值", match != null)
        val version = match!!.groupValues[1].toInt()
        assertTrue(
            "算法版本必须 ≥ 7（版本 6 那版 TS 仍白花约 2.2 秒试 MMR），实际 $version",
            version >= 7,
        )
    }

    /**
     * MMR 取帧**禁止** `OPTION_CLOSEST_SYNC`。
     *
     * 2026-09-24 真机**证伪**了「关键帧探测 + CLOSEST 精取」这个省时方案：
     * 同一时间点 `t=5000ms`，`OPTION_CLOSEST_SYNC` 给 `lum=16`（达标）、
     * `OPTION_CLOSEST` 给 `lum=5`（暗）—— **两者取的是不同的帧**。
     * 于是探测会在 `t=5s` 就误判达标而收手，精取交付的却是暗帧；
     * 反不如用 CLOSEST 老实扫到 `t=12s` 拿到 `lum=36` 的亮帧。
     * 结论：**探测值必须就是交付值**，这条路上没有便宜的近似。
     */
    @Test
    fun mmrForbidsKeyFrameOption() {
        val code = stripCommentsAndBlocks(read("media/VideoThumbnailReader.kt"))
        assertFalse(
            "MMR 取帧禁止 OPTION_CLOSEST_SYNC：它与 CLOSEST 在同一时间点取到不同的帧，" +
                "用它探测会误判达标并交付暗帧（2026-09-24 真机证伪）",
            code.hasSnippet("MediaMetadataRetriever.OPTION_CLOSEST_SYNC,"),
        )
        assertTrue(
            "必须用 OPTION_CLOSEST（带逗号判据：它同时是 SYNC 的前缀，不带逗号会互相误命中）",
            code.hasSnippet("MediaMetadataRetriever.OPTION_CLOSEST,"),
        )
    }

    /**
     * 必须**记住**「MMR 读不出元数据」的容器，下次直接跳过。
     *
     * 2026-09-24 真机读数：`Dolby OnOff.ts` 每次都要先让 MMR 试一遍，实测耗时 **2.5 秒**
     * （`thumb:read` 10:12:48.667 → `no metadata` 10:12:51.187），而结论**每次都一样**。
     * 不记就等于每次冷启动白花 2.5 秒。
     */
    @Test
    fun mmrRemembersUnsupportedContainers() {
        val code = stripCommentsAndBlocks(read("media/VideoThumbnailReader.kt"))
        assertTrue(
            "必须有记忆容器（集合字段）",
            code.hasSnippet("mmrUnusableUris"),
        )
        assertTrue(
            "读不出元数据时必须把结论记下来",
            code.hasSnippet("mmrUnusableUris.add("),
        )
        assertTrue(
            "调 MMR 之前必须先查这个记忆（只加不查等于没记忆）",
            code.hasSnippet("mmrUnusableUris.contains("),
        )
    }

    /**
     * MPEG-TS 必须**直接跳过 MMR**，不试那次必然失败的探测。
     *
     * 2026-09-24 真机读数：`Dolby OnOff.ts` 每次冷启动都先让 MMR 试一遍，实测 **2.23 秒**
     * （`thumb:read` 11:43:43.926 → `no metadata` 11:43:46.153），而结论**每次都一样**。
     * 按容器预判跳过它，TS 总耗时 6.9 秒 → 约 4.7 秒。
     *
     * 判据同时查两处：读取路径**用了**判定，且判定**本身存在**——只查前者会放过
     * 「判定写了但没接线」这一态（症状与没做完全相同）。
     */
    @Test
    fun readerSkipsMmrForTransportStream() {
        val reader = stripCommentsAndBlocks(read("media/VideoThumbnailReader.kt"))
        assertTrue(
            "读取路径必须按容器类型跳过 MPEG-TS 的 MMR 探测（否则每次冷启动白花约 2.2 秒）",
            reader.hasSnippet("isMpegTs("),
        )
        val container = stripCommentsAndBlocks(read("media/VideoContainerMime.kt"))
        assertTrue(
            "VideoContainerMime 必须提供 isMpegTs 判定",
            container.hasSnippet("fun isMpegTs("),
        )
    }

    /**
     * GPU 抓帧必须**加速播放**。
     *
     * 2026-09-24 真机实证：采样按墙钟推进，实时播放时 6 秒预算只覆盖约 6 秒内容，而杜比视界
     * 演示片黑场长达十余秒 —— `Dolby OnOff.ts` 采满 16 次、最终 `chosen lum=5`（阈值 16），
     * 交出的仍是暗图。加速后同样的墙钟预算能覆盖到黑场之后。
     */
    @Test
    fun grabberPlaysFasterToCrossLongBlackIntro() {
        val service = stripCommentsAndBlocks(read("media/thumb/ThumbnailService.kt"))
        assertTrue(
            "GPU 抓帧播放器必须设播放倍速（否则越不过十余秒的黑场）",
            service.hasSnippet("setPlaybackSpeed("),
        )
        val proto = read("media/thumb/ThumbnailProtocol.kt")
        assertTrue(
            "倍速必须是具名常量（不许散落魔法数字）",
            proto.hasSnippet("GRAB_PLAYBACK_SPEED"),
        )
    }

    /**
     * GPU 抓帧路径**必须多帧采样**（不能只抓首帧）。
     *
     * 2026-09-23 真机读数：`Dolby OnOff.ts` 首帧 `chosen lum=1`（全黑），而用户确认该片片头
     * 黑场约 3~5 秒。只抓首帧就必然交出黑图。修法是**不 seek、让播放自然推进**、按间隔连续
     * 采样并始终保留最亮的一张（seek 对时长未知的 TS 无效，见另一条门）。
     *
     * 判据三项缺一不可：① 有采样间隔常量；② 走了采样终止判据；③ 收尾用的是「手上最亮的那张」
     * （`finishWithBest`）—— 只判前两项会放过「采了但扔了」的写法。
     */
    @Test
    fun serviceSamplesMultipleFrames() {
        val code = stripCommentsAndBlocks(read("media/thumb/ThumbnailService.kt"))
        assertTrue(
            "GPU 路径必须按 SAMPLE_INTERVAL_MS 节流采样（只抓首帧时黑片头必然交出黑图）",
            code.hasSnippet("SAMPLE_INTERVAL_MS"),
        )
        assertTrue(
            "必须用 shouldContinueSampling 判定继续/收手",
            code.hasSnippet("shouldContinueSampling("),
        )
        assertTrue(
            "收尾必须用「手上最亮的那张」（否则采了多帧却丢掉）",
            code.hasSnippet("finishWithBest("),
        )
        assertTrue(
            "必须保留最亮帧的后备字段（超时/预算用尽时要能交出它，而不是判失败）",
            code.hasSnippet("bestLuminance"),
        )
    }

    /**
     * 帧回调必须**每帧都消费**（`updateTexImage`），不能在「不需要这一帧」时跳过。
     *
     * 否则 BufferQueue 堆满 → 解码器阻塞 → 后续帧不再到达 → 采样循环永远等不到新帧，
     * 表现为「等到超时也没画面」。且 `captureFrame` 里**不得**再调一次 `updateTexImage`：
     * 那会消费掉下一帧，使「取到的帧」与「刚通知的帧」错位。
     */
    @Test
    fun grabberConsumesEveryFrameExactlyOnce() {
        val grabberCode = stripCommentsAndBlocks(read("media/thumb/GlFrameGrabber.kt"))
        assertFalse(
            "不得再用「只回调首帧」的一次性限制（那正是「只抓首帧」的实现形态）",
            grabberCode.hasSnippet("frameDelivered"),
        )
        assertEquals(
            "updateTexImage 必须恰好出现 1 次（在帧回调里、每帧消费）。出现 2 次说明 captureFrame " +
                "里也调了，会消费掉下一帧导致错位；0 次说明没消费，BufferQueue 会堆满堵死解码器",
            1,
            Regex("updateTexImage\\(\\)").findAll(grabberCode).count(),
        )
    }

    /**
     * GPU 抓帧路径**禁止 seek 重试**（2026-09-23 真机回归：TS 缩略图重新消失）。
     *
     * 这条路径服务的正是 MPEG-TS / 杜比视界，而这类流的**时长常常未知**
     * （`MainActivityPlayers.kt` 的 `TS_TIMESTAMP_SEARCH_BYTES` 就是为「PCR 扫不到 → 时长
     * 为 TIME_UNSET → 拖不动」加的）。时长未知时 `seekTo` 落不到目标位置、等不到新帧 →
     * 只能空等到超时 → 该 URI 连败两次触发熔断 → **进程存活期间再也不尝试**。
     *
     * 判据用 `player?.seekTo` / `player.seekTo`：只在这条抓帧链路上判，不影响播放器自身的 seek。
     */
    @Test
    fun serviceMustNotSeekWhileGrabbing() {
        val code = stripCommentsAndBlocks(read("media/thumb/ThumbnailService.kt"))
        assertFalse(
            "抓帧服务不得 seek：TS 时长常未知、seek 无效，会空等到超时并触发熔断（TS 缩略图消失）",
            code.hasSnippet("seekTo("),
        )
    }

    /**
     * 磁盘缓存键**必须含取帧算法版本**。
     *
     * 否则改了选帧/渲染逻辑后，用户机器上已缓存的旧图（例如修好「黑开头」之前的黑图）
     * 仍会命中，表现为「修了跟没修一样」——这正是 2026-09-23 反馈「2 没变化」的第二个原因。
     */
    @Test
    fun diskCacheKeyIncludesAlgorithmVersion() {
        val code = stripCommentsAndBlocks(read("media/thumb/ThumbnailDiskCache.kt"))
        assertTrue(
            "缓存键必须含 CACHE_ALGORITHM_VERSION，否则算法升级后旧缓存继续命中",
            code.hasSnippet("ThumbnailProtocol.CACHE_ALGORITHM_VERSION"),
        )
    }

    /**
     * GL 资源必须在**创建它的线程**上释放。
     *
     * EGL 上下文属于「当前线程」，在协调线程上 `close()` 会把 `eglMakeCurrent`/`glDelete*`
     * 作用到一个 current 并不在本线程的上下文上 —— 释放失败或行为未定义。
     * 判据：`grabber.close()` 必须包在发往工作线程的 `post { }` 里。
     */
    @Test
    fun glResourcesAreClosedOnOwningThread() {
        val code = stripCommentsAndBlocks(read("media/thumb/ThumbnailService.kt"))
        val closeAt = code.indexOf("grabber?.close()")
        assertTrue("找不到 grabber?.close()", closeAt >= 0)
        val before = code.substring(0, closeAt)
        val postAt = before.lastIndexOf("post {")
        assertTrue(
            "grabber.close() 必须投递到工作线程（GL 上下文属于创建它的线程），当前没看到包裹它的 post { }",
            postAt >= 0 && closeAt - postAt < 400,
        )
    }
}
