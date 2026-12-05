package lan.cctv.overlay

import android.view.TextureView

/** A session is created and controlled on the window's main thread. */
internal interface PlaybackSession {
    val telemetry: PlaybackTelemetry

    fun start()

    fun release()
}

internal fun interface PlaybackBackend {
    fun create(
        view: TextureView,
        request: PlaybackRequest,
        decodeMode: VlcDecodeMode,
        onStatus: (PlaybackStatus) -> Unit,
        onAspectRatio: (Float) -> Unit,
    ): PlaybackSession
}

internal object LibVlcRtspBackend : PlaybackBackend {
    override fun create(
        view: TextureView,
        request: PlaybackRequest,
        decodeMode: VlcDecodeMode,
        onStatus: (PlaybackStatus) -> Unit,
        onAspectRatio: (Float) -> Unit,
    ): PlaybackSession =
        VlcCameraPlayback(
            context = view.context,
            textureView = view,
            request = request,
            decodeMode = decodeMode,
            onStatus = onStatus,
            onAspectRatio = onAspectRatio,
        )
}
