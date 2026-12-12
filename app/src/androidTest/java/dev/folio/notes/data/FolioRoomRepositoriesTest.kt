package dev.folio.notes.data

import dev.folio.notes.feature.library.data.RoomNotesRepository
import dev.folio.notes.feature.folders.data.RoomFoldersRepository
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.folio.notes.core.contracts.FolderActionResult
import dev.folio.notes.core.contracts.MarkdownEngine
import dev.folio.notes.core.contracts.SaveContentResult
import dev.folio.notes.core.model.ActiveFormattingState
import dev.folio.notes.core.model.FolioClock
import dev.folio.notes.core.model.MarkdownBlockType
import dev.folio.notes.core.model.MarkdownDocumentLayout
import dev.folio.notes.core.model.MarkdownEditResult
import dev.folio.notes.core.model.MarkdownInlineStyle
import dev.folio.notes.core.model.MarkdownPreview
import dev.folio.notes.core.model.NoteScope
import dev.folio.notes.core.model.ReminderDeliveryState
import dev.folio.notes.core.model.ReminderScheduleState
import dev.folio.notes.core.model.TaskSummary
import dev.folio.notes.core.model.TextSelectionRange
import dev.folio.notes.data.db.FolioDatabase
import dev.folio.notes.data.db.ReminderEntity
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.ZoneId
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
class FolioRoomRepositoriesTest {

