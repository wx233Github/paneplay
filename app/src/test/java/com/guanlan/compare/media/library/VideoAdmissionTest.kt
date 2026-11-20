package com.guanlan.compare.media.library

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

/** 候选 8：视频准入的唯一判定处。行为与旧的多处判定一致（回收站/容器/TS 内容复核）。 */
class VideoAdmissionTest {

    @Test
    fun trashPrefixIsRejected() {
        assertTrue(VideoAdmission.isTrashArtifact(".trashed-123-a.mp4", "/v/.trashed-123-a.mp4"))
        assertTrue(VideoAdmission.isTrashArtifact(".pending-9-b.mp4", null))
        assertFalse(VideoAdmission.isTrashArtifact("normal.mp4", "/v/normal.mp4"))
    }

    @Test
    fun trashDirectoryIsRejected() {
        assertTrue(VideoAdmission.isTrashArtifact("a.mp4", "/storage/.MediaTrash/a.mp4"))
        assertTrue(VideoAdmission.isTrashArtifact("a.mp4", "/x/.recycle/a.mp4"))
        assertTrue(VideoAdmission.isTrashArtifact("a.mp4", "/x/.Trash/a.mp4"))
        assertFalse(VideoAdmission.isTrashArtifact("a.mp4", "/storage/Movies/a.mp4"))
    }

    @Test
    fun unknownExtensionIsRejected() {
        assertFalse(VideoAdmission.admits("notes.txt", "/v/notes.txt"))
        assertFalse(VideoAdmission.isKnownVideoName("notes.txt"))
        assertTrue(VideoAdmission.isKnownVideoName("movie.mp4"))
    }

    @Test
    fun tsFamilyRequiresContainerSniff() {
        val dir = Files.createTempDirectory("admission").toFile()
        val real = File(dir, "real.ts")
        val packet = ByteArray(188).also { it[0] = 0x47 }
        real.writeBytes(packet + packet + packet)
        val fake = File(dir, "vite.config.ts").also { it.writeText("export default {}\n") }

        assertTrue(VideoAdmission.isRealContainer("real.ts", real.absolutePath))
        assertFalse(VideoAdmission.isRealContainer("vite.config.ts", fake.absolutePath))
        // 无绝对路径时无法校验，保留（不误删真 .ts）
        assertTrue(VideoAdmission.isRealContainer("x.ts", null))
    }

    @Test
    fun nonTsNameNeedsNoSniff() {
        // 非 TS 家族不读内容，直接视为真容器
        assertTrue(VideoAdmission.isRealContainer("a.mp4", "/nonexistent/a.mp4"))
    }
}
