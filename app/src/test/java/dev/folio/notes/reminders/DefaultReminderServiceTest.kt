package dev.folio.notes.reminders

import dev.folio.notes.feature.reminders.domain.ReminderNoteSnapshot
import dev.folio.notes.feature.reminders.domain.ReminderStoreTx
import dev.folio.notes.feature.reminders.domain.DefaultReminderService
import dev.folio.notes.feature.reminders.domain.ReminderStore
import dev.folio.notes.feature.reminders.domain.NotificationController
import dev.folio.notes.feature.reminders.domain.AlarmScheduler
import dev.folio.notes.core.model.AlarmFireOutcome
import dev.folio.notes.core.model.FolioClock
import dev.folio.notes.core.model.LocalDateTimeResolution
import dev.folio.notes.core.model.NotificationAvailability
import dev.folio.notes.core.model.ReconcileTrigger
import dev.folio.notes.core.model.Reminder
import dev.folio.notes.core.model.ReminderDeliveryState
import dev.folio.notes.core.model.ReminderScheduleResult
import dev.folio.notes.core.model.ReminderScheduleState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import dev.folio.notes.feature.reminders.domain.StoredReminder
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

class DefaultReminderServiceTest {

    @Test
    fun resolveLocalDateTime_rejectsSpringForwardGap() {
        val harness = createHarness()
        val nyZone = ZoneId.of("America/New_York")
        // 2026-03-08 02:00 -> 03:00 spring forward in America/New_York
        val result = harness.service.resolveLocalDateTime(
            localDate = LocalDate.of(2026, 3, 8),
            localTime = LocalTime.of(2, 30),
            zoneId = nyZone,
        )
        assertEquals(
            LocalDateTimeResolution.NonExistentGap(nextValidTime = LocalTime.of(3, 0)),
            result,
        )
    }

    @Test
    fun resolveLocalDateTime_returnsBothInstantsForFallBackOverlap() {
        val harness = createHarness()
        val nyZone = ZoneId.of("America/New_York")
        // 2026-11-01 01:30 occurs twice in America/New_York: -04:00 (EDT) then -05:00 (EST)
        val result = harness.service.resolveLocalDateTime(
            localDate = LocalDate.of(2026, 11, 1),
            localTime = LocalTime.of(1, 30),
            zoneId = nyZone,
        )
        assertTrue(result is LocalDateTimeResolution.AmbiguousOverlap)
        val overlap = result as LocalDateTimeResolution.AmbiguousOverlap
        assertEquals(ZoneOffset.ofHours(-4), overlap.earlierOffset)
        assertEquals(ZoneOffset.ofHours(-5), overlap.laterOffset)
        assertEquals(3_600_000L, overlap.laterInstantEpochMillis - overlap.earlierInstantEpochMillis)
    }

    @Test
    fun resolveLocalDateTime_returnsUniqueForNormalDateTime() {
        val harness = createHarness()
        val madrid = ZoneId.of("Europe/Madrid")
        val result = harness.service.resolveLocalDateTime(
            localDate = LocalDate.of(2026, 6, 15),
            localTime = LocalTime.of(9, 0),
            zoneId = madrid,
        )
        assertTrue(result is LocalDateTimeResolution.Unique)
        val unique = result as LocalDateTimeResolution.Unique
        assertEquals(ZoneOffset.ofHours(2), unique.offset)
    }

    @Test
    fun scheduleReminder_validatesNoteStateAndPastTime() = runTest {
        val harness = createHarness(initialNow = 10_000L)
        harness.store.putNote(
            ReminderNoteSnapshot(id = "empty", displayTitle = "", hasContent = false, isTrashed = false),
        )
        harness.store.putNote(
            ReminderNoteSnapshot(id = "trashed", displayTitle = "T", hasContent = true, isTrashed = true),
        )
        harness.store.putNote(
            ReminderNoteSnapshot(id = "active", displayTitle = "Active", hasContent = true, isTrashed = false),
        )

        assertEquals(
            ReminderScheduleResult.NoteMissingOrEmpty,
            harness.service.scheduleReminder("missing", 20_000L, ZoneId.of("UTC")),
        )
        assertEquals(
            ReminderScheduleResult.NoteMissingOrEmpty,
            harness.service.scheduleReminder("empty", 20_000L, ZoneId.of("UTC")),
        )
        assertEquals(
            ReminderScheduleResult.NoteIsTrashed,
            harness.service.scheduleReminder("trashed", 20_000L, ZoneId.of("UTC")),
        )
        assertEquals(
            ReminderScheduleResult.TimeInPast,
            harness.service.scheduleReminder("active", 10_000L, ZoneId.of("UTC")),
        )
        assertEquals(
            ReminderScheduleResult.TimeInPast,
            harness.service.scheduleReminder("active", 9_999L, ZoneId.of("UTC")),
        )
        assertTrue(harness.scheduler.scheduled.isEmpty())
    }

