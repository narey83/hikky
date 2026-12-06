package lan.cctv.overlay

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SetupRtspPortTest {
    @Test
    fun keepsConfiguredPortWhenItSpeaksRtsp() {
        val attempted = mutableListOf<Int>()
        assertEquals(8554, selectSetupRtspPort(8554) { attempted.add(it) })
        assertEquals(listOf(8554), attempted)
    }

    @Test
    fun triesStandardPortWhenConfiguredOneDoesNotSpeakRtsp() {
        val attempted = mutableListOf<Int>()
        val selected =
            selectSetupRtspPort(8554) { port ->
                attempted.add(port)
                port == 554
            }
        assertEquals(554, selected)
        assertEquals(listOf(8554, 554), attempted)
    }

    @Test
    fun probesStandardPortOnceAndReportsFailure() {
        val attempted = mutableListOf<Int>()
        assertNull(
            selectSetupRtspPort(554) { port ->
                attempted.add(port)
                false
            },
        )
        assertEquals(listOf(554), attempted)
    }
}
