package lan.cctv.overlay

import android.view.KeyEvent
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RemoteShortcutKeyTest {
    @Test
    fun menuIsReservedForFireTvAndBlueForOtherTvs() {
        assertTrue(isShortcutKey(KeyEvent.KEYCODE_MENU, 0, fireTv = true))
        assertFalse(isShortcutKey(KeyEvent.KEYCODE_MENU, 0, fireTv = false))
        assertTrue(isShortcutKey(KeyEvent.KEYCODE_PROG_BLUE, 0, fireTv = false))
        assertFalse(isShortcutKey(KeyEvent.KEYCODE_PROG_BLUE, 0, fireTv = true))
        assertTrue(isShortcutKey(KeyEvent.KEYCODE_UNKNOWN, 401, fireTv = false))
        assertFalse(isShortcutKey(KeyEvent.KEYCODE_UNKNOWN, 401, fireTv = true))
    }

    @Test
    fun assignedButtonReplacesTheDefaultWithoutTakingNavigationKeys() {
        val chosen = KeyEvent.KEYCODE_PROG_GREEN
        assertTrue(canAssignRemoteKey(chosen))
        assertTrue(isShortcutKey(chosen, 0, fireTv = false, selected = chosen))
        assertFalse(isShortcutKey(KeyEvent.KEYCODE_PROG_BLUE, 0, fireTv = false, selected = chosen))
        assertFalse(canAssignRemoteKey(KeyEvent.KEYCODE_BACK))
        assertFalse(canAssignRemoteKey(KeyEvent.KEYCODE_HOME))
        assertFalse(canAssignRemoteKey(KeyEvent.KEYCODE_DPAD_CENTER))
        assertFalse(canAssignRemoteKey(KeyEvent.KEYCODE_VOLUME_UP))
    }
}
