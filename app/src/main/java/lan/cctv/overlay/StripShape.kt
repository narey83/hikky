package lan.cctv.overlay

internal data class StripShape(
    val columns: Int,
    val rows: Int,
) {
    fun size(
        available: OverlaySize,
        widthPercent: Int,
    ): OverlaySize {
        val preferred = overlaySize(available, widthPercent, null, columns, rows)
        return fitVideoSize(preferred, columns * WIDE_ASPECT / rows)
    }

    companion object {
        fun forCameras(
            strip: CameraStrip,
            count: Int,
        ): StripShape {
            val cameras = count.coerceAtLeast(1)
            val columns = minOf(strip.columns, cameras)
            return StripShape(columns, (cameras - 1) / columns + 1)
        }

        private const val WIDE_ASPECT = 16f / 9f
    }
}
