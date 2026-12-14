package dev.folio.notes.feature.editor

import dev.folio.notes.core.contracts.NotesRepository
import dev.folio.notes.core.contracts.ReminderService
import dev.folio.notes.core.contracts.SaveContentResult
import dev.folio.notes.core.contracts.TrashNoteResult
import dev.folio.notes.core.model.AlarmFireOutcome
import dev.folio.notes.core.model.FolioClock
import dev.folio.notes.core.model.LocalDateTimeResolution
import dev.folio.notes.core.model.MarkdownInlineStyle
import dev.folio.notes.core.model.Note
import dev.folio.notes.core.model.NoteScope
import dev.folio.notes.core.model.NoteSummary
import dev.folio.notes.core.model.NotificationAvailability
import dev.folio.notes.core.model.ReconcileTrigger
import dev.folio.notes.core.model.Reminder
import dev.folio.notes.core.model.ReminderDeliveryState
import dev.folio.notes.core.model.ReminderScheduleResult
import dev.folio.notes.core.model.ReminderScheduleState
import dev.folio.notes.core.model.TextSelectionRange
import dev.folio.notes.feature.editor.domain.DefaultMarkdownEngine
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class)
class EditorViewModelAutosaveTest {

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
    fun autosaveDebounces300ms_andCoalescesRapidEditsIntoSingleSave() = runTest(testDispatcher) {
        val repo = FakeNotesRepository()
        val vm = createViewModel(noteId = "n1", isNewDraft = true, repo = repo)

        vm.onBodyChanged("H", TextSelectionRange(1, 1))
        advanceTimeBy(150L)
        vm.onBodyChanged("Ho", TextSelectionRange(2, 2))
        advanceTimeBy(150L)
        vm.onBodyChanged("Hola", TextSelectionRange(4, 4))
        advanceTimeBy(250L)
        runCurrent()

        // Not saved yet (< 300ms after last edit)
        assertEquals(0, repo.saveCalls.size)

        advanceTimeBy(60L)
        runCurrent()

        assertEquals(1, repo.saveCalls.size)
        assertEquals("Hola", repo.saveCalls.single().bodyMarkdown)
        assertEquals(SaveStatus.SAVED, vm.uiState.value.saveStatus)
    }

    @Test
    fun periodicFlushSavesAround2000msDuringContinuousTyping() = runTest(testDispatcher) {
        val repo = FakeNotesRepository()
        val vm = createViewModel(noteId = "n2", isNewDraft = true, repo = repo)

        // Type continuously every 150ms for 2100ms so 300ms debounce never fires
        var text = ""
        repeat(15) { step ->
            text += "a"
            vm.onBodyChanged(text, TextSelectionRange(text.length, text.length))
            advanceTimeBy(150L)
            runCurrent()
        }

        // Periodic flush must have persisted at ~2000ms even though debounce kept resetting
        assertTrue("Expected periodic flush save, got ${repo.saveCalls.size}", repo.saveCalls.isNotEmpty())
        assertEquals(1, repo.saveCalls.size)

        // Stop typing -> final debounce flushes the remaining characters
        advanceTimeBy(350L)
        runCurrent()
        assertEquals(text, repo.getNote("n2")?.bodyMarkdown)
        assertEquals(SaveStatus.SAVED, vm.uiState.value.saveStatus)
    }

