package lan.cctv.overlay

import android.os.Handler
import android.view.WindowManager

internal class OverlayTextAvoidance(
    private val handler: Handler,
    private val geometry: OverlayGeometry,
    private val onChanged: () -> Unit,
) {
    private var areas: List<ScreenArea> = emptyList()
    private var current: OverlayPosition? = null
    private var restoring = false
    private var returnQueued = false
    private var lastParams: WindowManager.LayoutParams? = null
    private var corners: List<OverlayPosition> = emptyList()
    private val returnToPreferred =
        Runnable {
            returnQueued = false
            restoring = true
            try {
                updateIfMoved()
            } finally {
                restoring = false
            }
        }
    private val onText: (List<ScreenArea>) -> Unit = { next ->
        if (areas != next) {
            areas = next
            updateIfMoved()
        }
    }

    fun observe(enabled: Boolean) {
        OverlayTextMonitor.observe(onText.takeIf { enabled })
        if (!enabled) {
            cancelReturn()
            areas = emptyList()
            current = null
            lastParams = null
        }
    }

    fun place(
        params: WindowManager.LayoutParams,
        nextCorners: List<OverlayPosition>,
    ) {
        if (corners != nextCorners) {
            cancelReturn()
            current = null
            corners = nextCorners
        }
        lastParams = params
        current = choose(params)
        geometry.place(params, current)
    }

    private fun updateIfMoved() {
        val params = lastParams ?: return
        if (choose(params) != current) onChanged()
    }

    private fun choose(params: WindowManager.LayoutParams): OverlayPosition? {
        if (areas.isEmpty() && current == corners.first()) return current

        fun blocked(position: OverlayPosition): Boolean {
            if (areas.isEmpty()) return false
            val window = geometry.cornerArea(params, position)
            return areas.any(window::overlaps)
        }
        val preferred = corners.first()
        val next = textClearCorner(corners, current, restoring, ::blocked)
        if (next != null && next != preferred && !blocked(preferred)) {
            if (!returnQueued) {
                returnQueued = true
                handler.postDelayed(returnToPreferred, RETURN_DELAY_MS)
            }
        } else {
            cancelReturn()
        }
        return next
    }

    private fun cancelReturn() {
        if (!returnQueued) return
        handler.removeCallbacks(returnToPreferred)
        returnQueued = false
    }

    private companion object {
        const val RETURN_DELAY_MS = 2_500L
    }
}
