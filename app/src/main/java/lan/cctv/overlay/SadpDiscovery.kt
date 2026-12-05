package lan.cctv.overlay

import org.w3c.dom.Element
import org.xml.sax.InputSource
import org.xml.sax.helpers.DefaultHandler
import java.io.StringReader
import java.net.DatagramPacket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.MulticastSocket
import java.net.NetworkInterface
import java.net.SocketTimeoutException
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.xml.parsers.DocumentBuilderFactory

internal data class SadpDevice(
    val host: String,
    val serialNumber: String,
    val macAddress: String,
) {
    override fun toString(): String = "SadpDevice(redacted)"
}

internal object SadpDiscovery {
    private const val PORT = 37020
    private const val GROUP = "239.255.255.250"
    private const val TIMEOUT_MS = 1000L
    private const val MAX_PACKETS = 32
    private const val MAX_DISCOVERY_INTERFACES = 3
    private const val MAX_REPLY_BYTES = 4096
    private const val IPV4_OCTETS = 4
    private const val OCTET_BITS = 8
    private const val MAX_OCTET = 255
    private const val MAX_SERIAL_LENGTH = 128
    private val macFormat = Regex("(?:[A-Fa-f0-9]{2}[:-]){5}[A-Fa-f0-9]{2}")

    /** Learn the recorder identity from the exact IPv4 address approved in settings. Off the UI thread. */
    fun identify(knownHost: String): SadpDevice? = query(knownHost) { it.host == knownHost }

    /** Recover an approved serial on the local subnet of the last recorder IPv4 address. Off the UI thread. */
    fun recover(
        previousHost: String,
        serialNumber: String,
    ): SadpDevice? = query(previousHost) { it.serialNumber == serialNumber }

    /** Search private local interfaces without probing individual IP addresses. */
    fun discover(): List<SadpDevice> =
        runCatching {
            LocalAddress
                .all()
                .distinctBy { it.network.index }
                .take(MAX_DISCOVERY_INTERFACES)
                .flatMap { local -> query(local) { true } }
                .toList()
                .let(::uniqueSadpCandidates)
        }.getOrDefault(emptyList())

    private fun query(
        previousHost: String,
        matches: (SadpDevice) -> Boolean,
    ): SadpDevice? =
        runCatching {
            val previous = parseIpv4(previousHost) ?: return null
            val local =
                LocalAddress.all().filter { it.contains(previous) }.maxByOrNull(LocalAddress::prefix)
                    ?: return null
            query(local, matches).singleOrNull()
        }.getOrNull()

    private fun query(
        local: LocalAddress,
        matches: (SadpDevice) -> Boolean,
    ): Set<SadpDevice> =
        runCatching {
            val token = UUID.randomUUID().toString().uppercase(Locale.ROOT)
            val inquiry = """<Probe><Uuid>$token</Uuid><Types>inquiry</Types></Probe>"""
            val bytes = inquiry.encodeToByteArray()
            val group = InetAddress.getByName(GROUP)
            MulticastSocket(InetSocketAddress(local.address, 0)).use { socket ->
                socket.networkInterface = local.network
                socket.timeToLive = 1
                socket.send(DatagramPacket(bytes, bytes.size, group, PORT))
                receiveMatches(socket, local, token, matches)
            }
        }.getOrDefault(emptySet())

    private fun receiveMatches(
        socket: MulticastSocket,
        local: LocalAddress,
        token: String,
        matches: (SadpDevice) -> Boolean,
    ): Set<SadpDevice> {
        val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(TIMEOUT_MS)
        val results = mutableSetOf<SadpDevice>()
        val buffer = ByteArray(MAX_REPLY_BYTES + 1)
        for (ignored in 0 until MAX_PACKETS) {
            val remainingMs = TimeUnit.NANOSECONDS.toMillis(deadline - System.nanoTime())
            if (remainingMs <= 0) break
            socket.soTimeout = remainingMs.toInt()
            val packet = DatagramPacket(buffer, buffer.size)
            try {
                socket.receive(packet)
            } catch (_: SocketTimeoutException) {
                return results
            }
            val sender = packet.address
            if (packet.port == PORT && local.contains(sender) && packet.length <= MAX_REPLY_BYTES) {
                val reply = buffer.decodeToString(endIndex = packet.length)
                parseReply(reply, token, sender)?.takeIf(matches)?.let(results::add)
            }
        }
        return results
    }

