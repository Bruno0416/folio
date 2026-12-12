package dev.folio.notes.feature.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.folio.notes.core.contracts.AppearanceStore
import dev.folio.notes.core.contracts.FolderActionResult
import dev.folio.notes.core.contracts.FoldersRepository
import dev.folio.notes.core.contracts.NotesRepository
import dev.folio.notes.core.contracts.ReminderService
import dev.folio.notes.core.contracts.TrashNoteResult
import dev.folio.notes.core.model.FolioClock
import dev.folio.notes.core.model.FolderWithCount
import dev.folio.notes.core.model.LibraryContentState
import dev.folio.notes.core.model.LibraryLayoutMode
import dev.folio.notes.core.model.NoteScope
import dev.folio.notes.core.model.NoteSummary
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class LibraryViewModel(
    private val notesRepository: NotesRepository,
    private val foldersRepository: FoldersRepository,
    private val reminderService: ReminderService,
    private val appearanceStore: AppearanceStore,
    private val clock: FolioClock,
) : ViewModel() {

    private val _currentScope = MutableStateFlow<NoteScope>(NoteScope.All)
    val currentScope: StateFlow<NoteScope> = _currentScope.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _isSearchActive = MutableStateFlow(false)
    val isSearchActive: StateFlow<Boolean> = _isSearchActive.asStateFlow()

    private val _retryTrigger = MutableStateFlow(0)

    private val _anchorNoteId = MutableStateFlow<String?>(null)
    val anchorNoteId: StateFlow<String?> = _anchorNoteId.asStateFlow()

    val counts = notesRepository.observeLibraryCounts()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val folders: StateFlow<List<FolderWithCount>> = foldersRepository
        .observeFoldersWithCounts()
        .catch { emit(emptyList()) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    private val whileVisible = SharingStarted.WhileSubscribed(stopTimeoutMillis = 0, replayExpirationMillis = 0)

    // Keep the visible library observed during search so Back can display its current
    // contents immediately, including changes made in the editor or the vault.
    val contentState: StateFlow<LibraryContentState> = combine(_currentScope, _retryTrigger) { scope, _ -> scope }
        .flatMapLatest { scope -> observeContent(scope, "") }
        .stateIn(viewModelScope, whileVisible, LibraryContentState.InitialLoading)

    internal data class SearchResult(val scope: NoteScope, val query: String, val state: LibraryContentState)

    internal val searchResult = combine(_currentScope, _searchQuery, _isSearchActive, _retryTrigger) {
            scope, query, active, _ -> scope to if (active) query else ""
        }
        .flatMapLatest { (scope, query) ->
            if (query.isBlank()) flowOf(null)
            else observeContent(scope, query).map { state -> SearchResult(scope, query, state) }
        }
        .stateIn(viewModelScope, whileVisible, null)

    private fun observeContent(scope: NoteScope, query: String) =
        notesRepository.observeNotes(scope, query).map<List<NoteSummary>, LibraryContentState> { notes ->
            when {
                notes.isNotEmpty() -> buildContent(scope, notes)
                query.isNotBlank() -> LibraryContentState.EmptySearch(query)
                else -> LibraryContentState.Empty
            }
        }.catch { failure -> emit(LibraryContentState.Error(failure.message.orEmpty())) }

    private fun buildContent(
        scope: NoteScope,
        notes: List<NoteSummary>,
    ): LibraryContentState.Content {
        return when (scope) {
            NoteScope.Reminders -> {
                val now = clock.nowEpochMillis()
                val overdue = notes.filter { it.reminder?.isOverdue(now) == true }
                val upcoming = notes.filter { it.reminder?.isOverdue(now) == false }
                LibraryContentState.Content(
                    pinnedNotes = emptyList(),
                    otherNotes = emptyList(),
                    overdueReminderNotes = overdue,
                    upcomingReminderNotes = upcoming,
                )
            }
            NoteScope.Trash -> {
                LibraryContentState.Content(
                    pinnedNotes = emptyList(),
                    otherNotes = notes,
                )
            }
            else -> {
                val pinned = notes.filter { it.isPinned }
                val others = notes.filter { !it.isPinned }
                LibraryContentState.Content(
                    pinnedNotes = pinned,
                    otherNotes = others,
                )
            }
        }
    }

    fun selectScope(scope: NoteScope) {
        if (_currentScope.value != scope) {
            _anchorNoteId.value = null
            _currentScope.value = scope
        }
        if (_isSearchActive.value) {
            _isSearchActive.value = false
            _searchQuery.value = ""
        }
    }

    fun openSearch() {
        _isSearchActive.value = true
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun clearSearchQuery() {
        _searchQuery.value = ""
    }

    fun closeSearch() {
        _isSearchActive.value = false
        _searchQuery.value = ""
    }

    fun retryLoad() {
        _retryTrigger.value++
    }

    fun updateAnchorNoteId(noteId: String?) {
        if (!_isSearchActive.value) _anchorNoteId.value = noteId
    }

    fun setLayoutMode(mode: LibraryLayoutMode) {
        viewModelScope.launch {
            appearanceStore.setLayoutMode(mode)
        }
    }

    fun togglePinned(note: NoteSummary) {
        viewModelScope.launch {
            notesRepository.setPinned(note.id, !note.isPinned)
        }
    }

    fun toggleFavorite(note: NoteSummary) {
        viewModelScope.launch {
            notesRepository.setFavorite(note.id, !note.isFavorite)
        }
    }

    fun moveNoteToFolder(noteId: String, folderId: String?) {
        viewModelScope.launch {
            notesRepository.moveToFolder(noteId, folderId)
        }
    }

    fun setArchived(noteId: String, archived: Boolean) {
        viewModelScope.launch {
            notesRepository.setArchived(noteId, archived)
        }
    }

    fun moveToTrash(noteId: String, onResult: (TrashNoteResult) -> Unit = {}) {
        viewModelScope.launch {
            val result = notesRepository.moveToTrash(noteId)
            onResult(result)
        }
    }

    fun restoreFromTrash(noteId: String) {
        viewModelScope.launch {
            notesRepository.restoreFromTrash(noteId)
        }
    }

    fun deletePermanently(noteId: String) {
        viewModelScope.launch {
            notesRepository.deletePermanently(noteId)
        }
    }

    suspend fun createFolder(rawName: String): FolderActionResult =
        foldersRepository.createFolder(rawName)

    suspend fun renameFolder(folderId: String, rawName: String): FolderActionResult =
        foldersRepository.renameFolder(folderId, rawName)

    fun deleteFolder(folderId: String) {
        viewModelScope.launch {
            foldersRepository.deleteFolder(folderId)
            val current = _currentScope.value
            if (current is NoteScope.Folder && current.folderId == folderId) {
                _currentScope.value = NoteScope.All
            }
        }
    }

    fun cancelReminder(noteId: String) {
        viewModelScope.launch {
            reminderService.cancelReminder(noteId)
        }
    }

    fun canCreateNoteInCurrentView(): Boolean {
        if (_isSearchActive.value) return false
        return when (_currentScope.value) {
            NoteScope.All,
            is NoteScope.Folder,
            NoteScope.Unfiled,
            NoteScope.Favorites -> true
            NoteScope.Reminders,
            NoteScope.Archive,
            NoteScope.Trash -> false
        }
    }
}
