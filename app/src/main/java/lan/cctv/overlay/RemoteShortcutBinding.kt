package lan.cctv.overlay

import android.app.AlertDialog
import android.content.Context
import android.view.KeyEvent

internal object RemoteShortcutBinding {
    private const val FILE = "remote_shortcut_binding"
    private const val KEY = "key_code"

    fun selected(context: Context): Int? {
        val saved = context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getInt(KEY, KeyEvent.KEYCODE_UNKNOWN)
        return saved.takeIf(::canAssignRemoteKey)
    }

    fun label(context: Context): String {
        val code = selected(context) ?: if (context.isFireTv()) KeyEvent.KEYCODE_MENU else KeyEvent.KEYCODE_PROG_BLUE
        return when (code) {
            KeyEvent.KEYCODE_PROG_RED -> "Red"
            KeyEvent.KEYCODE_PROG_GREEN -> "Green"
            KeyEvent.KEYCODE_PROG_YELLOW -> "Yellow"
            KeyEvent.KEYCODE_PROG_BLUE -> "Blue"
            KeyEvent.KEYCODE_MENU -> "Menu"
            else -> KeyEvent.keyCodeToString(code).removePrefix("KEYCODE_").replace('_', ' ')
        }
    }

    fun matches(
        context: Context,
        event: KeyEvent,
        fireTv: Boolean,
    ): Boolean = isShortcutKey(event.keyCode, event.scanCode, fireTv, selected(context))

    fun choose(context: Context) {
        val preferences = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        val dialog =
            AlertDialog
                .Builder(context)
                .setTitle(R.string.remote_button_choose)
                .setMessage(context.getString(R.string.remote_button_prompt, label(context)))
                .setNegativeButton(android.R.string.cancel, null)
                .setNeutralButton(R.string.remote_button_default) { _, _ -> preferences.edit().remove(KEY).apply() }
                .create()
        val capture =
            RemoteButtonCapture({ dialog.window?.decorView?.hasWindowFocus() == true }) { code ->
                preferences.edit().putInt(KEY, code).apply()
                dialog.dismiss()
                context.notifyUser(context.getString(R.string.remote_button_changed, label(context)))
            }
        activeCapture = capture
        dialog.setOnKeyListener { _, _, event -> capture.key(event) }
        dialog.setOnDismissListener { if (activeCapture === capture) activeCapture = null }
        dialog.show()
    }

    var activeCapture: RemoteButtonCapture? = null
        private set
}

internal fun canAssignRemoteKey(code: Int): Boolean =
    code in KeyEvent.KEYCODE_PROG_RED..KeyEvent.KEYCODE_PROG_BLUE ||
        code in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 ||
        code in assignableRemoteKeys

private val assignableRemoteKeys =
    setOf(
        KeyEvent.KEYCODE_MENU,
        KeyEvent.KEYCODE_GUIDE,
        KeyEvent.KEYCODE_INFO,
        KeyEvent.KEYCODE_CAPTIONS,
        KeyEvent.KEYCODE_TV_TELETEXT,
        KeyEvent.KEYCODE_CHANNEL_UP,
        KeyEvent.KEYCODE_CHANNEL_DOWN,
        KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
        KeyEvent.KEYCODE_MEDIA_PLAY,
        KeyEvent.KEYCODE_MEDIA_PAUSE,
        KeyEvent.KEYCODE_MEDIA_PREVIOUS,
        KeyEvent.KEYCODE_MEDIA_NEXT,
        KeyEvent.KEYCODE_MEDIA_REWIND,
        KeyEvent.KEYCODE_MEDIA_FAST_FORWARD,
        KeyEvent.KEYCODE_BOOKMARK,
        KeyEvent.KEYCODE_DVR,
    )

internal class RemoteButtonCapture(
    private val isFocused: () -> Boolean,
    private val onChoice: (Int) -> Unit,
) {
    private var downTime: Long? = null
    private var keyCode: Int? = null

    fun key(event: KeyEvent): Boolean {
        val code =
            if (event.keyCode == KeyEvent.KEYCODE_UNKNOWN && event.scanCode == LINUX_BLUE_SCAN_CODE) {
                KeyEvent.KEYCODE_PROG_BLUE
            } else {
                event.keyCode
            }
        if (!isFocused() || !canAssignRemoteKey(code)) return false
        when (event.action) {
            KeyEvent.ACTION_DOWN -> {
                if (event.repeatCount == 0) {
                    downTime = event.downTime
                    keyCode = code
                }
            }
            KeyEvent.ACTION_UP -> {
                if (keyCode == code && downTime == event.downTime && !event.isCanceled) onChoice(code)
            }
        }
        return true
    }
}
