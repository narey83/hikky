package lan.cctv.overlay

import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.AdapterView
import android.widget.EditText
import android.widget.Spinner

internal fun EditText.applyWhenEditingEnds(apply: () -> Unit) {
    imeOptions = EditorInfo.IME_ACTION_DONE
    setOnFocusChangeListener { _, focused -> if (!focused) apply() }
    setOnEditorActionListener { _, action, _ ->
        if (action == EditorInfo.IME_ACTION_DONE) apply()
        false
    }
}

internal fun Spinner.applyWhenSelected(apply: () -> Unit) {
    var previous = selectedItemPosition
    onItemSelectedListener =
        object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(
                parent: AdapterView<*>?,
                view: View?,
                position: Int,
                id: Long,
            ) {
                if (previous != position) {
                    previous = position
                    apply()
                }
            }

            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
        }
}
