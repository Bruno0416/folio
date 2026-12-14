package dev.folio.notes.feature.editor

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import dev.folio.notes.core.contracts.MarkdownEngine
import dev.folio.notes.core.model.TextSelectionRange

/**
 * Applies text field input to the editor value across frames.
 *
 * When [applyMarkdownInput] rewrites a proposal, for example to continue a list after Enter, the
 * text field keeps applying keys and IME commits to its own copy of the unrewritten proposal
 * until the next composition hands it the rewritten value. Without rebasing, that composition
 * would discard either the rewrite or the keys typed in between.
 */
internal class MarkdownInputSession {
    private var fieldValue: TextFieldValue? = null

    /** The field's caret, in its own coordinates, where the first unsynced rewrite was made. */
    private var rewriteAnchor = Int.MAX_VALUE

    fun apply(
        current: TextFieldValue,
        proposed: TextFieldValue,
        engine: MarkdownEngine,
        markDiscrete: () -> Unit,
    ): TextFieldValue {
        val stale = fieldValue
        val incoming = if (stale != null && stale != current) {
            rebaseFieldEdit(stale, proposed, current, rewriteAnchor)
        } else {
            proposed
        }
        val result = applyMarkdownInput(current, incoming, engine, markDiscrete)
        if (result != incoming) rewriteAnchor = minOf(rewriteAnchor, proposed.selection.min)
        if (result != proposed) fieldValue = proposed else onFieldSynced()
        return result
    }

    /** Call after each composition: the text field now holds the value it was given. */
    fun onFieldSynced() {
        fieldValue = null
        rewriteAnchor = Int.MAX_VALUE
    }
}

/**
 * Replays the edit that turned [stale] into [proposed] onto [current], which replaced [stale].
 *
 * Rewrites start at or before [rewriteAnchor], the field caret where they were made, and typed edits
 * start at or before the caret. Capping each common-prefix scan there keeps an insertion that repeats
 * the following text ("2. " before "2 kg") at the caret instead of at a later, equivalent position.
 */
internal fun rebaseFieldEdit(
    stale: TextFieldValue,
    proposed: TextFieldValue,
    current: TextFieldValue,
    rewriteAnchor: Int = stale.selection.min,
): TextFieldValue {
    val edit = changedRange(stale.text, proposed.text, minOf(stale.selection.min, proposed.selection.min))
    val rewrite = changedRange(stale.text, current.text, rewriteAnchor)
    fun mapStale(offset: Int): Int = when {
        offset < rewrite.start -> offset
        offset >= rewrite.oldEnd -> offset + rewrite.newEnd - rewrite.oldEnd
        else -> rewrite.newEnd
    }
    val start = mapStale(edit.start)
    val end = maxOf(start, mapStale(edit.oldEnd))
    val text = current.text.replaceRange(start, end, proposed.text.substring(edit.start, edit.newEnd))
    fun mapProposed(offset: Int): Int = when {
        offset <= edit.start -> mapStale(offset)
        offset >= edit.newEnd -> mapStale(offset - edit.newEnd + edit.oldEnd) - end + start + (edit.newEnd - edit.start)
        else -> start + offset - edit.start
    }.coerceIn(0, text.length)
    val composition = proposed.composition?.let { TextRange(mapProposed(it.start), mapProposed(it.end)) }
    return TextFieldValue(
        text = text,
        selection = TextRange(mapProposed(proposed.selection.start), mapProposed(proposed.selection.end)),
        composition = composition?.takeIf { !it.reversed && !it.collapsed },
    )
}

private class ChangedRange(val start: Int, val oldEnd: Int, val newEnd: Int)

private fun changedRange(old: String, new: String, prefixLimit: Int): ChangedRange {
    val limit = minOf(old.length, new.length)
    var prefix = 0
    while (prefix < minOf(limit, prefixLimit) && old[prefix] == new[prefix]) prefix++
    var suffix = 0
    while (suffix < limit - prefix && old[old.length - 1 - suffix] == new[new.length - 1 - suffix]) suffix++
    return ChangedRange(prefix, old.length - suffix, new.length - suffix)
}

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
