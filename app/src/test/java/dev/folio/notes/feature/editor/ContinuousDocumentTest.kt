package dev.folio.notes.feature.editor

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import dev.folio.notes.core.model.Note
import dev.folio.notes.core.model.noteTitleAndExcerpt
import dev.folio.notes.feature.editor.domain.DefaultMarkdownEngine
import org.junit.Assert.assertEquals
import org.junit.Test

class ContinuousDocumentTest {
    private val engine = DefaultMarkdownEngine()

    @Test
    fun legacyPairsAndNewDocumentsKeepExactCharactersAcrossReopen() {
        val fixture = Note("fixture", "", "", null, 10, 11)
        val examples = listOf(
            Triple("", "", ""),
            Triple("Title", "", "Title"),
            Triple("", "Body", "Body"),
            Triple("Title", "Title\nBody", "Title\nTitle\nBody"),
            Triple("Title", "\n\nBody\n", "Title\n\n\nBody\n"),
            Triple("", "\n\n", "\n\n"),
            Triple(" ", "quote", " \nquote"),
            Triple("旧🙂", "- [x] **Café**\n", "旧🙂\n- [x] **Café**\n"),
        )
        for ((title, body, expected) in examples) {
            for (note in listOf(fixture, fixture.copy(isArchived = true), fixture.copy(isTrashed = true))) {
                val legacy = note.copy(title = title, bodyMarkdown = body)
                assertEquals(expected, legacy.documentMarkdown)
                assertEquals(expected, legacy.copy(title = "", bodyMarkdown = legacy.documentMarkdown).documentMarkdown)
            }
        }
    }

    @Test
    fun enterAtStartMiddleAndEndOfFirstLineKeepsSelectionAtTheBreak() {
        val text = "Lista de compras\nComprar leche\nComprar pan"
        for (offset in listOf(0, 8, 15)) {
            val before = TextFieldValue(text, TextRange(offset))
            val proposed = TextFieldValue(text.replaceRange(offset, offset, "\n"), TextRange(offset + 1))
            val edited = applyMarkdownInput(before, proposed, engine) {}
            assertEquals(proposed, edited)
        }
    }

    @Test
    fun backspaceMergesTitleAndBodyWithoutDroppingSpaces() {
        val before = TextFieldValue("Título\n Cuerpo🙂", TextRange(7))
        val after = TextFieldValue("Título Cuerpo🙂", TextRange(6))
        assertEquals(after, applyMarkdownInput(before, after, engine) {})
    }

    @Test
    fun firstLineTasksContinueAndEmptyLeadingLinesDeriveLibraryTitle() {
        val before = TextFieldValue("- [x] Café", TextRange(10))
        val proposed = TextFieldValue("- [x] Café\n", TextRange(11))
        val edited = applyMarkdownInput(before, proposed, engine) {}
        assertEquals("- [x] Café\n- [ ] ", edited.text)
        val preview = engine.extractPreview("\n- [x] Única\nDetalle\nDetalle")
        assertEquals("Única" to "Detalle\nDetalle", noteTitleAndExcerpt("", preview.visibleText))
        assertEquals("Única" to "", noteTitleAndExcerpt("", "Única"))
    }
}
