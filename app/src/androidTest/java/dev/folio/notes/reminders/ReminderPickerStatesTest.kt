package dev.folio.notes.reminders

import android.content.Context
import android.graphics.Bitmap
import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import dev.folio.notes.R
import dev.folio.notes.app.FolioApplication
import dev.folio.notes.core.contracts.ReminderService
import dev.folio.notes.core.model.FolioClock
import dev.folio.notes.core.model.NotificationAvailability
import dev.folio.notes.core.model.ReconcileTrigger
import dev.folio.notes.core.model.Reminder
import dev.folio.notes.core.model.ReminderDeliveryState
import dev.folio.notes.core.model.ReminderScheduleResult
import dev.folio.notes.core.model.ReminderScheduleState
import dev.folio.notes.design.FolioTheme
import dev.folio.notes.feature.reminders.ui.ReminderPickerSheet
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.time.Instant
import java.time.ZoneId

class ReminderPickerStatesTest {
    @get:Rule val ui = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val base = Instant.parse("2026-12-12T12:00:00Z").toEpochMilli()
    private val clock = object : FolioClock {
        override fun nowEpochMillis() = base
        override fun zoneId(): ZoneId = ZoneId.of("UTC")
    }
    private val availability = MutableStateFlow(NotificationAvailability.AVAILABLE)
    private var cancellations = 0
    private var submissions = 0
    private var submittedInterval: Int? = null
    private var error = false
    private val service = object : ReminderService by (context as FolioApplication).container.reminderService {
        override fun observeNotificationAvailability() = availability
        override fun refreshNotificationAvailability() = availability.value
        override suspend fun reconcileReminders(trigger: ReconcileTrigger) = Unit
        override suspend fun cancelReminder(noteId: String) { cancellations++ }
        override suspend fun scheduleReminder(noteId: String, triggerAtEpochMillis: Long, createdZoneId: ZoneId, earlyMinutes: Int?): ReminderScheduleResult {
            submissions++
            submittedInterval = earlyMinutes
            return if (error) ReminderScheduleResult.Error("synthetic failure")
            else ReminderScheduleResult.Scheduled(reminder(triggerAtEpochMillis, earlyMinutes))
        }
    }

    private fun reminder(at: Long, early: Int?, sent: Boolean = false) = Reminder(
        "synthetic", at, "UTC", 1L, ReminderDeliveryState.PENDING, ReminderScheduleState.SCHEDULED,
        early, if (sent) ReminderDeliveryState.NOTIFICATION_POSTED else early?.let { ReminderDeliveryState.PENDING },
    )

    private fun node(id: Int, vararg args: Any) = ui.onNodeWithText(context.getString(id, *args))
    private fun click(id: Int, vararg args: Any) = node(id, *args).performClick()
    private fun open(id: Int, vararg args: Any) = node(id, *args).performScrollTo().performClick()
    @Composable
    private fun Fixture(existing: Reminder?) {
        FolioTheme {
            Surface(Modifier.fillMaxSize()) {
                Column(Modifier.padding(20.dp)) {
                    Text("Entrega del viernes", style = MaterialTheme.typography.titleLarge)
                    Text("Antes de salir · Revisar el informe y subir el PDF.")
                }
            }
            ReminderPickerSheet("synthetic", existing, service, clock, {}, {})
        }
    }

    private fun content(existing: Reminder? = null) {
        ui.setContent { Fixture(existing) }
    }

    private fun capture(name: String) {
        ui.waitForIdle()
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.waitForIdleSync()
        // Compose idleness does not cover Android window enter/exit animations.
        SystemClock.sleep(500L)
        val bitmap = checkNotNull(instrumentation.uiAutomation.takeScreenshot())
        val directory = File(context.cacheDir, "reminder-states").apply { mkdirs() }
        try {
            File(directory, "$name.png").outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        } finally { bitmap.recycle() }
    }

    @Test
    fun creationChoicesCustomValidationAndPickers() {
        content()
        node(R.string.reminder_action_schedule).assertIsEnabled()
        capture("01-create")
        open(R.string.reminder_early_none)
        node(R.string.reminder_early_none).assertIsSelected()
        ui.onNodeWithContentDescription(context.getString(R.string.cd_back)).performClick()
        node(R.string.reminder_action_schedule).assertExists()
        open(R.string.reminder_early_none)
        capture("04-intervals")
        open(R.string.reminder_early_custom)
        // A pristine field is not an error yet, but it cannot be confirmed.
        node(R.string.reminder_amount_error).assertDoesNotExist()
        node(R.string.action_confirm).assertIsNotEnabled()
        node(R.string.reminder_action_schedule).assertDoesNotExist()
        ui.onNode(hasSetTextAction()).performTextReplacement("0")
        node(R.string.reminder_amount_error).assertIsDisplayed()
        node(R.string.action_confirm).assertIsNotEnabled()
        capture("05-custom")
        ui.onNode(hasSetTextAction()).performTextReplacement("30")
        click(R.string.action_confirm)
        node(R.string.reminder_main_label).assertExists()
        capture("03-advance")
        open(R.string.reminder_pick_time)
        capture("07-time")
        click(R.string.action_cancel)
        open(R.string.reminder_pick_date)
        capture("06-date")
        click(R.string.action_cancel)
        open(R.string.reminder_action_schedule)
        ui.runOnIdle { assertEquals(30, submittedInterval) }
    }

