package dev.folio.notes.reminders

import dev.folio.notes.core.contracts.ReminderService

interface ReminderServiceEntryPoint {
    val reminderService: ReminderService
}
