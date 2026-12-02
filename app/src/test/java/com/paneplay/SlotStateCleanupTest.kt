package com.paneplay

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test
import com.paneplay.hasSnippet

/**
 * 门：**按身份（`video-N`）为键的状态，删除一路时必须逐项清理**。
 *
 * ## 为什么需要这道门（已经被咬过两次）
 *
 * 删除播放页某一路时，`finalizeDeleteVideoSlot` 负责把该路的状态清干净。而删除过的槽位
 * 会被 `VideoSlotPolicy.availableSlots` **优先复用**——残留项会被下一个视频静默继承：
 *
 * - 第一次漏清:码率/遥测/就绪态（`liveBitrateBps` 非 null → `computeBitrateAtReady` 的
 *   `liveBitrateBps[sourceId] == null` 判据恒 false → 新视频沿用上一个视频的码率）。
 * - 第二次漏清:`syncTelemetry`（峰值被 `SyncTelemetryCalculator.update` 的 previousPeak
 *   继承 → 新视频一上来就显示旧漂移峰值）、`degradedSources`（残留让新视频被
 *   `readySourcesRequiredForPlay` 与 `setExcludedFromSync` 当降级路排除出同步纠偏）。
 *
 * 共同形态是「加了一个以身份为键的容器，忘了加进清理清单」。逐次手改必然再漏，故用门锁住。
 *
 * ## 判据
 *
 * 扫描 `MainActivity.kt` 里所有 `String` 为键的容器声明，**减掉**明确豁免的「非槽位状态」，
 * 其余每个名字都必须出现在 [CLEANUP_FN] 的函数体内。新增按源容器而不清理 → 门变红。
 *
 * 豁免必须显式登记并写明理由（见 [EXEMPT]），避免「看起来像忘了改」。
 */
class SlotStateCleanupTest {

    private val mainActivity = File("src/main/java/com/paneplay/MainActivity.kt")

    /** 承载清理逻辑的函数名。 */
    private val cleanupFn = "finalizeDeleteVideoSlot"

    /**
     * 豁免：这些虽以 `String` 为键，但**不是**「删除一路就要清掉的槽位状态」。
     *
     * 每项都要理由，防止豁免清单变成垃圾桶。
     */
    private val exempt = mapOf(
        // 键是 URI 字符串（mediaMetadata[uri.toString()]），不是 video-N：换源换的正是它
        "videoMetadata" to "键是 URI 而非身份",
        // 是 Set 且经由唯一出口 setDegraded 清理，函数体里出现的是 setDegraded(sourceId, false)
        "degradedSources" to "经 setDegraded 唯一出口清理",
        // 自动重播节流时间戳：瞬态，不是用户可感知的槽位设置
        "lastAutoReplayAtMs" to "瞬态节流时间戳",
        // 长按手势期间的现场快照：手势结束即自行清空，与槽位生命周期无关
        "holdWasPlaying" to "长按手势瞬态现场",
        "holdFastRestore" to "长按手势瞬态现场",
        "holdSourceMutedBefore" to "长按手势瞬态现场",
        "holdStepActive" to "长按手势瞬态现场",
        // 连点步进的 seek 目标：瞬态，settle 后失效
        "rapidStepTargets" to "连点步进瞬态目标",
        // 键是 URI，而且**刻意**不按槽位清理：它是「这一支看到哪」的会话内读数，
        // 换源/删槽位之后仍然要能显示「已看 x%」（见 PlaybackProgress.kt）
        "livePlaybackProgressByUri" to "按 URI 记的会话内进度读数",
    )

    @Test
    fun everySourceKeyedContainerIsCleanedOnDelete() {
        val source = mainActivity.readText()
        val declared = declaredSourceKeyedContainers(source)
        assertTrue(
            "前置：必须扫到按身份为键的容器，否则本门是空转（声明形态可能变了：$declared）",
            declared.size >= 8,
        )

        val body = functionBody(source, cleanupFn)
        val missing = declared
            .filterNot { it in exempt }
            .filterNot { name -> body.hasSnippet("$name.remove(") || body.hasSnippet("$name.clear()") }

        assertTrue(
            "以下按身份为键的状态在 `$cleanupFn` 里没有清理：$missing。" +
                "删除过的槽位会被优先复用，残留会被下一个视频继承（码率/遥测/漂移峰值/降级态…）。" +
                "要么补一行 `<容器>.remove(sourceId)`，要么登记进本门的 exempt 并写明理由。",
            missing.isEmpty(),
        )
    }

    /**
     * 扫出「以 `String` 为键的容器」声明名。
     *
     * 覆盖本仓实际用到的四种形态：`mutableStateMapOf<String, …>` / `mutableMapOf<String, …>`
     * / `HashSet<String>` / `mutableSetOf<String>`。
     */
    private fun declaredSourceKeyedContainers(source: String): List<String> {
        val pattern = Regex(
            """val\s+(\w+)\s*=\s*(?:mutableStateMapOf|mutableMapOf|HashSet|mutableSetOf)<String>?""",
        )
        return pattern.findAll(source).map { it.groupValues[1] }.distinct().toList()
    }
}
