package lan.cctv.backup

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle

class BackupActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (callingPackage != "lan.cctv.overlay" || intent.type != "application/json") {
            finish()
            return
        }

        val exporting = intent.action == Intent.ACTION_CREATE_DOCUMENT
        if (!exporting && intent.action != Intent.ACTION_OPEN_DOCUMENT) {
            finish()
            return
        }
        val hasBackup = BackupProvider.file(this).length() in 1..BackupProvider.MAX_BYTES
        if (!exporting && !hasBackup) {
            AlertDialog.Builder(this)
                .setMessage("There is no Hikky backup on this TV.")
                .setPositiveButton("OK") { _, _ -> finish() }
                .setOnCancelListener { finish() }
                .show()
            return
        }

        val title = when {
            !exporting -> "Open Hikky backup"
            hasBackup -> "Replace Hikky backup"
            else -> "Save Hikky backup"
        }
        val grant = if (exporting) Intent.FLAG_GRANT_WRITE_URI_PERMISSION else Intent.FLAG_GRANT_READ_URI_PERMISSION
        AlertDialog.Builder(this)
            .setTitle(title)
            .setMessage("The backup stays on this TV and does not contain camera passwords.")
            .setNegativeButton("Cancel") { _, _ -> finish() }
            .setPositiveButton(if (exporting) "Save" else "Open") { _, _ ->
                setResult(RESULT_OK, Intent().setData(BackupProvider.URI).addFlags(grant))
                finish()
            }
            .setOnCancelListener { finish() }
            .show()
    }
}