    @Test
    fun replacingReminderInvalidatesOldVersionAndIgnoresStaleAlarmArrival() = runTest {
        val harness = createHarness(initialNow = 10_000L)
        harness.store.putNote(
            ReminderNoteSnapshot(id = "n1", displayTitle = "Comprar pan", hasContent = true, isTrashed = false),
        )

        val first = harness.service.scheduleReminder("n1", 20_000L, ZoneId.of("UTC"))
        assertTrue(first is ReminderScheduleResult.Scheduled)
        assertEquals(1L, (first as ReminderScheduleResult.Scheduled).reminder.scheduleVersion)

        val second = harness.service.scheduleReminder("n1", 30_000L, ZoneId.of("UTC"))
        assertTrue(second is ReminderScheduleResult.Scheduled)
        assertEquals(2L, (second as ReminderScheduleResult.Scheduled).reminder.scheduleVersion)

        // Old version alarm & notification were cancelled.
        assertEquals(listOf("n1" to 1L), harness.scheduler.cancelled)
        assertEquals(listOf("n1"), harness.notifications.cancelled)

        // Stale version 1 arrives late at t=25_000 -> must be ignored!
        harness.clock.now = 25_000L
        val staleOutcome = harness.service.onAlarmFired("n1", scheduleVersion = 1L)
        assertEquals(AlarmFireOutcome.IGNORED_STALE_VERSION, staleOutcome)
        assertTrue(harness.notifications.posted.isEmpty())

        // Version 2 arriving early at t=25_000 -> IGNORED_NOT_DUE_YET.
        assertEquals(
            AlarmFireOutcome.IGNORED_NOT_DUE_YET,
            harness.service.onAlarmFired("n1", scheduleVersion = 2L),
        )

        // Version 2 arrives on time at t=30_000 -> POSTED once!
        harness.clock.now = 30_000L
        assertEquals(
            AlarmFireOutcome.POSTED,
            harness.service.onAlarmFired("n1", scheduleVersion = 2L),
        )
        assertEquals(1, harness.notifications.posted.size)
        val reminderAfterFire = harness.service.observeReminder("n1").first()!!
        assertEquals(ReminderDeliveryState.NOTIFICATION_POSTED, reminderAfterFire.deliveryState)
        assertEquals(ReminderScheduleState.NOT_SCHEDULED, reminderAfterFire.scheduleState)
        assertTrue(reminderAfterFire.isOverdue(30_000L))

        // Duplicate fire of version 2 -> IGNORED_ALREADY_PROCESSED, no second notification!
        assertEquals(
            AlarmFireOutcome.IGNORED_ALREADY_PROCESSED,
            harness.service.onAlarmFired("n1", scheduleVersion = 2L),
        )
        assertEquals(1, harness.notifications.posted.size)
    }

    @Test
    fun twoNotesAtSameTimestampHaveDistinctPendingIntentKeysAndNotificationIds() = runTest {
        val harness = createHarness(initialNow = 10_000L)
        harness.store.putNote(
            ReminderNoteSnapshot(id = "note-alpha", displayTitle = "Alpha", hasContent = true, isTrashed = false),
        )
        harness.store.putNote(
            ReminderNoteSnapshot(id = "note-beta", displayTitle = "Beta", hasContent = true, isTrashed = false),
        )

        val sameTimestamp = 50_000L
        val r1 = (harness.service.scheduleReminder("note-alpha", sameTimestamp, ZoneId.of("UTC"))
            as ReminderScheduleResult.Scheduled).reminder
        val r2 = (harness.service.scheduleReminder("note-beta", sameTimestamp, ZoneId.of("UTC"))
            as ReminderScheduleResult.Scheduled).reminder

        assertNotEquals(
            ReminderIntents.alarmDataUriString(r1.noteId, r1.scheduleVersion),
            ReminderIntents.alarmDataUriString(r2.noteId, r2.scheduleVersion),
        )
        assertNotEquals(
            ReminderIntents.alarmRequestCode(r1.noteId, r1.scheduleVersion),
            ReminderIntents.alarmRequestCode(r2.noteId, r2.scheduleVersion),
        )
        assertNotEquals(
            ReminderIntents.notificationIdForNote(r1.noteId),
            ReminderIntents.notificationIdForNote(r2.noteId),
        )
        assertNotEquals(
            ReminderIntents.openNoteDataUriString(r1.noteId),
            ReminderIntents.openNoteDataUriString(r2.noteId),
        )

        harness.clock.now = sameTimestamp
        assertEquals(AlarmFireOutcome.POSTED, harness.service.onAlarmFired("note-alpha", r1.scheduleVersion))
        assertEquals(AlarmFireOutcome.POSTED, harness.service.onAlarmFired("note-beta", r2.scheduleVersion))
        assertEquals(listOf("note-alpha", "note-beta"), harness.notifications.posted.map { it.noteId })
    }

