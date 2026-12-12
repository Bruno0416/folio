package dev.folio.notes.feature.editor

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.folio.notes.core.contracts.MarkdownEngine
import dev.folio.notes.core.contracts.NotesRepository
import dev.folio.notes.core.contracts.ReminderService
import dev.folio.notes.core.contracts.SaveContentResult
import dev.folio.notes.core.contracts.TrashNoteResult
import dev.folio.notes.core.model.FolioClock
import dev.folio.notes.core.model.MarkdownBlockType
import dev.folio.notes.core.model.MarkdownInlineStyle
import dev.folio.notes.core.model.TextSelectionRange
import dev.folio.notes.feature.editor.domain.EditorSnapshot
import dev.folio.notes.feature.editor.domain.EditorUndoManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class EditorViewModel(
    private val noteId: String,
    private val isNewDraft: Boolean,
    private val initialFolderId: String?,
    private val initialFavorite: Boolean,
    private val notesRepository: NotesRepository,
    private val reminderService: ReminderService,
    private val markdownEngine: MarkdownEngine,
    private val clock: FolioClock,
    private val applicationScope: CoroutineScope,
    private val autosaveDebounceMs: Long = 300L,
    private val periodicFlushMs: Long = 2000L,
) : ViewModel() {

    private val initialLayout = markdownEngine.analyze("")

    private val _uiState = MutableStateFlow(
        EditorUiState(
            noteId = noteId,
            isNewDraft = isNewDraft,
            isLoaded = isNewDraft,
            documentLayout = initialLayout,
            folderId = initialFolderId,
            isFavorite = initialFavorite,
        ),
    )
    val uiState: StateFlow<EditorUiState> = _uiState.asStateFlow()

    private val undoManager = EditorUndoManager(
        initialSnapshot = EditorSnapshot(
            title = "",
            body = "",
            bodySelection = TextSelectionRange(0, 0),
        ),
        clock = clock,
    )

    private val saveMutex = Mutex()
    private val trackedEmptyTokenRanges = mutableListOf<IntRange>()

    @Volatile
    private var localRevision: Long = 0L

    @Volatile
    private var requestedSaveRevision: Long = 0L

    @Volatile
    private var confirmedRevision: Long = 0L

    @Volatile
    private var forceSaveRequested: Boolean = false

    @Volatile
    private var hasPersistedInRepository: Boolean = !isNewDraft

    private var hasLoadedExistingContent: Boolean = isNewDraft
    private var deletedByUser: Boolean = false
    private var debounceJob: Job? = null
    private var periodicFlushJob: Job? = null

    private enum class SaveAttemptOutcome {
        UP_TO_DATE,
        SAVED,
        NOT_FOUND,
        FAILED,
    }

    init {
        observeNoteMetadataAndInitialLoad()
        observeNoteReminder()
    }

    private fun observeNoteMetadataAndInitialLoad() {
        viewModelScope.launch {
            notesRepository.observeNote(noteId).collect { note ->
                if (note == null) {
                    if (!isNewDraft && !deletedByUser) {
                        _uiState.update {
                            it.copy(
                                isLoaded = true,
                                noteNotFound = true,
                            )
                        }
                    }
                    return@collect
                }

                hasPersistedInRepository = true

                if (!hasLoadedExistingContent) {
                    hasLoadedExistingContent = true
                    val layout = markdownEngine.analyze(note.bodyMarkdown)
                    val initialSelection = TextSelectionRange(0, 0)
                    val activeFormatting = markdownEngine.activeFormattingAt(note.bodyMarkdown, initialSelection, layout)
                    undoManager.reset(
                        EditorSnapshot(
                            title = note.title,
                            body = note.bodyMarkdown,
                            bodySelection = initialSelection,
                        ),
                    )
                    _uiState.update { current ->
                        current.copy(
                            isLoaded = true,
                            noteNotFound = false,
                            title = note.title,
                            bodyMarkdown = note.bodyMarkdown,
                            bodySelection = initialSelection,
                            documentLayout = layout,
                            activeFormatting = activeFormatting,
                            folderId = note.folderId,
                            isPinned = note.isPinned,
                            isFavorite = note.isFavorite,
                            isArchived = note.isArchived,
                            isTrashed = note.isTrashed,
                            isReadOnly = note.isTrashed,
                            contentUpdatedAtEpochMillis = note.contentUpdatedAtEpochMillis,
                            canUndo = undoManager.canUndo,
                            canRedo = undoManager.canRedo,
                            textSyncVersion = current.textSyncVersion + 1L,
                        )
                    }
                } else {
                    // Sync metadata only; NEVER overwrite local title/body with delayed DB snapshots
                    _uiState.update { current ->
                        current.copy(
                            isLoaded = true,
                            folderId = note.folderId,
                            isPinned = note.isPinned,
                            isFavorite = note.isFavorite,
                            isArchived = note.isArchived,
                            isTrashed = note.isTrashed,
                            isReadOnly = note.isTrashed,
                            contentUpdatedAtEpochMillis = note.contentUpdatedAtEpochMillis,
                        )
                    }
                }
            }
        }
    }

    private fun observeNoteReminder() {
        viewModelScope.launch {
            reminderService.observeReminder(noteId).collect { reminder ->
                _uiState.update { it.copy(reminder = reminder) }
            }
        }
    }

    fun onTitleChanged(newTitle: String) {
        val current = _uiState.value
        if (current.isReadOnly) return
        val singleLineTitle = newTitle.replace("\n", " ").replace("\r", "")
        if (singleLineTitle == current.title) return

        undoManager.recordTyping(
            EditorSnapshot(
                title = singleLineTitle,
                body = current.bodyMarkdown,
                bodySelection = current.bodySelection,
            ),
        )
        _uiState.update {
            it.copy(
                title = singleLineTitle,
                canUndo = undoManager.canUndo,
                canRedo = undoManager.canRedo,
            )
        }
        markDirtyAndScheduleAutosave()
    }

    fun onBodyChanged(
        newBody: String,
        newSelection: TextSelectionRange,
        isDiscreteEdit: Boolean = false,
    ) {
        val current = _uiState.value
        if (current.isReadOnly) return
        val coercedSelection = newSelection.coerceIn(newBody.length)

        if (newBody == current.bodyMarkdown) {
            onBodySelectionChanged(coercedSelection)
            return
        }

        updateTrackedEmptyTokenRanges(current.bodyMarkdown, newBody)

        val snapshot = EditorSnapshot(
            title = current.title,
            body = newBody,
            bodySelection = coercedSelection,
        )
        if (isDiscreteEdit) {
            undoManager.recordDiscreteChange(snapshot)
        } else {
            undoManager.recordTyping(snapshot)
        }

        val layout = markdownEngine.analyze(newBody)
        val activeFormatting = markdownEngine.activeFormattingAt(newBody, coercedSelection, layout)

        _uiState.update {
            it.copy(
                bodyMarkdown = newBody,
                bodySelection = coercedSelection,
                documentLayout = layout,
                activeFormatting = activeFormatting,
                canUndo = undoManager.canUndo,
                canRedo = undoManager.canRedo,
            )
        }
        markDirtyAndScheduleAutosave()
    }

    fun onBodySelectionChanged(newSelection: TextSelectionRange) {
        val current = _uiState.value
        val coerced = newSelection.coerceIn(current.bodyMarkdown.length)
        if (coerced == current.bodySelection) return
        undoManager.recordTyping(undoManager.current.copy(bodySelection = coerced))
        val activeFormatting = markdownEngine.activeFormattingAt(current.bodyMarkdown, coerced, current.documentLayout)
        _uiState.update {
            it.copy(
                bodySelection = coerced,
                activeFormatting = activeFormatting,
            )
        }
    }

    fun onToggleInlineStyle(style: MarkdownInlineStyle) {
        val current = _uiState.value
        if (current.isReadOnly) return

        val result = markdownEngine.toggleInlineStyle(
            markdown = current.bodyMarkdown,
            selection = current.bodySelection,
            style = style,
        )

        updateTrackedEmptyTokenRanges(current.bodyMarkdown, result.text)
        result.insertedEmptyTokenRange?.let { range ->
            trackedEmptyTokenRanges.add(range)
        }

        applyProgrammaticBodyEdit(
            newBody = result.text,
            newSelection = result.selection,
        )
    }

    fun onSetBlockType(blockType: MarkdownBlockType) {
        val current = _uiState.value
        if (current.isReadOnly) return

        val result = markdownEngine.setBlockType(
            markdown = current.bodyMarkdown,
            selection = current.bodySelection,
            targetType = blockType,
        )

        updateTrackedEmptyTokenRanges(current.bodyMarkdown, result.text)
        applyProgrammaticBodyEdit(
            newBody = result.text,
            newSelection = result.selection,
        )
    }

    fun onToggleTaskCheckbox(lineIndex: Int) {
        val current = _uiState.value
        if (current.isReadOnly) return

        val result = markdownEngine.toggleTaskCheckbox(
            markdown = current.bodyMarkdown,
            lineIndex = lineIndex,
        )
        if (result.text == current.bodyMarkdown) return

        // Preserve the user's current selection on another line!
        val preservedSelection = current.bodySelection.coerceIn(result.text.length)
        updateTrackedEmptyTokenRanges(current.bodyMarkdown, result.text)
        applyProgrammaticBodyEdit(
            newBody = result.text,
            newSelection = preservedSelection,
        )
    }

    fun undo() {
        val current = _uiState.value
        if (current.isReadOnly) return
        val restored = undoManager.undo() ?: return
        applyUndoRedoSnapshot(restored)
    }

    fun redo() {
        val current = _uiState.value
        if (current.isReadOnly) return
        val restored = undoManager.redo() ?: return
        applyUndoRedoSnapshot(restored)
    }

    fun retrySave() {
        if (_uiState.value.isReadOnly) return
        _uiState.update { it.copy(showDiscardErrorDialog = false) }
        forceSaveRequested = true
        requestedSaveRevision = maxOf(requestedSaveRevision, localRevision)
        applicationScope.launch {
            drainPendingSaves()
        }
    }

    fun dismissDiscardErrorDialog() {
        _uiState.update { it.copy(showDiscardErrorDialog = false) }
    }

    fun confirmDiscardAndExit(onComplete: () -> Unit) {
        debounceJob?.cancel()
        periodicFlushJob?.cancel()
        _uiState.update { it.copy(showDiscardErrorDialog = false) }
        onComplete()
    }

    fun getCopyableContent(): String {
        val state = _uiState.value
        return when {
            state.title.isBlank() -> state.bodyMarkdown
            state.bodyMarkdown.isBlank() -> state.title
            else -> "${state.title}\n\n${state.bodyMarkdown}"
        }
    }

    fun flushInBackground() {
        if (_uiState.value.isReadOnly) return
        debounceJob?.cancel()
        periodicFlushJob?.cancel()
        periodicFlushJob = null

        val state = _uiState.value
        if (isNewDraft && !hasPersistedInRepository && state.title.isBlank() && state.bodyMarkdown.isBlank()) {
            return
        }
        if (localRevision > confirmedRevision) {
            requestedSaveRevision = maxOf(requestedSaveRevision, localRevision)
            applicationScope.launch {
                drainPendingSaves()
            }
        }
    }

    fun flushAndExit(onComplete: () -> Unit) {
        applicationScope.launch {
            val canExit = flushBeforeExitInternal()
            if (canExit) {
                onComplete()
            }
        }
    }

    suspend fun flushBeforeExitInternal(): Boolean {
        debounceJob?.cancel()
        periodicFlushJob?.cancel()
        periodicFlushJob = null

        if (_uiState.value.isReadOnly) {
            return true
        }

        // Clean any unused empty delimiter pairs created via toolbar
        stripUnusedEmptyTokensBeforeExit()

        val state = _uiState.value
        val isBlankContent = state.title.isBlank() && state.bodyMarkdown.isBlank()

        // Brand-new draft never written -> close without saving a card
        if (isNewDraft && !hasPersistedInRepository && isBlankContent) {
            return true
        }

        // Brand-new draft written then completely cleared before first exit without reminder -> discard
        if (isNewDraft && hasPersistedInRepository && isBlankContent && state.reminder == null) {
            return saveMutex.withLock {
                try {
                    if (localRevision > confirmedRevision) {
                        val clearResult = notesRepository.saveNoteContent(
                            noteId = noteId,
                            title = "",
                            bodyMarkdown = "",
                            allowCreate = false,
                        )
                        if (clearResult is SaveContentResult.Error) {
                            throw clearResult.cause
                        }
                    }
                    notesRepository.discardEmptyNewDraft(noteId)
                    hasPersistedInRepository = false
                    confirmedRevision = localRevision
                    _uiState.update { it.copy(saveStatus = SaveStatus.IDLE, saveErrorMessage = null) }
                    true
                } catch (t: Throwable) {
                    if (t is CancellationException) throw t
                    _uiState.update {
                        it.copy(
                            saveStatus = SaveStatus.ERROR,
                            saveErrorMessage = t.message ?: "discard_failed",
                            showDiscardErrorDialog = true,
                        )
                    }
                    false
                }
            }
        }

        val needsSave = localRevision > confirmedRevision ||
            state.saveStatus == SaveStatus.ERROR ||
            (isNewDraft && !hasPersistedInRepository && !isBlankContent)

        if (!needsSave) {
            return true
        }

        requestedSaveRevision = maxOf(requestedSaveRevision, localRevision)
        if (state.saveStatus == SaveStatus.ERROR) {
            forceSaveRequested = true
        }

        return when (drainPendingSaves()) {
            SaveAttemptOutcome.FAILED -> {
                _uiState.update { it.copy(showDiscardErrorDialog = true) }
                false
            }
            SaveAttemptOutcome.UP_TO_DATE,
            SaveAttemptOutcome.SAVED,
            SaveAttemptOutcome.NOT_FOUND -> true
        }
    }

    /**
     * Ensures a non-empty new draft is persisted before opening the Reminder sheet.
     * Returns true if the note exists in storage and can hold a reminder.
     */
    suspend fun ensurePersistedForMetadataAction(): Boolean {
        val state = _uiState.value
        if (state.isReadOnly) return false
        if (hasPersistedInRepository && localRevision <= confirmedRevision) return true
        if (isNewDraft && !hasPersistedInRepository && state.title.isBlank() && state.bodyMarkdown.isBlank()) {
            return false
        }
        debounceJob?.cancel()
        requestedSaveRevision = maxOf(requestedSaveRevision, localRevision)
        forceSaveRequested = true
        val outcome = drainPendingSaves()
        return outcome == SaveAttemptOutcome.SAVED || (outcome == SaveAttemptOutcome.UP_TO_DATE && hasPersistedInRepository)
    }

    fun toggleFavorite() {
        val current = _uiState.value
        if (current.isReadOnly) return
        val nextFavorite = !current.isFavorite
        _uiState.update { it.copy(isFavorite = nextFavorite) }
        if (hasPersistedInRepository) {
            applicationScope.launch {
                notesRepository.setFavorite(noteId, nextFavorite)
            }
        }
    }

    fun togglePinned() {
        val current = _uiState.value
        if (current.isReadOnly) return
        val nextPinned = !current.isPinned
        _uiState.update { it.copy(isPinned = nextPinned) }
        applicationScope.launch {
            if (hasPersistedInRepository || ensurePersistedForMetadataAction()) {
                notesRepository.setPinned(noteId, nextPinned)
            }
        }
    }

    fun setFolder(folderId: String?) {
        val current = _uiState.value
        if (current.isReadOnly) return
        _uiState.update { it.copy(folderId = folderId) }
        if (hasPersistedInRepository) {
            applicationScope.launch {
                notesRepository.moveToFolder(noteId, folderId)
            }
        }
    }

    fun toggleArchived(onCompleted: (archived: Boolean) -> Unit = {}) {
        val current = _uiState.value
        if (current.isReadOnly) return
        val nextArchived = !current.isArchived
        applicationScope.launch {
            if (hasPersistedInRepository || ensurePersistedForMetadataAction()) {
                notesRepository.setArchived(noteId, nextArchived)
                _uiState.update { it.copy(isArchived = nextArchived) }
                onCompleted(nextArchived)
            }
        }
    }

    fun moveToTrash(onResult: (TrashNoteResult) -> Unit) {
        val current = _uiState.value
        if (current.isTrashed) return
        applicationScope.launch {
            if (isNewDraft && !hasPersistedInRepository && current.title.isBlank() && current.bodyMarkdown.isBlank()) {
                onResult(TrashNoteResult(trashed = false, hadReminder = false, wasArchived = false))
                return@launch
            }
            if (!hasPersistedInRepository) {
                ensurePersistedForMetadataAction()
            } else if (localRevision > confirmedRevision) {
                requestedSaveRevision = maxOf(requestedSaveRevision, localRevision)
                drainPendingSaves()
            }
            val result = notesRepository.moveToTrash(noteId)
            onResult(result)
        }
    }

    fun restoreFromTrash(onComplete: () -> Unit = {}) {
        applicationScope.launch {
            notesRepository.restoreFromTrash(noteId)
            onComplete()
        }
    }

    fun deletePermanently(onComplete: () -> Unit) {
        deletedByUser = true
        debounceJob?.cancel()
        periodicFlushJob?.cancel()
        applicationScope.launch {
            notesRepository.deletePermanently(noteId)
            onComplete()
        }
    }

    private fun applyProgrammaticBodyEdit(
        newBody: String,
        newSelection: TextSelectionRange,
    ) {
        val current = _uiState.value
        val coercedSelection = newSelection.coerceIn(newBody.length)

        undoManager.recordDiscreteChange(
            EditorSnapshot(
                title = current.title,
                body = newBody,
                bodySelection = coercedSelection,
            ),
        )

        val layout = markdownEngine.analyze(newBody)
        val activeFormatting = markdownEngine.activeFormattingAt(newBody, coercedSelection, layout)

        _uiState.update {
            it.copy(
                bodyMarkdown = newBody,
                bodySelection = coercedSelection,
                documentLayout = layout,
                activeFormatting = activeFormatting,
                canUndo = undoManager.canUndo,
                canRedo = undoManager.canRedo,
                textSyncVersion = it.textSyncVersion + 1L,
            )
        }
        markDirtyAndScheduleAutosave()
    }

    private fun applyUndoRedoSnapshot(restored: EditorSnapshot) {
        trackedEmptyTokenRanges.clear()
        val coercedSelection = restored.bodySelection.coerceIn(restored.body.length)
        val layout = markdownEngine.analyze(restored.body)
        val activeFormatting = markdownEngine.activeFormattingAt(restored.body, coercedSelection, layout)

        _uiState.update {
            it.copy(
                title = restored.title,
                bodyMarkdown = restored.body,
                bodySelection = coercedSelection,
                documentLayout = layout,
                activeFormatting = activeFormatting,
                canUndo = undoManager.canUndo,
                canRedo = undoManager.canRedo,
                textSyncVersion = it.textSyncVersion + 1L,
            )
        }
        markDirtyAndScheduleAutosave()
    }

    private fun markDirtyAndScheduleAutosave() {
        localRevision++
        val targetRevision = localRevision

        debounceJob?.cancel()
        debounceJob = viewModelScope.launch {
            delay(autosaveDebounceMs)
            requestedSaveRevision = maxOf(requestedSaveRevision, localRevision)
            applicationScope.launch {
                drainPendingSaves()
            }
        }

        if (periodicFlushJob == null || periodicFlushJob?.isActive != true) {
            periodicFlushJob = viewModelScope.launch {
                delay(periodicFlushMs)
                if (localRevision > confirmedRevision) {
                    requestedSaveRevision = maxOf(requestedSaveRevision, localRevision)
                    applicationScope.launch {
                        drainPendingSaves()
                    }
                }
            }
        }

        if (_uiState.value.saveStatus == SaveStatus.ERROR) {
            _uiState.update { it.copy(saveStatus = SaveStatus.IDLE, saveErrorMessage = null) }
        }
        // Keep targetRevision referenced so revision progression stays explicit
        check(targetRevision > 0L)
    }

    private suspend fun drainPendingSaves(): SaveAttemptOutcome {
        return saveMutex.withLock {
            var lastOutcome = SaveAttemptOutcome.UP_TO_DATE
            while (requestedSaveRevision > confirmedRevision || forceSaveRequested) {
                val snapshotRevision = localRevision
                forceSaveRequested = false

                val state = _uiState.value
                val titleToSave = state.title
                val bodyToSave = state.bodyMarkdown
                val folderIdToSave = state.folderId
                val favoriteToSave = state.isFavorite
                val allowCreate = isNewDraft && !hasPersistedInRepository

                if (isNewDraft && !hasPersistedInRepository && titleToSave.isBlank() && bodyToSave.isBlank()) {
                    if (snapshotRevision > confirmedRevision) {
                        confirmedRevision = snapshotRevision
                    }
                    lastOutcome = SaveAttemptOutcome.SAVED
                    if (confirmedRevision >= localRevision) {
                        periodicFlushJob?.cancel()
                        periodicFlushJob = null
                        _uiState.update { it.copy(saveStatus = SaveStatus.IDLE, saveErrorMessage = null) }
                    }
                    continue
                }

                _uiState.update { it.copy(saveStatus = SaveStatus.SAVING, saveErrorMessage = null) }

                val result = try {
                    notesRepository.saveNoteContent(
                        noteId = noteId,
                        title = titleToSave,
                        bodyMarkdown = bodyToSave,
                        allowCreate = allowCreate,
                        initialFolderId = folderIdToSave,
                        initialFavorite = favoriteToSave,
                    )
                } catch (t: Throwable) {
                    if (t is CancellationException) throw t
                    SaveContentResult.Error(t)
                }

                when (result) {
                    is SaveContentResult.Saved -> {
                        hasPersistedInRepository = true
                        if (snapshotRevision > confirmedRevision) {
                            confirmedRevision = snapshotRevision
                        }
                        lastOutcome = SaveAttemptOutcome.SAVED
                        if (confirmedRevision >= localRevision) {
                            periodicFlushJob?.cancel()
                            periodicFlushJob = null
                            _uiState.update {
                                it.copy(
                                    saveStatus = SaveStatus.SAVED,
                                    saveErrorMessage = null,
                                    contentUpdatedAtEpochMillis = result.note.contentUpdatedAtEpochMillis,
                                )
                            }
                        } else {
                            // Newer local edits arrived while this write was in flight:
                            // keep periodic flush alive and never mark newer revision as SAVED
                            _uiState.update {
                                it.copy(
                                    contentUpdatedAtEpochMillis = result.note.contentUpdatedAtEpochMillis,
                                )
                            }
                        }
                    }
                    SaveContentResult.IgnoredEmptyNewDraft -> {
                        if (snapshotRevision > confirmedRevision) {
                            confirmedRevision = snapshotRevision
                        }
                        lastOutcome = SaveAttemptOutcome.SAVED
                        if (confirmedRevision >= localRevision) {
                            periodicFlushJob?.cancel()
                            periodicFlushJob = null
                            _uiState.update { it.copy(saveStatus = SaveStatus.IDLE, saveErrorMessage = null) }
                        }
                    }
                    SaveContentResult.NoteNotFound -> {
                        lastOutcome = SaveAttemptOutcome.NOT_FOUND
                        periodicFlushJob?.cancel()
                        periodicFlushJob = null
                        _uiState.update { it.copy(noteNotFound = true, saveStatus = SaveStatus.IDLE) }
                        break
                    }
                    is SaveContentResult.Error -> {
                        lastOutcome = SaveAttemptOutcome.FAILED
                        periodicFlushJob?.cancel()
                        periodicFlushJob = null
                        _uiState.update {
                            it.copy(
                                saveStatus = SaveStatus.ERROR,
                                saveErrorMessage = result.cause.message ?: "save_failed",
                            )
                        }
                        break
                    }
                }
            }
            lastOutcome
        }
    }

    private fun stripUnusedEmptyTokensBeforeExit() {
        if (trackedEmptyTokenRanges.isEmpty()) return
        val current = _uiState.value
        val cleaned = markdownEngine.removeUnusedEmptyTokens(
            markdown = current.bodyMarkdown,
            emptyTokenRanges = trackedEmptyTokenRanges.toList(),
        )
        trackedEmptyTokenRanges.clear()
        if (cleaned != current.bodyMarkdown) {
            val coercedSelection = current.bodySelection.coerceIn(cleaned.length)
            val layout = markdownEngine.analyze(cleaned)
            val activeFormatting = markdownEngine.activeFormattingAt(cleaned, coercedSelection, layout)
            localRevision++
            _uiState.update {
                it.copy(
                    bodyMarkdown = cleaned,
                    bodySelection = coercedSelection,
                    documentLayout = layout,
                    activeFormatting = activeFormatting,
                    textSyncVersion = it.textSyncVersion + 1L,
                )
            }
        }
    }

    private fun updateTrackedEmptyTokenRanges(oldText: String, newText: String) {
        if (trackedEmptyTokenRanges.isEmpty() || oldText == newText) return

        val minLen = minOf(oldText.length, newText.length)
        var prefix = 0
        while (prefix < minLen && oldText[prefix] == newText[prefix]) {
            prefix++
        }
        var suffix = 0
        while (suffix < (minLen - prefix) &&
            oldText[oldText.length - 1 - suffix] == newText[newText.length - 1 - suffix]
        ) {
            suffix++
        }

        val oldEditStart = prefix
        val oldEditEnd = oldText.length - suffix
        val newEditEnd = newText.length - suffix
        val delta = newEditEnd - oldEditEnd

        val updated = ArrayList<IntRange>(trackedEmptyTokenRanges.size)
        for (range in trackedEmptyTokenRanges) {
            when {
                // Edit happened strictly after this token -> unchanged
                oldEditStart > range.last -> updated.add(range)
                // Edit happened strictly before this token -> shift
                oldEditEnd <= range.first -> updated.add((range.first + delta)..(range.last + delta))
                // Edit touched or typed inside this token -> no longer unused, drop it
                else -> Unit
            }
        }
        trackedEmptyTokenRanges.clear()
        trackedEmptyTokenRanges.addAll(updated)
    }

    override fun onCleared() {
        super.onCleared()
        flushInBackground()
    }
}
