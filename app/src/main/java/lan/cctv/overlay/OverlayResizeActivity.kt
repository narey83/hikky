package lan.cctv.overlay

import android.app.Activity
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.SeekBar

internal const val RESIZE_OVERLAY_REQUEST = 481
internal const val RESIZE_MIN_WIDTH = 10
internal const val RESIZE_MAX_WIDTH = 100
internal const val RESIZE_PANEL_CLEARANCE_DP = 156

class OverlayResizeActivity : Activity() {
    private val store by lazy { CameraConfigStore(this) }
    private var previewStarted = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val config = runCatching(store::load).getOrNull()
        if (config == null || !Settings.canDrawOverlays(this)) {
            finish()
            return
        }
        val corner = overlayCorners(config.position, config.keepBottomClear).first()
        val root = FrameLayout(this).apply { setBackgroundResource(R.color.settings_background) }
        val panel =
            settingsColumn(this).apply {
                setBackgroundResource(R.drawable.fullscreen_controls_panel)
                setPadding(dp(PADDING_DP), dp(PADDING_DP), dp(PADDING_DP), dp(PADDING_DP))
            }
        val label = panel.label(getString(R.string.overlay_size_percent, config.widthPercent))
        val slider =
            sizeSlider(config.widthPercent) { width ->
                val title = getString(R.string.overlay_size_percent, width)
                label.text = title
                OverlayService.previewSize(this, width)
            }
        slider.contentDescription = getString(R.string.overlay_size)
        panel.addView(slider)
        panel.button(getString(R.string.overlay_size_save)) { saveWidth(slider.progress + RESIZE_MIN_WIDTH) }
        val edge = if (corner.isTopCorner) Gravity.BOTTOM else Gravity.TOP
        root.addView(
            panel,
            FrameLayout
                .LayoutParams(
                    dp(PANEL_WIDTH_DP),
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    edge or Gravity.CENTER_HORIZONTAL,
                ).apply { setMargins(dp(PADDING_DP), dp(PADDING_DP), dp(PADDING_DP), dp(PADDING_DP)) },
        )
        setContentView(root)
        slider.requestFocus()
        previewStarted = true
        OverlayService.previewSize(this, config.widthPercent)
    }

    override fun onStop() {
        if (previewStarted) {
            previewStarted = false
            OverlayService.endSizePreview(this)
            finish()
        }
        super.onStop()
    }

    private fun saveWidth(width: Int) {
        val saved =
            runCatching {
                val current = store.load()
                store.replaceIfCurrent(current, current.copy(widthPercent = width))
            }.getOrDefault(false)
        if (saved) {
            setResult(RESULT_OK)
            finish()
        } else {
            notifyUser(getString(R.string.overlay_size_save_error))
        }
    }

    private fun dp(value: Int): Int = (resources.displayMetrics.density * value).toInt()

    private companion object {
        const val PADDING_DP = 16
        const val PANEL_WIDTH_DP = 340
    }
}

internal fun Activity.sizeSlider(
    width: Int,
    changed: (Int) -> Unit,
): SeekBar =
    SeekBar(this).apply {
        max = RESIZE_MAX_WIDTH - RESIZE_MIN_WIDTH
        progress = width - RESIZE_MIN_WIDTH
        keyProgressIncrement = 1
        setBackgroundResource(R.drawable.settings_action)
        setOnSeekBarChangeListener(
            object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(
                    bar: SeekBar,
                    progress: Int,
                    fromUser: Boolean,
                ) = changed(progress + RESIZE_MIN_WIDTH)

                override fun onStartTrackingTouch(bar: SeekBar) = Unit

                override fun onStopTrackingTouch(bar: SeekBar) = Unit
            },
        )
    }
