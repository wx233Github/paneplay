package com.guanlan.compare.feature.compare

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 工具栏配置的门。
 *
 * 判据从**用户拍板的交互**推导，不从实现反推：
 *  · 默认值必须等于改造前的写死布局（升级后用户看不出变化）
 *  · 点「可选项」→ 进滚动区末尾
 *  · 钉固定槽时槽位被占 → 两者互换（不能把原项凭空顶掉）
 *  · 同一功能任何时刻只能出现在一处
 *  · 「用户故意移除」与「程序新增」在存档里必须可区分——这是本文件最要紧的一组用例
 */
class ToolbarConfigTest {

    // ── 默认值：升级后用户看不出变化 ────────────────────────────────────────

    @Test
    fun defaultMatchesTheOldHardcodedToolbar() {
        val d = ToolbarConfig.DEFAULT
        assertEquals(ToolbarItem.PLAY_ALL, d.pinnedLeft)
        assertEquals(ToolbarItem.LAYOUT, d.pinnedRight)
        assertEquals(
            listOf(
                ToolbarItem.SCOPE, ToolbarItem.SYNC_RESTORE, ToolbarItem.AUTO_REPLAY,
                ToolbarItem.VOLUME, ToolbarItem.BRIGHTNESS, ToolbarItem.ORIENTATION,
                ToolbarItem.CONTROL, ToolbarItem.INSPECT,
            ),
            d.scrolling,
        )
        assertEquals("默认配置必须用上全部 10 个功能", ToolbarItem.entries.size, d.present.size)
        assertTrue("默认不该有可选项", d.available.isEmpty())
    }

    /** 呈现顺序必须是「左固定 → 滚动 → 右固定」，否则渐隐与固定位会跟真实渲染对不上。 */
    @Test
    fun presentFollowsRealRenderOrder() {
        val c = ToolbarConfig.DEFAULT
        assertEquals(ToolbarItem.PLAY_ALL, c.present.first())
        assertEquals(ToolbarItem.LAYOUT, c.present.last())
    }

    // ── 往返 ────────────────────────────────────────────────────────────────

    @Test
    fun serializeParseRoundTrips() {
        val configs = listOf(
            ToolbarConfig.DEFAULT,
            ToolbarConfig.DEFAULT.hide(ToolbarItem.VOLUME).pin(ToolbarItem.SCOPE, toLeft = true),
            ToolbarConfig(null, null, listOf(ToolbarItem.INSPECT)),
        )
        configs.forEach { c ->
            assertEquals("往返后必须完全一致：$c", c, ToolbarConfig.parse(c.serialize()))
        }
    }

    // ── 本文件最要紧的一组：新增 vs 故意移除 ────────────────────────────────

    @Test
    fun itemMissingFromArchiveIsTreatedAsNewAndAppended() {
        // 模拟「老存档」：那时还没有 ORIENTATION 这一项（字符串里没有它的任何记录）
        val oldArchive = ToolbarItem.entries
            .filter { it != ToolbarItem.ORIENTATION }
            .joinToString(",") { "${it.id}=${if (it == ToolbarItem.PLAY_ALL) "L" else if (it == ToolbarItem.LAYOUT) "R" else "S"}" }

        val parsed = ToolbarConfig.parse(oldArchive)
        assertTrue(
            "存档里没有记录的功能 = 程序新增，必须补进滚动区（否则老用户永远看不到新功能）",
            ToolbarItem.ORIENTATION in parsed.scrolling,
        )
        assertEquals("新增项补在滚动区末尾", ToolbarItem.ORIENTATION, parsed.scrolling.last())
    }

    @Test
    fun itemDeliberatelyHiddenStaysHiddenAcrossRestart() {
        // 用户故意把「亮度」收进可选项 —— 存档里必须留下 H 记录
        val hidden = ToolbarConfig.DEFAULT.hide(ToolbarItem.BRIGHTNESS)
        assertTrue("存档必须写出 H，否则重启后会当成新增功能自己复活", "brightness=H" in hidden.serialize())

        val reloaded = ToolbarConfig.parse(hidden.serialize())
        assertEquals("用户故意移除的功能，重启后必须还是移除状态", ToolbarZone.HIDDEN, reloaded.zoneOf(ToolbarItem.BRIGHTNESS))
        assertTrue(ToolbarItem.BRIGHTNESS in reloaded.available)
    }

    // ── 容错：坏存档不能崩，也不能把工具栏变成空条 ──────────────────────────

    @Test
    fun garbageArchiveFallsBackToDefault() {
        listOf(null, "", "   ", "不是配置", "a=b|c=d", "play_all", "play_all=X", ",,,")
            .forEach { raw -> assertEquals("坏输入「$raw」应回落默认", ToolbarConfig.DEFAULT, ToolbarConfig.parse(raw)) }
    }

