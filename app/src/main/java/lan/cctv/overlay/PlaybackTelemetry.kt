package lan.cctv.overlay

import org.videolan.libvlc.interfaces.IMedia

internal class PlaybackTelemetry {
    var status = PlaybackStatus.CONNECTING
    var startupMs: Long? = null
    private var attempts = 0
    private var decoder: String? = null
    private var dropped: Int? = null
    private var fps: Double? = null
    private var bandwidth: Int? = null
    private var previous: Sample? = null

    fun begin(mode: VlcDecodeMode) {
        attempts++
        startupMs = null
        decoder =
            when (mode) {
                VlcDecodeMode.DIRECT_HARDWARE -> "Hardware requested"
                VlcDecodeMode.BUFFERED_HARDWARE -> "Buffered hardware requested"
                VlcDecodeMode.SOFTWARE -> "Software"
            }
        fps = null
        bandwidth = null
        previous = null
    }

    fun update(
        nowMs: Long,
        stats: IMedia.Stats,
    ) {
        val sample = Sample(nowMs, stats.displayedPictures, stats.demuxReadBytes, stats.lostPictures)
        val prior = previous
        if (prior != null && sample.atMs > prior.atMs) {
            val duration = sample.atMs - prior.atMs
            fps = (sample.rendered - prior.rendered).coerceAtLeast(0) * MILLIS_PER_SECOND / duration
            val bytes = (sample.bytes.toLong() - prior.bytes).coerceAtLeast(0)
            bandwidth = (bytes * Byte.SIZE_BITS / duration).toInt()
        }
        val newlyDropped = sample.dropped - (prior?.dropped ?: 0)
        dropped = (dropped ?: 0) + newlyDropped.coerceAtLeast(0)
        previous = sample
    }

    fun snapshot(
        name: String,
        profile: String,
        statusLabel: String,
    ): GeekStream = GeekStream(name, profile, statusLabel, decoder, fps, bandwidth, dropped, attempts, startupMs)

    private data class Sample(
        val atMs: Long,
        val rendered: Int,
        val bytes: Int,
        val dropped: Int,
    )

    private companion object {
        const val MILLIS_PER_SECOND = 1000.0
    }
}
