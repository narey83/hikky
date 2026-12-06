package lan.cctv.overlay

import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView

private const val SAVE_CONFIRMATION_MS = 5_000L
private const val SAVE_STATUS_GAP_DP = 12

internal class SettingsSaveFeedback {
    private val labels = mutableListOf<TextView>()
    private val hide = Runnable { labels.forEach { it.visibility = View.INVISIBLE } }

    fun addTo(
        page: LinearLayout,
        save: () -> Unit,
    ) {
        val context = page.context
        val row = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
        row.button(context.getString(R.string.settings_save), save).apply {
            setBackgroundResource(R.drawable.settings_primary_action)
            leadingIcon(R.drawable.ic_material_save)
        }
        val label =
            row.label(context.getString(R.string.settings_saved)).apply {
                visibility = View.INVISIBLE
                accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
                setTextColor(context.getColor(R.color.settings_saved))
                val gap = (SAVE_STATUS_GAP_DP * resources.displayMetrics.density).toInt()
                (layoutParams as LinearLayout.LayoutParams).marginStart = gap
            }
        labels.add(label)
        page.addView(row)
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
