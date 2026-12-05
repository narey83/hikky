package lan.cctv.overlay

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BlueShortcutPressTest {
    @Test
    fun aTapInSettingsExitsWithoutTogglingPlayback() {
        val press = BlueShortcutPress(500)
        assertTrue(press.down(100, 0, inSettings = true))
        assertEquals(BlueShortcutAction.EXIT_SETTINGS, press.up(100, 200, canceled = false))
        assertTrue(press.down(300, 0))
        assertEquals(BlueShortcutAction.TOGGLE, press.up(300, 400, canceled = false))
    }

    @Test
    fun holdingBlueInSettingsDoesNotReopenItOrEnterFullscreen() {
        val press = BlueShortcutPress(500)
        assertTrue(press.down(100, 0, inSettings = true))
        assertFalse(press.openSettingsWhileHeld(2_200))
        assertNull(press.up(100, 2_200, canceled = false))
        assertTrue(press.down(2_300, 0, inSettings = true))
        assertNull(press.up(2_300, 2_400, canceled = true))
    }

    @Test
    fun releaseChoosesExactlyOneActionAtTheHoldBoundaries() {
        val press = BlueShortcutPress(500)
        val gestures =
            mapOf(
                499L to BlueShortcutAction.TOGGLE,
                500L to BlueShortcutAction.FULLSCREEN,
                1_999L to BlueShortcutAction.FULLSCREEN,
                2_000L to BlueShortcutAction.SETTINGS,
            )
        for ((duration, action) in gestures) {
            press.down(100, 0)
            assertEquals(action, press.up(100, 100 + duration, canceled = false))
            assertNull(press.up(100, 100 + duration, canceled = false))
        }
    }

    @Test
    fun settingsOpensWhileHeldAndReleaseDoesNothingFurther() {
        val press = BlueShortcutPress(500)
        assertTrue(press.down(100, 0))
        assertFalse(press.openSettingsWhileHeld(2_099))
        assertTrue(press.openSettingsWhileHeld(2_100))
        assertFalse(press.down(100, 1))
        assertFalse(press.down(100, 0))
        assertFalse(press.openSettingsWhileHeld(3_000))
        assertNull(press.up(100, 3_001, canceled = false))
    }

    @Test
    fun releaseOrResetBeforeTheThresholdDisarmsTheTimer() {
        val press = BlueShortcutPress(500)
        press.down(100, 0)
        assertEquals(BlueShortcutAction.FULLSCREEN, press.up(100, 750, canceled = false))
        assertFalse(press.openSettingsWhileHeld(3_000))
        press.down(4_000, 0)
        press.reset()
        assertFalse(press.openSettingsWhileHeld(6_000))
    }

    @Test
    fun longSystemFullscreenHoldStillLeavesRoomBeforeSettings() {
        val press = BlueShortcutPress(1_500)
        press.down(100, 0)
        assertEquals(BlueShortcutAction.FULLSCREEN, press.up(100, 2_100, canceled = false))
        press.down(100, 0)
        assertEquals(BlueShortcutAction.SETTINGS, press.up(100, 2_600, canceled = false))
    }

    @Test
    fun staleReleaseAndRepeatsCannotReplaceANewerPress() {
        val press = BlueShortcutPress(500)
        press.down(10, 0)
        press.down(20, 0)
        press.down(10, 2)
        assertNull(press.up(10, 30, canceled = false))
        assertEquals(BlueShortcutAction.TOGGLE, press.up(20, 30, canceled = false))
    }

    @Test
    fun cancellationAndDisconnectionDiscardPendingPress() {
        val press = BlueShortcutPress(500)
        press.down(10, 0)
        assertNull(press.up(10, 3_000, canceled = true))
        press.down(20, 0)
        press.reset()
        assertNull(press.up(20, 3_000, canceled = false))
        press.down(30, 0)
        assertNull(press.up(30, 29, canceled = false))
    }
}
