package lan.cctv.overlay

import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.Socket
import java.net.URI
import java.net.URISyntaxException
import java.security.MessageDigest
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.io.encoding.Base64

private const val DEFAULT_RTSP_PORT = 554

internal object HikvisionDiscovery {
    private const val DEFAULT_CHANNEL_COUNT = 4
    val defaultChannelIds: List<Int> = (1..DEFAULT_CHANNEL_COUNT).toList()
    private const val CONNECT_TIMEOUT_MS = 1800
    private const val DISCOVERY_TIMEOUT_MS = 16000L
    private const val REALM_TIMEOUT_MS = 3800L
    private const val COMPOSITE_TIMEOUT_MS = 5000L
    private const val COMPOSITE_PATH = "/Streaming/Channels/001"
    private const val UNAUTHORIZED = 401
    private const val PORT_PROBE_TIMEOUT_MS = 1800L

    @Throws(IOException::class)
    fun discover(
        host: String,
        port: Int,
        username: String,
        password: String,
        channelIds: List<Int> = defaultChannelIds,
    ): List<CameraConfig> {
        require(channelIds.isNotEmpty() && channelIds.all { it > 0 }) { "Select positive recorder channel numbers." }
        val endpoint = endpoint(host, port, username, password)
        val deadline = DiscoveryDeadline(DISCOVERY_TIMEOUT_MS)
        val session = DiscoverySession(endpoint, deadline, username, password)
        return try {
            channelIds.distinct().mapNotNull { channel ->
                val main = session.videoUrl("/Streaming/Channels/${channel}01")
                val sub = session.videoUrl("/Streaming/Channels/${channel}02")
                if (main.isEmpty() && sub.isEmpty()) null else CameraConfig("Camera $channel", main, sub)
            }
        } catch (error: DiscoveryException) {
            throw error
        } catch (_: IOException) {
            throw DiscoveryException("Could not reach the recorder. Check its address, port and network.")
        }
    }

    fun discoverComposite(
        host: String,
        port: Int,
        username: String,
        password: String,
    ): CameraConfig? =
        try {
            val endpoint = endpoint(host, port, username, password)
            val session = DiscoverySession(endpoint, DiscoveryDeadline(COMPOSITE_TIMEOUT_MS), username, password)
            val url = session.videoUrl(COMPOSITE_PATH)
            if (url.isEmpty()) null else CameraConfig(name = "All cameras", mainUrl = url, subUrl = "")
        } catch (_: IOException) {
            null
        }

    /** Probe one exact RTSP URL without credentials. A realm can be copied by another LAN device. */
    fun digestRealmHash(url: String): String? =
        try {
            val endpoint = RtspEndpoint.parse(PlaybackRequest(url))
            val session = DiscoverySession(endpoint, DiscoveryDeadline(REALM_TIMEOUT_MS), "", "")
            val response = session.challenge(url)
            if (response.status == UNAUTHORIZED) DigestChallenge.realmHash(response.challenges) else null
        } catch (_: IllegalArgumentException) {
            null
        } catch (_: URISyntaxException) {
            null
        } catch (_: IOException) {
            null
        }

    internal fun findSetupPort(
        host: String,
        configuredPort: Int,
    ): Int =
        selectSetupRtspPort(configuredPort) { port ->
            runCatching {
                val url = URI("rtsp", null, host, port, COMPOSITE_PATH, null, null).toASCIIString()
                val target = RtspEndpoint.parse(PlaybackRequest(url))
                DiscoverySession(target, DiscoveryDeadline(PORT_PROBE_TIMEOUT_MS), "", "").challenge(url)
            }.isSuccess
        } ?: throw DiscoveryException("No RTSP service was found. Check the port in Advanced recorder settings.")

    private fun endpoint(
        host: String,
        port: Int,
        username: String,
        password: String,
    ): RtspEndpoint =
        try {
            val uri = URI("rtsp", null, host, port, "/Streaming/Channels/101", null, null)
            RtspEndpoint.parse(PlaybackRequest(uri.toASCIIString(), PlaybackCredentials(username, password)))
        } catch (_: IllegalArgumentException) {
            throw DiscoveryException("Enter a valid recorder host, port and credentials.")
        } catch (_: URISyntaxException) {
            throw DiscoveryException("Enter a valid recorder host, port and credentials.")
        }

