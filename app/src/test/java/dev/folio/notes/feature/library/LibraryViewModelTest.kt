package dev.folio.notes.feature.library

import dev.folio.notes.core.model.AppFont
import dev.folio.notes.core.contracts.AppearanceStore
import dev.folio.notes.core.contracts.FolderActionResult
import dev.folio.notes.core.contracts.FoldersRepository
import dev.folio.notes.core.contracts.NotesRepository
import dev.folio.notes.core.contracts.ReminderService
import dev.folio.notes.core.contracts.SaveContentResult
import dev.folio.notes.core.contracts.TrashNoteResult
import dev.folio.notes.core.model.AlarmFireOutcome
import dev.folio.notes.core.model.AppearanceSettings
import dev.folio.notes.core.model.ContentDensity
import dev.folio.notes.core.model.EditorTextSize
import dev.folio.notes.core.model.FolioClock
import dev.folio.notes.core.model.Folder
import dev.folio.notes.core.model.FolderWithCount
import dev.folio.notes.core.model.LibraryContentState
import dev.folio.notes.core.model.LibraryLayoutMode
import dev.folio.notes.core.model.LocalDateTimeResolution
import dev.folio.notes.core.model.ManualPalette
import dev.folio.notes.core.model.Note
import dev.folio.notes.core.model.NoteScope
import dev.folio.notes.core.model.NoteSummary
import dev.folio.notes.core.model.NotificationAvailability
import dev.folio.notes.core.model.ReconcileTrigger
import dev.folio.notes.core.model.Reminder
import dev.folio.notes.core.model.ReminderDeliveryState
import dev.folio.notes.core.model.ReminderScheduleResult
import dev.folio.notes.core.model.ReminderScheduleState
import dev.folio.notes.core.model.ThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class)
class LibraryViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun noteSummary_derivedTitleDoesNotDuplicateFirstLine() {
        val summary = fakeSummary(
            id = "n1",
            title = "",
            previewText = "Antes de salir\nRevisar el informe\nSubir el PDF",
        )
        val (title, body) = summary.displayTitleAndPreview()
        assertEquals("Antes de salir", title)
        assertEquals("Revisar el informe\nSubir el PDF", body)
    }

    @Test
    fun noteSummary_explicitTitlePreservesFullPreview() {
        val summary = fakeSummary(
            id = "n1",
            title = "Entrega del viernes",
            previewText = "Antes de salir\nRevisar el informe",
        )
        val (title, body) = summary.displayTitleAndPreview()
        assertEquals("Entrega del viernes", title)
        assertEquals("Antes de salir\nRevisar el informe", body)
    }

    @Test
    fun noteSummary_completelyBlankReturnsNullTitle() {
        val summary = fakeSummary(id = "n1", title = "   ", previewText = "  \n ")
        val (title, body) = summary.displayTitleAndPreview()
        assertNull(title)
        assertEquals("", body)
    }

    @Test
    fun viewModel_splitsPinnedAndOtherAndDisablesCreationInRestrictedScopes() = runTest {
        val notesFlow = MutableStateFlow(
            listOf(
                fakeSummary(id = "a", title = "Pinned A", isPinned = true),
                fakeSummary(id = "b", title = "Normal B", isPinned = false),
            )
        )
        val vm = LibraryViewModel(
            notesRepository = FakeNotesRepo(notesFlow),
            foldersRepository = FakeFoldersRepo(),
            reminderService = FakeReminderService(),
            appearanceStore = FakeAppearanceStore(),
            clock = FakeClock(10_000L),
        )

        val job = backgroundScope.launch { vm.contentState.collect { } }
        advanceUntilIdle()

        val state = vm.contentState.value as LibraryContentState.Content
        assertEquals(listOf("a"), state.pinnedNotes.map { it.id })
        assertEquals(listOf("b"), state.otherNotes.map { it.id })
        assertTrue(vm.canCreateNoteInCurrentView())

        vm.selectScope(NoteScope.Archive)
        assertFalse(vm.canCreateNoteInCurrentView())

        vm.selectScope(NoteScope.Trash)
        assertFalse(vm.canCreateNoteInCurrentView())

        vm.selectScope(NoteScope.Reminders)
        assertFalse(vm.canCreateNoteInCurrentView())

        vm.selectScope(NoteScope.All)
        vm.openSearch()
        assertFalse(vm.canCreateNoteInCurrentView())

        job.cancel()
    }

    @Test
    fun viewModel_remindersScopeSplitsOverdueAndUpcoming() = runTest {
        val notesFlow = MutableStateFlow(
            listOf(
                fakeSummary(
                    id = "past",
                    title = "Vencido",
                    reminder = Reminder("past", 5_000L, "UTC", 1L, ReminderDeliveryState.MISSED_OFFLINE, ReminderScheduleState.NOT_SCHEDULED),
                ),
                fakeSummary(
                    id = "future",
                    title = "Futuro",
                    reminder = Reminder("future", 20_000L, "UTC", 1L, ReminderDeliveryState.PENDING, ReminderScheduleState.SCHEDULED),
                ),
            )
        )
        val vm = LibraryViewModel(
            notesRepository = FakeNotesRepo(notesFlow),
            foldersRepository = FakeFoldersRepo(),
            reminderService = FakeReminderService(),
            appearanceStore = FakeAppearanceStore(),
            clock = FakeClock(10_000L),
        )
        vm.selectScope(NoteScope.Reminders)
        val job = backgroundScope.launch { vm.contentState.collect { } }
        advanceUntilIdle()

        val state = vm.contentState.value as LibraryContentState.Content
        assertEquals(listOf("past"), state.overdueReminderNotes.map { it.id })
        assertEquals(listOf("future"), state.upcomingReminderNotes.map { it.id })
        job.cancel()
    }

    @Test
    fun changingSearchQueryKeepsOriginalAnchorAndCancelsOldResults() = runTest {
        val library = MutableStateFlow(listOf(fakeSummary(id = "a", title = "Alpha")))
        val firstQuery = MutableStateFlow<List<NoteSummary>>(emptyList())
        val secondQuery = MutableStateFlow(listOf(fakeSummary(id = "b", title = "Beta")))
        val repo = object : NotesRepository by FakeNotesRepo(library) {
            override fun observeNotes(scope: NoteScope, query: String): Flow<List<NoteSummary>> = when (query) {
                "alpha" -> firstQuery
                "beta" -> secondQuery
                else -> library
            }
        }
        val vm = LibraryViewModel(repo, FakeFoldersRepo(), FakeReminderService(), FakeAppearanceStore(), FakeClock(0))
        val job = backgroundScope.launch { vm.searchResult.collect { } }
        val browsing = backgroundScope.launch { vm.contentState.collect { } }
        vm.updateAnchorNoteId("anchor")
        vm.openSearch()
        vm.updateSearchQuery("alpha")
        advanceUntilIdle()
        vm.updateSearchQuery("beta")
        vm.updateAnchorNoteId("b")
        advanceUntilIdle()
        firstQuery.value = listOf(fakeSummary(id = "stale", title = "Old result"))
        advanceUntilIdle()
        val result = requireNotNull(vm.searchResult.value)
        assertEquals("beta", result.query)
        assertEquals("b", (result.state as LibraryContentState.Content).otherNotes.single().id)
        vm.closeSearch()
        advanceUntilIdle()
        assertNull(vm.searchResult.value)
        assertEquals("anchor", vm.anchorNoteId.value)
        assertEquals("a", (vm.contentState.value as LibraryContentState.Content).otherNotes.single().id)
        job.cancel()
        browsing.cancel()
    }

    @Test
    fun leavingLibraryDropsPublicPreviewsBeforeAHiddenNoteCanBeReplayed() = runTest {
        val publicNotes = MutableStateFlow(listOf(fakeSummary(id = "move", title = "Synthetic private title")))
        val vm = LibraryViewModel(FakeNotesRepo(publicNotes), FakeFoldersRepo(), FakeReminderService(),
            FakeAppearanceStore(), FakeClock(0))
        val browse = backgroundScope.launch { vm.contentState.collect { } }
        val search = backgroundScope.launch { vm.searchResult.collect { } }
        vm.openSearch()
        vm.updateSearchQuery("Synthetic")
        advanceUntilIdle()
        assertTrue(vm.contentState.value is LibraryContentState.Content)
        assertTrue(vm.searchResult.value?.state is LibraryContentState.Content)

        browse.cancel()
        search.cancel()
        testDispatcher.scheduler.advanceTimeBy(6_000L)
        testDispatcher.scheduler.runCurrent()
        publicNotes.value = emptyList()
        assertEquals(LibraryContentState.InitialLoading, vm.contentState.value)
        assertNull(vm.searchResult.value)

        val returned = backgroundScope.launch { vm.contentState.collect { } }
        testDispatcher.scheduler.runCurrent()
        advanceUntilIdle()
        assertEquals(LibraryContentState.Empty, vm.contentState.value)
        returned.cancel()
    }

    private fun fakeSummary(
        id: String,
        title: String,
        previewText: String = "",
        isPinned: Boolean = false,
        reminder: Reminder? = null,
    ) = NoteSummary(
        id = id,
        title = title,
        previewText = previewText,
        folderId = null,
        folderName = null,
        createdAtEpochMillis = 1_000L,
        contentUpdatedAtEpochMillis = 2_000L,
        isPinned = isPinned,
        isFavorite = false,
        isArchived = false,
        isTrashed = false,
        trashedAtEpochMillis = null,
        wasArchivedBeforeTrash = false,
        completedTasks = 0,
        totalTasks = 0,
        reminder = reminder,
    )

    private class FakeClock(var now: Long) : FolioClock {
        override fun nowEpochMillis(): Long = now
        override fun zoneId(): ZoneId = ZoneOffset.UTC
    }

    private class FakeNotesRepo(
        private val flow: MutableStateFlow<List<NoteSummary>>,
    ) : NotesRepository {
    override fun observeLibraryCounts() = kotlinx.coroutines.flow.flowOf(dev.folio.notes.core.model.LibraryCounts())

        override fun observeNotes(scope: NoteScope, query: String): Flow<List<NoteSummary>> = flow
        override fun observeNote(noteId: String): Flow<Note?> = MutableStateFlow(null)
        override suspend fun getNote(noteId: String): Note? = null
        override suspend fun createNote(id: String, title: String, bodyMarkdown: String, folderId: String?, isFavorite: Boolean): Note =
            error("unused")
        override suspend fun saveNoteContent(noteId: String, title: String, bodyMarkdown: String, allowCreate: Boolean, initialFolderId: String?, initialFavorite: Boolean): SaveContentResult =
            SaveContentResult.IgnoredEmptyNewDraft
        override suspend fun discardEmptyNewDraft(noteId: String): Boolean = false
        override suspend fun setPinned(noteId: String, pinned: Boolean) = Unit
        override suspend fun setFavorite(noteId: String, favorite: Boolean) = Unit
        override suspend fun moveToFolder(noteId: String, folderId: String?) = Unit
        override suspend fun setArchived(noteId: String, archived: Boolean) = Unit
        override suspend fun moveToTrash(noteId: String): TrashNoteResult = TrashNoteResult(true, false, false)
        override suspend fun restoreFromTrash(noteId: String) = Unit
        override suspend fun deletePermanently(noteId: String) = Unit
    }

    private class FakeFoldersRepo : FoldersRepository {
        override fun observeFoldersWithCounts(): Flow<List<FolderWithCount>> = MutableStateFlow(emptyList())
        override suspend fun getFolder(folderId: String): Folder? = null
        override suspend fun createFolder(rawName: String): FolderActionResult = FolderActionResult.EmptyName
        override suspend fun renameFolder(folderId: String, rawName: String): FolderActionResult = FolderActionResult.EmptyName
        override suspend fun deleteFolder(folderId: String) = Unit
    }

    private class FakeReminderService : ReminderService {
        override fun observeReminder(noteId: String): Flow<Reminder?> = MutableStateFlow(null)
        override fun observeAllReminders(): Flow<List<Reminder>> = MutableStateFlow(emptyList())
        override fun observeNotificationAvailability(): StateFlow<NotificationAvailability> =
            MutableStateFlow(NotificationAvailability.AVAILABLE).asStateFlow()
        override fun refreshNotificationAvailability(): NotificationAvailability = NotificationAvailability.AVAILABLE
        override fun resolveLocalDateTime(localDate: LocalDate, localTime: LocalTime, zoneId: ZoneId): LocalDateTimeResolution =
            LocalDateTimeResolution.Unique(0L, ZoneOffset.UTC)
        override suspend fun scheduleReminder(noteId: String, triggerAtEpochMillis: Long, createdZoneId: ZoneId, earlyMinutes: Int?): ReminderScheduleResult =
            ReminderScheduleResult.TimeInPast
        override suspend fun cancelReminder(noteId: String) = Unit
        override suspend fun reconcileReminders(trigger: ReconcileTrigger) = Unit
        override suspend fun onAlarmFired(noteId: String, scheduleVersion: Long, early: Boolean): AlarmFireOutcome =
            AlarmFireOutcome.IGNORED_MISSING_OR_TRASHED
    }

    private class FakeAppearanceStore : AppearanceStore {
        private val _settings = MutableStateFlow(AppearanceSettings())
        override val settings: StateFlow<AppearanceSettings> = _settings.asStateFlow()
        override val isLoaded: StateFlow<Boolean> = MutableStateFlow(true).asStateFlow()
        override val loadError: StateFlow<String?> = MutableStateFlow(null).asStateFlow()
        override suspend fun retryLoad() = Unit
        override suspend fun setFont(font: AppFont) { _settings.value = _settings.value.copy(font = font) }
        override suspend fun setThemeMode(mode: ThemeMode) { _settings.value = _settings.value.copy(themeMode = mode) }
        override suspend fun setUseDynamicColor(enabled: Boolean) { _settings.value = _settings.value.copy(useDynamicColor = enabled) }
        override suspend fun setManualPalette(palette: ManualPalette) { _settings.value = _settings.value.copy(manualPalette = palette) }
        override suspend fun setLayoutMode(mode: LibraryLayoutMode) { _settings.value = _settings.value.copy(layoutMode = mode) }
        override suspend fun setDensity(density: ContentDensity) { _settings.value = _settings.value.copy(density = density) }
        override suspend fun setEditorTextSize(size: EditorTextSize) { _settings.value = _settings.value.copy(editorTextSize = size) }
        override suspend fun setReduceMotion(enabled: Boolean) { _settings.value = _settings.value.copy(reduceMotion = enabled) }
        override suspend fun setHapticsEnabled(enabled: Boolean) { _settings.value = _settings.value.copy(hapticsEnabled = enabled) }
        override suspend fun resetAppearance() { _settings.value = AppearanceSettings() }
    }
}
