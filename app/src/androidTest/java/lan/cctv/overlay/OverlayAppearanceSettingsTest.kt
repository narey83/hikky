package lan.cctv.overlay

import android.view.KeyEvent
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.TextView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OverlayAppearanceSettingsTest {
    @Test
    fun sizeRowOpensTheDedicatedEditor() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.runOnMainSync {
            val source = OverlayConfig(widthPercent = 42, heightPercent = 28)
            val form = settingsColumn(instrumentation.targetContext)
            var opened = false
            val options = OverlayOptions(form, form, form, source) { opened = true }
            val size = form.sizeButton()
            assertTrue(size.text.endsWith("42%"))
            assertTrue(size.performClick())
            assertTrue(opened)
            assertEquals(source.widthPercent, options.read(source).widthPercent)
        }
    }

    @Test
    fun showsSavedWidthAndControlsAspectRatiosAndGridQuality() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.runOnMainSync {
            val source = OverlayConfig(widthPercent = 50, largeGridQuality = LargeGridQuality.BALANCED)
            val form = settingsColumn(instrumentation.targetContext)
            val options = OverlayOptions(form, form, form, source)
            assertTrue(form.sizeButton().text.endsWith("50%"))

            val advancedAppearance = form.expandAdvanced("Advanced appearance")
            val advancedPlayback = form.expandAdvanced("Advanced playback")
            val composite = advancedAppearance.choiceFor("Recorder’s combined view aspect ratio")
            val individual = advancedAppearance.choiceFor("Individual camera aspect ratio")
            val quality = advancedPlayback.spinnerFor("Fullscreen grid quality")
            assertTrue(composite.contentDescription.endsWith("16:9"))
            assertTrue(individual.contentDescription.endsWith("16:9"))
            assertEquals("Balanced (one main)", quality.selectedItem)
            composite.press(KeyEvent.KEYCODE_DPAD_RIGHT)
            individual.press(KeyEvent.KEYCODE_DPAD_LEFT)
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
            val cycle = form.expandAdvanced("Advanced appearance").choiceFor(form.context.getString(R.string.camera_page_cycle))
            assertTrue(cycle.contentDescription.endsWith("Off"))
            repeat(2) { cycle.press(KeyEvent.KEYCODE_DPAD_RIGHT) }
            assertEquals(PageCycleInterval.THIRTY_SECONDS, options.read(source).pageCycleInterval)
        }
    }

    @Test
    fun changesLayoutAndTogglesWithDirectionKeysWithoutOpeningADialog() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.runOnMainSync {
            val context = instrumentation.targetContext
            val source = OverlayConfig()
            val form = settingsColumn(context)
            val options = OverlayOptions(form, form, form, source)
            form.choiceFor(context.getString(R.string.overlay_layout)).press(KeyEvent.KEYCODE_DPAD_RIGHT)
            val bottom = form.choiceFor(context.getString(R.string.keep_bottom_clear))
            bottom.press(KeyEvent.KEYCODE_DPAD_RIGHT)
            val changed = options.read(source)
            assertEquals(CameraStrip.TWO, changed.cameraStrip)
            assertTrue(changed.keepBottomClear)
            bottom.press(KeyEvent.KEYCODE_DPAD_LEFT)
            assertEquals(false, options.read(source).keepBottomClear)
        }
    }

    private fun LinearLayout.sizeButton(): Button =
        (0 until childCount).map(::getChildAt).filterIsInstance<Button>().first { it.text.startsWith("Overlay size") }

    private fun LinearLayout.choiceFor(label: String): DpadChoice =
        (0 until childCount).map(::getChildAt).filterIsInstance<DpadChoice>().first { it.title == label }

    private fun DpadChoice.press(keyCode: Int) {
        assertTrue(dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode)))
        assertTrue(dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode)))
    }

    private fun LinearLayout.expandAdvanced(title: String): LinearLayout {
        val button = (0 until childCount).map(::getChildAt).filterIsInstance<Button>().first { it.text == title }
        val section = getChildAt(indexOfChild(button) + 1) as LinearLayout
        assertEquals(View.GONE, section.visibility)
        assertTrue(button.performClick())
        assertEquals(View.VISIBLE, section.visibility)
        return section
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
