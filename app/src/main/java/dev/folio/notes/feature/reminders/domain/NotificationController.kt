package dev.folio.notes.feature.reminders.domain

import dev.folio.notes.core.model.NotificationAvailability

interface NotificationController {
    fun ensureChannel()
    fun getAvailability(): NotificationAvailability
    fun showReminderNotification(
        noteId: String,
        noteTitle: String,
        triggerAtEpochMillis: Long,
        early: Boolean = false,
        isPrivate: Boolean = false,
    ): Boolean
    fun cancelNotification(noteId: String)
}
