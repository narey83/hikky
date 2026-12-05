package lan.cctv.overlay

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class PlaybackSlotPoolTest {
    @Test
    fun heldSlotsRemainOccupiedUntilNativeReleaseFinishes() {
        val pool = PlaybackSlotPool(2)
        val first = requireNotNull(pool.tryAcquire())
        val second = requireNotNull(pool.tryAcquire())
        assertNull(pool.tryAcquire())
        first.close()
        first.close()
        val replacement = requireNotNull(pool.tryAcquire())
        assertNull(pool.tryAcquire())
        replacement.close()
        second.close()
        assertNotNull(pool.tryAcquire())
        assertNotNull(pool.tryAcquire())
        assertNull(pool.tryAcquire())
    }
}
