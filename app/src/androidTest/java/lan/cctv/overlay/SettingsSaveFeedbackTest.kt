package lan.cctv.overlay

import android.content.Intent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SettingsSaveFeedbackTest {
    @Test
    fun appliesDirectionalChangeImmediatelyAndConfirmsWithoutASaveButton() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val store = CameraConfigStore(context)
        val previous = store.load()
        val activity =
            instrumentation.startActivitySync(
                Intent(context, SettingsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        val device = UiDevice.getInstance(instrumentation)
        try {
            assertTrue(device.pressDPadDown())
            assertTrue(device.pressDPadDown())
            val title = context.getString(R.string.keep_bottom_clear)
            assertTrue(device.wait(Until.hasObject(By.descStartsWith(title)), 3_000))
            instrumentation.runOnMainSync {
                val root = activity.findViewById<View>(android.R.id.content)
                val buttons = root.descendants().filterIsInstance<Button>().toList()
                val choice = root.descendants().filterIsInstance<DpadChoice>().single { it.title == title }
                assertTrue(choice.requestFocus())
                assertFalse(buttons.any { it.text == "Save settings" })
            }
            assertTrue(device.pressDPadRight())
            instrumentation.waitForIdleSync()
            assertEquals(previous.copy(keepBottomClear = !previous.keepBottomClear), store.load())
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
