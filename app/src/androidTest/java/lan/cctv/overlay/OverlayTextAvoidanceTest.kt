package lan.cctv.overlay

import android.app.UiAutomation
import android.content.Intent
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.provider.Settings
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.TextView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.fail
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OverlayTextAvoidanceTest {
    @Test
    fun compactOverlayMovesHidesAndRestoresWhenTextChanges() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        assumeTrue(InstrumentationRegistry.getArguments().getString("overlayTextFixture") == "true")
        assumeTrue(Settings.canDrawOverlays(context))
        val automation = instrumentation.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES)
        val shortcut = "${context.packageName}/${BlueShortcutService::class.java.name}"
        val enabled = shell(automation, "settings get secure enabled_accessibility_services").trim().split(':')
        assumeTrue("Enable Hikky Accessibility before this device test", shortcut in enabled)
        val store = CameraConfigStore(context)
        val original = store.load()
        val activity =
            instrumentation.startActivitySync(
                Intent(context, SettingsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
            )

        fun textAt(vararg corners: Int) =
            instrumentation.runOnMainSync {
                val frame = FrameLayout(activity)
                corners.forEach { corner ->
                    val label = TextView(activity).apply { text = "Overlay text test" }
                    frame.addView(label, FrameLayout.LayoutParams(280, 100, Gravity.TOP or corner))
                }
                activity.setContentView(frame)
            }

        try {
            textAt()
            // Starting instrumentation replaces the app process and can leave the service unbound.
            try {
                val others = (enabled - shortcut).joinToString(":")
                if (others.isEmpty()) {
                    shell(automation, "settings delete secure enabled_accessibility_services")
                } else {
                    shell(automation, "settings put secure enabled_accessibility_services $others")
                }
            } finally {
                shell(automation, "settings put secure enabled_accessibility_services ${enabled.joinToString(":")}")
                shell(automation, "settings put secure accessibility_enabled 1")
            }
            store.save(
                original.copy(
                    position = OverlayPosition.BOTTOM_RIGHT,
                    keepTextClear = true,
                    keepBottomClear = true,
                ),
            )
            instrumentation.runOnMainSync { OverlayService.command(activity, OverlayService.RELOAD) }
            expectOverlay(automation, "TOP RIGHT")
            textAt(Gravity.RIGHT)
            expectOverlay(automation, "TOP LEFT")
            textAt(Gravity.RIGHT, Gravity.LEFT)
            expectOverlay(automation, "alpha=0.0")
            textAt(Gravity.RIGHT)
            expectOverlay(automation, "TOP LEFT", visible = true)
            textAt()
            expectOverlay(automation, "TOP RIGHT", visible = true)
        } finally {
            store.save(original)
            instrumentation.runOnMainSync {
                OverlayService.command(activity, OverlayService.HIDE)
                activity.finish()
            }
        }
    }

    private fun shell(
        automation: UiAutomation,
        command: String,
    ): String =
        ParcelFileDescriptor.AutoCloseInputStream(automation.executeShellCommand(command)).bufferedReader().use {
            it.readText()
        }

    private fun expectOverlay(
        automation: UiAutomation,
        expected: String,
        visible: Boolean = false,
    ) {
        val deadline = SystemClock.elapsedRealtime() + TIMEOUT_MS
        do {
            val shell = automation.executeShellCommand("dumpsys window windows")
            val attributes =
                ParcelFileDescriptor.AutoCloseInputStream(shell).bufferedReader().useLines { lines ->
                    lines.dropWhile { !it.contains("CCTV Camera Overlay}:") }.take(12).joinToString("\n")
                }
            if (expected in attributes && (!visible || "alpha=0.0" !in attributes)) return
            SystemClock.sleep(POLL_MS)
        } while (SystemClock.elapsedRealtime() < deadline)
        fail("Expected compact overlay attributes to show $expected")
    }

    private companion object {
        const val TIMEOUT_MS = 7_000L
        const val POLL_MS = 150L
    }
}
