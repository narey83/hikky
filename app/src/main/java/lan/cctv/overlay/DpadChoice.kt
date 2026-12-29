package lan.cctv.overlay

import android.content.Context
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView

internal class DpadChoice(
    context: Context,
    val title: String,
    private val choices: List<String>,
    selected: Int,
) : LinearLayout(context) {
    private val value = TextView(context)
    var selectedIndex = selected
        private set
    var onSelectionChanged: (() -> Unit)? = null

    init {
        background = context.getDrawable(R.drawable.settings_action)
        isFocusable = true
        isClickable = true
        gravity = Gravity.CENTER_VERTICAL
        minimumHeight = dp(ROW_HEIGHT_DP)
        setPadding(dp(ROW_PADDING_DP), 0, dp(ROW_PADDING_DP), 0)
        addView(
            TextView(context).apply {
                text = title
                style(R.color.settings_text)
            },
            LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f),
        )
        addView(
            value.apply {
                gravity = Gravity.END
                style(R.color.settings_text)
            },
            LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT),
        )
        setOnClickListener { step(1) }
        updateValue()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val direction =
            when (event.keyCode) {
                KeyEvent.KEYCODE_DPAD_LEFT -> -1
                KeyEvent.KEYCODE_DPAD_RIGHT -> 1
                else -> return super.dispatchKeyEvent(event)
            }
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) step(direction)
        return true
    }

    private fun step(direction: Int) {
        selectedIndex = (selectedIndex + direction + choices.size) % choices.size
        updateValue()
        onSelectionChanged?.invoke()
    }

    private fun updateValue() {
        val label = choices[selectedIndex]
        value.text = context.getString(R.string.settings_choice_arrows, label)
        contentDescription = context.getString(R.string.settings_choice_description, title, label)
    }

    private fun TextView.style(color: Int) {
        setTextColor(context.getColor(color))
        textSize = ROW_TEXT_SP
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private companion object {
        const val ROW_HEIGHT_DP = 42
        const val ROW_PADDING_DP = 14
        const val ROW_TEXT_SP = 16f
    }
}

internal fun LinearLayout.dpadChoice(
    label: String,
    choices: List<String>,
    selected: Int,
): DpadChoice =
    DpadChoice(context, label, choices, selected).apply {
        val gap = (CHOICE_GAP_DP * resources.displayMetrics.density).toInt()
        this@dpadChoice.addView(
            this,
            LinearLayout
                .LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                ).apply { bottomMargin = gap },
        )
    }

internal fun LinearLayout.dpadToggle(
    label: String,
    enabled: Boolean,
): DpadChoice =
    dpadChoice(
        label,
        listOf(context.getString(R.string.settings_choice_off), context.getString(R.string.settings_choice_on)),
        if (enabled) 1 else 0,
    )

internal val DpadChoice.isOn: Boolean
    get() = selectedIndex == 1

private const val CHOICE_GAP_DP = 4
