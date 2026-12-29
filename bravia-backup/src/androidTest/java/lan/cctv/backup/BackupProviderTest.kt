package lan.cctv.backup

import android.content.ContentResolver
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.FileNotFoundException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BackupProviderTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun backupIsPrivateAndUriGrantsAreSupported() {
        val authority = checkNotNull(BackupProvider.URI.authority)
        val provider = checkNotNull(context.packageManager.resolveContentProvider(authority, 0))
        assertFalse(provider.exported)
        assertTrue(provider.grantUriPermissions)
        assertEquals("application/json", context.contentResolver.getType(BackupProvider.URI))
    }

    @Test
    fun unsupportedUrisAndModesCannotOpenBackup() {
        val otherUri = BackupProvider.URI.buildUpon().appendPath("other").build()
        assertOpenFails(context.contentResolver, otherUri, "r")
        assertOpenFails(context.contentResolver, BackupProvider.URI, "rw")
    }

    private fun assertOpenFails(resolver: ContentResolver, uri: Uri, mode: String) {
        assertThrows(FileNotFoundException::class.java) {
            resolver.openFileDescriptor(uri, mode)?.close()
        }
    }
}