    @Test
    fun permissionDeniedSavesWithoutNotificationAndReconcilesWhenPermissionGranted() = runTest {
        val harness = createHarness(
            initialNow = 10_000L,
            availability = NotificationAvailability.PERMISSION_DENIED,
        )
        harness.store.putNote(
            ReminderNoteSnapshot(id = "n1", displayTitle = "Pagar alquiler", hasContent = true, isTrashed = false),
        )

        val result = harness.service.scheduleReminder("n1", 60_000L, ZoneId.of("UTC"))
        assertTrue(result is ReminderScheduleResult.SavedWithoutNotification)
        val saved = result as ReminderScheduleResult.SavedWithoutNotification
        assertEquals(NotificationAvailability.PERMISSION_DENIED, saved.availability)
        assertEquals(ReminderDeliveryState.PENDING, saved.reminder.deliveryState)
        assertEquals(ReminderScheduleState.BLOCKED_NO_PERMISSION, saved.reminder.scheduleState)
        assertTrue(harness.scheduler.scheduled.isEmpty())

        // User grants permission -> reconcile schedules the alarm!
        harness.notifications.currentAvailability = NotificationAvailability.AVAILABLE
        harness.service.reconcileReminders(ReconcileTrigger.NOTIFICATION_SETTINGS_CHANGED)

        val reconciled = harness.service.observeReminder("n1").first()!!
        assertEquals(ReminderDeliveryState.PENDING, reconciled.deliveryState)
        assertEquals(ReminderScheduleState.SCHEDULED, reconciled.scheduleState)
        assertEquals(1, harness.scheduler.scheduled.size)
        assertEquals(Triple("n1", 1L, 60_000L), harness.scheduler.scheduled.single())
    }

    @Test
    fun bootOrOfflineMissedReminderMarkedMissedOfflineWithoutDuplicateNotificationsOnRepeatedOpens() = runTest {
        val harness = createHarness(initialNow = 10_000L)
        harness.store.putNote(
            ReminderNoteSnapshot(id = "n1", displayTitle = "Cita médica", hasContent = true, isTrashed = false),
        )
        harness.service.scheduleReminder("n1", 20_000L, ZoneId.of("UTC"))

        // Device was powered off across trigger time.
        harness.clock.now = 45_000L
        harness.service.reconcileReminders(ReconcileTrigger.BOOT_COMPLETED)

        val afterBoot = harness.service.observeReminder("n1").first()!!
        assertEquals(ReminderDeliveryState.MISSED_OFFLINE, afterBoot.deliveryState)
        assertEquals(ReminderScheduleState.NOT_SCHEDULED, afterBoot.scheduleState)
        assertTrue(afterBoot.isOverdue(45_000L))
        assertTrue(harness.notifications.posted.isEmpty())

        // Repeated app opens do not post duplicate notifications or mutate deliveryState.
        harness.clock.now = 50_000L
        harness.service.reconcileReminders(ReconcileTrigger.APP_START)
        harness.clock.now = 60_000L
        harness.service.reconcileReminders(ReconcileTrigger.APP_START)

        val afterRepeats = harness.service.observeReminder("n1").first()!!
        assertEquals(ReminderDeliveryState.MISSED_OFFLINE, afterRepeats.deliveryState)
        assertEquals(ReminderScheduleState.NOT_SCHEDULED, afterRepeats.scheduleState)
        assertTrue(harness.notifications.posted.isEmpty())
    }

