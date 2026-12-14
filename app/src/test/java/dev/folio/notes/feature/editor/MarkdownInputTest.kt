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
    fun rapidSequentialPlainKeystrokesAreAppliedVerbatim() {
        // Digits, letters and Markdown-looking characters that are not Enter or Backspace
        // must never be rewritten, wherever the caret is.
        val keys = "1234567890 1. 2) - [ ] # abc 0042 **x** _y_ `z` > q 9876543210"
        var value = TextFieldValue("Inicio\n\nFin", TextRange(7))
        var expected = value.text
        var caret = 7
        for (key in keys) {
            val proposed = TextFieldValue(value.text.substring(0, caret) + key + value.text.substring(caret), TextRange(caret + 1))
            value = applyMarkdownInput(value, proposed, engine) { error("Unexpected structural edit for '$key'") }
            expected = expected.substring(0, caret) + key + expected.substring(caret)
            caret++
            assertEquals(expected, value.text)
            assertEquals(TextRange(caret), value.selection)
        }
    }

    /**
     * Replays what the text field reports when keys arrive before the frame that delivers a
     * rewritten value: every later proposal is built on the field's own unrewritten buffer.
     */
    private fun typeWithoutFrames(start: TextFieldValue, keys: String, session: MarkdownInputSession): TextFieldValue {
        var editor = start
        var field = start
        for (key in keys) {
            val caret = field.selection.min
            field = TextFieldValue(field.text.substring(0, caret) + key + field.text.substring(field.selection.max), TextRange(caret + 1))
            editor = session.apply(editor, field, engine) {}
        }
        return editor
    }

    @Test
    fun keysTypedBeforeTheNextFrameAreRebasedOntoListContinuation() {
        val start = TextFieldValue("- [ ] ", TextRange(6))
        val result = typeWithoutFrames(start, "send door9\nbuy milk3\ncall bob7\n", MarkdownInputSession())
        assertEquals("- [ ] send door9\n- [ ] buy milk3\n- [ ] call bob7\n- [ ] ", result.text)
        assertEquals(TextRange(result.text.length), result.selection)
    }

    @Test
    fun keysTypedBeforeTheNextFrameLandAfterAnOrderedMarkerThatRepeatsTheFollowingText() {
        val start = TextFieldValue("1. Comprar 2 kg", TextRange(11))
        val result = typeWithoutFrames(start, "\nx", MarkdownInputSession())
        assertEquals("1. Comprar \n2. x2 kg", result.text)
        assertEquals(TextRange(16), result.selection)
    }

    @Test
    fun keysTypedBeforeTheNextFrameLandAfterAnIndentedMarkerSplitMidLine() {
        val start = TextFieldValue("  - buy milk", TextRange(7))
        val result = typeWithoutFrames(start, "\nx", MarkdownInputSession())
        assertEquals("  - buy\n  - x milk", result.text)
        assertEquals(TextRange(13), result.selection)
    }

    @Test
    fun anEditBeforeTheRewriteKeepsTheCaretBeforeTheContinuationMarker() {
        val session = MarkdownInputSession()
        var editor = TextFieldValue("- a", TextRange(3))
        var field = TextFieldValue("- a\n", TextRange(4))
        editor = session.apply(editor, field, engine) {}
        assertEquals("- a\n- ", editor.text)
        field = field.copy(selection = TextRange(3))
        editor = session.apply(editor, field, engine) {}
        assertEquals(TextRange(3), editor.selection)
        field = TextFieldValue("- ab\n", TextRange(4))
        editor = session.apply(editor, field, engine) {}
        assertEquals("- ab\n- ", editor.text)
        assertEquals(TextRange(4), editor.selection)
    }

    @Test
    fun keysTypedBeforeTheNextFrameAfterLeavingAListLandAfterTheRemovedMarker() {
        val start = TextFieldValue("1. uno\n2. ", TextRange(10))
        val result = typeWithoutFrames(start, "\nfin 2026", MarkdownInputSession())
        assertEquals("1. uno\nfin 2026", result.text)
        assertEquals(TextRange(result.text.length), result.selection)
    }

    @Test
    fun midDocumentEnterFollowedByKeysKeepsTheUnrelatedTail() {
        val start = TextFieldValue("- uno\n- dos\n\nFin", TextRange(5))
        val result = typeWithoutFrames(start, "\ntres4", MarkdownInputSession())
        assertEquals("- uno\n- tres4\n- dos\n\nFin", result.text)
        assertEquals(TextRange(13), result.selection)
    }

    @Test
    fun afterTheFieldSyncsProposalsAreAppliedDirectly() {
        val session = MarkdownInputSession()
        val start = TextFieldValue("- a", TextRange(3))
        val continued = session.apply(start, TextFieldValue("- a\n", TextRange(4)), engine) {}
        assertEquals("- a\n- ", continued.text)
        session.onFieldSynced()
        val next = session.apply(continued, TextFieldValue("- a\n- b", TextRange(7)), engine) {}
        assertEquals("- a\n- b", next.text)
    }

    @Test
    fun rebaseKeepsAnActiveCompositionOnTheRewrittenText() {
        val stale = TextFieldValue("- a\n", TextRange(4))
        val current = TextFieldValue("- a\n- ", TextRange(6))
        val proposed = TextFieldValue("- a\nca", TextRange(6), TextRange(4, 6))
        val rebased = rebaseFieldEdit(stale, proposed, current)
        assertEquals("- a\n- ca", rebased.text)
        assertEquals(TextRange(8), rebased.selection)
        assertEquals(TextRange(6, 8), rebased.composition)
    }

    @Test
    fun batchedKeystrokesInOneUpdateAreKeptVerbatim() {
        val before = TextFieldValue("Nota 1", TextRange(6))
        val proposed = TextFieldValue("Nota 1234567890", TextRange(15))
        var commands = 0
        assertSame(proposed, applyMarkdownInput(before, proposed, engine) { commands++ })
        assertEquals(1, commands)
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
