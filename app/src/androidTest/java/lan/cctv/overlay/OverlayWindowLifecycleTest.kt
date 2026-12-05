package lan.cctv.overlay

import android.app.Instrumentation
import android.content.Intent
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.provider.Settings
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OverlayWindowLifecycleTest {
    @Test
    fun repeatedShowAndResizeKeepASingleWindowAndHideRemovesIt() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        assumeTrue("Overlay permission is required for window integration", Settings.canDrawOverlays(context))
        val activity =
            instrumentation.startActivitySync(
                Intent(context, SettingsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )

        fun command(action: String) = instrumentation.runOnMainSync { OverlayService.command(activity, action) }

        try {
            command(OverlayService.SHOW)
            expectWindows(instrumentation, 1)
            command(OverlayService.SHOW)
            command(OverlayService.MOVE)
            command(OverlayService.EXPAND)
            command(OverlayService.RESTORE)
            instrumentation.waitForIdleSync()
            expectWindows(instrumentation, 1)
            command(OverlayService.HIDE)
            expectWindows(instrumentation, 0)
            command(OverlayService.SHOW)
            expectWindows(instrumentation, 1)
        } finally {
            command(OverlayService.HIDE)
            instrumentation.runOnMainSync { activity.finish() }
        }
    }

    @Test
    fun suspendsWindowAndRestoresItAfterEmulatorStandby() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val optIn = InstrumentationRegistry.getArguments().getString("emulatorStandbyFixture") == "true"
        val emulator =
            android.os.Build.FINGERPRINT
                .contains("generic") ||
                android.os.Build.HARDWARE
                    .contains("ranchu")
        assumeTrue("This test powers the Android TV emulator display off and on", optIn && emulator)
        val context = instrumentation.targetContext
        assumeTrue(Settings.canDrawOverlays(context) && CameraConfigStore(context).load().standbySuspension)
        val activity =
            instrumentation.startActivitySync(
                Intent(context, SettingsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        val remote = UiDevice.getInstance(instrumentation)
        try {
            instrumentation.runOnMainSync { OverlayService.command(activity, OverlayService.SHOW) }
            expectWindows(instrumentation, 1)
            remote.sleep()
            expectWindows(instrumentation, 0)
            remote.wakeUp()
            expectWindows(instrumentation, 1)
        } finally {
            remote.wakeUp()
            instrumentation.runOnMainSync {
                OverlayService.command(activity, OverlayService.HIDE)
                activity.finish()
            }
        }
    }

    private fun windowCount(instrumentation: Instrumentation): Int {
        val shell = instrumentation.uiAutomation.executeShellCommand("dumpsys window windows")
        return ParcelFileDescriptor.AutoCloseInputStream(shell).bufferedReader().useLines { lines ->
            lines.count { it.trim().startsWith("Window #") && it.contains("CCTV Camera Overlay}") }
        }
    }

    private fun expectWindows(
        instrumentation: Instrumentation,
        expected: Int,
    ) {
        val deadline = SystemClock.elapsedRealtime() + TIMEOUT_MS
        var count: Int
        do {
            count = windowCount(instrumentation)
            if (count == expected) return
            assertTrue("Expected at most one Hikky window, observed $count", count <= 1)
            SystemClock.sleep(POLL_MS)
        } while (SystemClock.elapsedRealtime() < deadline)
        assertTrue("Expected $expected Hikky windows, observed $count", count == expected)
    }

    private companion object {
        const val TIMEOUT_MS = 7_000L
        const val POLL_MS = 150L
    }
}