    private lateinit var database: FolioDatabase
    private lateinit var clock: MutableClock
    private lateinit var cancelledArtifacts: MutableList<Pair<String, Long>>
    private lateinit var notesRepository: RoomNotesRepository
    private lateinit var foldersRepository: RoomFoldersRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, FolioDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        clock = MutableClock(1_000L)
        cancelledArtifacts = mutableListOf()
        notesRepository = RoomNotesRepository(
            database = database,
            markdownEngine = TestMarkdownEngine,
            clock = clock,
            onCancelReminderArtifacts = { noteId, version ->
                cancelledArtifacts += noteId to version
            },
        )
        foldersRepository = RoomFoldersRepository(
            database = database,
            clock = clock,
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun crudPreservesVerbatimBodyMarkdownAndSaveNoteContentPreservesMetadata() = runTest {
        val folder = (foldersRepository.createFolder("Trabajo") as FolderActionResult.Success).folder
        val rawBody = "  **Negrita**  \r\n- [x] Hecho\n- [ ] Pendiente   \n\n> Cita  "

        val created = notesRepository.createNote(
            id = "n1",
            title = "Inicial",
            bodyMarkdown = rawBody,
            folderId = folder.id,
            isFavorite = true,
        )
        assertEquals(rawBody, created.bodyMarkdown)

        notesRepository.setPinned("n1", true)
        notesRepository.setArchived("n1", true)
        assertEquals(1_000L, notesRepository.getNote("n1")!!.contentUpdatedAtEpochMillis)

        // Updating content must NOT overwrite pin, favorite, folder, or archive metadata.
        clock.now = 5_000L
        val updatedBody = "  Cuerpo   **exacto**\n- [x] Uno\n- [x] Dos"
        val saveResult = notesRepository.saveNoteContent(
            noteId = "n1",
            title = "Título actualizado",
            bodyMarkdown = updatedBody,
            allowCreate = false,
        )
        assertTrue(saveResult is SaveContentResult.Saved)
        val saved = (saveResult as SaveContentResult.Saved).note
        assertEquals("Título actualizado", saved.title)
        assertEquals(updatedBody, saved.bodyMarkdown)
        assertEquals(5_000L, saved.contentUpdatedAtEpochMillis)
        assertTrue(saved.isPinned)
        assertTrue(saved.isFavorite)
        assertEquals(folder.id, saved.folderId)
        assertTrue(saved.isArchived)
        assertFalse(saved.isTrashed)

        val archivedSummary = notesRepository.observeNotes(NoteScope.Archive).first().single()
        assertEquals(2, archivedSummary.completedTasks)
        assertEquals(2, archivedSummary.totalTasks)
        assertEquals("Trabajo", archivedSummary.folderName)
    }

    @Test
    fun pendingContentAnalysisDoesNotBlockPermanentDeletionOrResurrectTheNote() = runBlocking {
        notesRepository.createNote(id = "editing", title = "Original", bodyMarkdown = "Initial text")
        val analysisEntered = CompletableDeferred<Unit>()
        val resumeAnalysis = CountDownLatch(1)
        val pausedEngine = object : MarkdownEngine by TestMarkdownEngine {
            override fun extractPreview(markdown: String): MarkdownPreview {
                analysisEntered.complete(Unit)
                check(resumeAnalysis.await(15, TimeUnit.SECONDS))
                return TestMarkdownEngine.extractPreview(markdown)
            }
        }
        val editor = RoomNotesRepository(database, pausedEngine, clock)
        val pendingSave = async {
            editor.saveNoteContent("editing", "Updated", "New content", allowCreate = false)
        }
        try {
            withTimeout(10_000) {
                analysisEntered.await()
                notesRepository.deletePermanently("editing")
            }
        } finally {
            resumeAnalysis.countDown()
        }
        assertEquals(SaveContentResult.NoteNotFound, pendingSave.await())
        assertNull(notesRepository.getNote("editing"))
    }

    @Test
    fun emptyNewDraftIgnoredAndDiscardEmptyNewDraftRespectsContentAndReminder() = runTest {
        val ignored = notesRepository.saveNoteContent(
            noteId = "draft-1",
            title = "   ",
            bodyMarkdown = "\n  ",
            allowCreate = true,
        )
        assertEquals(SaveContentResult.IgnoredEmptyNewDraft, ignored)
        assertNull(notesRepository.getNote("draft-1"))

        val notFound = notesRepository.saveNoteContent(
            noteId = "draft-missing",
            title = "Algo",
            bodyMarkdown = "Cuerpo",
            allowCreate = false,
        )
        assertEquals(SaveContentResult.NoteNotFound, notFound)

        // Create provisional draft, then empty it -> discardEmptyNewDraft deletes it.
        notesRepository.saveNoteContent("draft-2", "Temp", "", allowCreate = true)
        notesRepository.saveNoteContent("draft-2", " ", "  ", allowCreate = false)
        assertTrue(notesRepository.discardEmptyNewDraft("draft-2"))
        assertNull(notesRepository.getNote("draft-2"))

        // If draft has content, discardEmptyNewDraft returns false and keeps it.
        notesRepository.saveNoteContent("draft-3", "Con texto", "", allowCreate = true)
        assertFalse(notesRepository.discardEmptyNewDraft("draft-3"))
        assertNotNull(notesRepository.getNote("draft-3"))

        // If draft is blank but has a reminder, discardEmptyNewDraft must NOT delete it.
        notesRepository.saveNoteContent("draft-4", "Temp", "", allowCreate = true)
        database.reminderDao().upsertReminder(
            ReminderEntity(
                noteId = "draft-4",
                triggerAtEpochMillis = 99_000L,
                createdZoneId = "UTC",
                scheduleVersion = 1L,
                deliveryState = ReminderDeliveryState.PENDING,
                scheduleState = ReminderScheduleState.SCHEDULED,
            ),
        )
        notesRepository.saveNoteContent("draft-4", "", "", allowCreate = false)
        assertFalse(notesRepository.discardEmptyNewDraft("draft-4"))
        assertNotNull(notesRepository.getNote("draft-4"))
    }

    @Test
    fun orderingForAllArchiveTrashAndRemindersScopes() = runTest {
        clock.now = 1_000L
        notesRepository.createNote(id = "b", title = "B", bodyMarkdown = "x")
        notesRepository.createNote(id = "a", title = "A", bodyMarkdown = "x")
        clock.now = 2_000L
        notesRepository.createNote(id = "c", title = "C", bodyMarkdown = "x")
        clock.now = 1_500L
        notesRepository.createNote(id = "p1", title = "P1", bodyMarkdown = "x")
        notesRepository.setPinned("p1", true)
        clock.now = 3_000L
        notesRepository.createNote(id = "p2", title = "P2", bodyMarkdown = "x")
        notesRepository.setPinned("p2", true)

        // Organization actions must not change contentUpdatedAtEpochMillis.
        clock.now = 9_999L
        notesRepository.setFavorite("a", true)
        assertEquals(1_000L, notesRepository.getNote("a")!!.contentUpdatedAtEpochMillis)

        // All scope: pinned DESC, contentUpdatedAt DESC, id ASC.
        val allIds = notesRepository.observeNotes(NoteScope.All).first().map { it.id }
        assertEquals(listOf("p2", "p1", "c", "a", "b"), allIds)

        // Archive scope: pinned DESC, contentUpdatedAt DESC, id ASC.
        notesRepository.setArchived("a", true)
        notesRepository.setArchived("p1", true)
        val archiveIds = notesRepository.observeNotes(NoteScope.Archive).first().map { it.id }
        assertEquals(listOf("p1", "a"), archiveIds)

        // Trash scope: trashedAt DESC, id ASC.
        clock.now = 10_000L
        notesRepository.moveToTrash("b")
        clock.now = 12_000L
        notesRepository.moveToTrash("c")
        val trashIds = notesRepository.observeNotes(NoteScope.Trash).first().map { it.id }
        assertEquals(listOf("c", "b"), trashIds)

        // Reminders scope: active non-archived non-trashed notes with reminders, triggerAt ASC, id ASC.
        notesRepository.createNote(id = "r-late", title = "Late", bodyMarkdown = "x")
        notesRepository.createNote(id = "r-early-b", title = "EarlyB", bodyMarkdown = "x")
        notesRepository.createNote(id = "r-early-a", title = "EarlyA", bodyMarkdown = "x")
        database.reminderDao().upsertReminder(
            ReminderEntity("r-late", 50_000L, "UTC", 1L, ReminderDeliveryState.PENDING, ReminderScheduleState.SCHEDULED),
        )
        database.reminderDao().upsertReminder(
            ReminderEntity("r-early-b", 20_000L, "UTC", 1L, ReminderDeliveryState.PENDING, ReminderScheduleState.SCHEDULED),
        )
        database.reminderDao().upsertReminder(
            ReminderEntity("r-early-a", 20_000L, "UTC", 1L, ReminderDeliveryState.PENDING, ReminderScheduleState.SCHEDULED),
        )
        // Archived note with reminder should NOT appear in active Reminders scope.
        database.reminderDao().upsertReminder(
            ReminderEntity("a", 10_000L, "UTC", 1L, ReminderDeliveryState.PENDING, ReminderScheduleState.SCHEDULED),
        )
        val reminderIds = notesRepository.observeNotes(NoteScope.Reminders).first().map { it.id }
        assertEquals(listOf("r-early-a", "r-early-b", "r-late"), reminderIds)
    }

    @Test
    fun searchSupportsAccentInsensitiveLiteralWildcardsAndStrictScoping() = runTest {
        val folderA = (foldersRepository.createFolder("Carpeta A") as FolderActionResult.Success).folder
        val folderB = (foldersRepository.createFolder("Carpeta B") as FolderActionResult.Success).folder

        notesRepository.createNote("n-accent", "Reunión anual", "Notas de equipo", folderId = folderA.id)
        notesRepository.createNote("n-percent", "Oferta 100% real", "Ahorro_total", folderId = folderA.id)
        notesRepository.createNote("n-plain", "Oferta 100X real", "AhorroXtotal", folderId = folderA.id)
        notesRepository.createNote("n-other-folder", "Reunión secreta", "En carpeta B", folderId = folderB.id)
        notesRepository.createNote("n-archived", "Reunión archivada", "Vieja")
        notesRepository.setArchived("n-archived", true)
        notesRepository.createNote("n-trashed", "Reunión borrada", "Papelera")
        notesRepository.moveToTrash("n-trashed")

        // Accent-insensitive search strictly scoped to All (excludes archived & trashed).
        val allReunion = notesRepository.observeNotes(NoteScope.All, "reunion").first().map { it.id }.toSet()
        assertEquals(setOf("n-accent", "n-other-folder"), allReunion)

        foldersRepository.renameFolder(folderA.id, "Árbol_50%")
        val folderMatches = notesRepository.observeNotes(NoteScope.All, "rbol_50%").first()
        assertEquals(setOf("n-accent", "n-percent", "n-plain"), folderMatches.map { it.id }.toSet())

        // Strictly scoped to Folder A (excludes Folder B).
        val folderAReunion = notesRepository.observeNotes(NoteScope.Folder(folderA.id), "reunion").first().map { it.id }
        assertEquals(listOf("n-accent"), folderAReunion)

        // Strictly scoped to Archive & Trash.
        assertEquals(listOf("n-archived"), notesRepository.observeNotes(NoteScope.Archive, "reunion").first().map { it.id })
        assertEquals(listOf("n-trashed"), notesRepository.observeNotes(NoteScope.Trash, "reunion").first().map { it.id })

        // Literal '%' and '_' must NOT act as SQL wildcards.
        assertEquals(listOf("n-percent"), notesRepository.observeNotes(NoteScope.All, "100%").first().map { it.id })
        assertEquals(listOf("n-percent"), notesRepository.observeNotes(NoteScope.All, "ahorro_total").first().map { it.id })
    }

    @Test
    fun folderDuplicatesRejectedCountsActiveOnlyAndDeleteFolderUnfilesAllNotes() = runTest {
        assertEquals(FolderActionResult.EmptyName, foldersRepository.createFolder("   "))
        val fWork = (foldersRepository.createFolder("  Trabajo  ") as FolderActionResult.Success).folder
        assertEquals("Trabajo", fWork.name)
        assertEquals("trabajo", fWork.normalizedKey)

        // Duplicate rejected case-insensitively and ignoring outer spaces.
        assertEquals(FolderActionResult.DuplicateName, foldersRepository.createFolder("TRABAJO"))
        val fPersonal = (foldersRepository.createFolder("Personal") as FolderActionResult.Success).folder
        assertEquals(
            FolderActionResult.DuplicateName,
            foldersRepository.renameFolder(fPersonal.id, " trabajo "),
        )
        assertEquals(
            FolderActionResult.EmptyName,
            foldersRepository.renameFolder(fPersonal.id, "  "),
        )
        assertEquals(
            FolderActionResult.NotFound,
            foldersRepository.renameFolder("missing-id", "Nuevo"),
        )

        // Create active, archived, and trashed notes in fWork.
        notesRepository.createNote("active-1", "Activa", "x", folderId = fWork.id)
        notesRepository.createNote("archived-1", "Archivada", "x", folderId = fWork.id)
        notesRepository.setArchived("archived-1", true)
        notesRepository.createNote("trashed-1", "Papelera", "x", folderId = fWork.id)
        notesRepository.moveToTrash("trashed-1")

        // Folders ordered by normalizedKey ASC with active-only counts.
        val counts = foldersRepository.observeFoldersWithCounts().first()
        assertEquals(listOf("personal", "trabajo"), counts.map { it.folder.normalizedKey })
        assertEquals(0, counts[0].activeNoteCount)
        assertEquals(1, counts[1].activeNoteCount)

        // Deleting folder unfiles active, archived, AND trashed notes atomically.
        foldersRepository.deleteFolder(fWork.id)
        assertNull(foldersRepository.getFolder(fWork.id))
        assertNull(notesRepository.getNote("active-1")!!.folderId)
        assertNull(notesRepository.getNote("archived-1")!!.folderId)
        assertNull(notesRepository.getNote("trashed-1")!!.folderId)
        assertEquals(listOf("active-1"), notesRepository.observeNotes(NoteScope.Unfiled).first().map { it.id })
    }

    @Test
    fun trashRestoreAndDeletePermanentlyHandleRemindersAndArchiveMemory() = runTest {
        notesRepository.createNote("n-arch", "Archivada", "Contenido")
        notesRepository.setArchived("n-arch", true)
        database.reminderDao().upsertReminder(
            ReminderEntity("n-arch", 50_000L, "UTC", 3L, ReminderDeliveryState.PENDING, ReminderScheduleState.SCHEDULED),
        )

        clock.now = 7_000L
        val trashResult = notesRepository.moveToTrash("n-arch")
        assertTrue(trashResult.trashed)
        assertTrue(trashResult.hadReminder)
        assertTrue(trashResult.wasArchived)
        assertEquals(listOf("n-arch" to 3L), cancelledArtifacts)
        assertNull(database.reminderDao().getReminderByNoteId("n-arch"))

        val trashed = notesRepository.getNote("n-arch")!!
        assertTrue(trashed.isTrashed)
        assertFalse(trashed.isArchived)
        assertTrue(trashed.wasArchivedBeforeTrash)
        assertEquals(7_000L, trashed.trashedAtEpochMillis)

        // Restore returns note to Archive and does NOT restore cancelled reminder.
        notesRepository.restoreFromTrash("n-arch")
        val restored = notesRepository.getNote("n-arch")!!
        assertFalse(restored.isTrashed)
        assertTrue(restored.isArchived)
        assertFalse(restored.wasArchivedBeforeTrash)
        assertNull(restored.trashedAtEpochMillis)
        assertNull(database.reminderDao().getReminderByNoteId("n-arch"))

        // Permanent delete removes note and reminder and invokes artifact cancellation.
        notesRepository.createNote("n-del", "Borrar", "Contenido")
        database.reminderDao().upsertReminder(
            ReminderEntity("n-del", 80_000L, "UTC", 5L, ReminderDeliveryState.PENDING, ReminderScheduleState.SCHEDULED),
        )
        notesRepository.deletePermanently("n-del")
        assertNull(notesRepository.getNote("n-del"))
        assertNull(database.reminderDao().getReminderByNoteId("n-del"))
        assertTrue(cancelledArtifacts.contains("n-del" to 5L))
    }

    private class MutableClock(var now: Long) : FolioClock {
        override fun nowEpochMillis(): Long = now
        override fun zoneId(): ZoneId = ZoneId.of("UTC")
    }

    private object TestMarkdownEngine : MarkdownEngine {
        override fun extractPreview(markdown: String): MarkdownPreview {
            val lines = markdown.lines()
            var completed = 0
            var total = 0
            for (line in lines) {
                val trimmed = line.trimStart()
                if (trimmed.startsWith("- [x] ") || trimmed.startsWith("- [X] ")) {
                    completed++
                    total++
                } else if (trimmed.startsWith("- [ ] ")) {
                    total++
                }
            }
            val cleaned = markdown.replace("**", "").replace("> ", "")
            return MarkdownPreview(
                visibleText = cleaned,
                searchText = cleaned,
                taskSummary = TaskSummary(completed = completed, total = total),
            )
        }

        override fun analyze(markdown: String): MarkdownDocumentLayout =
            MarkdownDocumentLayout(emptyList(), emptyList(), TaskSummary())

        override fun activeFormattingAt(markdown: String, selection: TextSelectionRange, layout: MarkdownDocumentLayout): ActiveFormattingState =
            ActiveFormattingState()

        override fun toggleInlineStyle(
            markdown: String,
            selection: TextSelectionRange,
            style: MarkdownInlineStyle,
        ): MarkdownEditResult = MarkdownEditResult(markdown, selection)

        override fun setBlockType(
            markdown: String,
            selection: TextSelectionRange,
            targetType: MarkdownBlockType,
        ): MarkdownEditResult = MarkdownEditResult(markdown, selection)

        override fun toggleTaskCheckbox(markdown: String, lineIndex: Int): MarkdownEditResult =
            MarkdownEditResult(markdown, TextSelectionRange(0, 0))

        override fun handleEnter(markdown: String, selection: TextSelectionRange): MarkdownEditResult? = null
        override fun handleBackspace(markdown: String, selection: TextSelectionRange): MarkdownEditResult? = null
        override fun removeUnusedEmptyTokens(markdown: String, emptyTokenRanges: List<IntRange>): String = markdown
    }
}
