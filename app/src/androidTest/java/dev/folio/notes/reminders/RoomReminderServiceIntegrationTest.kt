package dev.folio.notes.reminders

import dev.folio.notes.feature.reminders.domain.DefaultReminderService
import dev.folio.notes.feature.reminders.data.RoomReminderStore
import dev.folio.notes.feature.reminders.domain.NotificationController
import dev.folio.notes.feature.reminders.domain.AlarmScheduler
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.folio.notes.core.model.AlarmFireOutcome
import dev.folio.notes.core.model.FolioClock
import dev.folio.notes.core.model.NotificationAvailability
import dev.folio.notes.core.model.ReconcileTrigger
import dev.folio.notes.core.model.ReminderDeliveryState
import dev.folio.notes.core.model.ReminderScheduleResult
import dev.folio.notes.core.model.ReminderScheduleState
import dev.folio.notes.data.db.FolioDatabase
import dev.folio.notes.data.db.NoteEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.ZoneId

@RunWith(AndroidJUnit4::class)
class RoomReminderServiceIntegrationTest {

    private lateinit var database: FolioDatabase
    private lateinit var clock: MutableClock
    private lateinit var scheduler: RecordingAlarmScheduler
    private lateinit var notifications: RecordingNotificationController
    private lateinit var service: DefaultReminderService

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, FolioDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        clock = MutableClock(10_000L)
        scheduler = RecordingAlarmScheduler()
        notifications = RecordingNotificationController()
        service = DefaultReminderService(
            store = RoomReminderStore(database),
            newScheduleVersion = { 1L },
            alarmScheduler = scheduler,
            notificationController = notifications,
            clock = clock,
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun roomBackedScheduleFireAndReconcileAreAtomicAndConsistent() = runTest {
        database.noteDao().insertNote(
            NoteEntity(
                id = "n1",
                title = "",
                bodyMarkdown = "Primera línea derivada",
                previewText = "Primera línea derivada",
                searchKey = "primera linea derivada",
                folderId = null,
                createdAtEpochMillis = 1_000L,
                contentUpdatedAtEpochMillis = 1_000L,
                isPinned = false,
                isFavorite = false,
                isArchived = false,
                isTrashed = false,
                trashedAtEpochMillis = null,
                wasArchivedBeforeTrash = false,
                completedTasks = 0,
                totalTasks = 0,
            ),
        )

        val scheduled = service.scheduleReminder("n1", 25_000L, ZoneId.of("UTC"))
        assertTrue(scheduled is ReminderScheduleResult.Scheduled)

        clock.now = 25_000L
        assertEquals(AlarmFireOutcome.POSTED, service.onAlarmFired("n1", 1L))
        assertEquals(listOf("Primera línea derivada"), notifications.postedTitles)

        val stored = service.observeReminder("n1").first()!!
        assertEquals(ReminderDeliveryState.NOTIFICATION_POSTED, stored.deliveryState)
        assertEquals(ReminderScheduleState.NOT_SCHEDULED, stored.scheduleState)

        // Second fire is ignored cleanly.
        assertEquals(AlarmFireOutcome.IGNORED_ALREADY_PROCESSED, service.onAlarmFired("n1", 1L))
        assertEquals(1, notifications.postedTitles.size)

        // Reconcile leaves NOTIFICATION_POSTED untouched without duplicate notification.
        service.reconcileReminders(ReconcileTrigger.APP_START)
        assertEquals(1, notifications.postedTitles.size)
    }

    private class MutableClock(var now: Long) : FolioClock {
        override fun nowEpochMillis(): Long = now
        override fun zoneId(): ZoneId = ZoneId.of("UTC")
    }

    private class RecordingAlarmScheduler : AlarmScheduler {
        val scheduled = mutableListOf<Triple<String, Long, Long>>()
        val cancelled = mutableListOf<Pair<String, Long>>()

        override fun scheduleInexact(noteId: String, scheduleVersion: Long, triggerAtEpochMillis: Long, early: Boolean) {
            scheduled += Triple(noteId, scheduleVersion, triggerAtEpochMillis)
        }

        override fun cancel(noteId: String, scheduleVersion: Long) {
            cancelled += noteId to scheduleVersion
        }
    }

    private class RecordingNotificationController : NotificationController {
        val postedTitles = mutableListOf<String>()
        val cancelled = mutableListOf<String>()

        override fun ensureChannel() = Unit
        override fun getAvailability(): NotificationAvailability = NotificationAvailability.AVAILABLE

        override fun showReminderNotification(
            noteId: String,
            noteTitle: String,
            triggerAtEpochMillis: Long,
            early: Boolean,
            isPrivate: Boolean,
        ): Boolean {
            postedTitles += noteTitle
            return true
        }

        override fun cancelNotification(noteId: String) {
            cancelled += noteId
        }
    }
}
