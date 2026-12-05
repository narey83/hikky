package lan.cctv.overlay

import android.content.Intent
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicBoolean

class SettingsOnboardingTest {
    @Test
    fun setupShowsTheDeviceShortcutAndRoutesToRecorderSetup() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val device = UiDevice.getInstance(instrumentation)
        val activity =
            instrumentation.startActivitySync(
                Intent(context, SettingsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        val openedRecorder = AtomicBoolean()
        try {
            instrumentation.runOnMainSync { activity.showSetup { openedRecorder.set(true) } }
            val shortcut = context.getString(R.string.settings_setup_shortcut, context.getString(context.shortcutLabel()))
            assertTrue(device.wait(Until.hasObject(By.text(shortcut)), WAIT_MS))
            val recorder = By.text(context.getString(R.string.settings_setup_recorder))
            val button = checkNotNull(device.wait(Until.findObject(recorder), WAIT_MS))
            button.click()
            instrumentation.waitForIdleSync()
            assertTrue(openedRecorder.get())
        } finally {
            instrumentation.runOnMainSync { activity.finish() }
        }
    }

    private companion object {
        const val WAIT_MS = 5_000L
    }
}
