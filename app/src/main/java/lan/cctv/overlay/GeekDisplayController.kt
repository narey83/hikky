package lan.cctv.overlay

import android.content.Context
import android.os.Debug
import android.os.Process
import android.os.SystemClock
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.ScrollView

internal class GeekDisplayController(
    context: Context,
    private val layout: FrameLayout,
    private val streams: () -> List<GeekStream>,
) {
    private val view = GeekView(context)
    private var previousTimeMs = 0L
    private var previousCpuMs = 0L
    private val sample = Runnable { refresh() }

    fun showFullscreen() {
        val scroll =
            ScrollView(layout.context).apply {
                isFillViewport = true
                isFocusableInTouchMode = true
                addView(view, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            }
        layout.addView(scroll, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        scroll.requestFocus()
        refresh()
    }

    fun close() {
        view.removeCallbacks(sample)
    }

    private fun refresh() {
        val now = SystemClock.elapsedRealtime()
        val cpu = Process.getElapsedCpuTime()
        val durationMs = now - previousTimeMs
        val totalCoreTimeMs = durationMs * Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
        val percent =
            if (previousTimeMs > 0 && totalCoreTimeMs > 0) {
                ((cpu - previousCpuMs) * PERCENT / totalCoreTimeMs).toInt().coerceIn(0, PERCENT)
            } else {
                null
            }
        previousTimeMs = now
        previousCpuMs = cpu
        view.render(GeekSnapshot(percent, (Debug.getPss() / KIB_PER_MIB).toInt(), streams()))
        view.postDelayed(sample, REFRESH_MS)
    }

    private companion object {
        const val PERCENT = 100
        const val KIB_PER_MIB = 1024
        const val REFRESH_MS = 1000L
    }
}
