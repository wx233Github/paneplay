package com.guanlan.compare.media.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 改名校验的**纯函数门**（不碰 MediaStore、不碰 Compose）。
 *
 * 为什么值得单测：这几条在用户每敲一个字时都跑一次，错了的表现是
 * 「确定按钮始终灰着、但没人知道为什么」（空名/非法字符/重名三种原因混在一起）。
 * 每条判据都对应一种真实文件系统的行为，而不是实现细节的反推。
 */
class VideoNameRulesTest {

    @Test
    fun splitsBaseNameAndExtension() {
        assertEquals("Interstellar", VideoNameRules.baseName("Interstellar.mp4"))
        assertEquals(".mp4", VideoNameRules.extensionOf("Interstellar.mp4"))
        // 多个点：只有最后一个点之后算扩展名（`a.b.mp4` → 基名 `a.b`）
        assertEquals("a.b", VideoNameRules.baseName("a.b.mp4"))
        assertEquals(".mp4", VideoNameRules.extensionOf("a.b.mp4"))
        // 没有扩展名 / 以点开头的隐藏文件：整体当基名，扩展名为空
        assertEquals("novideo", VideoNameRules.baseName("novideo"))
        assertEquals("", VideoNameRules.extensionOf("novideo"))
        assertEquals(".nomedia", VideoNameRules.baseName(".nomedia"))
        assertEquals("", VideoNameRules.extensionOf(".nomedia"))
    }

    @Test
    fun rejectsEmptyName() {
        assertEquals(
            VideoNameError.EMPTY,
            VideoNameRules.validate("   ", ".mp4", emptyList(), "old.mp4"),
        )
    }

    @Test
    fun rejectsIllegalCharacters() {
        for (bad in listOf("a/b", "a\\b", "a:b", "a*b", "a?b", "a\"b", "a<b", "a>b", "a|b")) {
            assertEquals(
                "「$bad」里的字符在文件系统里不合法",
                VideoNameError.ILLEGAL_CHARS,
                VideoNameRules.validate(bad, ".mp4", emptyList(), "old.mp4"),
            )
        }
    }

    @Test
    fun rejectsTrailingDot() {
        // 末尾的点会被多数文件系统静默吃掉：改名"成功"了但名字与输入不一致
        assertEquals(
            VideoNameError.TRAILING_DOT,
            VideoNameRules.validate("new.", ".mp4", emptyList(), "old.mp4"),
        )
    }

    @Test
    fun rejectsExistingNameInTheSameFolderIgnoringCase() {
        // FAT 卡上 a.mp4 与 A.mp4 是同一个文件 → 判重名必须忽略大小写
        assertEquals(
            VideoNameError.DUPLICATE,
            VideoNameRules.validate("A", ".mp4", listOf("a.mp4", "b.mp4"), "old.mp4"),
        )
    }

    @Test
    fun allowsRenamingToItsOwnName() {
        // 只改了大小写、或干脆没改：要允许（否则用户点开对话框什么都没动却按不了确定）
        assertNull(VideoNameRules.validate("old", ".mp4", listOf("old.mp4"), "old.mp4"))
        assertNull(VideoNameRules.validate("Old", ".mp4", listOf("old.mp4"), "old.mp4"))
    }

    @Test
    fun allowsAFreshName() {
        assertNull(VideoNameRules.validate("new name", ".mp4", listOf("a.mp4"), "old.mp4"))
    }
}
