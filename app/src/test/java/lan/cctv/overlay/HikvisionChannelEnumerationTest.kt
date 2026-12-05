package lan.cctv.overlay

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.cert.Certificate
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLHandshakeException

class HikvisionChannelEnumerationTest {
    @Test
    fun mapsOnlyDirectStreamIdsAndCoalescesMainAndSubstream() {
        val xml =
            """
            <h:StreamingChannelList xmlns:h="http://www.isapi.org/ver20/XMLSchema" xmlns:x="urn:foreign">
              <!-- Recorder metadata -->
              <h:StreamingChannel><h:id>101</h:id><h:Video><h:id>801</h:id></h:Video></h:StreamingChannel>
              <h:StreamingChannel><h:id>102</h:id></h:StreamingChannel>
              <h:StreamingChannel><h:id>2503</h:id></h:StreamingChannel>
              <h:StreamingChannel><h:id>001</h:id></h:StreamingChannel>
              <h:StreamingChannel><h:id>2600</h:id></h:StreamingChannel>
              <h:StreamingChannel><h:id>-601</h:id></h:StreamingChannel>
              <h:StreamingChannel><h:id><h:number>301</h:number></h:id></h:StreamingChannel>
              <h:StreamingChannel><h:id>901</h:id><h:id>1001</h:id></h:StreamingChannel>
              <h:StreamingChannel><x:id>501</x:id></h:StreamingChannel>
              <x:StreamingChannel><x:id>601</x:id></x:StreamingChannel>
            </h:StreamingChannelList>
            """.trimIndent()

        assertEquals(listOf(1, 25), HikvisionChannelEnumeration.parse(xml))
    }

    @Test
    fun rejectsExternalEntitiesWrongRootAndOversizedXml() {
        val entity = """<!DOCTYPE a [<!ENTITY x SYSTEM "file:///fixture">]>"""
        val documents =
            listOf(
                "$entity<StreamingChannelList>&x;</StreamingChannelList>",
                "<ResponseStatus>${channelList(101)}</ResponseStatus>",
                " ".repeat(HikvisionChannelEnumeration.MAX_RESPONSE_BYTES + 1),
            )

        assertTrue(documents.all { HikvisionChannelEnumeration.parse(it).isEmpty() })
    }

    @Test
    fun challengesBeforeDigestGetAndCombinesTheTwoChannelLists() {
        val requests = mutableListOf<FixtureConnection>()
        val standardChannels = channelList(301, 102).encodeToByteArray()
        val proxyChannels = channelList(102, 2501).encodeToByteArray()
        val ids =
            HikvisionChannelEnumeration.list("127.0.0.1", 8443, PlaybackCredentials("readonly", "fixture")) { url ->
                val response =
                    when (requests.size) {
                        0 -> FixtureConnection(url, HttpURLConnection.HTTP_UNAUTHORIZED, challenges = DIGEST)
                        1 -> FixtureConnection(url, HttpURLConnection.HTTP_OK, standardChannels)
                        else -> FixtureConnection(url, HttpURLConnection.HTTP_OK, proxyChannels)
                    }
                response.also(requests::add)
            }

        assertEquals(listOf(1, 3, 25), ids)
        assertEquals(listOf(STREAMING, STREAMING, STREAMING_PROXY), requests.map { it.url.path })
        assertTrue(requests.all { it.requestMethod == "GET" && it.url.protocol == "https" && it.url.port == 8443 })
        assertTrue(requests.all { it.readTimeout > 0 && it.connectTimeout > 0 && it.disconnected })
        assertTrue(requests.none(FixtureConnection::getInstanceFollowRedirects))
        assertEquals(null, requests[0].getRequestProperty("Authorization"))
        val digest = requests[1].getRequestProperty("Authorization")
        assertTrue(digest.contains("uri=\"$STREAMING\""))
        assertTrue(digest.contains("response=\"89b2b0f19afb8fa260ec9529b056012c\""))
        assertFalse(digest.contains("fixture"))
        assertEquals(null, requests[2].getRequestProperty("Authorization"))
    }

