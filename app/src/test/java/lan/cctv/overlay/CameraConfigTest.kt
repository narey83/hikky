package lan.cctv.overlay

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Test

class CameraConfigTest {
    @Test
    fun defaultConfigUsesCompactTopRightGridAndStartsNoStreams() {
        val config = OverlayConfig().validated()
        assertEquals(OverlayGrid.FOUR, config.grid)
        assertEquals(OverlayPosition.TOP_RIGHT, config.position)
        assertEquals(0, config.cameras.size)
    }

    @Test
    fun inventorySizeIsIndependentOfTheConcurrentStreamBudget() {
        val cameras = List(128) { index -> CameraConfig("Camera $index", "rtsp://camera.local/stream/$index", "") }
        val config = OverlayConfig(cameras = cameras, grid = OverlayGrid.ONE).validated()

        assertEquals(cameras, config.cameras)
    }

    @Test
    fun newCamerasGetDistinctIdsAndFieldEditsKeepTheId() {
        val camera = CameraConfig("Gate", "rtsp://camera.local/feed", "")
        val separate = CameraConfig(camera.name, camera.mainUrl, camera.subUrl)
        val renamed = camera.copy(name = "Driveway", enabled = false, group = "Outside")

        assertNotEquals(camera.id, separate.id)
        assertEquals(camera.id, renamed.validated().id)
    }

    @Test
    fun replacementDiscoveryKeepsMetadataOnlyForTheSameSource() {
        val existing =
            CameraConfig("Gate", "rtsp://CAMERA.local:554/feed", "", enabled = false, group = "Outside")
        val rediscovered = CameraConfig("Camera 12", "rtsp://camera.local/feed", "")
        val separate = CameraConfig("Camera 12", "rtsp://other.local/feed", "")
        val result = preserveDiscoveredCameraDetails(listOf(existing), listOf(rediscovered, separate))

        assertEquals(rediscovered.copy(id = existing.id, enabled = false, group = "Outside"), result.first())
        assertEquals(separate, result.last())
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsDuplicateInventoryIds() {
        val camera = CameraConfig("Gate", "rtsp://camera.local/feed", "")

        OverlayConfig(cameras = listOf(camera, camera.copy(name = "Other"))).validated()
    }

    @Test
    fun templatesAcceptNonContiguousChannelsAndPreserveTheExistingInventory() {
        val existing = CameraConfig("Side gate", "rtsp://fixture.local:8554/Streaming/Channels/301", "")
        val cameras = addHikvisionTemplates(listOf(existing), "fixture.local", 8554, "7, 3, 25, 7")

        assertEquals(listOf("Side gate", "Camera 7", "Camera 25"), cameras.map(CameraConfig::name))
        assertEquals(existing, cameras.first())
        assertEquals("rtsp://fixture.local:8554/Streaming/Channels/2502", cameras.last().subUrl)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsMalformedTemplateChannels() {
        addHikvisionTemplates(emptyList(), "fixture.local", 8554, "7,0")
    }

    @Test
    fun validatesIndependentStreamUrlsAndRetainsDefaultRtspPort() {
        val camera =
            CameraConfig(
                "Side gate",
                "rtsp://Camera.local/side",
                "rtsp://camera.local:554/low",
                "user",
                "example",
            )
        assertEquals(setOf("camera.local:554"), camera.validated().authorities())
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsCredentialsSharedAcrossAuthorities() {
        CameraConfig("Gate", "rtsp://camera.local/high", "rtsp://other.local/low", "user", "example").validated()
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsEmbeddedCredentials() {
        CameraConfig("Gate", "rtsp://operator@example.local/feed", "").validated()
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsAnAmbiguousRtspUsername() {
        CameraConfig("Gate", "rtsp://camera.local/feed", "", "operator:other", "example").validated()
    }

    @Test(expected = IllegalArgumentException::class)
    fun preventsQueryTokensFromEnteringExportableConfiguration() {
        CameraConfig("Gate", "rtsp://camera.local/feed?token=private", "").validated()
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsInvalidDimensions() {
        OverlayConfig(heightPercent = 101).validated()
    }

    @Test(expected = IllegalArgumentException::class)
    fun requiresAnApprovedRecorderForAutomaticRecovery() {
        OverlayConfig(host = "recorder.local", autoRediscovery = true).validated()
    }

    @Test(expected = IllegalArgumentException::class)
    fun requiresDigestFingerprintForAutomaticRecovery() {
        val identity = RecorderIdentity(RecorderIdentityKind.SADP_SERIAL, "FIXTURE")
        OverlayConfig(host = "recorder.local", recorderIdentity = identity, autoRediscovery = true).validated()
    }

    @Test
    fun stringRepresentationsRedactCredentialsAndEndpoints() {
        val camera = CameraConfig("Gate", "rtsp://camera.local/feed", "", "user", "example")
        assertFalse(camera.toString().contains("example"))
        assertFalse(OverlayConfig(cameras = listOf(camera)).toString().contains("camera.local"))
    }
}