    @Test
    fun delayedRepositoryResponse_neverRevertsNewerLocalTextOrMarksNewerRevisionSaved() = runTest(testDispatcher) {
        val gateFirstSave = CompletableDeferred<Unit>()
        val repo = FakeNotesRepository(saveGate = { callIndex ->
            if (callIndex == 1) gateFirstSave else null
        })
        val vm = createViewModel(noteId = "n3", isNewDraft = true, repo = repo)

        // Revision 1
        vm.onBodyChanged("Versión 1", TextSelectionRange(9, 9))
        advanceTimeBy(300L)
        runCurrent()
        assertEquals(1, repo.saveCalls.size)
        assertEquals(SaveStatus.SAVING, vm.uiState.value.saveStatus)

        // While Revision 1 write is still suspended in repository, user types Revision 2
        vm.onBodyChanged("Versión 1 + edición nueva", TextSelectionRange(25, 25))
        runCurrent()

        // Complete the slow Revision 1 write (which also emits old Note via observeNote)
        gateFirstSave.complete(Unit)
        runCurrent()

        // Local text MUST remain Revision 2, and SaveStatus MUST NOT falsely claim SAVED yet!
        assertEquals("Versión 1 + edición nueva", vm.uiState.value.bodyMarkdown)
        assertTrue(
            "Status must not be SAVED while newer revision is unconfirmed, was ${vm.uiState.value.saveStatus}",
            vm.uiState.value.saveStatus != SaveStatus.SAVED,
        )

        // Advance past debounce for Revision 2 -> Revision 2 persists and status becomes SAVED
        advanceTimeBy(350L)
        runCurrent()
        assertEquals(2, repo.saveCalls.size)
        assertEquals("Versión 1 + edición nueva", repo.getNote("n3")?.bodyMarkdown)
        assertEquals(SaveStatus.SAVED, vm.uiState.value.saveStatus)
    }

    @Test
    fun writeFailure_retainsTextPromptsBeforeExitAndRetrySavesOnceWithoutDuplication() = runTest(testDispatcher) {
        val repo = FakeNotesRepository(failNextSaves = 2)
        val vm = createViewModel(noteId = "n4", isNewDraft = true, repo = repo)

        val document = "Borrador importante\nNo perder esto"
        vm.onBodyChanged(document, TextSelectionRange(document.length, document.length))
        advanceTimeBy(350L)
        runCurrent()

        assertEquals(SaveStatus.ERROR, vm.uiState.value.saveStatus)
        assertEquals(document, vm.uiState.value.bodyMarkdown)
        assertNull(repo.getNote("n4"))

        // Exiting while in save error (and flush retry also fails) must open confirmation dialog
        var exited = false
        vm.flushAndExit { exited = true }
        runCurrent()

        assertFalse(exited)
        assertTrue(vm.uiState.value.showDiscardErrorDialog)
        assertEquals(document, vm.uiState.value.bodyMarkdown)

        // Third attempt (via Retry) succeeds -> saves once with exact noteId, no duplication
        vm.retrySave()
        runCurrent()

        assertEquals(SaveStatus.SAVED, vm.uiState.value.saveStatus)
        assertFalse(vm.uiState.value.showDiscardErrorDialog)
        assertEquals(1, repo.noteCount())
        assertEquals(document, repo.getNote("n4")?.documentMarkdown)
    }

    @Test
    fun trashWaitsForSuccessfulContentSave() = runTest(testDispatcher) {
        val repo = FakeNotesRepository(failNextSaves = 1)
        val vm = createViewModel("trash-dirty", true, repo)
        vm.onBodyChanged("Pending edit", TextSelectionRange(12, 12))
        var completed = false
        vm.moveToTrash { completed = true }
        runCurrent()
        assertFalse(completed)
        assertEquals(SaveStatus.ERROR, vm.uiState.value.saveStatus)
        assertEquals("Pending edit", vm.uiState.value.bodyMarkdown)
        vm.moveToTrash { completed = it.trashed }
        runCurrent()
        assertTrue(completed)
        val note = requireNotNull(repo.getNote("trash-dirty"))
        assertEquals("Pending edit", note.bodyMarkdown)
        assertTrue(note.isTrashed)
    }

    @Test
    fun immediateExitBefore300ms_flushesCleanlyOnApplicationScope() = runTest(testDispatcher) {
        val repo = FakeNotesRepository()
        val vm = createViewModel(noteId = "n5", isNewDraft = true, repo = repo)

        vm.onBodyChanged("Nota rápida", TextSelectionRange(11, 11))
        // Exit immediately at t=50ms before 300ms debounce fires
        advanceTimeBy(50L)

        var exited = false
        vm.flushAndExit { exited = true }
        runCurrent()

        assertTrue(exited)
        assertEquals(1, repo.saveCalls.size)
        assertEquals("Nota rápida", repo.getNote("n5")?.bodyMarkdown)
    }

