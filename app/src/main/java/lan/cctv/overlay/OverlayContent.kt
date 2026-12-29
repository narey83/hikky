package lan.cctv.overlay

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.KeyEvent
import android.view.TextureView
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextClock
import android.widget.TextView

internal class OverlayContent(
    private val context: Context,
    private val onCameraUnavailable: () -> Unit,
    private val onPrimaryAspect: (Float) -> Unit,
    private val appearance: OverlayContentAppearance,
    private val backend: PlaybackBackend = LibVlcRtspBackend,
    private val onPlaybackPressure: ((LargeGridQuality, Int) -> Unit)? = null,
) {
    var onBack: (() -> Unit)? = null
    private var fullscreenControls: FullscreenControlsVisibility? = null

    private val tiles = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

    val layout: FrameLayout =
        object : FrameLayout(context) {
            init {
                if (appearance.coverBackground) setBackgroundColor(Color.BLACK)
                addView(tiles, LayoutParams(MATCH_PARENT, MATCH_PARENT))
            }

            override fun dispatchKeyEvent(event: KeyEvent): Boolean {
                val back = onBack
                if (back != null && event.keyCode == KeyEvent.KEYCODE_BACK) {
                    if (event.action == KeyEvent.ACTION_UP && !event.isCanceled) back()
                    return true
                }
                return fullscreenControls?.handle(event) == true || super.dispatchKeyEvent(event)
            }
        }

    private val sessions = mutableListOf<TilePlayback>()
    private var pressureMonitor: PlaybackPressureMonitor? = null
    private val geekController =
        lazy {
            GeekDisplayController(context, layout) {
                sessions.map { tile ->
                    val metrics = tile.player.telemetry
                    metrics.snapshot(tile.name, tile.profile, context.getString(statusLabel(metrics.status)))
                }
            }
        }
    val geek: GeekDisplayController get() = geekController.value
    val sessionCount: Int get() = sessions.size

    fun setFullscreenControls(controls: OverlayRemoteControls) {
        val margin = dp(CONTROLS_MARGIN_DP)
        val anchor =
            FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.BOTTOM).apply {
                setMargins(margin, 0, margin, margin)
            }
        layout.addView(controls, anchor)
        fullscreenControls = FullscreenControlsVisibility(layout, controls)
    }

    fun close() {
        fullscreenControls?.close()
        fullscreenControls = null
        pressureMonitor?.close()
        pressureMonitor = null
        if (geekController.isInitialized()) geek.close()
        sessions.forEach { it.player.release() }
        sessions.clear()
    }

    private fun showEmptyMessage() {
        tiles.addView(
            TextView(context).apply {
                gravity = Gravity.CENTER
                setText(R.string.no_cameras)
            },
            LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f),
        )
    }

    fun populate(
        playback: OverlayGridPlayback,
        allocation: StreamAllocation,
    ) {
        if (playback.cameras.isEmpty()) {
            showEmptyMessage()
            return
        }
        val grid = playback.grid
        val columns = playback.strip?.columns ?: grid.columns
        val rows = playback.strip?.rows ?: grid.rows
        repeat(rows) { rowIndex ->
            val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            tiles.addView(row, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
            repeat(columns) { columnIndex ->
                val slot = rowIndex * columns + columnIndex
                val frame = FrameLayout(context)
                row.addView(frame, LinearLayout.LayoutParams(0, MATCH_PARENT, 1f))
                if (slot < playback.cameras.size) {
                    val config = playback.config
                    val camera = playback.cameras[slot]
                    val policy = playback.tile(allocation, slot)
                    addCamera(frame, camera, config, policy)
                }
            }
        }
        if (sessions.size > 1 && onPlaybackPressure != null) {
            pressureMonitor = PlaybackPressureMonitor { onPlaybackPressure.invoke(playback.quality, sessions.size) }
        }
    }

    private fun addCamera(
        frame: FrameLayout,
        camera: CameraConfig,
        config: OverlayConfig,
        policy: TileStream,
    ) {
        val texture = TextureView(context).apply { isOpaque = false }
        frame.addView(texture, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT, Gravity.CENTER))
        val statusView = createStatusView(camera.name)
        val markerSize = dp(STATUS_DOT_DP)
        val marker = FrameLayout.LayoutParams(markerSize, markerSize, Gravity.BOTTOM or Gravity.START)
        marker.setMargins(dp(STATUS_DOT_DP), 0, 0, dp(STATUS_DOT_DP))
        val loading =
            if (appearance.coverBackground) {
                CameraLoadingState(context).apply {
                    render(camera.name, PlaybackStatus.CONNECTING)
                    frame.addView(view, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
                }
            } else {
                null
            }
        if (loading == null) frame.addView(statusView, marker)
        if (config.showTimestamps) addClock(frame)
        val source = resolveCameraSource(camera, policy.preferMain, appearance.presentation.maxOutputFps != null)
        var aspect = appearance.presentation.aspect.ratio ?: 0f
        frame.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> fitTexture(frame, texture, aspect) }
        val playback =
            backend.create(
                view = texture,
                request =
                    PlaybackRequest(
                        url = source.url,
                        credentials = credentialsFor(camera, config, source.url),
                        forceTcp = config.transport == RtspTransport.TCP,
                        timeoutMs = config.timeoutMs.toLong(),
                        retryPolicy = if (config.reconnect) PlaybackRetryPolicy() else null,
                        presentation = appearance.presentation,
                    ),
                decodeMode = policy.decoder,
                onStatus = { status ->
                    if (status == PlaybackStatus.RETRYING || status == PlaybackStatus.FAILED) onCameraUnavailable()
                    statusView.visibility = if (status == PlaybackStatus.LIVE) View.GONE else View.VISIBLE
                    statusView.contentDescription = statusDescription(camera.name, statusLabel(status))
                    loading?.render(camera.name, status)
                },
                onAspectRatio = {
                    aspect = it
                    fitTexture(frame, texture, aspect)
                    if (appearance.useSingleAspect) onPrimaryAspect(aspect)
                },
            )
        sessions.add(TilePlayback(camera.name, source.label, playback))
        playback.start()
    }

    private fun createStatusView(name: String): View =
        View(context).apply {
            background =
                GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(context.getColor(R.color.overlay_connecting))
                }
            contentDescription = statusDescription(name, R.string.camera_connecting)
        }

    private fun statusDescription(
        name: String,
        label: Int,
    ): String = context.getString(R.string.camera_status, name, context.getString(label))

    private fun addClock(frame: FrameLayout) {
        val clock =
            TextClock(context).apply {
                format12Hour = "HH:mm:ss"
                format24Hour = "HH:mm:ss"
                setTextColor(Color.WHITE)
                textSize = CLOCK_TEXT_SP
            }
        frame.addView(clock, FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.TOP or Gravity.END))
    }

    private fun fitTexture(
        frame: FrameLayout,
        texture: TextureView,
        aspect: Float,
    ) {
        if (!aspect.isFinite() || aspect <= 0f) return
        if (frame.width == 0 || frame.height == 0) return
        val available = OverlaySize(frame.width, frame.height)
        val size = if (appearance.fillTiles) coverVideoSize(available, aspect) else fitVideoSize(available, aspect)
        val params = texture.layoutParams
        if (params.width != size.width || params.height != size.height) {
            params.width = size.width
            params.height = size.height
            texture.layoutParams = params
        }
    }

    private fun dp(value: Int): Int = (value * context.resources.displayMetrics.density).toInt()

    private companion object {
        const val CONTROLS_MARGIN_DP = 12
        const val STATUS_DOT_DP = 6
        const val CLOCK_TEXT_SP = 10f
    }
}

