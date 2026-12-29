package lan.cctv.overlay

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.KeyEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.accessibility.AccessibilityManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import java.lang.ref.WeakReference

internal const val EXTRA_RETURN_TO_GRID = "lan.cctv.overlay.extra.RETURN_TO_GRID"

class SettingsActivity : Activity() {
    private val fireTv by lazy { isFireTv() }
    private val store by lazy { CameraConfigStore(this) }
    private val documents by lazy { SettingsDocuments(this) }
    private val discovery by lazy { SettingsDiscovery(this) }
    private val saveFeedback = SettingsSaveFeedback()
    private var config = OverlayConfig()
    private var savedConfig = OverlayConfig()
    private lateinit var screen: LinearLayout
    private lateinit var cameraList: SettingsCameraList
    private lateinit var options: OverlayOptions

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.decorView.viewTreeObserver.addOnWindowFocusChangeListener { focused ->
            if (focused) SettingsBlueShortcut.focus(this)
        }
        val loaded = runCatching(store::load)
        if (loaded.isFailure) {
            setContentView(
                TextView(this).apply {
                    text = "Encrypted settings could not be opened. Existing settings were preserved."
                },
            )
            return
        }
        config = loaded.getOrThrow()
        savedConfig = config
        val readyForGrid = config.cameras.any(CameraConfig::enabled) && Settings.canDrawOverlays(this)
        if (intent.action == Intent.ACTION_MAIN && readyForGrid) {
            OverlayService.command(this, OverlayService.OPEN_GRID)
            finish()
            return
        }
        render()
    }

    override fun onPause() {
        if (::options.isInitialized && currentFocus is EditText) applySettings()
        super.onPause()
    }

    override fun onDestroy() {
        saveFeedback.reset()
        documents.close()
        discovery.close()
        super.onDestroy()
    }

    private var menu: SettingsMenu? = null

    private fun render() {
        saveFeedback.reset()
        val menu = SettingsMenu(this).also { this.menu = it }
        val live = menu.section(R.string.settings_live, R.drawable.ic_material_visibility)
        screen = menu.section(R.string.settings_cameras, R.drawable.ic_material_videocam)
        val appearance = menu.section(R.string.settings_appearance, R.drawable.ic_material_tune)
        val playback = menu.section(R.string.settings_playback, R.drawable.ic_material_play_circle_filled)
        val system = menu.section(R.string.settings_system, R.drawable.ic_material_settings)
        val about = menu.section(R.string.settings_about, R.drawable.ic_material_info)

        live.overlayControls { command(it) }
        val recorder = settingsColumn(this)
        options =
            OverlayOptions(recorder, appearance, playback, config) {
                if (Settings.canDrawOverlays(this)) {
                    @Suppress("DEPRECATION")
                    startActivityForResult(Intent(this, OverlayResizeActivity::class.java), RESIZE_OVERLAY_REQUEST)
                } else {
                    openOverlayPermission()
                }
            }
        populateCameras(recorder)
        val setup = { showSetup { menu.selectSection(screen) } }
        system.button(getString(R.string.settings_setup_title), setup).leadingIcon(R.drawable.ic_material_tune)
        system.shortcutSettingsButton()
        system
            .button("Grant overlay permission", ::openOverlayPermission)
            .leadingIcon(R.drawable.ic_material_visibility)
        val advanced = system.advancedSection("Advanced diagnostics and backup")
        advanced
            .button("Import settings") { documents.choose(SettingsDocuments.ACTION_IMPORT) }
            .leadingIcon(R.drawable.ic_material_folder)
        advanced
            .button("Export settings without passwords") { documents.choose(SettingsDocuments.ACTION_EXPORT) }
            .leadingIcon(R.drawable.ic_material_save)
        advanced
            .button(getString(R.string.settings_geek_view)) { command(OverlayService.GEEK) }
            .leadingIcon(R.drawable.ic_material_assessment)
        advanced.diagnostics { savedConfig }
        saveFeedback.addTo(appearance)
        saveFeedback.addTo(playback)
        options.onChange { applySettings() }
        menu.addAbout(about)
        setContentView(menu.root)
        menu.selectFirst()
        if (intent.action == Intent.ACTION_MAIN && savedConfig.cameras.isEmpty() && !setupSeen()) setup()
    }

    private fun populateCameras(recorder: LinearLayout) {
        val search =
            SettingsRecorderSearch(screen, discovery::findRecorders) { device ->
                discoverCameras(device.host, rescan = config.cameras.isNotEmpty())
            }
        screen
            .button(getString(R.string.settings_advanced_recorder)) {
                recorder.visibility = if (recorder.visibility == View.VISIBLE) View.GONE else View.VISIBLE
            }.leadingIcon(R.drawable.ic_material_tune)
        recorder.button("Discover Hikvision streams") {
            validate {
                if (options.endpoint().first.isEmpty()) {
                    search.start()
                } else {
                    discoverCameras()
                }
            }
        }
        recorder.editComposite(this, { config.compositeCamera }) {
            applySettings(config.copy(compositeCamera = it))
        }
        recorder.button("Add Hikvision channel templates") {
            promptForTemplates(options, { config.cameras }, cameraList::update)
        }
        recorder.visibility = View.GONE
        screen.addView(recorder)
        screen.label(getString(R.string.settings_saved_cameras))
        cameraList =
            SettingsCameraList(
                this,
                config.cameras,
                onUpdated = { applySettings(config.copy(cameras = it)) },
                onRescan = {
                    validate {
                        if (options.endpoint().first.isEmpty()) search.start() else discoverCameras(rescan = true)
                    }
                },
                onSelected = { index, camera ->
                    when {
                        savedConfig.cameras.getOrNull(index) != camera -> {
                            notifyUser("This camera could not be applied.")
                        }
                        !Settings.canDrawOverlays(this) -> openOverlayPermission()
                        else -> {
                            OverlayService.selectCamera(this, index)
                            finish()
                        }
                    }
                },
            )
        screen.addView(cameraList.content)
        saveFeedback.addTo(screen)
        if (config.host.isEmpty() && config.cameras.isEmpty()) search.start()
    }

    private fun discoverCameras(
        address: String? = null,
        rescan: Boolean = false,
    ) = validate {
        val (savedHost, port) = options.endpoint()
        val host = address ?: savedHost
        require(host.isNotEmpty()) { "Choose a recorder or enter its address first." }
        val quickSetup = address != null && config.cameras.isEmpty() && config.compositeCamera == null
        if (rescan) {
            discovery.rescan(host, port, savedConfig.cameras) { cameras ->
                val merged = config.cameras + newCameraFeeds(config.cameras, cameras)
                if (applySettings(config.copy(cameras = merged))) cameraList.display(merged)
            }
            return@validate
        }
        val mode = if (quickSetup) RecorderDiscoveryMode.SETUP else RecorderDiscoveryMode.MANUAL
        discovery.prompt(host, port, config.cameras, mode) { cameras, identity, composite, discoveredPort ->
            options.chooseRecorder(host, discoveredPort)
            val discovered =
                config
                    .copy(
                        host = host,
                        port = discoveredPort,
                        recorderIdentity = identity,
                        autoRediscovery = identity != null,
                        cameras = cameras,
                    ).withDiscoveredComposite(composite)
            options.updateRecorderApproval(discovered)
            if (applySettings(discovered)) {
                cameraList.display(cameras)
                if (quickSetup) {
                    if (Settings.canDrawOverlays(this)) command(OverlayService.OPEN_GRID) else openOverlayPermission()
                }
            } else {
                options.chooseRecorder(config.host, config.port)
                options.updateRecorderApproval(config)
            }
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (menu?.returnToRail(event, currentFocus) == true) return true
        val backToGrid = event.keyCode == KeyEvent.KEYCODE_BACK && returnsToGrid
        val remoteShortcut =
            RemoteShortcutBinding.matches(this, event, fireTv) &&
                (!fireTv || BlueShortcutConsent.isGranted(this))
        val handled = backToGrid || remoteShortcut
        if (handled && event.action == KeyEvent.ACTION_UP && !event.isCanceled) {
            if (backToGrid) {
                OverlayService.command(this, OverlayService.OPEN_GRID)
                finish()
            } else if (event.eventTime - event.downTime in 0L until ViewConfiguration.getLongPressTimeout().toLong()) {
                finish()
            }
        }
        return handled || super.dispatchKeyEvent(event)
    }

    private val returnsToGrid: Boolean
        get() =
            intent.getBooleanExtra(EXTRA_RETURN_TO_GRID, false) &&
                savedConfig.cameras.any(CameraConfig::enabled) &&
                Settings.canDrawOverlays(this)

    private fun applySettings(draft: OverlayConfig = config): Boolean =
        runCatching { options.read(draft) }.fold(
            onSuccess = { changed ->
                if (changed == savedConfig) {
                    true
                } else {
                    persist(changed).also { saved -> if (saved) saveFeedback.show() }
                }
            },
            onFailure = { error ->
                notifyUser(error.message.orEmpty())
                false
            },
        )

    private fun persist(
        changed: OverlayConfig,
        message: String? = null,
    ): Boolean =
        runCatching { store.replaceIfCurrent(savedConfig, changed) }.fold(
            onSuccess = { replaced ->
                if (replaced) {
                    config = changed
                    savedConfig = changed
                    options.updateRecorderApproval(changed)
                    OverlayService.reloadIfRunning(this)
                    message?.let(::notifyUser)
                } else {
                    notifyUser("The recorder settings changed in the background. Reopen settings, then try again.")
                }
                replaced
            },
            onFailure = {
                notifyUser("Settings could not be saved. Existing settings were preserved.")
                false
            },
        )

    @Deprecated("Uses framework document-picker results.")
    override fun onActivityResult(
        requestCode: Int,
        resultCode: Int,
        data: Intent?,
    ) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == RESIZE_OVERLAY_REQUEST) {
            if (resultCode == RESULT_OK) {
                runCatching(store::load).getOrNull()?.let { updated ->
                    config = updated
                    savedConfig = updated
                    options.updateRecorderApproval(updated)
                }
            }
            return
        }
        documents.handleResult(requestCode, resultCode, data?.data, savedConfig) { imported ->
            confirmImport(imported) {
                if (persist(imported, "Configuration imported.")) render()
            }
        }
    }
}

