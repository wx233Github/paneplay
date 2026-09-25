package com.guanlan.compare.feature.compare

import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import com.guanlan.compare.playback.GestureSettings
import com.guanlan.compare.playback.SourceRole
import com.guanlan.compare.ui.theme.VideoCompareTheme
import java.lang.reflect.Proxy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 门：**调整视频排序不得让视频表面被销毁或重绑**。
 *
 * 为什么必须守：真机结论（`docs/rules-playback.md`）——player 的 video surface 在两个
 * View 之间搬动 = 解码器 flush + 从关键帧重解 = **纯黑 80~150ms**（暂停态同样）。
 * 排序是本功能的主行为，若实现让 pane 换父容器（原嵌套 `Column>Row` 就是）或让格位
 * 换绑 player，每次拖动都会黑一下。
 *
 * 三类判据（缺一不可——实例同一性单独跑时曾**漏掉真实缺陷**而假绿）：
 *  ① **实例同一性**：`video-N` 对应的 PlayerView 必须还是同一个实例；
 *  ② **绑定同一性**：该 PlayerView 的 `player` 必须仍是**它自己那一路**的 player 实例
 *     —— 只查①会被「View 被复用、但 `AndroidView.update` 里换上了别的 player」蒙混过关，
 *     而换 player 正是表面重绑（本项目已有真机事故）；
 *  ③ **排布跟随**：换序后各路在屏幕上的纵向位置必须随之改变（证明排序真的作用到画面，
 *     而不是只在数据层改了顺序、画面没动）。
 *
 * 走真实 [SharedComparisonSurface]，保证门测的就是线上那条渲染路径。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
