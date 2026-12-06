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

internal fun newCameraFeeds(
    existing: List<CameraConfig>,
    discovered: List<CameraConfig>,
): List<CameraConfig> {
    val knownStreams = existing.flatMap(CameraConfig::streamKeys).toMutableSet()
    return discovered.filter { camera ->
        val streams = camera.streamKeys()
        streams.none(knownStreams::contains) && knownStreams.addAll(streams)
    }
}

internal fun savedRecorderCredentials(
    host: String,
    port: Int,
    cameras: List<CameraConfig>,
): PlaybackCredentials? =
    cameras
        .firstOrNull { camera ->
            camera.username.isNotBlank() &&
                sequenceOf(camera.mainUrl, camera.subUrl)
                    .filter(String::isNotBlank)
                    .map { url -> RtspEndpoint.parse(PlaybackRequest(url)) }
                    .any { endpoint -> endpoint.host.equals(host, ignoreCase = true) && endpoint.port == port }
        }?.let { camera -> PlaybackCredentials(camera.username, camera.password) }
