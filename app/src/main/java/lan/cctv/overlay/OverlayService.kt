package lan.cctv.overlay

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.Network
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.PowerManager
import android.provider.Settings
import android.view.WindowManager
import android.widget.Toast

class OverlayService : Service() {
    private val windowManager by lazy { getSystemService(WindowManager::class.java) }
    private val store by lazy { CameraConfigStore(this) }
    private var content: OverlayContent? = null
    private val geometry by lazy { OverlayGeometry(this) }
    private var mode = OverlayMode.COMPACT
    private var previousMode = OverlayMode.COMPACT
    private var positionOverride: OverlayPosition? = null
    private var cameraIndex = 0
    private var fullscreenPage = 0
    private var cameraGroup: String? = null
    private var selectedCameraId: String? = null
    private var catalog = OverlayCameraCatalog(OverlayConfig(), StreamAllocation(0), null)
    private val streamAllocation by lazy { StreamAllocation.forDevice() }
    private val adaptPlayback: (LargeGridQuality, Int) -> Unit = { quality, sessions ->
        streamAllocation.reducePressure(quality, sessions)?.let { adjustment ->
            HikkyLog.debug(TAG, "event=playback_budget_adjusted mode=$mode change=$adjustment count=$sessions")
            render()
        }
    }
    private var activeConfig: OverlayConfig? = null
    private var contentAspect: Float? = null
    private var contentGrid: OverlayGrid? = null
    private var contentStrip: StripShape? = null
    private var stripPageIndex = 0
    private var stripPage: CameraPage? = null
    private var geekFullscreen = false
    private var interactionOrigin: OverlaySelection? = null
    private var warmHidden = false
    private var sizePreview: SizePreview? = null
    private val warmExpiry = Runnable { stopSelf() }
    private val stopAfterWindowDenial: (RuntimeException) -> Unit = { exception ->
        HikkyLog.warn(TAG, "event=window_denied reason=${exception.javaClass.simpleName}")
        stopSelf()
    }
    private var network: Network? = null
    private var networkWasLost = false
    private var destroying = false
    private val handler = Handler(android.os.Looper.getMainLooper())
    private val textAvoidance by lazy { OverlayTextAvoidance(handler, geometry, ::updateWindow) }
    private val power by lazy { getSystemService(PowerManager::class.java) }
    private val cycleInterval: PageCycleInterval
        get() =
            when {
                !canCyclePages -> PageCycleInterval.OFF
                mode == OverlayMode.COMPACT -> PageCycleInterval.TEN_SECONDS
                else -> activeConfig?.pageCycleInterval ?: PageCycleInterval.OFF
            }
    private val canCyclePages: Boolean
        get() =
            (stripPage?.let { it.pageCount > 1 } ?: (mode.isPagedGrid && catalog.hasMorePages)) &&
                interactionOrigin == null &&
                !warmHidden &&
                !destroying &&
                network != null &&
                !networkWasLost &&
                power.isInteractive &&
                content?.layout?.isShown == true
    private val pageCycle by lazy {
        OverlayPageCycle(
            postDelayed = { task, delay -> handler.postDelayed(task, delay) },
            removeCallbacks = handler::removeCallbacks,
            interval = { cycleInterval },
            advance = {
                val strip = stripPage
                if (strip != null) {
                    stripPageIndex = (strip.index + 1) % strip.pageCount
                } else {
                    fullscreenPage = catalog.nextPage(fullscreenPage)
                    HikkyLog.debug(TAG, "event=camera_page_cycled page=${fullscreenPage + 1}")
                }
                render()
            },
        )
    }
    private val recovery by lazy { RecorderRecovery(store, handler) }
    private val connectivity by lazy { getSystemService(ConnectivityManager::class.java) }
    private val networkEvents =
        object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(next: Network) {
                handler.post {
                    if (destroying) return@post
                    val changed = networkWasLost || (network != null && network != next)
                    network = next
                    networkWasLost = false
                    if (changed && activeConfig != null) render() else pageCycle.reschedule()
                }
            }

