package lan.cctv.overlay

import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URI
import javax.net.SocketFactory
import kotlin.random.Random

// Keep credentials out of the generated string representation.
internal class PlaybackRequest(
    val url: String,
    val credentials: PlaybackCredentials = PlaybackCredentials(),
    val forceTcp: Boolean = true,
    val timeoutMs: Long = 5000,
    val retryPolicy: PlaybackRetryPolicy? = PlaybackRetryPolicy(),
    val presentation: PlaybackPresentation = PlaybackPresentation(),
)

internal class PlaybackPresentation(
    val maxOutputFps: Int? = null,
    val aspect: DisplayAspect = DisplayAspect.SOURCE,
)

internal class PlaybackCredentials(
    val username: String = "",
    val password: String = "",
    val recorderRealmHash: String? = null,
) {
    fun validated() {
        require(username.length <= MAX_USERNAME_LENGTH && password.length <= MAX_PASSWORD_LENGTH)
        require(username.none { it == ':' || it.isISOControl() } && password.none(Char::isISOControl))
        require(username.isNotEmpty() || password.isEmpty())
    }

    private companion object {
        const val MAX_USERNAME_LENGTH = 256
        const val MAX_PASSWORD_LENGTH = 1024
    }
}

internal class PlaybackRetryPolicy(
    val baseMs: Long = 1000,
    val maxMs: Long = 30000,
)

internal enum class PlaybackStatus {
    CONNECTING,
    LIVE,
    RETRYING,
    FAILED,
    AUTH_REQUIRED,
    INVALID_CONFIGURATION,
}

internal class RtspEndpoint private constructor(
    val host: String,
    val port: Int,
) {
    companion object {
        private const val DEFAULT_RTSP_PORT = 554
        private const val MAX_PORT = 65535
        private const val MIN_TIMEOUT_MS = 1000L
        private const val MAX_TIMEOUT_MS = 60000L
        private const val MIN_RETRY_DELAY_MS = 250L
        private const val MAX_RETRY_BASE_MS = 60000L
        private const val MAX_RETRY_DELAY_MS = 300000L
        private const val MAX_URL_LENGTH = 2048

        fun parse(request: PlaybackRequest): RtspEndpoint {
            require(request.timeoutMs in MIN_TIMEOUT_MS..MAX_TIMEOUT_MS)
            request.retryPolicy?.let { policy ->
                require(policy.baseMs in MIN_RETRY_DELAY_MS..MAX_RETRY_BASE_MS)
                require(policy.maxMs in policy.baseMs..MAX_RETRY_DELAY_MS)
            }
            request.credentials.validated()
            require(request.url.length <= MAX_URL_LENGTH)

            val uri = URI(request.url)
            val host = requireNotNull(uri.host).removeSurrounding("[", "]")
            require(uri.scheme.equals("rtsp", ignoreCase = true))
            require(uri.rawUserInfo == null && uri.rawFragment == null)
            require(uri.rawPath.startsWith("/") && uri.rawPath.length > 1)
            require(uri.port == -1 || uri.port in 1..MAX_PORT)

            return RtspEndpoint(host, uri.port.takeIf { it != -1 } ?: DEFAULT_RTSP_PORT)
        }
    }
}

internal fun jitteredRetryMs(
    baseMs: Long,
    maxMs: Long,
    attempt: Int,
    random: Random = Random.Default,
): Long {
    val ceiling = (baseMs shl attempt.coerceIn(0, MAX_RETRY_DOUBLINGS)).coerceAtMost(maxMs)
    return random.nextLong((ceiling + 1) / 2, ceiling + 1)
}

private const val MAX_RETRY_DOUBLINGS = 20
private const val IPV6_ADDRESS_BYTES = 16
private const val IPV6_ULA_MASK = 0xfe
private const val IPV6_ULA_PREFIX = 0xfc

internal fun isLanAddress(address: InetAddress): Boolean {
    val bytes = address.address
    val isIpv6Ula = bytes.size == IPV6_ADDRESS_BYTES && (bytes[0].toInt() and IPV6_ULA_MASK) == IPV6_ULA_PREFIX
    return address.isLoopbackAddress || address.isSiteLocalAddress || address.isLinkLocalAddress || isIpv6Ula
}

/** Use the approved RTSP authority and resolve directly to a LAN address before connecting. */
internal class CameraSocketFactory(
    private val host: String,
    private val port: Int,
    private val timeoutMs: Int,
) : SocketFactory() {
    override fun createSocket(
        requestedHost: String,
        requestedPort: Int,
    ): Socket {
        if (!host.equals(requestedHost.removeSurrounding("[", "]"), ignoreCase = true) || port != requestedPort) {
            throw IOException("RTSP authority changed")
        }
        val address =
            InetAddress.getAllByName(host).firstOrNull(::isLanAddress)
                ?: throw IOException("RTSP authority is outside the local network")
        val socket = Socket()
        try {
            socket.connect(InetSocketAddress(address, port), timeoutMs)
            return socket
        } catch (error: IOException) {
            socket.close()
            throw error
        }
    }

    override fun createSocket(
        requestedHost: InetAddress,
        requestedPort: Int,
    ): Socket = throw IOException("RTSP requires the configured host")

    override fun createSocket(
        requestedHost: String,
        requestedPort: Int,
        localAddress: InetAddress,
        localPort: Int,
    ): Socket = throw IOException("RTSP local socket binding is unsupported")

    override fun createSocket(
        requestedHost: InetAddress,
        requestedPort: Int,
        localAddress: InetAddress,
        localPort: Int,
    ): Socket = throw IOException("RTSP local socket binding is unsupported")
}