@UnstableApi
class VideoReorderSurfaceStabilityTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun fakePlayer(): Player = Proxy.newProxyInstance(
        Player::class.java.classLoader,
        arrayOf(Player::class.java),
    ) { proxy, method, args ->
        // ⚠ 装置坑：代理会拦下 Object 三方法。漏掉 equals/hashCode 会让每个假 player
        // 与任何对象都不相等（equals 落到 `returnType == Boolean -> false`），
        // 于是「表面绑着正确的 player」这条判据在**初始态**就报错，看起来像实现坏了。
        when (method.name) {
            "equals" -> proxy === args?.getOrNull(0)
            "hashCode" -> System.identityHashCode(proxy)
            "toString" -> "FakePlayer@${Integer.toHexString(System.identityHashCode(proxy))}"
        }
        // PlayerView.setPlayer 会 checkArgument(player.getApplicationLooper() == Looper.myLooper())
        if (method.name == "getApplicationLooper") return@newProxyInstance android.os.Looper.getMainLooper()
        if (method.name == "getCurrentPosition" || method.name == "getDuration") return@newProxyInstance 0L
        if (method.name == "isPlaying" || method.name == "isLoading") return@newProxyInstance false
        when (method.returnType) {
            Boolean::class.javaPrimitiveType -> false
            Int::class.javaPrimitiveType -> 0
            Long::class.javaPrimitiveType -> 0L
            Float::class.javaPrimitiveType -> 0f
            else -> null
        }
    } as Player

    /** 身份 → player 实例。**固定在测试里**，用于断言「谁的表面对着自己那个 player」。 */
    private val playerByIdentity: Map<Int, Player> = (0..3).associateWith { fakePlayer() }

    private fun videos(order: List<Int>): List<CompareVideo> = order.map { identity ->
        CompareVideo(
            id = "video-$identity",
            uri = Uri.parse("content://fake/v$identity.mp4"),
            player = playerByIdentity.getValue(identity),
            isReference = identity == 0,
            metadata = null,
            role = if (identity == 0) SourceRole.REF else SourceRole.UNASSIGNED,
        )
    }

    @Composable
    private fun Surface(order: List<Int>) {
        VideoCompareTheme {
            Box(Modifier.fillMaxSize()) {
                SharedComparisonSurface(
                    videos = videos(order),
                    isSeeking = false,
                    displayMode = ComparisonDisplayMode.SPLIT,
                    inspectionMode = null,
                    overlayOpacity = 50L,
                    blinkIntervalMs = 500L,
                    isVideoOverlayEnabled = false,
                    performanceOverlayEnabled = false,
                    performanceStates = emptyMap(),
                    readyStates = emptyMap(),
                    playbackTelemetry = emptyMap(),
                    syncTelemetry = emptyMap(),
                    blockedStates = emptyMap(),
                    offsetsMs = emptyMap(),
                    onReferenceSourceChange = {},
                    onRoleChange = { _, _ -> },
                    onOffsetChange = { _, _ -> },
                    roiRect = null,
                    analysisTargetSource = null,
                    isRoiMode = false,
                    onRoiChange = {},
                    controls = testControls(),
                    gestures = GestureSettings(),
                    resizeMode = androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT,
                )
            }
        }
    }

    /** 判据①②：实例与绑定都不得变化。 */
    private fun assertSurfacesIntact(
        before: Map<String, androidx.media3.ui.PlayerView>,
        stage: String,
    ) {
        val after = WorkspaceSurfaceRegistry.views.toMap()
        assertEquals("$stage：表面路数不应变化", before.size, after.size)
        before.forEach { (id, view) ->
            assertSame("$stage：$id 的 PlayerView 实例被重建了（表面会黑）", view, after[id])
            val identity = id.substringAfterLast('-').toIntOrNull()
            assertSame(
                "$stage：$id 的表面被绑到了别的路的 player 上（= 表面重绑，会黑）",
                playerByIdentity[identity],
                after[id]?.player,
            )
        }
    }

    private fun paneTops(): List<Int> = (0..3).map { identity ->
        val loc = IntArray(2)
        WorkspaceSurfaceRegistry.views.getValue("video-$identity").getLocationInWindow(loc)
        loc[1]
    }

    @Test
    fun reorderKeepsEverySurfaceAndItsOwnPlayer() {
        var order by mutableStateOf(listOf(0, 1, 2, 3))
        composeRule.setContent { Surface(order) }
        composeRule.waitForIdle()

        val before = WorkspaceSurfaceRegistry.views.toMap()
        assertEquals("装置前提：4 路都应登记了表面", 4, before.size)
        before.forEach { (id, view) -> assertNotNull("$id 的表面应已创建", view) }
        assertSurfacesIntact(before, "初始")

        // 全量反转：相邻位移与跨格位移都覆盖到（竖屏 SPLIT 是单列逐路一行）
        order = listOf(3, 2, 1, 0)
        composeRule.waitForIdle()

        assertSurfacesIntact(before, "全量反转后")
    }

    @Test
    fun reorderToAdjacentAlsoKeepsSurfacesAndBindings() {
        var order by mutableStateOf(listOf(0, 1, 2, 3))
        composeRule.setContent { Surface(order) }
        composeRule.waitForIdle()
        val before = WorkspaceSurfaceRegistry.views.toMap()

        // 相邻互换（把第 0 位与第 1 位对调）
        order = listOf(1, 0, 2, 3)
        composeRule.waitForIdle()

        assertSurfacesIntact(before, "相邻互换后")
    }

    @Test
    fun reorderActuallyMovesPanesOnScreen() {
        var order by mutableStateOf(listOf(0, 1, 2, 3))
        composeRule.setContent { Surface(order) }
        composeRule.waitForIdle()

        val yInitial = paneTops()
        // 初始自然顺序：竖屏单列应自上而下，y 单调递增
        assertEquals("装置前提：竖屏单列应为自上而下的自然顺序", yInitial.sorted(), yInitial)

        // 反转显示序后：video-0 应落到最下方
        order = listOf(3, 2, 1, 0)
        composeRule.waitForIdle()

        val yAfter = paneTops()
        assertTrue(
            "排序必须真的改变画面位置：反转后 video-0 的 y(${yAfter[0]}) 应大于 video-3 的 y(${yAfter[3]})",
            yAfter[0] > yAfter[3],
        )
        assertTrue(
            "反转后 video-0 应落到最下方（y 为四路中最大），实际各 y=$yAfter",
            yAfter[0] == yAfter.max(),
        )
    }

    @Test
    fun surfaceRegistryIsKeyedByIdentityNotSlot() {
        // 身份键不许随顺序变化：registry 的 key 必须是 video-N（身份），
        // 若实现改成按下标登记，换序后 key 会指向另一路 → 表面归属错乱
        var order by mutableStateOf(listOf(0, 1, 2, 3))
        composeRule.setContent { Surface(order) }
        composeRule.waitForIdle()
        order = listOf(2, 0, 3, 1)
        composeRule.waitForIdle()

        assertEquals(
            "登记键必须是身份 video-N 的集合",
            setOf("video-0", "video-1", "video-2", "video-3"),
            WorkspaceSurfaceRegistry.views.keys.toSet(),
        )
        val boundPlayers = WorkspaceSurfaceRegistry.views.mapValues { (_, v) -> v.player }
        (0..3).forEach { identity ->
            assertSame(
                "video-$identity 的表面应绑着自己的 player",
                playerByIdentity[identity],
                boundPlayers["video-$identity"],
            )
        }
    }
}
