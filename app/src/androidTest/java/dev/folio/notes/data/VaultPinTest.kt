package dev.folio.notes.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.folio.notes.core.model.FolioClock
import dev.folio.notes.core.model.SystemFolioClock
import dev.folio.notes.data.db.FolioDatabase
import dev.folio.notes.feature.editor.domain.DefaultMarkdownEngine
import dev.folio.notes.feature.library.data.RoomNotesRepository
import dev.folio.notes.feature.locked.data.VaultAuthException
import dev.folio.notes.feature.locked.data.VaultCorruptException
import dev.folio.notes.feature.locked.data.VaultCredential
import dev.folio.notes.feature.locked.data.VaultRepository
import dev.folio.notes.feature.locked.data.VaultRetryException
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class VaultPinTest {
    private val engine = DefaultMarkdownEngine()
    private val clock = object : FolioClock by SystemFolioClock {
        var now = 1234567890L
        var advancePerRead = 0L
        override fun nowEpochMillis() = now.also { now += advancePerRead }
    }

    private fun fixture(test: suspend (FolioDatabase, VaultRepository) -> Unit) = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "synthetic-pin-${UUID.randomUUID()}.db"
        val db = FolioDatabase.create(context, name)
        val repo = VaultRepository(db, engine, clock)
        try { test(db, repo) } finally {
            repo.lock()
            db.close()
            context.deleteDatabase(name)
        }
    }

    @Test fun legacyMigrationAndChangesRetainTheOriginalCiphertextIncludingAfterWriteFailure() = fixture { db, repo ->
        val password = "Synthetic legacy passphrase".toCharArray()
        val old = "0104".toCharArray()
        val next = "00052".toCharArray()
        val final = "000063".toCharArray()
        repo.setup(password)
        val id = repo.createNote().id
        repo.saveContent(id, "Synthetic", "- [x] synthetic migration fixture")
        val ciphertext = requireNotNull(db.vaultDao().note(id)).content
        val restart = VaultRepository(db, engine, clock)
        assertEquals(VaultCredential.LegacyPassword, restart.credential.first())
        assertTrue(runCatching { restart.migrateToPin("wrong".toCharArray(), old) }.exceptionOrNull() is VaultAuthException)
        // Cancel before confirmation: a new repository still opens using the old credential.
        restart.unlock(password)
        assertEquals("Synthetic", restart.getNote(id)?.title)
        db.openHelper.writableDatabase.execSQL(
            "CREATE TRIGGER fail_pin BEFORE UPDATE OF version ON vault_config WHEN NEW.version=2 BEGIN SELECT RAISE(ABORT,'synthetic write failure'); END",
        )
        assertTrue(runCatching { restart.migrateToPin(password, old) }.isFailure)
        assertEquals(VaultCredential.LegacyPassword, restart.credential.first())
        db.openHelper.writableDatabase.execSQL("DROP TRIGGER fail_pin")
        restart.lock()
        restart.unlock(password)
        restart.migrateToPin(password, old)
        assertEquals(VaultCredential.Pin(4), restart.credential.first())
        restart.lock()
        restart.unlockPin(old)
        restart.changePin(old, next)
        restart.lock()
        assertTrue(runCatching { restart.unlockPin(old) }.exceptionOrNull() is VaultAuthException)
        restart.unlockPin(next)
        restart.changePin(next, final)
        restart.lock()
        restart.unlockPin(final)
        assertEquals("- [x] synthetic migration fixture", restart.getNote(id)?.bodyMarkdown)
        assertEquals(VaultCredential.Pin(6), restart.credential.first())
        assertArrayEquals(ciphertext, requireNotNull(db.vaultDao().note(id)).content)
        restart.lock()
    }

    @Test fun attemptsSurviveRecreationAndCorruptEnvelopeIsNotAnIncorrectPin() = fixture { db, repo ->
        val pin = "0025".toCharArray()
        repo.setupPin(pin)
        repo.lock()
        repeat(4) { assertTrue(runCatching { repo.unlockPin("9900".toCharArray()) }.exceptionOrNull() is VaultAuthException) }
        val beforeDerivation = clock.now
        clock.advancePerRead = 2_000L
        val fifth = runCatching { repo.unlockPin("9900".toCharArray()) }.exceptionOrNull()
        clock.advancePerRead = 0L
        assertTrue(fifth is VaultRetryException)
        assertEquals(beforeDerivation + 2_000L + 1_000L, (fifth as VaultRetryException).retryAtMillis)
        clock.now = beforeDerivation + 2_000L
        val restarted = VaultRepository(db, engine, clock)
        assertTrue(runCatching { restarted.unlockPin(pin) }.exceptionOrNull() is VaultRetryException)
        clock.now = restarted.retryAt.first() + 1
        restarted.unlockPin(pin)
        restarted.lock()
        val config = requireNotNull(db.vaultDao().config())
        assertEquals(0, config.failures)
        val damaged = config.wrapped.copyOf()
        damaged[damaged.lastIndex] = (damaged.last().toInt() xor 1).toByte()
        db.vaultDao().updateConfig(config.copy(wrapped = damaged))
        assertTrue(runCatching { restarted.unlockPin(pin) }.exceptionOrNull() is VaultCorruptException)
        assertEquals(0, requireNotNull(db.vaultDao().config()).failures)
        assertFalse(restarted.unlocked.value)
    }

    @Test fun actionTicketRequiresFreshAuthenticationAndIsBoundToTheRequestedNote() = fixture { db, repo ->
        val pin = "00909".toCharArray()
        val public = RoomNotesRepository(db, engine, clock)
        val note = public.createNote("qa-pin-move", "Synthetic note", "Keep this", null, false)
        val first = repo.beginMoveIn(note.id)
        repo.setupPin(pin)
        repo.lock()
        assertTrue(runCatching { repo.moveIn(first) }.isFailure)
        assertEquals(note, public.getNote(note.id))
        repo.unlockPin(pin)
        val fresh = repo.beginMoveIn(note.id)
        assertFalse(repo.unlocked.value)
        assertTrue(runCatching { repo.moveIn(fresh) }.isFailure)
        repo.unlockPin(pin)
        assertTrue(runCatching { repo.moveIn(first) }.isFailure)
        repo.moveIn(fresh)
        assertNull(public.getNote(note.id))
        assertEquals(note.bodyMarkdown, repo.getNote(note.id)?.bodyMarkdown)
        assertTrue(runCatching { repo.moveIn(fresh) }.isFailure)
    }
}
