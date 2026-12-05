package lan.cctv.overlay

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class HikkyLogTest {
    @Test
    fun retainsNewestEntriesAndClearsWithoutMutatingSnapshots() {
        val history = HikkyLogHistory(capacity = 2) { 0 }
        history.append(HikkyLogLevel.DEBUG, "CctvTest", "event=started")
        history.append(HikkyLogLevel.WARNING, "CctvTest", "event=retry")
        history.append(HikkyLogLevel.ERROR, "CctvTest", "event=failed")
        val snapshot = history.snapshot()
        assertEquals(listOf(HikkyLogLevel.WARNING, HikkyLogLevel.ERROR), snapshot.map(HikkyLogEntry::level))
        assertTrue(snapshot.first().asText().startsWith("1970-01-01T00:00:00Z WARNING [CctvTest]"))
        history.clear()
        assertTrue(history.snapshot().isEmpty())
        assertEquals(2, snapshot.size)
    }

    @Test
    fun redactsSecretsAddressesAndLineBreaks() {
        val history = HikkyLogHistory(capacity = 4)
        val url = history.append(HikkyLogLevel.ERROR, "CctvTest", "input=rtsp://fixture:fixture@192.168.1.6")
        val auth = history.append(HikkyLogLevel.WARNING, "CctvTest", "Authorization: Digest fixture")
        val privateData =
            history.append(
                HikkyLogLevel.DEBUG,
                "not a tag",
                "peer=192.168.1.6 mac=00:11:22:33:44:55 ipv6=fd00::2\nnext",
            )
        assertEquals("[redacted]", url.message)
        assertEquals("[redacted]", auth.message)
        assertEquals("Hikky", privateData.tag)
        assertEquals("peer=[redacted] mac=[redacted] ipv6=[redacted] next", privateData.message)
        assertFalse(history.snapshot().joinToString().contains("fixture"))
        val oversized = history.append(HikkyLogLevel.DEBUG, "CctvTest", "a".repeat(1000))
        assertEquals("[redacted]", oversized.message)
    }

    @Test
    fun concurrentWritersStayWithinCapacity() {
        val history = HikkyLogHistory(capacity = 32)
        val workers = Executors.newFixedThreadPool(4)
        try {
            repeat(100) { index ->
                workers.execute { history.append(HikkyLogLevel.DEBUG, "CctvTest", "index=$index") }
            }
        } finally {
            workers.shutdown()
        }
        assertTrue(workers.awaitTermination(5, TimeUnit.SECONDS))
        val snapshot = history.snapshot()
        assertEquals(32, snapshot.size)
        assertEquals(32, snapshot.map(HikkyLogEntry::message).toSet().size)
    }
}
