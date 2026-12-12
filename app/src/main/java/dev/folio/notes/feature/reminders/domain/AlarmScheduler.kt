package dev.folio.notes.feature.reminders.domain

interface AlarmScheduler {
    fun scheduleInexact(
        noteId: String,
        scheduleVersion: Long,
        triggerAtEpochMillis: Long,
        early: Boolean = false,
    )

    fun cancel(
        noteId: String,
        scheduleVersion: Long,
    )
}
