package com.paneplay.ui.theme

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 备注卡在滚动到边界时吃掉纵向拖动，否则交还给内容滚动。 */
class UpdateCheckNotesDragTest {
    @Test
    fun `到顶后向下拖要吃掉`() {
        assertTrue(blocksSheetDrag(startY = 100f, y = 160f, canScrollBackward = false, canScrollForward = true))
    }

    @Test
    fun `还能往回滚时向下拖要交还`() {
        assertFalse(blocksSheetDrag(startY = 100f, y = 160f, canScrollBackward = true, canScrollForward = true))
    }

    @Test
    fun `到底后向上拖要吃掉`() {
        assertTrue(blocksSheetDrag(startY = 300f, y = 200f, canScrollBackward = true, canScrollForward = false))
    }

    @Test
    fun `还能往下滚时向上拖要交还`() {
        assertFalse(blocksSheetDrag(startY = 300f, y = 200f, canScrollBackward = true, canScrollForward = true))
    }
}
