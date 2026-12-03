package com.paneplay.session

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ComparisonSessionCodecTest {
    /**
     * 历史上出现过的**每一种存档宽度**都必须还能读出来。
     *
     * 这些宽度不是编的：`git log --follow ComparisonSessionCodec.kt` 逐版本取
     * `require(parts.size in a..b)` 的上界与 `offset + k` 的最大下标得出（2026-08-04 起 16 次变化）。
     * 格式一直是**追加式**（新槽加在末尾、中间不插），所以「把当前写入的内容截到 N 格」
     * 就是那一版真实写下的字节。
     *
     * 为什么要这条：`decode` 一旦因为某个宽度抛异常，`ComparisonSessionStore.loadAll` 会
     * 静默丢弃整条会话——用户看到的是「项目库里的会话无故消失」，而日志里什么都没有
     * （备份方案：失败已改成写 `session:decode-fail`）。
     */
    @Test
    fun everyHistoricalArchiveWidthStillDecodes() {
        val session = ComparisonSession(
            videoUris = listOf("content://a", "content://b", "content://c"),
            referenceSource = "video-1",
            audioSource = "all",
            offsetsMs = listOf(0L, 120L, -40L),
            stepMs = 250L,
            audioVolumePercent = 65L,
            markers = listOf(ObservationMarker(positionMs = 900L, label = "起", note = "看这里")),
            sourceRoles = listOf("REF", "CMP", "CMP"),
        )
        val full = positionalFrom(ComparisonSessionCodec.encode(session)).split("|")
        // 16 次宽度变化：19/21/22/23/24/25/27/29/30/31/34/36/37/39/40/41
        val historicalWidths = listOf(19, 21, 22, 23, 24, 25, 27, 29, 30, 31, 34, 36, 37, 39, 40, 41)
        historicalWidths.forEach { width ->
            val legacy = full.take(width).joinToString("|")
            val decoded = runCatching { ComparisonSessionCodec.decode(legacy) }
                .getOrElse { error("宽度 $width 的存档解码失败：$it") }
            assertEquals("宽度 $width：路数不能丢", session.videoUris, decoded.videoUris)
            assertEquals("宽度 $width：偏移不能丢", session.offsetsMs, decoded.offsetsMs)
            assertEquals("宽度 $width：步长不能丢", session.stepMs, decoded.stepMs)
            assertEquals("宽度 $width：音量不能丢", session.audioVolumePercent, decoded.audioVolumePercent)
        }
    }

    /**
     * 新格式必须自带版本前缀与字段名，且旧格式仍原样可读。
     *
     * 这两条一起构成「追加式演进」的可验证前提：有前缀才敢在读取侧分叉，
     * 有字段名才能在不移动位置的前提下加新槽。
     */
    @Test
    fun newFormatCarriesVersionAndNamesWhileLegacyStillDecodes() {
        val session = ComparisonSession(
            videoUris = listOf("content://a", "content://b"),
            referenceSource = "video-0",
            audioSource = "all",
            offsetsMs = listOf(0L, 250L),
            stepMs = 100L,
            audioVolumePercent = 70L,
            pairOrientation = "STACKED",
        )
        val payload = ComparisonSessionCodec.encode(session)
        assertTrue("新格式必须带版本前缀", payload.startsWith("v2|"))
        assertTrue("每个槽位必须带字段名", payload.removePrefix("v2|").split("|").all { it.contains(':') })

        // 旧格式（同一份内容的定位槽串）读回来的每个字段必须与新格式一致
        val viaNew = ComparisonSessionCodec.decode(payload)
        val viaLegacy = ComparisonSessionCodec.decode(positionalFrom(payload))
        assertEquals(viaNew.videoUris, viaLegacy.videoUris)
        assertEquals(viaNew.offsetsMs, viaLegacy.offsetsMs)
        assertEquals(viaNew.pairOrientation, viaLegacy.pairOrientation)
        assertEquals(viaNew.updatedAtMs, viaLegacy.updatedAtMs)
        assertEquals(viaNew.id, viaLegacy.id)
    }

    /** 解码失败必须留日志，不能静默丢会话。 */
    @Test
    fun decodeFailureIsLoggedByTheStore() {
        val src = File("src/main/java/com/paneplay/session/ComparisonSessionStore.kt").readText()
        assertTrue(
            "loadAll 的解码失败路径必须写运行日志（静默 getOrNull 会让「会话消失」无从排查）",
            src.contains("onFailure") && src.contains("session:decode-fail"),
        )
    }

    /**
     * 把新格式（`v2|name:base64`）还原成**旧的位置槽**串。
     *
     * 老存档兼容必须用真实的旧格式验，而不是自己拼几个数字：这里把编码器输出的命名槽
     * 去掉名字、解回原值，得到的就是旧版本写下的那一串（再按需截断模拟「更早的版本」）。
     */
    private fun positionalFrom(payload: String): String =
        payload.removePrefix("v2|")
            .split("|")
            .joinToString("|") { entry ->
                String(java.util.Base64.getUrlDecoder().decode(entry.substringAfter(':')))
            }

    @Test
    fun encodeThenDecodeKeepsAllComparisonSettings() {
        val session = ComparisonSession(
            videoUris = listOf("content://video/1", "content://video/2"),
            referenceSource = "video-1",
            audioSource = "video-0",
            offsetsMs = listOf(0L, 320L),
            stepMs = 100L,
            audioVolumePercent = 35L,
            frameStepMode = true,
            performanceOverlayEnabled = true,
            roi = listOf(0.1f, 0.2f, 0.8f, 0.9f),
            inspectionMode = "HEATMAP",
            alignmentMode = "AUTOMATIC",
            advancedMetricsExpanded = true,
            blinkIntervalMs = 800L,
            loopStartMs = 5_000L,
            loopEndMs = 12_000L,
            muted = true,
            displayMode = "SAME_CANVAS",
            // 实时闪烁已删除（2026-09-11），字段仅为 codec 位置索引用；这里模拟旧存档
            liveComparisonMode = "BLINK",
            sourceVolumes = listOf(100, 80),
            perSourceMuted = listOf(false, true),
            sourceSpeeds = listOf(1.0f, 1.25f),
            videoOverlayEnabled = false,
            loops = listOf(LoopRange(5_000L, 12_000L), LoopRange(30_000L, 45_000L)),
            lastPositions = listOf(1_000L, 2_000L),
            detachedSources = listOf("video-1"),
            lastPlaying = true,
            autoReplay = true,
            asyncMode = true,
        )

        assertEquals(session, ComparisonSessionCodec.decode(ComparisonSessionCodec.encode(session)))
    }

    /**
     * 工具栏布局（用户在「编辑工具栏」里排的显示与顺序）必须随会话存下来。
     *
     * 两态都要锁：有槽位时原样往返；**旧存档没有这个槽位时回落空串**
     * （MainActivity 侧 `ToolbarConfig.parse("")` 再回落 DEFAULT，不能让老会话解不开）。
     */
    @Test
    fun toolbarLayoutSurvivesRoundTripAndAbsentFieldFallsBackEmpty() {
        val layout = "play_all=L,layout=R,scope=S,volume=S,inspect=H"
        val session = ComparisonSession(
            videoUris = listOf("content://video/0"),
            referenceSource = "video-0",
            audioSource = "video-0",
            offsetsMs = listOf(0L),
            stepMs = 100L,
            audioVolumePercent = 100L,
            toolbarConfig = layout,
        )
        assertEquals(
            layout,
            ComparisonSessionCodec.decode(ComparisonSessionCodec.encode(session)).toolbarConfig,
        )

        // 模拟旧存档：按**字段**截到 toolbarConfig 之前（offset+33 = 该槽本身）。
        // 不能再用 dropLast(1) 按字符截——末位字段是 Base64，从中间截断会得到非法 Base64
        // （抛 IllegalArgumentException），而不是本条要测的「字段缺失 → 回落空串」。
        val legacy = ComparisonSessionCodec.encode(
            ComparisonSession(
                videoUris = listOf("content://video/0"),
                referenceSource = "video-0",
                audioSource = "video-0",
                offsetsMs = listOf(0L),
                stepMs = 100L,
                audioVolumePercent = 100L,
            ),
        ).let(::positionalFrom).split("|").take(3 + 33).joinToString("|")
        assertEquals("", ComparisonSessionCodec.decode(legacy).toolbarConfig)
    }

    @Test
    fun decodeSurvivesFieldsAppendedByANewerBuild() { // 会话是追加式演进：新版本加的字段在旧版本里必须被**忽略**而不是让整条会话解码失败。
        // 这个门防的是一条静默数据丢失路径 —— ComparisonSessionStore.loadAll 用
        // runCatching{}.getOrNull() 吞掉解码异常，所以「解码失败」在用户眼里就是
        // 「项目库里的会话无故消失」。原实现硬编码 require(parts.size in 6..36)，
        // 上界与 encode 的字段数**正好相等**，加第 37 个字段就会踩中。
        val session = ComparisonSession(
            videoUris = listOf("content://video/1", "content://video/2"),
            referenceSource = "video-0",
            audioSource = "all",
            offsetsMs = listOf(0L, 0L),
            stepMs = 5_000L,
            audioVolumePercent = 100L,
        )

        val decoded = ComparisonSessionCodec.decode(ComparisonSessionCodec.encode(session))
        assertEquals("现有字段必须能往返", session.videoUris, decoded.videoUris)
        assertEquals(session.referenceSource, decoded.referenceSource)

        // 模拟「被新版本写入的会话」：末尾多两个未知字段
        val fromNewerBuild = ComparisonSessionCodec.encode(session) + "|futureFlag=true|futureNumber=7"
        val decodedFromNewer = ComparisonSessionCodec.decode(fromNewerBuild)
        assertEquals("新版本追加的字段不得使旧版本丢弃整条会话", session.videoUris, decodedFromNewer.videoUris)
        assertEquals(session.offsetsMs, decodedFromNewer.offsetsMs)
    }

    @Test
    fun decodeRejectsTruncatedLegacyPayloads() {
        // 下界仍要守：字段太少说明不是本应用写的数据
        val tooShort = listOf("a", "b", "c").joinToString("|")
        val error = runCatching { ComparisonSessionCodec.decode(tooShort) }.exceptionOrNull()
        assertTrue("字段数不足 6 时应拒绝", error is IllegalArgumentException)
    }

    @Test
    fun legacySessionWithoutLoopFlagsDefaultsToOff() {
        // 新字段追加末尾：老会话缺 autoReplay/asyncMode 按默认关读，不误开循环
        val legacy = ComparisonSession(
            videoUris = listOf("content://video/1", "content://video/2"),
            referenceSource = "video-0",
            audioSource = "video-0",
            offsetsMs = listOf(0L, 0L),
            stepMs = 500L,
            audioVolumePercent = 100L,
        )

        val decoded = ComparisonSessionCodec.decode(
            ComparisonSessionCodec.encode(legacy).substringBeforeLast("|")
                .substringBeforeLast("|").substringBeforeLast("|").substringBeforeLast("|"),
        )

        assertEquals(false, decoded.autoReplay)
        assertEquals(false, decoded.asyncMode)
    }

    @Test
    fun legacySingleLoopMigratesToFirstLoopRange() {
        // codec ≤29 的单组区间在解码侧迁移为 loops 首项，不丢失
        val legacy = ComparisonSession(
            videoUris = listOf("content://video/1", "content://video/2"),
            referenceSource = "video-0",
            audioSource = "video-0",
            offsetsMs = listOf(0L, 0L),
            stepMs = 500L,
            audioVolumePercent = 100L,
            loopStartMs = 5_000L,
            loopEndMs = 12_000L,
        )

        val withoutLoopsField = ComparisonSessionCodec.encode(legacy)
            // codec ≤29 无 loops 字段也无 stepFrames：一次剥离只剩 stepFrames，会留下空 loops 字段抑制迁移，须剥两层
            .substringBeforeLast("|")
            .substringBeforeLast("|")
        val decoded = ComparisonSessionCodec.decode(withoutLoopsField)

        assertEquals(listOf(LoopRange(5_000L, 12_000L)), decoded.loops)
        assertEquals(5_000L, decoded.loopStartMs)
        assertEquals(12_000L, decoded.loopEndMs)
    }

    @Test
    fun legacySessionWithoutFocusedFieldsUsesDefaults() {
        val legacy = ComparisonSession(
            videoUris = listOf("content://video/1", "content://video/2"),
            referenceSource = "video-0",
            audioSource = "video-0",
            offsetsMs = listOf(0L, 0L),
            stepMs = 500L,
            audioVolumePercent = 100L,
        )

        val decoded = ComparisonSessionCodec.decode(
            ComparisonSessionCodec.encode(legacy).substringBeforeLast("|")
                .substringBeforeLast("|"),
        )

        assertEquals(false, decoded.performanceOverlayEnabled)
        assertEquals(null, decoded.roi)
        assertEquals("SPLIT", decoded.inspectionMode)
        assertEquals("STRICT", decoded.alignmentMode)
        assertEquals(false, decoded.advancedMetricsExpanded)
        assertEquals(500L, decoded.blinkIntervalMs)
        assertEquals(-1L, decoded.loopStartMs)
        assertEquals(-1L, decoded.loopEndMs)
        assertEquals(false, decoded.muted)
        assertEquals("SPLIT", decoded.displayMode)
        assertEquals("SYNC", decoded.liveComparisonMode)
    }

    @Test
    fun videoOverlayDefaultsOffWhenFieldAbsentButArchiveValueWins() {
        // 2026-09-19：视频标识与参数默认关。缺字段的旧存档落默认关；
        // 已显式写过 true 的存档必须仍读回 true，不能被新默认值改写成关。
        val base = ComparisonSession(
            videoUris = listOf("content://video/1", "content://video/2"),
            referenceSource = "video-0",
            audioSource = "video-0",
            offsetsMs = listOf(0L, 0L),
            stepMs = 500L,
            audioVolumePercent = 100L,
        )
        // 元数据 3 段 + offset 25 = parts[28] 是 videoOverlay，codec 的 hasMetadata 分支
        // 用的 offset 也是 3。截到 parts[27] 即模拟「旧版本根本没写过该字段」。
        val withoutVideoOverlayField = ComparisonSessionCodec.encode(base)
            .let(::positionalFrom).split("|").take(3 + 25).joinToString("|")

        assertEquals(false, ComparisonSessionCodec.decode(withoutVideoOverlayField).videoOverlayEnabled)

        val overlayOn = base.copy(videoOverlayEnabled = true)
        assertEquals(true, ComparisonSessionCodec.decode(ComparisonSessionCodec.encode(overlayOn)).videoOverlayEnabled)
    }

    /**
     * 自定义名称与显示顺序必须随会话往返。
     *
     * 名称与顺序是**两个独立槽位**（offset+34 / +35）：名称按身份存、顺序是座位表。
     * 只锁其中一个会让另一个的追加位置无人守——顺序槽位若被写到名称前面，
     * 两者会互串（名称位置读到 "2,0,1"）。
     */
    @Test
    fun videoNamesAndDisplayOrderRoundTrip() {
        val session = ComparisonSession(
            videoUris = listOf("content://video/0", "content://video/1", "content://video/2"),
            referenceSource = "video-1",
            audioSource = "all",
            offsetsMs = listOf(0L, 0L, 0L),
            stepMs = 100L,
            audioVolumePercent = 100L,
            videoNames = listOf("低码率版", "参考", "超分 4x"),
            displayOrder = listOf(2, 0, 1),
        )
        val decoded = ComparisonSessionCodec.decode(ComparisonSessionCodec.encode(session))
        assertEquals(listOf("低码率版", "参考", "超分 4x"), decoded.videoNames)
        assertEquals(listOf(2, 0, 1), decoded.displayOrder)
    }

    /** 名称含分隔符/中文/空串时必须靠 encodeField 保住（否则整条会话错位）。 */
    @Test
    fun videoNamesSurviveSeparatorCharacters() {
        val tricky = listOf("a|b", "c,d", "中文名称", "")
        val session = ComparisonSession(
            videoUris = listOf("u0", "u1", "u2", "u3"),
            referenceSource = "video-0",
            audioSource = "all",
            offsetsMs = listOf(0L, 0L, 0L, 0L),
            stepMs = 100L,
            audioVolumePercent = 100L,
            videoNames = tricky,
        )
        assertEquals(tricky, ComparisonSessionCodec.decode(ComparisonSessionCodec.encode(session)).videoNames)
    }

    /**
     * 旧存档（无 videoNames / displayOrder 槽位）必须回落，不能解码失败。
     *
     * 这条守的是静默数据丢失：`ComparisonSessionStore.loadAll` 用
     * `runCatching{}.getOrNull()` 吞异常，解码一失败用户看到的就是「会话无故消失」。
     */
    @Test
    fun legacyArchiveWithoutNameAndOrderSlotsFallsBack() {
        val base = ComparisonSession(
            videoUris = listOf("content://video/0", "content://video/1"),
            referenceSource = "video-0",
            audioSource = "all",
            offsetsMs = listOf(0L, 0L),
            stepMs = 100L,
            audioVolumePercent = 100L,
        )
        // 截到 toolbarConfig（offset+33）：模拟新版本之前写下的会话
        val legacy = positionalFrom(ComparisonSessionCodec.encode(base)).split("|").take(3 + 34).joinToString("|")
        val decoded = ComparisonSessionCodec.decode(legacy)
        assertEquals("缺槽位时名称应为空表", emptyList<String>(), decoded.videoNames)
        assertEquals("缺槽位时顺序应为空表（=自然顺序）", emptyList<Int>(), decoded.displayOrder)
        assertEquals(listOf("content://video/0", "content://video/1"), decoded.videoUris)
    }

    /** 坏 displayOrder（重复/越界/个数不符/非数字）必须回落空表，绝不能被当成合法顺序用。 */
    @Test
    fun corruptDisplayOrderFallsBackToEmpty() {
        val base = ComparisonSessionCodec.encode(
            ComparisonSession(
                videoUris = listOf("u0", "u1", "u2"),
                referenceSource = "video-0",
                audioSource = "all",
                offsetsMs = listOf(0L, 0L, 0L),
                stepMs = 100L,
                audioVolumePercent = 100L,
            ),
        )

        // base 末尾四个槽依次是「videoNames 空 | displayOrder 空 | removedSlots 空 | pairOrientation」，
        // 故要替换**倒数第三个**槽（displayOrder）。codec 追加新字段时必须同步这个偏移。
        fun withOrder(order: String): String {
            val parts = positionalFrom(base).split("|").toMutableList()
            parts[parts.size - 3] = order
            return parts.joinToString("|")
        }

        // 合法：原样保留（不能被「归一化」清掉，那会让排序功能失效）
        assertEquals(listOf(2, 0, 1), ComparisonSessionCodec.decode(withOrder("2,0,1")).displayOrder)
        // 重复 → 非法
        assertEquals(emptyList<Int>(), ComparisonSessionCodec.decode(withOrder("2,0,0")).displayOrder)
        // 越界 → 非法
        assertEquals(emptyList<Int>(), ComparisonSessionCodec.decode(withOrder("0,1,5")).displayOrder)
        // 个数不符 → 非法
        assertEquals(emptyList<Int>(), ComparisonSessionCodec.decode(withOrder("1,0")).displayOrder)
        // 非数字 → 非法
        assertEquals(emptyList<Int>(), ComparisonSessionCodec.decode(withOrder("1,x,0")).displayOrder)
    }

    /**
     * 检查页排列方向（offset+37）：有值必须原样往返；旧存档**没有这个槽位**时必须回落 AUTO，
     * 而不是让整条会话解码失败（decode 走 `getOrNull`，缺槽位天然安全，本门把这条锁住）。
     */
    @Test
    fun pairOrientationSurvivesRoundTripAndAbsentSlotFallsBackToAuto() {
        val session = ComparisonSession(
            videoUris = listOf("content://video/0"),
            referenceSource = "video-0",
            audioSource = "all",
            offsetsMs = listOf(0L),
            stepMs = 100L,
            audioVolumePercent = 100L,
            pairOrientation = "STACKED",
        )
        assertEquals(
            "STACKED",
            ComparisonSessionCodec.decode(ComparisonSessionCodec.encode(session)).pairOrientation,
        )
        // 旧存档 = 末尾少一个槽位（本槽是最后一槽，按字段切）
        val legacy = positionalFrom(ComparisonSessionCodec.encode(session)).split("|").dropLast(1).joinToString("|")
        assertEquals("AUTO", ComparisonSessionCodec.decode(legacy).pairOrientation)
    }
}
