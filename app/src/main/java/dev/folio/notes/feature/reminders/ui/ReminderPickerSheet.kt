package dev.folio.notes.feature.reminders.ui

import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.ListItem
import dev.folio.notes.design.AppIcons
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material3.FilterChip
import dev.folio.notes.core.model.ReminderDeliveryState
import dev.folio.notes.reminders.ReminderIntents
import kotlinx.coroutines.delay
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.folio.notes.R
import dev.folio.notes.core.contracts.ReminderService
import dev.folio.notes.core.model.FolioClock
import dev.folio.notes.core.model.LocalDateTimeResolution
import dev.folio.notes.core.model.NotificationAvailability
import dev.folio.notes.core.model.ReconcileTrigger
import dev.folio.notes.core.model.Reminder
import dev.folio.notes.core.model.ReminderScheduleResult
import dev.folio.notes.design.FolioDateTimeFormatter
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReminderPickerSheet(
    noteId: String,
    existingReminder: Reminder?,
    reminderService: ReminderService,
    clock: FolioClock,
    onDismiss: () -> Unit,
    onResultMessage: (String) -> Unit,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val zoneId = clock.zoneId()
    val availability by reminderService.observeNotificationAvailability().collectAsStateWithLifecycle()

    val initialZoned = remember(existingReminder, zoneId) {
        val baseMillis = existingReminder?.triggerAtEpochMillis
            ?: (clock.nowEpochMillis() + 3_600_000L)
        Instant.ofEpochMilli(baseMillis).atZone(zoneId)
    }

    val presets = listOf(0, 5, 10, 15, 30, 60, 120, 1440)
    val initialMinutes = existingReminder?.earlyMinutes ?: 0
    var interval by rememberSaveable(noteId, initialMinutes) { mutableIntStateOf(initialMinutes) }
    var showIntervals by rememberSaveable { mutableStateOf(false) }
    var showCustom by rememberSaveable { mutableStateOf(false) }
    var showRemoval by rememberSaveable { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var schedulingError by rememberSaveable(noteId) { mutableStateOf(false) }
    val earlyMinutes = interval.takeIf { it > 0 }
    var selectedDate by rememberSaveable(noteId) { mutableStateOf(initialZoned.toLocalDate()) }
    var selectedTime by rememberSaveable(noteId) { mutableStateOf(initialZoned.toLocalTime().withSecond(0).withNano(0)) }
    var useEarlierOverlap by remember { mutableStateOf(true) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    // Refresh permission & reconcile if user returns from Android notification settings
    LifecycleResumeEffect(Unit) {
        reminderService.refreshNotificationAvailability()
        scope.launch {
            reminderService.reconcileReminders(ReconcileTrigger.NOTIFICATION_SETTINGS_CHANGED)
        }
        onPauseOrDispose { }
    }

    val resolution = remember(selectedDate, selectedTime, zoneId) {
        reminderService.resolveLocalDateTime(selectedDate, selectedTime, zoneId)
    }

    val resolvedInstantMillis: Long? = when (resolution) {
        is LocalDateTimeResolution.Unique -> resolution.instantEpochMillis
        is LocalDateTimeResolution.NonExistentGap -> null
        is LocalDateTimeResolution.AmbiguousOverlap ->
            if (useEarlierOverlap) resolution.earlierInstantEpochMillis else resolution.laterInstantEpochMillis
    }

    val savedNoNotifMsg = stringResource(R.string.reminder_saved_no_notif)
    val removedMsg = stringResource(R.string.reminder_removed)
    val errorEmptyMsg = stringResource(R.string.reminder_error_empty_note)
    val errorPastMsg = stringResource(R.string.reminder_error_past)

    suspend fun performSchedule(triggerMillis: Long) {
        if (saving) return
        saving = true
        schedulingError = false
        try {
            when (val result = reminderService.scheduleReminder(noteId, triggerMillis, zoneId, earlyMinutes)) {
                is ReminderScheduleResult.Scheduled -> {
                    val formatted = FolioDateTimeFormatter.formatReminderInstant(result.reminder.triggerAtEpochMillis, zoneId)
                    onResultMessage(resources.getString(R.string.reminder_saved_scheduled, formatted))
                    onDismiss()
                }
                is ReminderScheduleResult.SavedWithoutNotification -> {
                    onResultMessage(savedNoNotifMsg)
                    onDismiss()
                }
                ReminderScheduleResult.NoteMissingOrEmpty -> {
                    errorMessage = errorEmptyMsg
                }
                ReminderScheduleResult.NoteIsTrashed -> {
                    errorMessage = errorEmptyMsg
                }
                ReminderScheduleResult.TimeInPast -> {
                    errorMessage = errorPastMsg
                }
                is ReminderScheduleResult.NonExistentLocalTime -> {
                    errorMessage = resources.getString(
                        R.string.reminder_error_dst_gap,
                        result.nextValidTime.format(DateTimeFormatter.ofPattern("HH:mm")),
                    )
                }
                is ReminderScheduleResult.Error -> {
                    schedulingError = true
                }
            }
        } finally {
            saving = false
        }
    }

    val dateFormatter = remember {
        DateTimeFormatter.ofPattern("EEE, d MMM yyyy", Locale.forLanguageTag("es"))
    }
    val timeFormatter = remember {
        DateTimeFormatter.ofPattern("HH:mm", Locale.forLanguageTag("es"))
    }

    var now by remember { mutableStateOf(clock.nowEpochMillis()) }
    val earlyAt = earlyMinutes?.let { minutes -> resolvedInstantMillis?.minus(minutes * 60_000L) }
    LaunchedEffect(resolvedInstantMillis, earlyAt, existingReminder?.triggerAtEpochMillis) {
        now = clock.nowEpochMillis()
        for (instant in listOfNotNull(earlyAt, resolvedInstantMillis, existingReminder?.triggerAtEpochMillis).distinct().sorted()) {
            if (instant > now) {
                delay((instant - clock.nowEpochMillis()).coerceAtLeast(1L))
                now = clock.nowEpochMillis()
            }
        }
    }
    val overdue = existingReminder?.isOverdue(now) == true
    val mainPast = resolvedInstantMillis != null && resolvedInstantMillis <= now
    val alreadySent = existingReminder?.earlyDeliveryState == ReminderDeliveryState.NOTIFICATION_POSTED &&
        existingReminder.triggerAtEpochMillis == resolvedInstantMillis && existingReminder.earlyMinutes == earlyMinutes
    val earlyPast = earlyAt != null && earlyAt <= now && !alreadySent && !mainPast
    fun format(instant: Long) = FolioDateTimeFormatter.formatReminderInstant(instant, zoneId)
    val canSchedule = !saving && resolvedInstantMillis != null && !mainPast && !earlyPast
    val schedule = {
        if (canSchedule) {
            scope.launch { performSchedule(resolvedInstantMillis) }
        }
        Unit
    }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = { if (showIntervals) showIntervals = false else onDismiss() },
        sheetState = sheetState,
    ) {
        if (showIntervals) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
                Text(stringResource(R.string.reminder_early_label), style = MaterialTheme.typography.titleLarge)
                for (option in presets + -1) {
                    val selected = option == interval || (option == -1 && interval !in presets)
                    ListItem(
                        headlineContent = { Text(earlyIntervalLabel(option)) },
                        trailingContent = { RadioButton(selected, onClick = null) },
                        modifier = Modifier.clickable {
                            if (option == -1) showCustom = true else interval = option
                            showIntervals = false
                        },
                    )
                }
            }
        } else Column(
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp).padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(AppIcons.Schedule, null, tint = MaterialTheme.colorScheme.primary)
                Text(stringResource(when {
                    overdue -> R.string.reminder_overdue_title
                    existingReminder != null -> R.string.reminder_edit_title
                    else -> R.string.reminder_sheet_title
                }), style = MaterialTheme.typography.titleLarge)
            }
            if (availability != NotificationAvailability.AVAILABLE) {
                val channel = availability == NotificationAvailability.CHANNEL_BLOCKED
                ReminderPanel(
                    stringResource(when (availability) {
                        NotificationAvailability.CHANNEL_BLOCKED -> R.string.reminder_channel_title
                        NotificationAvailability.PERMISSION_DENIED -> R.string.reminder_permission_title
                        else -> R.string.reminder_app_blocked
                    }),
                    stringResource(if (channel) R.string.reminder_channel_detail else R.string.reminder_permission_detail),
                ) {
                    TextButton(onClick = {
                        val action = if (channel) Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS else Settings.ACTION_APP_NOTIFICATION_SETTINGS
                        context.startActivity(Intent(action).apply {
                            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                            if (channel) putExtra(Settings.EXTRA_CHANNEL_ID, ReminderIntents.CHANNEL_ID)
                        })
                    }) { Text(stringResource(if (channel) R.string.reminder_open_channel else R.string.reminder_open_settings)) }
                }
            }
            if (mainPast) {
                ReminderPanel(
                    if (overdue) stringResource(R.string.reminder_overdue_detail, format(existingReminder.triggerAtEpochMillis))
                    else stringResource(R.string.reminder_invalid_main),
                    stringResource(if (overdue) R.string.reminder_overdue_guidance else R.string.reminder_error_past),
                )
            }
            if (earlyPast) {
                ReminderPanel(stringResource(R.string.reminder_invalid_early), stringResource(R.string.reminder_invalid_early_detail, format(earlyAt))) {
                    TextButton(onClick = { showIntervals = true }) { Text(stringResource(R.string.reminder_change_advance)) }
                    TextButton(onClick = { interval = 0 }) { Text(stringResource(R.string.reminder_main_only)) }
                }
            }
            if (schedulingError) {
                ReminderPanel(stringResource(R.string.reminder_failed_title), stringResource(R.string.reminder_failed_detail)) {
                    TextButton(onClick = schedule, enabled = canSchedule) { Text(stringResource(R.string.reminder_retry)) }
                }
            }

            // Date & Time picker rows
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 56.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable {
                            errorMessage = null
                            showDatePicker = true
                        },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = AppIcons.CalendarToday,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        Column {
                            Text(
                                text = stringResource(R.string.reminder_pick_date),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = selectedDate.format(dateFormatter),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }

                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 56.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable {
                            errorMessage = null
                            showTimePicker = true
                        },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = AppIcons.AccessTime,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        Column {
                            Text(
                                text = stringResource(R.string.reminder_pick_time),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = selectedTime.format(timeFormatter),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }
            }

            ListItem(
                modifier = Modifier.clip(RoundedCornerShape(16.dp)).clickable { showIntervals = true },
                headlineContent = { Text(stringResource(R.string.reminder_early_label)) },
                supportingContent = {
                    val label = earlyIntervalLabel(interval)
                    Text(if (alreadySent) stringResource(R.string.reminder_sent_value, label) else label)
                },
                leadingContent = { Icon(AppIcons.Schedule, null) },
                trailingContent = { Icon(AppIcons.OpenChoice, null) },
                colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
            )

            // DST gap or overlap clarification
            when (resolution) {
                is LocalDateTimeResolution.NonExistentGap -> {
                    Text(
                        text = stringResource(
                            R.string.reminder_error_dst_gap,
                            resolution.nextValidTime.format(timeFormatter),
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                is LocalDateTimeResolution.AmbiguousOverlap -> {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.reminder_dst_overlap_title),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clickable { useEarlierOverlap = true },
                            ) {
                                RadioButton(
                                    selected = useEarlierOverlap,
                                    onClick = { useEarlierOverlap = true },
                                )
                                Text(
                                    text = stringResource(
                                        R.string.reminder_dst_overlap_earlier,
                                        resolution.earlierOffset.id,
                                    ),
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clickable { useEarlierOverlap = false },
                            ) {
                                RadioButton(
                                    selected = !useEarlierOverlap,
                                    onClick = { useEarlierOverlap = false },
                                )
                                Text(
                                    text = stringResource(
                                        R.string.reminder_dst_overlap_later,
                                        resolution.laterOffset.id,
                                    ),
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                        }
                    }
                }
                is LocalDateTimeResolution.Unique -> Unit
            }

            if (!mainPast && !earlyPast && resolvedInstantMillis != null && (existingReminder != null ||
                    earlyAt != null || selectedDate != initialZoned.toLocalDate() || selectedTime != initialZoned.toLocalTime().withSecond(0).withNano(0))) {
                Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        ReminderSummary(stringResource(R.string.reminder_main_label),
                            if (alreadySent) stringResource(R.string.reminder_main_pending, format(resolvedInstantMillis)) else format(resolvedInstantMillis))
                        if (earlyAt != null) {
                            val earlyDate = Instant.ofEpochMilli(earlyAt).atZone(zoneId).toLocalDate()
                            val label = when {
                                alreadySent -> stringResource(R.string.reminder_sent_detail, format(earlyAt))
                                earlyDate == selectedDate.minusDays(1) -> stringResource(R.string.reminder_previous_day, format(earlyAt))
                                else -> format(earlyAt)
                            }
                            ReminderSummary(stringResource(R.string.reminder_early_label), label)
                        }
                    }
                }
            }

            Text(
                text = stringResource(R.string.reminder_inexact_notice),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (errorMessage != null) {
                Text(
                    text = errorMessage!!,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            // Actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (existingReminder != null) {
                    OutlinedButton(
                        onClick = { showRemoval = true },
                        enabled = !saving,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                    ) {
                        Icon(
                            imageVector = AppIcons.DeleteOutline,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(text = stringResource(R.string.reminder_action_remove))
                    }
                }

                Button(
                    enabled = canSchedule,
                    onClick = schedule,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp),
                ) {
                    Text(
                        text = stringResource(when {
                            overdue -> R.string.reminder_reschedule
                            availability == NotificationAvailability.CHANNEL_BLOCKED -> R.string.reminder_save_changes
                            availability != NotificationAvailability.AVAILABLE -> R.string.reminder_save_without
                            existingReminder != null -> R.string.reminder_save_changes
                            else -> R.string.reminder_action_schedule
                        }),
                    )
                }
            }
        }
    }

    if (showRemoval && existingReminder != null) {
        val main = format(existingReminder.triggerAtEpochMillis)
        val minutes = existingReminder.earlyMinutes
        AlertDialog(
            onDismissRequest = { showRemoval = false },
            title = { Text(stringResource(R.string.reminder_remove_title)) },
            text = { Text(if (minutes == null) stringResource(R.string.reminder_remove_main_detail, main)
                else stringResource(R.string.reminder_remove_both_detail, main, earlyIntervalLabel(minutes))) },
            dismissButton = { TextButton(onClick = { showRemoval = false }) { Text(stringResource(R.string.action_cancel)) } },
            confirmButton = {
                TextButton(onClick = {
                    showRemoval = false
                    scope.launch {
                        reminderService.cancelReminder(noteId)
                        onResultMessage(removedMsg)
                        onDismiss()
                    }
                }) { Text(stringResource(R.string.reminder_remove_confirm)) }
            },
        )
    }
    if (showCustom) {
        CustomIntervalDialog(interval, resolvedInstantMillis, now, onCancel = { showCustom = false }) {
            interval = it
            showCustom = false
        }
    }

    if (showDatePicker) {
        val initialUtcMillis = selectedDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialUtcMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            selectedDate = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                        }
                        showDatePicker = false
                    },
                ) {
                    Text(text = stringResource(R.string.action_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text(text = stringResource(R.string.action_cancel))
                }
            },
        ) {
            DatePicker(state = datePickerState)
        }
    }

    if (showTimePicker) {
        val timePickerState = rememberTimePickerState(
            initialHour = selectedTime.hour,
            initialMinute = selectedTime.minute,
            is24Hour = true,
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text(text = stringResource(R.string.reminder_pick_time)) },
            text = { TimePicker(state = timePickerState) },
            confirmButton = {
                TextButton(
                    onClick = {
                        selectedTime = LocalTime.of(timePickerState.hour, timePickerState.minute)
                        showTimePicker = false
                    },
                ) {
                    Text(text = stringResource(R.string.action_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) {
                    Text(text = stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@Composable
private fun ReminderPanel(title: String, message: String, actions: @Composable () -> Unit = {}) {
    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.errorContainer) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(message, style = MaterialTheme.typography.bodySmall)
            Row { actions() }
        }
    }
}

@Composable
private fun ReminderSummary(label: String, value: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.labelMedium)
        Text(value, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun CustomIntervalDialog(initial: Int, trigger: Long?, now: Long, onCancel: () -> Unit, onConfirm: (Int) -> Unit) {
    val initialUnit = when {
        initial > 0 && initial % 1440 == 0 -> 1440
        initial > 0 && initial % 60 == 0 -> 60
        else -> 1
    }
    var unit by rememberSaveable { mutableIntStateOf(initialUnit) }
    var amount by rememberSaveable { mutableStateOf(initial.takeIf { it > 0 }?.let { (it / initialUnit).toString() }.orEmpty()) }
    val minutes = amount.toIntOrNull()?.takeIf { it in 1..(Int.MAX_VALUE / unit) }?.times(unit)
    AlertDialog(onDismissRequest = onCancel,
        title = { Text(stringResource(R.string.reminder_custom_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(value = amount, onValueChange = { amount = it }, singleLine = true,
                    label = { Text(stringResource(R.string.reminder_early_amount)) },
                    isError = minutes == null,
                    supportingText = {
                        if (minutes == null) Text(stringResource(R.string.reminder_amount_error))
                        else if (trigger != null && trigger - minutes * 60_000L <= now) Text(stringResource(R.string.reminder_early_past))
                    },
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                        keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                )
                androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (value in listOf(1, 60, 1440)) {
                        FilterChip(selected = unit == value, onClick = { unit = value }, label = { Text(stringResource(unitLabel(value))) })
                    }
                }
            }
        },
        dismissButton = { TextButton(onClick = onCancel) { Text(stringResource(R.string.action_cancel)) } },
        confirmButton = { TextButton(onClick = { minutes?.let(onConfirm) }, enabled = minutes != null) {
            Text(stringResource(R.string.action_confirm))
        } },
    )
}

private fun unitLabel(minutes: Int): Int = when (minutes) {
    1440 -> R.string.reminder_unit_days
    60 -> R.string.reminder_unit_hours
    else -> R.string.reminder_unit_minutes
}