    @Test
    fun timezoneChangePreservesUtcInstant() = runTest {
        val nyZone = ZoneId.of("America/New_York")
        val madridZone = ZoneId.of("Europe/Madrid")
        val initialNow = 1_780_000_000_000L
        val targetInstant = initialNow + 3_600_000L

        val harness = createHarness(initialNow = initialNow, zone = nyZone)
        harness.store.putNote(
            ReminderNoteSnapshot(id = "n1", displayTitle = "Vuelo", hasContent = true, isTrashed = false),
        )

        harness.service.scheduleReminder("n1", targetInstant, nyZone)
        harness.scheduler.scheduled.clear()

        // Device travels to Europe/Madrid.
        harness.clock.zone = madridZone
        harness.service.reconcileReminders(ReconcileTrigger.TIME_OR_TIMEZONE_CHANGED)

        val reminder = harness.service.observeReminder("n1").first()!!
        assertEquals(targetInstant, reminder.triggerAtEpochMillis)
        assertEquals(nyZone.id, reminder.createdZoneId)
        assertEquals(listOf(Triple("n1", 1L, targetInstant)), harness.scheduler.scheduled)
    }

    @Test
    fun cancelReminderRemovesRowAndCancelsAlarmAndNotification() = runTest {
        val harness = createHarness(initialNow = 10_000L)
        harness.store.putNote(
            ReminderNoteSnapshot(id = "n1", displayTitle = "Nota", hasContent = true, isTrashed = false),
        )
        harness.service.scheduleReminder("n1", 20_000L, ZoneId.of("UTC"))

        harness.service.cancelReminder("n1")

        assertNull(harness.service.observeReminder("n1").first())
        assertEquals(listOf("n1" to 1L), harness.scheduler.cancelled)
        assertEquals(listOf("n1"), harness.notifications.cancelled)
    }

    @Test
    fun reconcileCleansUpRemindersForDeletedOrTrashedNotes() = runTest {
        val harness = createHarness(initialNow = 10_000L)
        harness.store.putNote(
            ReminderNoteSnapshot(id = "n-trashed", displayTitle = "Trashed", hasContent = true, isTrashed = false),
        )
        harness.store.putNote(
            ReminderNoteSnapshot(id = "n-deleted", displayTitle = "Deleted", hasContent = true, isTrashed = false),
        )
        harness.service.scheduleReminder("n-trashed", 30_000L, ZoneId.of("UTC"))
        harness.service.scheduleReminder("n-deleted", 40_000L, ZoneId.of("UTC"))

        // Simulate note trashed & note deleted out of band.
        harness.store.putNote(
            ReminderNoteSnapshot(id = "n-trashed", displayTitle = "Trashed", hasContent = true, isTrashed = true),
        )
        harness.store.removeNote("n-deleted")

        harness.service.reconcileReminders(ReconcileTrigger.APP_START)

        assertTrue(harness.service.observeAllReminders().first().isEmpty())
        assertTrue(harness.scheduler.cancelled.contains("n-trashed" to 1L))
        assertTrue(harness.scheduler.cancelled.contains("n-deleted" to 1L))
        assertTrue(harness.notifications.cancelled.contains("n-trashed"))
        assertTrue(harness.notifications.cancelled.contains("n-deleted"))
    }

    @Test
    fun onAlarmFiredWhenPermissionRevokedTransitionsToMissedOfflineBlocked() = runTest {
        val harness = createHarness(initialNow = 10_000L)
        harness.store.putNote(
            ReminderNoteSnapshot(id = "n1", displayTitle = "Recordatorio", hasContent = true, isTrashed = false),
        )
        harness.service.scheduleReminder("n1", 20_000L, ZoneId.of("UTC"))

        harness.notifications.currentAvailability = NotificationAvailability.NOTIFICATIONS_DISABLED
        harness.clock.now = 20_000L

        val outcome = harness.service.onAlarmFired("n1", scheduleVersion = 1L)
        assertEquals(AlarmFireOutcome.BLOCKED_NO_PERMISSION, outcome)
        assertTrue(harness.notifications.posted.isEmpty())

        val reminder = harness.service.observeReminder("n1").first()!!
        assertEquals(ReminderDeliveryState.MISSED_OFFLINE, reminder.deliveryState)
        assertEquals(ReminderScheduleState.BLOCKED_NO_PERMISSION, reminder.scheduleState)
        assertFalse(reminder.deliveryState == ReminderDeliveryState.NOTIFICATION_POSTED)
    }

