package lan.cctv.overlay

import android.content.Context
import android.graphics.Color
import android.view.View
import android.widget.TextView
import java.text.NumberFormat
import kotlin.math.roundToInt

internal data class GeekStream(
    val name: String,
    val profile: String,
    val state: String,
    val decoder: String?,
    val fps: Double?,
    val bandwidthKbps: Int?,
    val dropped: Int?,
    val attempts: Int,
    val startupMs: Long?,
) {
    override fun toString(): String = "GeekStream(redacted)"
}

internal data class GeekSnapshot(
    val cpuPercent: Int?,
    val memoryMiB: Int?,
    val streams: List<GeekStream>,
)

internal class GeekView(
    context: Context,
) : TextView(context) {
    private val rateFormat =
        NumberFormat.getNumberInstance(resources.configuration.locales[0]).apply {
            maximumFractionDigits = 1
            minimumFractionDigits = 0
            isGroupingUsed = false
        }

    init {
        visibility = View.GONE
        setTextColor(Color.WHITE)
        setBackgroundColor(PANEL_COLOR)
        textSize = BASE_TEXT_SP
        val horizontalPadding = (resources.displayMetrics.density * HORIZONTAL_PADDING_DP).roundToInt()
        val verticalPadding = (resources.displayMetrics.density * VERTICAL_PADDING_DP).roundToInt()
        setPadding(horizontalPadding, verticalPadding, horizontalPadding, verticalPadding)
    }

    fun render(snapshot: GeekSnapshot) {
        val content =
            buildString {
                val cpu = snapshot.cpuPercent.metric("%")
                val memory = snapshot.memoryMiB.metric(" MiB")
                append("Geek view · App CPU $cpu · App RAM $memory")
                if (snapshot.streams.isEmpty()) append("\nNo active streams")
                snapshot.streams.forEach { stream ->
                    append("\n\n")
                    appendStream(stream)
                }
            }
        if (text.toString() != content) text = content
    }

    private fun StringBuilder.appendStream(stream: GeekStream) {
        appendLine("${stream.name} · ${stream.profile} · ${stream.state}")
        val decoder = stream.decoder?.takeIf(String::isNotBlank) ?: UNAVAILABLE
        val rate = stream.fps?.takeIf(Double::isFinite)?.let { rateFormat.format(it) } ?: UNAVAILABLE
        val bandwidth = stream.bandwidthKbps.metric(" kbps")
        appendLine("Decoder $decoder · FPS $rate · Bitrate $bandwidth")
        val startup = stream.startupMs.metric(" ms")
        append("Drops ${stream.dropped ?: UNAVAILABLE} · Attempts ${stream.attempts} · Startup $startup")
    }

    private fun Any?.metric(unit: String): String = this?.let { "$it$unit" } ?: UNAVAILABLE

    private companion object {
        val PANEL_COLOR = 0xD90B151D.toInt()
        const val BASE_TEXT_SP = 12f
        const val HORIZONTAL_PADDING_DP = 10
        const val VERTICAL_PADDING_DP = 6
        const val UNAVAILABLE = "—"
    }
}
