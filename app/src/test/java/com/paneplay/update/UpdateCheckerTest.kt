package com.paneplay.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 更新版本比较的纯逻辑单测（不依赖 Android / 网络）。
 *
 * 判据来源（产品约定）：GitHub Release 用语义 tag `vX.Y.Z`；本地 `BuildConfig.VERSION_NAME` 形如 `0.1.0`。
 * 版本号按数字段比较，缺段补 0；预发布后缀忽略。
 */
class UpdateCheckerTest {
    @Test
    fun remoteNewerIsMinusOne() {
        assertEquals(-1, UpdateChecker.compareVersions("0.1.0", "0.2.0"))
        assertEquals(-1, UpdateChecker.compareVersions("0.1.0", "1.0.0"))
        assertEquals(-1, UpdateChecker.compareVersions("0.9.0", "0.10.0"))
    }

    @Test
    fun sameVersionIsZero() {
        assertEquals(0, UpdateChecker.compareVersions("0.1.0", "0.1.0"))
        assertEquals(0, UpdateChecker.compareVersions("1.2.3", "1.2.3.0"))
    }

    @Test
    fun remoteOlderIsPlusOne() {
        assertEquals(1, UpdateChecker.compareVersions("0.2.0", "0.1.0"))
        assertEquals(1, UpdateChecker.compareVersions("0.10.0", "0.9.0"))
    }

    @Test
    fun prereleaseSuffixIsIgnored() {
        assertEquals(0, UpdateChecker.compareVersions("1.0.0", "1.0.0-beta1"))
    }

    @Test
    fun semanticTagDetection() {
        assertTrue(UpdateChecker.isSemanticTag("v0.2.0"))
        assertTrue(UpdateChecker.isSemanticTag("1.2.3"))
        assertFalse(UpdateChecker.isSemanticTag("ci-20261206-1353-app-arm64-v8a-perf-r79"))
        assertFalse(UpdateChecker.isSemanticTag("nightly"))
    }
}
