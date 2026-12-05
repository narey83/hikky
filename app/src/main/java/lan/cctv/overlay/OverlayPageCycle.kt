package lan.cctv.overlay

private const val SHORT_INTERVAL_SECONDS = 10
private const val MEDIUM_INTERVAL_SECONDS = 30
private const val LONG_INTERVAL_SECONDS = 60

enum class PageCycleInterval(
    val seconds: Int,
) {
    OFF(0),
    TEN_SECONDS(SHORT_INTERVAL_SECONDS),
    THIRTY_SECONDS(MEDIUM_INTERVAL_SECONDS),
    SIXTY_SECONDS(LONG_INTERVAL_SECONDS),
}

internal class OverlayPageCycle(
    private val postDelayed: (Runnable, Long) -> Unit,
    private val removeCallbacks: (Runnable) -> Unit,
    private val interval: () -> PageCycleInterval,
    private val advance: () -> Unit,
) {
    private val tick = Runnable { if (interval() != PageCycleInterval.OFF) advance() }

    fun reschedule() {
        cancel()
        val seconds = interval().seconds
        if (seconds > 0) postDelayed(tick, seconds * MILLIS_PER_SECOND)
    }

    fun cancel() = removeCallbacks(tick)

    private companion object {
        const val MILLIS_PER_SECOND = 1_000L
    }
}
