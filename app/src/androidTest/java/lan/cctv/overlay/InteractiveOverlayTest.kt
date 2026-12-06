package lan.cctv.overlay

import android.content.Intent
import android.os.ParcelFileDescriptor
import android.provider.Settings
import android.view.View
import android.view.WindowManager
import android.widget.Button
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.regex.Pattern

@RunWith(AndroidJUnit4::class)
class InteractiveOverlayTest {
    @Test
    fun fullscreenGetsDpadFocusAndBackReturnsItToTheActivity() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        assumeTrue("Overlay permission is required for window integration", Settings.canDrawOverlays(context))
        val device = UiDevice.getInstance(instrumentation)
        val activity =
            instrumentation.startActivitySync(
                Intent(context, SettingsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )

        try {
            instrumentation.runOnMainSync { OverlayService.command(activity, OverlayService.INTERACT) }
            val selectorTitle = Pattern.compile("Grid|Camera page \\d+ of \\d+", Pattern.CASE_INSENSITIVE)
            val names = By.text(selectorTitle)
            assertTrue("Expected camera controls to appear", device.wait(Until.hasObject(names), TIMEOUT_MS))
            val focused = By.text(selectorTitle).focused(true).selected(true)
            assertTrue("Expected the controls to take D-pad focus", device.wait(Until.hasObject(focused), TIMEOUT_MS))
            assertTrue("Expected idle controls to disappear", device.wait(Until.gone(names), TIMEOUT_MS))
            device.pressDPadCenter()
            assertTrue("Expected OK to restore the previous focus", device.wait(Until.hasObject(focused), TIMEOUT_MS))
            assertTrue("Geek view stays out of fullscreen controls", !device.hasObject(By.text("Geek view")))
            device.pressBack()
            assertTrue("Expected fullscreen controls to close", device.wait(Until.gone(names), TIMEOUT_MS))
            val shell = instrumentation.uiAutomation.executeShellCommand("dumpsys window windows")
            val windows = ParcelFileDescriptor.AutoCloseInputStream(shell).bufferedReader().use { it.readText() }
            val window = windows.substringAfter("CCTV Camera Overlay}:").substringBefore("Requested w=")
            val flags =
                Regex("fl=#([0-9a-fA-F]+)")
                    .find(window)
                    ?.groupValues
                    ?.get(1)
                    ?.toLongOrNull(16)
            val passive = flags != null && flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE.toLong() != 0L
            assertTrue("Expected the passive CCTV window", window.contains("NOT_FOCUSABLE") || passive)
            instrumentation.runOnMainSync {
                val root = activity.window.decorView
                for (title in listOf("System & Diagnostics", "Advanced diagnostics and backup", "Geek view")) {
                    val matches = ArrayList<View>()
                    root.findViewsWithText(matches, title, View.FIND_VIEWS_WITH_TEXT)
                    val button = matches.filterIsInstance<Button>().single { it.text.toString() == title && it.isShown }
                    assertTrue("Expected $title to open", button.performClick())
                }
            }
            val diagnostics = By.textStartsWith("Geek view · App CPU")
            assertTrue("Expected fullscreen diagnostics", device.wait(Until.hasObject(diagnostics), TIMEOUT_MS))
            device.pressBack()
            assertTrue("Expected Back to close diagnostics", device.wait(Until.gone(diagnostics), TIMEOUT_MS))
        } finally {
            instrumentation.runOnMainSync {
                OverlayService.command(activity, OverlayService.HIDE)
                activity.finish()
            }
        }
    }

    private companion object {
        const val TIMEOUT_MS = 7_000L
    }
}
