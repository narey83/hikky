package lan.cctv.overlay

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class HikvisionDiscoveryTest {
    @Test
    fun selectsDigestAndComputesTheExpectedDescribeResponse() {
        val auth =
            RtspDiscoveryAuth.parse(
                listOf("Basic realm=\"camera\"", "Digest realm=\"camera\", nonce=\"nonce123\""),
            )
        val header = auth.header("rtsp://camera.local/Streaming/Channels/101", "viewer", "test-pass")

        assertTrue(header.startsWith("Digest "))
        assertTrue(header.contains("response=\"f17117bfc8e6a5faa9416896a853a84c\""))
        assertFalse(header.contains("test-pass"))
    }

    @Test
    fun supportsBasicAndDigestQopAuth() {
        val basic = RtspDiscoveryAuth.parse(listOf("Basic realm=\"camera\""))
        assertEquals("Basic dTpw", basic.header("rtsp://camera.local/stream", "u", "p"))
        val digest = RtspDiscoveryAuth.parse(listOf("Digest realm=\"cam,era\", nonce=\"nonce\", qop=\"auth,auth-int\""))
        val header = digest.header("rtsp://camera.local/stream", "u", "p")
        assertTrue(header.contains("realm=\"cam,era\""))
        assertTrue(header.contains("qop=auth, nc=00000001, cnonce=\""))
        assertTrue(digest.header("rtsp://camera.local/stream", "u", "p").contains("nc=00000002"))
    }

    @Test
    fun rejectsUnsupportedAuthenticationAndInvalidResponses() {
        assertThrows(DiscoveryException::class.java) {
            RtspDiscoveryAuth.parse(listOf("Digest realm=\"camera\", nonce=\"n\", algorithm=SHA-256"))
        }
        val invalid =
            listOf(
                "RTSP/1.0 200 OK\r\nCSeq: 2\r\n\r\n",
                "RTSP/1.0 200 OK\r\nCSeq: 1\r\nContent-Length: 32769\r\n\r\n",
                "RTSP/1.0 200 OK\r\nCSeq: 1\r\nContent-Length: 5\r\n\r\nab",
                "RTSP/1.0 200 OK\r\nCSeq: 1\r\nX-Long: ${"z".repeat(8192)}\r\n\r\n",
            )
        invalid.forEach { response ->
            assertThrows(DiscoveryException::class.java) {
                response.byteInputStream().use { readDiscoveryResponse(1, it::read) }
            }
        }
    }

    @Test
    fun realmProbeSendsNoCredentialsAndAcceptsOnlyDigest() {
        ServerSocket(0, 4, InetAddress.getByName("127.0.0.1")).use { server ->
            val executor = Executors.newSingleThreadExecutor()
            try {
                server.soTimeout = 3000
                val recorder =
                    executor.submit {
                        val challenges =
                            listOf(
                                "Digest realm=\"camera\", nonce=\"one\"",
                                "Digest realm=\"camera\", nonce=\"two\"",
                                "Basic realm=\"camera\"",
                                "Digest realm=\"camera\", nonce=\"two\", Basic realm=\"camera\"",
                            )
                        challenges.forEach { challenge ->
                            server.accept().use { socket ->
                                socket.soTimeout = 3000
                                val input = socket.getInputStream().bufferedReader()
                                assertTrue(input.readLine().endsWith("/front%2Fdoor RTSP/1.0"))
                                val headers = input.lineSequence().takeWhile { it.isNotEmpty() }.toList()
                                assertFalse(headers.any { it.startsWith("Authorization:") })
                                val status = "RTSP/1.0 401 Unauthorized\r\nCSeq: 1\r\n"
                                val response = "${status}WWW-Authenticate: $challenge\r\n\r\n"
                                socket.getOutputStream().write(response.toByteArray())
                            }
                        }
                    }
                val url = "rtsp://127.0.0.1:${server.localPort}/front%2Fdoor"
                val digest = "ad40ee899779f37db707432ca4022fa6f1902632fd21f8337bec4e905f40c1e4"
                assertEquals(digest, HikvisionDiscovery.digestRealmHash(url))
                assertEquals(digest, HikvisionDiscovery.digestRealmHash(url))
                assertEquals(null, HikvisionDiscovery.digestRealmHash(url))
                assertEquals(null, HikvisionDiscovery.digestRealmHash(url))
                recorder.get(5, TimeUnit.SECONDS)
            } finally {
                executor.shutdownNow()
            }
        }
    }

    @Test
    fun compositeProbeTestsOnlyChannel001AndReturnsNullWhenMissing() {
        ServerSocket(0, 2, InetAddress.getByName("127.0.0.1")).use { server ->
            val executor = Executors.newSingleThreadExecutor()
            try {
                server.soTimeout = 3000
                val recorder =
                    executor.submit {
                        val available = "v=0\r\nm=video 0 RTP/AVP 96\r\na=rtpmap:96 H264/90000\r\n"
                        val missing = "RTSP/1.0 404 Not Found\r\nCSeq: 1\r\n\r\n"
                        val ok = "RTSP/1.0 200 OK\r\nCSeq: 1\r\nContent-Length: ${available.length}\r\n"
                        listOf("$ok\r\n$available", missing).forEach { response ->
                            server.accept().use { socket ->
                                socket.soTimeout = 3000
                                val input = socket.getInputStream().bufferedReader()
                                assertTrue(input.readLine().endsWith("/Streaming/Channels/001 RTSP/1.0"))
                                input.lineSequence().takeWhile { it.isNotEmpty() }.toList()
                                socket.getOutputStream().write(response.toByteArray())
                            }
                        }
                    }

                val composite = HikvisionDiscovery.discoverComposite("127.0.0.1", server.localPort, "viewer", "test")
                assertEquals("All cameras", composite?.name)
                assertEquals("rtsp://127.0.0.1:${server.localPort}/Streaming/Channels/001", composite?.mainUrl)
                assertEquals("", composite?.subUrl)
                assertEquals("", composite?.username)
                assertEquals("", composite?.password)
                val absent = HikvisionDiscovery.discoverComposite("127.0.0.1", server.localPort, "viewer", "test")
                assertEquals(null, absent)
                recorder.get(5, TimeUnit.SECONDS)
            } finally {
                executor.shutdownNow()
            }
        }
    }

    @Test
    fun confirmsOnlyVideoRoutesForSelectedNonContiguousChannelsAndReturnsNoCredentials() {
        ServerSocket(0, 6, InetAddress.getByName("127.0.0.1")).use { server ->
            val executor = Executors.newSingleThreadExecutor()
            try {
                server.soTimeout = 3000
                val recorder =
                    executor.submit {
                        listOf(101, 102, 701, 702, 2501, 2502).forEachIndexed { index, channel ->
                            server.accept().use { socket ->
                                socket.soTimeout = 3000
                                val input = socket.getInputStream().bufferedReader()
                                assertTrue(input.readLine().contains("/Streaming/Channels/$channel"))
                                input.lineSequence().takeWhile { it.isNotEmpty() }.toList()
                                val output = socket.getOutputStream()
                                val cseq =
                                    if (index == 0) {
                                        output.write(
                                            (
                                                "RTSP/1.0 401 Unauthorized\r\nCSeq: 1\r\n" +
                                                    "WWW-Authenticate: Digest realm=\"camera\", " +
                                                    "nonce=\"nonce123\"\r\n\r\n"
                                            ).toByteArray(),
                                        )
                                        assertTrue(input.readLine().startsWith("DESCRIBE "))
                                        assertTrue(
                                            input
                                                .lineSequence()
                                                .takeWhile { it.isNotEmpty() }
                                                .any { it.startsWith("Authorization: Digest ") },
                                        )
                                        2
                                    } else {
                                        1
                                    }
                                val media = if (channel == 101 || channel == 2502) "m=video 0 RTP/AVP 96\r\n" else ""
                                val sdp = "v=0\r\n$media"
                                val headers = "RTSP/1.0 200 OK\r\nCSeq: $cseq\r\nContent-Length: ${sdp.length}\r\n"
                                output.write("$headers\r\n$sdp".toByteArray())
                            }
                        }
                    }
                val selected = listOf(1, 7, 25, 7)
                val cameras =
                    HikvisionDiscovery.discover("127.0.0.1", server.localPort, "viewer", "test-pass", selected)
                recorder.get(5, TimeUnit.SECONDS)

                assertEquals(2, cameras.size)
                assertEquals(listOf("Camera 1", "Camera 25"), cameras.map(CameraConfig::name))
                assertTrue(cameras[0].mainUrl.endsWith("/101"))
                assertEquals("", cameras[0].subUrl)
                assertEquals("", cameras[1].mainUrl)
                assertTrue(cameras[1].subUrl.endsWith("/2502"))
                assertTrue(cameras.all { it.username.isEmpty() && it.password.isEmpty() })
            } finally {
                executor.shutdownNow()
            }
        }
    }
}
