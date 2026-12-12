package dev.folio.notes.core.contracts

import dev.folio.notes.core.model.LibraryCounts
import dev.folio.notes.core.model.Folder
import dev.folio.notes.core.model.FolderWithCount
import dev.folio.notes.core.model.Note
import dev.folio.notes.core.model.NoteScope
import dev.folio.notes.core.model.NoteSummary
import kotlinx.coroutines.flow.Flow

sealed interface SaveContentResult {
    data class Saved(val note: Note) : SaveContentResult
    data object IgnoredEmptyNewDraft : SaveContentResult
    data object NoteNotFound : SaveContentResult
    data class Error(val cause: Throwable) : SaveContentResult
}

data class TrashNoteResult(
    val trashed: Boolean,
    val hadReminder: Boolean,
    val wasArchived: Boolean,
)

interface NotesRepository {
    fun observeLibraryCounts(): Flow<LibraryCounts>
    fun observeNotes(scope: NoteScope, query: String = ""): Flow<List<NoteSummary>>
    fun observeNote(noteId: String): Flow<Note?>
    suspend fun getNote(noteId: String): Note?

    /**
     * Explicitly creates a note with a known stable ID.
     */
    suspend fun createNote(
        id: String,
        title: String = "",
        bodyMarkdown: String = "",
        folderId: String? = null,
        isFavorite: Boolean = false,
    ): Note

    /**
     * Saves ONLY title and bodyMarkdown (plus derived preview/search/task fields and contentUpdatedAt).
     * Never overwrites pin, favorite, folder, archive, or trash metadata.
     *
     * When [allowCreate] is true and the note does not yet exist:
     * - If both title and bodyMarkdown are blank, does not create a row and returns [SaveContentResult.IgnoredEmptyNewDraft].
     * - Otherwise creates the row with [initialFolderId] and [initialFavorite].
     *
     * When [allowCreate] is false and the note no longer exists, returns [SaveContentResult.NoteNotFound].
     */
    suspend fun saveNoteContent(
        noteId: String,
        title: String,
        bodyMarkdown: String,
        allowCreate: Boolean = true,
        initialFolderId: String? = null,
        initialFavorite: Boolean = false,
    ): SaveContentResult

    /**
     * Discards a brand-new draft that was provisionally saved and later emptied before first exit.
     * Only deletes if the note exists, has blank title & body, and has no reminder.
     */
    suspend fun discardEmptyNewDraft(noteId: String): Boolean

    suspend fun setPinned(noteId: String, pinned: Boolean)
    suspend fun setFavorite(noteId: String, favorite: Boolean)
    suspend fun moveToFolder(noteId: String, folderId: String?)
    suspend fun setArchived(noteId: String, archived: Boolean)
    suspend fun moveToTrash(noteId: String): TrashNoteResult
    suspend fun restoreFromTrash(noteId: String)
    suspend fun deletePermanently(noteId: String)
}

sealed interface FolderActionResult {
    data class Success(val folder: Folder) : FolderActionResult
    data object EmptyName : FolderActionResult
    data object DuplicateName : FolderActionResult
    data object NotFound : FolderActionResult
}

interface FoldersRepository {
    fun observeFoldersWithCounts(): Flow<List<FolderWithCount>>
    suspend fun getFolder(folderId: String): Folder?
    suspend fun createFolder(rawName: String): FolderActionResult
    suspend fun renameFolder(folderId: String, rawName: String): FolderActionResult
    suspend fun deleteFolder(folderId: String)
}