internal data class OverlayContentAppearance(
    val useSingleAspect: Boolean,
    val fillTiles: Boolean,
    val presentation: PlaybackPresentation = PlaybackPresentation(),
    val coverBackground: Boolean = false,
)

private class CameraLoadingState(
    context: Context,
) {
    private val spinner = ProgressBar(context)
    private val error = TextView(context).apply { setTextColor(Color.WHITE) }
    val view =
        FrameLayout(context).apply {
            setBackgroundColor(Color.BLACK)
            addView(spinner, FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.CENTER))
            addView(error, FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.CENTER))
        }

    fun render(
        cameraName: String,
        status: PlaybackStatus,
    ) {
        val loading = status == PlaybackStatus.CONNECTING || status == PlaybackStatus.RETRYING
        val live = status == PlaybackStatus.LIVE
        val label = statusLabel(status)
        view.visibility = if (live) View.GONE else View.VISIBLE
        spinner.visibility = if (loading) View.VISIBLE else View.GONE
        with(view.context) {
            spinner.contentDescription = getString(R.string.camera_status, cameraName, getString(label))
        }
        error.visibility = if (live || loading) View.GONE else View.VISIBLE
        error.setText(label)
    }
}

private data class TilePlayback(
    val name: String,
    val profile: String,
    val player: PlaybackSession,
)

private class CameraSource(
    val url: String,
    val label: String,
)

private fun resolveCameraSource(
    camera: CameraConfig,
    preferMain: Boolean,
    composite: Boolean,
): CameraSource {
    val url = if (preferMain) camera.mainUrl.ifBlank { camera.subUrl } else camera.subUrl.ifBlank { camera.mainUrl }
    val label =
        when {
            composite -> "Recorder’s combined view"
            url == camera.mainUrl -> "Main"
            else -> "Substream"
        }
    return CameraSource(url, label)
}

private fun credentialsFor(
    camera: CameraConfig,
    config: OverlayConfig,
    url: String,
): PlaybackCredentials {
    val realm =
        config.recorderIdentity
            ?.digestRealmHash
            ?.takeIf { config.autoRediscovery && belongsToRecorder(url, config) }
    return PlaybackCredentials(camera.username, camera.password, realm)
}

private fun statusLabel(status: PlaybackStatus): Int =
    when (status) {
        PlaybackStatus.CONNECTING -> R.string.camera_connecting
        PlaybackStatus.LIVE -> R.string.camera_live
        PlaybackStatus.RETRYING -> R.string.camera_retrying
        PlaybackStatus.AUTH_REQUIRED -> R.string.camera_auth_required
        PlaybackStatus.INVALID_CONFIGURATION -> R.string.camera_invalid
        else -> R.string.camera_unavailable
    }
