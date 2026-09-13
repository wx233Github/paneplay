package com.example.videocompare.playback

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 双击分区判定：左 1/3 快退、中 1/3 播放暂停、右 1/3 快进。
 *
 * 门的意义：这两个动作共用一个手势，分区算错就会「想播放却倒退 10 秒」——
 * 界面出图看不出来，只能靠这类纯逻辑断言。
 */
class GestureZonePolicyTest {
    private val w = 900f // 三等分边界：300 / 600

    @Test
    fun leftThirdIsLeft() {
        assertEquals(GestureZone.LEFT, GestureZonePolicy.zoneOf(0f, w))
        assertEquals(GestureZone.LEFT, GestureZonePolicy.zoneOf(299f, w))
    }

    @Test
    fun middleThirdIsCenter() {
        assertEquals(GestureZone.CENTER, GestureZonePolicy.zoneOf(300f, w))
        assertEquals(GestureZone.CENTER, GestureZonePolicy.zoneOf(599f, w))
    }

    @Test
    fun rightThirdIsRight() {
        assertEquals(GestureZone.RIGHT, GestureZonePolicy.zoneOf(600f, w))
        assertEquals(GestureZone.RIGHT, GestureZonePolicy.zoneOf(900f, w))
    }

    /** 宽度为 0（布局未定）不能抛异常，回落中央（播放暂停无副作用）。 */
    @Test
    fun zeroWidthFallsBackToCenter() {
        assertEquals(GestureZone.CENTER, GestureZonePolicy.zoneOf(0f, 0f))
        assertEquals(GestureZone.CENTER, GestureZonePolicy.zoneOf(50f, -1f))
    }

    /**
     * 跳幅档位与主流播放器一致（NewPipe `seek_duration_default_value` 同款集合），默认 10 秒
     * ——VLC / mpv / CloudStream 默认也都是 10。
     */
    @Test
    fun doubleTapSeekOptionsMatchReference() {
        assertEquals(listOf(5, 10, 15, 20, 25, 30), GestureSettings.doubleTapSeekOptionsSec)
        assertEquals(10_000L, GestureSettings().doubleTapSeekMs)
    }

    /**
     * 默认值（用户拍板）：除亮度手势外全开。
     * 亮度是全局显示设置，误触代价比该路音量高，所以默认关、要用的自己开。
     */
    @Test
    fun defaultsMatchDecidedPolicy() {
        val d = GestureSettings()
        assertEquals(true, d.volumeEnabled)
        assertEquals("亮度手势默认关闭", false, d.brightnessEnabled)
        assertEquals(true, d.seekEnabled)
        assertEquals(true, d.pinchZoomEnabled)
        assertEquals(true, d.doubleTapSeekEnabled)
        assertEquals(true, d.doubleTapPlayEnabled)
        assertEquals(false, d.rememberBrightness)
    }
}
