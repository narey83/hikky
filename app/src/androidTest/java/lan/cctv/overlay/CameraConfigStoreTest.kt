package lan.cctv.overlay

import android.content.ContextWrapper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class CameraConfigStoreTest {
    private val camera = CameraConfig("Gate", "rtsp://fixture.local/high", "rtsp://fixture.local/low", "operator", "fixture-secret")
    private val identity = RecorderIdentity(RecorderIdentityKind.SADP_SERIAL, "TEST-RECORDER", "a".repeat(64))
    private val composite =
        camera.copy(
            name = "All cameras",
            mainUrl = "rtsp://fixture.local/Streaming/Channels/001",
            subUrl = "",
            password = "fixture-composite-secret",
        )
    private val config =
        OverlayConfig(
            cameras = listOf(camera),
            host = "fixture.local",
            recorderIdentity = identity,
            autoRediscovery = true,
            compositeCamera = composite,
            useComposite = false,
            cameraStrip = CameraStrip.THREE,
            compositeAspect = DisplayAspect.STANDARD,
            largeGridQuality = LargeGridQuality.ALL_SUB,
            individualAspect = DisplayAspect.WIDE,
            pageCycleInterval = PageCycleInterval.THIRTY_SECONDS,
        )

    @Test
    fun exportsAndImportsOnlyNonSensitiveConfiguration() {
        val exported = CameraConfigJson.encode(config)
        assertFalse(exported.contains(camera.username))
        assertFalse(exported.contains(camera.password))
        assertFalse(exported.contains(identity.identifier))
        assertFalse(exported.contains(composite.password))
        val expected =
            config.copy(
                cameras = listOf(camera.copy(username = "", password = "")),
                recorderIdentity = null,
                autoRediscovery = false,
                compositeCamera = composite.copy(username = "", password = ""),
            )
        assertEquals(expected, CameraConfigJson.decode(exported))
        assertEquals(expected, CameraConfigJson.decode(CameraConfigJson.encode(config, includeCredentials = true)))
    }

    @Test
    fun existingConfigurationWithoutAppearanceSettingsUsesPlaybackDefaults() {
        val previous =
            JSONObject(CameraConfigJson.encode(config, includeCredentials = true)).apply {
                remove("compositeAspect")
                remove("individualAspect")
                remove("largeGridQuality")
                remove("pageCycleInterval")
            }
        val restored = CameraConfigJson.decode(previous.toString(), includeCredentials = true)
        assertEquals(DisplayAspect.WIDE, restored.compositeAspect)
        assertEquals(LargeGridQuality.ALL_SUB, restored.largeGridQuality)
        assertEquals(DisplayAspect.WIDE, restored.individualAspect)
        assertEquals(PageCycleInterval.OFF, restored.pageCycleInterval)
        assertEquals(config.compositeCamera, restored.compositeCamera)
    }

    @Test
    fun roundTripsLargerInventoriesWithoutChangingPlaybackLimitsOrOrder() {
        for (count in listOf(8, 16, 32, 64, 128)) {
            val cameras =
                List(count) { index ->
                    CameraConfig(
                        name = "Fixture camera $index",
                        mainUrl = "rtsp://fixture-$index.local/" + "a".repeat(650),
                        subUrl = "rtsp://fixture-$index.local/" + "b".repeat(650),
                        username = camera.username,
                        password = camera.password,
                        enabled = index % 2 == 0,
                        group = "Fixture",
                    )
                }
            val inventory = config.copy(cameras = cameras)
            val encoded = CameraConfigJson.encode(inventory, includeCredentials = true)
            val restored = CameraConfigJson.decode(encoded, includeCredentials = true)
            assertEquals(inventory, restored)
        }
    }

    @Test
    fun legacyProfilesHaveStableDistinctIdsEvenWhenTheirDetailsMatch() {
        val alias = CameraConfig(camera.name, camera.mainUrl, camera.subUrl, camera.username, camera.password)
        val original = config.copy(cameras = listOf(camera, alias))
        val legacy = JSONObject(CameraConfigJson.encode(original, includeCredentials = true))
        val cameras = legacy.getJSONArray("cameras")
        for (index in 0 until cameras.length()) {
            cameras.getJSONObject(index).apply {
                remove("id")
                remove("enabled")
                remove("group")
            }
        }
        legacy.getJSONObject("compositeCamera").remove("id")

        val migrated = CameraConfigJson.decode(legacy.toString(), includeCredentials = true)
        assertEquals(migrated, CameraConfigJson.decode(legacy.toString(), includeCredentials = true))
        assertEquals(
            2,
            migrated.cameras
                .map(CameraConfig::id)
                .distinct()
                .size,
        )
        assertTrue(migrated.cameras.all { it.enabled && it.group.isEmpty() && it.password == camera.password })
        val updated = migrated.copy(cameras = migrated.cameras.reversed())
        val saved = CameraConfigJson.encode(updated, includeCredentials = true)
        assertEquals(updated, CameraConfigJson.decode(saved, includeCredentials = true))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsDuplicateIdsInAnImportedInventory() {
        val alias = CameraConfig(camera.name, camera.mainUrl, camera.subUrl)
        val json = JSONObject(CameraConfigJson.encode(config.copy(cameras = listOf(camera, alias))))
        json.getJSONArray("cameras").getJSONObject(1).put("id", camera.id)

        CameraConfigJson.decode(json.toString())
    }

    @Test
    fun encryptsPersistentConfigurationWithAFreshIv() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val directory = File(context.cacheDir, UUID.randomUUID().toString()).apply { mkdir() }
        val store =
            CameraConfigStore(
                object : ContextWrapper(context) {
                    override fun getNoBackupFilesDir(): File = directory
                },
            )
        try {
            assertEquals(OverlayConfig(), store.load())
            store.save(config)
            val file = File(directory, "camera-config.enc")
            val first = file.readBytes()
            assertFalse(first.decodeToString().contains(camera.password))
            assertEquals(config, store.load())
            store.save(config)
            assertNotEquals(first.take(12), file.readBytes().take(12))
            assertEquals(config, store.load())
            val newConfig = config.copy(widthPercent = 45)
            assertFalse(store.replaceIfCurrent(OverlayConfig(), newConfig))
            assertEquals(config, store.load())
            assertTrue(store.replaceIfCurrent(config, newConfig))
            assertEquals(newConfig, store.load())
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsOversizedImport() {
        val oversized = ByteArray(MAX_CONFIG_BYTES + 1)
        oversized.inputStream().readNBytesCompat(MAX_CONFIG_BYTES)
    }

    @Test
    fun readsInputAtTheExactByteBudget() {
        val atLimit = ByteArray(MAX_CONFIG_BYTES) { 7 }

        assertTrue(atLimit.contentEquals(atLimit.inputStream().readNBytesCompat(MAX_CONFIG_BYTES)))
    }
}
