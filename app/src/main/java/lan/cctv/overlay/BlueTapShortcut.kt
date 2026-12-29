package lan.cctv.overlay

internal class BlueTapShortcut(
    private val postAtTime: (Runnable, Long) -> Unit,
    private val removeCallbacks: (Runnable) -> Unit,
    private val onAction: (BlueShortcutAction) -> Unit,
) {
    private var downTime: Long? = null
    private var taps = 0
    private var deadline = 0L
    private var startedInSettings = false
    private val finishTaps = Runnable { finish() }

    fun down(
        time: Long,
        repeats: Int,
        inSettings: Boolean,
    ): Boolean {
        if (repeats != 0 || downTime == time) return downTime == time
        removeCallbacks(finishTaps)
        if (taps > 0 && time >= deadline) finish()
        if (taps == 0) startedInSettings = inSettings
        downTime = time
        return true
    }

    fun up(
        time: Long,
        eventTime: Long,
        canceled: Boolean,
    ): Boolean {
        if (downTime != time) return false
        downTime = null
        if (canceled || eventTime - time !in 0L..MAX_TAP_MS) {
            reset()
        } else {
            taps++
            if (taps == TRIPLE_TAP) {
                finish()
            } else {
                deadline = eventTime + TAP_GAP_MS
                postAtTime(finishTaps, deadline)
            }
        }
        return true
    }

    fun reset() {
        removeCallbacks(finishTaps)
        downTime = null
        taps = 0
        deadline = 0L
        startedInSettings = false
    }

    private fun finish() {
        val action =
            when (taps) {
                1 -> if (startedInSettings) BlueShortcutAction.EXIT_SETTINGS else BlueShortcutAction.TOGGLE
                2 -> BlueShortcutAction.FULLSCREEN
                TRIPLE_TAP -> BlueShortcutAction.SETTINGS
                else -> null
            }
        reset()
        action?.let(onAction)
    }

    private companion object {
        const val TRIPLE_TAP = 3
        const val TAP_GAP_MS = 325L
        const val MAX_TAP_MS = 500L
    }
}