    @Test
    fun futureAndPastMainDateShowDistinctSummaries() {
        content()
        fun selectDate(day: Int) {
            open(R.string.reminder_pick_date)
            val matcher = hasContentDescription("December $day", substring = true) or
                hasContentDescription("$day de diciembre", substring = true) or hasText("December $day", substring = true) or
                hasText("$day de diciembre", substring = true) or hasText(day.toString())
            ui.onNode(matcher, useUnmergedTree = true).performClick()
            click(R.string.action_confirm)
        }
        selectDate(14)
        node(R.string.reminder_main_label).assertExists()
        capture("02-none")
        selectDate(11)
        node(R.string.reminder_invalid_main).assertExists()
        node(R.string.reminder_action_schedule).assertIsNotEnabled()
        capture("08-past-main")
    }

    @Test
    fun deliveredOverdueAndRemovalNeedIndependentStates() {
        val scenario = mutableIntStateOf(0)
        val values = listOf(reminder(base + 900_000L, 30, true), reminder(base - 60_000L, 15),
            reminder(base + 4_000_000L, 30), reminder(base + 44_100_000L, 30))
        ui.setContent {
            key(scenario.intValue) {
                Fixture(values[scenario.intValue])
            }
        }
        node(R.string.reminder_sent_value, context.getString(R.string.reminder_early_minutes, 30)).assertExists()
        capture("12-early-delivered")
        ui.runOnIdle { scenario.intValue = 1 }
        node(R.string.reminder_reschedule).assertIsNotEnabled()
        capture("13-overdue")
        open(R.string.reminder_action_remove)
        node(R.string.reminder_remove_title).assertIsDisplayed()
        node(R.string.reminder_reschedule).assertDoesNotExist()
        capture("14-remove")
        click(R.string.action_cancel)
        ui.runOnIdle { assertEquals(0, cancellations) }
        open(R.string.reminder_action_remove)
        click(R.string.reminder_remove_confirm)
        ui.runOnIdle { assertEquals(1, cancellations); scenario.intValue = 2 }
        node(R.string.reminder_edit_title).assertExists()
        capture("11-edit")
        ui.runOnIdle { scenario.intValue = 3 }
        ui.onNodeWithText(context.getString(R.string.reminder_previous_day, "").trim(), substring = true).assertExists()
        capture("10-cross-midnight")
    }

    @Test
    fun staleAdvanceCanBeReplacedOrOmitted() {
        content(reminder(base + 15 * 60_000L, 30))
        node(R.string.reminder_invalid_early).assertExists()
        capture("09-past-advance")
        open(R.string.reminder_change_advance)
        open(R.string.reminder_early_minutes, 5)
        node(R.string.reminder_save_changes).assertIsEnabled()
        open(R.string.reminder_early_minutes, 5)
        open(R.string.reminder_early_minutes, 30)
        open(R.string.reminder_main_only)
        node(R.string.reminder_early_none).assertExists()
        open(R.string.reminder_save_changes)
        ui.runOnIdle { assertEquals(1, submissions); assertEquals(null, submittedInterval) }
    }

    @Test
    fun channelPermissionAndRegistrationErrorsOfferDistinctRecovery() {
        availability.value = NotificationAvailability.CHANNEL_BLOCKED
        content()
        node(R.string.reminder_open_channel).assertExists()
        capture("16-channel")
        ui.runOnIdle { availability.value = NotificationAvailability.PERMISSION_DENIED }
        node(R.string.reminder_permission_title).assertExists()
        // While Android can still show its own dialog (API 33+, never asked) Folio offers that
        // dialog; otherwise it offers Android settings.
        node(
            if (android.os.Build.VERSION.SDK_INT >= 33) R.string.notification_allow_action else R.string.reminder_open_settings,
        ).assertExists()
        capture("15-permission")
        ui.runOnIdle { availability.value = NotificationAvailability.AVAILABLE; error = true }
        open(R.string.reminder_action_schedule)
        node(R.string.reminder_failed_title).assertExists()
        capture("17-error")
        ui.runOnIdle { error = false }
        open(R.string.reminder_retry)
        ui.runOnIdle { assertEquals(2, submissions) }
    }
}
