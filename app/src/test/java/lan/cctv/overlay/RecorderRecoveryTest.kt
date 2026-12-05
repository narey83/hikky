package lan.cctv.overlay

import org.junit.Assert.assertEquals
import org.junit.Test

class RecorderRecoveryTest {
    @Test
    fun preservesPathsCredentialsAndUnrelatedRecorders() {
        val existing =
            CameraConfig(
                "Front",
                "rtsp://192.168.1.2/Streaming/escaped%2Fpath",
                "rtsp://192.168.1.2:554/Streaming/sub",
                username = "viewer",
                password = "test-credential",
            )
        val custom = CameraConfig("Side", "rtsp://192.168.1.2:8554/other", "rtsp://192.168.1.3/other")
        val config = OverlayConfig(host = "192.168.1.2", port = 554, cameras = listOf(existing, custom))

        val moved = moveRecorder(config, "192.168.1.4")

        assertEquals("192.168.1.4", moved.host)
        assertEquals(
            existing.copy(
                mainUrl = "rtsp://192.168.1.4/Streaming/escaped%2Fpath",
                subUrl = "rtsp://192.168.1.4:554/Streaming/sub",
            ),
            moved.cameras.first(),
        )
        assertEquals(custom, moved.cameras.last())
    }
}
