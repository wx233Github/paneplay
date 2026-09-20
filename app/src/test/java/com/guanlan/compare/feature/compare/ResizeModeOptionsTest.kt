package com.guanlan.compare.feature.compare

import androidx.media3.ui.AspectRatioFrameLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 「画面比例」三档的取值门。
 *
 * 为什么需要它：这三个值都是 Int，**写错编译器不会报错**。曾把「适配」写成
 * `ViewGroup.LayoutParams.MATCH_PARENT`（-1）而 `RESIZE_MODE_FIT` 是 0，
 * 结果「适配」与「填充」表现相同、且再也回不到适配（用户报障）。
 * 本门锁住三档是**互不相同**的 ExoPlayer 常量。
 */
class ResizeModeOptionsTest {
    @Test
    fun threeOptionsAreDistinctExoPlayerConstants() {
        val values = RESIZE_MODE_OPTIONS.map { it.first }
        assertEquals("画面比例必须恰好三档", 3, values.size)
        assertEquals(
            "三档必须互不相同，否则有两档表现完全一样",
            3,
            values.toSet().size,
        )
        assertEquals(
            "「适配」必须是 RESIZE_MODE_FIT（不是 LayoutParams.MATCH_PARENT 之类的合法 Int）",
            AspectRatioFrameLayout.RESIZE_MODE_FIT,
            values[0],
        )
        assertEquals(AspectRatioFrameLayout.RESIZE_MODE_FILL, values[1])
        assertEquals(AspectRatioFrameLayout.RESIZE_MODE_ZOOM, values[2])
        assertTrue("档位文案不得为空", RESIZE_MODE_OPTIONS.all { it.second.isNotBlank() })
    }
}
