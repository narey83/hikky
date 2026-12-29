package lan.cctv.overlay

import android.text.InputType
import android.widget.EditText
import android.widget.LinearLayout

internal fun EditText.number(name: String): Int {
    val value = text.toString().toIntOrNull()
    return requireNotNull(value) { "$name must be a whole number." }
}

internal fun LinearLayout.numberField(
    title: String,
    value: Int,
): EditText = field(title, value.toString(), InputType.TYPE_CLASS_NUMBER)
