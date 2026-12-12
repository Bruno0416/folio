package dev.folio.notes.reminders

import dev.folio.notes.core.contracts.ReminderService
import dev.folio.notes.core.model.AlarmFireOutcome
import dev.folio.notes.core.model.FolioClock
import dev.folio.notes.core.model.LocalDateTimeResolution
import dev.folio.notes.core.model.NotificationAvailability
import dev.folio.notes.core.model.ReconcileTrigger
import dev.folio.notes.core.model.Reminder
import dev.folio.notes.core.model.ReminderDeliveryState
import dev.folio.notes.core.model.ReminderScheduleResult
import dev.folio.notes.core.model.ReminderScheduleState
import dev.folio.notes.data.db.FolioDatabase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

class DefaultReminderService(
    private val store: ReminderStore,
    private val alarmScheduler: AlarmScheduler,
    private val notificationController: NotificationController,
    private val clock: FolioClock,
) : ReminderService {

    constructor(
        database: FolioDatabase,
        alarmScheduler: AlarmScheduler,
        notificationController: NotificationController,
        clock: FolioClock,
    ) : this(
        store = RoomReminderStore(database),
        alarmScheduler = alarmScheduler,
        notificationController = notificationController,
        clock = clock,
    )

    private val _notificationAvailability = MutableStateFlow(notificationController.getAvailability())

    override fun observeReminder(noteId: String): Flow<Reminder?> =
        store.observeReminder(noteId)

    override fun observeAllReminders(): Flow<List<Reminder>> =
        store.observeAllReminders()

    override fun observeNotificationAvailability(): StateFlow<NotificationAvailability> =
        _notificationAvailability.asStateFlow()

    override fun refreshNotificationAvailability(): NotificationAvailability {
        val current = notificationController.getAvailability()
        _notificationAvailability.value = current
        return current
    }

    override fun resolveLocalDateTime(
        localDate: LocalDate,
        localTime: LocalTime,
        zoneId: ZoneId,
    ): LocalDateTimeResolution {
        val localDateTime = LocalDateTime.of(localDate, localTime)
        val rules = zoneId.rules
        val transition = rules.getTransition(localDateTime)
        return when {
            transition != null && transition.isGap -> {
                LocalDateTimeResolution.NonExistentGap(
                    nextValidTime = transition.dateTimeAfter.toLocalTime(),
                )
            }
            transition != null && transition.isOverlap -> {
                val earlierOffset = transition.offsetBefore
                val laterOffset = transition.offsetAfter
                LocalDateTimeResolution.AmbiguousOverlap(
                    earlierInstantEpochMillis = localDateTime.toInstant(earlierOffset).toEpochMilli(),
                    earlierOffset = earlierOffset,
                    laterInstantEpochMillis = localDateTime.toInstant(laterOffset).toEpochMilli(),
                    laterOffset = laterOffset,
                )
            }
            else -> {
                val offset = rules.getOffset(localDateTime)
                LocalDateTimeResolution.Unique(
                    instantEpochMillis = localDateTime.toInstant(offset).toEpochMilli(),
                    offset = offset,
                )
            }
        }
    }

    override suspend fun scheduleReminder(
        noteId: String,
        triggerAtEpochMillis: Long,
        createdZoneId: ZoneId,
    ): ReminderScheduleResult {
        return try {
            val availability = refreshNotificationAvailability()
            val outcome = store.runInTransaction {
                val note = getNoteSnapshot(noteId)
                if (note == null || !note.hasContent) {
                    return@runInTransaction ScheduleTxOutcome.Rejected(
                        ReminderScheduleResult.NoteMissingOrEmpty,
                    )
                }
                if (note.isTrashed) {
                    return@runInTransaction ScheduleTxOutcome.Rejected(
                        ReminderScheduleResult.NoteIsTrashed,
                    )
                }
                if (triggerAtEpochMillis <= clock.nowEpochMillis()) {
                    return@runInTransaction ScheduleTxOutcome.Rejected(
                        ReminderScheduleResult.TimeInPast,
                    )
                }

                val previous = getReminder(noteId)
                val nextVersion = (previous?.scheduleVersion ?: 0L) + 1L
                val scheduleState = if (availability == NotificationAvailability.AVAILABLE) {
                    ReminderScheduleState.SCHEDULED
                } else {
                    ReminderScheduleState.BLOCKED_NO_PERMISSION
                }
                val reminder = Reminder(
                    noteId = noteId,
                    triggerAtEpochMillis = triggerAtEpochMillis,
                    createdZoneId = createdZoneId.id,
                    scheduleVersion = nextVersion,
                    deliveryState = ReminderDeliveryState.PENDING,
                    scheduleState = scheduleState,
                )
                upsertReminder(reminder)
                ScheduleTxOutcome.Saved(
                    reminder = reminder,
                    previousVersion = previous?.scheduleVersion,
                )
            }

            when (outcome) {
                is ScheduleTxOutcome.Rejected -> outcome.result
                is ScheduleTxOutcome.Saved -> {
                    if (outcome.previousVersion != null) {
                        alarmScheduler.cancel(noteId, outcome.previousVersion)
                        notificationController.cancelNotification(noteId)
                    }
                    if (availability == NotificationAvailability.AVAILABLE) {
                        notificationController.ensureChannel()
                        alarmScheduler.scheduleInexact(
                            noteId = outcome.reminder.noteId,
                            scheduleVersion = outcome.reminder.scheduleVersion,
                            triggerAtEpochMillis = outcome.reminder.triggerAtEpochMillis,
                        )
                        ReminderScheduleResult.Scheduled(outcome.reminder)
                    } else {
                        ReminderScheduleResult.SavedWithoutNotification(
                            reminder = outcome.reminder,
                            availability = availability,
                        )
                    }
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            ReminderScheduleResult.Error(t.message ?: t::class.simpleName.orEmpty())
        }
    }

    override suspend fun cancelReminder(noteId: String) {
        val removed = store.runInTransaction {
            val existing = getReminder(noteId)
            if (existing != null) {
                deleteReminder(noteId)
            }
            existing
        }
        if (removed != null) {
            alarmScheduler.cancel(removed.noteId, removed.scheduleVersion)
        }
        notificationController.cancelNotification(noteId)
    }

    override suspend fun reconcileReminders(trigger: ReconcileTrigger) {
        val availability = refreshNotificationAvailability()
        val now = clock.nowEpochMillis()
        val plan = store.runInTransaction {
            val alarmsToCancel = mutableListOf<Pair<String, Long>>()
            val notificationsToCancel = mutableListOf<String>()
            val alarmsToSchedule = mutableListOf<Reminder>()

            for (reminder in getAllReminders()) {
                val note = getNoteSnapshot(reminder.noteId)
                if (note == null || note.isTrashed) {
                    deleteReminder(reminder.noteId)
                    alarmsToCancel += reminder.noteId to reminder.scheduleVersion
                    notificationsToCancel += reminder.noteId
                    continue
                }

                if (reminder.triggerAtEpochMillis <= now) {
                    if (reminder.deliveryState == ReminderDeliveryState.PENDING) {
                        upsertReminder(
                            reminder.copy(
                                deliveryState = ReminderDeliveryState.MISSED_OFFLINE,
                                scheduleState = ReminderScheduleState.NOT_SCHEDULED,
                            ),
                        )
                        alarmsToCancel += reminder.noteId to reminder.scheduleVersion
                    } else if (reminder.scheduleState != ReminderScheduleState.NOT_SCHEDULED) {
                        upsertReminder(
                            reminder.copy(
                                scheduleState = ReminderScheduleState.NOT_SCHEDULED,
                            ),
                        )
                        alarmsToCancel += reminder.noteId to reminder.scheduleVersion
                    }
                } else {
                    if (reminder.deliveryState == ReminderDeliveryState.PENDING) {
                        if (availability == NotificationAvailability.AVAILABLE) {
                            val updated = if (reminder.scheduleState != ReminderScheduleState.SCHEDULED) {
                                reminder.copy(scheduleState = ReminderScheduleState.SCHEDULED).also {
                                    upsertReminder(it)
                                }
                            } else {
                                reminder
                            }
                            alarmsToSchedule += updated
                        } else {
                            if (reminder.scheduleState != ReminderScheduleState.BLOCKED_NO_PERMISSION) {
                                upsertReminder(
                                    reminder.copy(
                                        scheduleState = ReminderScheduleState.BLOCKED_NO_PERMISSION,
                                    ),
                                )
                            }
                            alarmsToCancel += reminder.noteId to reminder.scheduleVersion
                        }
                    }
                }
            }

            ReconcilePlan(
                alarmsToCancel = alarmsToCancel,
                notificationsToCancel = notificationsToCancel,
                alarmsToSchedule = alarmsToSchedule,
            )
        }

        for ((noteId, version) in plan.alarmsToCancel) {
            alarmScheduler.cancel(noteId, version)
        }
        for (noteId in plan.notificationsToCancel) {
            notificationController.cancelNotification(noteId)
        }
        if (plan.alarmsToSchedule.isNotEmpty()) {
            notificationController.ensureChannel()
            for (reminder in plan.alarmsToSchedule) {
                alarmScheduler.scheduleInexact(
                    noteId = reminder.noteId,
                    scheduleVersion = reminder.scheduleVersion,
                    triggerAtEpochMillis = reminder.triggerAtEpochMillis,
                )
            }
        }
    }

    override suspend fun onAlarmFired(noteId: String, scheduleVersion: Long): AlarmFireOutcome {
        val decision = store.runInTransaction {
            val reminder = getReminder(noteId)
                ?: return@runInTransaction FireDecision.Ignore(
                    AlarmFireOutcome.IGNORED_MISSING_OR_TRASHED,
                )

            val note = getNoteSnapshot(noteId)
            if (note == null || note.isTrashed) {
                deleteReminder(noteId)
                return@runInTransaction FireDecision.CleanupAndIgnore(
                    outcome = AlarmFireOutcome.IGNORED_MISSING_OR_TRASHED,
                    versionToCancel = reminder.scheduleVersion,
                )
            }

            if (reminder.scheduleVersion != scheduleVersion) {
                return@runInTransaction FireDecision.Ignore(
                    AlarmFireOutcome.IGNORED_STALE_VERSION,
                )
            }

            if (reminder.deliveryState != ReminderDeliveryState.PENDING) {
                return@runInTransaction FireDecision.Ignore(
                    AlarmFireOutcome.IGNORED_ALREADY_PROCESSED,
                )
            }

            if (reminder.triggerAtEpochMillis > clock.nowEpochMillis()) {
                return@runInTransaction FireDecision.Ignore(
                    AlarmFireOutcome.IGNORED_NOT_DUE_YET,
                )
            }

            val availability = refreshNotificationAvailability()
            if (availability != NotificationAvailability.AVAILABLE) {
                upsertReminder(
                    reminder.copy(
                        deliveryState = ReminderDeliveryState.MISSED_OFFLINE,
                        scheduleState = ReminderScheduleState.BLOCKED_NO_PERMISSION,
                    ),
                )
                return@runInTransaction FireDecision.Ignore(
                    AlarmFireOutcome.BLOCKED_NO_PERMISSION,
                )
            }

            upsertReminder(
                reminder.copy(
                    deliveryState = ReminderDeliveryState.NOTIFICATION_POSTED,
                    scheduleState = ReminderScheduleState.NOT_SCHEDULED,
                ),
            )
            FireDecision.Post(
                noteTitle = note.displayTitle,
                triggerAtEpochMillis = reminder.triggerAtEpochMillis,
            )
        }

        return when (decision) {
            is FireDecision.Ignore -> decision.outcome
            is FireDecision.CleanupAndIgnore -> {
                alarmScheduler.cancel(noteId, decision.versionToCancel)
                notificationController.cancelNotification(noteId)
                decision.outcome
            }
            is FireDecision.Post -> {
                notificationController.showReminderNotification(
                    noteId = noteId,
                    noteTitle = decision.noteTitle,
                    triggerAtEpochMillis = decision.triggerAtEpochMillis,
                )
                AlarmFireOutcome.POSTED
            }
        }
    }

    private sealed interface ScheduleTxOutcome {
        data class Rejected(val result: ReminderScheduleResult) : ScheduleTxOutcome
        data class Saved(
            val reminder: Reminder,
            val previousVersion: Long?,
        ) : ScheduleTxOutcome
    }

    private data class ReconcilePlan(
        val alarmsToCancel: List<Pair<String, Long>>,
        val notificationsToCancel: List<String>,
        val alarmsToSchedule: List<Reminder>,
    )

    private sealed interface FireDecision {
        data class Ignore(val outcome: AlarmFireOutcome) : FireDecision
        data class CleanupAndIgnore(
            val outcome: AlarmFireOutcome,
            val versionToCancel: Long,
        ) : FireDecision
        data class Post(
            val noteTitle: String,
            val triggerAtEpochMillis: Long,
        ) : FireDecision
    }
}
