package com.paneplay.media.library

import android.os.Build
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * 卷根文件系统扫描的行为门（**真造目录树**，不是扫源码）。
 *
 * 为什么必须真跑：这条路径的判据全是「哪个目录下钻、哪个不下钻」，而它坏掉的表现是
 * 「开关打开没作用」（跳过太多）或「列表里冒出 .nomedia 里的东西」（跳过太少）——
 * 两者都不是异常，只有真的摆一棵树进去才能判。
 *
 * 临时目录的形态刻意做成与设备一致：`root/Movies/…`、`root/.hidden/…`、`root/Doc/.nomedia/…`。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class VolumeScannerTest {
    @get:Rule
    val temp = TemporaryFolder()

    private fun file(relative: String, bytes: Int = 16): File {
        val target = File(temp.root, relative)
        target.parentFile?.mkdirs()
        target.writeBytes(ByteArray(bytes))
        return target
    }

    // 2026-11-17 语义反转：`indexHidden` 缺省 **true = 默认收录隐藏项**（界面上「隐藏文件/目录」
    // 开关打开才传 false）。判据名里的「默认」跟着这条缺省值走。
    // 扫描规则的测试不碰真解码：内容复核一律放行（专项见 `unplayableFileIsDropped`）。
    private fun scan(ignoreNoMedia: Boolean = false, indexHidden: Boolean = true) =
        VolumeScanner.scanRoots(listOf(temp.root), ignoreNoMedia, indexHidden, isPlayable = { true })

    private fun names(ignoreNoMedia: Boolean = false, indexHidden: Boolean = true) =
        scan(ignoreNoMedia, indexHidden).map { it.displayName }.toSet()

    // ── 可见集 ────────────────────────────────────────────────────────────────

    @Test
    fun mediaTrashDirectoryIsSkippedEvenWhenIndexingHidden() {
        file("Movies/a.mp4")
        file(".MediaTrash/gone.mp4")
        file(".Trash/gone2.mp4")

        assertEquals("回收站目录里的视频任何档位都不收录", setOf("a.mp4"), names(indexHidden = true))
        assertEquals("回收站目录里的视频任何档位都不收录", setOf("a.mp4"), names(indexHidden = false))
    }

    @Test
    fun collectsVideoFilesAndIgnoresOthers() {
        file("Movies/a.mp4")
        file("Movies/notes.txt")
        file("Movies/b.mkv")

        assertEquals(setOf("a.mp4", "b.mkv"), names())
    }

    @Test
    fun dotDirectoriesAreCollectedByDefaultAndSkippedWhenHiding() {
        file("Movies/a.mp4")
        file(".hidden/secret.mp4")

        assertTrue("默认（包含隐藏项）必须看到点目录里的视频", "secret.mp4" in names(indexHidden = true))
        assertFalse("打开「隐藏文件/目录」（indexHidden = false）后不得下钻点目录", "secret.mp4" in names(indexHidden = false))
    }

    /**
     * `.nomedia` 这一档的默认值**与点目录相反**，是刻意的：
     * 只有「忽略 .nomedia」打开时才跳过它，默认不忽略（对齐 only_player 的
     * `shouldIgnoreNoMediaFiles = false`）。
     */
    @Test
    fun noMediaDirectoriesAreCollectedUnlessIgnoringIsOn() {
        file("Movies/a.mp4")
        file("Download/.nomedia")
        file("Download/fromNoMedia.mp4")

        assertTrue(
            "默认**不忽略** .nomedia，所以默认就该收到它里面的视频",
            "fromNoMedia.mp4" in names(ignoreNoMedia = false),
        )
        assertFalse(
            "打开「忽略 .nomedia 目录」后整棵跳过",
            "fromNoMedia.mp4" in names(ignoreNoMedia = true),
        )
    }

    /**
     * 扩展名像视频、但内容读不出视频轨的文件不进库（用户 2026-12-12 报：这类文件点开不能播、
     * 媒体信息也没有）。判据只看内容复核的结论，与扩展名无关。
     */
    @Test
    fun unplayableFileIsDropped() {
        file("Movies/good.mp4")
        file("Movies/broken.mp4")

        val rows = VolumeScanner.scanRoots(
            listOf(temp.root),
            isPlayable = { it.name != "broken.mp4" },
        )

        assertEquals(listOf("good.mp4"), rows.map { it.displayName })
    }

    @Test
    fun hiddenNamedFilesAreCollectedByDefaultAndSkippedWhenHiding() {
        file("Movies/.thumb.mp4")
        file("Movies/normal.mp4")

        assertTrue("默认（包含隐藏项）点开头的文件也要收", ".thumb.mp4" in names(indexHidden = true))
        assertFalse("打开「隐藏文件/目录」后点开头的文件算隐藏项", ".thumb.mp4" in names(indexHidden = false))
    }

    /**
     * 回收站 / 写入中的残留（`.trashed-xxx.mp4` / `.pending-xxx.mp4`）无论隐藏开关如何都不该被收：
     * 它们是「已删除 / 未写完」的文件，扩展名仍是 .mp4，混进库就会出现「删了还在」。
     */
    @Test
    fun trashAndPendingArtifactsAreNeverCollected() {
        file("Movies/.trashed-1797449761-Record_x.mp4")
        file("Movies/.pending-1797449762-Record_y.mp4")
        file("Movies/keep.mp4")

        assertEquals(setOf("keep.mp4"), names(indexHidden = true))
        assertEquals(setOf("keep.mp4"), names(indexHidden = false))
    }

    /**
     * `.ts` 扩展名太泛：文本 / TypeScript 源码 / HLS 分片都可能叫 `.ts`。全盘扫描必须按文件头
     * 确认是真 MPEG-TS 才收，否则列表里会冒出「后缀是 ts 但不是视频」的条目（用户 2026-11-19 报）。
     */
    @Test
    fun fakeTsFilesAreSkippedButRealMpegTsIsCollected() {
        // 真 MPEG-TS：固定 188 字节包，每包首字节 0x47
        val real = file("Movies/real.ts")
        real.writeBytes(ByteArray(188 * 4) { i -> if (i % 188 == 0) 0x47.toByte() else 0x00 })
        // 假 .ts：普通文本（模拟 TypeScript 源码 / 缓存杂文件）
        file("Movies/fake.ts").writeText("export const x = 1\n".repeat(20))
        file("Movies/a.mp4")

        assertEquals("伪装的 .ts 不得收录，真 MPEG-TS 要收", setOf("real.ts", "a.mp4"), names())
    }

    /** 系统目录即使有「所有文件访问」也读不到，进去只是白费时间（且会拖慢整个扫描）。 */
    @Test
    fun androidDataSubtreeIsNeverDescended() {
        file("Android/data/one.only.player/files/cache.mp4")
        file("Android/obb/com.x/y.mp4")
        file("Movies/real.mp4")

        assertEquals(
            "Android/data 与 Android/obb 两棵子树任何档位都不下钻",
            setOf("real.mp4"),
            names(indexHidden = false),
        )
        assertEquals(setOf("real.mp4"), names(indexHidden = true))
    }

    // ── 行的内容 ──────────────────────────────────────────────────────────────

    /**
     * 分组键必须是**相对卷根**的路径：用绝对父目录会让同一个文件夹在文件夹模式里分裂成两行
     *（`Movies` 与 `/storage/…/Movies`），而两行是同一批文件。
     */
    @Test
    fun folderPathIsRelativeToTheScannedRoot() {
        file("Movies/2024/a.mp4")
        file("root-level.mp4")

        val rows = scan().associateBy { it.displayName }

        assertEquals("Movies/2024", rows.getValue("a.mp4").folderPath)
        assertEquals("直接放在卷根的文件归存储根", "", rows.getValue("root-level.mp4").folderPath)
        assertEquals("内部存储", LibraryFolderPath.nameOf(rows.getValue("root-level.mp4").folderPath))
    }

    @Test
    fun rowsCarrySizeAndModificationTimeButNoFabricatedDuration() {
        val target = file("Movies/a.mp4", bytes = 2048)

        val row = scan().single()

        assertEquals(2048L, row.sizeBytes)
        assertEquals(target.lastModified(), row.dateModifiedMs)
        assertEquals(
            "时长不虚构：为了一个读数去逐文件跑 MMR 会让扫描从秒级变分钟级，0 在界面上等于「不显示角标」",
            0L,
            row.durationMs,
        )
        assertTrue("行 URI 必须是可播的 file:// ", row.uri.toString().startsWith("file://"))
        assertEquals(target.absolutePath, row.filePath)
    }

    @Test
    fun hiddenProvenanceIsMarked() {
        file(".hidden/secret.mp4")
        file("Movies/normal.mp4")

        val rows = scan(indexHidden = true).associateBy { it.displayName }

        assertTrue("点目录里的行必须标成隐藏来源", rows.getValue("secret.mp4").fromHiddenDir)
        assertFalse("可见目录里的行不得被标成隐藏来源", rows.getValue("normal.mp4").fromHiddenDir)
    }

    // ── 剪枝判据（纯函数，逐条判优先级） ──────────────────────────────────────

    @Test
    fun prunePolicyKeepsTheTwoSwitchAxesIndependent() {
        assertTrue(
            "点开头目录算隐藏（indexHidden = false = 界面上的「隐藏文件/目录」打开）",
            AllFilesScanPolicy.shouldSkipDirectory(".hidden", false, ignoreNoMedia = false, indexHidden = false),
        )
        assertFalse(
            "indexHidden = true（缺省，包含隐藏项）就不跳",
            AllFilesScanPolicy.shouldSkipDirectory(".hidden", false, ignoreNoMedia = false, indexHidden = true),
        )
        assertFalse(
            "默认**不忽略** .nomedia：ignoreNoMedia 关时含 .nomedia 的目录照常下钻",
            AllFilesScanPolicy.shouldSkipDirectory("Download", true, ignoreNoMedia = false, indexHidden = true),
        )
        assertTrue(
            "ignoreNoMedia 打开才跳含 .nomedia 的目录",
            AllFilesScanPolicy.shouldSkipDirectory("Download", true, ignoreNoMedia = true, indexHidden = false),
        )
        assertTrue(
            "两条判据彼此独立：只开 ignoreNoMedia 不得顺手放行点目录",
            AllFilesScanPolicy.shouldSkipDirectory(".hidden", false, ignoreNoMedia = true, indexHidden = false),
        )
        assertFalse(
            "普通目录不跳",
            AllFilesScanPolicy.shouldSkipDirectory("Movies", false, ignoreNoMedia = false, indexHidden = true),
        )
        assertTrue(
            "Android/data 按路径段判：只判名字会把整棵 Android 都跳掉，连 Android/media 也一起没了",
            AllFilesScanPolicy.shouldSkipSystemPath("/storage/emulated/0/Android/data"),
        )
        assertFalse(
            "Android/media 是合法的用户可见位置（很多 App 把视频放这），不得被跳过",
            AllFilesScanPolicy.shouldSkipSystemPath("/storage/emulated/0/Android/media"),
        )
    }

    // ── 权限判据（纯函数：三态逐条判，不必真机） ──────────────────────────────

    @Test
    fun allFilesAccessTakesEffectFromApi30() {
        assertTrue(
            "API 29 上 READ_EXTERNAL_STORAGE 就等于全盘读（那会儿还没有 MANAGE_EXTERNAL_STORAGE）",
            AllFilesAccess.hasAllFilesAccess(Build.VERSION_CODES.Q, false, true),
        )
        assertFalse(
            "API 30+ 起运行时的读媒体权限**不再**代表全盘：必须看系统状态位",
            AllFilesAccess.hasAllFilesAccess(Build.VERSION_CODES.R, false, true),
        )
        assertTrue(
            "API 30+ 上系统状态位为真才算拿到",
            AllFilesAccess.hasAllFilesAccess(Build.VERSION_CODES.R, true, false),
        )
    }
}
