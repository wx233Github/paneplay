package com.guanlan.compare.feature.compare

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.down
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.moveBy
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.up
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.unit.dp
import com.guanlan.compare.ui.theme.VideoCompareTheme
import java.util.concurrent.atomic.AtomicReference
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 工具栏音量滑杆**在静音态必须仍可拖动**（真实触摸，走 `WorkspaceToolbar` 的音量弹层）。
 *
 * 为什么需要这个门：滑杆原先是 `enabled = !isMuted`，而 `SlimSlider` 在 `enabled=false` 时
 * 让 `pointerInput` 直接 return（不创建点击分配）——静音后整条滑杆**完全不可交互**，
 * 只能靠点 40dp 的小喇叭解除。静音又会经「长按变速」与「会话存档」被持久化，
 * 于是这条路径会把人锁死在静音里（用户报障「静音条没有点击/滑动了」）。
 *
 * 本门走真实触摸，不是源码扫描：源码里 `enabled = !isMuted` 删掉后若有人换个写法重新禁用
 * （比如在 `onValueChange` 里 return），测试照样会红。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class MutedVolumeSliderE2ETest {
    @get:Rule
    val composeRule = createComposeRule()

    /** 静音态下拖动滑杆：必须既改音量、又解除静音。 */
    private fun renderAndDragMuted(
        volumeChanges: MutableList<Long>,
        muteChanges: MutableList<Boolean>,
    ) {
        composeRule.setContent {
            VideoCompareTheme {
                Box(Modifier.width(390.dp).fillMaxSize()) {
                    WorkspaceToolbar(
                        vertical = false,
                        displayMode = ComparisonDisplayMode.SPLIT,
                        onDisplayModeChange = {},
                        anySourcePlaying = false,
                        allEnded = false,
                        toolbarConfig = ToolbarConfig.DEFAULT,
                        onPlayPause = {},
                        allSourcesAsync = false,
                        onScopeChange = {},
                        onSyncRestore = {},
                        audioVolumePercent = 60,
                        onAudioVolumeChange = { volumeChanges += it },
                        isMuted = true,
                        onMuteChange = { muteChanges += it },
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
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("音量").performClick()
        composeRule.waitForIdle()
        // 只拖滑杆本身。原先这里拖的是「静音」文案节点，永远不收手势——
        // 那是装置错（SlimSlider 当时零语义），不是产品缺陷，别把它当门红。
        // 必须正好一条：多于一条说明选器没选中本滑杆（会拖到别的控件上而静默误绿）。
        val slider = SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo)
        val count = composeRule.onAllNodes(slider).fetchSemanticsNodes().size
        assert(count == 1) { "音量弹层里应恰好一条滑杆，实际 $count" }
        val bar = composeRule.onAllNodes(slider)[0]
        bar.performTouchInput {
            down(Offset(width * 0.2f, height * 0.5f))
            moveBy(Offset(width * 0.5f, 0f))
            moveBy(Offset(width * 0.1f, 0f))
            up()
        }
        composeRule.waitForIdle()
    }

    @Test
    fun mutedSliderStillAcceptsDrag() {
        val volumes = mutableListOf<Long>()
        val mutes = mutableListOf<Boolean>()
        renderAndDragMuted(volumes, mutes)
        assertTrue(
            "静音态下拖动音量滑杆必须触发 onAudioVolumeChange，实际 volumes=$volumes",
            volumes.isNotEmpty(),
        )
    }

    @Test
    fun draggingWhileMutedUnmutes() {
        val volumes = mutableListOf<Long>()
        val mutes = mutableListOf<Boolean>()
        renderAndDragMuted(volumes, mutes)
        assertTrue(
            "静音态下拖动滑杆必须解除静音（否则用户被锁死在不可交互的弹层里），实际 mutes=$mutes",
            mutes.contains(false),
        )
    }
}
