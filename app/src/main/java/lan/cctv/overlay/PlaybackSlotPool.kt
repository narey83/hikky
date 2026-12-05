package lan.cctv.overlay

import java.util.concurrent.Semaphore
import java.util.concurrent.atomic.AtomicBoolean

/** Counts players until native teardown completes, including sessions from a previous page. */
internal class PlaybackSlotPool(
    maximum: Int,
) {
    private val permits = Semaphore(maximum)

    fun tryAcquire(): Lease? = if (permits.tryAcquire()) Lease(permits) else null

    class Lease internal constructor(
        private val permits: Semaphore,
    ) : AutoCloseable {
        private val returned = AtomicBoolean()

        override fun close() {
            if (returned.compareAndSet(false, true)) permits.release()
        }
    }
}
