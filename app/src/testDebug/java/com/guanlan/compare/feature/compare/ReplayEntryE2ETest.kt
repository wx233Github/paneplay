package com.guanlan.compare.feature.compare

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import com.guanlan.compare.playback.GestureSettings
import com.guanlan.compare.playback.PlaybackCoordinator
import com.guanlan.compare.playback.PlayerController
import com.guanlan.compare.playback.SourceRole
import com.guanlan.compare.ui.theme.VideoCompareTheme
import java.lang.reflect.Proxy
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 「视频播放结束后显示重播按钮」的**端到端行为门**。
 *
 * 为什么必须有它：源码字符串扫描只能证明「判据被引用了」，证不了「播完那一刻控制层真的出现」——
 * 本项目 `GestureBrightnessE2ETest` 就是为这一课建立的（参数传了但手势不生效）。
 * 本门走**真实 `VideoPane`**，只喂参数、不复制生产布局。
 *
 * 判据：中央键的 contentDescription **随状态变**（读屏要说清动作，原先恒为「播放/暂停」，
 * 播完那一刻读屏说的动作与实际相反）：播完 =「重播」/ 在播 =「暂停」/ 否则 =「播放」。
 * 故用**它是否存在于语义树**作为「控制层有没有露出来」的读数。
 *
 * 对照组分三档，缺一不可：
 *  · 已播完 + 自动重播关 → 必须存在（需求正题）；
 *  · 未播完            → 必须不存在（否则控制层永远关不掉、压住画面）；
 *  · 已播完 + 自动重播开 → 必须不存在（用户拍板：循环中不显示重播钮）。
 *
 * ⚠ **前三条的已知缺口**：它们直接喂 `isEnded` lambda，**绕过了 `PlaybackCoordinator` 的谓词**，
 * 所以真机上「`playWhenReady` 在播完后仍为 true → `anySourcePlaying` 恒 true → 工具栏不切重播、
 * 首点被判成暂停」这个 bug 它们发现不了（实测：谓词退回缺陷版，这三条依旧全绿）。
 * **该缺口已由下面三条 `toolbar…` 补齐**（真 `PlaybackCoordinator` + 真 `WorkspaceToolbar`，
 * 把谓词纳入同一条链）：同一缺陷版下 `toolbarBecomesReplayAfterAllSourcesEnded` 与
 * `toolbarKeepsPauseDuringReplaySeekResume` 立刻红。
 * 🚫 不要因为「这三条绿了」就以为工具栏那条链已被覆盖。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
