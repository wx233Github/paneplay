package com.guanlan.compare.feature.player

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.click
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import com.guanlan.compare.playback.GestureSettings
import com.guanlan.compare.ui.gesture.VideoZoomPolicy
import com.guanlan.compare.ui.theme.VideoCompareTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 播放页手势层的**端到端门**：装真组件、注入真触摸事件，量「手势真的会调到那个回调」。
 *
 * 为什么必须有它：源码扫描与纯逻辑门都只能证明「参数传了 / 判据算对了」，
 * 证不了事件真的走到了那一支（工作区那份 `GestureBrightnessE2ETest` 的 KDoc 明写这条）。
 *
 * **每个分支都配对照组**（左半与右半互斥、播放态与暂停态互斥）：只判「被调到了」的话，
 * 装置本身坏了（事件根本没进来）也会绿。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class PlayerGestureE2ETest {

    @get:Rule
    val composeRule = createComposeRule()

    private val brightnessValues = mutableListOf<Float>()
    private val volumeValues = mutableListOf<Int>()
    private val seekTargets = mutableListOf<Long>()
    private var toggles = 0
    private var holdStarts = 0
    private var holdEnds = 0
    private var taps = 0

    /** 与宿主同一份持有方式：手势层直接写它（不是回调回写，故不存在快照窗口）。 */
    private lateinit var zoom: PlayerZoomState

    private fun showLayer(
        gestures: GestureSettings = GestureSettings(brightnessEnabled = true),
        isPlaying: Boolean = true,
        initialZoomScale: Float = 1f,
    ) {
        zoom = PlayerZoomState(initialZoomScale)
        composeRule.setContent {
            VideoCompareTheme {
                Box(Modifier.fillMaxSize()) {
                    PlayerGestureLayer(
                        gestures = gestures,
                        brightness = 0.5f,
                        volumePercent = 50,
                        positionMs = 60_000L,
                        durationMs = 120_000L,
                        zoom = zoom,
                        isPlaying = isPlaying,
                        holdSpeed = 2f,
                        targets = PlayerGestureTargets(
                            onBrightnessChange = { brightnessValues += it },
                            onVolumeChange = { volumeValues += it },
                            onSeekTo = { seekTargets += it },
                            onTogglePlay = { toggles++ },
                            onHoldStart = { holdStarts++ },
                            onHoldEnd = { holdEnds++ },
                            onFlashDuringGesture = {},
                            onFlashOnce = {},
                            onGestureEnd = {},
                            onTap = { taps++ },
                        ),
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
        composeRule.waitForIdle()
    }

    /** 在屏幕宽度的指定比例处竖滑（0.25 = 左半屏、0.75 = 右半屏）。 */
    private fun swipeUpAt(widthFraction: Float) {
        composeRule.onRoot().performTouchInput {
            val x = width * widthFraction
            swipe(
                start = Offset(x, height * 0.8f),
                end = Offset(x, height * 0.2f),
                durationMillis = 300L,
            )
        }
        composeRule.waitForIdle()
    }

    private fun doubleTapAt(widthFraction: Float) {
        composeRule.onRoot().performTouchInput {
            doubleClick(Offset(width * widthFraction, height / 2f))
        }
        composeRule.waitForIdle()
    }

    /**
     * 双指捏合，且**先让单指动过 slop 再落第二指** —— 这个顺序正是旧实现失效的那一态。
     *
     * `Modifier.transformable` 的取消判据是 `event.changes.fastAny { it.isConsumed }`，而本层单指拖动
     * 越过 slop 之后就会 consume：**单指只要先动过一拍，整个捏合当场被判 canceled**
     * （真机第 11/13 条报障「缩放时灵时不灵、放大后单指平移纹丝不动、双击复位却正常」）。
     * 只从「两指同时落下」开始的捏合在两种实现下都会绿，判不出差异，故必须复现这个顺序。
     */
    /**
     * 两指捏合，且**先让单指动过 slop 再落第二指** —— 这个顺序正是旧实现失效的那一态。
     *
     * `Modifier.transformable` 的取消判据是 `event.changes.fastAny { it.isConsumed }`，而本层单指拖动
     * 越过 slop 之后就会 consume：**单指只要先动过一拍，整个捏合当场被判 canceled**（真机第 11/13 条）。
     * 只从「两指同时落下」开始的捏合在两种实现下都会绿，判不出差异，故必须复现这个顺序。
     *
     * 两指位置按**半间距**给：初始 `halfStart`、终止 `halfEnd` → 间距比就是这一发的缩放比
     * （`halfEnd < halfStart` 即向里捏合缩小）。⚠ 两指不能交叉移动：交叉时间距没变，等于没捏，
     * 门会假红（本门第一版就是这么写错的）。质心整体平移 `centroidShiftX` 用来制造平移分量。
     */
    private fun pinchAfterSingleFingerDrag(
        halfStart: Float = 30f,
        halfEnd: Float = 150f,
        centroidShiftX: Float = 20f,
    ) {
        composeRule.onRoot().performTouchInput {
            val start = Offset(width / 2f, height / 2f)
            val y = start.y + 80f
            // ① 单指先越过 touchSlop（旧实现的「毒药」；这一下同时会真的走一次竖滑，是预期行为）
            down(0, start)
            advanceEventTime(16L)
            moveTo(0, start + Offset(0f, 40f))
            advanceEventTime(16L)
            moveTo(0, start + Offset(0f, 80f))
            advanceEventTime(16L)
            // ② 第二指落下，两指沿相反方向移动（半间距 halfStart → halfEnd）
            down(1, Offset(start.x + halfStart, y))
            advanceEventTime(16L)
            val mid = (halfStart + halfEnd) / 2f
            val shiftMid = centroidShiftX / 2f
            moveTo(0, Offset(start.x - mid + shiftMid, y))
            moveTo(1, Offset(start.x + mid + shiftMid, y))
            advanceEventTime(16L)
            moveTo(0, Offset(start.x - halfEnd + centroidShiftX, y))
            moveTo(1, Offset(start.x + halfEnd + centroidShiftX, y))
            advanceEventTime(16L)
            up(0)
            up(1)
        }
        composeRule.waitForIdle()
    }

    /**
     * 单击。
     *
     * ⚠ 必须把虚拟时钟**推过双击窗口**：`onTap` 与 `onDoubleTap` 同时在时，单击要等
     * 「这不是某次双击的第一下」确认之后才回调（播放器都这样，不先排除就没法区分）。
     * 只 `waitForIdle()` 不会推进这段 `withTimeout`，断言会看到「压根没回调」（实测踩到）。
     */
    private fun singleTapAt(x: Float, y: Float) {
        composeRule.onRoot().performTouchInput { click(Offset(x, y)) }
        composeRule.mainClock.advanceTimeBy(1_000L)
        composeRule.waitForIdle()
    }

    // ── 竖滑：左半亮度 / 右半音量 ──────────────────────────────────────────────

    @Test
    fun verticalSwipeOnTheLeftHalfDrivesBrightnessOnly() {
        showLayer(gestures = GestureSettings(brightnessEnabled = true))

        swipeUpAt(0.25f)

        assertTrue("左半屏竖滑必须调亮度", brightnessValues.isNotEmpty())
        assertEquals("对照组：左半屏竖滑不得动音量", 0, volumeValues.size)
    }

    @Test
    fun verticalSwipeOnTheRightHalfDrivesVolumeOnly() {
        showLayer(gestures = GestureSettings(brightnessEnabled = true))

        swipeUpAt(0.75f)

        assertTrue("右半屏竖滑必须调音量", volumeValues.isNotEmpty())
        assertEquals(
            "对照组：右半屏不得动亮度",
            0,
            brightnessValues.size,
        )
    }

    @Test
    fun brightnessSwitchOffSilencesOnlyTheBrightnessBranch() {
        showLayer(gestures = GestureSettings(brightnessEnabled = false))

        swipeUpAt(0.25f)

        assertEquals("关掉亮度开关后左半屏竖滑不得调亮度", 0, brightnessValues.size)
    }

    // ── 双指缩放与平移（真机第 11/13 条报障后的重做） ───────────────────────────

    @Test
    fun pinchReachesTheZoomHandlerEvenAfterASingleFingerDrag() {
        showLayer(gestures = GestureSettings(brightnessEnabled = false))

        pinchAfterSingleFingerDrag()

        assertTrue(
            "捏合必须真的把缩放写成 >1：源码扫描只能证明「参数传了」，" +
                "旧实现（transformable）在源码层面同样「接了缩放」——它是在事件层被判 canceled 的",
            zoom.scale > 1f,
        )
        assertTrue(
            "两指张开的位移里带横向分量，缩放态下必须同时被当成平移（放大后单指平移靠同一条通道）",
            zoom.offset != Offset.Zero,
        )
    }

    /**
     * 捏合放大、松手，然后**单指拖动**必须是平移画面。
     *
     * 判据落在「缩放态是否被当拍读到」：`zoom.isZoomed()` 若滞后一拍，位移会被下面那枚
     * 单指拖动当成亮度/音量（真机「放大后拖不动、一动就跑亮度」）。
     */
    @Test
    fun singleFingerDragPansAfterAZoomGesture() {
        showLayer(gestures = GestureSettings(brightnessEnabled = true, volumeEnabled = true))

        pinchAfterSingleFingerDrag()
        zoom.reset()
        // 直接摆好 2x 前置，单独量那一发单指拖动
        zoom.applyGesture(2f, Offset.Zero, 780f, 1688f)
        val offsetBefore = zoom.offset
        brightnessValues.clear()
        volumeValues.clear()

        composeRule.onRoot().performTouchInput {
            val start = Offset(width / 2f, height / 2f)
            down(0, start)
            advanceEventTime(16L)
            moveTo(0, start + Offset(0f, 40f))
            advanceEventTime(16L)
            moveTo(0, start + Offset(0f, 90f))
            advanceEventTime(16L)
            up(0)
        }
        composeRule.waitForIdle()

        assertTrue(
            "缩放态下的单指拖动必须平移画面（位移被判成亮度/音量就是这个症状）",
            zoom.offset != offsetBefore,
        )
        assertEquals("缩放态下的单指竖滑不得再改亮度", 0, brightnessValues.size)
        assertEquals("缩放态下的单指竖滑不得再改音量", 0, volumeValues.size)
    }

    /**
     * **连续两发**捏合：第二发必须照常生效。
     *
     * 真机报障「双指缩放只有首次进入视频有效，松手后像是断触一样」。单发门在两种实现下都会绿，
     * 判不出「松手后手势通道死掉」这一态。
     */
    @Test
    fun pinchKeepsWorkingOnTheSecondGestureAfterRelease() {
        showLayer(gestures = GestureSettings(brightnessEnabled = false))

        pinchAfterSingleFingerDrag()
        val afterFirst = zoom.scale
        assertTrue("前置：第一发捏合就该把画面放大（否则本条测的是别的东西）", afterFirst > 1f)

        // 第二发向里捏合（间距 300 → 60）：只要手势通道还活着，缩放值必然变小
        pinchAfterSingleFingerDrag(halfStart = 150f, halfEnd = 30f)

        assertTrue(
            "第二发捏合必须照常改变缩放值（松手后手势通道断掉就是这个症状）",
            zoom.scale < afterFirst,
        )
    }

    /** 对照组：开关关掉时同一串事件不得改动缩放（否则「关掉双指缩放」这个设置是假的）。 */
    @Test
    fun pinchIsIgnoredWhenTheZoomSwitchIsOff() {
        showLayer(gestures = GestureSettings(brightnessEnabled = false, pinchZoomEnabled = false))

        pinchAfterSingleFingerDrag()

        assertEquals("关掉双指缩放后捏合不得改动缩放", 1f, zoom.scale)
    }

    // ── 双击：分区进退与中央播放 ───────────────────────────────────────────────

    @Test
    fun doubleTapLeftThirdSeeksBackward() {
        showLayer()

        doubleTapAt(0.15f)

        assertEquals("双击左三分之一必须发一次 seek", 1, seekTargets.size)
        assertEquals("当前 60s、步长 10s → 目标 50s", 50_000L, seekTargets.first())
    }

    @Test
    fun doubleTapRightThirdSeeksForward() {
        showLayer()

        doubleTapAt(0.85f)

        assertEquals("双击右三分之一必须发一次 seek", 1, seekTargets.size)
        assertEquals("当前 60s、步长 10s → 目标 70s", 70_000L, seekTargets.first())
    }

    @Test
    fun doubleTapCenterTogglesPlaybackInsteadOfSeeking() {
        showLayer()

        doubleTapAt(0.5f)

        assertEquals("双击中央必须切播放/暂停", 1, toggles)
        assertEquals("对照组：中央分区不得发 seek（三分区判定写错时会两边都动）", 0, seekTargets.size)
    }

    @Test
    fun doubleTapWhenZoomedResetsZoomInsteadOfSeeking() {
        showLayer(initialZoomScale = 1.5f)

        doubleTapAt(0.15f)

        assertEquals("缩放态双击必须复位到 1x", 1f, zoom.scale)
        assertEquals("复位必须同时居中（留下残余位移会让画面歪着）", Offset.Zero, zoom.offset)
        assertEquals("对照组：缩放态下不得再按分区进退（会一把清掉刚放大的位置再跳 10 秒）", 0, seekTargets.size)
        assertEquals("缩放态下也不得切播放", 0, toggles)
    }

    // ── 长按变速与单击 ────────────────────────────────────────────────────────

    @Test
    fun longPressStartsHoldOnlyWhilePlaying() {
        showLayer(isPlaying = true)

        composeRule.onRoot().performTouchInput { longClick(Offset(200f, 800f)) }
        composeRule.waitForIdle()

        assertEquals("播放态长按必须进入变速", 1, holdStarts)
        assertEquals(
            "抬手必须发出 hold-end（配不上对会让速度与静音永久残留）",
            1,
            holdEnds,
        )
    }

    @Test
    fun longPressWhilePausedDoesNothing() {
        showLayer(isPlaying = false)

        composeRule.onRoot().performTouchInput { longClick(Offset(200f, 800f)) }
        composeRule.waitForIdle()

        assertEquals(
            "对照组：暂停态长按不得进入变速（无效果的长按只会留一个假的「倍速播放中」徽章）",
            0,
            holdStarts,
        )
        assertEquals("没进过长按自然也不需要收尾", 0, holdEnds)
    }

    @Test
    fun singleTapTogglesTheControlsCallback() {
        showLayer()

        singleTapAt(200f, 800f)

        assertEquals("单击必须回调宿主（页面靠它收放控件）", 1, taps)
    }
}
