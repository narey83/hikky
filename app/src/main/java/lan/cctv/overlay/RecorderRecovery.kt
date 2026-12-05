package lan.cctv.overlay

import android.os.Handler
import android.os.SystemClock
import java.net.URI
import java.util.concurrent.Executors

/** One bounded recovery probe at a time. Camera reconnects continue independently. */
internal class RecorderRecovery(
    private val store: CameraConfigStore,
    private val main: Handler,
) {
    private val worker = Executors.newSingleThreadExecutor()
    private var pending = false
    private var closed = false
    private var nextProbeMs = 0L

    fun request(
        config: OverlayConfig,
        onUpdated: () -> Unit,
    ) {
        val pin = config.recorderIdentity?.takeIf { config.autoRediscovery && !closed } ?: return
        if (pending || SystemClock.elapsedRealtime() < nextProbeMs) return
        pending = true
        nextProbeMs = SystemClock.elapsedRealtime() + MIN_PROBE_INTERVAL_MS
        worker.execute {
            val updated = runCatching { recover(config, pin) }.getOrDefault(false)
            main.post {
                pending = false
                if (updated && !closed) onUpdated()
            }
        }
    }

    fun close() {
        closed = true
        worker.shutdownNow()
    }

    private fun recover(
        original: OverlayConfig,
        pin: RecorderIdentity,
    ): Boolean {
        val next = candidateConfig(original, pin) ?: return false
        val updated = store.replaceIfCurrent(original, next)
        if (updated) HikkyLog.debug(TAG, "event=recorder_address_recovered")
        return updated
    }

    private fun candidateConfig(
        original: OverlayConfig,
        pin: RecorderIdentity,
    ): OverlayConfig? {
        val found =
            pin
                .takeIf { it.kind == RecorderIdentityKind.SADP_SERIAL }
                ?.let { SadpDiscovery.recover(original.host, it.identifier) }
                ?.takeIf { it.host != original.host } ?: return null
        val moved = moveRecorder(original, found.host)
        return moved.takeIf { matchesRecorderRealm(it, pin.digestRealmHash) }
    }

    private fun matchesRecorderRealm(
        config: OverlayConfig,
        expected: String?,
    ): Boolean {
        val sample =
            (listOfNotNull(config.compositeCamera) + config.cameras)
                .asSequence()
                .flatMap { sequenceOf(it.mainUrl, it.subUrl) }
                .firstOrNull { belongsToRecorder(it, config) }
        return expected != null && sample != null && HikvisionDiscovery.digestRealmHash(sample) == expected
    }

    private companion object {
        const val MIN_PROBE_INTERVAL_MS = 15_000L
        const val TAG = "CctvOverlay"
    }
}

internal fun belongsToRecorder(
    url: String,
    config: OverlayConfig,
): Boolean {
    val address = runCatching { URI(url) }.getOrNull() ?: return false
    val port = if (address.port == -1) RTSP_PORT else address.port
    return address.scheme == "rtsp" && address.host.equals(config.host, ignoreCase = true) && port == config.port
}

internal fun moveRecorder(
    config: OverlayConfig,
    nextHost: String,
): OverlayConfig {
    fun move(url: String): String {
        if (!belongsToRecorder(url, config)) return url
        val previous = URI(url)
        val newAuthority = URI("rtsp", null, nextHost, previous.port, null, null, null).toASCIIString()
        return newAuthority + previous.rawPath
    }

    fun moveCamera(camera: CameraConfig): CameraConfig =
        camera.copy(
            mainUrl = move(camera.mainUrl),
            subUrl = move(camera.subUrl),
        )

    return config.copy(
        host = nextHost,
        cameras = config.cameras.map(::moveCamera),
        compositeCamera = config.compositeCamera?.let(::moveCamera),
    )
}

private const val RTSP_PORT = 554
