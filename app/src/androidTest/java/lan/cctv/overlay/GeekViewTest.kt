package lan.cctv.overlay

import android.view.View
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class GeekViewTest {
    @Test
    fun displaysLiveValuesAndMissingCountersWithoutChangingVisibility() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.runOnMainSync {
            val view = GeekView(instrumentation.targetContext)
            assertEquals(View.GONE, view.visibility)
            val stream = GeekStream("Camera 1", "Substream", "Playing", null, 25.0, 480, null, 2, 420L)
            view.render(GeekSnapshot(8, null, listOf(stream)))
            assertEquals(View.GONE, view.visibility)
            val content = view.text.toString()
            assertTrue(content.contains("App CPU 8% · App RAM —"))
            assertTrue(content.contains("Camera 1 · Substream · Playing"))
            assertTrue(content.contains("Decoder — · FPS 25 · Bitrate 480 kbps"))
            assertTrue(content.contains("Drops — · Attempts 2 · Startup 420 ms"))

            view.visibility = View.VISIBLE
            view.render(GeekSnapshot(null, 64, emptyList()))
            assertEquals(View.VISIBLE, view.visibility)
            assertTrue(view.text.toString().contains("App CPU — · App RAM 64 MiB"))
            assertTrue(view.text.toString().contains("No active streams"))
        }
    }
}
