package lan.cctv.overlay

import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.util.concurrent.Executors

class DebugLogsActivity : Activity() {
    private val handler = Handler(Looper.getMainLooper())
    private val files = Executors.newSingleThreadExecutor()
    private var selectedLevel: HikkyLogLevel? = null
    private var rendered: List<HikkyLogEntry>? = null
    private lateinit var live: CheckBox
    private lateinit var count: TextView
    private lateinit var lines: TextView
    private val tick =
        object : Runnable {
            override fun run() {
                refresh()
                handler.postDelayed(this, REFRESH_MS)
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root =
            settingsColumn(this).apply {
                val padding = (PAGE_PADDING_DP * resources.displayMetrics.density).toInt()
                setPadding(padding, padding, padding, padding)
            }
        root.addView(
            TextView(this).apply {
                setText(R.string.debug_logs_title)
                textSize = TITLE_SP
            },
        )
        root.addView(
            debugLogFilters(this) { level ->
                selectedLevel = level
                refresh()
            },
        )
        live =
            CheckBox(this).apply {
                setText(R.string.debug_logs_live)
                isChecked = true
                setOnCheckedChangeListener { _, enabled -> setUpdates(enabled) }
            }
        root.addView(
            LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                addView(live)
                button(getString(R.string.debug_logs_refresh), ::refresh)
                button(getString(R.string.debug_logs_clear), ::confirmClear)
                button(getString(R.string.debug_logs_export), ::chooseExport)
            },
        )
        count = TextView(this)
        root.addView(count)

        lines = TextView(this)
        val scroll =
            ScrollView(this).apply {
                isFocusable = true
                addView(lines)
            }
        root.addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(root)
        refresh()
    }

    override fun onResume() {
        super.onResume()
        setUpdates(live.isChecked)
    }

    override fun onPause() {
        handler.removeCallbacks(tick)
        super.onPause()
    }

    override fun onDestroy() {
        files.shutdown()
        super.onDestroy()
    }

    private fun setUpdates(enabled: Boolean) {
        handler.removeCallbacks(tick)
        if (enabled) handler.post(tick)
    }

    private fun refresh() {
        val entries = HikkyLog.snapshot()
        val shown = entries.filter { selectedLevel == null || it.level == selectedLevel }.asReversed()
        count.text = getString(R.string.debug_logs_count, shown.size, entries.size)
        if (shown != rendered) {
            rendered = shown
            lines.text =
                shown
                    .joinToString("\n", transform = HikkyLogEntry::asText)
                    .ifEmpty { getString(R.string.debug_logs_empty) }
        }
    }

    private fun confirmClear() {
        AlertDialog
            .Builder(this)
            .setTitle(R.string.debug_logs_clear_title)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.debug_logs_clear) { _, _ ->
                HikkyLog.clear()
                refresh()
            }.show()
    }

    private fun chooseExport() {
        val request =
            Intent(Intent.ACTION_CREATE_DOCUMENT)
                .setType("text/plain")
                .addCategory(Intent.CATEGORY_OPENABLE)
                .putExtra(Intent.EXTRA_LOCAL_ONLY, true)
                .putExtra(Intent.EXTRA_TITLE, "hikky-diagnostics.txt")
        try {
            startActivityForResult(request, EXPORT_REQUEST)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, R.string.debug_logs_export_unavailable, Toast.LENGTH_LONG).show()
        }
    }

    override fun onActivityResult(
        requestCode: Int,
        resultCode: Int,
        data: Intent?,
    ) {
        super.onActivityResult(requestCode, resultCode, data)
        val document = data?.data ?: return
        if (requestCode == EXPORT_REQUEST && resultCode == RESULT_OK && document.scheme == "content") {
            writeExport(document)
        }
    }

    private fun writeExport(destination: Uri) {
        val snapshot = HikkyLog.snapshot()
        val resolver = contentResolver
        files.execute {
            val saved =
                runCatching {
                    checkNotNull(resolver.openOutputStream(destination, "wt")).bufferedWriter().use { writer ->
                        snapshot.forEach {
                            writer.write(it.asText())
                            writer.newLine()
                        }
                    }
                }.isSuccess
            runOnUiThread {
                if (!isDestroyed) {
                    val message = if (saved) R.string.debug_logs_exported else R.string.debug_logs_export_failed
                    Toast.makeText(this, message, Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private companion object {
        const val PAGE_PADDING_DP = 20
        const val TITLE_SP = 28f
        const val REFRESH_MS = 1000L
        const val EXPORT_REQUEST = 702
    }
}

private fun debugLogFilters(
    context: Context,
    onSelection: (HikkyLogLevel?) -> Unit,
): RadioGroup =
    RadioGroup(context).apply {
        orientation = LinearLayout.HORIZONTAL
        val levels =
            listOf(
                R.string.debug_logs_all to null,
                R.string.debug_logs_debug to HikkyLogLevel.DEBUG,
                R.string.debug_logs_warning to HikkyLogLevel.WARNING,
                R.string.debug_logs_error to HikkyLogLevel.ERROR,
            )
        levels.forEach { (label, level) ->
            val filter =
                RadioButton(context).apply {
                    id = android.view.View.generateViewId()
                    setText(label)
                    setOnClickListener { onSelection(level) }
                }
            addView(filter)
            if (level == null) {
                check(filter.id)
                filter.requestFocus()
            }
        }
    }