    @Test
    fun brandNewDraftNeverWritten_exitsWithoutSavingCard() = runTest(testDispatcher) {
        val repo = FakeNotesRepository()
        val vm = createViewModel(noteId = "empty-new", isNewDraft = true, repo = repo)

        var exited = false
        vm.flushAndExit { exited = true }
        runCurrent()

        assertTrue(exited)
        assertEquals(0, repo.saveCalls.size)
        assertEquals(0, repo.noteCount())
    }

    @Test
    fun brandNewDraftTypedThenEmptiedBeforeFirstExit_callsDiscardEmptyNewDraft() = runTest(testDispatcher) {
        val repo = FakeNotesRepository()
        val vm = createViewModel(noteId = "discard-me", isNewDraft = true, repo = repo)

        vm.onBodyChanged("Temporal", TextSelectionRange(8, 8))
        advanceTimeBy(350L)
        runCurrent()
        assertNotNull(repo.getNote("discard-me"))

        // User erases everything before first exit
        vm.onBodyChanged("", TextSelectionRange(0, 0))
        var exited = false
        vm.flushAndExit { exited = true }
        runCurrent()

        assertTrue(exited)
        assertEquals(1, repo.discardEmptyDraftCalls)
        assertNull(repo.getNote("discard-me"))
    }

    @Test
    fun brandNewDraftEmptiedWithReminder_isNotDiscarded() = runTest(testDispatcher) {
        val repo = FakeNotesRepository()
        val reminderFlow = MutableStateFlow<Reminder?>(
            Reminder(
                noteId = "with-rem",
                triggerAtEpochMillis = 999_999L,
                createdZoneId = "UTC",
                scheduleVersion = 1L,
                deliveryState = ReminderDeliveryState.PENDING,
                scheduleState = ReminderScheduleState.SCHEDULED,
            ),
        )
        val vm = createViewModel(
            noteId = "with-rem",
            isNewDraft = true,
            repo = repo,
            reminderService = FakeReminderService(reminderFlow),
        )
        runCurrent()

        vm.onBodyChanged("Algo", TextSelectionRange(4, 4))
        advanceTimeBy(350L)
        runCurrent()

        vm.onBodyChanged("", TextSelectionRange(0, 0))
        var exited = false
        vm.flushAndExit { exited = true }
        runCurrent()

        assertTrue(exited)
        assertEquals(0, repo.discardEmptyDraftCalls)
        assertNotNull(repo.getNote("with-rem"))
    }

    @Test
    fun brandNewDraftWithUnusedEmptyToolbarToken_stripsTokenAndDiscardsOnExit() = runTest(testDispatcher) {
        val repo = FakeNotesRepository()
        val vm = createViewModel(noteId = "empty-token", isNewDraft = true, repo = repo)

        vm.onToggleInlineStyle(MarkdownInlineStyle.BOLD)
        assertEquals("****", vm.uiState.value.bodyMarkdown)

        var exited = false
        vm.flushAndExit { exited = true }
        runCurrent()

        assertTrue(exited)
        assertEquals("", vm.uiState.value.bodyMarkdown)
        assertNull(repo.getNote("empty-token"))
    }

    @Test
    fun existingNoteEmptied_isKeptAndNotDiscarded() = runTest(testDispatcher) {
        val existing = Note(
            id = "existing-1",
            title = "Original",
            bodyMarkdown = "Cuerpo original",
            folderId = null,
            createdAtEpochMillis = 1_000L,
            contentUpdatedAtEpochMillis = 1_000L,
        )
        val repo = FakeNotesRepository(initialNotes = listOf(existing))
        val vm = createViewModel(noteId = "existing-1", isNewDraft = false, repo = repo)
        runCurrent()

        vm.onBodyChanged("", TextSelectionRange(0, 0))
        var exited = false
        vm.flushAndExit { exited = true }
        runCurrent()

        assertTrue(exited)
        assertEquals(0, repo.discardEmptyDraftCalls)
        val stored = repo.getNote("existing-1")
        assertNotNull(stored)
        assertEquals("", stored!!.title)
        assertEquals("", stored.bodyMarkdown)
    }

