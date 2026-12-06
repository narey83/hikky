package lan.cctv.overlay

import android.app.Activity
import android.app.AlertDialog
import android.view.WindowManager
import java.io.IOException
import java.util.concurrent.Executors

internal enum class RecorderDiscoveryMode { MANUAL, SETUP, RESCAN }

internal class SettingsDiscovery(
    private val activity: Activity,
) {
    private val executor = Executors.newSingleThreadExecutor()

    fun findRecorders(onComplete: (List<SadpDevice>) -> Unit) {
        executor.submit {
            val devices = SadpDiscovery.discover()
            activity.runOnUiThread {
                if (!activity.isFinishing && !activity.isDestroyed) onComplete(devices)
            }
        }
    }

    fun prompt(
        host: String,
        port: Int,
        activeCameras: List<CameraConfig>,
        mode: RecorderDiscoveryMode,
        onMerge: (List<CameraConfig>, RecorderIdentity?, CameraConfig?, Int) -> Unit,
    ) {
        val content = settingsColumn(activity)
        val username = content.field("Username", "")
        val password = content.field("Password", "", PASSWORD_INPUT)
        val advanced = settingsColumn(activity)
        if (mode == RecorderDiscoveryMode.MANUAL) {
            content.addView(advanced)
        } else {
            content.label("Hikky will find your cameras and save their sign-in on this TV.")
        }
        val channelIds = advanced.field("Channel numbers separated by commas", "")
        channelIds.hint = "Blank checks channels ${HikvisionDiscovery.defaultChannelIds.joinToString()}"
        val automatic = advanced.option("Discover channel numbers over HTTPS", false)
        val httpsPort = advanced.numberField("Recorder HTTPS port", HikvisionChannelEnumeration.DEFAULT_PORT)
        httpsPort.isEnabled = false
        automatic.setOnCheckedChangeListener { _, enabled -> httpsPort.isEnabled = enabled }
        val save = advanced.option("Keep credentials for discovered cameras", false)
        val follow = advanced.option("Follow this recorder if its IP changes", false)
        val title =
            if (mode == RecorderDiscoveryMode.MANUAL) "Discover streams on $host:$port" else "Sign in to your recorder"
        val dialog =
            AlertDialog
                .Builder(activity)
                .setTitle(title)
                .setView(content.scrollInDialog())
                .setNegativeButton("Cancel", null)
                .setPositiveButton(if (mode == RecorderDiscoveryMode.SETUP) "Set up cameras" else "Discover", null)
                .create()
        dialog.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                activity.validate {
                    val user = username.text.toString()
                    val secret = password.text.toString()
                    require(user.isNotEmpty() || secret.isEmpty()) { "Enter a username for the password." }
                    val selected =
                        channelIds.text
                            .toString()
                            .takeIf(String::isNotBlank)
                            ?.let(::parseHikvisionChannelIds)
                    val catalogPort =
                        httpsPort.takeIf { selected == null && automatic.isChecked }?.number("HTTPS port")
                    require(catalogPort == null || catalogPort in 1..MAX_HTTPS_PORT) { "Invalid HTTPS port." }
                    dialog.dismiss()
                    val choices =
                        DiscoveryOptions(
                            PlaybackCredentials(user, secret),
                            selected,
                            catalogPort,
                            mode != RecorderDiscoveryMode.MANUAL || save.isChecked,
                            mode == RecorderDiscoveryMode.SETUP || follow.isChecked,
                            mode,
                        )
                    checkStreams(host, port, choices, activeCameras, onMerge)
                }
            }
        }
        dialog.show()
    }

    fun rescan(
        host: String,
        port: Int,
        activeCameras: List<CameraConfig>,
        onAdd: (List<CameraConfig>) -> Unit,
    ) {
        val merge: (List<CameraConfig>, RecorderIdentity?, CameraConfig?, Int) -> Unit =
            { cameras, _, _, _ -> onAdd(cameras) }
        val credentials = savedRecorderCredentials(host, port, activeCameras)
        if (credentials == null) {
            prompt(host, port, activeCameras, RecorderDiscoveryMode.RESCAN, merge)
        } else {
            val choices = DiscoveryOptions(credentials, null, null, true, false, RecorderDiscoveryMode.RESCAN)
            checkStreams(host, port, choices, activeCameras, merge)
        }
    }

    fun close() {
        executor.shutdownNow()
    }

    private fun checkStreams(
        host: String,
        port: Int,
        choices: DiscoveryOptions,
        activeCameras: List<CameraConfig>,
        onMerge: (List<CameraConfig>, RecorderIdentity?, CameraConfig?, Int) -> Unit,
    ) {
        val progress =
            AlertDialog
                .Builder(activity)
                .setTitle("Discovering camera streams")
                .setMessage("Checking the configured recorder for video streams.")
                .setCancelable(false)
                .create()
        val scan =
            executor.submit {
                val discovered = runCatching { discoverRecorder(host, port, choices) }
                activity.runOnUiThread {
                    if (activity.isDestroyed || !progress.isShowing) return@runOnUiThread
                    progress.dismiss()
                    discovered.fold(
                        onSuccess = { result ->
                            when {
                                choices.mode == RecorderDiscoveryMode.RESCAN -> {
                                    val additions = newCameraFeeds(activeCameras, result.cameras)
                                    if (additions.isEmpty()) {
                                        activity.notifyUser("No new camera feeds found.")
                                    } else {
                                        onMerge(additions, null, null, result.port)
                                    }
                                }
                                choices.mode == RecorderDiscoveryMode.SETUP && result.hasVideo -> {
                                    onMerge(result.cameras, result.identity, result.composite, result.port)
                                }
                                else -> confirm(result, activeCameras, onMerge)
                            }
                        },
                        onFailure = { error ->
                            val message = (error as? IOException)?.message ?: "Could not discover camera streams."
                            activity.notifyUser(message)
                        },
                    )
                }
            }
        progress.setButton(AlertDialog.BUTTON_NEGATIVE, "Cancel") { _, _ -> scan.cancel(true) }
        progress.show()
    }

    private fun discoverRecorder(
        host: String,
        port: Int,
        choices: DiscoveryOptions,
    ): DiscoveredRecorder {
        val selectedPort =
            if (choices.mode == RecorderDiscoveryMode.SETUP) HikvisionDiscovery.findSetupPort(host, port) else port
        val credentials = choices.credentials
        val listed = choices.httpsPort?.let { HikvisionChannelEnumeration.list(host, it, credentials) }.orEmpty()
        val defaults =
            if (choices.mode == RecorderDiscoveryMode.RESCAN) {
                (1..RESCAN_CHANNEL_COUNT).toList()
            } else {
                HikvisionDiscovery.defaultChannelIds
            }
        val selected = choices.channelIds ?: listed.ifEmpty { defaults }
        val verified =
            runCatching {
                HikvisionDiscovery.discover(host, selectedPort, credentials.username, credentials.password, selected)
            }
        val composite =
            if (choices.mode == RecorderDiscoveryMode.RESCAN) {
                null
            } else {
                HikvisionDiscovery
                    .discoverComposite(host, selectedPort, credentials.username, credentials.password)
                    ?.let(choices::applyCredentials)
            }
        val confirmed =
            verified.getOrElse { failure ->
                if (composite == null) throw failure
                emptyList()
            }
        val cameras = confirmed.map(choices::applyCredentials)
        val proofSample = composite ?: cameras.firstOrNull()
        val identity = if (choices.follow) approveIdentity(host, proofSample) else null
        val catalogUnavailable = choices.httpsPort != null && listed.isEmpty()
        return DiscoveredRecorder(cameras, identity, choices.follow, composite, catalogUnavailable, selectedPort)
    }

    private fun confirm(
        result: DiscoveredRecorder,
        activeCameras: List<CameraConfig>,
        onMerge: (List<CameraConfig>, RecorderIdentity?, CameraConfig?, Int) -> Unit,
    ) {
        val discovered = result.cameras
        if (discovered.isEmpty() && result.composite == null) {
            activity.notifyUser(
                if (result.catalogUnavailable) {
                    "No HTTPS channel list or default video streams found. Enter channel numbers to check."
                } else {
                    "No video streams found. Check the endpoint and credentials."
                },
            )
            return
        }
        val additions = newCameraFeeds(activeCameras, discovered)
        AlertDialog
            .Builder(activity)
            .setTitle(result.title())
            .setMessage(result.description())
            .setNegativeButton("Cancel", null)
            .apply {
                if (additions.isNotEmpty()) {
                    setPositiveButton("Add ${additions.size}") { _, _ ->
                        onMerge(activeCameras + additions, result.identity, result.composite, result.port)
                        activity.notifyUser("Discovered cameras added. Save settings to use them.")
                    }
                } else if (result.identity != null || result.composite != null) {
                    setPositiveButton("Apply recorder settings") { _, _ ->
                        onMerge(activeCameras, result.identity, result.composite, result.port)
                        activity.notifyUser("Recorder details added. Save settings to apply them.")
                    }
                }
                if (activeCameras.isNotEmpty() && discovered.isNotEmpty()) {
                    setNeutralButton("Replace list") { _, _ -> confirmReplacement(result, activeCameras, onMerge) }
                }
            }.show()
    }

    private fun confirmReplacement(
        result: DiscoveredRecorder,
        activeCameras: List<CameraConfig>,
        onMerge: (List<CameraConfig>, RecorderIdentity?, CameraConfig?, Int) -> Unit,
    ) {
        AlertDialog
            .Builder(activity)
            .setTitle("Replace existing camera list?")
            .setMessage(
                "Use the discovered camera profiles. Existing names, URLs and sign-in details " +
                    "will be replaced when you save settings.",
            ).setNegativeButton("Cancel", null)
            .setPositiveButton("Replace") { _, _ ->
                val updated = preserveDiscoveredCameraDetails(activeCameras, result.cameras)
                onMerge(updated, result.identity, result.composite, result.port)
                activity.notifyUser("Camera list replaced. Save settings to use the discovered cameras.")
            }.show()
    }

    private fun approveIdentity(
        host: String,
        camera: CameraConfig?,
    ): RecorderIdentity? =
        runCatching {
            val url = camera?.mainUrl?.ifEmpty { camera.subUrl } ?: return null
            val device = SadpDiscovery.identify(host) ?: return null
            val realmHash = HikvisionDiscovery.digestRealmHash(url) ?: return null
            RecorderIdentity(RecorderIdentityKind.SADP_SERIAL, device.serialNumber, realmHash).also {
                it.validated()
            }
        }.getOrNull()

    private class DiscoveryOptions(
        val credentials: PlaybackCredentials,
        val channelIds: List<Int>?,
        val httpsPort: Int?,
        val save: Boolean,
        val follow: Boolean,
        val mode: RecorderDiscoveryMode,
    ) {
        fun applyCredentials(camera: CameraConfig): CameraConfig =
            if (save) camera.copy(username = credentials.username, password = credentials.password) else camera
    }

    private class DiscoveredRecorder(
        val cameras: List<CameraConfig>,
        val identity: RecorderIdentity?,
        val followRequested: Boolean,
        val composite: CameraConfig?,
        val catalogUnavailable: Boolean,
        val port: Int,
    ) {
        val hasVideo: Boolean get() = cameras.isNotEmpty() || composite != null

        fun title(): String {
            if (cameras.isEmpty()) return "Combined view discovered"
            val cameraLabel = if (cameras.size == 1) "camera" else "cameras"
            return "${cameras.size} $cameraLabel discovered"
        }

        fun description(): String =
            buildList {
                addAll(cameras.map(CameraConfig::name))
                if (composite != null) add("Recorder’s combined view available.")
                if (catalogUnavailable) add("HTTPS channel listing was unavailable. Checked the default channels.")
                when {
                    identity != null -> add("Save to follow the approved recorder if its IP changes.")
                    followRequested -> add("IP recovery needs a recorder identity and Digest challenge.")
                }
            }.joinToString("\n")
    }

    private companion object {
        const val RESCAN_CHANNEL_COUNT = 16
        const val MAX_HTTPS_PORT = 65535
    }
}
