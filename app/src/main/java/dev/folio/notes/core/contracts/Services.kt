package dev.folio.notes.core.contracts

import dev.folio.notes.core.model.AppFont
import dev.folio.notes.core.model.AlarmFireOutcome
import dev.folio.notes.core.model.AppearanceSettings
import dev.folio.notes.core.model.ContentDensity
import dev.folio.notes.core.model.EditorTextSize
import dev.folio.notes.core.model.LibraryLayoutMode
import dev.folio.notes.core.model.LocalDateTimeResolution
import dev.folio.notes.core.model.ManualPalette
import dev.folio.notes.core.model.NotificationAvailability
import dev.folio.notes.core.model.ReconcileTrigger
import dev.folio.notes.core.model.Reminder
import dev.folio.notes.core.model.ReminderScheduleResult
import dev.folio.notes.core.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

interface ReminderService {
    fun observeReminder(noteId: String): Flow<Reminder?>
    fun observeAllReminders(): Flow<List<Reminder>>
    fun observeNotificationAvailability(): StateFlow<NotificationAvailability>
    fun refreshNotificationAvailability(): NotificationAvailability

    fun resolveLocalDateTime(
        localDate: LocalDate,
        localTime: LocalTime,
        zoneId: ZoneId,
    ): LocalDateTimeResolution

    suspend fun scheduleReminder(
        noteId: String,
        triggerAtEpochMillis: Long,
        createdZoneId: ZoneId,
        earlyMinutes: Int? = null,
    ): ReminderScheduleResult

    suspend fun cancelReminder(noteId: String)
    suspend fun reconcileReminders(trigger: ReconcileTrigger)
    suspend fun onAlarmFired(noteId: String, scheduleVersion: Long, early: Boolean = false): AlarmFireOutcome
}

interface AppearanceStore {
    val settings: StateFlow<AppearanceSettings>
    val isLoaded: StateFlow<Boolean>
    val loadError: StateFlow<String?>

    suspend fun retryLoad()
    suspend fun setFont(font: AppFont)
    suspend fun setThemeMode(mode: ThemeMode)
    suspend fun setUseDynamicColor(enabled: Boolean)
    suspend fun setManualPalette(palette: ManualPalette)
    suspend fun setLayoutMode(mode: LibraryLayoutMode)
    suspend fun setDensity(density: ContentDensity)
    suspend fun setEditorTextSize(size: EditorTextSize)
    suspend fun setReduceMotion(enabled: Boolean)
    suspend fun setHapticsEnabled(enabled: Boolean)

    /** Restores visual preferences only. Accessibility preferences are kept. */
    suspend fun resetAppearance()
}
