package lan.cctv.overlay

import android.content.Intent
import android.os.SystemClock
import android.view.SurfaceView
import android.view.TextureView
import android.view.View
import android.widget.LinearLayout
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
class RtspFixtureTest {
    @Test
    fun discoversAndRendersTwoHevcStreams() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val args = InstrumentationRegistry.getArguments()
        val port = args.getString("rtspFixturePort")?.toIntOrNull()
        assumeTrue("RTSP fixture not supplied", port != null)
        val cameras = HikvisionDiscovery.discover("127.0.0.1", requireNotNull(port), "", "", channelIds = listOf(1, 2))
        assertEquals(2, cameras.size)
        assertTrue(cameras.all { it.subUrl.isNotEmpty() })
        val selected = if (args.getString("single") == "true") cameras.take(1) else cameras
        val decoder = if (args.getString("software") == "true") VlcDecodeMode.SOFTWARE else VlcDecodeMode.BUFFERED_HARDWARE
        val context = instrumentation.targetContext
        val activity =
            instrumentation.startActivitySync(
                Intent(context, SettingsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        val live = CountDownLatch(selected.size)
        val maxOutputFps = args.getString("fps")?.toIntOrNull()
        val players = mutableListOf<VlcCameraPlayback>()
        try {
            instrumentation.runOnMainSync {
                val layout = LinearLayout(activity)
                activity.setContentView(layout)
                selected.forEach { camera ->
                    val useSurface = args.getString("surface") == "true"
                    val view: View = if (useSurface) SurfaceView(activity) else TextureView(activity)
                    layout.addView(view, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f))
                    val request =
                        PlaybackRequest(
                            camera.subUrl,
                            timeoutMs = STARTUP_TIMEOUT_MS,
                            presentation = PlaybackPresentation(maxOutputFps = maxOutputFps),
                        )
                    var displayed = false
                    val status: (PlaybackStatus) -> Unit = {
                        if (it == PlaybackStatus.LIVE && !displayed) {
                            displayed = true
                            live.countDown()
                        }
                    }
                    val player =
                        when (view) {
                            is SurfaceView ->
                                VlcCameraPlayback(
                                    context = activity,
                                    surfaceView = view,
                                    request = request,
                                    decodeMode = decoder,
                                    onStatus = status,
                                )
                            else ->
                                VlcCameraPlayback(
                                    context = activity,
                                    textureView = view as TextureView,
                                    request = request,
                                    decodeMode = decoder,
                                    onStatus = status,
                                )
                        }
                    players.add(player)
                    player.start()
                }
            }
            assertTrue("Expected rendered frames from selected fixture streams", live.await(TEST_TIMEOUT_SECONDS, TimeUnit.SECONDS))
            if (maxOutputFps != null) SystemClock.sleep(CADENCE_SAMPLE_MS)
        } finally {
            instrumentation.runOnMainSync {
                players.forEach(VlcCameraPlayback::release)
                activity.finish()
            }
        }
    }

    private companion object {
        const val STARTUP_TIMEOUT_MS = 14_000L
        const val TEST_TIMEOUT_SECONDS = 22L
        const val CADENCE_SAMPLE_MS = 7_000L
    }
}
