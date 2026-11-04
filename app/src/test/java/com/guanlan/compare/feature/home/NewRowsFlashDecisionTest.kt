package com.guanlan.compare.feature.home

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 「这次刷新该不该给新增行亮一下」的判据门（纯函数 `shouldFlashNewRows`）。
 *
 * 为什么要有这枚门：这条判据原先写成「版本号 != 上次看到的版本号」，而"上次看到的"用
 * **当前版本号**初始化 —— 冷启动时缓存先播种、真正的查询后回来，查询若在列表页第一次组合
 * 之前落地，那次变化就被当成"早就看过了"，一次都不亮（真机 2026-11-02 报障）。
 * 源码扫描判不出这一态（两种写法在源码上都长得像"比较版本号"），只能把判据抽成纯函数按读数判。
 */
class NewRowsFlashDecisionTest {

    @Test
    fun pendingNewRowsThatAreOnScreenStillFlash() {
        assertTrue(
            "还有没被看见的新增、且它在渲染列表里能找到行 —— 必须亮（冷启动也走这条）",
            shouldFlashNewRows(addedUris = setOf("a"), firstNewIndex = 0),
        )
    }

    @Test
    fun aSeenBatchIsNotFlashedTwice() {
        assertFalse(
            "亮过之后宿主会清空待播集合，于是这里拿到空集 —— 切 tab 回来不重播",
            shouldFlashNewRows(addedUris = emptySet(), firstNewIndex = 0),
        )
    }

    @Test
    fun newRowsThatAreFilteredOutAreNotFlashed() {
        assertFalse(
            "新增被范围白/黑名单或搜索挡在屏外：没有行可亮，也不许消费（筛回来时还要亮）",
            shouldFlashNewRows(addedUris = setOf("a"), firstNewIndex = -1),
        )
    }
}