    @Test
    fun missingExistingNote_setsNoteNotFound() = runTest(testDispatcher) {
        val repo = FakeNotesRepository()
        val vm = createViewModel(noteId = "stale-id", isNewDraft = false, repo = repo)
        runCurrent()

        assertTrue(vm.uiState.value.noteNotFound)
    }

    @Test
    fun trashedNote_isReadOnlyAndIgnoresEdits() = runTest(testDispatcher) {
        val trashed = Note(
            id = "trash-1",
            title = "En papelera",
            bodyMarkdown = "No editar",
            folderId = null,
            createdAtEpochMillis = 1_000L,
            contentUpdatedAtEpochMillis = 1_000L,
            isTrashed = true,
            trashedAtEpochMillis = 2_000L,
        )
        val repo = FakeNotesRepository(initialNotes = listOf(trashed))
        val vm = createViewModel(noteId = "trash-1", isNewDraft = false, repo = repo)
        runCurrent()

        assertTrue(vm.uiState.value.isReadOnly)
        vm.onBodyChanged("Intento", TextSelectionRange(7, 7))
        assertEquals(trashed.documentMarkdown, vm.uiState.value.bodyMarkdown)
    }

    @Test
    fun rapidSequentialKeystrokes_thenImmediateExit_persistEveryCharacter() = runTest(testDispatcher) {
        val repo = FakeNotesRepository()
        val vm = createViewModel(noteId = "rapid", isNewDraft = true, repo = repo)
        // Gaps straddle the 300 ms debounce and the 2 s periodic flush so saves start mid-typing.
        val gaps = longArrayOf(0L, 1L, 16L, 40L, 299L, 300L, 301L, 650L)
        val alphabet = "0123456789abcdefghijklmnopqrstuvwxyz "
        var text = ""
        repeat(400) { index ->
            text += alphabet[(index * 7 + index / 3) % alphabet.length]
            vm.onBodyChanged(text, TextSelectionRange(text.length, text.length))
            advanceTimeBy(gaps[index % gaps.size])
        }

        var exited = false
        vm.flushAndExit { exited = true }
        runCurrent()

        assertTrue(exited)
        assertEquals(text, repo.getNote("rapid")?.bodyMarkdown)
        assertEquals(text, repo.saveCalls.last().bodyMarkdown)
    }

    @Test
    fun keystrokesDuringInFlightSave_arePersistedWhenExitFollowsImmediately() = runTest(testDispatcher) {
        val gateFirstSave = CompletableDeferred<Unit>()
        val repo = FakeNotesRepository(saveGate = { callIndex -> if (callIndex == 1) gateFirstSave else null })
        val vm = createViewModel(noteId = "inflight", isNewDraft = true, repo = repo)

        var text = "123"
        vm.onBodyChanged(text, TextSelectionRange(3, 3))
        advanceTimeBy(301L)
        runCurrent()
        assertEquals(SaveStatus.SAVING, vm.uiState.value.saveStatus)

        // The first write is suspended. Keep typing digits without any delay, then leave.
        for (digit in "4567890123456789012345678901234567890") {
            text += digit
            vm.onBodyChanged(text, TextSelectionRange(text.length, text.length))
        }
        var exited = false
        vm.flushAndExit { exited = true }
        runCurrent()
        assertFalse("Exit must wait for the in-flight write", exited)

        gateFirstSave.complete(Unit)
        runCurrent()

        assertTrue(exited)
        assertEquals(text, repo.getNote("inflight")?.bodyMarkdown)
        assertEquals(SaveStatus.SAVED, vm.uiState.value.saveStatus)
    }

