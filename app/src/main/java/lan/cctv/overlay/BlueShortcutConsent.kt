package lan.cctv.overlay

import android.content.Context

internal object BlueShortcutConsent {
    private const val FILE = "blue-shortcut"
    private const val GRANTED = "key-event-disclosure-accepted"

    private fun consentKey(context: Context): String = if (context.isFireTv()) "$GRANTED-menu" else GRANTED

    fun isGranted(context: Context): Boolean {
        val preferences = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        return preferences.getBoolean(consentKey(context), false)
    }

    fun grant(context: Context) {
        val preferences = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        preferences.edit().putBoolean(consentKey(context), true).apply()
    }
}
