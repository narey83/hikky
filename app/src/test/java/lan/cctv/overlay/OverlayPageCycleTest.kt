package lan.cctv.overlay

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OverlayPageCycleTest {
    @Test
    fun disabledCyclingSchedulesNothing() {
        val fixture = Fixture()
        fixture.cycle.reschedule()
        assertTrue(fixture.jobs.isEmpty())
    }

    @Test
    fun repeatedManualChangesResetTheFullDwellWithoutCreatingDuplicateTimers() {
        val fixture = Fixture()
        fixture.interval = PageCycleInterval.TEN_SECONDS
        fixture.cycle.reschedule()
        fixture.interval = PageCycleInterval.THIRTY_SECONDS
        fixture.cycle.reschedule()
        assertEquals(listOf(30_000L), fixture.jobs.values.toList())
        fixture.fire()
        assertEquals(1, fixture.advances)
        assertTrue(fixture.jobs.isEmpty())
    }

    @Test
    fun delayedTickRechecksEligibilityAndWakeArmsAFreshTimer() {
        val fixture = Fixture()
        fixture.interval = PageCycleInterval.TEN_SECONDS
        fixture.cycle.reschedule()
        fixture.interval = PageCycleInterval.OFF
        fixture.fire()
        assertEquals(0, fixture.advances)

        fixture.interval = PageCycleInterval.TEN_SECONDS
        fixture.cycle.reschedule()
        assertEquals(listOf(10_000L), fixture.jobs.values.toList())
        fixture.cycle.cancel()
        assertTrue(fixture.jobs.isEmpty())
    }

    private class Fixture {
        var interval = PageCycleInterval.OFF
        var advances = 0
        val jobs = mutableMapOf<Runnable, Long>()
        val cycle =
            OverlayPageCycle(
                postDelayed = { task, delay -> jobs[task] = delay },
                removeCallbacks = { jobs.remove(it) },
                interval = { interval },
                advance = { advances++ },
            )

        fun fire() {
            val task = jobs.keys.single()
            jobs.remove(task)
            task.run()
        }
    }
}