    private class DiscoverySession(
        endpoint: RtspEndpoint,
        private val deadline: DiscoveryDeadline,
        private val username: String,
        private val password: String,
    ) {
        private val host = endpoint.host
        private val port = endpoint.port
        private val sockets = CameraSocketFactory(host, port, CONNECT_TIMEOUT_MS)
        private var authorization: RtspDiscoveryAuth? = null

        fun videoUrl(path: String): String {
            val urlPort = if (port == DEFAULT_RTSP_PORT) -1 else port
            val url = URI("rtsp", null, host, urlPort, path, null, null).toASCIIString()
            deadline.remainingMs()
            return sockets.createSocket(host, port).use { socket ->
                val input = BufferedInputStream(socket.getInputStream())
                val response = exchange(socket, input, url)
                if (response.status == OK_STATUS && response.hasVideo) url else ""
            }
        }

        fun challenge(url: String): DiscoveryResponse {
            deadline.remainingMs()
            return sockets.createSocket(host, port).use { socket ->
                val input = BufferedInputStream(socket.getInputStream())
                request(socket, input, url, cseq = 1, auth = null)
            }
        }

        private fun exchange(
            socket: Socket,
            input: BufferedInputStream,
            url: String,
        ): DiscoveryResponse {
            val initial = request(socket, input, url, cseq = 1, authorization)
            if (initial.status != UNAUTHORIZED) return initial
            if (username.isEmpty()) throw DiscoveryException("The recorder requires a username and password.")
            val challenge = RtspDiscoveryAuth.parse(initial.challenges)
            authorization = challenge
            val retry = request(socket, input, url, cseq = 2, challenge)
            if (retry.status == UNAUTHORIZED) throw DiscoveryException("The recorder rejected the credentials.")
            return retry
        }

        private fun request(
            socket: Socket,
            input: BufferedInputStream,
            url: String,
            cseq: Int,
            auth: RtspDiscoveryAuth?,
        ): DiscoveryResponse {
            val headers =
                buildString {
                    append("DESCRIBE $url RTSP/1.0\r\nCSeq: $cseq\r\nAccept: application/sdp\r\n")
                    if (auth != null) {
                        append("Authorization: ${auth.header(url, username, password)}\r\n")
                    }
                    append("\r\n")
                }
            socket.soTimeout = deadline.remainingMs()
            socket.getOutputStream().apply {
                write(headers.toByteArray(Charsets.UTF_8))
                flush()
            }
            return readDiscoveryResponse(cseq) {
                deadline.remainingMs()
                input.read()
            }
        }
    }
}

private class DiscoveryDeadline(
    timeoutMs: Long,
) {
    private val endNanos = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMs)

    fun remainingMs(): Int {
        if (Thread.currentThread().isInterrupted) throw DiscoveryException("Camera discovery cancelled.")
        val millis = TimeUnit.NANOSECONDS.toMillis(endNanos - System.nanoTime())
        if (millis <= 0) throw DiscoveryException("Camera discovery timed out.")
        return millis.coerceAtMost(MAX_READ_WAIT_MS).toInt()
    }

    private companion object {
        const val MAX_READ_WAIT_MS = 1800L
    }
}

internal class DiscoveryException(
    message: String,
) : IOException(message)

internal class DiscoveryResponse(
    val status: Int,
    val hasVideo: Boolean,
    val challenges: List<String>,
)

private const val MAX_HEADER_BYTES = 8192
private const val MAX_SDP_BYTES = 32768
private const val OK_STATUS = 200
private val rtspStatus = Regex("RTSP/1\\.0 ([1-5][0-9]{2})(?: .*)?")

internal fun readDiscoveryResponse(
    expectedSequence: Int,
    readByte: () -> Int,
): DiscoveryResponse = DiscoveryResponseReader(readByte).read(expectedSequence)

