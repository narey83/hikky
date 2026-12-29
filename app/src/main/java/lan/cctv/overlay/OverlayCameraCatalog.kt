package lan.cctv.overlay

internal data class OverlayGridPlayback(
    val config: OverlayConfig,
    val grid: OverlayGrid,
    val quality: LargeGridQuality,
    val cameras: List<CameraConfig>,
    val reserveForeground: Boolean,
    val strip: StripShape? = null,
    val pagedGrid: Boolean = false,
) {
    fun tile(
        allocation: StreamAllocation,
        slot: Int,
    ): TileStream {
        val policy = allocation.tile(quality, slot, reserveForeground, pagedGrid)
        // A combined preview is one low-resolution stream. Leave the TV decoder pool to foreground video.
        return if (reserveForeground && config.combinedView(OverlayMode.COMPACT) != null) {
            policy.copy(decoder = VlcDecodeMode.SOFTWARE)
        } else {
            policy
        }
    }
}

internal data class OverlayCameraPage(
    val choices: List<IndexedValue<CameraConfig>>,
    val page: CameraPage,
    val selectedIndex: Int?,
    val activeGroup: String?,
    val groups: List<String>,
) {
    fun nextGroup(): String? = groups.getOrNull(groups.indexOf(activeGroup) + 1)
}

internal data class OverlayPlaybackView(
    val playback: OverlayGridPlayback,
    val controls: OverlayCameraPage,
    val composite: Boolean,
    val stripPage: CameraPage? = null,
)

internal class OverlayCameraCatalog(
    private val config: OverlayConfig,
    private val allocation: StreamAllocation,
    group: String?,
) {
    private val enabled = config.cameras.withIndex().filter { it.value.enabled }
    private val groups = enabled.map { it.value.group }.filter(String::isNotBlank).distinct()
    private val activeGroup = group?.takeIf(groups::contains)
    private val grouped = if (activeGroup == null) enabled else enabled.filter { it.value.group == activeGroup }
    private val gridQuality = allocation.gridQuality(config.largeGridQuality)
    private val pageSize = allocation.pageSize(config.grid, grouped.size, gridQuality, pagedGrid = true)
    val hasMorePages: Boolean get() = grouped.size > pageSize

    fun view(
        mode: OverlayMode,
        inventoryIndex: Int,
        cameraId: String?,
        pageIndex: Int,
    ): OverlayPlaybackView =
        if (mode == OverlayMode.COMPACT && config.cameraStrip != CameraStrip.OFF) {
            stripView(pageIndex)
        } else {
            gridView(mode, inventoryIndex, cameraId, pageIndex)
        }

    private fun gridView(
        mode: OverlayMode,
        inventoryIndex: Int,
        cameraId: String?,
        pageIndex: Int,
    ): OverlayPlaybackView {
        val requested =
            enabled.indexOfFirst { camera ->
                if (cameraId == null) camera.index == inventoryIndex else camera.value.id == cameraId
            }
        val selected = enabled.getOrNull(requested) ?: enabled.firstOrNull()
        val individual = selected.takeIf { mode == OverlayMode.CAMERA }
        val showingOutsideGroup = individual != null && individual !in grouped
        val choices = if (showingOutsideGroup || mode == OverlayMode.COMPACT) enabled else grouped
        val controlIndex = if (individual == null) pageIndex else choices.indexOf(individual) / pageSize
        val page = CameraPage(choices.size, pageSize, controlIndex)
        val controls =
            OverlayCameraPage(choices, page, individual?.index, activeGroup.takeUnless { showingOutsideGroup }, groups)
        val composite = config.combinedView(mode)
        val layout = config.gridFor(mode, allocation, choices.size)
        val quality = if (mode.isPagedGrid) gridQuality else config.qualityFor(mode)
        val visible =
            when {
                composite != null -> listOf(composite)
                individual != null -> listOf(individual.value)
                mode.isPagedGrid -> choices.subList(page.start, page.end).map { it.value }
                choices.isEmpty() -> emptyList()
                else -> compactCameras(choices, layout, quality, inventoryIndex)
            }
        val reserveForeground = mode == OverlayMode.COMPACT
        val grid =
            OverlayGridPlayback(
                config,
                layout,
                quality,
                visible,
                reserveForeground,
                pagedGrid = mode.isPagedGrid,
            )
        return OverlayPlaybackView(grid, controls, composite != null)
    }

    private fun stripView(pageIndex: Int): OverlayPlaybackView {
        val quality = config.qualityFor(OverlayMode.COMPACT)
        val pageSize = allocation.cameraStripPageSize(enabled.size)
        val page = CameraPage(enabled.size, pageSize, pageIndex)
        val cameras = enabled.subList(page.start, page.end).map { it.value }
        val strip = StripShape.forCameras(config.cameraStrip, pageSize)
        val playback = OverlayGridPlayback(config, OverlayGrid.ONE, quality, cameras, true, strip)
        val controls = OverlayCameraPage(enabled, page, null, null, groups)
        return OverlayPlaybackView(playback, controls, composite = false, stripPage = page)
    }

    fun nextPage(index: Int): Int = (index + 1) % CameraPage(grouped.size, pageSize, index).pageCount

    fun nextCamera(index: Int): Int {
        val next = enabled.firstOrNull { it.index > index } ?: enabled.firstOrNull()
        return next?.index ?: 0
    }

    private fun compactCameras(
        choices: List<IndexedValue<CameraConfig>>,
        layout: OverlayGrid,
        quality: LargeGridQuality,
        inventoryIndex: Int,
    ): List<CameraConfig> {
        val start = choices.indexOfFirst { it.index == inventoryIndex }.coerceAtLeast(0)
        val budget = allocation.pageSize(layout, choices.size, quality, reserveForeground = true)
        val count = minOf(choices.size, budget)
        return List(count) { offset -> choices[(start + offset) % choices.size].value }
    }
}

internal fun resolveCameraGroup(
    previous: String?,
    requested: String?,
): String? = (requested ?: previous)?.ifBlank { null }
