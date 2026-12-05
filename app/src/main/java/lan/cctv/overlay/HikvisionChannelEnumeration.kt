package lan.cctv.overlay

import org.w3c.dom.Element
import org.w3c.dom.Node
import org.xml.sax.InputSource
import org.xml.sax.helpers.DefaultHandler
import java.io.FilterInputStream
import java.io.InputStream
import java.io.StringReader
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.Proxy
import java.net.SocketTimeoutException
import java.net.URI
import java.net.URL
import java.util.concurrent.TimeUnit
import javax.net.ssl.HttpsURLConnection
import javax.xml.parsers.DocumentBuilderFactory

internal object HikvisionChannelEnumeration {
    const val DEFAULT_PORT = 443
    private const val MAX_PORT = 65535
    internal const val MAX_RESPONSE_BYTES = 512 * 1024
    private const val TIMEOUT_MS = 4500L
    private const val REQUEST_TIMEOUT_MS = 1700
    private const val IPV4_OCTETS = 4
    private const val MAX_OCTET_VALUE = 255
    private const val PROFILE_DIVISOR = 100
    private val channelListPaths = listOf("/ISAPI/Streaming/channels", "/ISAPI/ContentMgmt/StreamingProxy/channels")

    fun list(
        host: String,
        port: Int,
        credentials: PlaybackCredentials,
        open: (URL) -> HttpsURLConnection = { it.openConnection(Proxy.NO_PROXY) as HttpsURLConnection },
    ): List<Int> {
        val validEndpoint = isLocalIpv4Literal(host) && port in 1..MAX_PORT
        if (!validEndpoint || runCatching(credentials::validated).isFailure) return emptyList()
        val deadline = EnumerationDeadline()
        return channelListPaths
            .flatMap { path ->
                val url = URI("https", null, host, port, path, null, null).toURL()
                runCatching { channelIds(url, credentials, deadline, open) }.getOrDefault(emptyList())
            }.distinct()
            .sorted()
    }

    private fun channelIds(
        url: URL,
        credentials: PlaybackCredentials,
        deadline: EnumerationDeadline,
        open: (URL) -> HttpsURLConnection,
    ): List<Int> {
        val response = request(url, deadline, open)
        if (response.challenges.isEmpty() || credentials.username.isEmpty()) return response.ids
        val auth = RtspDiscoveryAuth.parse(response.challenges)
        val header = auth.header(url.path, credentials.username, credentials.password, method = "GET")
        return request(url, deadline, open, header).ids
    }

    private fun request(
        url: URL,
        deadline: EnumerationDeadline,
        open: (URL) -> HttpsURLConnection,
        authorization: String? = null,
    ): ListingResponse {
        val timeout = deadline.timeout()
        val connection = open(url)
        try {
            connection.instanceFollowRedirects = false
            connection.useCaches = false
            connection.connectTimeout = timeout
            connection.readTimeout = timeout
            connection.requestMethod = "GET"
            connection.setRequestProperty("Accept", "application/xml")
            authorization?.let { connection.setRequestProperty("Authorization", it) }
            return when (connection.responseCode) {
                HttpURLConnection.HTTP_OK -> {
                    val size = connection.contentLength
                    require(size <= MAX_RESPONSE_BYTES) { "Channel list exceeds the maximum response size." }
                    val body =
                        DeadlineInput(connection.inputStream, deadline).use { it.readNBytesCompat(MAX_RESPONSE_BYTES) }
                    ListingResponse(ids = parse(body.decodeToString(throwOnInvalidSequence = true)))
                }
                HttpURLConnection.HTTP_UNAUTHORIZED -> {
                    val challenges =
                        connection.headerFields.entries
                            .filter { it.key.equals("WWW-Authenticate", ignoreCase = true) }
                            .flatMap { it.value }
                    ListingResponse(challenges = challenges)
                }
                else -> ListingResponse()
            }
        } finally {
            connection.disconnect()
        }
    }

    internal fun parse(xml: String): List<Int> {
        if (xml.length > MAX_RESPONSE_BYTES || "<!DOCTYPE" in xml || "<!ENTITY" in xml) return emptyList()
        return runCatching {
            val factory = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
            val parser = factory.newDocumentBuilder()
            parser.setEntityResolver { _, _ -> InputSource(StringReader("")) }
            parser.setErrorHandler(DefaultHandler())
            val root = parser.parse(InputSource(StringReader(xml))).documentElement
            require(root.localName == "StreamingChannelList")
            root
                .childrenNamed("StreamingChannel")
                .mapNotNull { stream ->
                    val id = stream.childrenNamed("id").singleOrNull() ?: return@mapNotNull null
                    if (id.firstChild?.nodeType != Node.TEXT_NODE || id.childNodes.length != 1) return@mapNotNull null
                    val profile = id.textContent.trim().toIntOrNull() ?: return@mapNotNull null
                    val channel = profile / PROFILE_DIVISOR
                    channel.takeIf { it > 0 && profile % PROFILE_DIVISOR > 0 }
                }.distinct()
        }.getOrDefault(emptyList())
    }

    private fun Element.childrenNamed(name: String): List<Element> =
        (0 until childNodes.length)
            .mapNotNull { childNodes.item(it) as? Element }
            .filter { it.localName == name && it.namespaceURI == namespaceURI }

    private fun isLocalIpv4Literal(host: String): Boolean {
        val parts = host.split('.')
        if (parts.size != IPV4_OCTETS) return false
        val octets =
            parts.mapNotNull { part ->
                part.toIntOrNull()?.takeIf { it in 0..MAX_OCTET_VALUE && it.toString() == part }?.toByte()
            }
        return octets.size == IPV4_OCTETS && isLanAddress(InetAddress.getByAddress(octets.toByteArray()))
    }

    private class ListingResponse(
        val ids: List<Int> = emptyList(),
        val challenges: List<String> = emptyList(),
    )

    private class EnumerationDeadline {
        private val end = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(TIMEOUT_MS)

        fun timeout(): Int {
            val remainingMs = TimeUnit.NANOSECONDS.toMillis(end - System.nanoTime())
            if (remainingMs <= 0 || Thread.currentThread().isInterrupted) throw SocketTimeoutException()
            return minOf(remainingMs, REQUEST_TIMEOUT_MS.toLong()).toInt()
        }
    }

    private class DeadlineInput(
        input: InputStream,
        private val deadline: EnumerationDeadline,
    ) : FilterInputStream(input) {
        override fun read(): Int {
            deadline.timeout()
            return super.read()
        }

        override fun read(
            buffer: ByteArray,
            offset: Int,
            length: Int,
        ): Int {
            deadline.timeout()
            return super.read(buffer, offset, length)
        }
    }
}
