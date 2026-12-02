package com.paneplay.feature.compare

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test
import com.paneplay.hasSnippet

/**
 * 门：**禁止再用「把全部路当成活跃路」的写法**。
 *
 * ## 为什么要这道门
 *
 * `players.take(selectedUris.size)` 与 `selectedUris.indices` 这两个写法把**隐藏与已删除的槽**
 * 也算进「应该就绪 / 应该播完 / 应该统计」的范围。而停用路在 `stop()` 之后既不是 `READY`
 * 也不是 `ENDED`，于是：
 *  - `readySourcesRequiredForPlay.all { ready }` 永不为真 → 「等待所有视频准备完成」卡死；
 *  - `all { STATE_ENDED }` 永不为真 → 工具栏「重播全部」不出现、播完不重置播放态；
 *  - `allReady` 轮询永不满足 → 恢复定位必然超时（位置落不下去）。
 *
 * 真机已因此复现三条症状（隐藏后整页无法播放、添加后无法播放、重播键不出现）。
 * 这个写法在本仓曾有 **16 处**，逐个手改容易漏，故用门锁住：
 * 一律改走 `activePlayers` / `activeIdentities` / `activeSourceIds`（唯一真源）。
 *
 * ## 例外
 *
 * `active*` 三个属性自身的实现、以及确实需要「全部路」语义的地方（如重建/释放播放器时
 * 遍历全部槽以决定谁该被 release），可加 `@allow-all-sources` 标记豁免。
 * 豁免要显式写出来，避免"看起来像忘了改"。
 */
class ActiveSourceSetTest {

    private val root = File("src/main/java/com/paneplay")

    /**
     * 扫描**代码行**（剥掉行注释与块注释）；豁免行须带标记。
     *
     * 必须也剥块注释：KDoc 里常引用被禁写法作为反例说明（本仓 `activeSourceIds` 的
     * 注释就写了「禁止在别处写 players.take(...)」），不剥会把说明当违规。
     * 不用正则整体剥块注释（块注释起始符出现在字符串里会误吞后续内容）；逐行判配对。
     */
    private fun offenders(pattern: Regex, allowMarker: String): List<String> {
        val hits = mutableListOf<String>()
        root.walkTopDown().filter { it.isFile && it.extension == "kt" }.forEach { file ->
            var inBlockComment = false
            file.readLines().forEachIndexed { index, raw ->
                val trimmed = raw.trim()
                val startsBlock = trimmed.startsWith("/*")
                val code: String = when {
                    inBlockComment -> {
                        if (trimmed.hasSnippet("*/")) inBlockComment = false
                        ""
                    }
                    startsBlock -> {
                        if (!trimmed.hasSnippet("*/")) inBlockComment = true
                        ""
                    }
                    else -> raw.substringBefore("//")
                }
                if (!pattern.containsMatchIn(code)) return@forEachIndexed
                if (raw.contains(allowMarker)) return@forEachIndexed
                hits += "${file.name}:${index + 1}: ${raw.trim()}"
            }
        }
        return hits
    }

    @Test
    fun noCallSiteTreatsAllSlotsAsActivePlayers() {
        val hits = offenders(Regex("""players\.take\(\s*selectedUris\.size\s*\)"""), "@allow-all-sources")
        assertTrue(
            "禁止用 `players.take(selectedUris.size)` 做活跃路判定：它把隐藏/已删除的槽也算进去，" +
                "而停用路 stop() 后既非 READY 也非 ENDED → 「等待所有视频准备完成」卡死、" +
                "「重播全部」不出现、恢复定位必然超时（真机已复现）。" +
                "请改用 activePlayers / activeIdentities / activeSourceIds；" +
                "确实需要「全部路」时加 `@allow-all-sources` 标记并说明理由。命中：" + hits,
            hits.isEmpty(),
        )
    }

    @Test
    fun noCallSiteUsesRawSelectedUrisIndicesForActiveDecision() {
        // 只禁「直接拿全部身份做活跃判定」的高危形态；纯索引读取（如 saveSession 按身份全量写）
        // 是合法的——那正是「按身份存」的语义，不该被这道门挡住。
        val hits = offenders(
            Regex("""selectedUris\.indices\.mapNotNull\s*\{[^}]*players"""),
            "@allow-all-sources",
        )
        assertTrue(
            "禁止用 `selectedUris.indices.mapNotNull { players[...] }` 取活跃播放器：" +
                "该写法含隐藏/已删除的槽（stop 后既非 READY 也非 ENDED）。" +
                "请用 `activePlayers`（内部已按身份配对，不会错位）。命中：" + hits,
            hits.isEmpty(),
        )
    }

    @Test
    fun activeSourcesHaveSingleDefinition() {
        // 唯一真源：三个 active* 属性必须都定义在 MainActivity 里，且都以 inactiveSlots 为准。
        val src = File("src/main/java/com/paneplay/MainActivity.kt").readText()
        listOf("activeSourceIds", "activeIdentities", "activePlayers").forEach { name ->
            assertTrue(
                "唯一真源 $name 必须定义在 MainActivity.kt（禁止别处再造一份活跃路集合）",
                src.hasSnippet("internal val $name"),
            )
        }
        assertTrue(
            "inactiveSlots 必须同时含隐藏、已删除与**撤销窗口内已当帧移出画面的暂存删除**三类槽：" +
                "少了第三类就会出现「播放已停、画面已少一路，却仍算活跃路」的自相矛盾" +
                "（就绪判定等它 READY、播完判定等它 ENDED → 卡死）",
            src.hasSnippet("removedSlots.value + hiddenSlots.value + pendingVideoDeletes"),
        )
        assertTrue(
            "「当帧少一路」必须在**画面路数**与**画面装配**上同时生效：`activeVideoCount` 的 removed 要并入" +
                "pendingVideoDeletes，`videos` 的装配也要排除它——只改一处，路数与画面格子就对不上。" +
                "画面路装配现统一在 VideoDisplayOrder.numberedVisibleSlots 里剔除 pendingDelete。",
            Regex("""removed = removedSlots\.value \+ pendingVideoDeletes""").containsMatchIn(src) &&
                Regex("""pendingDelete = pendingVideoDeletes""").containsMatchIn(src) &&
                Regex("""it !in pendingDelete""").containsMatchIn(
                    File("src/main/java/com/paneplay/session/VideoDisplayOrder.kt").readText(),
                ),
        )
        assertTrue(
            "禁止第二份「再减掉暂存数」的有效路数（如 `activeVideoCount - pendingVideoDeletes.size`）：" +
                "暂存删除已在 activeVideoCount 里减过一次，再减一次就是双减、按钮过早变灰",
            !src.hasSnippet("effectiveActiveVideoCount") && !src.hasSnippet("- pendingVideoDeletes.size"),
        )
    }
}
