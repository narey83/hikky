package lan.cctv.overlay

import android.view.View
import android.widget.LinearLayout
import android.widget.TextView

private const val SAVE_CONFIRMATION_MS = 5_000L

internal class SettingsSaveFeedback {
    private val labels = mutableListOf<TextView>()
    private val hide = Runnable { labels.forEach { it.visibility = View.INVISIBLE } }

    fun addTo(page: LinearLayout) {
        val context = page.context
        labels +=
            page.label(context.getString(R.string.settings_saved)).apply {
                visibility = View.INVISIBLE
                accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
                setTextColor(context.getColor(R.color.settings_saved))
            }
    }

    fun show() {
        labels.forEach {
            it.removeCallbacks(hide)
            it.visibility = View.VISIBLE
        }
        labels.firstOrNull()?.postDelayed(hide, SAVE_CONFIRMATION_MS)
    }

    fun reset() {
        labels.forEach { it.removeCallbacks(hide) }
        labels.clear()
    }
}