            override fun onLost(previous: Network) {
                handler.post {
                    if (!destroying && network == previous) {
                        networkWasLost = true
                        pageCycle.cancel()
                    }
                }
            }
        }
    private val screenEvents =
        object : BroadcastReceiver() {
            override fun onReceive(
                context: Context,
                intent: Intent,
            ) {
                if (activeConfig?.standbySuspension == true) {
                    render()
                } else {
                    if (content != null && activeConfig?.keepTextClear == true) updateWindow()
                    pageCycle.reschedule()
                }
            }
        }

    override fun onCreate() {
        super.onCreate()
        running = true
        network = connectivity.activeNetwork
        connectivity.registerDefaultNetworkCallback(networkEvents)
        val filter =
            IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
            }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(screenEvents, filter, RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(screenEvents, filter)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private val handleSizePreview: (Intent?) -> Boolean = { intent ->
        when (intent?.action) {
            PREVIEW_SIZE -> {
                val width = intent.getIntExtra(EXTRA_WIDTH, OverlayConfig().widthPercent)
                val current = sizePreview
                if (current == null) {
                    val previous = mode.takeIf { content != null && !warmHidden }
                    sizePreview = SizePreview(width, previous, interactionOrigin, geekFullscreen)
                    geekFullscreen = false
                    handler.removeCallbacks(warmExpiry)
                    warmHidden = false
                    mode = OverlayMode.COMPACT
                    interactionOrigin = null
                    render()
                } else {
                    sizePreview = current.copy(width = width)
                    updateWindow()
                }
                true
            }
            END_SIZE_PREVIEW -> {
                sizePreview?.let { preview ->
                    sizePreview = null
                    if (preview.previousMode == null) {
                        stopSelf()
                    } else {
                        mode = preview.previousMode
                        interactionOrigin = preview.previousInteraction
                        geekFullscreen = preview.previousGeek
                        render()
                    }
                }
                true
            }
            else -> false
        }
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        startForeground(NOTIFICATION_ID, overlayNotification(this))
        if (handleSizePreview(intent)) return START_NOT_STICKY
        pageCycle.cancel()
        val action = intent?.action
        if (stopRequested(action, warmHidden) || !Settings.canDrawOverlays(this)) {
            stopSelf()
        } else if (prepareOverlay(action)) {
            val previousLayout = mode
            if (action in fullscreenEntryActions) {
                geekFullscreen = action == GEEK
                interactionOrigin = interactionOrigin ?: OverlaySelection(mode, cameraIndex)
                fullscreenPage = 0
                cameraGroup = null
                mode = OverlayMode.FULLSCREEN
            } else {
                handleAction(intent)
            }
            when {
                action == SHOW -> if (content == null) render()
                action == MOVE -> updateWindow()
                resizeActions.contains(action) -> {
                    if (sharesLayout(previousLayout, mode)) updateWindow() else render()
                }
                else -> render()
            }
            pageCycle.reschedule()
        }
        return START_NOT_STICKY
    }

    private fun handleAction(intent: Intent?) {
        fun switchMode(next: OverlayMode) {
            previousMode = previousModeAfterChange(mode, next, previousMode, interactionOrigin)
            mode = next
        }

        when (intent?.action) {
            EXPAND -> switchMode(OverlayMode.EXPANDED)
            FULLSCREEN, SELECT_ALL, SELECT_PAGE -> {
                fullscreenPage = intent.getIntExtra(EXTRA_INDEX, fullscreenPage)
                cameraGroup = resolveCameraGroup(cameraGroup, intent.getStringExtra(EXTRA_GROUP))
                switchMode(OverlayMode.FULLSCREEN)
            }
            RESTORE -> mode = previousMode
            SELECT -> {
                cameraIndex = intent.getIntExtra(EXTRA_INDEX, 0)
                selectedCameraId = null
                switchMode(OverlayMode.CAMERA)
            }
            NEXT_CAMERA -> {
                when {
                    activeConfig?.combinedView(mode) != null -> switchMode(OverlayMode.CAMERA)
                    mode.isPagedGrid -> fullscreenPage = catalog.nextPage(fullscreenPage)
                    else -> {
                        cameraIndex = catalog.nextCamera(cameraIndex)
                        selectedCameraId = null
                    }
                }
            }
            MOVE -> positionOverride = nextOverlayPosition(positionOverride ?: activeConfig?.position)
            RELOAD -> {
                positionOverride = null
                stripPageIndex = 0
            }
            INTERACT -> {
                geekFullscreen = false
                val result = toggleInteraction(OverlaySelection(mode, cameraIndex), interactionOrigin)
                mode = result.selection.mode
                selectedCameraId = selectedCameraId.takeIf { cameraIndex == result.selection.index }
                cameraIndex = result.selection.index
                interactionOrigin = result.origin
            }
        }
    }

    private fun render() {
        removeWindow()
        val config =
            runCatching(store::load).getOrElse {
                HikkyLog.warn(TAG, "event=configuration_unavailable")
                stopSelf()
                return
            }
        activeConfig = config
        if (config.standbySuspension && !power.isInteractive) {
            if (warmHidden) stopSelf()
            return
        }
        catalog = OverlayCameraCatalog(config, streamAllocation, cameraGroup)
        val pageIndex =
            if (mode == OverlayMode.COMPACT && config.cameraStrip != CameraStrip.OFF) stripPageIndex else fullscreenPage
        val view = catalog.view(mode, cameraIndex, selectedCameraId, pageIndex)
        stripPage = view.stripPage
        if (stripPage == null) fullscreenPage = view.controls.page.index
        view.controls.selectedIndex?.let { index ->
            cameraIndex = index
            selectedCameraId = config.cameras[index].id
        }
        val next =
            OverlayContent(
                context = this,
                onCameraUnavailable = { recovery.request(config, ::render) },
                onPlaybackPressure = adaptPlayback,
                appearance = view.appearance(mode, interactionOrigin != null),
                onPrimaryAspect = { aspect ->
                    if (contentAspect != aspect) {
                        contentAspect = aspect
                        updateWindow()
                    }
                },
            )
        try {
            contentGrid = view.playback.grid
            contentStrip = view.playback.strip
            windowManager.addView(next.layout, windowParams(config, view.playback.grid))
            content = next
            next.populate(view.playback, streamAllocation)
            if (geekFullscreen) attachGeekView(this, next)
            if (!geekFullscreen && interactionOrigin != null) attachOverlayControls(this, next, view.controls)
            logOverlayReady(next.sessionCount, mode, view.composite)
            pageCycle.reschedule()
        } catch (exception: WindowManager.BadTokenException) {
            stopAfterWindowDenial(exception)
        } catch (exception: SecurityException) {
            stopAfterWindowDenial(exception)
        }
    }

    private fun updateWindow() {
        if (destroying) return
        val view = content?.layout
        val config = activeConfig
        if (view == null || config == null) {
            render()
            return
        }
        val grid = contentGrid ?: config.grid
        try {
            windowManager.updateViewLayout(view, windowParams(config, grid))
        } catch (exception: WindowManager.BadTokenException) {
            stopAfterWindowDenial(exception)
        } catch (exception: SecurityException) {
            stopAfterWindowDenial(exception)
        } catch (exception: IllegalArgumentException) {
            stopAfterWindowDenial(exception)
        }
    }

    private fun windowParams(
        config: OverlayConfig,
        grid: OverlayGrid,
    ): WindowManager.LayoutParams {
        val compact = mode == OverlayMode.COMPACT && interactionOrigin == null
        val preferred = positionOverride ?: config.position
        val corners = overlayCorners(preferred, compact && config.keepBottomClear)
        val position = corners.first()
        val params =
            geometry.params(
                sizePreview?.let { config.copy(widthPercent = it.width) } ?: config,
                grid,
                OverlayWindowState(mode, position, contentAspect, interactionOrigin != null, warmHidden),
                contentStrip,
            )
        if (sizePreview != null) keepResizeControlsClear(params)
        val avoidText =
            compact && sizePreview == null && config.keepTextClear && !warmHidden && power.isInteractive
        if (avoidText) textAvoidance.place(params, corners)
        textAvoidance.observe(avoidText)
        return params
    }

    private fun prepareOverlay(action: String?): Boolean {
        val config = activeConfig
        if (action != TOGGLE || config == null) {
            if (warmHidden) {
                warmHidden = false
                handler.removeCallbacks(warmExpiry)
                if (action == SHOW) updateWindow()
            }
            return true
        }
        if (mode == OverlayMode.COMPACT && config.combinedView(mode) != null && content != null) {
            warmHidden = !warmHidden
            handler.removeCallbacks(warmExpiry)
            if (warmHidden) handler.postDelayed(warmExpiry, WARM_RESUME_MS)
            updateWindow()
            HikkyLog.debug(TAG, if (warmHidden) "event=preview_hidden" else "event=preview_resumed")
        } else {
            stopSelf()
        }
        return false
    }

    private fun removeWindow() {
        pageCycle.cancel()
        contentAspect = null
        contentGrid = null
        contentStrip = null
        stripPage = null
        textAvoidance.observe(false)
        val previous = content ?: return
        content = null
        previous.close()
        try {
            windowManager.removeViewImmediate(previous.layout)
        } catch (exception: IllegalArgumentException) {
            HikkyLog.warn(TAG, "event=window_already_detached reason=${exception.javaClass.simpleName}")
        }
    }

    override fun onDestroy() {
        destroying = true
        running = false
        recovery.close()
        unregisterReceiver(screenEvents)
        connectivity.unregisterNetworkCallback(networkEvents)
        handler.removeCallbacksAndMessages(null)
        removeWindow()
        super.onDestroy()
    }

    companion object {
        const val SHOW = "show"
        const val HIDE = "hide"
        const val TOGGLE = "toggle"
        const val INTERACT = "interact"
        internal const val COMPOSITE_FPS = 4
        internal const val OPEN_GRID = "open_grid"
        const val EXPAND = "expand"
        const val FULLSCREEN = "fullscreen"
        const val GEEK = "geek"
        const val RESTORE = "restore"
        const val SELECT = "select"
        const val SELECT_ALL = "select_all"
        private const val SELECT_PAGE = "select_page"
        const val NEXT_CAMERA = "next"
        const val MOVE = "move"
        const val RELOAD = "reload"
        private const val PREVIEW_SIZE = "preview_size"
        private const val END_SIZE_PREVIEW = "end_size_preview"
        private const val EXTRA_WIDTH = "preview_width"
        private const val EXTRA_INDEX = "camera_index"
        private const val EXTRA_GROUP = "camera_group"
        private val fullscreenEntryActions = setOf(OPEN_GRID, GEEK)
        private val resizeActions = setOf(EXPAND, FULLSCREEN, RESTORE)
        private const val NOTIFICATION_ID = 2
        private const val WARM_RESUME_MS = 8_000L
        private const val TAG = "CctvOverlay"

        private var running = false

        internal fun reloadIfRunning(context: Context) {
            if (running) command(context, RELOAD)
        }

        internal fun previewSize(
            context: Context,
            width: Int,
        ) {
            val intent =
                Intent(context, OverlayService::class.java).setAction(PREVIEW_SIZE).putExtra(EXTRA_WIDTH, width)
            launch(context, intent)
        }

        internal fun endSizePreview(context: Context) {
            if (running) command(context, END_SIZE_PREVIEW)
        }

        fun command(
            context: Context,
            action: String,
        ) {
            val intent = Intent(context, OverlayService::class.java).setAction(action)
            if (action == HIDE) {
                context.stopService(intent)
            } else {
                launch(context, intent)
            }
        }

        fun selectCamera(
            context: Context,
            index: Int,
        ) {
            launch(context, Intent(context, OverlayService::class.java).setAction(SELECT).putExtra(EXTRA_INDEX, index))
        }

        internal fun selectPage(
            context: Context,
            index: Int,
            group: String? = null,
        ) {
            val intent = Intent(context, OverlayService::class.java).setAction(SELECT_PAGE)
            intent.putExtra(EXTRA_INDEX, index)
            group?.let { intent.putExtra(EXTRA_GROUP, it) }
            launch(context, intent)
        }

        private fun launch(
            context: Context,
            intent: Intent,
        ) {
            try {
                context.startOverlayForegroundService(intent)
            } catch (exception: IllegalStateException) {
                HikkyLog.warn(TAG, "event=foreground_start_denied reason=${exception.javaClass.simpleName}")
                if (intent.action != Intent.ACTION_BOOT_COMPLETED) {
                    Toast.makeText(context, R.string.overlay_start_denied, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
}

private fun sharesLayout(
    before: OverlayMode,
    after: OverlayMode,
): Boolean = before == after || (before.isPagedGrid && after.isPagedGrid)

private data class SizePreview(
    val width: Int,
    val previousMode: OverlayMode?,
    val previousInteraction: OverlaySelection?,
    val previousGeek: Boolean,
)

private data class OverlaySelection(
    val mode: OverlayMode,
    val index: Int,
)

private data class OverlayInteractionUpdate(
    val selection: OverlaySelection,
    val origin: OverlaySelection?,
)

private fun toggleInteraction(
    current: OverlaySelection,
    origin: OverlaySelection?,
): OverlayInteractionUpdate {
    if (origin != null) return OverlayInteractionUpdate(origin, null)
    val target = if (current.mode == OverlayMode.CAMERA) current.mode else OverlayMode.FULLSCREEN
    return OverlayInteractionUpdate(current.copy(mode = target), current)
}

private fun previousModeAfterChange(
    mode: OverlayMode,
    next: OverlayMode,
    previous: OverlayMode,
    origin: OverlaySelection?,
): OverlayMode = if (mode != next && origin == null) mode else previous

private const val OVERLAY_NOTIFICATION_CHANNEL = "cctv_overlay"

private fun overlayNotification(context: Context): Notification =
    with(context) {
        val controls =
            PendingIntent.getActivity(
                this,
                0,
                Intent(this, SettingsActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE,
            )
        val hide =
            PendingIntent.getService(
                this,
                0,
                Intent(this, OverlayService::class.java).setAction(OverlayService.HIDE),
                PendingIntent.FLAG_IMMUTABLE,
            )
        overlayNotificationBuilder(OVERLAY_NOTIFICATION_CHANNEL, getString(R.string.overlay_channel))
            .setContentTitle(getString(R.string.app_name))
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setContentIntent(controls)
            .addAction(Notification.Action.Builder(null, getString(R.string.hide_overlay), hide).build())
            .setOngoing(true)
            .build()
    }

private fun attachOverlayControls(
    context: Context,
    content: OverlayContent,
    page: OverlayCameraPage,
) {
    val returnToOverlay = {
        HikkyLog.debug("CctvOverlay", "event=interactive_return_requested")
        OverlayService.command(context, OverlayService.INTERACT)
    }
    val controls =
        OverlayRemoteControls(
            context,
            page,
            OverlayRemoteActions(
                onSelection = { index ->
                    if (index == null) {
                        OverlayService.command(context, OverlayService.SELECT_ALL)
                    } else {
                        OverlayService.selectCamera(context, index)
                    }
                },
                onPage = { index -> OverlayService.selectPage(context, index) },
                onGroup = { group -> OverlayService.selectPage(context, 0, group.orEmpty()) },
                onReturn = returnToOverlay,
                onSettings = {
                    val intent =
                        Intent(context, SettingsActivity::class.java)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                            .putExtra(EXTRA_RETURN_TO_GRID, true)
                    context.startActivity(intent)
                    OverlayService.command(context, OverlayService.HIDE)
                },
            ),
        )
    content.onBack = { if (!controls.closeCameraPicker()) returnToOverlay() }
    content.setFullscreenControls(controls)
}

private fun logOverlayReady(
    sessions: Int,
    mode: OverlayMode,
    composite: Boolean,
) = HikkyLog.debug("CctvOverlay", "event=overlay_ready sessions=$sessions mode=$mode composite=$composite")

private fun attachGeekView(
    context: Context,
    content: OverlayContent,
) {
    content.onBack = { OverlayService.command(context, OverlayService.INTERACT) }
    content.geek.showFullscreen()
}

private fun OverlayPlaybackView.appearance(
    mode: OverlayMode,
    interactive: Boolean,
): OverlayContentAppearance =
    OverlayContentAppearance(
        useSingleAspect = playback.grid == OverlayGrid.ONE && playback.strip == null,
        fillTiles = mode != OverlayMode.COMPACT || playback.strip != null,
        coverBackground = interactive || mode == OverlayMode.FULLSCREEN || mode == OverlayMode.CAMERA,
        presentation =
            PlaybackPresentation(
                maxOutputFps = OverlayService.COMPOSITE_FPS.takeIf { composite },
                aspect = if (composite) playback.config.compositeAspect else playback.config.individualAspect,
            ),
    )

private fun stopRequested(
    action: String?,
    warmHidden: Boolean,
): Boolean = action == OverlayService.HIDE || (action == OverlayService.RELOAD && warmHidden)

private fun Context.keepResizeControlsClear(params: WindowManager.LayoutParams) {
    val metrics = resources.displayMetrics
    val clearance = (RESIZE_PANEL_CLEARANCE_DP * metrics.density).toInt()
    val maxHeight = (metrics.heightPixels - clearance - params.y).coerceAtLeast(1)
    if (params.height <= maxHeight) return
    params.width = (params.width.toLong() * maxHeight / params.height).toInt().coerceAtLeast(1)
    params.height = maxHeight
}
