package lan.cctv.overlay

import android.text.InputType
import android.view.View
import android.widget.AdapterView
import android.widget.EditText
import android.widget.LinearLayout

private const val SMALL_OVERLAY_WIDTH_PERCENT = 25
private const val LARGE_OVERLAY_WIDTH_PERCENT = 50

internal class OverlayWidthOptions(
    content: LinearLayout,
    widthPercent: Int,
) {
    private val initial = WidthPreset.entries.firstOrNull { it.percent == widthPercent } ?: WidthPreset.CUSTOM
    private val preset = content.spinner("Overlay size", WidthPreset.entries.map(WidthPreset::label), initial.ordinal)
    private val customRow = settingsColumn(content.context).also(content::addView)
    private val customWidth = customRow.numberField("Custom overlay width percent", widthPercent)

    init {
        updateCustomVisibility(initial.ordinal)
        preset.onItemSelectedListener =
            object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(
                    parent: AdapterView<*>?,
                    view: View?,
                    position: Int,
                    id: Long,
                ) {
                    updateCustomVisibility(position)
                }

                override fun onNothingSelected(parent: AdapterView<*>?) = Unit
            }
    }

    fun read(): Int = WidthPreset.entries[preset.selectedItemPosition].percent ?: customWidth.number("Overlay width")

    private fun updateCustomVisibility(position: Int) {
        customRow.visibility = if (position == WidthPreset.CUSTOM.ordinal) View.VISIBLE else View.GONE
    }

    private enum class WidthPreset(
        val title: String,
        val percent: Int?,
    ) {
        SMALL("Small", SMALL_OVERLAY_WIDTH_PERCENT),
        MEDIUM("Medium", DEFAULT_OVERLAY_WIDTH_PERCENT),
        LARGE("Large", LARGE_OVERLAY_WIDTH_PERCENT),
        CUSTOM("Custom", null),
        ;

        val label: String
            get() = percent?.let { "$title ($it%)" } ?: title
    }
}

internal fun EditText.number(name: String): Int {
    val value = text.toString().toIntOrNull()
    return requireNotNull(value) { "$name must be a whole number." }
}

internal fun LinearLayout.numberField(
    title: String,
    value: Int,
): EditText = field(title, value.toString(), InputType.TYPE_CLASS_NUMBER)
