package lan.cctv.overlay

import android.content.Intent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

@RunWith(AndroidJUnit4::class)
class CameraPageControlsTest {
    @Test
    fun dpadCanPageAndSelectTheLastCamera() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val device = UiDevice.getInstance(instrumentation)
        val activity =
            instrumentation.startActivitySync(
                Intent(context, SettingsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        val cameras =
            List(17) { index ->
                CameraConfig(name = "Fixture camera ${index + 1}", mainUrl = "rtsp://fixture.invalid/${index + 1}", subUrl = "")
            }
        val selection = AtomicReference<Int?>()
        val settingsOpened = AtomicBoolean()
        val exited = AtomicBoolean()

        fun show(
            pageIndex: Int,
            selectedIndex: Int? = null,
        ) {
            val controls =
                OverlayCameraPage(
                    cameras.withIndex().toList(),
                    CameraPage(cameras.size, 4, pageIndex),
                    selectedIndex,
                    null,
                    emptyList(),
                )
            activity.setContentView(
                OverlayRemoteControls(
                    activity,
                    controls,
                    OverlayRemoteActions(
                        onSelection = selection::set,
                        onPage = { show(it) },
                        onReturn = { exited.set(true) },
                        onSettings = { settingsOpened.set(true) },
                    ),
                ),
            )
        }

        try {
            instrumentation.runOnMainSync { show(3) }
            assertTrue(device.wait(Until.hasObject(By.text("Camera page 4 of 5").enabled(false)), 5_000))
            assertTrue(device.wait(Until.hasObject(By.textStartsWith("Cameras").focused(true)), 5_000))
            device.pressDPadLeft()
            assertTrue(device.hasObject(By.textStartsWith("Cameras").focused(true)))
            assertTrue(device.findObjects(By.text("Hide")).isEmpty())
            assertTrue(device.findObjects(By.textStartsWith("Fixture camera ")).isEmpty())
            device.pressDPadUp()
            assertTrue(device.wait(Until.hasObject(By.text("Fixture camera 13").focused(true)), 5_000))
            assertEquals(4, device.findObjects(By.textStartsWith("Fixture camera ")).size)
            repeat(4) { device.pressDPadDown() }
            repeat(2) { device.pressDPadRight() }
            assertTrue(device.wait(Until.hasObject(By.text("Next camera page").focused(true)), 5_000))
            device.pressDPadCenter()
            assertTrue(device.wait(Until.hasObject(By.text("Camera page 5 of 5").enabled(false)), 5_000))
            assertTrue(device.wait(Until.hasObject(By.textStartsWith("Cameras").focused(true)), 5_000))
            device.pressDPadCenter()
            assertTrue(device.wait(Until.hasObject(By.text("Fixture camera 17").focused(true)), 5_000))
            assertEquals(1, device.findObjects(By.textStartsWith("Fixture camera ")).size)
            device.pressDPadCenter()
            instrumentation.waitForIdleSync()
            assertEquals(16, selection.get())
            repeat(2) { device.pressDPadRight() }
            assertTrue(device.wait(Until.hasObject(By.text("Settings").focused(true)), 5_000))
            device.pressDPadCenter()
            instrumentation.waitForIdleSync()
            assertTrue(settingsOpened.get())
            device.pressDPadRight()
            assertTrue(device.wait(Until.hasObject(By.text("Exit").focused(true)), 5_000))
            device.pressDPadCenter()
            instrumentation.waitForIdleSync()
            assertTrue(exited.get())

            instrumentation.runOnMainSync { show(4, selectedIndex = 16) }
            assertTrue(device.wait(Until.hasObject(By.text("Camera page 5 of 5").enabled(true)), 5_000))
            device.pressDPadLeft()
            assertTrue(device.wait(Until.hasObject(By.text("Camera page 5 of 5").focused(true)), 5_000))
            device.pressDPadCenter()
            instrumentation.waitForIdleSync()
            assertEquals(null, selection.get())
        } finally {
            instrumentation.runOnMainSync { activity.finish() }
        }
    }
}
