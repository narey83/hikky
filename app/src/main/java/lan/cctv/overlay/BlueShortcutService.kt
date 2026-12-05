package lan.cctv.overlay

import android.accessibilityservice.AccessibilityService
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.KeyEvent
import android.view.ViewConfiguration
import android.view.accessibility.AccessibilityEvent

class BlueShortcutService : AccessibilityService() {
    private val fireTv by lazy { isFireTv() }
    private val press = BlueShortcutPress(ViewConfiguration.getLongPressTimeout().toLong())
    private val main = Handler(Looper.getMainLooper())
    private val settingsTimer =
        Runnable {
            if (Settings.canDrawOverlays(this) && press.openSettingsWhileHeld(SystemClock.uptimeMillis())) {
                openSettings()
            }
        }

    override fun onServiceConnected() {
        super.onServiceConnected()
        HikkyLog.debug(TAG, "event=blue_shortcut_connected")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() {
        cancelPress()
        HikkyLog.debug(TAG, "event=blue_shortcut_interrupted")
    }

    override fun onUnbind(intent: Intent?): Boolean {
        cancelPress()
        HikkyLog.debug(TAG, "event=blue_shortcut_disconnected")
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        cancelPress()
        super.onDestroy()
    }

    override fun onKeyEvent(event: KeyEvent): Boolean =
        when {
            !BlueShortcutConsent.isGranted(this) || !isShortcutKey(event.keyCode, event.scanCode, fireTv) -> false
            !Settings.canDrawOverlays(this) && !SettingsBlueShortcut.hasFocus() -> {
                cancelPress()
                false
            }
            event.action == KeyEvent.ACTION_DOWN -> onBlueDown(event)
            event.action == KeyEvent.ACTION_UP -> onBlueUp(event)
            else -> false
        }

    private fun cancelPress() {
        main.removeCallbacks(settingsTimer)
        press.reset()
    }

    private fun onBlueDown(event: KeyEvent): Boolean {
        if (press.down(event.downTime, event.repeatCount, SettingsBlueShortcut.hasFocus())) {
            main.removeCallbacks(settingsTimer)
            main.postAtTime(settingsTimer, event.downTime + press.settingsHoldMs)
        }
        return press.tracks(event.downTime)
    }

    private fun onBlueUp(event: KeyEvent): Boolean {
        if (!press.tracks(event.downTime)) return false
        main.removeCallbacks(settingsTimer)
        when (press.up(event.downTime, event.eventTime, event.isCanceled)) {
            BlueShortcutAction.TOGGLE -> {
                HikkyLog.debug(TAG, "event=blue_shortcut_pressed")
                OverlayService.command(this, OverlayService.TOGGLE)
            }
            BlueShortcutAction.FULLSCREEN -> {
                HikkyLog.debug(TAG, "event=blue_shortcut_held")
                OverlayService.command(this, OverlayService.INTERACT)
            }
            BlueShortcutAction.SETTINGS -> openSettings()
            BlueShortcutAction.EXIT_SETTINGS -> SettingsBlueShortcut.exit()
            null -> Unit
        }
        return true
    }

    private fun openSettings() {
        val intent =
            Intent(this, SettingsActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        try {
            startActivity(intent)
            OverlayService.command(this, OverlayService.HIDE)
            HikkyLog.debug(TAG, "event=blue_shortcut_settings_requested")
        } catch (_: ActivityNotFoundException) {
            HikkyLog.warn(TAG, "event=blue_shortcut_settings_unavailable")
        } catch (_: SecurityException) {
            HikkyLog.warn(TAG, "event=blue_shortcut_settings_denied")
        }
    }

    private companion object {
        const val TAG = "CctvOverlay"
    }
}

private const val LINUX_BLUE_SCAN_CODE = 401

internal fun Context.isFireTv(): Boolean = packageManager.hasSystemFeature("amazon.hardware.fire_tv")

internal fun isShortcutKey(
    keyCode: Int,
    scanCode: Int,
    fireTv: Boolean,
): Boolean =
    if (fireTv) {
        keyCode == KeyEvent.KEYCODE_MENU
    } else {
        keyCode == KeyEvent.KEYCODE_PROG_BLUE ||
            (keyCode == KeyEvent.KEYCODE_UNKNOWN && scanCode == LINUX_BLUE_SCAN_CODE)
    }

internal enum class BlueShortcutAction { TOGGLE, FULLSCREEN, SETTINGS, EXIT_SETTINGS }

internal class BlueShortcutPress(
    private val fullscreenHoldMs: Long,
) {
    val settingsHoldMs = maxOf(MIN_SETTINGS_HOLD_MS, fullscreenHoldMs + HOLD_SEPARATION_MS)
    private var downTime: Long? = null
    private var settingsOpened = false
    private var startedInSettings = false

    fun tracks(time: Long): Boolean = downTime == time

    fun down(
        time: Long,
        repeats: Int,
        inSettings: Boolean = false,
    ): Boolean {
        if (repeats != 0 || tracks(time)) return false
        downTime = time
        settingsOpened = false
        startedInSettings = inSettings
        return true
    }

    fun openSettingsWhileHeld(now: Long): Boolean {
        val started = downTime
        val shouldOpen = started != null && !settingsOpened && !startedInSettings && now - started >= settingsHoldMs
        if (shouldOpen) settingsOpened = true
        return shouldOpen
    }

    fun up(
        time: Long,
        eventTime: Long,
        canceled: Boolean,
    ): BlueShortcutAction? {
        if (!tracks(time)) return null
        val handled = settingsOpened
        val inSettings = startedInSettings
        reset()
        val duration = eventTime - time
        return when {
            handled || canceled || duration < 0 -> null
            inSettings -> BlueShortcutAction.EXIT_SETTINGS.takeIf { duration < fullscreenHoldMs }
            duration >= settingsHoldMs -> BlueShortcutAction.SETTINGS
            duration >= fullscreenHoldMs -> BlueShortcutAction.FULLSCREEN
            else -> BlueShortcutAction.TOGGLE
        }
    }

    fun reset() {
        downTime = null
        settingsOpened = false
        startedInSettings = false
    }

    private companion object {
        const val MIN_SETTINGS_HOLD_MS = 2_000L
        const val HOLD_SEPARATION_MS = 1_000L
    }
}
