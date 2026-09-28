package com.guanlan.compare.feature.compare

import android.net.Uri
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import com.guanlan.compare.media.VideoMetadata
import com.guanlan.compare.playback.SourceRole
import java.lang.reflect.Proxy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 门：**显示编号取显示位置，不取身份序号**。
 *
 * 用户报障（2026-09-26）：「视频的顺序调换了，但是视频 n 还是不变，是不是有点怪」。
 * 修法是装配方（`MainActivity` 的 `videos = ...mapIndexedNotNull { slot, identity -> ... }`）
 * 把 `displayNumber = slot + 1` 写进 `CompareVideo`，其余显示点只读该字段。
 *
 * 本门直接构造「身份与位置不一致」的列表（把身份 3 放在第 0 格）来验证：
 *  - 编号跟**位置**走（第 0 格显示「视频 1」）；
 *  - 绑定仍跟**身份**走（它的 id 还是 `video-3`）；
 *  - 没有 `displayNumber` 的旧构造点回落身份编号（不炸）。
 *
 * 反向实验：把 `displayNumber` 改回按身份算（或让 `displayLabel` 忽略它）→ 门变红。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@UnstableApi
class VideoDisplayNumberTest {

    private fun fakePlayer(): Player = Proxy.newProxyInstance(
        Player::class.java.classLoader,
        arrayOf(Player::class.java),
    ) { proxy, method, args ->
        when (method.name) {
            "equals" -> proxy === args?.getOrNull(0)
            "hashCode" -> System.identityHashCode(proxy)
            "toString" -> "FakePlayer"
        }
        if (method.name == "getApplicationLooper") return@newProxyInstance android.os.Looper.getMainLooper()
        when (method.returnType) {
            Boolean::class.javaPrimitiveType -> false
            Int::class.javaPrimitiveType -> 0
            Long::class.javaPrimitiveType -> 0L
            Float::class.javaPrimitiveType -> 0f
            else -> null
        }
    } as Player

    /**
     * [displayNumber] 模拟装配方的写入（slot + 1）；
     * [identity] 是身份下标，用在 id/uri 上。
     */
    private fun video(
        identity: Int,
        displayNumber: Int = 0,
        customName: String? = null,
        fileName: String? = null,
    ): CompareVideo = CompareVideo(
        id = "video-$identity",
        uri = Uri.parse("content://fake/v$identity.mp4"),
        player = fakePlayer(),
        isReference = identity == 0,
        metadata = fileName?.let {
            VideoMetadata(width = 1920, height = 1080, mimeType = "video/avc", displayName = it)
        },
        role = if (identity == 0) SourceRole.REF else SourceRole.UPSCALE,
        customName = customName,
        displayNumber = displayNumber,
    )

    @Test
    fun numberFollowsDisplayPositionNotIdentity() {
        // 身份 3 被拖到第 0 格 → 装配方会给它 displayNumber = 1
        val moved = video(identity = 3, displayNumber = 1)
        assertEquals("编号必须跟位置走（第 1 格 → 视频 1）", "视频 1", moved.displayLabel())
        // 而身份没动：绑定仍指向 video-3
        assertEquals("身份键不得随排序改变", "video-3", moved.id)
    }

    @Test
    fun reversedOrderNumbersMatchTheirSlots() {
        // 模拟全量反转后的装配结果：videos[slot] 的 displayNumber == slot + 1
        val identities = listOf(3, 2, 1, 0)
        val videos = identities.mapIndexed { slot, identity -> video(identity, displayNumber = slot + 1) }
        assertEquals(
            listOf("视频 1", "视频 2", "视频 3", "视频 4"),
            videos.map { it.displayLabel() },
        )
        // 身份与编号的一一对应（证明是「位置决定编号」而非「身份即编号」的巧合）
        assertEquals("video-3", videos[0].id)
        assertEquals("video-0", videos[3].id)
    }

    @Test
    fun missingDisplayNumberFallsBackToIdentity() {
        // 旧构造点（测试/未接线）不传 displayNumber → 回落身份编号，不能出「视频 0」
        assertEquals("视频 3", video(identity = 2).displayLabel())
        assertTrue("未填时必须落在 1 起", video(identity = 2).displayLabel().endsWith("3"))
    }

    @Test
    fun customNameWinsOverNumberInEverySurface() {
        val v = video(identity = 3, displayNumber = 1, customName = "超分版")
        assertEquals("自定义名优先于编号", "超分版", v.displayLabel())
        assertEquals("带角色的标签同样优先自定义名", "超分版 · 超分", v.displayLabelWithRole())
    }

