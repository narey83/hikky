package lan.cctv.overlay

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamAllocationTest {
    @Test
    fun compactCompositeLeavesHardwareDecodersAvailableToForegroundVideo() {
        val camera = CameraConfig("Fixture", "rtsp://fixture.invalid/main", "")
        val config = OverlayConfig(cameras = listOf(camera), compositeCamera = camera.copy(name = "Combined"))
        val allocation = StreamAllocation(2)
        val catalog = OverlayCameraCatalog(config, allocation, null)
        val composite = catalog.view(OverlayMode.COMPACT, 0, null, 0)
        val fullscreen = catalog.view(OverlayMode.FULLSCREEN, 0, null, 0)
        val compactIndividual =
            OverlayCameraCatalog(config.copy(useComposite = false), allocation, null)
                .view(OverlayMode.COMPACT, 0, null, 0)
        assertTrue(composite.composite)
        assertEquals(VlcDecodeMode.SOFTWARE, composite.playback.tile(allocation, 0).decoder)
        assertEquals(VlcDecodeMode.DIRECT_HARDWARE, fullscreen.playback.tile(allocation, 0).decoder)
        assertEquals(VlcDecodeMode.DIRECT_HARDWARE, compactIndividual.playback.tile(allocation, 0).decoder)
    }

    @Test
    fun braviaGridKeepsFourSubstreamsOffHardwareEvenWhenMainStreamsAreRequested() {
        val camera = CameraConfig("Fixture", "rtsp://fixture.invalid/main", "rtsp://fixture.invalid/sub")
        val config =
            OverlayConfig(
                cameras = List(4) { camera.copy(id = "camera-$it") },
                compositeCamera = camera.copy(name = "Combined"),
                largeGridQuality = LargeGridQuality.ALL_MAIN,
            )
        val allocation = StreamAllocation(2, softwareGrid = true)
        val catalog = OverlayCameraCatalog(config, allocation, null)
        val grid = catalog.view(OverlayMode.FULLSCREEN, 0, null, 0)
        assertEquals(OverlayGrid.FOUR, grid.playback.grid)
        assertEquals(4, grid.playback.cameras.size)
        grid.playback.cameras.indices.forEach { slot ->
            assertEquals(TileStream(false, VlcDecodeMode.SOFTWARE), grid.playback.tile(allocation, slot))
        }
        val compact = catalog.view(OverlayMode.COMPACT, 0, null, 0)
        assertEquals(1, compact.playback.cameras.size)
        assertEquals(VlcDecodeMode.SOFTWARE, compact.playback.tile(allocation, 0).decoder)
        val individual = catalog.view(OverlayMode.CAMERA, 0, null, 0)
        assertEquals(TileStream(true, VlcDecodeMode.DIRECT_HARDWARE), individual.playback.tile(allocation, 0))
    }

    @Test
    fun pagingVisitsEveryConfiguredCameraOnce() {
        for (count in listOf(8, 16, 32, 64, 65, 129)) {
            val allocation = StreamAllocation(2)
            val size = allocation.pageSize(OverlayGrid.NINE, 9, LargeGridQuality.ALL_SUB)
            val first = CameraPage(count, size, 0)
            val last = CameraPage(count, size, Int.MAX_VALUE)
            val indices =
                (0 until first.pageCount).flatMap { index ->
                    val page = CameraPage(count, size, index)
                    assertTrue(page.end - page.start <= 4)
                    (page.start until page.end).toList()
                }
            assertEquals((0 until count).toList(), indices)
            assertFalse(first.hasPrevious)
            assertFalse(last.hasNext)
        }
    }

    @Test
    fun automaticGridFollowsTheBudgetAndInventory() {
        val camera = CameraConfig("Fixture", "rtsp://fixture.invalid/main", "")
        val config = OverlayConfig(cameras = List(8) { camera }, grid = OverlayGrid.AUTO)
        val allocation = StreamAllocation(2)
        assertEquals(OverlayGrid.FOUR, config.gridFor(OverlayMode.FULLSCREEN, allocation))
        assertEquals(OverlayGrid.ONE, config.gridFor(OverlayMode.CAMERA, allocation))
        assertEquals(OverlayGrid.TWO, config.gridFor(OverlayMode.FULLSCREEN, StreamAllocation(0)))
        assertEquals(OverlayGrid.ONE, config.copy(cameras = listOf(camera)).gridFor(OverlayMode.FULLSCREEN, allocation))
        val manualGrid = config.copy(grid = OverlayGrid.SIXTEEN)
        assertEquals(OverlayGrid.SIXTEEN, manualGrid.gridFor(OverlayMode.FULLSCREEN, allocation))
    }

    @Test
    fun hardwareAdvertisementAndUserLimitBoundPlayback() {
        assertEquals(4, StreamAllocation(20).pageSize(OverlayGrid.NINE, 9, LargeGridQuality.ALL_SUB))
        assertEquals(2, StreamAllocation(0).pageSize(OverlayGrid.NINE, 9, LargeGridQuality.ALL_SUB))
        assertEquals(1, StreamAllocation(2).pageSize(OverlayGrid.NINE, 1, LargeGridQuality.ALL_SUB))
        assertEquals(2, StreamAllocation(2).pageSize(OverlayGrid.NINE, 9, LargeGridQuality.ALL_MAIN))
        val balanced = StreamAllocation(2)
        assertEquals(VlcDecodeMode.DIRECT_HARDWARE, balanced.tile(LargeGridQuality.BALANCED, 0).decoder)
        assertEquals(VlcDecodeMode.SOFTWARE, balanced.tile(LargeGridQuality.BALANCED, 1).decoder)
        assertFalse(balanced.tile(LargeGridQuality.BALANCED, 1).preferMain)
        assertEquals(0, CameraPage(0, 4, -1).end)
    }
}
