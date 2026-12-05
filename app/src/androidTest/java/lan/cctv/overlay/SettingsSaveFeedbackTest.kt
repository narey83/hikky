package lan.cctv.overlay

import android.content.Intent
import android.graphics.Rect
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SettingsSaveFeedbackTest {
    @Test
    fun confirmsAfterSavingAChangedValue() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val store = CameraConfigStore(context)
        val previous = store.load()
        val opacity = if (previous.opacityPercent == 80) 90 else 80
        val activity =
            instrumentation.startActivitySync(
                Intent(context, SettingsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        val device = UiDevice.getInstance(instrumentation)
        lateinit var save: Button
        try {
            instrumentation.runOnMainSync {
                val root = activity.findViewById<View>(android.R.id.content)
                val buttons = root.descendants().filterIsInstance<Button>().toList()
                buttons.single { it.text == "Overlay Appearance" }.performClick()
                val caption = root.descendants().filterIsInstance<TextView>().single { it.text == "Overlay opacity percent" }
                activity.findViewById<EditText>(caption.labelFor).setText(opacity.toString())
                assertEquals(previous, store.load())
                save = buttons.single { it.text == "Save settings" && it.isShown }
            }
            instrumentation.waitForIdleSync()
            instrumentation.runOnMainSync {
                save.requestRectangleOnScreen(Rect(0, 0, save.width, save.height), true)
                save.performClick()
            }
            assertEquals(opacity, store.load().opacityPercent)
            assertTrue(device.wait(Until.hasObject(By.text("Settings saved")), 3_000))
        } finally {
            instrumentation.runOnMainSync {
                OverlayService.command(activity, OverlayService.HIDE)
                store.replaceIfCurrent(store.load(), previous)
                activity.finish()
            }
        }
    }

    private fun View.descendants(): Sequence<View> =
        sequence {
            yield(this@descendants)
            if (this@descendants is ViewGroup) {
                for (index in 0 until childCount) yieldAll(getChildAt(index).descendants())
            }
        }
}
