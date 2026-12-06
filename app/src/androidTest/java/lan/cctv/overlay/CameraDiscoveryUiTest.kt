package lan.cctv.overlay

import android.content.Intent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.net.InetAddress
import java.net.ServerSocket
import kotlin.concurrent.thread

@RunWith(AndroidJUnit4::class)
class CameraDiscoveryUiTest {
    @Test
    fun settingsShowsConfirmedStreamsAndKeepsAutomaticRecoveryOffWithoutRecorderProof() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val device = UiDevice.getInstance(instrumentation)
        ServerSocket(0, SERVER_BACKLOG, InetAddress.getByName(FIXTURE_HOST)).use { server ->
            val responder = thread(isDaemon = true) { serveProbes(server) }
            val launch =
                Intent(instrumentation.targetContext, SettingsActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            val activity = instrumentation.startActivitySync(launch)
            try {
                instrumentation.runOnMainSync {
                    val root = activity.findViewById<View>(android.R.id.content)
                    val views = root.descendants().filterIsInstance<TextView>().toList()

                    fun setField(
                        label: String,
                        value: String,
                    ) {
                        val id = views.first { it.text == label }.labelFor
                        activity.findViewById<EditText>(id).setText(value)
                    }
                    views.filterIsInstance<Button>().first { it.text == "Cameras & Recorder" }.performClick()
                    val hostField = views.first { it.text == "NVR hostname or IPv4 address" }
                    assertTrue("Manual endpoint starts tucked away", !hostField.isShown)
                    views.filterIsInstance<Button>().first { it.text == "Advanced recorder settings" }.performClick()
                    assertTrue("Manual endpoint is available under Advanced", hostField.isShown)
                    setField("NVR hostname or IPv4 address", FIXTURE_HOST)
                    setField("RTSP port", server.localPort.toString())
                    views.filterIsInstance<Button>().first { it.text == "Discover Hikvision streams" }.performClick()
                }
                assertTrue(device.wait(Until.hasObject(By.textStartsWith("Discover streams on")), UI_TIMEOUT))
                val followLabel = By.text("Follow this recorder if its IP changes")
                if (!device.hasObject(followLabel)) {
                    val scroll = device.findObjects(By.scrollable(true)).first { it.hasObject(By.text("Username")) }
                    scroll.scrollUntil(Direction.DOWN, Until.findObject(followLabel))
                }
                val follow = device.wait(Until.findObject(followLabel), UI_TIMEOUT)
                checkNotNull(follow) { "Expected the opt-in checkbox." }
                assertTrue(!follow.isChecked)
                follow.click()
                val discover =
                    device.wait(
                        Until.findObject(
                            By.text(
                                java.util.regex.Pattern
                                    .compile("Discover", java.util.regex.Pattern.CASE_INSENSITIVE),
                            ),
                        ),
                        UI_TIMEOUT,
                    )
                checkNotNull(discover) { "Expected the discovery credentials dialog." }.click()
                assertTrue(device.wait(Until.hasObject(By.text("1 camera discovered")), UI_TIMEOUT))
                assertTrue(device.wait(Until.hasObject(By.textContains("Camera 1")), UI_TIMEOUT))
                assertTrue(device.wait(Until.hasObject(By.textContains("Recorder’s combined view")), UI_TIMEOUT))
                assertTrue(device.wait(Until.hasObject(By.textContains("IP recovery needs a recorder identity")), UI_TIMEOUT))
            } finally {
                device.pressBack()
                instrumentation.runOnMainSync { activity.finish() }
                device.waitForIdle()
                server.close()
                responder.join(UI_TIMEOUT)
            }
        }
    }

    private fun serveProbes(server: ServerSocket) {
        try {
            repeat(EXPECTED_PROBES) {
                server.accept().use { socket ->
                    socket.soTimeout = SOCKET_TIMEOUT
                    val reader = socket.getInputStream().bufferedReader()
                    val request = reader.readLine().orEmpty()
                    while (!reader.readLine().isNullOrEmpty()) Unit
                    val hasVideo = request.contains("/101 ") || request.contains("/102 ") || request.contains("/001 ")
                    val result = if (hasVideo) "200 OK" else "404 Not Found"
                    val body = if (hasVideo) "m=video 0 RTP/AVP 96\r\n" else ""
                    val response = "RTSP/1.0 $result\r\nCSeq: 1\r\nContent-Length: ${body.length}\r\n\r\n$body"
                    socket.getOutputStream().write(response.toByteArray())
                }
            }
        } catch (error: java.net.SocketException) {
            if (!server.isClosed) throw error
        }
    }

    private fun View.descendants(): Sequence<View> =
        sequence {
            yield(this@descendants)
            if (this@descendants is ViewGroup) {
                for (index in 0 until childCount) yieldAll(getChildAt(index).descendants())
            }
        }

    private companion object {
        const val FIXTURE_HOST = "127.0.0.1"
        const val UI_TIMEOUT = 8_000L
        const val SOCKET_TIMEOUT = 2_000
        const val SERVER_BACKLOG = 8
        const val EXPECTED_PROBES = 9
    }
}
