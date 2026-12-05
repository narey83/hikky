package lan.cctv.overlay

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.SurfaceView
import android.view.TextureView
import android.view.View
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer
import org.videolan.libvlc.interfaces.IMedia
import java.net.Inet6Address
import java.net.InetAddress
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

internal enum class VlcDecodeMode { BUFFERED_HARDWARE, DIRECT_HARDWARE, SOFTWARE }

internal class VlcCameraPlayback private constructor(
    private val context: Context,
    private val output: View,
    private val request: PlaybackRequest,
    private val onStatus: (PlaybackStatus) -> Unit,
    private val onAspectRatio: (Float) -> Unit,
    decodeMode: VlcDecodeMode,
) : PlaybackSession {
    constructor(
        context: Context,
        textureView: TextureView,
        request: PlaybackRequest,
        onStatus: (PlaybackStatus) -> Unit,
        onAspectRatio: (Float) -> Unit = {},
        decodeMode: VlcDecodeMode = VlcDecodeMode.DIRECT_HARDWARE,
    ) : this(context, textureView as View, request, onStatus, onAspectRatio, decodeMode)

    constructor(
        context: Context,
        surfaceView: SurfaceView,
        request: PlaybackRequest,
        onStatus: (PlaybackStatus) -> Unit,
        onAspectRatio: (Float) -> Unit = {},
        decodeMode: VlcDecodeMode = VlcDecodeMode.DIRECT_HARDWARE,
    ) : this(context, surfaceView as View, request, onStatus, onAspectRatio, decodeMode)

    override val telemetry = PlaybackTelemetry()
    private val publishStatus: (PlaybackStatus) -> Unit = { status ->
        telemetry.status = status
        onStatus(status)
    }

    private val handler = Handler(Looper.getMainLooper())
    private var endpoint: RtspEndpoint? = null
    private var attempt: Attempt? = null
    private var lookup: Future<*>? = null
    private var slotWait: Runnable? = null
    private var generation = 0
    private var retryAttempt = 0
    private var released = false
    private var decoder = decodeMode
    private val retry = Runnable { connect() }
    private val deadline = Runnable { failed("timeout") }
    private val watchdog = Runnable { pollFrames() }
    private val resize =
        View.OnLayoutChangeListener { _, left, top, right, bottom, _, _, _, _ ->
            attempt?.player?.vlcVout?.setWindowSize(right - left, bottom - top)
        }

    override fun start() {
        checkMainThread()
        if (released || endpoint != null) return
        endpoint = runCatching { RtspEndpoint.parse(request) }.getOrNull()
        if (endpoint == null) {
            publishStatus(PlaybackStatus.INVALID_CONFIGURATION)
            return
        }
        output.addOnLayoutChangeListener(resize)
        connect()
    }

    override fun release() {
        checkMainThread()
        if (released) return
        released = true
        output.removeOnLayoutChangeListener(resize)
        handler.removeCallbacks(retry)
        endAttempt()
        endpoint = null
    }

    private fun connect() {
        val stream = endpoint ?: return
        val host = stream.host
        val ticket = ++generation
        val startedMs = SystemClock.elapsedRealtime()
        telemetry.begin(decoder)
        publishStatus(PlaybackStatus.CONNECTING)
        if (released) return
        handler.postDelayed(deadline, request.timeoutMs)
        lookup =
            runCatching {
                resolvers.submit {
                    val address =
                        runCatching {
                            val candidate = InetAddress.getAllByName(host).firstOrNull(::isLanAddress)
                            val expectedRealm = request.credentials.recorderRealmHash
                            if (candidate != null && expectedRealm != null) {
                                val pinnedUrl = pinnedRtspUri(request.url, candidate, stream.port).toString()
                                candidate.takeIf { HikvisionDiscovery.digestRealmHash(pinnedUrl) == expectedRealm }
                            } else {
                                candidate
                            }
                        }.getOrNull()
                    handler.post {
                        if (ticket == generation && !released) {
                            lookup = null
                            if (address == null) failed("lan_resolution_failed") else launch(address, startedMs)
                        }
                    }
                }
            }.getOrElse {
                failed("resolver_busy")
                null
            }
    }

    private fun launch(
        address: InetAddress,
        startedMs: Long,
    ) {
        val stream = endpoint ?: return
        val slot = slots.tryAcquire()
        if (slot == null) {
            val ticket = generation
            slotWait =
                Runnable {
                    slotWait = null
                    if (ticket == generation && !released) launch(address, startedMs)
                }.also { handler.postDelayed(it, SLOT_POLL_MS) }
            return
        }
        runCatching {
            val core = createLibVlc(context, request.presentation)
            val player =
                runCatching { MediaPlayer(core) }.getOrElse { error ->
                    core.release()
                    throw error
                }
            val next = Attempt(core, player, startedMs, slot)
            attempt = next
            val uri = pinnedRtspUri(request.url, address, stream.port)
            val media = Media(core, uri)
            try {
                configure(media)
                player.media = media
            } finally {
                media.release()
            }

            prepareOutput(next)
            // LibVLC defers native playback until the attached surface becomes available.
            player.play()
            val transport = if (request.forceTcp) "tcp" else "udp_preferred"
            val surface = if (output is SurfaceView) "surface" else "texture"
            HikkyLog.debug(
                TAG,
                "event=attempt_started ${ids(next)} transport=$transport decoder=$decoder output=$surface",
            )
            handler.postDelayed(watchdog, FIRST_FRAME_POLL_MS)
        }.onFailure {
            if (attempt == null) slot.close()
            failed("player_setup_failed")
        }
    }

    private fun configure(media: Media) {
        media.addOption(":no-audio")
        media.addOption(":network-caching=$NETWORK_CACHE_MS")
        media.addOption(":avcodec-threads=$SOFTWARE_DECODER_THREADS")
        media.addOption(":rtsp-timeout=${(request.timeoutMs + MILLIS_PER_SECOND - 1) / MILLIS_PER_SECOND}")
        if (request.forceTcp) media.addOption(":rtsp-tcp")
        if (request.credentials.username.isNotEmpty()) {
            media.addOption(":rtsp-user=${request.credentials.username}")
            media.addOption(":rtsp-pwd=${request.credentials.password}")
        }
        when (decoder) {
            VlcDecodeMode.BUFFERED_HARDWARE -> {
                media.addOption(":no-mediacodec-dr")
                media.setHWDecoderEnabled(true, true)
            }
            VlcDecodeMode.DIRECT_HARDWARE -> media.setHWDecoderEnabled(true, true)
            VlcDecodeMode.SOFTWARE -> {
                media.addOption(":codec=avcodec")
                media.addOption(":avcodec-hw=none")
            }
        }
    }

    private fun prepareOutput(owner: Attempt) {
        val player = owner.player
        request.presentation.aspect.vlcRatio
            ?.let(player::setAspectRatio)
        player.setEventListener { event ->
            if (attempt === owner) {
                when (event.type) {
                    MediaPlayer.Event.EncounteredError -> failed("player_error")
                    MediaPlayer.Event.EndReached -> failed("stream_ended")
                }
            }
        }
        player.vlcVout.apply {
            when (output) {
                is TextureView -> setVideoView(output)
                is SurfaceView -> setVideoView(output)
            }
            setWindowSize(output.width, output.height)
            attachViews { _, _, _, width, height, sarNum, sarDen ->
                if (attempt === owner && width > 0 && height > 0) {
                    val sar = if (sarNum > 0 && sarDen > 0) sarNum.toFloat() / sarDen else 1f
                    onAspectRatio(request.presentation.aspect.ratio ?: width * sar / height)
                }
            }
        }
    }

    private fun pollFrames() {
        val active = attempt ?: return
        val stats = active.stats()
        val displayed = stats?.displayedPictures ?: 0
        val now = SystemClock.elapsedRealtime()
        stats?.let { telemetry.update(now, it) }
        if (displayed != active.displayedPictures) {
            active.displayedPictures = displayed
            active.lastProgressMs = now
            if (!active.live) {
                active.live = true
                handler.removeCallbacks(deadline)
                val elapsedMs = now - active.startedMs
                telemetry.startupMs = elapsedMs
                HikkyLog.debug(TAG, "event=first_frame ${ids(active)} elapsed_ms=$elapsedMs")
                publishStatus(PlaybackStatus.LIVE)
            }
        } else if (active.live && now - active.lastProgressMs >= request.timeoutMs) {
            failed("frame_timeout")
            return
        }
        if (attempt === active) handler.postDelayed(watchdog, if (active.live) LIVE_POLL_MS else FIRST_FRAME_POLL_MS)
    }

    private fun failed(reason: String) {
        if (released) return
        val event = "event=$reason session=${System.identityHashCode(this)}"
        if (reason == "player_error" || reason == "player_setup_failed") {
            HikkyLog.error(TAG, event)
        } else {
            HikkyLog.warn(TAG, event)
        }
        val prior = attempt
        if (prior != null && prior.live && SystemClock.elapsedRealtime() - prior.startedMs >= STABLE_PLAYBACK_MS) {
            retryAttempt = 0
        }
        val stalledOnStartup = prior?.live == false && reason == "timeout"
        endAttempt()
        if (stalledOnStartup && decoder != VlcDecodeMode.SOFTWARE) {
            decoder = VlcDecodeMode.SOFTWARE
            HikkyLog.warn(TAG, "event=decoder_fallback session=${System.identityHashCode(this)} decoder=$decoder")
            publishStatus(PlaybackStatus.RETRYING)
            handler.post(retry)
            return
        }
        val policy = request.retryPolicy
        if (policy == null) {
            publishStatus(PlaybackStatus.FAILED)
        } else {
            val delay = jitteredRetryMs(policy.baseMs, policy.maxMs, retryAttempt)
            if (retryAttempt < MAX_RETRY_ATTEMPTS) retryAttempt++
            handler.postDelayed(retry, delay)
            publishStatus(PlaybackStatus.RETRYING)
        }
    }

    private fun endAttempt() {
        generation++
        if (lookup?.cancel(true) == true) resolvers.purge()
        lookup = null
        slotWait?.let(handler::removeCallbacks)
        slotWait = null
        handler.removeCallbacks(deadline)
        handler.removeCallbacks(watchdog)
        val old = attempt ?: return
        attempt = null
        runCatching {
            val stats = old.stats()
            val rendered = stats?.displayedPictures ?: 0
            val dropped = stats?.lostPictures ?: 0
            val decoded = stats?.decodedVideo ?: 0
            val counters = "rendered=$rendered dropped=$dropped decoded=$decoded"
            HikkyLog.debug(TAG, "event=attempt_released ${ids(old)} $counters")
        }.onFailure { HikkyLog.warn(TAG, "event=playback_stats_unavailable ${ids(old)}") }
        runCatching {
            old.player.setEventListener(null)
            old.player.vlcVout.detachViews()
        }.onFailure { HikkyLog.warn(TAG, "event=playback_detach_failed ${ids(old)}") }
        releases.execute {
            runCatching(old::release).onFailure { HikkyLog.warn(TAG, "event=playback_release_failed ${ids(old)}") }
        }
    }

    private fun ids(active: Attempt): String {
        val session = System.identityHashCode(this)
        return "session=$session attempt=${System.identityHashCode(active)}"
    }

    private class Attempt(
        val core: LibVLC,
        val player: MediaPlayer,
        val startedMs: Long,
        private val slot: PlaybackSlotPool.Lease,
    ) {
        var displayedPictures = 0
        var live = false
        var lastProgressMs = startedMs

        fun release() {
            try {
                player.stop()
            } finally {
                try {
                    player.release()
                } finally {
                    try {
                        core.release()
                    } finally {
                        slot.close()
                    }
                }
            }
        }

        fun stats(): IMedia.Stats? {
            val media = player.media ?: return null
            return try {
                media.stats
            } finally {
                media.release()
            }
        }
    }

    private companion object {
        const val TAG = "CctvVlcPlayback"
        const val MILLIS_PER_SECOND = 1000
        const val NETWORK_CACHE_MS = 250
        const val SOFTWARE_DECODER_THREADS = 2
        const val FIRST_FRAME_POLL_MS = 200L
        const val LIVE_POLL_MS = 1000L
        const val SLOT_POLL_MS = 150L
        const val STABLE_PLAYBACK_MS = 10000L
        const val MAX_RETRY_ATTEMPTS = 20
        val slots = PlaybackSlotPool(MAX_TV_PLAYBACK_SESSIONS)
        const val WORKER_COUNT = 3
        const val RESOLVER_QUEUE_SIZE = 8
        val resolvers =
            ThreadPoolExecutor(
                WORKER_COUNT,
                WORKER_COUNT,
                0,
                TimeUnit.MILLISECONDS,
                ArrayBlockingQueue(RESOLVER_QUEUE_SIZE),
            )
        val releases = Executors.newFixedThreadPool(3)
    }
}

private fun createLibVlc(
    context: Context,
    presentation: PlaybackPresentation,
): LibVLC =
    LibVLC(
        context,
        arrayListOf(
            "--quiet",
            "--no-audio",
            "--no-spu",
            "--no-osd",
            "--text-renderer=none",
            "--no-metadata-network-access",
            "--stats",
        ).apply {
            presentation.maxOutputFps?.let { rate ->
                add("--video-filter=fps")
                add("--fps-fps=$rate")
            }
        },
    )

private fun checkMainThread() {
    check(Looper.myLooper() == Looper.getMainLooper()) { "Playback requires the main thread" }
}

private fun pinnedRtspUri(
    url: String,
    address: InetAddress,
    port: Int,
): Uri {
    val host = if (address is Inet6Address) "[${address.hostAddress}]" else address.hostAddress
    return Uri
        .parse(url)
        .buildUpon()
        .encodedAuthority("$host:$port")
        .build()
}
