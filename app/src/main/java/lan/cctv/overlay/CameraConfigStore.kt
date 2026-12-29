package lan.cctv.overlay

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileNotFoundException
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class CameraConfigStore(
    context: Context,
) {
    private val file = AtomicFile(File(context.noBackupFilesDir, "camera-config.enc"))

    fun load(): OverlayConfig =
        synchronized(storageLock) {
            val encrypted =
                try {
                    file.openRead().use { it.readNBytesCompat(MAX_CONFIG_BYTES + IV_BYTES + TAG_BYTES) }
                } catch (error: FileNotFoundException) {
                    if (file.baseFile.exists()) throw error
                    return@synchronized OverlayConfig()
                }
            require(encrypted.size > IV_BYTES + TAG_BYTES) { "Camera settings are damaged." }
            val cipher = Cipher.getInstance(TRANSFORMATION)
            val authentication = GCMParameterSpec(TAG_BYTES * Byte.SIZE_BITS, encrypted, 0, IV_BYTES)
            cipher.init(Cipher.DECRYPT_MODE, key(), authentication)
            val value = cipher.doFinal(encrypted, IV_BYTES, encrypted.size - IV_BYTES)
            try {
                CameraConfigJson.decode(value.decodeToString(), includeCredentials = true)
            } finally {
                value.fill(0)
            }
        }

    fun save(config: OverlayConfig) =
        synchronized(storageLock) {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key())
            check(cipher.iv.size == IV_BYTES)
            val value = CameraConfigJson.encode(config, includeCredentials = true).encodeToByteArray()
            val ciphertext =
                try {
                    require(value.size <= MAX_CONFIG_BYTES) { "Camera settings exceed the maximum size." }
                    cipher.doFinal(value)
                } finally {
                    value.fill(0)
                }
            val output = file.startWrite()
            var completed = false
            try {
                output.write(cipher.iv)
                output.write(ciphertext)
                file.finishWrite(output)
                completed = true
            } finally {
                if (!completed) file.failWrite(output)
            }
        }

    fun replaceIfCurrent(
        expected: OverlayConfig,
        replacement: OverlayConfig,
    ): Boolean =
        synchronized(storageLock) {
            if (load() != expected) return@synchronized false
            save(replacement)
            true
        }

    private fun key(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE).run {
            init(
                KeyGenParameterSpec
                    .Builder(
                        KEY_ALIAS,
                        KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                    ).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(AES_KEY_BITS)
                    .build(),
            )
            generateKey()
        }
    }

    private companion object {
        val storageLock = Any()
        const val KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "cctv-overlay-config-v1"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_BYTES = 12
        const val TAG_BYTES = 16
        const val AES_KEY_BITS = 256
    }
}

internal const val MAX_CONFIG_BYTES = 1024 * 1024

internal fun java.io.InputStream.readNBytesCompat(limit: Int): ByteArray {
    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
    val result = ByteArrayOutputStream()
    while (result.size() < limit) {
        val read = read(buffer, 0, minOf(buffer.size, limit - result.size()))
        if (read < 0) return result.toByteArray()
        result.write(buffer, 0, read)
    }
    require(read() == -1) { "Configuration exceeds the maximum size." }
    return result.toByteArray()
}

internal object CameraConfigJson {
    fun encode(
        config: OverlayConfig,
        includeCredentials: Boolean = false,
    ): String {
        config.validated()
        val cameras = JSONArray()
        config.cameras.forEach { camera ->
            cameras.put(camera.toJson(includeCredentials))
        }
        return JSONObject()
            .apply {
                put("version", 1)
                put("host", config.host)
                put("port", config.port)
                put("position", config.position.name)
                put("widthPercent", config.widthPercent)
                put("heightPercent", config.heightPercent ?: JSONObject.NULL)
                put("opacityPercent", config.opacityPercent)
                put("grid", config.grid.name)
                put("cameraStrip", config.cameraStrip.name)
                put("showTimestamps", config.showTimestamps)
                put("standbySuspension", config.standbySuspension)
                put("keepTextClear", config.keepTextClear)
                put("keepBottomClear", config.keepBottomClear)
                put("startOnBoot", config.startOnBoot)
                put("timeoutMs", config.timeoutMs)
                put("reconnect", config.reconnect)
                // Older builds require this field when reading an exported or retained profile.
                put(
                    "maxConcurrentStreams",
                    config.cameras.count(CameraConfig::enabled).coerceIn(1, OverlayGrid.NINE.count),
                )
                put("transport", config.transport.name)
                put("cameras", cameras)
                put("compositeCamera", config.compositeCamera?.toJson(includeCredentials) ?: JSONObject.NULL)
                put("useComposite", config.useComposite)
                put("compositeAspect", config.compositeAspect.name)
                put("individualAspect", config.individualAspect.name)
                put("largeGridQuality", config.largeGridQuality.name)
                put("pageCycleInterval", config.pageCycleInterval.name)
                if (includeCredentials) {
                    put("recorderIdentity", config.recorderIdentity?.toJson() ?: JSONObject.NULL)
                    put("autoRediscovery", config.autoRediscovery)
                }
            }.toString(2)
    }

