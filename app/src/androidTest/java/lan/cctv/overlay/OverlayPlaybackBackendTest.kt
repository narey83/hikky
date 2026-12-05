package lan.cctv.overlay

import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.View
import android.view.ViewGroup
import android.widget.ProgressBar
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OverlayPlaybackBackendTest {
    @Test
    fun createsStartsAndReleasesOnlyTheSelectedPage() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        for (count in listOf(8, 16, 32, 64, 129)) {
            val cameras =
                List(count) { index ->
                    val origin = "rtsp://fixture.invalid/$index"
                    CameraConfig("Fixture ${index + 1}", "$origin/main", "$origin/sub")
                }
            val config = OverlayConfig(cameras = cameras)
            val allocation = StreamAllocation(2)
            val catalog = OverlayCameraCatalog(config, allocation, null)
            val view = catalog.view(OverlayMode.FULLSCREEN, 0, null, Int.MAX_VALUE)
            val backend = RecordingBackend()
            instrumentation.runOnMainSync {
                val content =
                    OverlayContent(
                        context = instrumentation.targetContext,
                        onCameraUnavailable = { error("Fixture backend does not fail") },
                        onPrimaryAspect = {},
                        appearance = OverlayContentAppearance(useSingleAspect = false, fillTiles = true),
                        backend = backend,
                    )
                content.populate(view.playback, allocation)
                assertEquals(count - view.controls.page.start, content.sessionCount)
                content.close()
                content.close()
                assertEquals(0, content.sessionCount)
            }
            assertEquals(cameras.drop(view.controls.page.start).map(CameraConfig::subUrl), backend.opened)
            assertEquals(backend.opened, backend.started)
            assertEquals(backend.opened, backend.released)
        }
    }

    @Test
    fun coveredCameraShowsLoadingUntilLiveAndStopsOnFailure() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val camera = CameraConfig("Fixture", "rtsp://fixture.invalid/main", "")
        val allocation = StreamAllocation(2)
        val catalog = OverlayCameraCatalog(OverlayConfig(cameras = listOf(camera)), allocation, null)
        val view = catalog.view(OverlayMode.CAMERA, 0, null, 0)
        val backend = RecordingBackend(PlaybackStatus.CONNECTING)
        instrumentation.runOnMainSync {
            val content =
                OverlayContent(
                    context = instrumentation.targetContext,
                    onCameraUnavailable = {},
                    onPrimaryAspect = {},
                    appearance = OverlayContentAppearance(useSingleAspect = true, fillTiles = true, coverBackground = true),
                    backend = backend,
                )
            try {
                content.populate(view.playback, allocation)
                val tiles = content.layout.getChildAt(0) as ViewGroup
                val row = tiles.getChildAt(0) as ViewGroup
                val tile = row.getChildAt(0) as ViewGroup
                val loading = tile.getChildAt(1) as ViewGroup
                val spinner = loading.getChildAt(0) as ProgressBar
                assertEquals(Color.BLACK, (content.layout.background as ColorDrawable).color)
                assertEquals(View.VISIBLE, spinner.visibility)
                backend.status(PlaybackStatus.LIVE)
                assertEquals(View.GONE, spinner.visibility)
                backend.status(PlaybackStatus.RETRYING)
                assertEquals(View.VISIBLE, spinner.visibility)
                backend.status(PlaybackStatus.FAILED)
                assertEquals(View.GONE, spinner.visibility)
                assertEquals(View.VISIBLE, loading.getChildAt(1).visibility)
            } finally {
                content.close()
            }
        }
    }

    private class RecordingBackend(
        private val initialStatus: PlaybackStatus = PlaybackStatus.LIVE,
    ) : PlaybackBackend {
        lateinit var status: (PlaybackStatus) -> Unit
        val opened = mutableListOf<String>()
        val started = mutableListOf<String>()
        val released = mutableListOf<String>()

        override fun create(
            view: android.view.TextureView,
            request: PlaybackRequest,
            decodeMode: VlcDecodeMode,
            onStatus: (PlaybackStatus) -> Unit,
            onAspectRatio: (Float) -> Unit,
        ): PlaybackSession {
            status = onStatus
            opened += request.url
            return object : PlaybackSession {
                override val telemetry = PlaybackTelemetry()

                override fun start() {
                    started += request.url
                    telemetry.status = initialStatus
                    onStatus(telemetry.status)
                }

                override fun release() {
                    released += request.url
                }
            }
        }
    }
}
