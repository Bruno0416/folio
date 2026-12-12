package dev.folio.notes.feature.reminders.domain

import dev.folio.notes.core.model.Reminder
import kotlinx.coroutines.flow.Flow

data class ReminderNoteSnapshot(
    val id: String,
    val displayTitle: String,
    val hasContent: Boolean,
    val isTrashed: Boolean,
    val isPrivate: Boolean = false,
)

data class StoredReminder(val reminder: Reminder, val hasLiveNote: Boolean)

interface ReminderStore {
    fun observeReminder(noteId: String): Flow<Reminder?>
    fun observeAllReminders(): Flow<List<Reminder>>
    suspend fun <T> runInTransaction(block: suspend ReminderStoreTx.() -> T): T
}

interface ReminderStoreTx {
    suspend fun getNoteSnapshot(noteId: String): ReminderNoteSnapshot?
    suspend fun getReminder(noteId: String): Reminder?
    suspend fun getRemindersForReconciliation(): List<StoredReminder>
    suspend fun upsertReminder(reminder: Reminder)
    suspend fun deleteReminder(noteId: String)
}
