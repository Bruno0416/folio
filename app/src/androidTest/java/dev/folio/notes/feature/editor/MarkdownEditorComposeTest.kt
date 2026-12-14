package dev.folio.notes.feature.editor

import android.view.KeyEvent
import android.view.View
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertFalse
import android.view.inputmethod.EditorInfo
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.test.platform.app.InstrumentationRegistry
import dev.folio.notes.R
import kotlinx.coroutines.runBlocking
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.text.TextRange
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.folio.notes.core.contracts.NotesRepository
import dev.folio.notes.core.contracts.ReminderService
import dev.folio.notes.core.contracts.SaveContentResult
import dev.folio.notes.core.contracts.TrashNoteResult
import dev.folio.notes.core.model.AlarmFireOutcome
import dev.folio.notes.core.model.EditorTextSize
import dev.folio.notes.core.model.FolioClock
import dev.folio.notes.core.model.LocalDateTimeResolution
import dev.folio.notes.core.model.Note
import dev.folio.notes.core.model.NoteScope
import dev.folio.notes.core.model.NoteSummary
import dev.folio.notes.core.model.NotificationAvailability
import dev.folio.notes.core.model.ReconcileTrigger
import dev.folio.notes.core.model.Reminder
import dev.folio.notes.core.model.ReminderScheduleResult
import dev.folio.notes.feature.editor.domain.DefaultMarkdownEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

