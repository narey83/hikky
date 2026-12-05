package lan.cctv.overlay

import android.view.KeyEvent
import android.view.View
import android.widget.FrameLayout

internal class FullscreenControlsVisibility(
    private val window: FrameLayout,
    private val controls: OverlayRemoteControls,
) {
    private var lastFocus: View? = null
    private val hide =
        Runnable {
            lastFocus = controls.findFocus()
            controls.visibility = View.GONE
            window.requestFocus()
        }

    init {
        window.isFocusableInTouchMode = true
        scheduleHide()
    }

    fun handle(event: KeyEvent): Boolean {
        if (event.keyCode !in navigationKeys) return false
        val hidden = controls.visibility != View.VISIBLE
        if (hidden && event.action == KeyEvent.ACTION_UP && !event.isCanceled) {
            controls.visibility = View.VISIBLE
            lastFocus?.requestFocus()
            controls.restoreFocusIfNeeded()
        }
        if (controls.visibility == View.VISIBLE) scheduleHide()
        return hidden
    }

    fun close() {
        window.removeCallbacks(hide)
    }

    private fun scheduleHide() {
        window.removeCallbacks(hide)
        window.postDelayed(hide, HIDE_DELAY_MS)
    }

    private companion object {
        const val HIDE_DELAY_MS = 5_000L
        val navigationKeys =
            setOf(
                KeyEvent.KEYCODE_DPAD_CENTER,
                KeyEvent.KEYCODE_ENTER,
                KeyEvent.KEYCODE_DPAD_DOWN,
                KeyEvent.KEYCODE_DPAD_UP,
                KeyEvent.KEYCODE_DPAD_LEFT,
                KeyEvent.KEYCODE_DPAD_RIGHT,
            )
    }
}
