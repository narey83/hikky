package lan.cctv.overlay

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

class ProofActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val content =
            LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                val padding = (CONTENT_PADDING_DP * resources.displayMetrics.density).toInt()
                setPadding(padding, padding, padding, padding)
            }
        content.addView(
            TextView(this).apply {
                setText(R.string.proof_title)
                textSize = TITLE_SIZE_SP
            },
        )
        content.addView(TextView(this).apply { setText(R.string.proof_description) })
        addButton(content, R.string.show_texture) { showOverlay(false) }.requestFocus()
        addButton(content, R.string.show_surface) { showOverlay(true) }
        addButton(content, R.string.hide_overlay) {
            stopService(Intent(this, ProofOverlayService::class.java))
        }
        addButton(content, R.string.grant_overlay, ::openPermissionSettings)
        setContentView(content)
    }

    private fun addButton(
        content: LinearLayout,
        label: Int,
        onClick: () -> Unit,
    ): Button =
        Button(this).apply {
            setText(label)
            setOnClickListener { onClick() }
            content.addView(this)
        }

    private fun showOverlay(useSurfaceView: Boolean) {
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, R.string.permission_missing, Toast.LENGTH_SHORT).show()
            return
        }
        startOverlayForegroundService(
            Intent(this, ProofOverlayService::class.java).apply {
                putExtra(ProofOverlayService.EXTRA_SURFACE_VIEW, useSurfaceView)
            },
        )
    }

    private fun openPermissionSettings() {
        try {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, R.string.permission_unavailable, Toast.LENGTH_LONG).show()
        }
    }

    private companion object {
        const val CONTENT_PADDING_DP = 24
        const val TITLE_SIZE_SP = 28f
    }
}