private fun Activity.command(action: String) {
    if (action != OverlayService.HIDE && !Settings.canDrawOverlays(this)) {
        openOverlayPermission()
        return
    }
    OverlayService.command(this, action)
    if (action != OverlayService.HIDE) finish()
}

private fun Activity.promptForTemplates(
    options: OverlayOptions,
    cameras: () -> List<CameraConfig>,
    onAdded: (List<CameraConfig>) -> Unit,
) = validate {
    val (host, port) = options.endpoint()
    require(host.isNotEmpty()) { "Enter the NVR hostname or IPv4 address first." }
    val content = settingsColumn(this)
    val channelIds = content.field("Channel numbers separated by commas", "")
    channelIds.hint = "For example, 1, 3, 8"
    val dialog =
        AlertDialog
            .Builder(this)
            .setTitle("Add Hikvision channel templates")
            .setView(content.scrollInDialog())
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Add", null)
            .create()
    dialog.setOnShowListener {
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            validate {
                val added = addHikvisionTemplates(cameras(), host, port, channelIds.text.toString())
                onAdded(added)
                dialog.dismiss()
            }
        }
    }
    dialog.show()
}

internal object SettingsBlueShortcut {
    private var activity: WeakReference<SettingsActivity>? = null

    fun focus(settings: SettingsActivity) {
        activity = WeakReference(settings)
    }

