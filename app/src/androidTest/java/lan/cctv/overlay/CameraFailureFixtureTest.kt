package lan.cctv.overlay

import android.content.Intent
import android.os.SystemClock
import android.util.Log
import android.view.TextureView
import android.widget.LinearLayout
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

@RunWith(AndroidJUnit4::class)
class CameraFailureFixtureTest {
    @Test
    fun restartsOneFeedWithoutStoppingTheOther() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val port = InstrumentationRegistry.getArguments().getString("cameraFailureFixturePort")?.toIntOrNull()
        assumeTrue("An independently controlled two-camera fixture is required", port != null)
        val activity =
            instrumentation.startActivitySync(
                Intent(instrumentation.targetContext, SettingsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        val lifecycle = FixturePlaybackLifecycle()
        val sessions = mutableListOf<PlaybackSession>()
        try {
            instrumentation.runOnMainSync {
                val layout = LinearLayout(activity)
                activity.setContentView(layout)
                listOf(102, 202).forEachIndexed { index, channel ->
                    val view = TextureView(activity)
                    val weight = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
                    layout.addView(view, weight)
                    val request =
                        PlaybackRequest(
                            url = "rtsp://127.0.0.1:$port/Streaming/Channels/$channel",
                            timeoutMs = SIX_SECONDS_MS,
                            retryPolicy = PlaybackRetryPolicy(baseMs = 500, maxMs = 4_000),
                        )
                    sessions +=
                        LibVlcRtspBackend
                            .create(
                                view,
                                request,
                                VlcDecodeMode.SOFTWARE,
                                { status -> lifecycle.observe(index, status) },
                                {},
                            ).also(PlaybackSession::start)
                }
            }
            assertTrue("Expected both synthetic streams to show frames", lifecycle.bothLive.await(20, TimeUnit.SECONDS))
            Log.i(TAG, "event=fixture_ready_to_interrupt")
            assertTrue("Expected the interrupted feed to enter retry", lifecycle.interrupted.await(25, TimeUnit.SECONDS))
            assertTrue("Expected the restarted feed to show frames", lifecycle.recovered.await(25, TimeUnit.SECONDS))
            SystemClock.sleep(SIX_SECONDS_MS / 3)
            assertTrue("The other feed lost live playback", lifecycle.healthyStayedLive.get())
        } finally {
            instrumentation.runOnMainSync {
                sessions.forEach(PlaybackSession::release)
                activity.finish()
            }
        }
    }

    private class FixturePlaybackLifecycle {
        val bothLive = CountDownLatch(2)
        val interrupted = CountDownLatch(1)
        val recovered = CountDownLatch(1)
        val healthyStayedLive = AtomicBoolean(true)
        private val seenLive = BooleanArray(2)

        fun observe(
            index: Int,
            state: PlaybackStatus,
        ) {
            if (state == PlaybackStatus.LIVE && !seenLive[index]) {
                seenLive[index] = true
                bothLive.countDown()
            }
            if (index == 0 && bothLive.count == 0L) {
                if (state == PlaybackStatus.RETRYING && interrupted.count > 0L) {
                    interrupted.countDown()
                    Log.i(TAG, "event=fixture_interrupted_feed_retrying")
                } else if (state == PlaybackStatus.LIVE && interrupted.count == 0L) {
                    recovered.countDown()
                }
            }
            if (index == 1 && seenLive[index] && state != PlaybackStatus.LIVE) healthyStayedLive.set(false)
        }
    }

    private companion object {
        const val TAG = "HikkyResilienceFixture"
        const val SIX_SECONDS_MS = 6_000L
    }
}
