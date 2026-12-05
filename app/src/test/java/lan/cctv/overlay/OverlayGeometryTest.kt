package lan.cctv.overlay

import org.junit.Assert.assertEquals
import org.junit.Test

class OverlayGeometryTest {
    @Test
    fun compactFourCameraGridKeepsSixteenByNineTiles() {
        assertEquals(OverlaySize(672, 378), overlaySize(OverlaySize(1920, 1080), 35, null, 2, 2))
    }

    @Test
    fun customHeightUsesAvailableScreenHeight() {
        assertEquals(OverlaySize(672, 270), overlaySize(OverlaySize(1920, 1080), 35, 25, 2, 2))
    }

    @Test
    fun unusualDisplayStillCapsWindowToAvailableHeight() {
        assertEquals(OverlaySize(1920, 300), overlaySize(OverlaySize(1920, 300), 100, null, 1, 1))
    }

    @Test
    fun combinedViewKeepsItsNativeAspectWithoutOpaqueBorders() {
        assertEquals(OverlaySize(480, 392), fitVideoSize(OverlaySize(600, 392), 480f / 392f))
    }

    @Test
    fun fullScreenFillsItsTileWithSourceAspectIntact() {
        assertEquals(OverlaySize(960, 720), coverVideoSize(OverlaySize(960, 540), 4f / 3f))
        assertEquals(OverlaySize(960, 540), coverVideoSize(OverlaySize(960, 540), 16f / 9f))
    }
}
