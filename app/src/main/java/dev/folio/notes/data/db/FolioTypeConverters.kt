package dev.folio.notes.data.db

import androidx.room.TypeConverter
import dev.folio.notes.core.model.ReminderDeliveryState
import dev.folio.notes.core.model.ReminderScheduleState

class FolioTypeConverters {
    @TypeConverter
    fun fromDeliveryState(value: ReminderDeliveryState): String = value.name

    @TypeConverter
    fun toDeliveryState(raw: String): ReminderDeliveryState =
        ReminderDeliveryState.entries.firstOrNull { it.name == raw }
            ?: ReminderDeliveryState.PENDING

    @TypeConverter
    fun fromScheduleState(value: ReminderScheduleState): String = value.name

    @TypeConverter
    fun toScheduleState(raw: String): ReminderScheduleState =
        ReminderScheduleState.entries.firstOrNull { it.name == raw }
            ?: ReminderScheduleState.NOT_SCHEDULED
}