@RunWith(AndroidJUnit4::class)
class MarkdownEditorComposeTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val engine = DefaultMarkdownEngine()

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun enterAtEndOfPreviousTitleInsertsAtCaretInsideTheNote() {
        val stored = Note("split", "Lista", "Leche\nCafé", null, 1L, 1L)
        val vm = createViewModel("split", false, InMemoryEditorNotesRepository(listOf(stored)))
        composeRule.setContent {
            MaterialTheme {
                EditorScreen(vm, EditorTextSize.NORMAL, null, {}, {}, {}, { _, _ -> }, {}, markdownEngine = engine)
            }
        }
        val field = composeRule.onNodeWithTag(EDITOR_BODY_FIELD_TAG)
        field.performTextInputSelection(TextRange(5))
        field.performTextInput("\n")
        composeRule.runOnIdle {
            assertEquals("Lista\n\nLeche\nCafé", vm.uiState.value.bodyMarkdown)
            assertEquals(6, vm.uiState.value.bodySelection.start)
            assertEquals(6, vm.uiState.value.bodySelection.end)
        }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun typingSelectionAndBoldToggle_wrapsAndUnwrapsWithoutDuplication() {
        val repo = InMemoryEditorNotesRepository()
        val viewModel = createViewModel(
            noteId = "draft-1",
            isNewDraft = true,
            repo = repo,
        )

        composeRule.setContent {
            MaterialTheme {
                EditorScreen(
                    viewModel = viewModel,
                    editorTextSize = EditorTextSize.NORMAL,
                    folderName = null,
                    onNavigateBack = {},
                    onOpenFolderPicker = {},
                    onOpenReminderSheet = {},
                    onShowSnackbar = { _, _ -> },
                    onCopyText = {},
                    markdownEngine = engine,
                )
            }
        }

        val bodyField = composeRule.onNodeWithTag(EDITOR_BODY_FIELD_TAG)
        bodyField.performTextInput("Revisar el informe")
        composeRule.waitForIdle()
        assertEquals("Revisar el informe", viewModel.uiState.value.bodyMarkdown)

        // Select "informe" (indices 11..18) and toggle Bold via formatting toolbar
        bodyField.performTextInputSelection(TextRange(11, 18))
        composeRule.waitForIdle()

        composeRule.onNodeWithTag(EDITOR_TOOLBAR_BOLD_TAG).performClick()
        composeRule.waitForIdle()
        assertEquals("Revisar el **informe**", viewModel.uiState.value.bodyMarkdown)
        assertTrue(viewModel.uiState.value.activeFormatting.isBold)

        // Toggling Bold a second time unwraps cleanly without duplicating delimiters
        composeRule.onNodeWithTag(EDITOR_TOOLBAR_BOLD_TAG).performClick()
        composeRule.waitForIdle()
        assertEquals("Revisar el informe", viewModel.uiState.value.bodyMarkdown)
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun multilineChecklistIsOneUndoableToolbarEdit() {
        val repo = InMemoryEditorNotesRepository()
        val viewModel = createViewModel(
            noteId = "draft-1",
            isNewDraft = true,
            repo = repo,
        )

        composeRule.setContent {
            MaterialTheme {
                EditorScreen(
                    viewModel = viewModel,
                    editorTextSize = EditorTextSize.NORMAL,
                    folderName = null,
                    onNavigateBack = {},
                    onOpenFolderPicker = {},
                    onOpenReminderSheet = {},
                    onShowSnackbar = { _, _ -> },
                    onCopyText = {},
                    markdownEngine = engine,
                )
            }
        }

        val bodyField = composeRule.onNodeWithTag(EDITOR_BODY_FIELD_TAG)
        val source = "Comprar leche\nComprar pan\nComprar café"
        bodyField.performTextInput(source)
        bodyField.performTextInputSelection(TextRange(0, source.length))
        composeRule.onNodeWithTag(EDITOR_TOOLBAR_CHECKLIST_TAG).performClick()
        composeRule.runOnIdle {
            assertEquals("- [ ] Comprar leche\n- [ ] Comprar pan\n- [ ] Comprar café", viewModel.uiState.value.bodyMarkdown)
        }
        composeRule.onNodeWithTag(EDITOR_TOOLBAR_UNDO_TAG).performClick()
        composeRule.runOnIdle {
            assertEquals(source, viewModel.uiState.value.bodyMarkdown)
            assertEquals(0, viewModel.uiState.value.bodySelection.start)
            assertEquals(source.length, viewModel.uiState.value.bodySelection.end)
        }

        val completed = "- [x] Comprar lecheComprar pan"
        bodyField.performTextInput(completed)
        bodyField.performTextInputSelection(TextRange("- [x] Comprar leche".length))
        bodyField.performTextInput("\n")
        composeRule.runOnIdle {
            assertEquals("- [x] Comprar leche\n- [ ] Comprar pan", viewModel.uiState.value.bodyMarkdown)
        }
        composeRule.onNodeWithTag(EDITOR_TOOLBAR_UNDO_TAG).performClick()
        composeRule.runOnIdle { assertEquals(completed, viewModel.uiState.value.bodyMarkdown) }
    }

    @Test
    fun leavingWithComposingWordPersistsVisibleText() {
        val repo = InMemoryEditorNotesRepository()
        val vm = createViewModel("composing", true, repo)
        lateinit var host: View
        var navigated = false
        composeRule.setContent {
            host = LocalView.current
            MaterialTheme {
                EditorScreen(
                    viewModel = vm,
                    editorTextSize = EditorTextSize.NORMAL,
                    folderName = null,
                    onNavigateBack = { navigated = true },
                    onOpenFolderPicker = {},
                    onOpenReminderSheet = {},
                    onShowSnackbar = { _, _ -> },
                    onCopyText = {},
                    markdownEngine = engine,
                )
            }
        }
        composeRule.onNodeWithTag(EDITOR_BODY_FIELD_TAG).performClick()
        composeRule.runOnIdle {
            val connection = requireNotNull(host.onCreateInputConnection(EditorInfo()))
            assertTrue(connection.setComposingText("canción", 1))
        }
        val back = InstrumentationRegistry.getInstrumentation().targetContext.getString(R.string.editor_nav_back)
        composeRule.onNodeWithContentDescription(back).performClick()
        composeRule.waitUntil(5_000) { navigated }
        assertEquals("canción", runBlocking { repo.getNote("composing") }?.bodyMarkdown)
    }

    @Test
    fun universidadReferenceNote_checkboxTogglePreservesOtherStateAndUpdatesTaskSummary() {
        val universidadMarkdown = """
            ## Antes de salir
            - [ ] Revisar el **informe**
            - [ ] Subir el PDF
            > Llevar el adaptador
        """.trimIndent()

        val existingNote = Note(
            id = "uni-note",
            title = "Universidad",
            bodyMarkdown = universidadMarkdown,
            folderId = "folder-uni",
            createdAtEpochMillis = 1_000L,
            contentUpdatedAtEpochMillis = 1_000L,
        )
        val repo = InMemoryEditorNotesRepository(initialNotes = listOf(existingNote))
        val viewModel = createViewModel(
            noteId = "uni-note",
            isNewDraft = false,
            repo = repo,
        )

        composeRule.setContent {
            MaterialTheme {
                EditorScreen(
                    viewModel = viewModel,
                    editorTextSize = EditorTextSize.NORMAL,
                    folderName = "Universidad",
                    onNavigateBack = {},
                    onOpenFolderPicker = {},
                    onOpenReminderSheet = {},
                    onShowSnackbar = { _, _ -> },
                    onCopyText = {},
                    markdownEngine = engine,
                )
            }
        }

        composeRule.waitForIdle()

        // Verify initial Universidad task summary (0 / 2)
        assertEquals(0, viewModel.uiState.value.documentLayout.taskSummary.completed)
        assertEquals(2, viewModel.uiState.value.documentLayout.taskSummary.total)

        val firstCheckbox = composeRule.onNodeWithTag("${EDITOR_CHECKBOX_TAG_PREFIX}2")
        val secondCheckbox = composeRule.onNodeWithTag("${EDITOR_CHECKBOX_TAG_PREFIX}3")
        firstCheckbox.assertIsDisplayed().assertIsOff()
        secondCheckbox.assertIsDisplayed().assertIsOff()

        // Tap first checkbox without losing title or other lines
        firstCheckbox.performClick()
        composeRule.waitForIdle()

        firstCheckbox.assertIsOn()
        secondCheckbox.assertIsOff()
        assertEquals("Universidad", viewModel.uiState.value.bodyMarkdown.substringBefore('\n'))
        assertEquals(1, viewModel.uiState.value.documentLayout.taskSummary.completed)
        assertEquals(2, viewModel.uiState.value.documentLayout.taskSummary.total)
        assertEquals(
            """
                Universidad
                ## Antes de salir
                - [x] Revisar el **informe**
                - [ ] Subir el PDF
                > Llevar el adaptador
            """.trimIndent(),
            viewModel.uiState.value.bodyMarkdown,
        )

        // Undo reverses the single checkbox tap atomically
        composeRule.onNodeWithTag(EDITOR_TOOLBAR_UNDO_TAG).performClick()
        composeRule.waitForIdle()
        firstCheckbox.assertIsOff()
        assertEquals(0, viewModel.uiState.value.documentLayout.taskSummary.completed)
    }

    @Test
    fun trashedNote_displaysReadOnlyBannerAndHidesFormattingToolbar() {
        val trashedNote = Note(
            id = "trashed-1",
            title = "Borrador viejo",
            bodyMarkdown = "Texto de solo lectura",
            folderId = null,
            createdAtEpochMillis = 1_000L,
            contentUpdatedAtEpochMillis = 1_000L,
            isTrashed = true,
            trashedAtEpochMillis = 2_000L,
        )
        val repo = InMemoryEditorNotesRepository(initialNotes = listOf(trashedNote))
        val viewModel = createViewModel(
            noteId = "trashed-1",
            isNewDraft = false,
            repo = repo,
        )

        composeRule.setContent {
            MaterialTheme {
                EditorScreen(
                    viewModel = viewModel,
                    editorTextSize = EditorTextSize.NORMAL,
                    folderName = null,
                    onNavigateBack = {},
                    onOpenFolderPicker = {},
                    onOpenReminderSheet = {},
                    onShowSnackbar = { _, _ -> },
                    onCopyText = {},
                    markdownEngine = engine,
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag(EDITOR_TRASH_BANNER_TAG).assertIsDisplayed()
        composeRule.onNodeWithText(InstrumentationRegistry.getInstrumentation().targetContext.getString(R.string.editor_trash_action_restore)).assertIsDisplayed()
        composeRule.onNodeWithTag(EDITOR_TOOLBAR_TAG).assertDoesNotExist()
    }

    private fun setEditor(viewModel: EditorViewModel, onNavigateBack: () -> Unit = {}) {
        composeRule.setContent {
            MaterialTheme {
                EditorScreen(viewModel, EditorTextSize.NORMAL, null, onNavigateBack, {}, {}, { _, _ -> }, {}, markdownEngine = engine)
            }
        }
    }

    private fun clickBackAndAwaitExit(exited: () -> Boolean) {
        val back = InstrumentationRegistry.getInstrumentation().targetContext.getString(R.string.editor_nav_back)
        composeRule.onNodeWithContentDescription(back).performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) { exited() }
    }

    /** Hardware-style key events delivered back to back, without a frame in between, as adb does. */
    @OptIn(ExperimentalTestApi::class)
    @Test
    fun keyEventBurstWithoutFramesReachesStorageVerbatimOnImmediateExit() {
        val repo = InMemoryEditorNotesRepository()
        val viewModel = createViewModel("burst", isNewDraft = true, repo = repo)
        var exited = false
        setEditor(viewModel) { exited = true }
        val field = composeRule.onNodeWithTag(EDITOR_BODY_FIELD_TAG)
        field.performClick()
        val typed = "1234567890abcdefghij0987654321klmnopqrst5555566666"
        field.performKeyInput {
            for (char in typed) {
                val keyCode = if (char.isDigit()) {
                    KeyEvent.KEYCODE_0 + (char - '0')
                } else {
                    KeyEvent.KEYCODE_A + (char - 'a')
                }
                pressKey(Key(keyCode))
            }
        }
        clickBackAndAwaitExit { exited }
        assertEquals(typed, runBlocking { repo.getNote("burst") }?.bodyMarkdown)
    }

    /**
     * Enter in a list rewrites the proposed value (continuation marker). Keys that arrive before
     * the next frame are applied by the text field to its pre-rewrite buffer; they must be
     * rebased onto the rewritten text instead of discarding either the keys or the marker.
     */
    @Test
    fun hardwareKeysArrivingBeforeTheFrameAfterListContinuationAreNotLost() {
        assertListBurstSurvives("enter-keys") { host, item ->
            for (char in "$item\n") {
                val keyCode = when {
                    char == '\n' -> KeyEvent.KEYCODE_ENTER
                    char == ' ' -> KeyEvent.KEYCODE_SPACE
                    char.isDigit() -> KeyEvent.KEYCODE_0 + (char - '0')
                    else -> KeyEvent.KEYCODE_A + (char - 'a')
                }
                host.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
                host.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
            }
        }
    }

    @Test
    fun imeCommitsArrivingBeforeTheFrameAfterListContinuationAreNotLost() {
        assertListBurstSurvives("enter-ime") { host, item ->
            val connection = requireNotNull(host.onCreateInputConnection(EditorInfo()))
            for (char in "$item\n") assertTrue(connection.commitText(char.toString(), 1))
        }
    }

    /** Types every item and its Enter on the UI thread without letting a frame run in between. */
    private fun assertListBurstSurvives(noteId: String, type: (View, String) -> Unit) {
        val repo = InMemoryEditorNotesRepository()
        val viewModel = createViewModel(noteId, isNewDraft = true, repo = repo)
        lateinit var host: View
        var exited = false
        composeRule.setContent {
            host = LocalView.current
            MaterialTheme {
                EditorScreen(viewModel, EditorTextSize.NORMAL, null, { exited = true }, {}, {}, { _, _ -> }, {}, markdownEngine = engine)
            }
        }
        val field = composeRule.onNodeWithTag(EDITOR_BODY_FIELD_TAG)
        field.performClick()
        field.performTextInput("- [ ] ")
        val items = listOf("send door9", "buy milk3", "call bob7")
        composeRule.runOnUiThread { items.forEach { type(host, it) } }
        val expected = "- [ ] send door9\n- [ ] buy milk3\n- [ ] call bob7\n- [ ] "
        composeRule.runOnIdle { assertEquals(expected, viewModel.uiState.value.bodyMarkdown) }
        clickBackAndAwaitExit { exited }
        assertEquals(expected, runBlocking { repo.getNote(noteId) }?.bodyMarkdown)
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun chunkedInputThenImmediateBackPersistsEveryCharacter() {
        val repo = InMemoryEditorNotesRepository()
        val viewModel = createViewModel("chunks", isNewDraft = true, repo = repo)
        var exited = false
        setEditor(viewModel) { exited = true }
        val field = composeRule.onNodeWithTag(EDITOR_BODY_FIELD_TAG)
        var expected = ""
        repeat(25) { index ->
            val chunk = "${index}x${index * 37 % 101} "
            field.performTextInput(chunk)
            expected += chunk
        }
        clickBackAndAwaitExit { exited }
        assertEquals(expected, runBlocking { repo.getNote("chunks") }?.bodyMarkdown)
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun typingWhileSaveIsInFlightIsPersistedOnExit() {
        val gate = CompletableDeferred<Unit>()
        val inner = InMemoryEditorNotesRepository()
        val repo = object : NotesRepository by inner {
            override suspend fun saveNoteContent(
                noteId: String,
                title: String,
                bodyMarkdown: String,
                allowCreate: Boolean,
                initialFolderId: String?,
                initialFavorite: Boolean,
            ): SaveContentResult {
                gate.await()
                return inner.saveNoteContent(noteId, title, bodyMarkdown, allowCreate, initialFolderId, initialFavorite)
            }
        }
        val viewModel = createViewModel("inflight", isNewDraft = true, repo = repo)
        var exited = false
        setEditor(viewModel) { exited = true }
        val field = composeRule.onNodeWithTag(EDITOR_BODY_FIELD_TAG)
        field.performTextInput("2026 ")
        composeRule.waitUntil(timeoutMillis = 5_000L) { viewModel.uiState.value.saveStatus == SaveStatus.SAVING }
        field.performTextInput("0123456789")
        field.performTextInput(" fin")
        val back = InstrumentationRegistry.getInstrumentation().targetContext.getString(R.string.editor_nav_back)
        composeRule.onNodeWithContentDescription(back).performClick()
        composeRule.waitForIdle()
        assertFalse(exited)
        gate.complete(Unit)
        composeRule.waitUntil(timeoutMillis = 5_000L) { exited }
        assertEquals("2026 0123456789 fin", runBlocking { inner.getNote("inflight") }?.bodyMarkdown)
    }

    private fun createViewModel(
        noteId: String,
        isNewDraft: Boolean,
        repo: NotesRepository,
    ): EditorViewModel {
        val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        return EditorViewModel(
            noteId = noteId,
            isNewDraft = isNewDraft,
            initialFolderId = null,
            initialFavorite = false,
            notesRepository = repo,
            reminderService = NoOpReminderService(),
            markdownEngine = engine,
            clock = FixedComposeClock(10_000L),
            applicationScope = appScope,
            autosaveDebounceMs = 300L,
            periodicFlushMs = 2000L,
        )
    }
}

private class FixedComposeClock(private var now: Long) : FolioClock {
    override fun nowEpochMillis(): Long = now
    override fun zoneId(): ZoneId = ZoneOffset.UTC
}

private class InMemoryEditorNotesRepository(
    initialNotes: List<Note> = emptyList(),
) : NotesRepository {
    override fun observeLibraryCounts() = kotlinx.coroutines.flow.flowOf(dev.folio.notes.core.model.LibraryCounts())

    private val notesFlow = MutableStateFlow(initialNotes.associateBy { it.id })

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
            contentUpdatedAtEpochMillis = existing.contentUpdatedAtEpochMillis + 1L,
        )
        notesFlow.value = notesFlow.value + (noteId to updated)
        return SaveContentResult.Saved(updated)
    }

    override suspend fun discardEmptyNewDraft(noteId: String): Boolean {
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

private class NoOpReminderService : ReminderService {
    private val availability = MutableStateFlow(NotificationAvailability.AVAILABLE)

    override fun observeReminder(noteId: String): Flow<Reminder?> = flowOf(null)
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
