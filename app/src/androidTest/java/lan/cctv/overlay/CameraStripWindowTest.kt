package lan.cctv.overlay

import android.app.UiAutomation
import android.content.Intent
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.provider.Settings
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.fail
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CameraStripWindowTest {
    @Test
    fun twoRowsMeetTheTopAndBottomDisplayEdges() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        assumeTrue(InstrumentationRegistry.getArguments().getString("cameraStripFixture") == "true")
        assumeTrue(Settings.canDrawOverlays(context))
        val automation = instrumentation.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES)
        val store = CameraConfigStore(context)
        val original = store.load()
        assumeTrue(original.cameras.count(CameraConfig::enabled) >= 3)
        assumeTrue(StreamAllocation.forDevice().cameraStripPageSize(original.cameras.size) >= 3)
        val activity =
            instrumentation.startActivitySync(
                Intent(context, SettingsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        val strip = original.copy(cameraStrip = CameraStrip.TWO, keepTextClear = false, keepBottomClear = false)
        try {
            store.save(strip.copy(position = OverlayPosition.TOP_LEFT))
            instrumentation.runOnMainSync { OverlayService.command(activity, OverlayService.RELOAD) }
            expectEdge(automation, top = true)

            store.save(strip.copy(position = OverlayPosition.BOTTOM_LEFT))
            instrumentation.runOnMainSync { OverlayService.command(activity, OverlayService.RELOAD) }
            expectEdge(automation, top = false)
        } finally {
            store.save(original)
            instrumentation.runOnMainSync {
                OverlayService.command(activity, OverlayService.HIDE)
                activity.finish()
            }
        }
    }

    private fun expectEdge(
        automation: UiAutomation,
        top: Boolean,
    ) {
        val deadline = SystemClock.elapsedRealtime() + TIMEOUT_MS
        do {
            val shell = automation.executeShellCommand("dumpsys window windows")
            val window =
                ParcelFileDescriptor.AutoCloseInputStream(shell).bufferedReader().useLines { lines ->
                    lines.dropWhile { !it.contains("CCTV Camera Overlay}:") }.take(22).joinToString("\n")
                }
            val frame =
                FRAME
                    .find(window)
                    ?.groupValues
                    ?.drop(1)
                    ?.map(String::toInt)
            val bottom =
                DISPLAY
                    .find(window)
                    ?.groupValues
                    ?.get(1)
                    ?.toInt()
            if (frame != null && bottom != null) {
                val onEdge = if (top) frame[1] == 0 else frame[3] == bottom
                val expectedHeight = (frame[2] - frame[0]) * 9 / 16
                val actualHeight = frame[3] - frame[1]
                if (onEdge && kotlin.math.abs(actualHeight - expectedHeight) <= 2) return
            }
            SystemClock.sleep(POLL_MS)
        } while (SystemClock.elapsedRealtime() < deadline)
        fail("Expected a two-row strip flush against the ${if (top) "top" else "bottom"} edge")
    }

    private companion object {
        val FRAME = Regex("""mFrame=\[(\d+),(\d+)]\[(\d+),(\d+)]""")
        val DISPLAY = Regex("""display=\[0,0]\[\d+,(\d+)]""")
        const val TIMEOUT_MS = 7_000L
        const val POLL_MS = 150L
    }
}
