package lan.cctv.overlay

import android.app.Instrumentation
import android.content.Intent
import android.media.MediaPlayer
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
class ForegroundVideoFixtureTest {
    @Test
    fun livePassiveOverlayKeepsForegroundVideoMovingAndFocused() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val port = InstrumentationRegistry.getArguments().getString("foregroundFixturePort")?.toIntOrNull()
        val emulator = Build.FINGERPRINT.contains("generic") || Build.HARDWARE.contains("ranchu")
        val context = instrumentation.targetContext
        assumeTrue(
            "Requires an opt-in emulator session with overlay permission",
            port != null && emulator && Settings.canDrawOverlays(context),
        )
        val video = File(context.filesDir, "foreground-fixture.mp4")
        check(video.isFile)
        val store = CameraConfigStore(context)
        val original = store.load()
        val temporary =
            OverlayConfig(
                cameras =
                    listOf(102, 202).map { channel ->
                        CameraConfig("Fixture $channel", "", "rtsp://127.0.0.1:$port/Streaming/Channels/$channel")
                    },
                useComposite = false,
            )
        val activity =
            instrumentation.startActivitySync(
                Intent(context, SettingsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        val player = MediaPlayer()
        val ready = CountDownLatch(1)
        try {
            store.save(temporary)
            instrumentation.runOnMainSync {
                val surface = SurfaceView(activity)
                activity.setContentView(surface)
                player.setDataSource(video.absolutePath)
                player.isLooping = true
                player.setOnPreparedListener {
                    it.start()
                    ready.countDown()
                }
                surface.holder.addCallback(
                    object : SurfaceHolder.Callback {
                        override fun surfaceCreated(holder: SurfaceHolder) {
                            player.setDisplay(holder)
                            player.prepareAsync()
                        }

                        override fun surfaceChanged(
                            holder: SurfaceHolder,
                            format: Int,
                            width: Int,
                            height: Int,
                        ) = Unit

                        override fun surfaceDestroyed(holder: SurfaceHolder) = Unit
                    },
                )
            }
            assertTrue("Foreground video did not start", ready.await(8, TimeUnit.SECONDS))
            SystemClock.sleep(WARMUP_MS)
            val position = position(instrumentation, player)
            instrumentation.runOnMainSync { OverlayService.command(activity, OverlayService.SHOW) }
            SystemClock.sleep(OVERLAY_SAMPLE_MS)
            val moved = position(instrumentation, player) - position
            val focus = booleanArrayOf(false)
            instrumentation.runOnMainSync { focus[0] = activity.hasWindowFocus() && player.isPlaying }
            assertTrue("Expected foreground playback to retain focus", focus[0])
            assertTrue("Expected the foreground playback clock to advance throughout the overlay test", moved >= MIN_ADVANCE_MS)
        } finally {
            instrumentation.runOnMainSync {
                OverlayService.command(activity, OverlayService.HIDE)
                player.release()
                activity.finish()
            }
            store.replaceIfCurrent(temporary, original)
        }
    }

    private fun position(
        instrumentation: Instrumentation,
        player: MediaPlayer,
    ): Int {
        val result = intArrayOf(0)
        instrumentation.runOnMainSync { result[0] = player.currentPosition }
        return result[0]
    }

    private companion object {
        const val WARMUP_MS = 800L
        const val OVERLAY_SAMPLE_MS = 6_000L
        const val MIN_ADVANCE_MS = 5_000
    }
}
