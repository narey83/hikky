package lan.cctv.overlay

import android.content.Context
import android.text.InputType
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.LinearLayout.LayoutParams
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast

private const val URL_INPUT = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
internal const val PASSWORD_INPUT = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD

internal fun settingsColumn(context: Context) = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

private const val DIALOG_FORM_PADDING_DP = 20
private const val DIALOG_FORM_BOTTOM_DP = 8
private const val DIALOG_CONTROL_HEIGHT_DP = 34
private const val DIALOG_CAPTION_SP = 14f
private const val DIALOG_FORM_MAX_HEIGHT_FRACTION = 0.55f
private const val SETTINGS_BUTTON_GAP_DP = 6

internal fun LinearLayout.scrollInDialog(): ScrollView {
    val density = resources.displayMetrics.density
    val inset = (DIALOG_FORM_PADDING_DP * density).toInt()
    val controlHeight = (DIALOG_CONTROL_HEIGHT_DP * density).toInt()
    setPadding(inset, 0, inset, (DIALOG_FORM_BOTTOM_DP * density).toInt())
    for (index in 0 until childCount) {
        val item = getChildAt(index)
        when (item) {
            is EditText, is CheckBox -> {
                val control = item as TextView
                control.minHeight = controlHeight
                control.minimumHeight = controlHeight
                control.setPaddingRelative(control.paddingStart, 0, control.paddingEnd, 0)
            }
            is TextView -> item.textSize = DIALOG_CAPTION_SP
        }
    }
    return object : ScrollView(context) {
        override fun onMeasure(
            widthMeasureSpec: Int,
            heightMeasureSpec: Int,
        ) {
            // Some TV firmware measures a custom AlertDialog body without a height limit.
            val screenHeight = resources.configuration.screenHeightDp * resources.displayMetrics.density
            val limit = (screenHeight * DIALOG_FORM_MAX_HEIGHT_FRACTION).toInt().coerceAtLeast(1)
            val maximum =
                if (MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.UNSPECIFIED) {
                    limit
                } else {
                    minOf(limit, MeasureSpec.getSize(heightMeasureSpec))
                }
            super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(maximum, MeasureSpec.AT_MOST))
        }
    }.apply { addView(this@scrollInDialog) }
}

internal fun LinearLayout.button(
    title: String,
    action: () -> Unit,
): Button =
    Button(context).apply {
        text = title
        setOnClickListener { action() }
        if (this@button.orientation == LinearLayout.VERTICAL) {
            val gap = (SETTINGS_BUTTON_GAP_DP * resources.displayMetrics.density).toInt()
            addView(
                this,
                LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = gap
                },
            )
        } else {
            addView(this)
        }
    }

internal fun LinearLayout.label(
    title: String,
    size: Float = 16f,
): TextView =
    TextView(context).apply {
        text = title
        textSize = size
        addView(this)
    }

internal fun LinearLayout.field(
    title: String,
    value: String,
    type: Int = InputType.TYPE_CLASS_TEXT,
): EditText {
    val caption = label(title)
    val field =
        EditText(context).apply {
            id = View.generateViewId()
            inputType = type
            isSingleLine = true
            setText(value)
            addView(this)
        }
    caption.labelFor = field.id
    return field
}

internal fun LinearLayout.option(
    title: String,
    value: Boolean,
): CheckBox =
    CheckBox(context).apply {
        text = title
        isChecked = value
        addView(this)
    }

internal fun LinearLayout.spinner(
    title: String,
    entries: List<String>,
    selected: Int,
): Spinner {
    val caption = label(title)
    val field =
        Spinner(context).apply {
            id = View.generateViewId()
            adapter = ArrayAdapter(context, android.R.layout.simple_spinner_dropdown_item, entries)
            setSelection(selected)
        }
    addView(field)
    caption.labelFor = field.id
    return field
}

internal class CameraEditor(
    context: Context,
    existing: CameraConfig?,
) {
    val content = settingsColumn(context)
    private val name = content.field("Camera name", existing?.name.orEmpty())
    private val main = content.field("Main stream RTSP URL", existing?.mainUrl.orEmpty(), URL_INPUT)
    private val sub = content.field("Substream RTSP URL", existing?.subUrl.orEmpty(), URL_INPUT)
    private val username = content.field("Username", existing?.username.orEmpty())
    private val password = content.field("Password", "", PASSWORD_INPUT)
    private val keep = content.option("Keep existing password", !existing?.password.isNullOrEmpty())
    private val previous = existing
    private val original = existing ?: CameraConfig(name = "", mainUrl = "", subUrl = "")

    fun read(): CameraConfig {
        val secret = password.text.toString().ifEmpty { if (keep.isChecked) previous?.password.orEmpty() else "" }
        val camera =
            original
                .copy(
                    name = name.text.toString().trim(),
                    mainUrl = main.text.toString().trim(),
                    subUrl = sub.text.toString().trim(),
                    username = username.text.toString(),
                    password = secret,
                ).validated()
        require(
            previous == null ||
                !keep.isChecked ||
                previous.password.isEmpty() ||
                camera.authorities() == previous.authorities() &&
                camera.username == previous.username,
        ) { "Uncheck Keep existing password when changing the endpoint or username." }
        return camera
    }
}

