package dev.folio.notes.data

import android.os.ParcelFileDescriptor
import android.os.Process
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.folio.notes.core.model.SystemFolioClock
import dev.folio.notes.core.model.TextNormalizer
import dev.folio.notes.data.db.FolioDatabase
import dev.folio.notes.feature.editor.domain.DefaultMarkdownEngine
import dev.folio.notes.feature.locked.data.VaultRepository
import java.io.File
import java.io.InputStream
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PrivateStorageResidueTest {
    @Test
    fun privateOnlyDraftLeavesNoSecretInFilesPreferencesCachesOrProcessLog() = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val name = "qa-private-storage-${UUID.randomUUID()}"
        val marker = "PrivateCafé" + UUID.randomUUID()
        val password = "Test-only phrase " + UUID.randomUUID()
        val secrets = listOf(marker, TextNormalizer.normalizeForSearch(marker), password).flatMap { value ->
            listOf(Charsets.UTF_8, Charsets.UTF_16LE, Charsets.UTF_16BE).map { encoding ->
                value.toByteArray(encoding).toString(Charsets.ISO_8859_1)
            }
        }
        // Exercise boundaries in the streaming scanner before inspecting app files.
        val boundary = ByteArray(8191) + marker.toByteArray(Charsets.UTF_16BE)
        assertTrue(boundary.inputStream().use { containsSecret(it, secrets) })
        val db = FolioDatabase.create(context, name)
        val vault = VaultRepository(db, DefaultMarkdownEngine(), SystemFolioClock)
        try {
            vault.setup(password.toCharArray())
            val id = vault.createNote().id
            vault.saveContent(id, marker, "- [ ] $marker")
            vault.lock()
            val directories = listOf(
                context.filesDir,
                File(context.applicationInfo.dataDir, "shared_prefs"),
                context.cacheDir,
                context.codeCacheDir,
                context.noBackupFilesDir,
            )
            for (directory in directories) {
                directory.walkTopDown().filter { it.isFile }.forEach { file ->
                    // The diagnostic identifies only the storage domain, never private file contents.
                    assertFalse(directory.name, file.inputStream().use { containsSecret(it, secrets) })
                }
            }
            val canary = "residue-scan-" + UUID.randomUUID()
            android.util.Log.i("FolioQaResidue", canary)
            val logs = instrumentation.uiAutomation.executeShellCommand(
                "logcat -b main -b system -b crash -d --pid=${Process.myPid()} -v brief",
            )
            ParcelFileDescriptor.AutoCloseInputStream(logs).use { stream ->
                assertFalse("application log", containsSecret(stream, secrets, canary))
            }
        } finally {
            vault.lock()
            db.close()
            context.deleteDatabase(name)
        }
    }

    private fun containsSecret(stream: InputStream, needles: List<String>, requiredCanary: String? = null): Boolean {
        val buffer = ByteArray(8192)
        val overlap = maxOf(needles.maxOf { it.length }, requiredCanary?.length ?: 0) - 1
        var sawCanary = requiredCanary == null
        var tail = ""
        while (true) {
            val read = stream.read(buffer)
            if (read < 0) {
                assertTrue("Expected diagnostic log record absent", sawCanary)
                return false
            }
            val window = tail + String(buffer, 0, read, Charsets.ISO_8859_1)
            if (requiredCanary != null && requiredCanary in window) sawCanary = true
            if (needles.any { it in window }) return true
            tail = window.takeLast(overlap)
        }
    }
}