    @Test
    fun unknownIdsAreDropped() {
        // 老版本读到新版本写的功能 id：丢它，其余照常
        val raw = "play_all=L,scope=S,未来新功能=S,layout=R"
        val parsed = ToolbarConfig.parse(raw)
        assertEquals(ToolbarItem.PLAY_ALL, parsed.pinnedLeft)
        assertEquals(ToolbarItem.LAYOUT, parsed.pinnedRight)
        assertTrue(ToolbarItem.SCOPE in parsed.scrolling)
        // 其余没被记录的功能按「新增」补齐，但绝不能凭空多出未知项
        assertEquals(ToolbarItem.entries.toSet(), parsed.present.toSet())
    }

    @Test
    fun duplicateEntriesKeepFirstOccurrence() {
        val raw = "play_all=L,scope=S,volume=S,scope=S,layout=R"
        val parsed = ToolbarConfig.parse(raw)
        assertEquals("重复 id 只认第一次", 1, parsed.scrolling.count { it == ToolbarItem.SCOPE })
    }

    @Test
    fun allHiddenFallsBackToDefaultInsteadOfEmptyToolbar() {
        val raw = ToolbarItem.entries.joinToString(",") { "${it.id}=H" }
        assertEquals("全隐藏必须回落默认——工具栏不能变成一条空条", ToolbarConfig.DEFAULT, ToolbarConfig.parse(raw))
    }

    // ── 编辑器操作 ──────────────────────────────────────────────────────────

    @Test
    fun appendGoesToEndOfScrolling() {
        val c = ToolbarConfig.DEFAULT.hide(ToolbarItem.VOLUME).appendToScrolling(ToolbarItem.VOLUME)
        assertEquals(ToolbarItem.VOLUME, c.scrolling.last())
    }

    @Test
    fun appendExistingItemIsNoOp() {
        val c = ToolbarConfig.DEFAULT
        assertEquals("已在工具栏上的功能不该被重复加入", c, c.appendToScrolling(ToolbarItem.SCOPE))
    }

    @Test
    fun pinningOntoOccupiedSlotSwapsInsteadOfDropping() {
        // 「检查」钉到左槽，而左槽是「播放全部」→ 播放全部必须回到滚动区，不能消失
        val c = ToolbarConfig.DEFAULT.pin(ToolbarItem.INSPECT, toLeft = true)
        assertEquals(ToolbarItem.INSPECT, c.pinnedLeft)
        assertTrue("被顶掉的原固定项必须回到滚动区，否则功能凭空消失", ToolbarItem.PLAY_ALL in c.scrolling)
        assertEquals("任何功能都只能出现一次", ToolbarItem.entries.size, c.present.size)
    }

    @Test
    fun pinningIsPerSlot() {
        val c = ToolbarConfig.DEFAULT.pin(ToolbarItem.CONTROL, toLeft = false)
        assertEquals(ToolbarItem.CONTROL, c.pinnedRight)
        assertEquals("钉右不应影响左槽", ToolbarItem.PLAY_ALL, c.pinnedLeft)
        assertTrue(ToolbarItem.LAYOUT in c.scrolling)
    }

    @Test
    fun hideMovesItemToAvailable() {
        val c = ToolbarConfig.DEFAULT.hide(ToolbarItem.LAYOUT)
        assertNull(c.pinnedRight)
        assertTrue(ToolbarItem.LAYOUT in c.available)
        assertFalse(ToolbarItem.LAYOUT in c.present)
    }

    @Test
    fun moveInScrollingReordersAndClampsIndex() {
        val c = ToolbarConfig.DEFAULT
        val moved = c.moveInScrolling(ToolbarItem.INSPECT, 0)
        assertEquals("拖到最前", ToolbarItem.INSPECT, moved.scrolling.first())

        val clamped = c.moveInScrolling(ToolbarItem.SCOPE, 999)
        assertEquals("越界索引要被夹住，不能崩也不能丢项", ToolbarItem.SCOPE, clamped.scrolling.last())
        assertEquals(8, clamped.scrolling.size)
    }

    @Test
    fun moveIgnoresItemsNotInScrollingArea() {
        val c = ToolbarConfig.DEFAULT
        assertEquals("固定槽里的项不参与滚动区调序", c, c.moveInScrolling(ToolbarItem.PLAY_ALL, 0))
    }

    @Test
    fun everyOperationKeepsSingleOccurrenceInvariant() {
        // 一串随机操作后，任一功能仍只能出现一次
        var c = ToolbarConfig.DEFAULT
        c = c.pin(ToolbarItem.SCOPE, toLeft = true)
        c = c.pin(ToolbarItem.PLAY_ALL, toLeft = false)
        c = c.hide(ToolbarItem.VOLUME).appendToScrolling(ToolbarItem.VOLUME)
        c = c.moveInScrolling(ToolbarItem.INSPECT, 0)
        c = c.pin(ToolbarItem.INSPECT, toLeft = true)

        assertEquals(c.present.size, c.present.toSet().size)
        assertNull("两个固定槽不能是同一项", c.pinnedLeft?.takeIf { it == c.pinnedRight })
        assertEquals(ToolbarItem.entries.size, c.present.size)
    }
}
