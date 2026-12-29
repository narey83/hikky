package lan.cctv.overlay

import android.text.InputType
import android.view.View
import android.widget.LinearLayout

internal class OverlayAppearanceOptions(
    private val page: LinearLayout,
    config: OverlayConfig,
    openSizeEditor: () -> Unit,
) {
    private val context = page.context

    init {
        page.label(context.getString(R.string.overlay_choice_controls), HINT_TEXT_SP)
    }

    private val layout =
        page.dpadChoice(
            context.getString(R.string.overlay_layout),
            CameraStrip.entries.map { strip ->
                if (strip == CameraStrip.OFF) {
                    context.getString(R.string.overlay_layout_grid)
                } else {
                    context.getString(R.string.overlay_layout_strip, strip.columns)
                }
            },
            config.cameraStrip.ordinal,
        )
    private val stripNote = page.label("", HINT_TEXT_SP)
    private val position =
        page.dpadChoice(
            context.getString(R.string.overlay_corner),
            listOf("Top left", "Top right", "Bottom left", "Bottom right"),
            config.position.ordinal,
        )
    private val width =
        page.button(context.getString(R.string.overlay_size_percent, config.widthPercent), openSizeEditor)
    private val keepBottomClear =
        page.dpadToggle(context.getString(R.string.keep_bottom_clear), config.keepBottomClear)
    private val keepTextClear = page.dpadToggle(context.getString(R.string.keep_text_clear), config.keepTextClear)

    init {
        page.label(context.getString(R.string.keep_text_clear_description), HINT_TEXT_SP)
    }

    private val advanced = page.advancedSection("Advanced appearance")
    private val opacity = advanced.numberField("Overlay opacity percent", config.opacityPercent)
    private val timestamps = advanced.dpadToggle("Show timestamps", config.showTimestamps)
    private val grid =
        advanced.dpadChoice("Grid layout", OverlayGrid.entries.map(OverlayGrid::label), config.grid.ordinal)
    private val height =
        advanced.field(
            "Overlay height percent (blank is automatic)",
            config.heightPercent?.toString().orEmpty(),
            InputType.TYPE_CLASS_NUMBER,
        )
    private val compositeAspect = advanced.aspectOption("Recorder’s combined view aspect ratio", config.compositeAspect)
    private val individualAspect = advanced.aspectOption("Individual camera aspect ratio", config.individualAspect)
    private val pageCycle =
        advanced.dpadChoice(
            context.getString(R.string.camera_page_cycle),
            PageCycleInterval.entries.map { interval ->
                if (interval == PageCycleInterval.OFF) {
                    context.getString(R.string.camera_page_cycle_off)
                } else {
                    context.getString(R.string.camera_page_cycle_seconds, interval.seconds)
                }
            },
            config.pageCycleInterval.ordinal,
        )

    private val allocation by lazy { StreamAllocation.forDevice() }
    private var sourceConfig = config

    init {
        onChange {}
    }

    fun onChange(apply: () -> Unit) {
        val refresh = {
            updateStripNote()
            apply()
        }
        listOf(
            layout,
            position,
            keepBottomClear,
            keepTextClear,
            timestamps,
            grid,
            compositeAspect,
            individualAspect,
            pageCycle,
        ).forEach { it.onSelectionChanged = refresh }
        listOf(opacity, height).forEach { it.applyWhenEditingEnds(refresh) }
        updateStripNote()
    }

    fun updateCameraCount(config: OverlayConfig) {
        sourceConfig = config
        width.text = context.getString(R.string.overlay_size_percent, config.widthPercent)
        updateStripNote()
    }

    fun read(config: OverlayConfig): OverlayConfig =
        config.copy(
            cameraStrip = CameraStrip.entries[layout.selectedIndex],
            position = OverlayPosition.entries[position.selectedIndex],
            heightPercent = if (height.text.isEmpty()) null else height.number("Overlay height"),
            opacityPercent = opacity.number("Overlay opacity"),
            grid = OverlayGrid.entries[grid.selectedIndex],
            showTimestamps = timestamps.isOn,
            keepTextClear = keepTextClear.isOn,
            keepBottomClear = keepBottomClear.isOn,
            compositeAspect = DisplayAspect.entries[compositeAspect.selectedIndex],
            individualAspect = DisplayAspect.entries[individualAspect.selectedIndex],
            pageCycleInterval = PageCycleInterval.entries[pageCycle.selectedIndex],
        )

    private fun updateStripNote() {
        val cameraCount = sourceConfig.cameras.count(CameraConfig::enabled)
        val strip = CameraStrip.entries[layout.selectedIndex]
        val pageSize = if (strip == CameraStrip.OFF) 0 else allocation.cameraStripPageSize(cameraCount)
        val notes = mutableListOf<String>()
        if (strip != CameraStrip.OFF) {
            if (cameraCount > strip.columns && pageSize > strip.columns) {
                notes.add(context.getString(R.string.camera_strip_wrap))
            }
            if (cameraCount > pageSize) notes.add(context.getString(R.string.camera_strip_cycle, pageSize))
        }
        stripNote.text = notes.joinToString(" ")
        stripNote.visibility = if (notes.isEmpty()) View.GONE else View.VISIBLE
    }

    private companion object {
        const val HINT_TEXT_SP = 14f
    }
}

private fun LinearLayout.aspectOption(
    title: String,
    aspect: DisplayAspect,
): DpadChoice = dpadChoice(title, DisplayAspect.entries.map(DisplayAspect::label), aspect.ordinal)
