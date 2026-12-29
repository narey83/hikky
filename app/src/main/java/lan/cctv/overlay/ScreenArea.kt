package lan.cctv.overlay

internal data class ScreenArea(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
) {
    fun overlaps(other: ScreenArea): Boolean {
        val overlapsHorizontally = left < other.right && other.left < right
        return overlapsHorizontally && top < other.bottom && other.top < bottom
    }
}

internal fun overlayCorners(
    preferred: OverlayPosition,
    keepBottomClear: Boolean,
): List<OverlayPosition> =
    if (keepBottomClear) {
        val left = preferred == OverlayPosition.TOP_LEFT || preferred == OverlayPosition.BOTTOM_LEFT
        if (left) {
            listOf(OverlayPosition.TOP_LEFT, OverlayPosition.TOP_RIGHT)
        } else {
            listOf(OverlayPosition.TOP_RIGHT, OverlayPosition.TOP_LEFT)
        }
    } else {
        listOf(preferred) + OverlayPosition.entries.filter { it != preferred }
    }

internal val OverlayPosition.isTopCorner: Boolean
    get() = this == OverlayPosition.TOP_LEFT || this == OverlayPosition.TOP_RIGHT

internal fun textClearCorner(
    corners: List<OverlayPosition>,
    current: OverlayPosition?,
    allowReturn: Boolean,
    blocked: (OverlayPosition) -> Boolean,
): OverlayPosition? =
    current?.takeIf { !allowReturn && it in corners && !blocked(it) }
        ?: corners.firstOrNull { !blocked(it) }
