package lan.cctv.overlay

import android.content.Intent
import android.os.SystemClock
import android.provider.Settings
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OverlayPageCycleIntegrationTest {
    @Test
    fun cyclesPassiveGridAndPausesDuringInteractiveControls() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val args = InstrumentationRegistry.getArguments()
        assumeTrue("Requires a disposable test emulator profile", args.getString("cycleFixture") == "true")
        val context = instrumentation.targetContext
        assumeTrue("Overlay permission is required", Settings.canDrawOverlays(context))
        val store = CameraConfigStore(context)
        val previous = store.load()
        val device = UiDevice.getInstance(instrumentation)
        val activity =
            instrumentation.startActivitySync(
                Intent(context, SettingsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )

        fun command(action: String) = instrumentation.runOnMainSync { OverlayService.command(activity, action) }

        try {
            command(OverlayService.HIDE)
            store.save(
                OverlayConfig(
                    cameras = listOf(fixtureCamera("Front"), fixtureCamera("Back")),
                    grid = OverlayGrid.ONE,
                    reconnect = false,
                    pageCycleInterval = PageCycleInterval.TEN_SECONDS,
                ),
            )
            val before = cycleEvents().size
            command(OverlayService.EXPAND)
            awaitCycles(before + 1)
            assertTrue(cycleEvents().last().message.endsWith("page=2"))

            command(OverlayService.INTERACT)
            assertTrue(device.wait(Until.hasObject(By.text("Camera page 2 of 2")), WAIT_MS))
            SystemClock.sleep(WAIT_MS)
            assertEquals(before + 1, cycleEvents().size)

            device.pressBack()
            awaitCycles(before + 2)
            assertTrue(cycleEvents().last().message.endsWith("page=1"))
        } finally {
            command(OverlayService.HIDE)
            store.save(previous)
            instrumentation.runOnMainSync { activity.finish() }
        }
    }

    private fun awaitCycles(count: Int) {
        val deadline = SystemClock.elapsedRealtime() + WAIT_MS
        while (cycleEvents().size < count && SystemClock.elapsedRealtime() < deadline) {
            SystemClock.sleep(POLL_MS)
        }
        assertEquals(count, cycleEvents().size)
    }

    private fun cycleEvents(): List<HikkyLogEntry> = HikkyLog.snapshot().filter { it.message.startsWith("event=camera_page_cycled ") }

    private fun fixtureCamera(name: String): CameraConfig = CameraConfig(name, "rtsp://127.0.0.1/$name", "")

    private companion object {
        const val WAIT_MS = 13_000L
        const val POLL_MS = 100L
    }
}
