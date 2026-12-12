package dev.folio.notes.data

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.folio.notes.core.model.ReminderDeliveryState
import dev.folio.notes.data.db.FolioDatabase
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class MvpMigrationTest {
    @Test
    fun opensPopulatedMvpWithoutRewritingExistingRecords() = migrateFixture(1)

    @Test
    fun opensPopulatedV2PreservingEarlyRemindersAndNormalData() = migrateFixture(2)

    private fun migrateFixture(version: Int) = runTest {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val name = "migration-" + UUID.randomUUID() + ".db"
        val fixture = instrumentation.context.assets
            .open("dev.folio.notes.data.db.FolioDatabase/$version.json")
            .bufferedReader().use { JSONObject(it.readText()).getJSONObject("database") }
        try {
            context.openOrCreateDatabase(name, Context.MODE_PRIVATE, null).use { db ->
                val entities = fixture.getJSONArray("entities")
                for (i in 0 until entities.length()) {
                    val entity = entities.getJSONObject(i)
                    val table = entity.getString("tableName")
                    db.execSQL(entity.getString("createSql").replace("\${TABLE_NAME}", table))
                    val indices = entity.getJSONArray("indices")
                    for (j in 0 until indices.length()) {
                        db.execSQL(indices.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", table))
                    }
                }
                val setup = fixture.getJSONArray("setupQueries")
                for (i in 0 until setup.length()) db.execSQL(setup.getString(i))
                db.execSQL("INSERT INTO folders (id, name, normalizedKey, createdAtEpochMillis) VALUES ('f', 'Árbol', 'árbol', 1)")
                if (version == 2) db.execSQL("UPDATE folders SET searchName='arbol' WHERE id='f'")
                db.execSQL("INSERT INTO notes VALUES ('n', 'Title', '- [x] Té', 'Té', 'title te', 'f', 1, 2, 1, 1, 0, 1, 3, 1, 1, 1)")
                db.execSQL("INSERT INTO reminders (noteId, triggerAtEpochMillis, createdZoneId, scheduleVersion, deliveryState, scheduleState) VALUES ('n', 123456, 'UTC', 8, 'PENDING', 'SCHEDULED')")
                if (version == 2) db.execSQL("UPDATE reminders SET earlyMinutes=15, earlyDeliveryState='PENDING' WHERE noteId='n'")
                db.version = version
            }
            val migrated = FolioDatabase.create(context, name)
            try {
                val note = requireNotNull(migrated.noteDao().getNoteById("n"))
                assertEquals("Title", note.title)
                assertEquals("- [x] Té", note.bodyMarkdown)
                assertTrue(note.isTrashed && note.wasArchivedBeforeTrash && note.isFavorite && note.isPinned)
                assertEquals(3L, note.trashedAtEpochMillis)
                assertEquals(2L, note.contentUpdatedAtEpochMillis)
                val folder = requireNotNull(migrated.folderDao().getFolderById(requireNotNull(note.folderId)))
                assertEquals("Árbol", folder.name)
                assertEquals("arbol", folder.searchName)
                val reminder = requireNotNull(migrated.reminderDao().getReminderByNoteId("n"))
                assertEquals(8L, reminder.scheduleVersion)
                assertEquals(123456L, reminder.triggerAtEpochMillis)
                assertEquals(ReminderDeliveryState.PENDING, reminder.deliveryState)
                if (version == 2) {
                    assertEquals(15, reminder.earlyMinutes)
                    assertEquals(ReminderDeliveryState.PENDING, reminder.earlyDeliveryState)
                } else {
                    assertNull(reminder.earlyMinutes)
                    assertNull(reminder.earlyDeliveryState)
                }
                assertNull(migrated.vaultDao().config())
                assertTrue(migrated.vaultDao().notes().isEmpty())
            } finally {
                migrated.close()
            }
        } finally {
            context.deleteDatabase(name)
        }
    }
}
