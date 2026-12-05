package lan.cctv.overlay

internal fun preserveDiscoveredCameraDetails(
    existing: List<CameraConfig>,
    discovered: List<CameraConfig>,
): List<CameraConfig> {
    val byStream =
        existing
            .flatMap { camera -> camera.streamKeys().map { it to camera } }
            .groupBy({ it.first }, { it.second })
    val matched = mutableSetOf<String>()
    return discovered.map { camera ->
        val previous =
            camera
                .streamKeys()
                .flatMap { byStream[it].orEmpty() }
                .distinctBy(CameraConfig::id)
                .singleOrNull()
        if (previous != null && matched.add(previous.id)) {
            camera.copy(id = previous.id, enabled = previous.enabled, group = previous.group)
        } else {
            camera
        }
    }
}
