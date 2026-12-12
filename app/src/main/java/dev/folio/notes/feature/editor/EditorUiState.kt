package dev.folio.notes.feature.editor

import dev.folio.notes.core.model.ActiveFormattingState
import dev.folio.notes.core.model.MarkdownDocumentLayout
import dev.folio.notes.core.model.Reminder
import dev.folio.notes.core.model.TaskSummary
import dev.folio.notes.core.model.TextSelectionRange

enum class SaveStatus {
    IDLE,
    SAVING,
    SAVED,
    ERROR,
}

data class EditorUiState(
    val noteId: String,
    val isNewDraft: Boolean,
    val isLoaded: Boolean = false,
    val noteNotFound: Boolean = false,
    val title: String = "",
    val bodyMarkdown: String = "",
    val bodySelection: TextSelectionRange = TextSelectionRange(0, 0),
    val activeFormatting: ActiveFormattingState = ActiveFormattingState(),
    val documentLayout: MarkdownDocumentLayout = MarkdownDocumentLayout(
        lines = emptyList(),
        spans = emptyList(),
        taskSummary = TaskSummary(),
    ),
    val folderId: String? = null,
    val isPinned: Boolean = false,
    val isFavorite: Boolean = false,
    val isArchived: Boolean = false,
    val isTrashed: Boolean = false,
    val isReadOnly: Boolean = false,
    val reminder: Reminder? = null,
    val saveStatus: SaveStatus = SaveStatus.IDLE,
    val saveErrorMessage: String? = null,
    val showDiscardErrorDialog: Boolean = false,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val contentUpdatedAtEpochMillis: Long? = null,
    /**
     * Incremented only on programmatic body/selection mutations (initial DB load, undo/redo,
     * formatting toolbar actions, checkbox taps) so Compose's TextFieldState syncs without
     * interfering with live IME composition.
     */
    val textSyncVersion: Long = 0L,
)
