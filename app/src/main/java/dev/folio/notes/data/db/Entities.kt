package dev.folio.notes.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import dev.folio.notes.core.model.Folder
import dev.folio.notes.core.model.Note
import dev.folio.notes.core.model.Reminder
import dev.folio.notes.core.model.ReminderDeliveryState
import dev.folio.notes.core.model.ReminderScheduleState

@Entity(
    tableName = "notes",
    indices = [
        Index(value = ["folderId"]),
        Index(value = ["isTrashed"]),
        Index(value = ["isArchived"]),
        Index(
            name = "index_notes_active_order",
            value = ["isArchived", "isTrashed", "isPinned", "contentUpdatedAtEpochMillis", "id"],
            orders = [Index.Order.ASC, Index.Order.ASC, Index.Order.DESC, Index.Order.DESC, Index.Order.ASC],
        ),
        Index(value = ["isPinned"]),
        Index(value = ["isFavorite"]),
        Index(value = ["contentUpdatedAtEpochMillis"]),
        Index(value = ["trashedAtEpochMillis"]),
    ],
)
data class NoteEntity(
    @PrimaryKey
    val id: String,
    val title: String,
    val bodyMarkdown: String,
    val previewText: String,
    val searchKey: String,
    val folderId: String?,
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
) {
    fun toDomain(): Note = Note(
        id = id,
        title = title,
        bodyMarkdown = bodyMarkdown,
        folderId = folderId,
        createdAtEpochMillis = createdAtEpochMillis,
        contentUpdatedAtEpochMillis = contentUpdatedAtEpochMillis,
        isPinned = isPinned,
        isFavorite = isFavorite,
        isArchived = isArchived,
        isTrashed = isTrashed,
        trashedAtEpochMillis = trashedAtEpochMillis,
        wasArchivedBeforeTrash = wasArchivedBeforeTrash,
    )
}

@Entity(
    tableName = "folders",
    indices = [
        Index(value = ["normalizedKey"], unique = true),
    ],
)
data class FolderEntity(
    @PrimaryKey
    val id: String,
    val name: String,
    val normalizedKey: String,
    @androidx.room.ColumnInfo(defaultValue = "''")
    val searchName: String = dev.folio.notes.core.model.TextNormalizer.normalizeForSearch(name),
    val createdAtEpochMillis: Long,
) {
    fun toDomain(): Folder = Folder(
        id = id,
        name = name,
        normalizedKey = normalizedKey,
        createdAtEpochMillis = createdAtEpochMillis,
    )
}

@Entity(
    tableName = "reminders",
    indices = [
        Index(value = ["triggerAtEpochMillis"]),
        Index(value = ["deliveryState"]),
    ],
)
data class ReminderEntity(
    @PrimaryKey
    val noteId: String,
    val triggerAtEpochMillis: Long,
    val createdZoneId: String,
    val scheduleVersion: Long,
    val deliveryState: ReminderDeliveryState,
    val scheduleState: ReminderScheduleState,
    val earlyMinutes: Int? = null,
    val earlyDeliveryState: ReminderDeliveryState? = null,
) {
    fun toDomain(): Reminder = Reminder(
        noteId = noteId,
        triggerAtEpochMillis = triggerAtEpochMillis,
        createdZoneId = createdZoneId,
        scheduleVersion = scheduleVersion,
        deliveryState = deliveryState,
        scheduleState = scheduleState,
        earlyMinutes = earlyMinutes,
        earlyDeliveryState = earlyDeliveryState,
    )
}

fun Reminder.toEntity(): ReminderEntity = ReminderEntity(
    noteId = noteId,
    triggerAtEpochMillis = triggerAtEpochMillis,
    createdZoneId = createdZoneId,
    scheduleVersion = scheduleVersion,
    deliveryState = deliveryState,
    scheduleState = scheduleState,
    earlyMinutes = earlyMinutes,
    earlyDeliveryState = earlyDeliveryState,
)