    fun hasFocus(): Boolean = focusedActivity() != null

    fun exit() {
        focusedActivity()?.finish()
    }

    private fun focusedActivity(): SettingsActivity? {
        val settings = activity?.get()
        return settings?.takeIf { it.hasWindowFocus() && !it.isFinishing }
    }
}

internal fun Activity.openOverlayPermission() {
    try {
        startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION))
    } catch (_: ActivityNotFoundException) {
        notifyUser("This firmware has no overlay permission screen. See the installation guide.")
    }
}

private fun LinearLayout.overlayControls(command: (String) -> Unit) {
    button("Show overlay") { command(OverlayService.SHOW) }.leadingIcon(R.drawable.ic_material_visibility)
    button("Hide overlay") { command(OverlayService.HIDE) }.leadingIcon(R.drawable.ic_material_visibility_off)
    button("Fullscreen CCTV") { command(OverlayService.FULLSCREEN) }.leadingIcon(R.drawable.ic_material_fullscreen)
}

private fun LinearLayout.diagnostics(savedConfig: () -> OverlayConfig) {
    button("Debug logs") { context.startActivity(Intent(context, DebugLogsActivity::class.java)) }
        .leadingIcon(R.drawable.ic_material_search)
    button("Diagnostics") {
        val config = savedConfig()
        val permission = if (Settings.canDrawOverlays(context)) "granted" else "required"
        val recovery = if (config.autoRediscovery) "on" else "off"
        val details =
            listOf(
                "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
                "Overlay permission $permission",
                "${config.cameras.size} saved cameras",
                "${config.cameras.count(CameraConfig::enabled)} enabled cameras",
                "Automatic recorder IP recovery $recovery",
                if (config.compositeCamera == null) "Combined view unavailable" else "Combined view configured",
            ).joinToString("\n")
        AlertDialog
            .Builder(context)
            .setTitle("Diagnostics")
            .setMessage(details)
            .setPositiveButton("Close", null)
            .show()
    }.leadingIcon(R.drawable.ic_material_info)
}

