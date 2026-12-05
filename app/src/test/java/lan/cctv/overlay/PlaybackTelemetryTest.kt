package lan.cctv.overlay

import org.junit.Assert.assertEquals
import org.junit.Test
import org.videolan.libvlc.interfaces.IMedia

class PlaybackTelemetryTest {
    @Test
    fun reportsWindowedRatesAndKeepsDropsAcrossAttempts() {
        val telemetry = PlaybackTelemetry()
        telemetry.begin(VlcDecodeMode.DIRECT_HARDWARE)
        telemetry.update(1_000, stats(10, 2, 100_000))
        telemetry.update(2_000, stats(22, 3, 200_000))

        val current = telemetry.snapshot("Camera", "Substream", "Live")
        assertEquals(12.0, current.fps)
        assertEquals(800, current.bandwidthKbps)
        assertEquals(3, current.dropped)

        telemetry.begin(VlcDecodeMode.SOFTWARE)
        telemetry.update(3_000, stats(5, 1, 50_000))
        val retried = telemetry.snapshot("Camera", "Substream", "Live")
        assertEquals(2, retried.attempts)
        assertEquals(4, retried.dropped)
        assertEquals(null, retried.fps)
    }

    private fun stats(
        rendered: Int,
        dropped: Int,
        bytes: Int,
    ): IMedia.Stats =
        IMedia.Stats(
            bytes,
            0f,
            bytes,
            0f,
            0,
            0,
            rendered + dropped,
            0,
            rendered,
            dropped,
            0,
            0,
            0,
            0,
            0f,
        )
}
