package lan.cctv.overlay

import android.media.MediaCodecList
import android.os.Build

internal const val MAX_TV_PLAYBACK_SESSIONS = 4

/** The measured policy caps software as well as hardware work on Android TV. */
internal class StreamAllocation(
    advertisedHardwareInstances: Int,
) {
    private val hardwareSlots = advertisedHardwareInstances.coerceIn(0, MAX_HARDWARE_REQUESTS)
    private var activeLimit = MAX_TV_PLAYBACK_SESSIONS
    private var preferSubstreams = false

    fun gridQuality(requested: LargeGridQuality): LargeGridQuality {
        if (preferSubstreams) return LargeGridQuality.ALL_SUB
        return requested
    }

    fun reducePressure(
        quality: LargeGridQuality,
        activeStreams: Int,
    ): PlaybackAdjustment? {
        if (activeStreams <= 1) return null
        return if (quality != LargeGridQuality.ALL_SUB) {
            preferSubstreams = true
            activeLimit = minOf(activeLimit, activeStreams)
            PlaybackAdjustment.SUBSTREAMS
        } else {
            activeLimit = minOf(activeLimit, activeStreams - 1)
            PlaybackAdjustment.FEWER_SESSIONS
        }
    }

    fun pageSize(
        grid: OverlayGrid,
        requested: Int,
        quality: LargeGridQuality,
        reserveForeground: Boolean = false,
    ): Int {
        val directSlots = hardwareBudget(reserveForeground)
        val capacity =
            when (quality) {
                LargeGridQuality.ALL_MAIN -> directSlots.coerceAtLeast(1)
                LargeGridQuality.BALANCED -> if (directSlots > 0) MAX_TV_PLAYBACK_SESSIONS else MAX_SOFTWARE_SUBSTREAMS
                LargeGridQuality.ALL_SUB -> directSlots + MAX_SOFTWARE_SUBSTREAMS
            }
        return minOf(grid.count, requested, capacity, activeLimit).coerceAtLeast(1)
    }

    fun tile(
        quality: LargeGridQuality,
        slot: Int,
        reserveForeground: Boolean = false,
    ): TileStream {
        val preferMain =
            when (quality) {
                LargeGridQuality.ALL_MAIN -> true
                LargeGridQuality.BALANCED -> slot == 0
                LargeGridQuality.ALL_SUB -> false
            }
        val budget = hardwareBudget(reserveForeground)
        val directSlots = if (quality == LargeGridQuality.BALANCED) minOf(1, budget) else budget
        val decoder = if (slot < directSlots) VlcDecodeMode.DIRECT_HARDWARE else VlcDecodeMode.SOFTWARE
        return TileStream(preferMain, decoder)
    }

    private fun hardwareBudget(reserveForeground: Boolean): Int =
        if (reserveForeground) (hardwareSlots - 1).coerceAtLeast(0) else hardwareSlots

    companion object {
        private const val MAX_HARDWARE_REQUESTS = 2
        private const val MAX_SOFTWARE_SUBSTREAMS = 2

        fun forDevice(): StreamAllocation {
            val legacyFireStick = Build.MANUFACTURER == "Amazon" && Build.MODEL == "AFTMM"
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q && !legacyFireStick) return StreamAllocation(1)
            val advertised =
                runCatching {
                    val decoders = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos
                    listOf("video/avc", "video/hevc").minOf { mime ->
                        decoders
                            .filter { codec ->
                                !codec.isEncoder &&
                                    mime in codec.supportedTypes &&
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                        codec.isHardwareAccelerated
                                    } else {
                                        codec.name.startsWith("OMX.MTK.VIDEO.DECODER.", ignoreCase = true) &&
                                            !codec.name.endsWith(".secure", ignoreCase = true)
                                    }
                            }.maxOfOrNull { it.getCapabilitiesForType(mime).maxSupportedInstances }
                            ?: 0
                    }
                }.getOrDefault(0)
            return StreamAllocation(advertised)
        }
    }
}

internal enum class PlaybackAdjustment { SUBSTREAMS, FEWER_SESSIONS }

internal data class TileStream(
    val preferMain: Boolean,
    val decoder: VlcDecodeMode,
)

internal class CameraPage(
    val cameraCount: Int,
    val pageSize: Int,
    requestedPage: Int,
) {
    val pageCount: Int = if (cameraCount == 0) 1 else (cameraCount - 1) / pageSize + 1
    val index: Int = requestedPage.coerceIn(0, pageCount - 1)
    val start: Int = index * pageSize
    val end: Int = start + minOf(pageSize, cameraCount - start)
    val hasPrevious: Boolean get() = index > 0
    val hasNext: Boolean get() = index < pageCount - 1
}

internal val OverlayMode.isPagedGrid: Boolean
    get() = this == OverlayMode.EXPANDED || this == OverlayMode.FULLSCREEN

internal fun OverlayConfig.qualityFor(mode: OverlayMode): LargeGridQuality =
    when (mode) {
        OverlayMode.COMPACT -> LargeGridQuality.ALL_SUB
        OverlayMode.CAMERA -> LargeGridQuality.ALL_MAIN
        else -> largeGridQuality
    }

internal fun OverlayConfig.combinedView(mode: OverlayMode): CameraConfig? =
    compositeCamera.takeIf { useComposite && mode == OverlayMode.COMPACT && cameras.all(CameraConfig::enabled) }

internal fun OverlayConfig.gridFor(
    mode: OverlayMode,
    allocation: StreamAllocation,
    cameraCount: Int = cameras.count(CameraConfig::enabled),
): OverlayGrid =
    when {
        mode == OverlayMode.CAMERA || combinedView(mode) != null -> OverlayGrid.ONE
        grid != OverlayGrid.AUTO -> grid
        else -> {
            val budget =
                allocation.pageSize(
                    grid,
                    cameraCount,
                    allocation.gridQuality(qualityFor(mode)),
                    reserveForeground = mode == OverlayMode.COMPACT,
                )
            val count = minOf(cameraCount, budget)
            when (count) {
                0, 1 -> OverlayGrid.ONE
                2 -> OverlayGrid.TWO
                else -> OverlayGrid.FOUR
            }
        }
    }
