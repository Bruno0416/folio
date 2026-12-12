package dev.folio.notes.core.model

import java.time.LocalTime
import java.time.ZoneOffset

enum class ReminderDeliveryState {
    PENDING,
    NOTIFICATION_POSTED,
    MISSED_OFFLINE,
}

enum class ReminderScheduleState {
    SCHEDULED,
    BLOCKED_NO_PERMISSION,
    NOT_SCHEDULED,
}

data class Reminder(
    val noteId: String,
    val triggerAtEpochMillis: Long,
    val createdZoneId: String,
    val scheduleVersion: Long,
    val deliveryState: ReminderDeliveryState,
    val scheduleState: ReminderScheduleState,
    val earlyMinutes: Int? = null,
    val earlyDeliveryState: ReminderDeliveryState? = null,
) {
    fun isOverdue(nowEpochMillis: Long): Boolean = triggerAtEpochMillis <= nowEpochMillis
}

enum class NotificationAvailability {
    AVAILABLE,
    PERMISSION_DENIED,
    NOTIFICATIONS_DISABLED,
    CHANNEL_BLOCKED,
}

sealed interface LocalDateTimeResolution {
    data class Unique(
        val instantEpochMillis: Long,
        val offset: ZoneOffset,
    ) : LocalDateTimeResolution

    data class NonExistentGap(
        val nextValidTime: LocalTime,
    ) : LocalDateTimeResolution

    data class AmbiguousOverlap(
        val earlierInstantEpochMillis: Long,
        val earlierOffset: ZoneOffset,
        val laterInstantEpochMillis: Long,
        val laterOffset: ZoneOffset,
    ) : LocalDateTimeResolution
}

sealed interface ReminderScheduleResult {
    data class Scheduled(val reminder: Reminder) : ReminderScheduleResult
    data class SavedWithoutNotification(
        val reminder: Reminder,
        val availability: NotificationAvailability,
    ) : ReminderScheduleResult
    data object NoteMissingOrEmpty : ReminderScheduleResult
    data object NoteIsTrashed : ReminderScheduleResult
    data object TimeInPast : ReminderScheduleResult
    data class NonExistentLocalTime(val nextValidTime: LocalTime) : ReminderScheduleResult
    data class Error(val message: String) : ReminderScheduleResult
}

enum class ReconcileTrigger {
    APP_START,
    BOOT_COMPLETED,
    TIME_OR_TIMEZONE_CHANGED,
    NOTIFICATION_SETTINGS_CHANGED,
    MANUAL,
}

enum class AlarmFireOutcome {
    POSTED,
    IGNORED_STALE_VERSION,
    IGNORED_MISSING_OR_TRASHED,
    IGNORED_ALREADY_PROCESSED,
    IGNORED_NOT_DUE_YET,
    BLOCKED_NO_PERMISSION,
}