    @Test
    fun existingNote_midDocumentEditsAndImmediateExit_keepUnrelatedText() = runTest(testDispatcher) {
        val original = "Lista\n- uno\n- dos\n\nFin 2026"
        val repo = FakeNotesRepository(initialNotes = listOf(Note("mid", "", original, null, 1L, 1L)))
        val vm = createViewModel(noteId = "mid", isNewDraft = false, repo = repo)
        runCurrent()
        assertEquals(original, vm.uiState.value.bodyMarkdown)

        var text = original
        val insertAt = text.indexOf("dos") + 3
        for ((offset, char) in "0918273645".withIndex()) {
            val caret = insertAt + offset
            text = text.substring(0, caret) + char + text.substring(caret)
            vm.onBodyChanged(text, TextSelectionRange(caret + 1, caret + 1))
            advanceTimeBy(if (offset % 3 == 0) 0L else 120L)
        }
        var exited = false
        vm.flushAndExit { exited = true }
        runCurrent()

        assertTrue(exited)
        assertEquals("Lista\n- uno\n- dos0918273645\n\nFin 2026", repo.getNote("mid")?.bodyMarkdown)
    }

    private fun TestScope.createViewModel(
        noteId: String,
        isNewDraft: Boolean,
        repo: NotesRepository,
        reminderService: ReminderService = FakeReminderService(MutableStateFlow(null)),
    ): EditorViewModel = EditorViewModel(
        noteId = noteId,
        isNewDraft = isNewDraft,
        initialFolderId = null,
        initialFavorite = false,
        notesRepository = repo,
        reminderService = reminderService,
        markdownEngine = DefaultMarkdownEngine(),
        clock = object : FolioClock {
            override fun nowEpochMillis(): Long = testScheduler.currentTime
            override fun zoneId(): ZoneId = ZoneOffset.UTC
        },
        applicationScope = backgroundScope,
        autosaveDebounceMs = 300L,
        periodicFlushMs = 2000L,
    )
}

private data class SaveCall(
    val noteId: String,
    val title: String,
    val bodyMarkdown: String,
    val allowCreate: Boolean,
)

