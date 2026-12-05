package lan.cctv.overlay

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONObject
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class CameraCommissioningTest {
    @Test
    fun installAndVerifyLiveProfile() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("commissioning") == "true")
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val spool = File(context.filesDir, "commissioning.json")
        val saved =
            runCatching {
                val input =
                    try {
                        spool.inputStream().use { it.readNBytesCompat(MAX_CONFIG_BYTES) }
                    } finally {
                        check(!spool.exists() || spool.delete())
                    }
                val profile =
                    try {
                        profileFrom(JSONObject(input.decodeToString()))
                    } finally {
                        input.fill(0)
                    }
                val store = CameraConfigStore(context)
                val stale = InstrumentationRegistry.getArguments().getString("staleHost")
                val current = if (stale.isNullOrBlank()) profile else moveRecorder(profile, stale)
                store.save(current)
                store.load() == current
            }.getOrDefault(false)
        assertTrue("Commissioning did not persist the supplied camera profile", saved)
    }

    @Test
    fun updateCommissionedAppearance() {
        val args = InstrumentationRegistry.getArguments()
        assumeTrue(args.getString("updateAppearance") == "true")
        val store = CameraConfigStore(InstrumentationRegistry.getInstrumentation().targetContext)
        val existing = store.load()
        val updated =
            existing.copy(
                opacityPercent = requireNotNull(args.getString("opacityPercent")).toInt(),
                individualAspect = DisplayAspect.valueOf(requireNotNull(args.getString("individualAspect"))),
                largeGridQuality =
                    args.getString("largeGridQuality")?.let(LargeGridQuality::valueOf)
                        ?: existing.largeGridQuality,
            )
        assertTrue("Saved settings changed concurrently", store.replaceIfCurrent(existing, updated))
        assertTrue("Appearance settings did not round trip", store.load() == updated)
    }

    private fun profileFrom(json: JSONObject): OverlayConfig {
        val endpoint = OverlayConfig(host = json.getString("host"), port = json.getInt("port")).validated()
        val username = json.getString("username")
        val password = json.getString("password")
        val cameras = HikvisionDiscovery.discover(endpoint.host, endpoint.port, username, password)
        check(cameras.size == EXPECTED_CAMERAS)
        val composite = HikvisionDiscovery.discoverComposite(endpoint.host, endpoint.port, username, password)
        val sample = composite?.mainUrl ?: cameras.first().mainUrl.ifEmpty { cameras.first().subUrl }
        val device = checkNotNull(SadpDiscovery.identify(endpoint.host))
        val realm = checkNotNull(HikvisionDiscovery.digestRealmHash(sample))
        return endpoint.copy(
            cameras = cameras.map { it.copy(username = username, password = password) },
            compositeCamera = composite?.copy(username = username, password = password),
            useComposite = InstrumentationRegistry.getArguments().getString("individualGrid") != "true",
            recorderIdentity = RecorderIdentity(RecorderIdentityKind.SADP_SERIAL, device.serialNumber, realm),
            autoRediscovery = true,
        )
    }

    private companion object {
        const val EXPECTED_CAMERAS = 4
    }
}
