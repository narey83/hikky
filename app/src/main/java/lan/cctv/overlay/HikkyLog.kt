package lan.cctv.overlay

import android.util.Log
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

internal enum class HikkyLogLevel(
    val priority: Int,
) {
    DEBUG(Log.DEBUG),
    WARNING(Log.WARN),
    ERROR(Log.ERROR),
}

internal data class HikkyLogEntry(
    val timestampMs: Long,
    val level: HikkyLogLevel,
    val tag: String,
    val message: String,
) {
    fun asText(): String {
        val pattern =
            if (timestampMs % MILLIS_PER_SECOND == 0L) "yyyy-MM-dd'T'HH:mm:ss'Z'" else "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'"
        val format = SimpleDateFormat(pattern, Locale.ROOT).apply { timeZone = TimeZone.getTimeZone("UTC") }
        return "${format.format(Date(timestampMs))} ${level.name} [$tag] $message"
    }
}

/** Only record app-authored events with safe, structured values. Keep throwables out of this API. */
internal object HikkyLog {
    private val history = HikkyLogHistory(capacity = 400)

    fun debug(
        tag: String,
        message: String,
    ) = record(HikkyLogLevel.DEBUG, tag, message)

    fun warn(
        tag: String,
        message: String,
    ) = record(HikkyLogLevel.WARNING, tag, message)

    fun error(
        tag: String,
        message: String,
    ) = record(HikkyLogLevel.ERROR, tag, message)

    fun snapshot(): List<HikkyLogEntry> = history.snapshot()

    fun clear() = history.clear()

    private fun record(
        level: HikkyLogLevel,
        tag: String,
        message: String,
    ) {
        val entry = history.append(level, tag, message)
        Log.println(entry.level.priority, entry.tag, entry.message)
    }
}

internal class HikkyLogHistory(
    private val capacity: Int,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val entries = ArrayDeque<HikkyLogEntry>()

    init {
        require(capacity > 0)
    }

    @Synchronized
    fun append(
        level: HikkyLogLevel,
        tag: String,
        message: String,
    ): HikkyLogEntry {
        val safeTag = if (tag.matches(validTag)) tag else FALLBACK_LOG_TAG
        val entry = HikkyLogEntry(now(), level, safeTag, redactLogMessage(message))
        if (entries.size == capacity) entries.removeFirst()
        entries.addLast(entry)
        return entry
    }

    @Synchronized
    fun snapshot(): List<HikkyLogEntry> = entries.toList()

    @Synchronized
    fun clear() = entries.clear()
}

private const val MILLIS_PER_SECOND = 1_000L
private const val FALLBACK_LOG_TAG = "Hikky"
private const val MAX_LOG_MESSAGE_CHARS = 400
private const val REDACTED = "[redacted]"
private val validTag = Regex("[A-Za-z0-9_.-]{1,40}")
private val secretMarker =
    Regex(
        "(?i)(?://|\\b(?:rtsp|rtsps|http|https|file|content):|" +
            "\\b(?:pass(?:word|wd)?|user(?:name)?|credentials?|authorization|" +
            "secret|token|nonce|realm|serial(?:number)?)" +
            "[\"']?\\s*[:=>]|\\b(?:Digest|Basic)\\s+[A-Za-z0-9])",
    )
private val privateAddress =
    Regex(
        "(?i)(?:\\b(?:[a-f0-9]{2}[:-]){5}[a-f0-9]{2}\\b|" +
            "\\b(?:[0-9]{1,3}\\.){3}[0-9]{1,3}\\b|" +
            "(?<![a-f0-9:])(?:[a-f0-9]{0,4}:){2,}[a-f0-9]{0,4}(?![a-f0-9:]))",
    )

private fun redactLogMessage(message: String): String {
    if (message.length > MAX_LOG_MESSAGE_CHARS || secretMarker.containsMatchIn(message)) return REDACTED
    val singleLine =
        buildString(message.length) {
            for (character in message) {
                val isSeparator = character == '\u2028' || character == '\u2029'
                append(if (character.isISOControl() || isSeparator) ' ' else character)
            }
        }
    return privateAddress.replace(singleLine, REDACTED)
}
