package lan.cctv.overlay

import lan.cctv.overlay.OverlayPosition.BOTTOM_RIGHT
import lan.cctv.overlay.OverlayPosition.TOP_LEFT
import lan.cctv.overlay.OverlayPosition.TOP_RIGHT
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OverlayTextPlacementTest {
    @Test
    fun bottomClearKeepsThePreferredSideAndAllowsOnlyTopCorners() {
        assertEquals(listOf(TOP_RIGHT, TOP_LEFT), overlayCorners(BOTTOM_RIGHT, keepBottomClear = true))
    }

    @Test
    fun choosesAnotherCornerWhenTextWouldBeCovered() {
        val corners = overlayCorners(TOP_RIGHT, keepBottomClear = false)
        assertEquals(TOP_LEFT, textClearCorner(corners, TOP_RIGHT, allowReturn = false) { it == TOP_RIGHT })
    }

    @Test
    fun holdsTheAlternateCornerUntilTheReturnDelay() {
        val corners = overlayCorners(TOP_RIGHT, keepBottomClear = true)
        assertEquals(TOP_LEFT, textClearCorner(corners, TOP_LEFT, allowReturn = false) { false })
        assertEquals(TOP_RIGHT, textClearCorner(corners, TOP_LEFT, allowReturn = true) { false })
    }

    @Test
    fun hidesWhenAllAllowedCornersAreBlockedAndReappearsAsSoonAsOneClears() {
        val corners = overlayCorners(TOP_RIGHT, keepBottomClear = true)
        assertNull(textClearCorner(corners, TOP_RIGHT, allowReturn = false) { true })
        assertEquals(TOP_LEFT, textClearCorner(corners, null, allowReturn = false) { it == TOP_RIGHT })
    }

    @Test
    fun touchingEdgesDoNotCountAsOverlappingText() {
        val overlay = ScreenArea(0, 0, 40, 40)
        assertFalse(overlay.overlaps(ScreenArea(40, 0, 50, 5)))
        assertTrue(overlay.overlaps(ScreenArea(39, 0, 50, 5)))
    }
}