    internal fun parseReply(
        xml: String,
        token: String,
        sender: InetAddress,
    ): SadpDevice? {
        if (xml.length > MAX_REPLY_BYTES || "<!" in xml || !sender.isLanV4()) return null
        return runCatching {
            val parser = DocumentBuilderFactory.newInstance().newDocumentBuilder()
            parser.setErrorHandler(DefaultHandler())
            parser.setEntityResolver { _, _ -> InputSource(StringReader("")) }
            val root = parser.parse(InputSource(StringReader(xml))).documentElement
            val host = root.singleText("IPv4Address")
            val serial = root.singleText("DeviceSN").orEmpty()
            val mac = root.singleText("MAC").orEmpty()
            require(root.tagName == "ProbeMatch" && host == sender.hostAddress)
            require(root.singleText("Uuid").equals(token, ignoreCase = true))
            require(root.singleText("Types") == "inquiry")
            require(serial.isNotEmpty() && serial.length <= MAX_SERIAL_LENGTH && serial.all { it in ' '..'~' })
            require(mac.matches(macFormat))
            SadpDevice(requireNotNull(host), serial, mac.replace('-', ':').uppercase(Locale.ROOT))
        }.getOrNull()
    }

    private fun parseIpv4(value: String): InetAddress? {
        val parts = value.split('.')
        if (parts.size != IPV4_OCTETS) return null
        val octets =
            parts.mapNotNull { part ->
                part.toIntOrNull()?.takeIf { it in 0..MAX_OCTET && it.toString() == part }
            }
        return octets
            .takeIf { it.size == IPV4_OCTETS }
            ?.let { InetAddress.getByAddress(it.map(Int::toByte).toByteArray()) }
            ?.takeIf { it.isLanV4() }
    }

    private data class LocalAddress(
        val network: NetworkInterface,
        val address: InetAddress,
        val prefix: Int,
    ) {
        fun contains(peer: InetAddress): Boolean {
            if (!peer.isLanV4() || prefix !in 1..Int.SIZE_BITS) return false
            val shift = Int.SIZE_BITS - prefix
            return address.toIpv4Bits().ushr(shift) == peer.toIpv4Bits().ushr(shift)
        }

        companion object {
            fun all(): Sequence<LocalAddress> =
                NetworkInterface
                    .getNetworkInterfaces()
                    ?.toList()
                    ?.asSequence()
                    ?.filter { it.isUp && it.supportsMulticast() && !it.isLoopback }
                    ?.flatMap { network ->
                        network.interfaceAddresses
                            .asSequence()
                            .filter { it.address.isLanV4() }
                            .map { LocalAddress(network, it.address, it.networkPrefixLength.toInt()) }
                    } ?: emptySequence()
        }
    }

    private fun InetAddress.toIpv4Bits(): Int =
        address.fold(0) { accumulated, octet -> (accumulated shl OCTET_BITS) or (octet.toInt() and MAX_OCTET) }

    private fun Element.singleText(name: String): String? {
        val fields = getElementsByTagName(name)
        val field = fields.item(0) as? Element ?: return null
        return field.textContent.trim().takeIf {
            fields.length == 1 && field.parentNode === this && field.childNodes.length == 1
        }
    }
}

internal fun uniqueSadpCandidates(devices: List<SadpDevice>): List<SadpDevice> =
    devices
        .distinct()
        .groupBy(SadpDevice::host)
        .values
        .mapNotNull { it.singleOrNull() }
        .sortedBy(SadpDevice::host)

private fun InetAddress.isLanV4(): Boolean = this is Inet4Address && (isSiteLocalAddress || isLinkLocalAddress)
