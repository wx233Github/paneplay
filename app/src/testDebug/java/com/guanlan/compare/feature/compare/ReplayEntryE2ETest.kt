package com.guanlan.compare.feature.compare

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import com.guanlan.compare.playback.GestureSettings
import com.guanlan.compare.playback.SourceRole
import com.guanlan.compare.ui.theme.VideoCompareTheme
import java.lang.reflect.Proxy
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
 * 判据：中央键的 contentDescription 恒为「播放/暂停」（图标三态：Replay/Pause/PlayArrow），
 * 故用**它是否存在于语义树**作为「控制层有没有露出来」的读数。
 *
 * 对照组分三档，缺一不可：
 *  · 已播完 + 自动重播关 → 必须存在（需求正题）；
 *  · 未播完            → 必须不存在（否则控制层永远关不掉、压住画面）；
 *  · 已播完 + 自动重播开 → 必须不存在（用户拍板：循环中不显示重播钮）。
 *
 * ⚠ **本门的已知缺口**：它直接喂 `isEnded` lambda，**绕过了 `PlaybackCoordinator` 的谓词**，
 * 所以真机上「`playWhenReady` 在播完后仍为 true → `anySourcePlaying` 恒 true → 工具栏不切重播、
 * 首点被判成暂停」这个 bug 本门发现不了。那条路径由
 * `PlaybackCoordinatorTest.endedSourceIsNotPlayingEvenThoughPlayWhenReadyStaysTrue` 守
 * （直接测谓词，不经 UI）。两门合起来才是完整覆盖，🚫 不要以为本门绿了就没事。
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
                        controls = PerVideoControls(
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

    /** 中央键恒为这一条 description（图标随状态变，描述不变，见 VideoPane 中央键）。 */
    private fun centerKeyCount() =
        composeRule.onAllNodesWithContentDescription("播放/暂停").fetchSemanticsNodes().size

    @Test
    fun endedSourceShowsReplayEntryWithoutAnyUserTap() {
        render(isEnded = true, autoReplay = false)
        val count = centerKeyCount()
        composeRule.onAllNodesWithContentDescription("播放/暂停").assertCountEquals(1)
        check(count == 1) { "播完必须露出控制层（含中央重播键），实际节点数 $count" }
    }

    @Test
    fun playingSourceKeepsControlsHiddenUntilUserTaps() {
        // 对照组（区分「装置坏了」与「分支坏了」）：未播完时必须保持原自动隐藏行为
        render(isEnded = false, autoReplay = false)
        composeRule.onAllNodesWithContentDescription("播放/暂停").assertCountEquals(0)
    }

    @Test
    fun autoReplaySuppressesReplayEntryWhileLooping() {
        render(isEnded = true, autoReplay = true)
        composeRule.onAllNodesWithContentDescription("播放/暂停").assertCountEquals(0)
    }
}
