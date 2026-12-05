package lan.cctv.overlay

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import kotlin.random.Random

class CameraPlaybackTest {
    @Test
    fun parsesAnIpv6RecorderAuthority() {
        val request = PlaybackRequest("rtsp://[fd00::10]:8554/front%2Fdoor", PlaybackCredentials("view@tv", "a b:c+%"))
        val stream = RtspEndpoint.parse(request)

        assertEquals("fd00::10", stream.host)
        assertEquals(8554, stream.port)
    }

    @Test
    fun validationRejectsEmbeddedCredentialsAndMalformedSettings() {
        val invalid =
            listOf(
                PlaybackRequest("rtsp://user:pass@camera.local/front"),
                PlaybackRequest("rtsp://camera.local:0/front"),
                PlaybackRequest("rtsp://camera.local/front#other"),
                PlaybackRequest("http://camera.local/front"),
                PlaybackRequest("rtsp://camera.local/"),
                PlaybackRequest("rtsp://camera.local/front", PlaybackCredentials(username = "user:name")),
                PlaybackRequest("rtsp://camera.local/front", PlaybackCredentials("user", "secret\r\n")),
                PlaybackRequest("rtsp://camera.local/front", PlaybackCredentials(password = "secret")),
                PlaybackRequest("rtsp://camera.local/front", timeoutMs = 999),
                PlaybackRequest("rtsp://camera.local/front", retryPolicy = PlaybackRetryPolicy(1000, 900)),
            )

        invalid.forEach { request ->
            assertThrows(IllegalArgumentException::class.java) { RtspEndpoint.parse(request) }
        }
    }

    @Test
    fun retryJitterStaysWithinExponentialBoundsAndCap() {
        val random = Random(41)
        val expectedCeilings = listOf(1000L, 2000L, 4000L, 5000L, 5000L)
        expectedCeilings.forEachIndexed { attempt, ceiling ->
            val delays = List(20) { jitteredRetryMs(1000, 5000, attempt, random) }
            assertTrue(delays.all { it in ceiling / 2..ceiling })
            assertTrue(delays.distinct().size > 1)
        }
        assertTrue(jitteredRetryMs(1000, 5000, Int.MAX_VALUE, random) in 2500..5000)
    }

    @Test
    fun onlyLocalUnicastAddressesAreAllowed() {
        listOf("127.0.0.1", "192.168.0.4", "172.31.15.40", "169.254.1.1", "fd00::1", "fe80::1")
            .forEach { assertTrue(it, isLanAddress(InetAddress.getByName(it))) }
        listOf("0.0.0.0", "8.8.8.8", "172.32.0.1", "224.0.0.1", "2001:4860::8888", "ff02::1")
            .forEach { assertFalse(it, isLanAddress(InetAddress.getByName(it))) }
    }

    @Test
    fun controlSocketAllowsOnlyTheConfiguredAuthority() {
        ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).use { server ->
            val factory = CameraSocketFactory("127.0.0.1", server.localPort, 1000)
            assertThrows(IOException::class.java) { factory.createSocket("127.0.0.2", server.localPort) }
            assertThrows(IOException::class.java) { factory.createSocket("127.0.0.1", 0) }
            assertThrows(IOException::class.java) {
                CameraSocketFactory("8.8.8.8", 554, 1000).createSocket("8.8.8.8", 554)
            }
            factory.createSocket("127.0.0.1", server.localPort).use { socket ->
                assertTrue(socket.isConnected)
            }
        }
    }
}
