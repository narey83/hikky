package lan.cctv.overlay

import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import java.util.concurrent.Executors

internal class SettingsDocuments(
    private val activity: Activity,
) {
    private val files = Executors.newSingleThreadExecutor()
    private val content = activity.contentResolver

    fun choose(request: Int) {
        val action = if (request == ACTION_IMPORT) Intent.ACTION_OPEN_DOCUMENT else Intent.ACTION_CREATE_DOCUMENT
        val intent =
            Intent(action)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType("application/json")
        if (request == ACTION_EXPORT) intent.putExtra(Intent.EXTRA_TITLE, "cctv-overlay.json")
        try {
            activity.startActivityForResult(intent, request)
        } catch (_: ActivityNotFoundException) {
            activity.notifyUser("This television has no document picker.")
        }
    }

    fun handleResult(
        request: Int,
        result: Int,
        document: Uri?,
        savedConfig: OverlayConfig,
        confirmImport: (OverlayConfig) -> Unit,
    ) {
        if (result != Activity.RESULT_OK || document?.scheme != "content") return
        when (request) {
            ACTION_IMPORT -> importConfig(document, confirmImport)
            ACTION_EXPORT -> exportConfig(document, savedConfig)
        }
    }

    fun close() {
        files.shutdownNow()
    }

    private fun importConfig(
        document: Uri,
        confirmImport: (OverlayConfig) -> Unit,
    ) {
        files.execute {
            val imported =
                runCatching {
                    val bytes =
                        checkNotNull(content.openInputStream(document)).use {
                            it.readNBytesCompat(MAX_CONFIG_BYTES)
                        }
                    CameraConfigJson.decode(bytes.decodeToString(throwOnInvalidSequence = true))
                }
            activity.runOnUiThread {
                if (!activity.isDestroyed) {
                    imported.onSuccess(confirmImport).onFailure {
                        activity.notifyUser("Could not import this configuration. Existing settings were preserved.")
                    }
                }
            }
        }
    }

    private fun exportConfig(
        document: Uri,
        savedConfig: OverlayConfig,
    ) {
        files.execute {
            val exported =
                runCatching {
                    val bytes = CameraConfigJson.encode(savedConfig).encodeToByteArray()
                    check(bytes.size <= MAX_CONFIG_BYTES)
                    checkNotNull(content.openOutputStream(document, "wt")).use { it.write(bytes) }
                }
            activity.runOnUiThread {
                if (!activity.isDestroyed) {
                    val message =
                        when {
                            exported.isSuccess -> "Configuration exported without credentials."
                            else -> "Export failed."
                        }

                    activity.notifyUser(message)
                }
            }
        }
    }

    companion object {
        const val ACTION_IMPORT = 1
        const val ACTION_EXPORT = 2
    }
}

internal fun Activity.confirmImport(
    imported: OverlayConfig,
    apply: () -> Unit,
) {
    AlertDialog
        .Builder(this)
        .setTitle("Replace saved settings?")
        .setMessage(
            "Import ${imported.cameras.size} cameras and overlay settings. " +
                "Enter camera credentials again after import.",
        ).setNegativeButton("Cancel", null)
        .setPositiveButton("Import") { _, _ -> apply() }
        .show()
}
