package dev.folio.notes.feature.editor

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import dev.folio.notes.core.contracts.MarkdownEngine
import dev.folio.notes.core.model.TextSelectionRange

/** Preserve an IME's candidate and directional selection unless a committed structural edit matches. */
internal fun applyMarkdownInput(
    before: TextFieldValue,
    proposed: TextFieldValue,
    engine: MarkdownEngine,
    markDiscrete: () -> Unit,
): TextFieldValue {
    if (before.text == proposed.text || proposed.composition != null) return proposed
    val selection = before.selection
    val start = selection.min
    val end = selection.max
    val inserted = proposed.text.length - (before.text.length - selection.length)
    if (inserted > 1) {
        markDiscrete()
        return proposed
    }
    // An autocorrection can replace characters outside the selection. Validate both
    // unchanged edges before interpreting a coincidental length change as Enter or Backspace.
    fun edgesMatch(left: Int, oldRight: Int, newRight: Int): Boolean =
        before.text.regionMatches(0, proposed.text, 0, left) &&
            before.text.regionMatches(oldRight, proposed.text, newRight, before.text.length - oldRight)

    val edit = when {
        inserted == 1 && proposed.selection == TextRange(start + 1) &&
            proposed.text.getOrNull(start) == '\n' && edgesMatch(start, end, start + 1) ->
            engine.handleEnter(before.text, TextSelectionRange(selection.start, selection.end))
        inserted == -1 && selection.collapsed && start > 0 && proposed.selection == TextRange(start - 1) &&
            before.composition == null && edgesMatch(start - 1, start, start - 1) ->
            engine.handleBackspace(before.text, TextSelectionRange(start, start))
        else -> null
    } ?: return proposed
    markDiscrete()
    return TextFieldValue(edit.text, TextRange(edit.selection.start, edit.selection.end))
}
