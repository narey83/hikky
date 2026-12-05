package lan.cctv.overlay

import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.TextView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OverlayAppearanceSettingsTest {
    @Test
    fun appliesSizePresetsAndRetainsCustomWidth() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.runOnMainSync {
            val source = OverlayConfig(widthPercent = 42, heightPercent = 28)
            val form = settingsColumn(instrumentation.targetContext)
            val options = OverlayOptions(form, form, form, source)
            val size = form.spinnerFor("Overlay size")
            assertEquals("Custom", size.selectedItem)

            size.select("Small (25%)")
            assertEquals(25, options.read(source).widthPercent)
            size.select("Medium (35%)")
            assertEquals(35, options.read(source).widthPercent)
            size.select("Large (50%)")
            assertEquals(50, options.read(source).widthPercent)
            size.select("Custom")
            assertEquals(source.widthPercent, options.read(source).widthPercent)
            assertEquals(source.heightPercent, options.read(source).heightPercent)
        }
    }

    @Test
    fun showsSavedWidthAndControlsAspectRatiosAndGridQuality() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.runOnMainSync {
            val source = OverlayConfig(widthPercent = 50, largeGridQuality = LargeGridQuality.BALANCED)
            val form = settingsColumn(instrumentation.targetContext)
            val options = OverlayOptions(form, form, form, source)
            assertEquals("Large (50%)", form.spinnerFor("Overlay size").selectedItem)

            val composite = form.spinnerFor("Channel Zero aspect ratio")
            val individual = form.spinnerFor("Individual camera aspect ratio")
            val quality = form.spinnerFor("Fullscreen grid quality")
            assertEquals("16:9", composite.selectedItem)
            assertEquals("16:9", individual.selectedItem)
            assertEquals("Balanced (one main)", quality.selectedItem)
            composite.select("4:3")
            individual.select("Source")
            quality.select("All main streams")
            val changed = options.read(source)
            assertEquals(DisplayAspect.STANDARD, changed.compositeAspect)
            assertEquals(DisplayAspect.SOURCE, changed.individualAspect)
            assertEquals(LargeGridQuality.ALL_MAIN, changed.largeGridQuality)
        }
    }

    @Test
    fun pageCyclingIsOffByDefaultAndCanBeEnabled() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.runOnMainSync {
            val source = OverlayConfig()
            val form = settingsColumn(instrumentation.targetContext)
            val options = OverlayOptions(form, form, form, source)
            val cycle = form.spinnerFor(form.context.getString(R.string.camera_page_cycle))
            assertEquals("Off", cycle.selectedItem)
            cycle.select("Every 30 seconds")
            assertEquals(PageCycleInterval.THIRTY_SECONDS, options.read(source).pageCycleInterval)
        }
    }

    private fun LinearLayout.spinnerFor(label: String): Spinner {
        val caption = (0 until childCount).map(::getChildAt).filterIsInstance<TextView>().first { it.text == label }
        return findViewById(caption.labelFor)
    }

    private fun Spinner.select(label: String) {
        val position = (0 until adapter.count).first { adapter.getItem(it) == label }
        setSelection(position)
    }
}