    @Test
    fun earlyDeliveryLeavesMainPendingAndRejectsDuplicateDelivery() = runTest {
        val harness = createHarness()
        harness.store.putNote(ReminderNoteSnapshot("n1", "Task", true, false))
        harness.service.scheduleReminder("n1", 130_000L, ZoneId.of("UTC"), earlyMinutes = 1)
        assertEquals(setOf(70_000L, 130_000L), harness.scheduler.scheduled.map { it.third }.toSet())
        harness.clock.now = 70_000L
        assertEquals(AlarmFireOutcome.POSTED, harness.service.onAlarmFired("n1", 1L, early = true))
        assertEquals(AlarmFireOutcome.IGNORED_ALREADY_PROCESSED, harness.service.onAlarmFired("n1", 1L, early = true))
        assertEquals(ReminderDeliveryState.PENDING, harness.service.observeReminder("n1").first()!!.deliveryState)
        harness.clock.now = 130_000L
        assertEquals(AlarmFireOutcome.POSTED, harness.service.onAlarmFired("n1", 1L))
    }

    @Test
    fun lateEarlyAlarmCannotConsumeMain() = runTest {
        val harness = createHarness()
        harness.store.putNote(ReminderNoteSnapshot("n1", "Task", true, false))
        harness.service.scheduleReminder("n1", 130_000L, ZoneId.of("UTC"), earlyMinutes = 1)
        harness.clock.now = 140_000L
        assertEquals(AlarmFireOutcome.IGNORED_STALE_VERSION, harness.service.onAlarmFired("n1", 1L, early = true))
        assertTrue(harness.notifications.posted.isEmpty())
        assertEquals(AlarmFireOutcome.POSTED, harness.service.onAlarmFired("n1", 1L))
    }

    @Test
    fun startupReconciliationCannotConsumeAnInFlightAlarm() = runTest {
        val harness = createHarness()
        harness.store.putNote(ReminderNoteSnapshot("n1", "Task", true, false))
        harness.service.scheduleReminder("n1", 130_000L, ZoneId.of("UTC"), earlyMinutes = 1)
        harness.clock.now = 74_000L
        harness.service.reconcileReminders(ReconcileTrigger.APP_START)
        assertEquals(AlarmFireOutcome.POSTED, harness.service.onAlarmFired("n1", 1L, early = true))
        harness.clock.now = 140_000L
        harness.service.reconcileReminders(ReconcileTrigger.APP_START)
        assertEquals(AlarmFireOutcome.POSTED, harness.service.onAlarmFired("n1", 1L))
    }

    @Test
    fun savingDeliveredEarlyIntervalKeepsDeliveryHistory() = runTest {
        val h = createHarness()
        h.store.putNote(ReminderNoteSnapshot("n1", "Task", true, false))
        h.service.scheduleReminder("n1", 130_000L, ZoneId.of("UTC"), 1)
        h.clock.now = 70_000L
        h.service.onAlarmFired("n1", 1L, early = true)
        h.service.scheduleReminder("n1", 130_000L, ZoneId.of("UTC"), 1)
        assertEquals(ReminderDeliveryState.NOTIFICATION_POSTED, h.service.observeReminder("n1").first()!!.earlyDeliveryState)
    }

    @Test
    fun failedRegistrationRemainsRetryableAndReconciliationRecovers() = runTest {
        val h = createHarness()
        h.store.putNote(ReminderNoteSnapshot("n1", "Task", true, false))
        h.scheduler.failRegistration = true
        assertTrue(h.service.scheduleReminder("n1", 130_000L, ZoneId.of("UTC"), 1) is ReminderScheduleResult.Error)
        h.service.reconcileReminders(ReconcileTrigger.MANUAL)
        assertEquals(ReminderScheduleState.NOT_SCHEDULED, h.service.observeReminder("n1").first()!!.scheduleState)
        h.scheduler.failRegistration = false
        h.service.reconcileReminders(ReconcileTrigger.MANUAL)
        assertEquals(ReminderScheduleState.SCHEDULED, h.service.observeReminder("n1").first()!!.scheduleState)
        assertEquals(setOf(70_000L, 130_000L), h.scheduler.scheduled.map { it.third }.toSet())
    }

