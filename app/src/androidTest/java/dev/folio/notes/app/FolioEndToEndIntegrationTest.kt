package dev.folio.notes.app

import android.Manifest
import android.os.Build
import androidx.activity.BackEventCompat
import android.content.Context
import android.os.Bundle
import android.os.Parcel
import android.os.ParcelFileDescriptor
import androidx.test.platform.app.InstrumentationRegistry
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.text.TextRange
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.folio.notes.R
import dev.folio.notes.core.model.AppearanceSettings
import dev.folio.notes.core.model.ContentDensity
import dev.folio.notes.core.model.EditorTextSize
import dev.folio.notes.core.model.LibraryLayoutMode
import dev.folio.notes.core.model.ManualPalette
import dev.folio.notes.core.model.NoteScope
import dev.folio.notes.core.model.ThemeMode
import dev.folio.notes.feature.library.data.RoomNotesRepository
import dev.folio.notes.data.db.FolioDatabase
import dev.folio.notes.feature.editor.domain.DefaultMarkdownEngine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.rules.TestRule
import org.junit.runners.model.Statement
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.system.measureTimeMillis

@RunWith(AndroidJUnit4::class)
class FolioEndToEndIntegrationTest {

    /**
     * Grants notification permission before the activity starts. Otherwise the onboarding system
     * dialog covers the first test after installation and the result depends on class order.
     */
    @get:Rule(order = 0)
    val notificationPermission = TestRule { base, _ ->
        object : Statement() {
            override fun evaluate() {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    InstrumentationRegistry.getInstrumentation().uiAutomation.grantRuntimePermission(
                        InstrumentationRegistry.getInstrumentation().targetContext.packageName,
                        Manifest.permission.POST_NOTIFICATIONS,
                    )
                }
                base.evaluate()
            }
        }
    }

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<MainActivity>()

    private lateinit var context: Context
    private lateinit var container: AppContainer

    @Before
    fun resetAppState() {
        context = ApplicationProvider.getApplicationContext()
        container = (context.applicationContext as FolioApplication).container
        container.database.clearAllTables()
        runBlocking {
            container.appearanceStore.resetAppearance()
        }
        composeRule.waitForIdle()
    }

    @Test
    fun ca02_ca03_emptyStart_threeEmptyDrafts_andUntitledNoteDerivedTitle() {
        // CA02: Clean empty library without permission prompt
        composeRule.onNodeWithText(context.getString(R.string.empty_all_title))
            .assertIsDisplayed()

        // CA03: Open and close 3 empty drafts
        repeat(3) {
            composeRule.onNodeWithContentDescription(context.getString(R.string.fab_new_note))
                .performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithContentDescription(context.getString(R.string.editor_nav_back))
                .performClick()
            composeRule.waitForIdle()
        }

        // Still empty
        val countAfterEmptyDrafts = runBlocking {
            container.notesRepository.observeNotes(NoteScope.All).first().size
        }
        assertEquals(0, countAfterEmptyDrafts)

        // Create untitled note with 2 lines
        composeRule.onNodeWithContentDescription(context.getString(R.string.fab_new_note))
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("editor_body_field")
            .performTextInput("Primera línea visible\nSegunda línea de detalle")
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription(context.getString(R.string.editor_nav_back))
            .performClick()
        composeRule.waitForIdle()

        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithText("Primera línea visible").fetchSemanticsNodes().isNotEmpty()
        }

        val summaries = runBlocking { container.notesRepository.observeNotes(NoteScope.All).first() }
        assertEquals(1, summaries.size)
        val (derivedTitle, remainingBody) = summaries.single().displayTitleAndPreview()
        assertEquals("Primera línea visible", derivedTitle)
        assertEquals("Segunda línea de detalle", remainingBody)
    }

    @Test
    fun predictiveBackPreviewMovesThenRestoresEditorAndOnlyCommitsOnCompletion() {
        composeRule.onNodeWithContentDescription(context.getString(R.string.fab_new_note)).performClick()
        val body = composeRule.onNodeWithTag("editor_body_field")
        body.performTextInput("Keep this draft")
        val toolbarBack = composeRule.onNodeWithContentDescription(context.getString(R.string.editor_nav_back))
        val original = toolbarBack.fetchSemanticsNode().boundsInRoot
        val dispatcher = composeRule.activity.onBackPressedDispatcher
        fun backEvent(progress: Float) = BackEventCompat(1f, 200f, progress, BackEventCompat.EDGE_LEFT)

        composeRule.runOnIdle { dispatcher.dispatchOnBackStarted(backEvent(0f)) }
        composeRule.runOnIdle { dispatcher.dispatchOnBackProgressed(backEvent(0.75f)) }
        composeRule.waitUntil(5_000) { toolbarBack.fetchSemanticsNode().boundsInRoot.left > original.left + 1f }
        composeRule.runOnIdle { dispatcher.dispatchOnBackCancelled() }
        composeRule.waitUntil(5_000) { toolbarBack.fetchSemanticsNode().boundsInRoot == original }
        composeRule.onNodeWithText("Keep this draft").assertIsDisplayed()

        composeRule.runOnIdle { dispatcher.dispatchOnBackStarted(backEvent(0f)) }
        composeRule.runOnIdle { dispatcher.dispatchOnBackProgressed(backEvent(1f)) }
        composeRule.runOnIdle { dispatcher.onBackPressed() }
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithContentDescription(context.getString(R.string.fab_new_note))
                .fetchSemanticsNodes().isNotEmpty()
        }
        val note = runBlocking {
            val id = container.notesRepository.observeNotes(NoteScope.All).first().single().id
            container.notesRepository.getNote(id)
        }
        assertEquals("Keep this draft", note?.bodyMarkdown)
    }

    @Test
    fun rapidHardwareTypingPersistsEveryCharacter() {
        val expected = "GestureProof".repeat(6)
        composeRule.onNodeWithContentDescription(context.getString(R.string.fab_new_note)).performClick()
        composeRule.onNodeWithTag("editor_body_field").performClick()
        composeRule.waitForIdle()

        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        repeat(3) {
            // Android shell input sends individual key events through the actual input connection.
            val descriptor = automation.executeShellCommand("input text GestureProofGestureProof")
            ParcelFileDescriptor.AutoCloseInputStream(descriptor).use { it.readBytes() }
        }

        composeRule.onNodeWithContentDescription(context.getString(R.string.editor_nav_back)).performClick()
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithContentDescription(context.getString(R.string.fab_new_note))
                .fetchSemanticsNodes().isNotEmpty()
        }
        val stored = runBlocking {
            val noteId = container.notesRepository.observeNotes(NoteScope.All).first().single().id
            container.notesRepository.getNote(noteId)
        }
        assertEquals(expected, stored?.bodyMarkdown)
    }

    @Test
    fun ca06_ca07_universidadEndToEndFlow_preservesMarkdownAndTaskProgress() {
        runBlocking {
            container.foldersRepository.createFolder("Universidad")
        }
        composeRule.waitForIdle()

        // Open drawer -> Universidad
        composeRule.onNodeWithContentDescription(context.getString(R.string.cd_open_menu))
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Universidad").performClick()
        composeRule.waitForIdle()

        // Create note inside Universidad
        composeRule.onNodeWithContentDescription(context.getString(R.string.fab_new_note))
            .performClick()
        composeRule.waitForIdle()

        val referenceBody = """
            ## Antes de salir
            - [ ] Revisar el **informe**
            - [ ] Subir el PDF
            > Llevar el adaptador
        """.trimIndent()

        composeRule.onNodeWithTag("editor_body_field").performTextInput("Entrega del viernes\n$referenceBody")
        composeRule.waitForIdle()

        // Toggle first checkbox
        composeRule.onNodeWithTag("editor_checkbox_2").performClick()
        composeRule.waitForIdle()

        // Exit to Library
        composeRule.onNodeWithContentDescription(context.getString(R.string.editor_nav_back))
            .performClick()
        composeRule.waitForIdle()

        // Verify card shows title, clean text, and context.getString(R.string.note_tasks_progress, 1, 2)
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithContentDescription(context.getString(R.string.fab_new_note))
                .fetchSemanticsNodes().isNotEmpty()
        }

        // Verify stored Markdown in Room is intact and only first checkbox changed
        val notes = runBlocking { container.notesRepository.observeNotes(NoteScope.All).first() }
        assertEquals(1, notes.size)
        val stored = runBlocking { container.notesRepository.getNote(notes.single().id) }
        assertNotNull(stored)
        assertTrue(stored!!.bodyMarkdown.contains("- [x] Revisar el **informe**"))
        assertTrue(stored.bodyMarkdown.contains("- [ ] Subir el PDF"))
        assertTrue(stored.bodyMarkdown.contains("> Llevar el adaptador"))
        assertEquals(1, notes.single().completedTasks)
        assertEquals(2, notes.single().totalTasks)
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithText(context.getString(R.string.note_tasks_progress, 1, 2)).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Entrega del viernes").assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.note_tasks_progress, 1, 2)).assertIsDisplayed()
    }

    @Test
    fun ca14_ca15_gridListSwitch_andSettingsPersistence() {
        runBlocking {
            for (i in 1..40) {
                container.notesRepository.createNote(
                    id = "note-$i",
                    title = "Nota $i",
                    bodyMarkdown = "Cuerpo de prueba número $i",
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithText("Nota 40").fetchSemanticsNodes().isNotEmpty()
        }

        // Switch from Grid to List via MD3E connected toggle button
        composeRule.onNodeWithContentDescription(context.getString(R.string.cd_view_list))
            .performClick()
        composeRule.waitForIdle()
        assertEquals(LibraryLayoutMode.LIST, container.appearanceStore.settings.value.layoutMode)

        // Navigate to Settings and exercise Theme, Palette, Density, Text Size
        composeRule.onNodeWithContentDescription(context.getString(R.string.cd_open_menu))
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText(context.getString(R.string.drawer_settings)).performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText(context.getString(R.string.settings_theme_label)).performScrollTo().performClick()
        composeRule.onNodeWithText(context.getString(R.string.settings_theme_dark))
            .performScrollTo()
            .performClick()
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            composeRule.onNodeWithText(context.getString(R.string.settings_dynamic_color_title))
                .performScrollTo()
                .performClick()
            composeRule.waitUntil(5_000L) { !container.appearanceStore.settings.value.useDynamicColor }
        }
        composeRule.onNodeWithText(context.getString(R.string.settings_palette_label)).performScrollTo().performClick()
        composeRule.onNodeWithText(context.getString(R.string.palette_amber))
            .performScrollTo()
            .performClick()
        composeRule.onNodeWithText(context.getString(R.string.settings_density_label)).performScrollTo().performClick()
        composeRule.onNodeWithText(context.getString(R.string.density_compact))
            .performScrollTo()
            .performClick()
        composeRule.onNodeWithText(context.getString(R.string.settings_editor_text_size_label)).performScrollTo().performClick()
        composeRule.onNodeWithText(context.getString(R.string.editor_text_large))
            .performScrollTo()
            .performClick()
        composeRule.waitUntil(5_000L) {
            container.appearanceStore.settings.value.editorTextSize == EditorTextSize.LARGE
        }

        val updated = container.appearanceStore.settings.value
        assertEquals(ThemeMode.DARK, updated.themeMode)
        assertEquals(ManualPalette.AMBER, updated.manualPalette)
        assertEquals(ContentDensity.COMPACT, updated.density)
        assertEquals(EditorTextSize.LARGE, updated.editorTextSize)
    }

    @Test
    fun manuallyScrollingTheFocusedEditorKeepsTheReadingPosition() {
        val title = "Scroll regression"
        val source = (1..300).joinToString("\n") { "- [ ] Task $it" }
        runBlocking { container.notesRepository.createNote("scroll-note", title, source) }
        composeRule.waitUntil(10_000) { composeRule.onAllNodesWithText(title).fetchSemanticsNodes().isNotEmpty() }
        composeRule.onNodeWithText(title).performClick()
        val body = composeRule.onNodeWithTag("editor_body_field")
        body.performTextInputSelection(TextRange.Zero)
        body.performTextInput("A")
        composeRule.waitForIdle()
        val scroll = composeRule.onNodeWithTag("editor_scroll")
        val before = scroll.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value()
        scroll.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 1600f) }
        composeRule.waitForIdle()
        val after = scroll.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value()
        assertTrue("Manual scroll moved from $before to $after", after - before > 800f)
    }

    @Test
    fun longDocumentsOpenAcceptInputAndSaveThroughTheEditor() {
        val paragraph = "## Weekend\nPlan the walking route and check the weather.\n- [ ] Pack a jacket.\n"
        for (length in listOf(1_000, 20_000, 100_000, 500_000)) {
            val title = "Document $length"
            val id = "editor-perf-$length"
            val source = paragraph.repeat(length / paragraph.length + 1).take(length)
            runBlocking { container.notesRepository.createNote(id, title, source) }
            composeRule.waitUntil(10_000) {
                composeRule.onAllNodesWithText(title).fetchSemanticsNodes().isNotEmpty()
            }
            val openMs = measureTimeMillis {
                composeRule.onNodeWithText(title).performClick()
                composeRule.onNodeWithTag("editor_body_field").assertIsDisplayed()
            }
            val field = composeRule.onNodeWithTag("editor_body_field")
            val inputMs = measureTimeMillis {
                field.performTextInputSelection(TextRange(title.length + 1))
                field.performTextInput("!")
                composeRule.waitForIdle()
            }
            val middle = length / 2
            val midMs = measureTimeMillis {
                field.performTextInputSelection(TextRange(title.length + 1 + middle + 1))
                field.performTextInput("?")
                composeRule.waitForIdle()
            }
            val endMs = measureTimeMillis {
                field.performTextInputSelection(TextRange(title.length + 1 + length + 2))
                field.performTextInput(".")
                composeRule.waitForIdle()
            }
            val expected = title + "\n!" + source.take(middle) + "?" + source.drop(middle) + "."
            val saveMs = measureTimeMillis {
                composeRule.onNodeWithContentDescription(context.getString(R.string.editor_nav_back)).performClick()
                composeRule.waitUntil(10_000) {
                    composeRule.onAllNodesWithContentDescription(context.getString(R.string.fab_new_note))
                        .fetchSemanticsNodes().isNotEmpty()
                }
                val saved = runBlocking { container.notesRepository.getNote(id) }?.bodyMarkdown
                assertEquals(expected.length, saved?.length)
                assertTrue("Stored Markdown differs for $length characters", expected == saved)
            }
            android.util.Log.i("FolioUiTiming", "chars=$length openMs=$openMs inputMs=$inputMs midMs=$midMs endMs=$endMs saveMs=$saveMs")
        }
    }

    @Test
    fun largeDocumentRecreationKeepsSourceAndCursorWithoutBundlingTheDocument() {
        val title = "Lifecycle fixture"
        val source = "Leyendo café.\n".repeat(36_000)
        runBlocking { container.notesRepository.createNote("lifecycle", title, source) }
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodesWithText(title).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText(title).performClick()
        val field = composeRule.onNodeWithTag("editor_body_field")
        field.performTextInputSelection(TextRange(12))
        field.performTextInput("!")
        composeRule.waitForIdle()
        val scenario = composeRule.activityRule.scenario
        scenario.onActivity { activity ->
            val bundle = Bundle()
            InstrumentationRegistry.getInstrumentation().callActivityOnSaveInstanceState(activity, bundle)
            val parcel = Parcel.obtain()
            try {
                parcel.writeBundle(bundle)
                assertTrue("Editor saved state was ${parcel.dataSize()} bytes", parcel.dataSize() < 128 * 1024)
            } finally {
                parcel.recycle()
            }
        }
        scenario.recreate()
        composeRule.waitForIdle()
        field.performTextInput("?")
        composeRule.onNodeWithContentDescription(context.getString(R.string.editor_nav_back)).performClick()
        val expected = "$title\n$source".replaceRange(12, 12, "!?")
        composeRule.waitUntil(10_000) {
            runBlocking { container.notesRepository.getNote("lifecycle")?.bodyMarkdown } == expected
        }
    }

    @Test
    fun ca21_performanceBenchmark_1000NotesAnd20kCharNote() = runBlocking {
        val db = androidx.room.Room.inMemoryDatabaseBuilder(context, FolioDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val engine = DefaultMarkdownEngine()
        val repo = RoomNotesRepository(db, engine, container.clock)

        val insertMs = measureTimeMillis {
            for (i in 1..1000) {
                repo.createNote(
                    id = "perf-$i",
                    title = if (i == 777) "Reunión anual 100%_especial" else "Nota de archivo $i",
                    bodyMarkdown = "## Sección $i\n- [ ] Tarea pendiente $i\nTexto normal de nota número $i",
                )
            }
        }

        val longBody = buildString(20_500) {
            repeat(400) { idx ->
                append("## Bloque $idx\n- [ ] Revisar punto **importante** número $idx\n> Cita de control $idx\n")
            }
        }
        assertTrue("Long body should exceed 20,000 chars", longBody.length >= 20_000)

        val longInsertMs = measureTimeMillis {
            repo.createNote(
                id = "perf-long",
                title = "Documento extenso",
                bodyMarkdown = longBody,
            )
        }

        val searchMs = measureTimeMillis {
            val matches = repo.observeNotes(NoteScope.All, "reunion anual 100%_especial").first()
            assertEquals(1, matches.size)
            assertEquals("perf-777", matches.single().id)
        }

        val openLongMs = measureTimeMillis {
            val loaded = repo.getNote("perf-long")
            assertNotNull(loaded)
            val layout = engine.analyze(loaded!!.bodyMarkdown)
            assertTrue(layout.lines.size >= 1200)
        }

        val editLongMs = measureTimeMillis {
            val updated = repo.saveNoteContent(
                noteId = "perf-long",
                title = "Documento extenso",
                bodyMarkdown = "$longBody\nLínea añadida al final",
                allowCreate = false,
            )
            assertTrue(updated is dev.folio.notes.core.contracts.SaveContentResult.Saved)
        }

        android.util.Log.i(
            "FolioPerfCA21",
            "insert1000Ms=$insertMs longInsertMs=$longInsertMs search1000Ms=$searchMs openAndAnalyze20kMs=$openLongMs editSave20kMs=$editLongMs chars=${longBody.length}",
        )

        assertTrue("Search across 1000 notes should be under 1000ms (was ${searchMs}ms)", searchMs < 1000L)
        assertTrue("Open+analyze 20k note should be under 1000ms (was ${openLongMs}ms)", openLongMs < 1000L)
        db.close()
    }
}
