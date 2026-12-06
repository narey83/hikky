package lan.cctv.overlay

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CameraRescanTest {
    @Test
    fun addsOnlyDistinctNewStreams() {
        val saved = camera(1)
        val new = camera(5)
        val duplicate = new.copy(mainUrl = "rtsp://recorder.local/Streaming/Channels/501")
        assertEquals(listOf(new), newCameraFeeds(listOf(saved), listOf(saved, new, duplicate)))
    }

    @Test
    fun usesSavedCredentialsOnlyForTheSameEndpoint() {
        val saved = camera(1).copy(username = "viewer", password = "fixture")
        assertEquals("viewer", savedRecorderCredentials("RECORDER.local", 554, listOf(saved))?.username)
        assertNull(savedRecorderCredentials("other.local", 554, listOf(saved)))
        assertNull(savedRecorderCredentials("recorder.local", 8554, listOf(saved)))
    }

    private fun camera(channel: Int): CameraConfig =
        CameraConfig("Camera $channel", "rtsp://recorder.local:554/Streaming/Channels/${channel}01", "")
}
