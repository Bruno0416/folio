package dev.folio.notes.feature.reminders.domain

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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.random.Random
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
    private val newScheduleVersion: () -> Long = { Random.nextLong(1, Long.MAX_VALUE / 2) },
) : ReminderService {

    private val operations = Mutex()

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
        earlyMinutes: Int?,
    ): ReminderScheduleResult = operations.withLock {
        require(earlyMinutes == null || earlyMinutes > 0)
        try {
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
                val nextVersion = previous?.let { Math.addExact(it.scheduleVersion, 1L) } ?: newScheduleVersion()
                val scheduleState = if (availability == NotificationAvailability.AVAILABLE) {
                    ReminderScheduleState.NOT_SCHEDULED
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
                    earlyMinutes = earlyMinutes,
                    earlyDeliveryState = earlyMinutes?.let {
                        if (previous?.triggerAtEpochMillis == triggerAtEpochMillis && previous.earlyMinutes == it &&
                            previous.earlyDeliveryState == ReminderDeliveryState.NOTIFICATION_POSTED) {
                            ReminderDeliveryState.NOTIFICATION_POSTED
                        } else if (triggerAtEpochMillis - it * 60_000L > clock.nowEpochMillis()) {
                            ReminderDeliveryState.PENDING
                        } else {
                            ReminderDeliveryState.MISSED_OFFLINE
                        }
                    },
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
                        if (registerAlarms(outcome.reminder)) {
                            ReminderScheduleResult.Scheduled(outcome.reminder.copy(scheduleState = ReminderScheduleState.SCHEDULED))
                        } else {
                            ReminderScheduleResult.Error("Alarm registration failed")
                        }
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

    override suspend fun cancelReminder(noteId: String): Unit = operations.withLock {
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

    override suspend fun reconcileReminders(trigger: ReconcileTrigger): Unit = operations.withLock {
        val availability = refreshNotificationAvailability()
        val now = clock.nowEpochMillis()
        val plan = store.runInTransaction {
            val alarmsToCancel = mutableListOf<Pair<String, Long>>()
            val notificationsToCancel = mutableListOf<String>()
            val alarmsToSchedule = mutableListOf<Reminder>()

            for ((stored, hasLiveNote) in getRemindersForReconciliation()) {
                val minutes = stored.earlyMinutes
                // An inexact broadcast can start the process after its deadline. App
                // startup must not consume that broadcast before the receiver runs.
                val alarmWasLost = trigger == ReconcileTrigger.BOOT_COMPLETED ||
                    stored.scheduleState != ReminderScheduleState.SCHEDULED ||
                    availability != NotificationAvailability.AVAILABLE
                val reminder = if (alarmWasLost && minutes != null && stored.earlyDeliveryState == ReminderDeliveryState.PENDING &&
                    now >= stored.triggerAtEpochMillis - minutes * 60_000L
                ) {
                    stored.copy(earlyDeliveryState = ReminderDeliveryState.MISSED_OFFLINE).also { upsertReminder(it) }
                } else stored
                if (!hasLiveNote) {
                    deleteReminder(reminder.noteId)
                    alarmsToCancel += reminder.noteId to reminder.scheduleVersion
                    notificationsToCancel += reminder.noteId
                    continue
                }

                if (reminder.triggerAtEpochMillis <= now) {
                    if (!alarmWasLost && reminder.deliveryState == ReminderDeliveryState.PENDING) {
                        alarmsToSchedule += reminder
                        continue
                    }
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
                            alarmsToSchedule += reminder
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
        for (reminder in plan.alarmsToSchedule) registerAlarms(reminder)
    }

    private suspend fun registerAlarms(reminder: Reminder): Boolean {
        val registered = try {
            notificationController.ensureChannel()
            alarmScheduler.scheduleInexact(reminder.noteId, reminder.scheduleVersion,
                maxOf(clock.nowEpochMillis(), reminder.triggerAtEpochMillis))
            scheduleEarlyIfPending(reminder)
            true
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: RuntimeException) {
            // A partial registration can still deliver its valid main alarm. The
            // next reconciliation retries both PendingIntents with the same identity.
            false
        }
        val state = if (registered) ReminderScheduleState.SCHEDULED else ReminderScheduleState.NOT_SCHEDULED
        if (reminder.scheduleState != state) {
            store.runInTransaction {
                val current = getReminder(reminder.noteId)
                if (current?.scheduleVersion == reminder.scheduleVersion) upsertReminder(current.copy(scheduleState = state))
            }
        }
        return registered
    }

    private fun scheduleEarlyIfPending(reminder: Reminder) {
        val minutes = reminder.earlyMinutes ?: return
        val earlyTime = reminder.triggerAtEpochMillis - minutes * 60_000L
        val now = clock.nowEpochMillis()
        if (reminder.earlyDeliveryState == ReminderDeliveryState.PENDING && now < reminder.triggerAtEpochMillis) {
            alarmScheduler.scheduleInexact(reminder.noteId, reminder.scheduleVersion, maxOf(now, earlyTime), early = true)
        }
    }

    override suspend fun onAlarmFired(noteId: String, scheduleVersion: Long, early: Boolean): AlarmFireOutcome = operations.withLock {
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

            if (early && reminder.earlyDeliveryState != ReminderDeliveryState.PENDING) {
                return@runInTransaction FireDecision.Ignore(AlarmFireOutcome.IGNORED_ALREADY_PROCESSED)
            }
            val now = clock.nowEpochMillis()
            val due = if (early) {
                if (now >= reminder.triggerAtEpochMillis || reminder.earlyMinutes == null) {
                    upsertReminder(reminder.copy(earlyDeliveryState = ReminderDeliveryState.MISSED_OFFLINE))
                    return@runInTransaction FireDecision.Ignore(AlarmFireOutcome.IGNORED_STALE_VERSION)
                }
                reminder.triggerAtEpochMillis - reminder.earlyMinutes * 60_000L
            } else reminder.triggerAtEpochMillis
            if (due > now) {
                return@runInTransaction FireDecision.Ignore(
                    AlarmFireOutcome.IGNORED_NOT_DUE_YET,
                )
            }

            val availability = refreshNotificationAvailability()
            if (availability != NotificationAvailability.AVAILABLE ||
                !notificationController.showReminderNotification(
                    noteId, if (note.isPrivate) "" else note.displayTitle, reminder.triggerAtEpochMillis, early, note.isPrivate,
                )
            ) {
                refreshNotificationAvailability()
                upsertReminder(
                    if (early) reminder.copy(earlyDeliveryState = ReminderDeliveryState.MISSED_OFFLINE) else reminder.copy(
                        deliveryState = ReminderDeliveryState.MISSED_OFFLINE,
                        scheduleState = ReminderScheduleState.BLOCKED_NO_PERMISSION,
                    ),
                )
                return@runInTransaction FireDecision.Ignore(
                    AlarmFireOutcome.BLOCKED_NO_PERMISSION,
                )
            }

            upsertReminder(
                if (early) reminder.copy(earlyDeliveryState = ReminderDeliveryState.NOTIFICATION_POSTED) else reminder.copy(
                    earlyDeliveryState = if (reminder.earlyDeliveryState == ReminderDeliveryState.PENDING) ReminderDeliveryState.MISSED_OFFLINE else reminder.earlyDeliveryState,
                    deliveryState = ReminderDeliveryState.NOTIFICATION_POSTED,
                    scheduleState = ReminderScheduleState.NOT_SCHEDULED,
                ),
            )
            FireDecision.Posted
        }

        when (decision) {
            is FireDecision.Ignore -> decision.outcome
            is FireDecision.CleanupAndIgnore -> {
                alarmScheduler.cancel(noteId, decision.versionToCancel)
                notificationController.cancelNotification(noteId)
                decision.outcome
            }
            FireDecision.Posted -> AlarmFireOutcome.POSTED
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
        data object Posted : FireDecision
    }
}
