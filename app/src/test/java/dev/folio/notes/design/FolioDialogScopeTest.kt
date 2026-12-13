package dev.folio.notes.design

import org.junit.Assert.assertEquals
import org.junit.Test

class FolioDialogScopeTest {

    @Test
    fun onlyTheFirstDismissalRunsItsActionHapticAndClosesOnce() {
        var closes = 0
        var actions = 0
        val haptics = RecordingHaptics()
        val scope = FolioDialogScope(haptics) { closes++ }
        scope.dismiss(AppHaptic.Confirm) { actions++ }
        // Buttons remain composed during the exit motion, so a second tap must be ignored.
        scope.dismiss(AppHaptic.Confirm) { actions++ }
        scope.dismiss()
        assertEquals(1, actions)
        assertEquals(1, closes)
        assertEquals(listOf(AppHaptic.Confirm), haptics.events)
    }

    @Test
    fun dismissalWithoutHapticIsSilent() {
        val haptics = RecordingHaptics()
        FolioDialogScope(haptics) {}.dismiss()
        assertEquals(emptyList<AppHaptic>(), haptics.events)
    }
}