private class DiscoveryResponseReader(
    private val readByte: () -> Int,
) {
    private var headerBytes = 0

    fun read(expectedSequence: Int): DiscoveryResponse {
        val status =
            rtspStatus
                .matchEntire(readHeaderLine())
                ?.groupValues
                ?.get(1)
                ?.toInt()
                ?: throw DiscoveryException("The recorder did not return an RTSP response.")
        val headers = readHeaders()
        if (headers["cseq"]?.singleOrNull()?.toIntOrNull() != expectedSequence) {
            throw DiscoveryException("The recorder returned an unexpected RTSP sequence.")
        }
        val body = readBody(headers["content-length"])
        val hasVideo = status == OK_STATUS && body.decodeToString().lineSequence().any { it.startsWith("m=video ") }
        return DiscoveryResponse(status, hasVideo, headers["www-authenticate"].orEmpty())
    }

    private fun readHeaders(): Map<String, List<String>> {
        val headers = mutableMapOf<String, MutableList<String>>()
        var line = readHeaderLine()
        while (line.isNotEmpty()) {
            val colon = line.indexOf(':')
            if (colon <= 0) throw DiscoveryException("The recorder returned an invalid RTSP header.")
            val name = line.substring(0, colon).lowercase(Locale.ROOT)
            headers.getOrPut(name) { mutableListOf() }.add(line.substring(colon + 1).trim())
            line = readHeaderLine()
        }
        return headers
    }

    private fun readHeaderLine(): String {
        val bytes = ByteArrayOutputStream()
        while (headerBytes < MAX_HEADER_BYTES) {
            val next = readByte()
            headerBytes++
            if (next == -1) break
            if (next == '\n'.code) return bytes.toString(Charsets.UTF_8.name()).removeSuffix("\r")
            bytes.write(next)
        }
        throw DiscoveryException("The recorder returned an incomplete or oversized RTSP response.")
    }

    private fun readBody(lengths: List<String>?): ByteArray {
        val length = lengths?.singleOrNull()?.toIntOrNull() ?: if (lengths == null) 0 else -1
        if (length !in 0..MAX_SDP_BYTES) throw DiscoveryException("The recorder returned an invalid RTSP body length.")
        return ByteArray(length) {
            val next = readByte()
            if (next == -1) throw DiscoveryException("The recorder returned an incomplete RTSP body.")
            next.toByte()
        }
    }
}

internal class RtspDiscoveryAuth private constructor(
    private val digest: DigestChallenge?,
) {
    private var nonceCount = 0

    @OptIn(kotlin.io.encoding.ExperimentalEncodingApi::class)
    fun header(
        url: String,
        username: String,
        password: String,
        method: String = "DESCRIBE",
    ): String {
        val challenge = digest
        if (challenge == null) {
            val encoded = Base64.encode("$username:$password".toByteArray(Charsets.UTF_8))
            return "Basic $encoded"
        }
        nonceCount++
        return challenge.header(url, username, password, nonceCount, method)
    }

    companion object {
        fun parse(challenges: List<String>): RtspDiscoveryAuth {
            val digest = challenges.firstOrNull { it.startsWith("Digest ", ignoreCase = true) }
            if (digest != null) return RtspDiscoveryAuth(DigestChallenge.parse(digest.substringAfter(' ')))
            if (challenges.any { it.startsWith("Basic ", ignoreCase = true) }) return RtspDiscoveryAuth(null)
            throw DiscoveryException("The recorder did not offer supported RTSP authentication.")
        }
    }
}

