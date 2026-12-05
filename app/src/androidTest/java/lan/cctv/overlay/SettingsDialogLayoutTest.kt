package lan.cctv.overlay

import android.app.AlertDialog
import android.content.Intent
import android.graphics.Rect
import android.widget.ScrollView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SettingsDialogLayoutTest {
    @Test
    fun longFormScrollsWhileBothActionsFitInTheWindow() {
        val inst = InstrumentationRegistry.getInstrumentation()
        val activity =
            inst.startActivitySync(
                Intent(inst.targetContext, SettingsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        var dialog: AlertDialog? = null
        lateinit var form: ScrollView
        try {
            inst.runOnMainSync {
                val fields = settingsColumn(activity)
                repeat(FIELD_COUNT) { fields.field("Field ${it + 1}", "") }
                form =
                    fields.scrollInDialog().also {
                        dialog =
                            AlertDialog
                                .Builder(activity)
                                .setTitle("Recorder setup")
                                .setView(it)
                                .setNegativeButton("Cancel", null)
                                .setPositiveButton("Discover", null)
                                .show()
                    }
            }
            inst.waitForIdleSync()
            inst.runOnMainSync {
                assertTrue(form.canScrollVertically(1))
                for (action in listOf(AlertDialog.BUTTON_POSITIVE, AlertDialog.BUTTON_NEGATIVE)) {
                    val button = checkNotNull(dialog).getButton(action)
                    val visible = Rect()
                    assertTrue(button.getGlobalVisibleRect(visible))
                    assertEquals(button.height, visible.height())
                    assertEquals(button.width, visible.width())
                }
            }
        } finally {
            inst.runOnMainSync {
                dialog?.dismiss()
                activity.finish()
            }
        }
    }

    private companion object {
        const val FIELD_COUNT = 18
    }
}
