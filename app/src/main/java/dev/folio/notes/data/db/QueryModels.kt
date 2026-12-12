package dev.folio.notes.data.db

import androidx.room.Embedded
import dev.folio.notes.core.model.FolderWithCount
import dev.folio.notes.core.model.NoteSummary
import dev.folio.notes.core.model.Reminder
import dev.folio.notes.core.model.ReminderDeliveryState
import dev.folio.notes.core.model.ReminderScheduleState

data class NoteSummaryRow(
    val id: String,
    val title: String,
    val previewText: String,
    val folderId: String?,
    val folderName: String?,
    val createdAtEpochMillis: Long,
    val contentUpdatedAtEpochMillis: Long,
    val isPinned: Boolean,
    val isFavorite: Boolean,
    val isArchived: Boolean,
    val isTrashed: Boolean,
    val trashedAtEpochMillis: Long?,
    val wasArchivedBeforeTrash: Boolean,
    val completedTasks: Int,
    val totalTasks: Int,
    val reminderNoteId: String?,
    val reminderTriggerAtEpochMillis: Long?,
    val reminderCreatedZoneId: String?,
    val reminderScheduleVersion: Long?,
    val reminderDeliveryState: ReminderDeliveryState?,
    val reminderScheduleState: ReminderScheduleState?,
    val reminderEarlyMinutes: Int?,
    val reminderEarlyDeliveryState: ReminderDeliveryState?,
) {
    fun toNoteSummary(): NoteSummary {
        val reminder = if (
            reminderNoteId != null &&
            reminderTriggerAtEpochMillis != null &&
            reminderCreatedZoneId != null &&
            reminderScheduleVersion != null &&
            reminderDeliveryState != null &&
            reminderScheduleState != null
        ) {
            Reminder(
                noteId = reminderNoteId,
                triggerAtEpochMillis = reminderTriggerAtEpochMillis,
                createdZoneId = reminderCreatedZoneId,
                scheduleVersion = reminderScheduleVersion,
                deliveryState = reminderDeliveryState,
                scheduleState = reminderScheduleState,
                earlyMinutes = reminderEarlyMinutes,
                earlyDeliveryState = reminderEarlyDeliveryState,
            )
        } else {
            null
        }
        return NoteSummary(
            id = id,
            title = title,
            previewText = previewText,
            folderId = folderId,
            folderName = folderName,
            createdAtEpochMillis = createdAtEpochMillis,
            contentUpdatedAtEpochMillis = contentUpdatedAtEpochMillis,
            isPinned = isPinned,
            isFavorite = isFavorite,
            isArchived = isArchived,
            isTrashed = isTrashed,
            trashedAtEpochMillis = trashedAtEpochMillis,
            wasArchivedBeforeTrash = wasArchivedBeforeTrash,
            completedTasks = completedTasks,
            totalTasks = totalTasks,
            reminder = reminder,
        )
    }
}

data class FolderWithCountRow(
    @Embedded
    val folder: FolderEntity,
    val activeNoteCount: Int,
) {
    fun toFolderWithCount(): FolderWithCount = FolderWithCount(
        folder = folder.toDomain(),
        activeNoteCount = activeNoteCount,
    )
}

data class ReminderReconciliationRow(
    @Embedded val reminder: ReminderEntity,
    val hasLiveNote: Boolean,
)
