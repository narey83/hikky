package lan.cctv.overlay

import android.content.Intent
import android.widget.Button
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SettingsRecorderSearchTest {
    @Test
    fun discoveredRecorderRequiresAnExplicitSelection() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val intent = Intent(instrumentation.targetContext, SettingsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val activity = instrumentation.startActivitySync(intent)
        val recorder = SadpDevice("192.168.10.20", "fixture", "00:11:22:33:44:55")
        var selected: SadpDevice? = null
        try {
            instrumentation.runOnMainSync {
                val page = settingsColumn(activity)
                val search = SettingsRecorderSearch(page, { result -> result(listOf(recorder)) }) { selected = it }
                activity.setContentView(page)
                search.start()
                assertNull(selected)
                val results = page.getChildAt(1) as android.widget.LinearLayout
                (results.getChildAt(0) as Button).performClick()
                assertEquals(recorder, selected)
            }
        } finally {
            instrumentation.runOnMainSync { activity.finish() }
        }
    }
}
