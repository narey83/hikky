package lan.cctv.overlay

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class OverlayCameraCatalogTest {
    private val allocation = StreamAllocation(2)
    private val driveway = camera("Driveway", "Outside")
    private val hall = camera("Hall", "Inside")
    private val garden = camera("Garden", "Outside")

    @Test
    fun skipsDisabledCamerasAndMaintainsOriginalIndices() {
        val config = OverlayConfig(cameras = listOf(driveway, hall.copy(enabled = false), garden))
        val view = OverlayCameraCatalog(config, allocation, "Outside").view(OverlayMode.FULLSCREEN, 0, null, 0)
        assertEquals(listOf(driveway, garden), view.playback.cameras)
        assertEquals(listOf(0, 2), view.controls.choices.map { it.index })
        assertNull(view.controls.nextGroup())
    }

    @Test
    fun keepsSelectedCameraAfterReorderAndShowsItOutsideActiveGroup() {
        val config = OverlayConfig(cameras = listOf(garden, driveway, hall))
        val view = OverlayCameraCatalog(config, allocation, "Outside").view(OverlayMode.CAMERA, 0, hall.id, 0)
        assertEquals(listOf(hall), view.playback.cameras)
        assertEquals(2, view.controls.selectedIndex)
        assertNull(view.controls.activeGroup)
        assertEquals("Outside", view.controls.nextGroup())
    }

    @Test
    fun groupsAndDisabledCamerasBoundTheActivePage() {
        val cameras = listOf(driveway, hall, garden.copy(enabled = false))
        val config = OverlayConfig(cameras = cameras, grid = OverlayGrid.AUTO)
        val view = OverlayCameraCatalog(config, allocation, "Outside").view(OverlayMode.FULLSCREEN, 0, null, 1)
        assertEquals(OverlayGrid.ONE, view.playback.grid)
        assertEquals(listOf(driveway), view.playback.cameras)
        assertEquals(0, view.controls.page.index)
        assertEquals("Inside", view.controls.nextGroup())
    }

    @Test
    fun compactCompositeDoesNotBypassDisabledCameras() {
        val config = OverlayConfig(cameras = listOf(driveway, hall.copy(enabled = false)), compositeCamera = garden)
        val view = OverlayCameraCatalog(config, allocation, "Inside").view(OverlayMode.COMPACT, 1, null, 0)
        assertFalse(view.composite)
        assertEquals(listOf(driveway), view.playback.cameras)
    }

    @Test
    fun stripWrapsWithinTheDecoderBudgetAndRotatesRemainingCamerasInOrder() {
        val porch = camera("Porch", "Outside")
        val shed = camera("Shed", "Outside")
        val cameras = listOf(driveway, hall, garden, porch, shed)
        val config = OverlayConfig(cameras = cameras, cameraStrip = CameraStrip.TWO, compositeCamera = garden)
        val catalog = OverlayCameraCatalog(config, allocation, null)

        val first = catalog.view(OverlayMode.COMPACT, 0, null, 0)
        assertFalse(first.composite)
        assertEquals(StripShape(2, 2), first.playback.strip)
        assertEquals(cameras.take(4), first.playback.cameras)
        assertEquals(2, first.stripPage?.pageCount)

        val second = catalog.view(OverlayMode.COMPACT, 0, null, 1)
        assertEquals(first.playback.strip, second.playback.strip)
        assertEquals(listOf(shed), second.playback.cameras)

        val fullscreen = catalog.view(OverlayMode.FULLSCREEN, 0, null, 0)
        assertNull(fullscreen.playback.strip)
        assertEquals(cameras.take(4), fullscreen.playback.cameras)
    }

    @Test
    fun selectsOneContinuousRowWhenAllEnabledCamerasFit() {
        val config = OverlayConfig(cameras = listOf(driveway, hall, garden), cameraStrip = CameraStrip.THREE)
        val first = OverlayCameraCatalog(config, allocation, null).view(OverlayMode.COMPACT, 0, null, 0)
        assertEquals(StripShape(3, 1), first.playback.strip)
        assertEquals(1, first.stripPage?.pageCount)
    }

    private fun camera(
        name: String,
        group: String,
    ): CameraConfig = CameraConfig(name, "rtsp://fixture.invalid/$name", "", group = group)
}
