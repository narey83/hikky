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
}
