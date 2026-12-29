package lan.cctv.overlay

import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.ViewGroup
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.regex.Pattern

@RunWith(AndroidJUnit4::class)
class SettingsRemoteSmokeTest {
    @Test
    fun dpadNavigatesOverlayControls() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val device = UiDevice.getInstance(instrumentation)
        val context = instrumentation.targetContext
        val launch =
            Intent(context, SettingsActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        try {
            context.startActivity(launch)

            val showLabel = Pattern.compile("Show overlay", Pattern.CASE_INSENSITIVE)
            assertTrue(device.wait(Until.hasObject(By.text(showLabel)), FOCUS_TIMEOUT_MS))
            assertFocused(device, "Live Controls")
            assertTrue(device.pressDPadRight())
            assertFocused(device, "Show overlay")
            assertTrue(device.pressDPadDown())
            assertFocused(device, "Hide overlay")
            assertTrue(device.pressDPadDown())
            assertFocused(device, "Fullscreen CCTV")
            for (label in listOf("Expand overlay", "Next camera", "Move overlay to next corner", "More controls")) {
                assertTrue("Unexpected live control: $label", !device.hasObject(By.text(label)))
            }
            assertTrue(device.pressDPadUp())
            assertFocused(device, "Hide overlay")
            assertTrue(device.pressDPadLeft())
            assertFocused(device, "Live Controls")
            repeat(5) { assertTrue(device.pressDPadDown()) }
            assertFocused(device, "About Hikky")
            assertTrue(device.wait(Until.hasObject(By.text("John Narey")), FOCUS_TIMEOUT_MS))
            assertTrue(device.hasObject(By.text("https://github.com/narey83/hikky")))
            val version = context.packageManager.getPackageInfo(context.packageName, 0).versionName
            assertTrue(device.findObjects(By.text("v$version")).size == 2)
            assertTrue(device.pressDPadRight())
            assertFocused(device, "Privacy policy")
            assertTrue(device.pressDPadCenter())
            assertTrue(device.wait(Until.hasObject(By.textContains("Camera and recorder data")), FOCUS_TIMEOUT_MS))
            device.pressBack()
        } finally {
            device.pressBack()
        }
    }

    @Test
    fun menuWindowLetsTheUnderlyingAppRemainVisible() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val activity =
            instrumentation.startActivitySync(
                Intent(instrumentation.targetContext, SettingsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        try {
            instrumentation.runOnMainSync {
                val attrs = activity.obtainStyledAttributes(intArrayOf(android.R.attr.windowIsTranslucent))
                try {
                    assertTrue(attrs.getBoolean(0, false))
                } finally {
                    attrs.recycle()
                }
                val content = activity.findViewById<ViewGroup>(android.R.id.content).getChildAt(0)
                val surface = content.background as ColorDrawable
                assertTrue(Color.alpha(surface.color) < Color.alpha(Color.BLACK))
            }
        } finally {
            instrumentation.runOnMainSync { activity.finish() }
        }
    }

    private fun assertFocused(
        device: UiDevice,
        label: String,
    ) {
        val selector = By.text(Pattern.compile(Pattern.quote(label), Pattern.CASE_INSENSITIVE)).focused(true)
        assertTrue("Expected D-pad focus on $label", device.wait(Until.hasObject(selector), FOCUS_TIMEOUT_MS))
    }

    private companion object {
        const val FOCUS_TIMEOUT_MS = 5_000L
    }
}
