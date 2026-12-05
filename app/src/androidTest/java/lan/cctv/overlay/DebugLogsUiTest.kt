package lan.cctv.overlay

import android.content.Intent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DebugLogsUiTest {
    @Test
    fun dpadErrorFilterShowsOnlyErrors() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val device = UiDevice.getInstance(instrumentation)
        val context = instrumentation.targetContext
        HikkyLog.debug("CctvLogTest", DEBUG_MARKER)
        HikkyLog.error("CctvLogTest", ERROR_MARKER)
        val activity =
            instrumentation.startActivitySync(
                Intent(context, DebugLogsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        try {
            val all = By.text("All").focused(true)
            if (!device.hasObject(all)) device.pressDPadDown()
            assertTrue(device.wait(Until.hasObject(all), FOCUS_TIMEOUT_MS))
            assertTrue(device.wait(Until.hasObject(By.textContains(DEBUG_MARKER)), FOCUS_TIMEOUT_MS))
            listOf("Debug", "Warnings", "Errors").forEach { label ->
                device.pressDPadRight()
                assertTrue(device.wait(Until.hasObject(By.text(label).focused(true)), FOCUS_TIMEOUT_MS))
            }
            device.pressDPadCenter()
            assertTrue(device.wait(Until.gone(By.textContains(DEBUG_MARKER)), FOCUS_TIMEOUT_MS))
            assertFalse(device.hasObject(By.textContains(DEBUG_MARKER)))
            assertTrue(device.hasObject(By.textContains(ERROR_MARKER)))
        } finally {
            instrumentation.runOnMainSync(activity::finish)
        }
    }

    private companion object {
        const val DEBUG_MARKER = "event=fixture_debug_log"
        const val ERROR_MARKER = "event=fixture_error_log"
        const val FOCUS_TIMEOUT_MS = 5_000L
    }
}
