package com.guanlan.compare.playback

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 亮度接管的取值门（用户 2026-11-07 报障「调一支视频的亮度，整个 App 都变暗」）。
 *
 * 这两条纯函数是那套「进页接管、退页还原」的全部判定，宿主只负责写窗口：
 * 写错了就是整屏泄漏，写反了就是退出后被别的页面顶着用户的亮度。
 */
class BrightnessOwnershipTest {

    @Test
    fun enteringWithoutRememberKeepsWhateverTheWindowAlreadyHas() {
        assertEquals(
            "没开「记住亮度」就沿用窗口当前值：用户刚在别处调过，不该被进页这一拍改掉",
            0.42f,
            brightnessOnEnteringVideoPage(remember = false, stored = 0.9f, current = 0.42f),
            0.0001f,
        )
    }

    @Test
    fun enteringWithRememberUsesTheStoredValue() {
        assertEquals(
            "开了「记住亮度」就该用存档值，否则这个开关形同虚设",
            0.9f,
            brightnessOnEnteringVideoPage(remember = true, stored = 0.9f, current = 0.42f),
            0.0001f,
        )
    }

    @Test
    fun enteringWithRememberFallsBackWhenNothingWasStored() {
        assertEquals(
            "存档为哨兵值（没存过）时必须回落到窗口当前值，不能把 -1 当亮度写进窗口",
            0.42f,
            brightnessOnEnteringVideoPage(remember = true, stored = BrightnessFollowSystem, current = 0.42f),
            0.0001f,
        )
        assertEquals(
            "0 是合法的全黑，但作为「存档」不能当有效值用",
            0.42f,
            brightnessOnEnteringVideoPage(remember = true, stored = 0f, current = 0.42f),
            0.0001f,
        )
    }

    @Test
    fun leavingRestoresTheSnapshotEvenWhenRememberIsOn() {
        assertEquals("退出必须写回进入前的值", 0.55f, brightnessOnLeavingVideoPage(0.55f), 0.0001f)
        assertEquals(
            "进入前是「跟随系统」时就还回跟随系统，不要写 0（那是全黑）",
            BrightnessFollowSystem,
            brightnessOnLeavingVideoPage(BrightnessFollowSystem),
            0.0001f,
        )
    }
}
