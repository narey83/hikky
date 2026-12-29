package lan.cctv.overlay

import android.graphics.Rect
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

// Both services use the main thread. Observe only while the compact preview requests it.
internal object OverlayTextMonitor {
    private var service: BlueShortcutService? = null
    private var listener: ((List<ScreenArea>) -> Unit)? = null

    fun connected(shortcut: BlueShortcutService) {
        service = shortcut
        shortcut.watchingOverlayText = listener != null
    }

    fun disconnected(shortcut: BlueShortcutService) {
        if (service !== shortcut) return
        service = null
        publish(emptyList())
    }

    fun observe(next: ((List<ScreenArea>) -> Unit)?) {
        if (listener === next) return
        listener = next
        service?.watchingOverlayText = next != null
    }

    fun publish(areas: List<ScreenArea>) {
        listener?.invoke(areas)
    }
}

internal fun overlayTextEvents(enabled: Boolean): Int =
    if (enabled) {
        AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED or
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED or
            AccessibilityEvent.TYPE_VIEW_SCROLLED
    } else {
        0
    }

@Suppress("DEPRECATION")
internal fun visibleTextAreas(root: AccessibilityNodeInfo): List<ScreenArea> {
    val areas = mutableListOf<ScreenArea>()
    val rect = Rect()
    val pending = ArrayDeque<AccessibilityNodeInfo>()
    pending.add(root)
    var inspected = 0
    while (pending.isNotEmpty() && inspected < MAX_NODES) {
        val node = pending.removeFirst()
        inspected++
        if (node.isVisibleToUser) {
            node.textArea(rect)?.let(areas::add)
            for (index in 0 until minOf(node.childCount, MAX_NODES - inspected - pending.size)) {
                node.getChild(index)?.let(pending::addLast)
            }
        }
        node.recycle()
    }
    pending.forEach { it.recycle() }
    return areas
}

private const val MAX_NODES = 160

private fun AccessibilityNodeInfo.textArea(rect: Rect): ScreenArea? {
    if (text.isNullOrBlank()) return null
    getBoundsInScreen(rect)
    return if (rect.isEmpty) null else ScreenArea(rect.left, rect.top, rect.right, rect.bottom)
}
