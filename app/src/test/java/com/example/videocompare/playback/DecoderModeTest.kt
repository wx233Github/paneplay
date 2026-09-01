package com.example.videocompare.playback

import org.junit.Assert.assertEquals
import org.junit.Test

class DecoderModeTest {
    @Test
    fun fromStoredValueDefaultsToHardware() {
        assertEquals(DecoderMode.HARDWARE, DecoderMode.fromStoredValue(null))
        assertEquals(DecoderMode.HARDWARE, DecoderMode.fromStoredValue(""))
        assertEquals(DecoderMode.HARDWARE, DecoderMode.fromStoredValue("unknown-mode"))
    }

    @Test
    fun fromStoredValueReadsBothModes() {
        assertEquals(DecoderMode.HARDWARE, DecoderMode.fromStoredValue("hardware"))
        assertEquals(DecoderMode.SOFTWARE, DecoderMode.fromStoredValue("software"))
    }

    @Test
    fun labelsAreStableForUi() {
        assertEquals("硬解优先", DecoderMode.HARDWARE.label)
        assertEquals("纯软解", DecoderMode.SOFTWARE.label)
    }
}
