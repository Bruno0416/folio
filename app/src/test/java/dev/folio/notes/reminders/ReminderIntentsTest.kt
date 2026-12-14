package dev.folio.notes.reminders

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReminderIntentsTest {

    private val token = "a".repeat(64)

    @Test
    fun requestWithFolioTokenMayOpenTheNote() {
        assertEquals("note-1", ReminderIntents.trustedOpenNoteId("note-1", token, token, restoring = false))
    }

    @Test
    fun requestWithoutTheTokenCannotOpenANote() {
        assertNull(ReminderIntents.trustedOpenNoteId("note-1", null, token, restoring = false))
        assertNull(ReminderIntents.trustedOpenNoteId("note-1", "", token, restoring = false))
    }

    @Test
    fun requestWithAWrongTokenCannotOpenANote() {
        assertNull(ReminderIntents.trustedOpenNoteId("note-1", "b".repeat(64), token, restoring = false))
        assertNull(ReminderIntents.trustedOpenNoteId("note-1", token.dropLast(1), token, restoring = false))
    }

    @Test
    fun missingExpectedTokenOpensNothing() {
        assertNull(ReminderIntents.trustedOpenNoteId("note-1", token, null, restoring = false))
        assertNull(ReminderIntents.trustedOpenNoteId("note-1", "", "", restoring = false))
    }

    @Test
    fun restoredActivityDoesNotReplayTheRequest() {
        assertNull(ReminderIntents.trustedOpenNoteId("note-1", token, token, restoring = true))
    }

    @Test
    fun blankRequestOpensNothing() {
        assertNull(ReminderIntents.trustedOpenNoteId(null, token, token, restoring = false))
        assertNull(ReminderIntents.trustedOpenNoteId(" ", token, token, restoring = false))
    }
}