internal class OverlayOptions(
    recorder: LinearLayout,
    appearance: LinearLayout,
    playback: LinearLayout,
    config: OverlayConfig,
) {
    private val host = recorder.field("NVR hostname or IPv4 address", config.host, URL_INPUT)
    private val port = recorder.field("RTSP port", config.port.toString(), InputType.TYPE_CLASS_NUMBER)

    private val position =
        appearance.spinner(
            "Overlay corner",
            listOf("Top left", "Top right", "Bottom left", "Bottom right"),
            config.position.ordinal,
        )
    private val layout =
        appearance.spinner(
            "Grid layout",
            OverlayGrid.entries.map(OverlayGrid::label),
            config.grid.ordinal,
        )
    private val width = OverlayWidthOptions(appearance, config.widthPercent)
    private val opacity = appearance.numberField("Overlay opacity percent", config.opacityPercent)
    private val timestamps = appearance.option("Show timestamps", config.showTimestamps)
    private val advancedAppearance = appearance.advancedSection("Advanced appearance")
    private val height =
        advancedAppearance.field(
            "Overlay height percent (blank is automatic)",
            config.heightPercent?.toString().orEmpty(),
            InputType.TYPE_CLASS_NUMBER,
        )
    private val compositeAspect =
        advancedAppearance.aspectOption("Recorder’s combined view aspect ratio", config.compositeAspect)
    private val individualAspect =
        advancedAppearance.aspectOption("Individual camera aspect ratio", config.individualAspect)
    private val pageCycle =
        advancedAppearance.spinner(
            appearance.context.getString(R.string.camera_page_cycle),
            PageCycleInterval.entries.map { interval ->
                if (interval == PageCycleInterval.OFF) {
                    appearance.context.getString(R.string.camera_page_cycle_off)
                } else {
                    appearance.context.getString(R.string.camera_page_cycle_seconds, interval.seconds)
                }
            },
            config.pageCycleInterval.ordinal,
        )

    private val useComposite = playback.option("Recorder’s combined view", config.useComposite)

    init {
        playback.label("Uses Channel Zero when available. Configure it under Advanced recorder settings.")
    }

    private val reconnect = playback.option("Reconnect automatically", config.reconnect)
    private val onBoot = playback.option("Start overlay after reboot", config.startOnBoot)
    private val advancedPlayback = playback.advancedSection("Advanced playback")
    private val largeGridQuality =
        advancedPlayback.spinner(
            "Fullscreen grid quality",
            LargeGridQuality.entries.map(LargeGridQuality::label),
            config.largeGridQuality.ordinal,
        )
    private val suspend = advancedPlayback.option("Suspend streams during standby", config.standbySuspension)
    private val timeout = recorder.numberField("RTSP timeout (milliseconds)", config.timeoutMs)
    private val transport =
        recorder.spinner(
            "RTSP transport",
            listOf("TCP", "UDP with TCP fallback"),
            config.transport.ordinal,
        )
    private val autoRediscovery =
        recorder
            .option(
                "Follow approved recorder when its IP changes",
                config.autoRediscovery,
            ).apply { isEnabled = config.recorderIdentity?.digestRealmHash != null }

    fun chooseRecorder(
        address: String,
        rtspPort: Int,
    ) {
        host.setText(address)
        port.setText(rtspPort.toString())
    }

    fun endpoint(): Pair<String, Int> {
        val validated = OverlayConfig(host = host.text.toString().trim(), port = port.number("RTSP port")).validated()
        return validated.host to validated.port
    }

    fun updateRecorderApproval(config: OverlayConfig) {
        autoRediscovery.isEnabled = config.recorderIdentity?.digestRealmHash != null
        autoRediscovery.isChecked = config.autoRediscovery
    }

    fun read(config: OverlayConfig): OverlayConfig {
        val (updatedHost, updatedPort) = endpoint()
        val changedEndpoint = !updatedHost.equals(config.host, ignoreCase = true) || updatedPort != config.port
        val approvedIdentity = if (changedEndpoint) null else config.recorderIdentity
        return config
            .copy(
                host = updatedHost,
                port = updatedPort,
                position = OverlayPosition.entries[position.selectedItemPosition],
                widthPercent = width.read(),
                heightPercent = if (height.text.isEmpty()) null else height.number("Overlay height"),
                opacityPercent = opacity.number("Overlay opacity"),
                grid = OverlayGrid.entries[layout.selectedItemPosition],
                showTimestamps = timestamps.isChecked,
                standbySuspension = suspend.isChecked,
                startOnBoot = onBoot.isChecked,
                timeoutMs = timeout.number("Timeout"),
                reconnect = reconnect.isChecked,
                transport = RtspTransport.entries[transport.selectedItemPosition],
                recorderIdentity = approvedIdentity,
                autoRediscovery = approvedIdentity != null && autoRediscovery.isChecked,
                useComposite = useComposite.isChecked,
                compositeAspect = DisplayAspect.entries[compositeAspect.selectedItemPosition],
                individualAspect = DisplayAspect.entries[individualAspect.selectedItemPosition],
                largeGridQuality = LargeGridQuality.entries[largeGridQuality.selectedItemPosition],
                pageCycleInterval = PageCycleInterval.entries[pageCycle.selectedItemPosition],
            ).validated()
    }
}

private val aspectLabels = DisplayAspect.entries.map(DisplayAspect::label)

private fun LinearLayout.aspectOption(
    title: String,
    aspect: DisplayAspect,
): Spinner = spinner(title, aspectLabels, aspect.ordinal)

internal fun Context.validate(edit: () -> Unit) {
    try {
        edit()
    } catch (error: IllegalArgumentException) {
        notifyUser(error.message.orEmpty())
    }
}

internal fun Context.notifyUser(message: String) {
    Toast.makeText(this, message, Toast.LENGTH_LONG).show()
}
