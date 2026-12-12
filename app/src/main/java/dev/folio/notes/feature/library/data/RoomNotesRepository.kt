package dev.folio.notes.feature.library.data

import androidx.room.withTransaction
import dev.folio.notes.core.contracts.MarkdownEngine
import dev.folio.notes.core.contracts.NotesRepository
import dev.folio.notes.core.contracts.SaveContentResult
import dev.folio.notes.core.contracts.TrashNoteResult
import dev.folio.notes.core.model.FolioClock
import dev.folio.notes.core.model.Note
import dev.folio.notes.core.model.NoteScope
import dev.folio.notes.core.model.NoteSummary
import dev.folio.notes.core.model.TextNormalizer
import dev.folio.notes.data.db.FolioDatabase
import dev.folio.notes.data.db.NoteEntity
import dev.folio.notes.data.db.ReminderEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RoomNotesRepository(
    private val database: FolioDatabase,
    private val markdownEngine: MarkdownEngine,
    private val clock: FolioClock,
    private val onCancelReminderArtifacts: (noteId: String, scheduleVersion: Long) -> Unit = { _, _ -> },
) : NotesRepository {

    private val noteDao = database.noteDao()
    private val reminderDao = database.reminderDao()

    override fun observeLibraryCounts() = noteDao.observeLibraryCounts()

    override fun observeNotes(scope: NoteScope, query: String): Flow<List<NoteSummary>> {
        val normalizedQuery = TextNormalizer.normalizeForSearch(query.trim())
        val hasQuery = if (normalizedQuery.isEmpty()) 0 else 1
        val escapedQuery = TextNormalizer.escapeSqlLikeLiteral(normalizedQuery)

        val rowsFlow = when (scope) {
            NoteScope.All -> noteDao.observeAllActiveNotes(hasQuery, escapedQuery)
            is NoteScope.Folder -> noteDao.observeFolderNotes(scope.folderId, hasQuery, escapedQuery)
            NoteScope.Unfiled -> noteDao.observeUnfiledNotes(hasQuery, escapedQuery)
            NoteScope.Favorites -> noteDao.observeFavoriteNotes(hasQuery, escapedQuery)
            NoteScope.Archive -> noteDao.observeArchivedNotes(hasQuery, escapedQuery)
            NoteScope.Trash -> noteDao.observeTrashedNotes(hasQuery, escapedQuery)
            NoteScope.Reminders -> noteDao.observeReminderNotes(hasQuery, escapedQuery)
        }
        return rowsFlow.map { rows -> rows.map { it.toNoteSummary() } }
    }

    override fun observeNote(noteId: String): Flow<Note?> =
        noteDao.observeNote(noteId).map { it?.toDomain() }

    override suspend fun getNote(noteId: String): Note? =
        noteDao.getNoteById(noteId)?.toDomain()

    override suspend fun createNote(
        id: String,
        title: String,
        bodyMarkdown: String,
        folderId: String?,
        isFavorite: Boolean,
    ): Note {
        val derived = deriveFields(title, bodyMarkdown)
        val now = clock.nowEpochMillis()
        val entity = NoteEntity(
            id = id,
            title = title,
            bodyMarkdown = bodyMarkdown,
            previewText = derived.previewText,
            searchKey = derived.searchKey,
            folderId = folderId,
            createdAtEpochMillis = now,
            contentUpdatedAtEpochMillis = now,
            isPinned = false,
            isFavorite = isFavorite,
            isArchived = false,
            isTrashed = false,
            trashedAtEpochMillis = null,
            wasArchivedBeforeTrash = false,
            completedTasks = derived.completedTasks,
            totalTasks = derived.totalTasks,
        )
        noteDao.insertNote(entity)
        return entity.toDomain()
    }

    override suspend fun saveNoteContent(
        noteId: String,
        title: String,
        bodyMarkdown: String,
        allowCreate: Boolean,
        initialFolderId: String?,
        initialFavorite: Boolean,
    ): SaveContentResult {
        return try {
            database.withTransaction {
                val existing = noteDao.getNoteById(noteId)
                if (existing == null) {
                    if (!allowCreate) {
                        return@withTransaction SaveContentResult.NoteNotFound
                    }
                    if (title.isBlank() && bodyMarkdown.isBlank()) {
                        return@withTransaction SaveContentResult.IgnoredEmptyNewDraft
                    }
                    val derived = deriveFields(title, bodyMarkdown)
                    val now = clock.nowEpochMillis()
                    val newEntity = NoteEntity(
                        id = noteId,
                        title = title,
                        bodyMarkdown = bodyMarkdown,
                        previewText = derived.previewText,
                        searchKey = derived.searchKey,
                        folderId = initialFolderId,
                        createdAtEpochMillis = now,
                        contentUpdatedAtEpochMillis = now,
                        isPinned = false,
                        isFavorite = initialFavorite,
                        isArchived = false,
                        isTrashed = false,
                        trashedAtEpochMillis = null,
                        wasArchivedBeforeTrash = false,
                        completedTasks = derived.completedTasks,
                        totalTasks = derived.totalTasks,
                    )
                    noteDao.insertNote(newEntity)
                    SaveContentResult.Saved(newEntity.toDomain())
                } else {
                    val derived = deriveFields(title, bodyMarkdown)
                    val now = clock.nowEpochMillis()
                    val affected = noteDao.updateNoteContent(
                        noteId = noteId,
                        title = title,
                        bodyMarkdown = bodyMarkdown,
                        previewText = derived.previewText,
                        searchKey = derived.searchKey,
                        completedTasks = derived.completedTasks,
                        totalTasks = derived.totalTasks,
                        contentUpdatedAtEpochMillis = now,
                    )
                    if (affected == 0) {
                        SaveContentResult.NoteNotFound
                    } else {
                        val updated = noteDao.getNoteById(noteId)
                        if (updated != null) {
                            SaveContentResult.Saved(updated.toDomain())
                        } else {
                            SaveContentResult.NoteNotFound
                        }
                    }
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            SaveContentResult.Error(t)
        }
    }

    override suspend fun discardEmptyNewDraft(noteId: String): Boolean {
        return database.withTransaction {
            val existing = noteDao.getNoteById(noteId) ?: return@withTransaction false
            if (existing.title.isNotBlank() || existing.bodyMarkdown.isNotBlank()) {
                return@withTransaction false
            }
            val reminder = reminderDao.getReminderByNoteId(noteId)
            if (reminder != null) {
                return@withTransaction false
            }
            noteDao.deleteNoteById(noteId) > 0
        }
    }

    override suspend fun setPinned(noteId: String, pinned: Boolean) {
        noteDao.setPinned(noteId, pinned)
    }

    override suspend fun setFavorite(noteId: String, favorite: Boolean) {
        noteDao.setFavorite(noteId, favorite)
    }

    override suspend fun moveToFolder(noteId: String, folderId: String?) {
        noteDao.moveToFolder(noteId, folderId)
    }

    override suspend fun setArchived(noteId: String, archived: Boolean) {
        noteDao.setArchived(noteId, archived)
    }

    override suspend fun moveToTrash(noteId: String): TrashNoteResult {
        val (result, removedReminder) = database.withTransaction {
            val existing = noteDao.getNoteById(noteId)
                ?: return@withTransaction Pair(
                    TrashNoteResult(
                        trashed = false,
                        hadReminder = false,
                        wasArchived = false,
                    ),
                    null as ReminderEntity?,
                )
            val reminder = reminderDao.getReminderByNoteId(noteId)
            if (existing.isTrashed) {
                if (reminder != null) {
                    reminderDao.deleteReminderByNoteId(noteId)
                }
                return@withTransaction Pair(
                    TrashNoteResult(
                        trashed = false,
                        hadReminder = reminder != null,
                        wasArchived = existing.wasArchivedBeforeTrash,
                    ),
                    reminder,
                )
            }
            val now = clock.nowEpochMillis()
            noteDao.moveToTrash(
                noteId = noteId,
                trashedAtEpochMillis = now,
                wasArchivedBeforeTrash = existing.isArchived,
            )
            if (reminder != null) {
                reminderDao.deleteReminderByNoteId(noteId)
            }
            Pair(
                TrashNoteResult(
                    trashed = true,
                    hadReminder = reminder != null,
                    wasArchived = existing.isArchived,
                ),
                reminder,
            )
        }
        if (removedReminder != null) {
            onCancelReminderArtifacts(removedReminder.noteId, removedReminder.scheduleVersion)
        }
        return result
    }

    override suspend fun restoreFromTrash(noteId: String) {
        database.withTransaction {
            val existing = noteDao.getNoteById(noteId) ?: return@withTransaction
            if (!existing.isTrashed) return@withTransaction
            noteDao.restoreFromTrash(noteId)
        }
    }

    override suspend fun deletePermanently(noteId: String) {
        val removedReminder = database.withTransaction {
            val reminder = reminderDao.getReminderByNoteId(noteId)
            if (reminder != null) {
                reminderDao.deleteReminderByNoteId(noteId)
            }
            noteDao.deleteNoteById(noteId)
            reminder
        }
        if (removedReminder != null) {
            onCancelReminderArtifacts(removedReminder.noteId, removedReminder.scheduleVersion)
        }
    }

    private fun deriveFields(title: String, bodyMarkdown: String): DerivedNoteFields {
        val preview = markdownEngine.extractPreview(bodyMarkdown)
        val searchKey = TextNormalizer.normalizeForSearch("$title\n${preview.searchText}")
        return DerivedNoteFields(
            previewText = preview.visibleText,
            searchKey = searchKey,
            completedTasks = preview.taskSummary.completed,
            totalTasks = preview.taskSummary.total,
        )
    }

    private data class DerivedNoteFields(
        val previewText: String,
        val searchKey: String,
        val completedTasks: Int,
        val totalTasks: Int,
    )
}
