package lan.cctv.overlay

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.provider.Settings

private const val SETUP_PREFERENCES = "first-run-setup"
private const val SETUP_SEEN = "seen"

internal fun Activity.setupSeen(): Boolean {
    val preferences = getSharedPreferences(SETUP_PREFERENCES, Context.MODE_PRIVATE)
    return preferences.getBoolean(SETUP_SEEN, false)
}

internal fun Activity.showSetup(openCameras: () -> Unit) {
    val fields = settingsColumn(this)
    val dialog =
        AlertDialog
            .Builder(this)
            .setTitle(R.string.settings_setup_title)
            .setView(fields.scrollInDialog())
            .setNegativeButton(R.string.settings_setup_later, null)
            .create()
    val hasOverlay = Settings.canDrawOverlays(this)
    val overlayLabel = if (hasOverlay) R.string.settings_setup_overlay_granted else R.string.settings_setup_overlay
    fields.button(getString(overlayLabel), ::openOverlayPermission).apply {
        leadingIcon(R.drawable.ic_material_visibility)
        isEnabled = !hasOverlay
    }
    fields
        .button(getString(R.string.settings_setup_shortcut, getString(shortcutLabel())), ::showShortcutSettings)
        .leadingIcon(R.drawable.ic_material_settings)
    fields
        .button(getString(R.string.settings_setup_recorder)) {
            dialog.dismiss()
            openCameras()
        }.leadingIcon(R.drawable.ic_material_search)
    dialog.setOnDismissListener {
        getSharedPreferences(SETUP_PREFERENCES, Context.MODE_PRIVATE).edit().putBoolean(SETUP_SEEN, true).apply()
    }
    dialog.show()
}
