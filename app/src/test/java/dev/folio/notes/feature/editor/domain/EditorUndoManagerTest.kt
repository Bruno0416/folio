package dev.folio.notes.feature.editor.domain

import dev.folio.notes.core.model.FolioClock
import dev.folio.notes.core.model.TextSelectionRange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZoneOffset

class EditorUndoManagerTest {

    private class MutableClock(var now: Long = 1_000L) : FolioClock {
        override fun nowEpochMillis(): Long = now
        override fun zoneId(): ZoneId = ZoneOffset.UTC
    }

    @Test
    fun typingCoalescesWithinWindow_andSeparatesAfterPauseOrNewline() {
        val clock = MutableClock(1_000L)
        val manager = EditorUndoManager(
            initialSnapshot = EditorSnapshot("", "", TextSelectionRange(0, 0)),
            clock = clock,
            coalesceWindowMs = 800L,
        )

        manager.recordTyping(EditorSnapshot("", "H", TextSelectionRange(1, 1)))
        clock.now += 100L
        manager.recordTyping(EditorSnapshot("", "Ho", TextSelectionRange(2, 2)))
        clock.now += 100L
        manager.recordTyping(EditorSnapshot("", "Hola", TextSelectionRange(4, 4)))

        // Pause beyond coalesceWindow -> creates new undo step
        clock.now += 1_500L
        manager.recordTyping(EditorSnapshot("", "Hola!", TextSelectionRange(5, 5)))

        val afterFirstUndo = manager.undo()
        assertEquals(EditorSnapshot("", "Hola", TextSelectionRange(4, 4)), afterFirstUndo)
        assertTrue(manager.canRedo)

        val afterSecondUndo = manager.undo()
        assertEquals(EditorSnapshot("", "", TextSelectionRange(0, 0)), afterSecondUndo)
        assertFalse(manager.canUndo)

        val afterRedo = manager.redo()
        assertEquals(EditorSnapshot("", "Hola", TextSelectionRange(4, 4)), afterRedo)
    }

    @Test
    fun formatToggleAndCheckboxToggle_areEachSingleAtomicUndoStepsPreservingSelection() {
        val clock = MutableClock(1_000L)
        val initial = EditorSnapshot(
            title = "Lista",
            body = "- [ ] Revisar informe",
            bodySelection = TextSelectionRange(14, 21),
        )
        val manager = EditorUndoManager(initialSnapshot = initial, clock = clock)

        // Formatting toggle -> 1 discrete step
        val boldApplied = EditorSnapshot(
            title = "Lista",
            body = "- [ ] Revisar **informe**",
            bodySelection = TextSelectionRange(16, 23),
        )
        manager.recordDiscreteChange(boldApplied)

        // Checkbox toggle -> 1 discrete step (preserving selection)
        val checkboxChecked = EditorSnapshot(
            title = "Lista",
            body = "- [x] Revisar **informe**",
            bodySelection = TextSelectionRange(16, 23),
        )
        manager.recordDiscreteChange(checkboxChecked)

        // Undo 1 -> reverts ONLY checkbox tap
        assertEquals(boldApplied, manager.undo())
        // Undo 2 -> reverts ONLY bold toggle and restores original selection
        assertEquals(initial, manager.undo())
        assertNull(manager.undo())

        // Redo restores both in order
        assertEquals(boldApplied, manager.redo())
        assertEquals(checkboxChecked, manager.redo())
        assertNull(manager.redo())
    }

    @Test
    fun newEditClearsRedoStack() {
        val manager = EditorUndoManager(
            initialSnapshot = EditorSnapshot("", "Uno", TextSelectionRange(3, 3)),
            clock = MutableClock(),
        )
        manager.recordDiscreteChange(EditorSnapshot("", "Uno dos", TextSelectionRange(7, 7)))
        manager.undo()
        assertTrue(manager.canRedo)

        manager.recordDiscreteChange(EditorSnapshot("", "Uno tres", TextSelectionRange(8, 8)))
        assertFalse(manager.canRedo)
        assertNull(manager.redo())
    }
}
