package com.guanlan.compare.feature.compare

import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import com.guanlan.compare.playback.GestureSettings
import com.guanlan.compare.playback.SourceRole
import com.guanlan.compare.ui.theme.VideoCompareTheme
import java.lang.reflect.Proxy
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import com.github.takahirom.roborazzi.captureRoboImage

/**
 * 「录制中的 A-B 草稿画在底部进度条上」的**真实像素门**。
 *
 * 为什么必须是像素而不是源码扫描：用户报障（2026-09-27）是
 * 「a-b 的选中的时间没有看到是选中哪哪一段，没有反馈」——那是**画面上什么都没有**。
 * 字符串扫描能证明参数传了，但证不了"屏幕上真的多出一块主色"；本项目已吃过一次
 * 「参数传了但手势不生效」的亏（见 `GestureBrightnessE2ETest` 的由来）。
 *
 * 判据（量真实像素）：同一张卡片、同一时刻，**录制中 + 已打 A** 与 **未录制** 两态相比，
 * 主色像素数必须显著更多；差值由进度条上的草稿高亮贡献。
 *
 * ⚠ 装置纪律四条（本项目在别处逐条踩过）：
 *  1. **一个测试只能调一次 `setContent`** —— 两态之间靠 `mutableStateOf` 驱动，不能重设内容。
 *  2. 取像素走 **`decorView.draw()` 到内存 Bitmap**，不能用 `captureToImage()`
 *     （Robolectric 下在 `waitUntil` 里等窗口绘制会超时）也不能用 `captureRoboImage(path)`
 *     再读文件（常规轮 Recording 关闭时它是空操作，门会拿旧 png 做断言、永远不红）。
 *  3. 控制层必须先露出来：这里靠 `isEnded = true` 触发
 *     `ReplayEntryPolicy.shouldRevealControlsOnEnded`，不依赖 `controlsVisible` 的 2 秒计时
 *     （计时会让读数不稳定）。
 *  4. 两态**只差草稿参数**，其余逐字相同（本文件里由同一个 `render()` 保证）。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
@UnstableApi
class LoopDraftTrackRenderTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun fakePlayer(): Player = Proxy.newProxyInstance(
        Player::class.java.classLoader,
        arrayOf(Player::class.java),
    ) { _, method, _ ->
        if (method.name == "getApplicationLooper") {
            return@newProxyInstance android.os.Looper.getMainLooper()
        }
        if (method.name == "getVideoSize") return@newProxyInstance androidx.media3.common.VideoSize.UNKNOWN
        when (method.returnType) {
            Boolean::class.javaPrimitiveType -> false
            Int::class.javaPrimitiveType -> 0
            Long::class.javaPrimitiveType -> 0L
            Float::class.javaPrimitiveType -> 0f
            else -> null
        }
    } as Player

    /** 供两态共用的可变状态：改变它即可在同一组合内切到另一态。 */
    private var phase by mutableStateOf(LoopRecordingPhase.IDLE)
    private var draftStart by mutableStateOf(-1L)
    private var draftEnd by mutableStateOf(-1L)

    private fun setContentOnce() {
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
                            // 播完 → 强制露出控制层（进度条在控制层里），不依赖 2 秒计时
                            isEnded = { true },
                            autoReplay = false,
                            loopRecordPhase = phase,
                            loopDraftStartMs = draftStart,
                            loopDraftEndMs = draftEnd,
                            sourcePositionMs = { 30_000L },
                            sourceDurationMs = { 60_000L },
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

    /** 进程内取像素（理由见类注释第 2 条）。 */
    private fun snapshot(): Bitmap {
        composeRule.waitForIdle()
        val view = composeRule.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        return bitmap
    }

    /**
     * 读数：全图中**主色**像素数量。
     *
     * 精确匹配主题主色（`primary`）而不是"亮/暗"阈值：主色是固定值，精确匹配不会被
     * 视频底色、徽章等其它颜色误计（本项目曾因"按亮度筛"把无关像素算进来而门假绿）。
     */
    private fun primaryPixels(image: Bitmap, argb: Int): Int {
        var count = 0
        for (y in 0 until image.height) {
            for (x in 0 until image.width) {
                if (image.getPixel(x, y) == argb) count++
            }
        }
        return count
    }

    /** 逐行统计主色像素。 */
    private fun rowProfile(image: Bitmap, argb: Int): IntArray {
        val profile = IntArray(image.height)
        for (y in 0 until image.height) {
            var c = 0
            for (x in 0 until image.width) if (image.getPixel(x, y) == argb) c++
            profile[y] = c
        }
        return profile
    }

    /** 找出两态之间主色像素差值最大的那一行（= 草稿高亮所在行）。 */
    private fun trackedRow(a: Bitmap, b: Bitmap, argb: Int): Int {
        val pa = rowProfile(a, argb)
        val pb = rowProfile(b, argb)
        var bestY = -1
        var bestDiff = 0
        for (y in pa.indices) {
            val diff = kotlin.math.abs(pa[y] - pb[y])
            if (diff > bestDiff) { bestDiff = diff; bestY = y }
        }
        return bestY
    }

    @Test
    fun draftHighlightPaintsExtraPrimaryPixelsOnTheProgressTrack() {
        setContentOnce()
        val primary = Color(0xFF6750A4).toArgb()

        phase = LoopRecordingPhase.IDLE
        draftStart = -1L
        draftEnd = -1L
        val idleShot = snapshot()

        phase = LoopRecordingPhase.RECORDING
        draftStart = 12_000L
        draftEnd = -1L
        val recShot = snapshot()

        val idleRows = rowProfile(idleShot, primary)
        val recRows = rowProfile(recShot, primary)

        // ⚠ 判据必须限定在"录制独有的行"，不能全图统计。
        // 全图会混入中央播放键的主色（它随状态在 Replay/Pause 之间换图标，
        // 像素数差异远大于草稿高亮那条细带）——本门首版实测读数 idle(1244) > recording(708)，
        // 方向都是反的，因为中央键的减少盖过了草稿的增加。
        //
        // 「录制独有的行」= idle 为 0、recording > 0 的行。草稿高亮是这一态下**唯一**
        // 从无到有的主色元素，所以这个集合精确等于它。
        val recOnlyRows = idleRows.indices.filter { y -> idleRows[y] == 0 && recRows[y] > 0 }
        val recOnlyPixels = recOnlyRows.sumOf { recRows[it] }
        assertTrue(
            "录制中必须在进度条区域**从无到有**地多出主色像素（= 草稿高亮）。" +
                "实测录制独有行=$recOnlyRows 像素=$recOnlyPixels。" +
                "若为空集，说明草稿没画进进度条——正是用户报障「看不到选中哪一段」的形态",
            recOnlyPixels > 0,
        )
    }

    @Test
    fun exitingPhaseKeepsDraftPixelsSoTheFadeHasSomethingToFade() {
        setContentOnce()
        val primary = Color(0xFF6750A4).toArgb()

        // 基线：未录制
        phase = LoopRecordingPhase.IDLE
        draftStart = -1L
        draftEnd = -1L
        val idleRows = rowProfile(snapshot(), primary)

        // 录制中（A+B 都打了）
        phase = LoopRecordingPhase.RECORDING
        draftStart = 15_000L
        draftEnd = 45_000L
        val recRows = rowProfile(snapshot(), primary)

        // 离场中：草稿**必须还在**（否则高亮会先塌掉再淡出，而不是淡出）
        phase = LoopRecordingPhase.EXITING
        val exitRows = rowProfile(snapshot(), primary)

        // 用"录制独有的行"定位草稿高亮（理由见上一条测试：全图统计会被中央播放键淹没）
        val recOnlyRows = idleRows.indices.filter { y -> idleRows[y] == 0 && recRows[y] > 0 }
        assertTrue(
            "录制中必须在进度条上画草稿高亮（录制独有行=$recOnlyRows）",
            recOnlyRows.sumOf { recRows[it] } > 0,
        )

        // 离场期这些行必须**仍有**主色：草稿在离场期保留，才有东西可淡出
        val keptInExit = recOnlyRows.count { y -> exitRows[y] > 0 }
        assertTrue(
            "离场相位（EXITING）必须仍画草稿高亮——这是「点击确认后动画离场」的前提：" +
                "离场期若立刻不画，高亮会先消失再谈淡出。" +
                "录制独有行=$recOnlyRows，其中离场期仍有的=$keptInExit",
            keptInExit > 0,
        )
    }

    /**
     * 出图（本机无设备时唯一的观感通道）：录制中 A 已打 / A+B 齐备两态。
     *
     * 出图在 `app/build/roborazzi/loop-draft-track-*.png`，跑法：
     * `./gradlew testDebugUnitTest --tests "*LoopDraftTrackRenderTest.render*" -Proborazzi.test.record=true`
     */
    @Test
    fun renderDraftStates() {
        setContentOnce()
        phase = LoopRecordingPhase.RECORDING
        draftStart = 12_000L
        draftEnd = -1L
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("build/roborazzi/loop-draft-track-a-only.png")

        draftEnd = 42_000L
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("build/roborazzi/loop-draft-track-a-b.png")
    }
}
