package dev.folio.notes.feature.editor

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import dev.folio.notes.feature.editor.domain.DefaultMarkdownEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class MarkdownInputTest {
    private val engine = DefaultMarkdownEngine()

    @Test
    fun reversedSelectionEnterReplacesOnlySelectedTextAndContinuesUnchecked() {
        val before = TextFieldValue("- [x] Café🙂 pan", TextRange(13, 12))
        val proposed = TextFieldValue(before.text.replaceRange(12, 13, "\n"), TextRange(13))
        var commands = 0
        val result = applyMarkdownInput(before, proposed, engine) { commands++ }
        assertEquals(before.text.substring(0, 12) + "\n- [ ] " + before.text.substring(13), result.text)
        assertEquals(TextRange(19), result.selection)
        assertEquals(1, commands)
    }

    @Test
    fun autocorrectionOutsideSelectionWithMatchingNetLengthStaysVerbatim() {
        val before = TextFieldValue("- [ ] abc", TextRange(6))
        val proposed = TextFieldValue("* [ ]abc", TextRange(5))
        assertSame(proposed, applyMarkdownInput(before, proposed, engine) { error("Unexpected structural edit") })
    }

    @Test
    fun activeImeCompositionAndCommittedMultilinePasteKeepTheirExactContents() {
        val before = TextFieldValue("- [ ] ", TextRange(6))
        val composing = TextFieldValue("- [ ] é", TextRange(7), TextRange(6, 7))
        assertSame(composing, applyMarkdownInput(before, composing, engine) { error("Unexpected structural edit") })
        val pasted = TextFieldValue("- [ ] uno\n- [x] dos", TextRange(19))
        var commands = 0
        assertSame(pasted, applyMarkdownInput(before, pasted, engine) { commands++ })
        assertEquals(1, commands)
    }
}
