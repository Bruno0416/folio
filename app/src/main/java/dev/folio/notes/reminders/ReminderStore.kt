package dev.folio.notes.reminders

import androidx.room.withTransaction
import dev.folio.notes.core.model.Reminder
import dev.folio.notes.data.db.FolioDatabase
import dev.folio.notes.data.db.toEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

data class ReminderNoteSnapshot(
    val id: String,
    val displayTitle: String,
    val hasContent: Boolean,
    val isTrashed: Boolean,
)

interface ReminderStore {
    fun observeReminder(noteId: String): Flow<Reminder?>
    fun observeAllReminders(): Flow<List<Reminder>>
    suspend fun <T> runInTransaction(block: suspend ReminderStoreTx.() -> T): T
}

interface ReminderStoreTx {
    suspend fun getNoteSnapshot(noteId: String): ReminderNoteSnapshot?
    suspend fun getReminder(noteId: String): Reminder?
    suspend fun getAllReminders(): List<Reminder>
    suspend fun upsertReminder(reminder: Reminder)
    suspend fun deleteReminder(noteId: String)
}

class RoomReminderStore(
    private val database: FolioDatabase,
) : ReminderStore {

    private val noteDao = database.noteDao()
    private val reminderDao = database.reminderDao()

    override fun observeReminder(noteId: String): Flow<Reminder?> =
        reminderDao.observeReminder(noteId).map { it?.toDomain() }

    override fun observeAllReminders(): Flow<List<Reminder>> =
        reminderDao.observeAllReminders().map { list -> list.map { it.toDomain() } }

    override suspend fun <T> runInTransaction(block: suspend ReminderStoreTx.() -> T): T {
        val tx = object : ReminderStoreTx {
            override suspend fun getNoteSnapshot(noteId: String): ReminderNoteSnapshot? {
                val note = noteDao.getNoteById(noteId) ?: return null
                val derivedTitle = note.title.trim().ifEmpty {
                    note.previewText
                        .lineSequence()
                        .map { it.trim() }
                        .firstOrNull { it.isNotEmpty() }
                        .orEmpty()
                }
                return ReminderNoteSnapshot(
                    id = note.id,
                    displayTitle = derivedTitle,
                    hasContent = note.title.isNotBlank() || note.bodyMarkdown.isNotBlank(),
                    isTrashed = note.isTrashed,
                )
            }

            override suspend fun getReminder(noteId: String): Reminder? =
                reminderDao.getReminderByNoteId(noteId)?.toDomain()

            override suspend fun getAllReminders(): List<Reminder> =
                reminderDao.getAllReminders().map { it.toDomain() }

            override suspend fun upsertReminder(reminder: Reminder) {
                reminderDao.upsertReminder(reminder.toEntity())
            }

            override suspend fun deleteReminder(noteId: String) {
                reminderDao.deleteReminderByNoteId(noteId)
            }
        }
        return database.withTransaction { tx.block() }
    }
}
