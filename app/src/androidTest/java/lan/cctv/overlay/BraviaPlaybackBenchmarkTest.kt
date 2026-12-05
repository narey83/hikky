package lan.cctv.overlay

import android.content.Intent
import android.os.Debug
import android.os.Process
import android.os.SystemClock
import android.util.Log
import android.view.TextureView
import android.view.WindowManager
import android.widget.LinearLayout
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
class BraviaPlaybackBenchmarkTest {
    @Test
    fun benchmarksLiveStreamsWithTemporaryReadOnlyCredentials() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val args = InstrumentationRegistry.getArguments()
        assumeTrue("Requires opt-in and a read-only test account", args.getString("braviaBenchmark") == "true")
        val context = instrumentation.targetContext
        val spool = File(context.filesDir, "benchmark-account")
        val credentials =
            try {
                spool.inputStream().use { it.readNBytesCompat(MAX_ACCOUNT_BYTES) }.let { bytes ->
                    try {
                        val lines = bytes.decodeToString().lineSequence().iterator()
                        PlaybackCredentials(lines.next(), lines.next())
                    } finally {
                        bytes.fill(0)
                    }
                }
            } finally {
                check(spool.delete())
            }
        val config = CameraConfigStore(context).load()
        val activity =
            instrumentation.startActivitySync(
                Intent(context, SettingsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        try {
            instrumentation.runOnMainSync { activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
            val durationMs = args.getString("sampleMs")?.toLongOrNull() ?: SHORT_SAMPLE_MS
            require(durationMs in SHORT_SAMPLE_MS..MAX_SAMPLE_MS)
            if (args.getString("composite") == "true") {
                assertTrue(
                    "Channel Zero failed",
                    measure(activity, listOf(requireNotNull(config.compositeCamera)), credentials, durationMs, true),
                )
            } else {
                require(config.cameras.size >= PHYSICAL_CAMERAS)
                val counts = args.getString("count")?.toIntOrNull()?.let(::listOf) ?: (1..PHYSICAL_CAMERAS).toList()
                val results =
                    counts.map { count ->
                        require(count in 1..PHYSICAL_CAMERAS)
                        measure(activity, config.cameras.take(count), credentials, durationMs, false)
                    }
                assertTrue("At least one selected benchmark phase did not display all cameras", results.all { it })
            }
        } finally {
            instrumentation.runOnMainSync { activity.finish() }
        }
    }

    private fun measure(
        activity: android.app.Activity,
        cameras: List<CameraConfig>,
        credentials: PlaybackCredentials,
        durationMs: Long,
        composite: Boolean,
    ): Boolean {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val players = mutableListOf<VlcCameraPlayback>()
        val live = CountDownLatch(cameras.size)
        try {
            instrumentation.runOnMainSync {
                val layout = LinearLayout(activity)
                activity.setContentView(layout)
                val allocation = StreamAllocation.forDevice()
                cameras.forEachIndexed { index, camera ->
                    val texture = TextureView(activity)
                    layout.addView(texture, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f))
                    val request =
                        PlaybackRequest(
                            camera.subUrl.ifEmpty { camera.mainUrl },
                            credentials = credentials,
                            timeoutMs = STARTUP_MS,
                            presentation = PlaybackPresentation(maxOutputFps = COMPOSITE_FPS.takeIf { composite }),
                        )
                    var displayed = false
                    players +=
                        VlcCameraPlayback(
                            context = activity,
                            textureView = texture,
                            request = request,
                            decodeMode = allocation.tile(LargeGridQuality.ALL_SUB, index).decoder,
                            onStatus = { status ->
                                if (status == PlaybackStatus.LIVE && !displayed) {
                                    displayed = true
                                    live.countDown()
                                }
                            },
                        ).also(VlcCameraPlayback::start)
                }
            }
            if (!live.await(STARTUP_SECONDS, TimeUnit.SECONDS)) {
                instrumentation.runOnMainSync {
                    Log.i(TAG, "count=${cameras.size} composite=$composite live=${cameras.size - live.count}")
                }
                return false
            }
            return monitor(players, composite, durationMs)
        } finally {
            instrumentation.runOnMainSync { players.forEach(VlcCameraPlayback::release) }
        }
    }

    private fun monitor(
        players: List<VlcCameraPlayback>,
        composite: Boolean,
        sampleMs: Long,
    ): Boolean {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val started = SystemClock.elapsedRealtime()
        val cpu = Process.getElapsedCpuTime()
        var liveAtEverySample = true
        var duration = 0L
        while (duration < sampleMs) {
            SystemClock.sleep(minOf(sampleMs - duration, SAMPLE_INTERVAL_MS))
            duration = SystemClock.elapsedRealtime() - started
            val cpuMillis = Process.getElapsedCpuTime() - cpu
            instrumentation.runOnMainSync {
                liveAtEverySample = liveAtEverySample && players.all { it.telemetry.status == PlaybackStatus.LIVE }
                Log.i(
                    TAG,
                    "count=${players.size} composite=$composite duration_ms=$duration cpu_ms=$cpuMillis " +
                        "cores=${Runtime.getRuntime().availableProcessors()} pss_kib=${Debug.getPss()} " +
                        "native_heap_bytes=${Debug.getNativeHeapAllocatedSize()}",
                )
                players.forEachIndexed { index, player ->
                    val state = player.telemetry.status
                    val metrics = player.telemetry.snapshot("", "", state.name)
                    Log.i(
                        TAG,
                        "tile=$index state=$state fps=${metrics.fps} kbps=${metrics.bandwidthKbps} " +
                            "drops=${metrics.dropped} startup_ms=${metrics.startupMs} attempts=${metrics.attempts}",
                    )
                }
            }
        }
        return liveAtEverySample
    }

    private companion object {
        const val TAG = "HikkyBraviaBenchmark"
        const val PHYSICAL_CAMERAS = 4
        const val SHORT_SAMPLE_MS = 8_000L
        const val MAX_SAMPLE_MS = 43_200_000L
        const val SAMPLE_INTERVAL_MS = 30_000L
        const val STARTUP_MS = 14_000L
        const val STARTUP_SECONDS = 20L
        const val MAX_ACCOUNT_BYTES = 1_024
        const val COMPOSITE_FPS = 2
    }
}
