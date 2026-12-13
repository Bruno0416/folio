package dev.folio.notes.design

import org.junit.Assert.assertEquals
import org.junit.Test

class FolioDialogScopeTest {

    @Test
    fun onlyTheFirstDismissalRunsItsActionAndClosesOnce() {
        var closes = 0
        var actions = 0
        val scope = FolioDialogScope { closes++ }
        scope.dismiss { actions++ }
        // Buttons remain composed during the exit motion, so a second tap must be ignored.
        scope.dismiss { actions++ }
        scope.dismiss()
        assertEquals(1, actions)
        assertEquals(1, closes)
    }
}
