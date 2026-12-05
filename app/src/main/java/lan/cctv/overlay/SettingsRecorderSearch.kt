package lan.cctv.overlay

import android.widget.LinearLayout

internal class SettingsRecorderSearch(
    page: LinearLayout,
    private val findRecorders: ((List<SadpDevice>) -> Unit) -> Unit,
    private val choose: (SadpDevice) -> Unit,
) {
    private val context = page.context
    private val find =
        page.button(context.getString(R.string.settings_find_recorder), ::start).apply {
            leadingIcon(R.drawable.ic_material_search)
        }
    private val results = settingsColumn(context).also(page::addView)

    fun start() {
        if (!find.isEnabled) return
        find.isEnabled = false
        results.removeAllViews()
        results.label(context.getString(R.string.settings_finding_recorder))
        findRecorders(::showResults)
    }

    private fun showResults(found: List<SadpDevice>) {
        find.isEnabled = true
        results.removeAllViews()
        if (found.isEmpty()) {
            results.label(context.getString(R.string.settings_recorder_not_found))
            return
        }
        for (device in found) {
            results.button(context.getString(R.string.settings_recorder_found, device.host)) {
                choose(device)
            }
        }
    }
}