private class DigestChallenge(
    private val realm: String,
    private val nonce: String,
    private val opaque: String?,
    private val qopAuth: Boolean,
) {
    private val clientNonce = if (qopAuth) UUID.randomUUID().toString().replace("-", "") else ""

    fun header(
        url: String,
        username: String,
        password: String,
        nonceCount: Int,
        method: String,
    ): String {
        val ha1 = md5("$username:$realm:$password")
        val ha2 = md5("$method:$url")
        val nc = nonceCount.toString(HEXADECIMAL).padStart(NONCE_COUNT_WIDTH, '0')
        val response = if (qopAuth) md5("$ha1:$nonce:$nc:$clientNonce:auth:$ha2") else md5("$ha1:$nonce:$ha2")
        return buildString {
            append("Digest username=${quoted(username)}, realm=${quoted(realm)}, nonce=${quoted(nonce)}")
            append(", uri=${quoted(url)}, response=${quoted(response)}, algorithm=MD5")
            if (opaque != null) append(", opaque=${quoted(opaque)}")
            if (qopAuth) append(", qop=auth, nc=$nc, cnonce=${quoted(clientNonce)}")
        }
    }

    companion object {
        private const val HEXADECIMAL = 16
        private const val NONCE_COUNT_WIDTH = 8
        private const val UNSIGNED_BYTE_MASK = 0xff
        private val parameter = Regex("""([a-zA-Z][a-zA-Z0-9_-]*)\s*=\s*("(?:\\.|[^"\\])*"|[^,\s]+)""")

        fun parse(value: String): DigestChallenge {
            val settings = parameters(value)
            val realm = settings["realm"]
            val nonce = settings["nonce"]
            if (realm == null || nonce.isNullOrEmpty()) {
                throw DiscoveryException("The recorder did not specify the Digest realm and nonce.")
            }
            val algorithm = settings.getOrDefault("algorithm", "MD5")
            val qop = settings["qop"]
            val supportedQop = qop == null || qop.split(',').any { it.trim().equals("auth", ignoreCase = true) }
            if (!algorithm.equals("MD5", ignoreCase = true) || !supportedQop) {
                throw DiscoveryException("The recorder requires an unsupported Digest authentication mode.")
            }
            return DigestChallenge(realm, nonce, settings["opaque"], qop != null)
        }

        fun realmHash(challenges: List<String>): String? {
            val realm = challenges.map(::digestRealm).distinct().singleOrNull()
            return if (realm.isNullOrBlank() || realm.any { it.isISOControl() }) {
                null
            } else {
                hash("SHA-256", "digest:$realm")
            }
        }

        private fun digestRealm(challenge: String): String? {
            if (!challenge.startsWith("Digest ", ignoreCase = true)) return null
            val value = challenge.substringAfter(' ')
            val fields = parameter.findAll(value).toList()
            var previousEnd = 0
            val complete =
                fields.withIndex().all { (index, field) ->
                    val separator = if (index == 0) "" else ","
                    val matches = value.substring(previousEnd, field.range.first).trim() == separator
                    previousEnd = field.range.last + 1
                    matches
                }
            return if (complete && value.substring(previousEnd).isBlank()) {
                fields
                    .singleOrNull { it.groupValues[1].equals("realm", ignoreCase = true) }
                    ?.let { unquote(it.groupValues[2]) }
            } else {
                null
            }
        }

        private fun parameters(value: String): Map<String, String> =
            parameter.findAll(value).associate {
                it.groupValues[1].lowercase(Locale.ROOT) to unquote(it.groupValues[2])
            }

        private fun unquote(value: String): String =
            if (value.startsWith('"')) {
                value.substring(1, value.length - 1).replace(Regex("""\\(.)"""), "$1")
            } else {
                value
            }

        private fun quoted(value: String): String {
            if (value.any { it.isISOControl() }) {
                throw DiscoveryException("The recorder supplied invalid authentication data.")
            }
            return "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\""
        }

        private fun md5(value: String): String = hash("MD5", value)

        private fun hash(
            algorithm: String,
            value: String,
        ): String =
            MessageDigest.getInstance(algorithm).digest(value.toByteArray(Charsets.UTF_8)).joinToString("") {
                (it.toInt() and UNSIGNED_BYTE_MASK).toString(HEXADECIMAL).padStart(2, '0')
            }
    }
}

internal fun selectSetupRtspPort(
    configuredPort: Int,
    respondsToRtsp: (Int) -> Boolean,
): Int? = listOf(configuredPort, DEFAULT_RTSP_PORT).distinct().firstOrNull(respondsToRtsp)
