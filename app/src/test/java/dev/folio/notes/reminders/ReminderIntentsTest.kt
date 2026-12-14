package dev.folio.notes.reminders

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReminderIntentsTest {

    private val alias = ReminderIntents.OPEN_NOTE_ALIAS_CLASS_NAME
    private val exported = ReminderIntents.MAIN_ACTIVITY_CLASS_NAME

    @Test
    fun notificationAliasMayOpenTheRequestedNote() {
        assertEquals("note-1", ReminderIntents.trustedOpenNoteId(alias, "note-1", restoring = false))
    }

    @Test
    fun exportedLauncherEntryPointCannotOpenANote() {
        assertNull(ReminderIntents.trustedOpenNoteId(exported, "note-1", restoring = false))
    }

    @Test
    fun missingOrForeignComponentCannotOpenANote() {
        assertNull(ReminderIntents.trustedOpenNoteId(null, "note-1", restoring = false))
        assertNull(ReminderIntents.trustedOpenNoteId("com.example.Spoof", "note-1", restoring = false))
    }

    @Test
    fun restoredActivityDoesNotReplayTheRequest() {
        assertNull(ReminderIntents.trustedOpenNoteId(alias, "note-1", restoring = true))
    }

    @Test
    fun blankRequestOpensNothing() {
        assertNull(ReminderIntents.trustedOpenNoteId(alias, null, restoring = false))
        assertNull(ReminderIntents.trustedOpenNoteId(alias, " ", restoring = false))
    }

    @Test
    fun aliasIsDistinctFromTheExportedActivity() {
        assertNotEquals(exported, alias)
    }
}
