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

    private fun camera(
        name: String,
        group: String,
    ): CameraConfig = CameraConfig(name, "rtsp://fixture.invalid/$name", "", group = group)
}
