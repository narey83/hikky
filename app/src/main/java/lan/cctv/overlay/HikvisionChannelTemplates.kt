package lan.cctv.overlay

internal fun parseHikvisionChannelIds(channelIds: String): List<Int> =
    channelIds
        .split(',')
        .map { value ->
            val channel = value.trim().toIntOrNull()
            require(channel != null && channel > 0) { "Enter positive channel numbers separated by commas." }
            channel
        }.distinct()

internal fun addHikvisionTemplates(
    cameras: List<CameraConfig>,
    host: String,
    port: Int,
    channelIds: String,
): List<CameraConfig> {
    val channels = parseHikvisionChannelIds(channelIds)
    val base = "rtsp://$host:$port/Streaming/Channels/"
    val existingUrls = cameras.flatMap(CameraConfig::streamKeys).toSet()
    val additions =
        channels
            .map { channel ->
                CameraConfig("Camera $channel", "${base}${channel}01", "${base}${channel}02").validated()
            }.filterNot { camera -> camera.streamKeys().any(existingUrls::contains) }
    require(additions.isNotEmpty()) { "All entered channels are already in the camera list." }
    return cameras + additions
}
