package lan.cctv.overlay

import java.net.URI
import java.util.UUID

private val endpointHost = Regex("[a-zA-Z0-9](?:[a-zA-Z0-9.-]{0,251}[a-zA-Z0-9])?")
private const val MAX_CAMERA_NAME = 64
private const val MAX_CAMERA_GROUP = 64
private const val MAX_USERNAME = 256
private const val MAX_PASSWORD = 1024
private const val MAX_URL = 2048
private const val RTSP_DEFAULT_PORT = 554
private const val MAX_PORT = 65535
private const val MIN_PERCENTAGE = 10
private const val MAX_PERCENTAGE = 100
private const val MIN_TIMEOUT_MS = 1000
private const val MAX_TIMEOUT_MS = 60000
private const val MAX_RECORDER_IDENTIFIER = 256
private const val WIDE_ASPECT_RATIO = 16f / 9f
private const val STANDARD_ASPECT_RATIO = 4f / 3f
internal const val DEFAULT_OVERLAY_WIDTH_PERCENT = 35
private val digestRealmFingerprint = Regex("[0-9a-f]{64}")
private val cameraIdentity = Regex("[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}")
private val validPorts = 1..MAX_PORT
private val validPercentages = MIN_PERCENTAGE..MAX_PERCENTAGE
private val validTimeouts = MIN_TIMEOUT_MS..MAX_TIMEOUT_MS

enum class OverlayPosition { TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT }

private const val THREE_GRID_COLUMNS = 3
private const val FOUR_GRID_COLUMNS = 4

enum class OverlayGrid(
    rows: Int,
    val columns: Int,
    val label: String,
) {
    ONE(1, 1, "Single"),
    TWO(1, 2, "Two across"),
    FOUR(2, 2, "2 × 2"),
    SIX(2, THREE_GRID_COLUMNS, "3 × 2"),
    NINE(THREE_GRID_COLUMNS, THREE_GRID_COLUMNS, "3 × 3"),
    SIXTEEN(FOUR_GRID_COLUMNS, FOUR_GRID_COLUMNS, "4 × 4"),
    AUTO(2, 2, "Automatic"),
    ;

    val count: Int = rows * columns
}

enum class CameraStrip(
    val columns: Int,
) {
    OFF(0),
    TWO(2),
    THREE(THREE_GRID_COLUMNS),
    FOUR(FOUR_GRID_COLUMNS),
}

enum class RtspTransport { TCP, AUTO }

enum class DisplayAspect(
    val vlcRatio: String?,
    val ratio: Float?,
    val label: String,
) {
    SOURCE(null, null, "Source"),
    WIDE("16:9", WIDE_ASPECT_RATIO, "16:9"),
    STANDARD("4:3", STANDARD_ASPECT_RATIO, "4:3"),
}

enum class LargeGridQuality(
    val label: String,
) {
    BALANCED("Balanced (one main)"),
    ALL_MAIN("All main streams"),
    ALL_SUB("All substreams"),
}

enum class RecorderIdentityKind { ONVIF_UUID, SADP_SERIAL }

data class RecorderIdentity(
    val kind: RecorderIdentityKind,
    val identifier: String,
    val digestRealmHash: String? = null,
) {
    internal fun validated() {
        require(identifier.isNotBlank() && identifier.length <= MAX_RECORDER_IDENTIFIER) {
            "The recorder did not provide a valid identity."
        }
        require(identifier == identifier.trim() && identifier.none(Char::isWhitespace)) {
            "The recorder identifier contains invalid characters."
        }
        require(identifier.none(Char::isISOControl)) { "The recorder identifier contains invalid characters." }
        require(digestRealmHash == null || digestRealmFingerprint.matches(digestRealmHash)) {
            "The recorder returned an invalid authentication fingerprint."
        }
    }

    override fun toString(): String = "RecorderIdentity(kind=$kind)"
}

