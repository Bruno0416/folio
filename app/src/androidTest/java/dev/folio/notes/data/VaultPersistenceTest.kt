package dev.folio.notes.data

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.folio.notes.core.contracts.SaveContentResult
import dev.folio.notes.core.model.NoteScope
import dev.folio.notes.core.model.ReminderDeliveryState
import dev.folio.notes.core.model.ReminderScheduleState
import dev.folio.notes.core.model.SystemFolioClock
import dev.folio.notes.core.model.TextNormalizer
import dev.folio.notes.data.db.FolioDatabase
import dev.folio.notes.data.db.ReminderEntity
import dev.folio.notes.feature.editor.domain.DefaultMarkdownEngine
import dev.folio.notes.feature.library.data.RoomNotesRepository
import dev.folio.notes.feature.locked.data.VaultAuthException
import dev.folio.notes.feature.locked.data.VaultRepository
import dev.folio.notes.feature.reminders.data.RoomReminderStore
import java.io.File
import java.util.UUID
import javax.crypto.AEADBadTagException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class VaultPersistenceTest {
    @Test
    fun draftMovePasswordRotationAndCorruptionUseOnlyEncryptedRows() = runBlocking {
        val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "vault-${UUID.randomUUID()}.db"
        val path = context.getDatabasePath(name)
        val db = FolioDatabase.create(context, name)
        val engine = DefaultMarkdownEngine()
        val vault = VaultRepository(db, engine, SystemFolioClock)
        val public = RoomNotesRepository(db, engine, SystemFolioClock)
        val password = "Synthetic setup phrase 03".toCharArray()
        val replacement = "Synthetic next phrase 03".toCharArray()
        val marker = "SYNTHETICPRIVATE" + UUID.randomUUID().toString().replace("-", "")
        try {
            val start = System.nanoTime()
            vault.setup(password)
            val setupTime = System.nanoTime() - start
            val original = public.createNote("public-fixture", marker, "- [x] $marker", null, true)
            public.setPinned(original.id, true)
            db.reminderDao().upsertReminder(ReminderEntity(original.id, 9999999999999, "UTC", 5, ReminderDeliveryState.PENDING, ReminderScheduleState.SCHEDULED, 15, ReminderDeliveryState.PENDING))
            val move = vault.beginMoveIn(original.id)
            vault.unlock(password)
            vault.moveIn(move)
            assertTrue(public.observeNotes(NoteScope.All, marker).first().isEmpty())
            assertEquals(0, public.observeLibraryCounts().first().favorites)
            assertEquals(SaveContentResult.NoteNotFound, public.saveNoteContent(original.id, marker, marker, true, null, false))
            val scheduler = RoomReminderStore(db)
            scheduler.runInTransaction {
                assertTrue(requireNotNull(getNoteSnapshot(original.id)).isPrivate)
                assertEquals("", requireNotNull(getNoteSnapshot(original.id)).displayTitle)
                assertTrue(getRemindersForReconciliation().single().hasLiveNote)
            }
            val note = vault.createNote()
            val sampleBody = "Measured synthetic note 🌻\n".repeat(800)
            val sealSamples = mutableListOf<Long>()
            val writeSamples = mutableListOf<Long>()
            val readSamples = mutableListOf<Long>()
            repeat(13) { iteration ->
                val begin = System.nanoTime()
                val edit = vault.stageContent(note.id, "Synthetic performance fixture", sampleBody)
                val sealed = System.nanoTime()
                vault.persistStaged(edit)
                val written = System.nanoTime()
                assertEquals(sampleBody, requireNotNull(vault.getNote(note.id)).bodyMarkdown)
                val opened = System.nanoTime()
                if (iteration >= 3) {
                    sealSamples += sealed - begin
                    writeSamples += written - sealed
                    readSamples += opened - written
                }
            }
            fun medianUs(samples: List<Long>) = samples.sorted().let { (it[4] + it[5]) / 2_000L }
            android.util.Log.i("FolioVaultTiming", "units=${sampleBody.length} samples=10 sealUs=${medianUs(sealSamples)} writeUs=${medianUs(writeSamples)} readAndDecryptUs=${medianUs(readSamples)}")
            val old = vault.stageContent(note.id, "old", marker)
            val current = vault.stageContent(note.id, marker, "new $marker")
            vault.lock()
            vault.persistStaged(current)
            vault.persistStaged(old)
            val inspected = listOf("", "-wal", "-shm", "-journal")
                .map { suffix -> File(path.path + suffix) }.filter { it.exists() }
            val secrets = listOf(marker, TextNormalizer.normalizeForSearch(marker), String(password))
            for (file in inspected) {
                val bytes = file.readBytes().toString(Charsets.ISO_8859_1)
                for (secret in secrets) {
                    for (encoding in listOf(Charsets.UTF_8, Charsets.UTF_16LE, Charsets.UTF_16BE)) {
                        val sequence = secret.toByteArray(encoding).toString(Charsets.ISO_8859_1)
                        assertFalse("${file.name} / ${encoding.name()}", bytes.contains(sequence))
                    }
                }
            }
            assertTrue(runCatching { vault.unlock("wrong synthetic phrase".toCharArray()) }.exceptionOrNull() is VaultAuthException)
            val unlockStart = System.nanoTime()
            vault.unlock(password)
            android.util.Log.i("FolioVaultTiming", "setupMs=${setupTime / 1_000_000} unlockMs=${(System.nanoTime() - unlockStart) / 1_000_000}")
            assertEquals("new $marker", vault.getNote(note.id)?.bodyMarkdown)
            vault.setTrashed(note.id, true)
            assertTrue(requireNotNull(vault.getNote(note.id)).isTrashed)
            assertTrue(public.observeNotes(NoteScope.Trash, marker).first().isEmpty())
            vault.setTrashed(note.id, false)
            val before = requireNotNull(db.vaultDao().note(note.id)).content
            vault.changePassword(password, replacement)
            assertTrue(before.contentEquals(requireNotNull(db.vaultDao().note(note.id)).content))
            vault.lock()
            val restarted = VaultRepository(db, engine, SystemFolioClock)
            assertFalse(restarted.unlocked.value)
            assertTrue(runCatching { restarted.unlock(password) }.exceptionOrNull() is VaultAuthException)
            restarted.unlock(replacement)
            restarted.moveOut(original.id)
            val restored = requireNotNull(public.getNote(original.id))
            assertEquals(original.copy(isPinned = true), restored)
            assertEquals(15, db.reminderDao().getReminderByNoteId(original.id)?.earlyMinutes)
            val row = requireNotNull(db.vaultDao().note(note.id))
            val tampered = row.content.clone()
            tampered[tampered.lastIndex] = (tampered.last().toInt() xor 1).toByte()
            db.openHelper.writableDatabase.execSQL("UPDATE vault_notes SET content=? WHERE id=?", arrayOf(tampered, note.id))
            assertTrue(runCatching { restarted.getNote(note.id) }.exceptionOrNull() is AEADBadTagException)
            assertNotNull(db.vaultDao().note(note.id))
            restarted.lock()
        } finally {
            vault.lock()
            db.close()
            context.deleteDatabase(name)
        }
    }
}