@UnstableApi
class ReplayEntryE2ETest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun fakePlayer(): Player = Proxy.newProxyInstance(
        Player::class.java.classLoader,
        arrayOf(Player::class.java),
    ) { _, method, _ ->
        if (method.name == "getApplicationLooper") return@newProxyInstance android.os.Looper.getMainLooper()
        if (method.name == "getVideoSize") return@newProxyInstance androidx.media3.common.VideoSize.UNKNOWN
        when (method.returnType) {
            Boolean::class.javaPrimitiveType -> false
            Int::class.javaPrimitiveType -> 0
            Long::class.javaPrimitiveType -> 0L
            Float::class.javaPrimitiveType -> 0f
            else -> null
        }
    } as Player

    /**
     * 渲染真实 VideoPane。`controlsVisible` 不传 = 初值 false（用户没点过画面），
     * 这正是真机上「播完什么都不显示」的场景——若判据失效，本门必然读数为 0。
     */
    private fun render(isEnded: Boolean, autoReplay: Boolean) {
        val video = CompareVideo(
            id = "video-0",
            uri = Uri.parse("content://fake/v.mp4"),
            player = fakePlayer(),
            isReference = true,
            metadata = null,
            role = SourceRole.REF,
        )
        composeRule.setContent {
            VideoCompareTheme {
                Box(Modifier.width(390.dp).height(400.dp).background(Color(0xFF202020))) {
                    VideoPane(
                        video = video,
                        modifier = Modifier.fillMaxSize(),
                        onReferenceSourceChange = {},
                        onRoleChange = { _, _ -> },
                        offsetMs = 0L,
                        onOffsetChange = { _, _ -> },
                        isSeeking = false,
                        isGrid = false,
                        onReplaceSource = {},
                        controls = testControls(
                            isEnded = { isEnded },
                            autoReplay = autoReplay,
                        ),
                        gestures = GestureSettings(),
                        isVideoOverlayEnabled = false,
                        roiRect = null,
                        onRoiChange = {},
                        isRoiMode = false,
                        isReady = true,
                        inspectionOverlayOpacity = 50L,
                        inspectionBlinkIntervalMs = 500L,
                        resizeMode = androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT,
                    )
                }
            }
        }
        composeRule.waitForIdle()
    }

    /**
     * 「控制层露出来了吗」的读数：中央键的三态描述任一命中即算露出来了。
     * 用三态合集而不是单串，是为了让读数只反映**可见性**（本门要测的东西），
     * 不随读屏文案的措辞变化而失效。
     */
    private fun centerKeyCount() = listOf("重播", "暂停", "播放").sumOf {
        composeRule.onAllNodesWithContentDescription(it).fetchSemanticsNodes().size
    }

    /** 播完态的中央键必须读「重播」——这就是本功能的名字。 */
    private fun replayEntryCount() =
        composeRule.onAllNodesWithContentDescription("重播").fetchSemanticsNodes().size

    @Test
    fun endedSourceShowsReplayEntryWithoutAnyUserTap() {
        render(isEnded = true, autoReplay = false)
        check(centerKeyCount() == 1) {
            "播完必须露出控制层（含中央重播键），实际中央键节点数 ${centerKeyCount()}"
        }
        check(replayEntryCount() == 1) { "播完态的中央键必须读「重播」，实际 ${replayEntryCount()}" }
    }

    @Test
    fun playingSourceKeepsControlsHiddenUntilUserTaps() {
        // 对照组（区分「装置坏了」与「分支坏了」）：未播完时必须保持原自动隐藏行为
        render(isEnded = false, autoReplay = false)
        check(centerKeyCount() == 0) { "未播完不得强制露出控制层，实际 ${centerKeyCount()}" }
    }

    @Test
    fun autoReplaySuppressesReplayEntryWhileLooping() {
        render(isEnded = true, autoReplay = true)
        check(replayEntryCount() == 0) { "自动重播开启时不得显示重播钮，实际 ${replayEntryCount()}" }
    }

    // ---------------------------------------------------------------------------------------
    // 跨层门：真 PlaybackCoordinator → 真 WorkspaceToolbar
    //
    // 为什么必须补这一层：上面三条只喂 `isEnded` lambda，**绕过了在播谓词**，所以第一版上线后
    // 真机报障（工具栏不自动变重播、点一下才变）它们全绿却毫无察觉。本层把
    // `PlaybackCoordinator.isActivelyPlaying()` → `anySourcePlaying` → 工具栏图标 串成一条链，
    // 谓词一旦退回「只读 playWhenReady」（或漏掉 !isEnded / seekResumePending）这里立刻红。
    //
    // 关键装置：`FakeController.isPlayRequested` 与 `isPlaying` **解耦**且播完时保持 true
    // ——这正是真实 ExoPlayer 在 STATE_ENDED 的行为，也是当初 bug 的土壤。
    // ---------------------------------------------------------------------------------------

    /** 真 ExoPlayer 播完的现场：`playWhenReady` 仍为 true，只有 `playbackState` 变成 ENDED。 */
    private class FakeController(
        override val sourceId: String,
        override val durationMs: Long,
        override var isPlaying: Boolean = false,
        override var isEnded: Boolean = false,
        override var isReady: Boolean = true,
    ) : PlayerController {
        override var isPlayRequested: Boolean = false
        override var positionMs: Long = 0L
        override var volume: Float = 1f
        override var playbackSpeed: Float = 1f
        override fun setAudioRenderingEnabled(enabled: Boolean) = Unit
        override fun seekTo(positionMs: Long) {
            this.positionMs = positionMs
            isEnded = false
        }
        override fun play() { isPlaying = true; isPlayRequested = true }
        override fun pause() { isPlaying = false; isPlayRequested = false }
    }

    /** 渲染真工具栏，`anySourcePlaying`/`allEnded` 由**真 coordinator** 推导（不手工喂）。 */
    private fun renderToolbarFromCoordinator(
        coordinator: PlaybackCoordinator,
        sourceIds: List<String>,
        autoReplay: Boolean = false,
    ) {
        val anySourcePlaying = coordinator.anySourcePlaying()
        // 与 MainActivity 位置循环同判据：全部活动路都已 ENDED
        val allEnded = sourceIds.isNotEmpty() && sourceIds.all { coordinator.isSourceEnded(it) }
        composeRule.setContent {
            VideoCompareTheme {
                WorkspaceToolbar(
                    vertical = false,
                    displayMode = ComparisonDisplayMode.SPLIT,
                    onDisplayModeChange = {},
                    anySourcePlaying = anySourcePlaying,
                    allEnded = allEnded,
                    toolbarConfig = ToolbarConfig.DEFAULT,
                    onPlayPause = {},
                    allSourcesAsync = false,
                    onScopeChange = {},
                    onSyncRestore = {},
                    autoReplay = autoReplay,
                    onAutoReplayChange = {},
                    audioVolumePercent = 80L,
                    onAudioVolumeChange = {},
                    isMuted = false,
                    onMuteChange = {},
                    onToggleScreenOrientation = {},
                    controls = testControls(),
                    hScroll = rememberScrollState(),
                    vScroll = rememberScrollState(),
                    onOpenControl = {},
                    onOpenInspect = {},
                    loopRecordPhase = LoopRecordingPhase.IDLE,
                    loopDraftStartMs = -1L,
                    loopDraftEndMs = -1L,
                    onLoopRecordStart = {},
                    onLoopRecordEnd = {},
                    onLoopRecordCommit = {},
                )
            }
        }
        composeRule.waitForIdle()
    }

    /** 播放键的 contentDescription 是 `globalPlayLabel` 的结果，直接按文案找。 */
    private fun assertToolbarPlayKeyLabel(expected: String) {
        composeRule.onNodeWithContentDescription(expected).assertExists(
            "工具栏播放键应显示「$expected」",
        )
    }

    @Test
    fun toolbarBecomesReplayAfterAllSourcesEnded() {
        // 真现场：两路都播完，且 playWhenReady 仍为 true（复刻用户报障的那一刻）
        val a = FakeController("video-0", 10_000L).apply { play(); isEnded = true }
        val b = FakeController("video-1", 10_000L).apply { play(); isEnded = true }
        val coordinator = PlaybackCoordinator(listOf(a, b))
        coordinator.setActiveSources(setOf("video-0", "video-1"))

        assertFalse("前提：播完不得算在播", coordinator.anySourcePlaying())
        renderToolbarFromCoordinator(coordinator, listOf("video-0", "video-1"))
        assertToolbarPlayKeyLabel("重播全部")
    }

    /**
     * 真在播时必须是「暂停全部」（对照）——证明上一条不是「无脑永远显示重播」。
     */
    @Test
    fun toolbarStaysPauseWhileAnySourceActuallyPlaying() {
        val a = FakeController("video-0", 10_000L).apply { play() }
        val b = FakeController("video-1", 10_000L).apply { play() }
        val coordinator = PlaybackCoordinator(listOf(a, b))
        coordinator.setActiveSources(setOf("video-0", "video-1"))

        assertTrue(coordinator.anySourcePlaying())
        renderToolbarFromCoordinator(coordinator, listOf("video-0", "video-1"))
        assertToolbarPlayKeyLabel("暂停全部")
    }

    /**
     * seek 恢复期（播完重播的中间态）必须仍显示「暂停全部」，不得闪回「播放全部」。
     *
     * 这是用户第二例报障（「点重播先显示未播放状态」）在**工具栏**上的对应读数。
     */
    @Test
    fun toolbarKeepsPauseDuringReplaySeekResume() {
        val a = FakeController("video-0", 10_000L).apply { play(); isEnded = true }
        val b = FakeController("video-1", 10_000L).apply { play(); isEnded = true }
        val coordinator = PlaybackCoordinator(listOf(a, b))
        coordinator.setActiveSources(setOf("video-0", "video-1"))

        // 播完重播：resume=true 走 seek 链，dispatchSeek 会 pause() 把意图位擦掉
        coordinator.seekTo(0L, resume = true, nowMs = 100L)

        renderToolbarFromCoordinator(coordinator, listOf("video-0", "video-1"))
        assertToolbarPlayKeyLabel("暂停全部")
    }
}
