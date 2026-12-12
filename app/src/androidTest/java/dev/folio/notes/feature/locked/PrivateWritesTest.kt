package dev.folio.notes.feature.locked

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.folio.notes.core.model.SystemFolioClock
import dev.folio.notes.data.db.FolioDatabase
import dev.folio.notes.feature.editor.domain.DefaultMarkdownEngine
import dev.folio.notes.feature.locked.data.VaultRepository
import java.util.UUID
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PrivateWritesTest {
    @Test fun stopBarrierCommitsTheLastEditBeforeReopeningWithANewSession() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val name = "stage-${UUID.randomUUID()}.db"
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        var db = FolioDatabase.create(context, name)
        try {
            var vault = VaultRepository(db, DefaultMarkdownEngine(), SystemFolioClock)
            val writes = PrivateWrites(vault, scope)
            vault.setup("Synthetic long phrase".toCharArray())
            val id = vault.createNote().id
            repeat(12) { writes.stage(id, "Synthetic title", "Synthetic final body $it") }
            vault.lock()
            writes.flushForStop()
            assertFalse(writes.saveFailed.value)
            scope.cancel()
            db.close()
            db = FolioDatabase.create(context, name)
            vault = VaultRepository(db, DefaultMarkdownEngine(), SystemFolioClock)
            assertFalse(vault.unlocked.value)
            vault.unlock("Synthetic long phrase".toCharArray())
            assertEquals("Synthetic final body 11", vault.getNote(id)?.bodyMarkdown)
            vault.lock()
        } finally {
            scope.cancel()
            db.close()
            context.deleteDatabase(name)
        }
    }
}