data class CameraConfig(
    val name: String,
    val mainUrl: String,
    val subUrl: String,
    val username: String = "",
    val password: String = "",
    val id: String = UUID.randomUUID().toString(),
    val enabled: Boolean = true,
    val group: String = "",
) {
    fun validated(): CameraConfig =
        apply {
            require(cameraIdentity.matches(id)) { "The camera ID is invalid." }
            require(name.isNotBlank() && name.length <= MAX_CAMERA_NAME) {
                "Use 1–64 characters for the camera name."
            }
            require(name.none(Char::isISOControl)) { "Use printable characters for the camera name." }
            require(group.length <= MAX_CAMERA_GROUP && group == group.trim() && group.none(Char::isISOControl)) {
                "Use up to 64 printable characters for the camera group."
            }
            require(mainUrl.isNotEmpty() || subUrl.isNotEmpty()) { "Enter a main or substream URL." }
            val endpoints = listOf(mainUrl, subUrl).filter(String::isNotEmpty).map(::parseEndpoint)
            require(username.length <= MAX_USERNAME && password.length <= MAX_PASSWORD) {
                "Camera credentials are too long."
            }
            require(username.none { it == ':' || it.isISOControl() } && password.none(Char::isISOControl)) {
                "Use printable characters in credentials and omit colons from the username."
            }
            require(username.isNotEmpty() || password.isEmpty()) { "Enter a username for the password." }
            require(username.isEmpty() || endpoints.map(::endpointAuthority).distinct().size == 1) {
                "Streams on different hosts or ports need separate camera entries for authentication."
            }
        }

    fun authorities(): Set<String> =
        listOf(mainUrl, subUrl)
            .filter(String::isNotEmpty)
            .map { endpointAuthority(parseEndpoint(it)) }
            .toSet()

    internal fun streamKeys(): Set<String> =
        setOf(mainUrl, subUrl)
            .filter(String::isNotEmpty)
            .map(::parseEndpoint)
            .map { "${endpointAuthority(it)}${it.rawPath}" }
            .toSet()

    override fun toString(): String = "CameraConfig(redacted)"
}

data class OverlayConfig(
    val cameras: List<CameraConfig> = emptyList(),
    val host: String = "",
    val port: Int = 8554,
    val position: OverlayPosition = OverlayPosition.TOP_RIGHT,
    val widthPercent: Int = DEFAULT_OVERLAY_WIDTH_PERCENT,
    val heightPercent: Int? = null,
    val opacityPercent: Int = 100,
    val grid: OverlayGrid = OverlayGrid.FOUR,
    val cameraStrip: CameraStrip = CameraStrip.OFF,
    val showTimestamps: Boolean = false,
    val standbySuspension: Boolean = true,
    val keepTextClear: Boolean = false,
    val keepBottomClear: Boolean = false,
    val startOnBoot: Boolean = false,
    val timeoutMs: Int = 8000,
    val reconnect: Boolean = true,
    val transport: RtspTransport = RtspTransport.TCP,
    val recorderIdentity: RecorderIdentity? = null,
    val autoRediscovery: Boolean = false,
    val compositeCamera: CameraConfig? = null,
    val useComposite: Boolean = true,
    val compositeAspect: DisplayAspect = DisplayAspect.WIDE,
    val individualAspect: DisplayAspect = DisplayAspect.WIDE,
    val largeGridQuality: LargeGridQuality = LargeGridQuality.ALL_SUB,
    val pageCycleInterval: PageCycleInterval = PageCycleInterval.OFF,
) {
    fun validated(): OverlayConfig =
        apply {
            require(host.isEmpty() || endpointHost.matches(host)) { "Enter a valid NVR hostname or IPv4 address." }
            require(port in validPorts) { "RTSP port must be in 1–65535." }
            require(widthPercent in validPercentages && (heightPercent == null || heightPercent in validPercentages)) {
                "Overlay dimensions must be in 10–100%."
            }
            require(opacityPercent in validPercentages) { "Opacity must be in 10–100%." }
            require(timeoutMs in validTimeouts) { "Timeout must be 1000–60000 milliseconds." }
            require(!autoRediscovery || (recorderIdentity?.digestRealmHash != null && host.isNotEmpty())) {
                "Discover and approve the recorder before enabling automatic IP recovery."
            }
            recorderIdentity?.validated()
            require(cameras.map(CameraConfig::id).toSet().size == cameras.size) { "Camera IDs must be unique." }
            cameras.forEach(CameraConfig::validated)
            compositeCamera?.validated()
        }

    override fun toString(): String = "OverlayConfig(cameraCount=${cameras.size})"
}

private fun endpointAuthority(uri: URI): String {
    val port = if (uri.port == -1) RTSP_DEFAULT_PORT else uri.port
    return "${uri.host.lowercase()}:$port"
}

private fun parseEndpoint(value: String): URI {
    require(value.length in 1..MAX_URL) { "A stream URL is too long." }
    val uri = runCatching { URI(value) }.getOrNull()
    require(
        uri != null &&
            uri.scheme == "rtsp" &&
            !uri.host.isNullOrEmpty() &&
            uri.rawUserInfo == null &&
            uri.rawFragment == null &&
            uri.rawQuery == null &&
            !uri.rawPath.isNullOrBlank() &&
            (uri.port == -1 || uri.port in validPorts),
    ) { "Enter an rtsp://host:port/path URL. Put authentication in the credential fields." }
    return uri
}
