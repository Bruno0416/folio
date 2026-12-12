package dev.folio.notes.feature.reminders.data

import dev.folio.notes.feature.reminders.domain.ReminderNoteSnapshot
import dev.folio.notes.feature.reminders.domain.ReminderStoreTx
import dev.folio.notes.feature.reminders.domain.ReminderStore
import dev.folio.notes.feature.reminders.domain.StoredReminder
import androidx.room.withTransaction
import dev.folio.notes.core.model.Reminder
import dev.folio.notes.data.db.FolioDatabase
import dev.folio.notes.data.db.toEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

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
                val note = noteDao.getNoteById(noteId)
                if (note == null) {
                    if (!database.vaultDao().contains(noteId)) return null
                    return ReminderNoteSnapshot(noteId, "", hasContent = true, isTrashed = false, isPrivate = true)
                }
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

            override suspend fun getRemindersForReconciliation(): List<StoredReminder> =
                reminderDao.getReconciliationRows().map { StoredReminder(it.reminder.toDomain(), it.hasLiveNote) }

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
