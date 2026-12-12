package dev.folio.notes.feature.reminders.ui

import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.ListItem
import dev.folio.notes.design.AppIcons
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.saveable.rememberSaveable
import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material3.FilledTonalButton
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
    var interval by rememberSaveable(noteId, initialMinutes) {
        mutableIntStateOf(if (initialMinutes in presets) initialMinutes else -1)
    }
    var customAmount by rememberSaveable(noteId, initialMinutes) { mutableStateOf(initialMinutes.takeIf { it > 0 }?.toString().orEmpty()) }
    var unitMinutes by rememberSaveable(noteId) { mutableIntStateOf(1) }
    val customMinutes = customAmount.toIntOrNull()?.takeIf { it in 1..(Int.MAX_VALUE / unitMinutes) }?.times(unitMinutes)
    val earlyMinutes = if (interval == -1) customMinutes else interval.takeIf { it > 0 }
    var selectedDate by remember { mutableStateOf(initialZoned.toLocalDate()) }
    var selectedTime by remember { mutableStateOf(initialZoned.toLocalTime().withSecond(0).withNano(0)) }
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
                errorMessage = result.message
            }
        }
    }

    var pendingTriggerAfterPermission by remember { mutableStateOf<Long?>(null) }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) {
        reminderService.refreshNotificationAvailability()
        val pending = pendingTriggerAfterPermission
        pendingTriggerAfterPermission = null
        if (pending != null) {
            scope.launch { performSchedule(pending) }
        }
    }

    val dateFormatter = remember {
        DateTimeFormatter.ofPattern("EEE, d MMM yyyy", Locale.forLanguageTag("es"))
    }
    val timeFormatter = remember {
        DateTimeFormatter.ofPattern("HH:mm", Locale.forLanguageTag("es"))
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = stringResource(R.string.reminder_sheet_title),
                style = MaterialTheme.typography.titleLarge,
            )

            if (availability != NotificationAvailability.AVAILABLE) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = AppIcons.NotificationsOff,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                            )
                            Text(
                                text = stringResource(R.string.reminder_no_notification_badge),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                        }
                        Text(
                            text = stringResource(R.string.reminder_permission_blocked_body),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                        FilledTonalButton(
                            onClick = {
                                val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                                    putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                }
                                context.startActivity(intent)
                            },
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Text(text = stringResource(R.string.reminder_open_settings))
                        }
                    }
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
                        .weight(0.75f)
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

            var showIntervals by remember { mutableStateOf(false) }
            Box {
                ListItem(
                    modifier = Modifier.clip(RoundedCornerShape(16.dp)).clickable { showIntervals = true },
                    headlineContent = { Text(stringResource(R.string.reminder_early_label)) },
                    supportingContent = { Text(earlyIntervalLabel(interval)) },
                    leadingContent = { Icon(AppIcons.Schedule, null) },
                    trailingContent = { Icon(AppIcons.OpenChoice, null) },
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                )
                DropdownMenu(expanded = showIntervals, onDismissRequest = { showIntervals = false }) {
                    for (option in presets + -1) {
                        DropdownMenuItem(text = { Text(earlyIntervalLabel(option)) }, onClick = {
                            interval = option
                            showIntervals = false
                        })
                    }
                }
            }
            if (interval == -1) {
                OutlinedTextField(
                    value = customAmount,
                    onValueChange = { customAmount = it },
                    singleLine = true,
                    isError = customAmount.isNotEmpty() && customMinutes == null,
                    label = { Text(stringResource(R.string.reminder_early_amount)) },
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                        keyboardType = androidx.compose.ui.text.input.KeyboardType.Number,
                    ),
                )
                var showUnits by remember { mutableStateOf(false) }
                Box {
                    TextButton(onClick = { showUnits = true }) { Text(stringResource(unitLabel(unitMinutes))) }
                    DropdownMenu(expanded = showUnits, onDismissRequest = { showUnits = false }) {
                        for (unit in listOf(1, 60, 1440)) {
                            DropdownMenuItem(text = { Text(stringResource(unitLabel(unit))) }, onClick = {
                                unitMinutes = unit
                                showUnits = false
                            })
                        }
                    }
                }
            }
            if (earlyMinutes != null && resolvedInstantMillis != null) {
                val earlyTime = resolvedInstantMillis - earlyMinutes * 60_000L
                Text(
                    if (earlyTime <= clock.nowEpochMillis()) stringResource(R.string.reminder_early_past)
                    else stringResource(R.string.reminder_early_summary, FolioDateTimeFormatter.formatReminderInstant(earlyTime, zoneId)),
                    style = MaterialTheme.typography.bodySmall,
                )
            }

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

            // Human-readable confirmation
            if (resolvedInstantMillis != null) {
                val formatted = FolioDateTimeFormatter.formatReminderInstant(resolvedInstantMillis, zoneId)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = AppIcons.Schedule,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = stringResource(R.string.reminder_confirm_preview, formatted),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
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
                        onClick = {
                            scope.launch {
                                reminderService.cancelReminder(noteId)
                                onResultMessage(removedMsg)
                                onDismiss()
                            }
                        },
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
                    enabled = resolvedInstantMillis != null && (interval != -1 || customMinutes != null),
                    onClick = {
                        val triggerMillis = resolvedInstantMillis ?: return@Button
                        if (triggerMillis <= clock.nowEpochMillis()) {
                            errorMessage = errorPastMsg
                            return@Button
                        }
                        if (
                            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            availability == NotificationAvailability.PERMISSION_DENIED
                        ) {
                            pendingTriggerAfterPermission = triggerMillis
                            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            scope.launch { performSchedule(triggerMillis) }
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp),
                ) {
                    Text(
                        text = if (existingReminder != null) {
                            stringResource(R.string.reminder_action_update)
                        } else {
                            stringResource(R.string.reminder_action_schedule)
                        },
                    )
                }
            }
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

private fun unitLabel(minutes: Int): Int = when (minutes) {
    1440 -> R.string.reminder_unit_days
    60 -> R.string.reminder_unit_hours
    else -> R.string.reminder_unit_minutes
}