    private fun createHarness(
        initialNow: Long = 10_000L,
        zone: ZoneId = ZoneId.of("UTC"),
        availability: NotificationAvailability = NotificationAvailability.AVAILABLE,
    ): TestHarness {
        val clock = FakeClock(initialNow, zone)
        val store = InMemoryReminderStore()
        val scheduler = FakeAlarmScheduler()
        val notifications = FakeNotificationController(availability)
        val service = DefaultReminderService(
            store = store,
            newScheduleVersion = { 1L },
            alarmScheduler = scheduler,
            notificationController = notifications,
            clock = clock,
        )
        return TestHarness(clock, store, scheduler, notifications, service)
    }

    private data class TestHarness(
        val clock: FakeClock,
        val store: InMemoryReminderStore,
        val scheduler: FakeAlarmScheduler,
        val notifications: FakeNotificationController,
        val service: DefaultReminderService,
    )

    private class FakeClock(
        var now: Long,
        var zone: ZoneId,
    ) : FolioClock {
        override fun nowEpochMillis(): Long = now
        override fun zoneId(): ZoneId = zone
    }

    private class FakeAlarmScheduler : AlarmScheduler {
        var failRegistration = false
        val scheduled = mutableListOf<Triple<String, Long, Long>>()
        val cancelled = mutableListOf<Pair<String, Long>>()

        override fun scheduleInexact(noteId: String, scheduleVersion: Long, triggerAtEpochMillis: Long, early: Boolean) {
            check(!failRegistration)
            scheduled += Triple(noteId, scheduleVersion, triggerAtEpochMillis)
        }

        override fun cancel(noteId: String, scheduleVersion: Long) {
            cancelled += noteId to scheduleVersion
        }
    }

    private data class PostedNotification(
        val noteId: String,
        val noteTitle: String,
        val triggerAtEpochMillis: Long,
    )

    private class FakeNotificationController(
        var currentAvailability: NotificationAvailability,
    ) : NotificationController {
        var channelEnsuredCount = 0
        val posted = mutableListOf<PostedNotification>()
        val cancelled = mutableListOf<String>()

        override fun ensureChannel() {
            channelEnsuredCount++
        }

        override fun getAvailability(): NotificationAvailability = currentAvailability

        override fun showReminderNotification(
            noteId: String,
            noteTitle: String,
            triggerAtEpochMillis: Long,
            early: Boolean,
            isPrivate: Boolean,
        ): Boolean {
            posted += PostedNotification(noteId, noteTitle, triggerAtEpochMillis)
            return true
        }

        override fun cancelNotification(noteId: String) {
            cancelled += noteId
        }
    }

    private class InMemoryReminderStore : ReminderStore {
        private val mutex = Mutex()
        private val notes = mutableMapOf<String, ReminderNoteSnapshot>()
        private val reminders = MutableStateFlow<Map<String, Reminder>>(emptyMap())

        fun putNote(snapshot: ReminderNoteSnapshot) {
            notes[snapshot.id] = snapshot
        }

        fun removeNote(noteId: String) {
            notes.remove(noteId)
        }

        override fun observeReminder(noteId: String): Flow<Reminder?> =
            reminders.map { it[noteId] }

        override fun observeAllReminders(): Flow<List<Reminder>> =
            reminders.map { map ->
                map.values.sortedWith(compareBy<Reminder> { it.triggerAtEpochMillis }.thenBy { it.noteId })
            }

        override suspend fun <T> runInTransaction(block: suspend ReminderStoreTx.() -> T): T =
            mutex.withLock {
                val tx = object : ReminderStoreTx {
                    override suspend fun getNoteSnapshot(noteId: String): ReminderNoteSnapshot? =
                        notes[noteId]

                    override suspend fun getReminder(noteId: String): Reminder? =
                        reminders.value[noteId]

                    override suspend fun getRemindersForReconciliation(): List<StoredReminder> =
                        reminders.value.values.sortedWith(
                            compareBy<Reminder> { it.triggerAtEpochMillis }.thenBy { it.noteId },
                        ).map { StoredReminder(it, notes[it.noteId]?.isTrashed == false) }

                    override suspend fun upsertReminder(reminder: Reminder) {
                        reminders.value = reminders.value + (reminder.noteId to reminder)
                    }

                    override suspend fun deleteReminder(noteId: String) {
                        reminders.value = reminders.value - noteId
                    }
                }
                tx.block()
            }
    }
}
