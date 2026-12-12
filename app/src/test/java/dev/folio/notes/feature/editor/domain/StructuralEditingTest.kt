package dev.folio.notes.feature.editor.domain

import dev.folio.notes.core.model.MarkdownBlockType
import dev.folio.notes.core.model.TextSelectionRange
import org.junit.Assert.assertEquals
import org.junit.Test

class StructuralEditingTest {
    private val engine = DefaultMarkdownEngine()
    private val task = MarkdownBlockType.CHECKLIST_UNCHECKED

    @Test
    fun partialReversedSelectionPreservesCompletedTasksAndBlankLines() {
        val source = "- [x] café\n\n  * pan\n👩🏽‍💻\nafter"
        val selection = TextSelectionRange(source.indexOf("after"), 8)
        val updated = engine.setBlockType(source, selection, task)
        assertEquals("- [x] café\n\n  - [ ] pan\n- [ ] 👩🏽‍💻\nafter", updated.text)
        assertEquals(TextSelectionRange(updated.text.indexOf("after"), 8), updated.selection)
        assertEquals("café\n\n  pan\n👩🏽‍💻\nafter", engine.setBlockType(updated.text, updated.selection, task).text)
    }

    @Test
    fun enterUsesSurvivingContextWhenReplacingSelection() {
        val source = "  - [x] café XXX👩🏽‍💻"
        val start = source.indexOf("XXX")
        val result = engine.handleEnter(source, TextSelectionRange(start + 3, start))!!
        assertEquals("  - [x] café \n  - [ ] 👩🏽‍💻", result.text)
        assertEquals(result.text.indexOf("👩"), result.selection.start)
    }

    @Test
    fun structuralBackspaceThenSplitUsesCurrentMarkdown() {
        val source = "- [ ] Comprar leche\n- [ ] Comprar pan"
        val start = source.lastIndexOf("- [ ] ")
        val unformatted = engine.handleBackspace(source, TextSelectionRange(start + 6, start + 6))!!
        val joined = unformatted.text.removeRange(start - 1, start)
        val split = engine.handleEnter(joined, TextSelectionRange(start - 1, start - 1))!!
        assertEquals(source, split.text)
        assertEquals(start + 6, split.selection.end)
    }

    @Test
    fun formattingRoundTripPreservesAllTextAtEveryLineBoundary() {
        val lines = listOf("e\u0301", "café", "👨‍👩‍👦", "مرحبا", "中文")
        val source = lines.joinToString("\n")
        for (count in lines.indices) {
            val boundary = lines.take(count + 1).joinToString("\n").length
            for (range in listOf(TextSelectionRange(0, boundary), TextSelectionRange(boundary, 0))) {
                val formatted = engine.setBlockType(source, range, task)
                val expected = lines.mapIndexed { index, line -> if (index <= count) "- [ ] $line" else line }
                assertEquals(expected.joinToString("\n"), formatted.text)
                assertEquals(source, engine.setBlockType(formatted.text, formatted.selection, task).text)
                assertEquals(formatted, engine.setBlockType(source, range, task))
            }
        }
    }
}
