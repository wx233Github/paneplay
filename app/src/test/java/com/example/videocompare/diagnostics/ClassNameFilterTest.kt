package com.example.videocompare.diagnostics

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 主线程采样器的类名过滤器门。
 *
 * 挡的是「精确匹配漏掉嵌套类」：探针自己的 `FrameJankSampler$frameCallback$1` 与被排除的
 * 管线类 `AndroidUiDispatcher$dispatchCallback$1` 都是嵌套类，`className in set` 一律 miss。
 * 真机日志实锤了两个后果——探针自身占主线程样本 6~9%（注释明说要排掉，实际没排），
 * 且「排除管线类后能当发起者的只剩应用代码/公共 API」这条意图完全失效。
 */
class ClassNameFilterTest {

    @Test
    fun nestedProbeClassesAreFilteredOut() {
        val self = setOf("com.example.videocompare.diagnostics.FrameJankSampler")
        assertTrue(
            "探针自身的嵌套类必须被排掉，否则会挤掉真实热点",
            ClassNameFilter.matches("com.example.videocompare.diagnostics.FrameJankSampler\$frameCallback\$1", self),
        )
        assertTrue(ClassNameFilter.matches("com.example.videocompare.diagnostics.FrameJankSampler", self))
    }

    @Test
    fun nestedComposePlumbingClassesAreFilteredOut() {
        val plumbing = setOf(
            "androidx.compose.ui.platform.AndroidUiDispatcher",
            "androidx.compose.ui.platform.AndroidComposeView",
        )
        assertTrue(
            "AndroidUiDispatcher\$dispatchCallback\$1 正是要排除的「Compose 干活入口」",
            ClassNameFilter.matches("androidx.compose.ui.platform.AndroidUiDispatcher\$dispatchCallback\$1", plumbing),
        )
        assertTrue(
            ClassNameFilter.matches(
                "androidx.compose.ui.platform.AndroidComposeView\$snapshotObserver\$1",
                plumbing,
            ),
        )
    }

    @Test
    fun prefixIsNotMistakenForNestedClass() {
        // 同包不同类不得被误伤（`startsWith` 不带 $ 边界就会把 Foo 当成 FooBar 的父类）
        val self = setOf("com.example.videocompare.diagnostics.FrameJankSampler")
        assertFalse(
            ClassNameFilter.matches("com.example.videocompare.diagnostics.FrameJankSamplerExtra", self),
        )
        assertFalse(
            ClassNameFilter.matches("com.example.videocompare.diagnostics.Other", self),
        )
    }
}
