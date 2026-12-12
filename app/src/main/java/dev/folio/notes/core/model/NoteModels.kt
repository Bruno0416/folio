package dev.folio.notes.core.model

data class Note(
    val id: String,
    val title: String,
    val bodyMarkdown: String,
    val folderId: String?,
    val createdAtEpochMillis: Long,
    val contentUpdatedAtEpochMillis: Long,
    val isPinned: Boolean = false,
    val isFavorite: Boolean = false,
    val isArchived: Boolean = false,
    val isTrashed: Boolean = false,
    val trashedAtEpochMillis: Long? = null,
    val wasArchivedBeforeTrash: Boolean = false,
) {
    val hasContent: Boolean
        get() = title.isNotBlank() || bodyMarkdown.isNotBlank()
}

data class NoteSummary(
    val id: String,
    val title: String,
    val previewText: String,
    val folderId: String?,
    val folderName: String?,
    val createdAtEpochMillis: Long,
    val contentUpdatedAtEpochMillis: Long,
    val isPinned: Boolean,
    val isFavorite: Boolean,
    val isArchived: Boolean,
    val isTrashed: Boolean,
    val trashedAtEpochMillis: Long?,
    val wasArchivedBeforeTrash: Boolean,
    val completedTasks: Int,
    val totalTasks: Int,
    val reminder: Reminder?,
) {
    /**
     * Returns the display title (explicit title or first non-blank visible preview line)
     * and the remaining preview body lines without duplicating the derived title.
     */
    fun displayTitleAndPreview(): Pair<String?, String> {
        val trimmedTitle = title.trim()
        if (trimmedTitle.isNotEmpty()) {
            return trimmedTitle to previewText.trim()
        }
        val lines = previewText
            .lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toList()
        if (lines.isEmpty()) {
            return null to ""
        }
        val derivedTitle = lines.first()
        val remainingBody = lines.drop(1).joinToString("\n")
        return derivedTitle to remainingBody
    }
}

data class Folder(
    val id: String,
    val name: String,
    val normalizedKey: String,
    val createdAtEpochMillis: Long,
)

data class FolderWithCount(
    val folder: Folder,
    val activeNoteCount: Int,
)

sealed interface NoteScope {
    data object All : NoteScope
    data class Folder(val folderId: String) : NoteScope
    data object Unfiled : NoteScope
    data object Favorites : NoteScope
    data object Reminders : NoteScope
    data object Archive : NoteScope
    data object Trash : NoteScope
}

sealed interface LibraryContentState {
    data object InitialLoading : LibraryContentState

    data class Content(
        val pinnedNotes: List<NoteSummary>,
        val otherNotes: List<NoteSummary>,
        val overdueReminderNotes: List<NoteSummary> = emptyList(),
        val upcomingReminderNotes: List<NoteSummary> = emptyList(),
        val isRefreshing: Boolean = false,
    ) : LibraryContentState {
        val allNotesInOrder: List<NoteSummary>
            get() = if (overdueReminderNotes.isNotEmpty() || upcomingReminderNotes.isNotEmpty()) {
                overdueReminderNotes + upcomingReminderNotes
            } else {
                pinnedNotes + otherNotes
            }
    }

    data object Empty : LibraryContentState
    data class EmptySearch(val query: String) : LibraryContentState
    data class Error(
        val message: String,
        val previousContent: Content? = null,
    ) : LibraryContentState
}

data class LibraryCounts(
    val active: Int = 0,
    val favorites: Int = 0,
    val reminders: Int = 0,
    val archived: Int = 0,
    val trashed: Int = 0,
    val unfiled: Int = 0,
)
