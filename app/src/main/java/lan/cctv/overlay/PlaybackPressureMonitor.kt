package lan.cctv.overlay

import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.SystemClock

internal class SustainedCpuPressure {
    private var consecutiveHighSamples = 0

    fun observe(
        cpuMillis: Long,
        elapsedMillis: Long,
        processors: Int,
    ): Boolean {
        val totalCapacity = elapsedMillis.toDouble() * processors.coerceAtLeast(1)
        val overloaded = totalCapacity > 0 && cpuMillis / totalCapacity >= PRESSURE_RATIO
        consecutiveHighSamples = if (overloaded) consecutiveHighSamples + 1 else 0
        return consecutiveHighSamples >= REQUIRED_SAMPLES
    }

    private companion object {
        const val PRESSURE_RATIO = 0.45
        const val REQUIRED_SAMPLES = 3
    }
}

internal class PlaybackPressureMonitor(
    private val onPressure: () -> Unit,
) {
    private val handler = Handler(Looper.getMainLooper())
    private val pressure = SustainedCpuPressure()
    private val processors = Runtime.getRuntime().availableProcessors()
    private var previousCpu = Process.getElapsedCpuTime()
    private var previousTime = SystemClock.elapsedRealtime()
    private val sample = Runnable(::sampleCpu)

    init {
        handler.postDelayed(sample, SAMPLE_INTERVAL_MS)
    }

    fun close() {
        handler.removeCallbacks(sample)
    }

    private fun sampleCpu() {
        val cpu = Process.getElapsedCpuTime()
        val now = SystemClock.elapsedRealtime()
        val overloaded = pressure.observe(cpu - previousCpu, now - previousTime, processors)
        previousCpu = cpu
        previousTime = now
        if (overloaded) onPressure() else handler.postDelayed(sample, SAMPLE_INTERVAL_MS)
    }

    private companion object {
        const val SAMPLE_INTERVAL_MS = 3_000L
    }
}
