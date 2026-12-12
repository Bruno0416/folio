package dev.folio.notes.feature.editor.domain

import dev.folio.notes.core.model.FolioClock
import dev.folio.notes.core.model.SystemFolioClock
import dev.folio.notes.core.model.TextSelectionRange

data class EditorSnapshot(
    val title: String,
    val body: String,
    val bodySelection: TextSelectionRange,
)

/**
 * Deterministic undo/redo history for the Markdown editor.
 * - Coalesces rapid sequential typing on the same field within [coalesceWindowMs].
 * - Always records discrete actions (formatting toolbar toggles, block changes, checkbox taps)
 *   as single atomic undo steps.
 * - Preserves text and [TextSelectionRange] across undo/redo.
 */
class EditorUndoManager(
    initialSnapshot: EditorSnapshot = EditorSnapshot("", "", TextSelectionRange(0, 0)),
    private val clock: FolioClock = SystemFolioClock,
    private val coalesceWindowMs: Long = 800L,
    private val maxHistorySize: Int = 100,
) {
    private val undoStack = ArrayDeque<EditorSnapshot>()
    private val redoStack = ArrayDeque<EditorSnapshot>()
    private var currentSnapshot: EditorSnapshot = initialSnapshot
    private var lastTypingTimestampMs: Long? = null
    private var lastTypingField: TypingField? = null

    private enum class TypingField {
        TITLE,
        BODY_INSERT,
        BODY_DELETE,
    }

    val current: EditorSnapshot
        get() = currentSnapshot

    val canUndo: Boolean
        get() = undoStack.isNotEmpty()

    val canRedo: Boolean
        get() = redoStack.isNotEmpty()

    fun reset(snapshot: EditorSnapshot) {
        undoStack.clear()
        redoStack.clear()
        currentSnapshot = snapshot
        lastTypingTimestampMs = null
        lastTypingField = null
    }

    /**
     * Records a typing edit. Small sequential insertions or deletions within [coalesceWindowMs]
     * coalesce into one undo step unless crossing newlines or switching fields.
     */
    fun recordTyping(newSnapshot: EditorSnapshot, lineCountChanged: Boolean? = null) {
        if (newSnapshot.title == currentSnapshot.title && newSnapshot.body == currentSnapshot.body) {
            currentSnapshot = newSnapshot
            return
        }

        val now = clock.nowEpochMillis()
        val field = classifyTypingField(currentSnapshot, newSnapshot)

        val shouldCoalesce = field != null &&
            field == lastTypingField &&
            lastTypingTimestampMs != null &&
            (now - lastTypingTimestampMs!!) <= coalesceWindowMs &&
            undoStack.isNotEmpty() &&
            !(lineCountChanged ?: crossedWordOrLineBoundary(currentSnapshot, newSnapshot))

        if (!shouldCoalesce) {
            pushUndo(currentSnapshot)
        }

        currentSnapshot = newSnapshot
        redoStack.clear()
        lastTypingTimestampMs = now
        lastTypingField = field
    }

    /**
     * Records a discrete action (formatting toggle, block format change, checkbox toggle, paste)
     * as its own dedicated undoable step.
     */
    fun recordDiscreteChange(newSnapshot: EditorSnapshot) {
        if (newSnapshot.title == currentSnapshot.title && newSnapshot.body == currentSnapshot.body) {
            currentSnapshot = newSnapshot
            return
        }
        pushUndo(currentSnapshot)
        currentSnapshot = newSnapshot
        redoStack.clear()
        lastTypingTimestampMs = null
        lastTypingField = null
    }

    fun undo(): EditorSnapshot? {
        if (undoStack.isEmpty()) return null
        val previous = undoStack.removeLast()
        redoStack.addLast(currentSnapshot)
        currentSnapshot = previous
        lastTypingTimestampMs = null
        lastTypingField = null
        return currentSnapshot
    }

    fun redo(): EditorSnapshot? {
        if (redoStack.isEmpty()) return null
        val next = redoStack.removeLast()
        pushUndo(currentSnapshot)
        currentSnapshot = next
        lastTypingTimestampMs = null
        lastTypingField = null
        return currentSnapshot
    }

    private fun pushUndo(snapshot: EditorSnapshot) {
        undoStack.addLast(snapshot)
        while (undoStack.size > maxHistorySize) {
            undoStack.removeFirst()
        }
    }

    private fun classifyTypingField(old: EditorSnapshot, new: EditorSnapshot): TypingField? {
        if (old.title != new.title && old.body == new.body) {
            return TypingField.TITLE
        }
        if (old.title == new.title && old.body != new.body) {
            val diff = new.body.length - old.body.length
            return when {
                diff in 1..2 -> TypingField.BODY_INSERT
                diff in -2..-1 -> TypingField.BODY_DELETE
                else -> null
            }
        }
        return null
    }

    private fun crossedWordOrLineBoundary(old: EditorSnapshot, new: EditorSnapshot): Boolean {
        if (old.body == new.body) return false
        val oldNewlines = old.body.count { it == '\n' }
        val newNewlines = new.body.count { it == '\n' }
        return oldNewlines != newNewlines
    }
}
