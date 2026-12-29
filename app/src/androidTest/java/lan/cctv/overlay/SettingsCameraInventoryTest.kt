package lan.cctv.overlay

import android.content.Intent
import android.view.View
import android.view.ViewGroup
import android.view.inspector.WindowInspector
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.TextView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion = 29)
class SettingsCameraInventoryTest {
    @Test
    fun editsCameraGroupAndPositionWithoutReplacingItsIdentity() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val intent =
            Intent(instrumentation.targetContext, SettingsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val activity = instrumentation.startActivitySync(intent)
        val gate = CameraConfig("Gate fixture", "rtsp://fixture.local/gate", "")
        val shed = CameraConfig("Shed fixture", "rtsp://fixture.local/shed", "")
        val initial = listOf(gate, shed)
        var updated = initial
        lateinit var inventory: SettingsCameraList
        try {
            instrumentation.runOnMainSync {
                inventory =
                    SettingsCameraList(activity, initial, { cameras ->
                        updated = cameras
                        true
                    }, { _, _ -> }, {})
                activity.setContentView(inventory.content)
            }
            instrumentation.waitForIdleSync()
            instrumentation.runOnMainSync {
                val edit = inventory.content.buttonNamed("Edit Gate fixture")
                val view = inventory.content.buttonNamed("View Gate fixture")
                val add = inventory.content.buttonNamed("Add camera")
                assertSame(add, inventory.content.getChildAt(inventory.content.childCount - 1))
                for (action in listOf(add, view, edit)) assertNotNull(action.compoundDrawablesRelative[0])
                assertSame("Camera actions share a single card", view.parent, edit.parent)
                assertSame("Left from Edit reaches View", view, edit.focusSearch(View.FOCUS_LEFT))
                edit.performClick()
            }
            instrumentation.waitForIdleSync()
            instrumentation.runOnMainSync {
                val dialog =
                    WindowInspector.getGlobalWindowViews().single { window ->
                        window.descendants().filterIsInstance<Button>().any { it.text.toString().equals("Apply", true) }
                    }
                dialog.field("Camera group (optional)").setText("Outside")
                dialog.field("Camera position").setText("2")
                dialog
                    .descendants()
                    .filterIsInstance<CheckBox>()
                    .single { it.text == "Enable camera" }
                    .isChecked = false
                dialog.buttonNamed("Apply").performClick()

                assertEquals(listOf(shed.name, gate.name), updated.map(CameraConfig::name))
                assertEquals(gate.id, updated.last().id)
                assertEquals("Outside", updated.last().group)
                assertFalse(updated.last().enabled)
                assertFalse(inventory.content.buttonNamed("View Gate fixture").isEnabled)
            }
        } finally {
            instrumentation.runOnMainSync { activity.finish() }
        }
    }

    private fun View.buttonNamed(label: String): Button =
        descendants().filterIsInstance<Button>().single {
            it.text.toString().equals(label, true) || it.contentDescription?.toString() == label
        }

    private fun View.field(label: String): EditText {
        val id = descendants().filterIsInstance<TextView>().single { it.text == label }.labelFor
        return findViewById(id)
    }

    private fun View.descendants(): Sequence<View> =
        sequence {
            yield(this@descendants)
            if (this@descendants is ViewGroup) {
                for (index in 0 until childCount) yieldAll(getChildAt(index).descendants())
            }
        }
}