    fun decode(
        text: String,
        includeCredentials: Boolean = false,
    ): OverlayConfig {
        require(text.encodeToByteArray().size <= MAX_CONFIG_BYTES) { "Configuration exceeds the maximum size." }
        val json = JSONObject(text)
        require(json.getInt("version") == 1) { "Unsupported configuration version." }
        val cameras = json.getJSONArray("cameras")
        val cameraConfigs =
            (0 until cameras.length()).map { index ->
                cameras.getJSONObject(index).toCameraConfig(includeCredentials, index.toString())
            }
        val composite = json.optJSONObject("compositeCamera")?.toCameraConfig(includeCredentials, "composite")
        val largeGridQuality = json.optString("largeGridQuality", LargeGridQuality.ALL_SUB.name)
        val pageCycleInterval = json.optString("pageCycleInterval", PageCycleInterval.OFF.name)
        val identity = if (includeCredentials) json.optJSONObject("recorderIdentity")?.toRecorderIdentity() else null
        return OverlayConfig(
            cameras = cameraConfigs,
            host = json.getString("host"),
            port = json.getInt("port"),
            position = OverlayPosition.valueOf(json.getString("position")),
            widthPercent = json.getInt("widthPercent"),
            heightPercent = if (json.isNull("heightPercent")) null else json.getInt("heightPercent"),
            opacityPercent = json.getInt("opacityPercent"),
            grid = OverlayGrid.valueOf(json.getString("grid")),
            cameraStrip = CameraStrip.valueOf(json.optString("cameraStrip", CameraStrip.OFF.name)),
            showTimestamps = json.getBoolean("showTimestamps"),
            standbySuspension = json.getBoolean("standbySuspension"),
            keepTextClear = json.optBoolean("keepTextClear"),
            keepBottomClear = json.optBoolean("keepBottomClear"),
            startOnBoot = json.getBoolean("startOnBoot"),
            timeoutMs = json.getInt("timeoutMs"),
            reconnect = json.getBoolean("reconnect"),
            transport = RtspTransport.valueOf(json.getString("transport")),
            recorderIdentity = identity,
            autoRediscovery = includeCredentials && json.optBoolean("autoRediscovery"),
            compositeCamera = composite,
            useComposite = json.optBoolean("useComposite", true),
            compositeAspect = DisplayAspect.valueOf(json.optString("compositeAspect", DisplayAspect.WIDE.name)),
            individualAspect = DisplayAspect.valueOf(json.optString("individualAspect", DisplayAspect.WIDE.name)),
            largeGridQuality = LargeGridQuality.valueOf(largeGridQuality),
            pageCycleInterval = PageCycleInterval.valueOf(pageCycleInterval),
        ).validated()
    }

    private fun CameraConfig.toJson(includeCredentials: Boolean): JSONObject =
        JSONObject().apply {
            put("id", id)
            put("name", name)
            put("mainUrl", mainUrl)
            put("subUrl", subUrl)
            put("enabled", enabled)
            put("group", group)
            if (includeCredentials) {
                put("username", username)
                put("password", password)
            }
        }

    private fun JSONObject.toCameraConfig(
        includeCredentials: Boolean,
        legacySlot: String,
    ): CameraConfig {
        val name = getString("name")
        val mainUrl = getString("mainUrl")
        val subUrl = getString("subUrl")
        return CameraConfig(
            name = name,
            mainUrl = mainUrl,
            subUrl = subUrl,
            username = if (includeCredentials) getString("username") else "",
            password = if (includeCredentials) getString("password") else "",
            id = if (has("id")) getString("id") else legacyCameraId(legacySlot, name, mainUrl, subUrl),
            enabled = if (has("enabled")) getBoolean("enabled") else true,
            group = if (has("group")) getString("group") else "",
        )
    }

    private fun legacyCameraId(
        slot: String,
        name: String,
        mainUrl: String,
        subUrl: String,
    ): String {
        val identity = listOf("hikky-legacy-camera", slot, name, mainUrl, subUrl).joinToString("\u0000")
        return UUID.nameUUIDFromBytes(identity.encodeToByteArray()).toString()
    }

    private fun RecorderIdentity.toJson(): JSONObject =
        JSONObject()
            .put("kind", kind.name)
            .put("identifier", identifier)
            .put("digestRealmHash", digestRealmHash ?: JSONObject.NULL)

    private fun JSONObject.toRecorderIdentity(): RecorderIdentity =
        RecorderIdentity(
            kind = RecorderIdentityKind.valueOf(getString("kind")),
            identifier = getString("identifier"),
            digestRealmHash = if (isNull("digestRealmHash")) null else getString("digestRealmHash"),
        )
}