private fun OverlayConfig.withDiscoveredComposite(discovered: CameraConfig?): OverlayConfig {
    val existing = compositeCamera
    if (discovered == null || (existing?.mainUrl == discovered.mainUrl && discovered.username.isEmpty())) return this
    return copy(compositeCamera = discovered)
}

private fun LinearLayout.editComposite(
    activity: Activity,
    current: () -> CameraConfig?,
    onChange: (CameraConfig?) -> Unit,
) {
    button("Edit recorder’s combined view") {
        activity.editCameraProfile("Recorder’s combined view", current()) { composite ->
            onChange(composite)
        }
    }
}

private fun LinearLayout.shortcutSettingsButton() {
    button(context.getString(context.shortcutLabel()), context::showShortcutSettings)
        .leadingIcon(R.drawable.ic_material_settings)
}

internal fun Context.shortcutLabel(): Int = R.string.remote_shortcut_service_label

internal fun Context.showShortcutSettings() {
    val manager = getSystemService(AccessibilityManager::class.java)
    val enabled =
        manager?.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)?.any {
            val info = it.resolveInfo.serviceInfo
            info.packageName == packageName && info.name == BlueShortcutService::class.java.name
        } == true
    val consent = BlueShortcutConsent.isGranted(this)
    val status =
        when {
            enabled && consent -> R.string.blue_shortcut_enabled
            enabled -> R.string.blue_shortcut_consent_required
            else -> R.string.blue_shortcut_disabled
        }
    val setup = if (isFireTv()) R.string.fire_menu_shortcut_setup else R.string.blue_shortcut_setup
    AlertDialog
        .Builder(this)
        .setTitle(shortcutLabel())
        .setMessage(getString(setup, getString(status), RemoteShortcutBinding.label(this)))
        .setNegativeButton(android.R.string.cancel, null)
        .setNeutralButton(R.string.remote_button_choose) { _, _ -> RemoteShortcutBinding.choose(this) }
        .setPositiveButton(
            if (consent) R.string.blue_shortcut_open_accessibility else R.string.blue_shortcut_agree,
        ) { _, _ ->
            BlueShortcutConsent.grant(this)
            try {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            } catch (_: ActivityNotFoundException) {
                notifyUser(getString(R.string.shortcut_settings_unavailable))
            } catch (_: SecurityException) {
                notifyUser(getString(R.string.shortcut_settings_unavailable))
            }
        }.show()
}