    @Test
    fun orderListShowsFileNameWithoutPositionNumber() {
        // 排序列表按文件名辨认，且**不含**位置序号（用户明确要求去掉「1.」）
        val v = video(identity = 2, displayNumber = 3, fileName = "clip_a.mp4")
        val label = v.orderListLabel(duplicateCount = 1)
        assertEquals("clip_a", label)
        assertTrue("列表文案不得带位置序号前缀", !label.startsWith("1."))
    }

    @Test
    fun duplicateFileNamesGetDisambiguatingSuffix() {
        // 同一文件导入两次：文件名相同 → 必须能区分（后缀取身份序号，拖动后不变）
        val first = video(identity = 1, displayNumber = 1, fileName = "same.mp4")
        val second = video(identity = 3, displayNumber = 2, fileName = "same.mp4")
        val videos = listOf(first, second)
        val counts = orderListDuplicateCounts(videos)
        assertEquals("同名两路，判重计数应为 2", 2, counts[first.id])
        assertEquals("same (2)", first.orderListLabel(counts.getValue(first.id)))
        assertEquals("same (4)", second.orderListLabel(counts.getValue(second.id)))
    }

    @Test
    fun distinctFileNamesGetNoNumericSuffix() {
        // 文件名不同时完全不出现数字后缀（避免无谓噪音）
        val videos = listOf(
            video(identity = 0, displayNumber = 1, fileName = "a.mp4"),
            video(identity = 1, displayNumber = 2, fileName = "b.mp4"),
        )
        val counts = orderListDuplicateCounts(videos)
        assertEquals("a", videos[0].orderListLabel(counts.getValue(videos[0].id)))
        assertEquals("b", videos[1].orderListLabel(counts.getValue(videos[1].id)))
    }

    @Test
    fun missingFileNameFallsBackToNumberSoRowsAreNeverBlank() {
        // 元数据未就绪（还没读到文件名）时不能出现空白行
        val v = video(identity = 1, displayNumber = 2, fileName = null)
        assertEquals("视频 2", v.orderListLabel(duplicateCount = 1))
    }

    /**
     * 门：**未重命名**的视频进重命名时，草稿必须预填列表里显示的默认名（文件名）。
     *
     * 用户报障（2026-09-28）：「未经过重命名的视频进去重命名不应该显示默认名吗」。
     * 缺陷态是 `customName.orEmpty()` → 空串，输入框空白，用户得照着列表重打一遍。
     *
     * 为什么不走 UI 断言：`AlertDialog` + `OutlinedTextField` 在 Robolectric 下因
     * 光标闪烁（无限动画）无法进入 idle，开/关自动时钟两种姿态都超时（本轮实测）。
     * 故把判定抽成 `renameInitialDraft` 纯函数，判据由本门承担。
     */
    @Test
    fun renameDraftPrefillsDefaultNameWhenUnnamed() {
        val unnamed = video(identity = 2, displayNumber = 3, fileName = "clip_a.mp4")
        assertEquals("未命名路应预填文件名", "clip_a", renameInitialDraft(unnamed, duplicateCount = 1))
    }

    /** 已重命名的路进重命名时，草稿取**自定义名**（不是默认名），便于在其基础上改。 */
    @Test
    fun renameDraftPrefersExistingCustomName() {
        val named = video(identity = 2, displayNumber = 3, customName = "超分版", fileName = "clip_a.mp4")
        assertEquals("已命名路应预填自定义名", "超分版", renameInitialDraft(named, duplicateCount = 1))
    }

    /**
     * 门：预填默认名后**直接保存**（没改字）必须写空串，不得把默认名固化成自定义名。
     *
     * 固化会留下「假自定义名」：看着与默认名相同，但以后改默认名规则时不会跟着变，
     * 且会话存档里多一堆冗余字符串。
     *
     * 反向实验：改成无条件 `return draft` → 本门第一条断言变红。
     */
    @Test
    fun savingUnchangedDefaultWritesBlank() {
        assertEquals("未改动应写空串", "", renameValueToPersist("clip_a", "clip_a"))
        assertEquals("首尾空白也算未改动", "", renameValueToPersist("  clip_a  ", "clip_a"))
        assertEquals("清空输入同样写空串（= 恢复默认名）", "", renameValueToPersist("", "clip_a"))
        assertEquals("真正改过才写入", "我的名字", renameValueToPersist("我的名字", "clip_a"))
    }
}