private class FakeNotesRepository(
    initialNotes: List<Note> = emptyList(),
    private var failNextSaves: Int = 0,
    private val saveGate: ((callIndex: Int) -> CompletableDeferred<Unit>?)? = null,
) : NotesRepository {
    override fun observeLibraryCounts() = kotlinx.coroutines.flow.flowOf(dev.folio.notes.core.model.LibraryCounts())

    private val notesFlow = MutableStateFlow(initialNotes.associateBy { it.id })
    val saveCalls = mutableListOf<SaveCall>()
    var discardEmptyDraftCalls: Int = 0

    fun noteCount(): Int = notesFlow.value.size

    override fun observeNotes(scope: NoteScope, query: String): Flow<List<NoteSummary>> =
        flowOf(emptyList())

    override fun observeNote(noteId: String): Flow<Note?> =
        notesFlow.map { it[noteId] }

    override suspend fun getNote(noteId: String): Note? = notesFlow.value[noteId]

    override suspend fun createNote(
        id: String,
        title: String,
        bodyMarkdown: String,
        folderId: String?,
        isFavorite: Boolean,
    ): Note {
        val note = Note(
            id = id,
            title = title,
            bodyMarkdown = bodyMarkdown,
            folderId = folderId,
            createdAtEpochMillis = 1_000L,
            contentUpdatedAtEpochMillis = 1_000L,
            isFavorite = isFavorite,
        )
        notesFlow.value = notesFlow.value + (id to note)
        return note
    }

    override suspend fun saveNoteContent(
        noteId: String,
        title: String,
        bodyMarkdown: String,
        allowCreate: Boolean,
        initialFolderId: String?,
        initialFavorite: Boolean,
    ): SaveContentResult {
        saveCalls.add(SaveCall(noteId, title, bodyMarkdown, allowCreate))
        saveGate?.invoke(saveCalls.size)?.await()

        if (failNextSaves > 0) {
            failNextSaves--
            return SaveContentResult.Error(IOException("disk_full"))
        }

        val existing = notesFlow.value[noteId]
        if (existing == null) {
            if (!allowCreate) return SaveContentResult.NoteNotFound
            if (title.isBlank() && bodyMarkdown.isBlank()) {
                return SaveContentResult.IgnoredEmptyNewDraft
            }
            val created = createNote(noteId, title, bodyMarkdown, initialFolderId, initialFavorite)
            return SaveContentResult.Saved(created)
        }
        val updated = existing.copy(
            title = title,
            bodyMarkdown = bodyMarkdown,
            contentUpdatedAtEpochMillis = existing.contentUpdatedAtEpochMillis + 10L,
        )
        notesFlow.value = notesFlow.value + (noteId to updated)
        return SaveContentResult.Saved(updated)
    }

    override suspend fun discardEmptyNewDraft(noteId: String): Boolean {
        discardEmptyDraftCalls++
        val existing = notesFlow.value[noteId] ?: return false
        if (existing.title.isNotBlank() || existing.bodyMarkdown.isNotBlank()) return false
        notesFlow.value = notesFlow.value - noteId
        return true
    }

    override suspend fun setPinned(noteId: String, pinned: Boolean) {
        notesFlow.value[noteId]?.let {
            notesFlow.value = notesFlow.value + (noteId to it.copy(isPinned = pinned))
        }
    }

    override suspend fun setFavorite(noteId: String, favorite: Boolean) {
        notesFlow.value[noteId]?.let {
            notesFlow.value = notesFlow.value + (noteId to it.copy(isFavorite = favorite))
        }
    }

    override suspend fun moveToFolder(noteId: String, folderId: String?) {
        notesFlow.value[noteId]?.let {
            notesFlow.value = notesFlow.value + (noteId to it.copy(folderId = folderId))
        }
    }

    override suspend fun setArchived(noteId: String, archived: Boolean) {
        notesFlow.value[noteId]?.let {
            notesFlow.value = notesFlow.value + (noteId to it.copy(isArchived = archived))
        }
    }

    override suspend fun moveToTrash(noteId: String): TrashNoteResult {
        val existing = notesFlow.value[noteId] ?: return TrashNoteResult(false, false, false)
        notesFlow.value = notesFlow.value + (noteId to existing.copy(isTrashed = true))
        return TrashNoteResult(trashed = true, hadReminder = false, wasArchived = existing.isArchived)
    }

    override suspend fun restoreFromTrash(noteId: String) {
        notesFlow.value[noteId]?.let {
            notesFlow.value = notesFlow.value + (noteId to it.copy(isTrashed = false))
        }
    }

    override suspend fun deletePermanently(noteId: String) {
        notesFlow.value = notesFlow.value - noteId
    }
}

private class FakeReminderService(
    private val reminderFlow: MutableStateFlow<Reminder?>,
) : ReminderService {
    private val availability = MutableStateFlow(NotificationAvailability.AVAILABLE)

    override fun observeReminder(noteId: String): Flow<Reminder?> = reminderFlow
    override fun observeAllReminders(): Flow<List<Reminder>> = flowOf(emptyList())
    override fun observeNotificationAvailability(): StateFlow<NotificationAvailability> = availability
    override fun refreshNotificationAvailability(): NotificationAvailability = NotificationAvailability.AVAILABLE
    override fun resolveLocalDateTime(localDate: LocalDate, localTime: LocalTime, zoneId: ZoneId): LocalDateTimeResolution =
        LocalDateTimeResolution.Unique(0L, ZoneOffset.UTC)
    override suspend fun scheduleReminder(noteId: String, triggerAtEpochMillis: Long, createdZoneId: ZoneId, earlyMinutes: Int?): ReminderScheduleResult =
        ReminderScheduleResult.NoteMissingOrEmpty
    override suspend fun cancelReminder(noteId: String) = Unit
    override suspend fun reconcileReminders(trigger: ReconcileTrigger) = Unit
    override suspend fun onAlarmFired(noteId: String, scheduleVersion: Long, early: Boolean): AlarmFireOutcome =
        AlarmFireOutcome.IGNORED_MISSING_OR_TRASHED
}
