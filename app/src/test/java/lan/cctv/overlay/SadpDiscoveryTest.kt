package lan.cctv.overlay

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.net.InetAddress

class SadpDiscoveryTest {
    @Test
    fun lanCandidateListCollapsesDuplicatesAndSkipsConflictingAddresses() {
        val first = SadpDevice("192.168.0.2", "first", "00:11:22:33:44:55")
        val second = first.copy(host = "192.168.0.8", serialNumber = "second")
        val conflict = first.copy(serialNumber = "conflict")
        assertEquals(listOf(first, second), uniqueSadpCandidates(listOf(second, first, first)))
        assertEquals(listOf(second), uniqueSadpCandidates(listOf(first, conflict, second)))
    }

    @Test
    fun readsIdentityFromTheReplySource() {
        assertEquals(
            SadpDevice("192.168.50.153", "RECORDER SERIAL 1234", "00:11:22:33:44:55"),
            SadpDiscovery.parseReply(reply, PROBE_UUID, sender),
        )
    }

    @Test
    fun rejectsUnrelatedOrForgedResponses() {
        assertNull(SadpDiscovery.parseReply(reply, "not-our-inquiry", sender))
        assertNull(SadpDiscovery.parseReply(reply, PROBE_UUID, InetAddress.getByName("192.168.50.154")))
        assertNull(SadpDiscovery.parseReply(reply, PROBE_UUID, InetAddress.getByName("203.0.113.1")))
        assertNull(SadpDiscovery.parseReply(reply.replace("inquiry", "update"), PROBE_UUID, sender))
    }

    @Test
    fun rejectsXmlDeclarationsWithEntitiesAndAmbiguousIdentity() {
        val external = """<!DOCTYPE ProbeMatch [<!ENTITY x SYSTEM "file:///fixture">]>"""
        assertNull(SadpDiscovery.parseReply(external + reply, PROBE_UUID, sender))
        val repeatedSerial = reply.replace("</DeviceSN>", "</DeviceSN><DeviceSN>SECOND</DeviceSN>")
        assertNull(SadpDiscovery.parseReply(repeatedSerial, PROBE_UUID, sender))
    }

    private val sender = InetAddress.getByName("192.168.50.153")
    private val reply =
        """
        <ProbeMatch>
          <Uuid>$PROBE_UUID</Uuid>
          <Types>inquiry</Types>
          <IPv4Address>192.168.50.153</IPv4Address>
          <DeviceSN>RECORDER SERIAL 1234</DeviceSN>
          <MAC>00-11-22-33-44-55</MAC>
        </ProbeMatch>
        """.trimIndent()

    private companion object {
        const val PROBE_UUID = "A90E5166-94FA-4BBC-A2A6-49475D43FA75"
    }
}