    @Test
    fun skipsUnapprovedAddressesAndReturnsNoCandidatesForDeniedTlsOrRedirects() {
        var opened = 0
        for (host in listOf("camera.local", "203.0.113.80", "127.1")) {
            val ids =
                HikvisionChannelEnumeration.list(host, 443, PlaybackCredentials()) { url ->
                    opened++
                    FixtureConnection(url, HttpURLConnection.HTTP_OK, channelList(101).encodeToByteArray())
                }
            assertTrue(ids.isEmpty())
        }
        assertEquals(0, opened)

        val untrusted =
            HikvisionChannelEnumeration.list("127.0.0.1", 443, PlaybackCredentials()) {
                throw SSLHandshakeException("Untrusted test certificate")
            }
        val redirects = mutableListOf<FixtureConnection>()
        val redirect =
            HikvisionChannelEnumeration.list("127.0.0.1", 443, PlaybackCredentials()) { url ->
                FixtureConnection(url, HttpURLConnection.HTTP_MOVED_TEMP).also(redirects::add)
            }
        assertTrue(untrusted.isEmpty())
        assertTrue(redirect.isEmpty())
        assertTrue(redirects.none(FixtureConnection::getInstanceFollowRedirects))
    }

    @Test
    fun boundsResponsesWithAndWithoutContentLength() {
        val opened = mutableListOf<FixtureConnection>()
        val body = ByteArray(HikvisionChannelEnumeration.MAX_RESPONSE_BYTES + 1)
        val ids =
            HikvisionChannelEnumeration.list("127.0.0.1", 443, PlaybackCredentials()) { url ->
                val length = if (opened.isEmpty()) body.size else -1
                FixtureConnection(url, HttpURLConnection.HTTP_OK, body, length).also(opened::add)
            }

        assertTrue(ids.isEmpty())
        assertEquals(listOf(false, true), opened.map(FixtureConnection::bodyOpened))
        assertTrue(opened.all(FixtureConnection::disconnected))
    }

    @Test
    fun rejectsMalformedCredentialsBeforeOpeningTheRecorderConnection() {
        var opened = 0
        val credentials = PlaybackCredentials("incorrect:username", "fixture")
        val ids =
            HikvisionChannelEnumeration.list("127.0.0.1", 443, credentials) { url ->
                opened++
                FixtureConnection(url, HttpURLConnection.HTTP_OK)
            }

        assertTrue(ids.isEmpty())
        assertEquals(0, opened)
    }

    private fun channelList(vararg ids: Int): String =
        ids.joinToString(separator = "", prefix = "<StreamingChannelList>", postfix = "</StreamingChannelList>") {
            "<StreamingChannel><id>$it</id></StreamingChannel>"
        }

    private class FixtureConnection(
        url: URL,
        private val status: Int,
        private val bytes: ByteArray = byteArrayOf(),
        private val declaredLength: Int = bytes.size,
        private val challenges: List<String> = emptyList(),
    ) : HttpsURLConnection(url) {
        var disconnected = false
            private set
        var bodyOpened = false
            private set

        override fun getResponseCode(): Int = status

        override fun getContentLength(): Int = declaredLength

        override fun getHeaderFields(): Map<String, List<String>> = mapOf("WWW-Authenticate" to challenges)

        override fun getInputStream(): InputStream {
            bodyOpened = true
            return bytes.inputStream()
        }

        override fun connect() = Unit

        override fun disconnect() {
            disconnected = true
        }

        override fun usingProxy(): Boolean = false

        override fun getCipherSuite(): String = "fixture"

        override fun getLocalCertificates(): Array<Certificate>? = null

        override fun getServerCertificates(): Array<Certificate> = emptyArray()
    }

    private companion object {
        const val STREAMING = "/ISAPI/Streaming/channels"
        const val STREAMING_PROXY = "/ISAPI/ContentMgmt/StreamingProxy/channels"
        val DIGEST = listOf("Digest realm=\"recorder\", nonce=\"n123\"")
    }
}
