package lan.cctv.overlay

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackPressureMonitorTest {
    @Test
    fun requiresThreeConsecutiveSamplesAboveTheCpuThreshold() {
        val pressure = SustainedCpuPressure()
        assertFalse(pressure.observe(cpuMillis = 6_000, elapsedMillis = 3_000, processors = 4))
        assertFalse(pressure.observe(cpuMillis = 6_000, elapsedMillis = 3_000, processors = 4))
        assertFalse(pressure.observe(cpuMillis = 1_800, elapsedMillis = 3_000, processors = 4))
        assertFalse(pressure.observe(cpuMillis = 6_000, elapsedMillis = 3_000, processors = 4))
        assertFalse(pressure.observe(cpuMillis = 6_000, elapsedMillis = 3_000, processors = 4))
        assertTrue(pressure.observe(cpuMillis = 6_000, elapsedMillis = 3_000, processors = 4))
    }

    @Test
    fun compactPlaybackReservesOneAdvertisedHardwareSlot() {
        val allocation = StreamAllocation(2)
        val quality = LargeGridQuality.ALL_SUB
        assertEquals(3, allocation.pageSize(OverlayGrid.FOUR, 4, quality, reserveForeground = true))
        assertEquals(VlcDecodeMode.SOFTWARE, allocation.tile(quality, 1, reserveForeground = true).decoder)
        assertEquals(VlcDecodeMode.DIRECT_HARDWARE, allocation.tile(quality, 1).decoder)
    }

    @Test
    fun degradesQualityWithoutIncreasingSlotsThenReducesSessionCount() {
        val allocation = StreamAllocation(2)
        assertEquals(PlaybackAdjustment.SUBSTREAMS, allocation.reducePressure(LargeGridQuality.ALL_MAIN, 2))
        val quality = allocation.gridQuality(LargeGridQuality.ALL_MAIN)
        assertEquals(LargeGridQuality.ALL_SUB, quality)
        assertEquals(2, allocation.pageSize(OverlayGrid.FOUR, 4, quality))
        assertEquals(PlaybackAdjustment.FEWER_SESSIONS, allocation.reducePressure(quality, 2))
        assertEquals(1, allocation.pageSize(OverlayGrid.FOUR, 4, quality))
        assertNull(allocation.reducePressure(quality, 1))
    }
}
