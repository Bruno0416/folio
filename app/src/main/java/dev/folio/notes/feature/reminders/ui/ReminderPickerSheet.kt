package dev.folio.notes.feature.reminders.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.IconButton
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import dev.folio.notes.design.AppIcons
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.material3.TimeInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.safeDrawing
import dev.folio.notes.core.model.ReminderDeliveryState
import kotlinx.coroutines.delay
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
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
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
import androidx.compose.ui.platform.LocalConfiguration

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

    val sheetState = rememberBottomSheetState(initialValue = SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded))

    suspend fun finishSchedule(message: String) {
        onResultMessage(message)
        sheetState.hide()
        onDismiss()
    }

    suspend fun performSchedule(triggerMillis: Long) {
        if (saving) return
        saving = true
        schedulingError = false
        try {
            when (val result = reminderService.scheduleReminder(noteId, triggerMillis, zoneId, earlyMinutes)) {
                is ReminderScheduleResult.Scheduled -> {
                    val formatted = FolioDateTimeFormatter.formatReminderInstant(result.reminder.triggerAtEpochMillis, zoneId)
                    finishSchedule(resources.getString(R.string.reminder_saved_scheduled, formatted))
                }
                is ReminderScheduleResult.SavedWithoutNotification -> {
                    finishSchedule(savedNoNotifMsg)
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

    val currentYear = Instant.ofEpochMilli(clock.nowEpochMillis()).atZone(zoneId).year
    val locale = LocalConfiguration.current.locales[0]
    val shortDate = remember(locale) { DateTimeFormatter.ofPattern("EEE, d MMM", locale) }
    val fullDate = remember(locale) { DateTimeFormatter.ofPattern("EEE, d MMM yyyy", locale) }
    fun formatDate(date: LocalDate) = date.format(if (date.year == currentYear) shortDate else fullDate)
    val timeFormatter = remember(locale) {
        DateTimeFormatter.ofPattern("HH:mm", locale)
    }

    var now by remember { mutableLongStateOf(clock.nowEpochMillis()) }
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
    fun format(instant: Long): String {
        val local = Instant.ofEpochMilli(instant).atZone(zoneId)
        return "${formatDate(local.toLocalDate())} · ${local.format(timeFormatter)}"
    }
    val canSchedule = !saving && resolvedInstantMillis != null && !mainPast && !earlyPast
    var explain by rememberSaveable(noteId) { mutableStateOf(false) }
    var acknowledged by rememberSaveable(noteId, availability) { mutableStateOf(false) }
    val schedule = {
        if (canSchedule) {
            if (availability != NotificationAvailability.AVAILABLE && !acknowledged) {
                explain = true
            } else {
                scope.launch { performSchedule(resolvedInstantMillis) }
            }
        }
        Unit
    }
    val colors = MaterialTheme.colorScheme
    val largeText = LocalDensity.current.fontScale >= 1.5f
    val dialogVisible = explain || showRemoval || showCustom || showDatePicker || showTimePicker
    if (!dialogVisible) ModalBottomSheet(
        onDismissRequest = {
            if (showIntervals) {
                showIntervals = false
                scope.launch { sheetState.show() }
            } else onDismiss()
        },
        sheetState = sheetState,
        containerColor = colors.surfaceContainerLow,
        // Text input lives in a separate dialog. The editor IME can still be animating out.
        contentWindowInsets = { WindowInsets.systemBars.union(WindowInsets.displayCutout) },
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = {
            Box(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 14.dp), contentAlignment = Alignment.Center) {
                Surface(Modifier.width(36.dp).height(4.dp), shape = RoundedCornerShape(2.dp), color = colors.outlineVariant) {}
            }
        },
    ) {
        if (showIntervals) {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp).padding(bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { showIntervals = false }) {
                        Icon(AppIcons.ArrowBack, stringResource(R.string.cd_back))
                    }
                    Text(stringResource(R.string.reminder_early_label), style = MaterialTheme.typography.titleLarge)
                }
                Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    for (option in presets + -1) {
                        val selected = option == interval || (option == -1 && interval !in presets)
                        val top = if (option == 0) 20.dp else 4.dp
                        val bottom = if (option == -1) 20.dp else 4.dp
                        val shape = RoundedCornerShape(top, top, bottom, bottom)
                        Surface(
                            color = if (selected) colors.primaryContainer else colors.surfaceVariant,
                            contentColor = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant,
                            shape = shape,
                            modifier = Modifier.clip(shape).selectable(selected, role = Role.RadioButton) {
                                if (option == -1) showCustom = true else interval = option
                                showIntervals = false
                            },
                        ) {
                            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 16.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                Text(earlyIntervalLabel(option), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                                if (selected) Icon(AppIcons.Check, null, Modifier.size(20.dp))
                                if (option == -1) Icon(AppIcons.OpenChoice, null, Modifier.size(20.dp))
                            }
                        }
                    }
                }
            }
        } else Column(
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp).padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(Modifier.size(36.dp), shape = RoundedCornerShape(12.dp),
                    color = colors.primaryContainer) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(AppIcons.Schedule, null, Modifier.size(20.dp))
                    }
                }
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
                    Button(colors = ButtonDefaults.buttonColors(containerColor = colors.error), onClick = {
                        explain = true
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
                ReminderPanel(stringResource(R.string.reminder_invalid_early), stringResource(R.string.reminder_invalid_early_detail, format(earlyAt)), advanceWarning = true) {
                    Button(onClick = { showIntervals = true }) { Text(stringResource(R.string.reminder_change_advance)) }
                    TextButton(onClick = { interval = 0 }) { Text(stringResource(R.string.reminder_main_only)) }
                }
            }
            if (schedulingError) {
                ReminderPanel(stringResource(R.string.reminder_failed_title), stringResource(R.string.reminder_failed_detail)) {
                    Button(colors = ButtonDefaults.buttonColors(containerColor = colors.error), onClick = schedule, enabled = canSchedule) { Text(stringResource(R.string.reminder_retry)) }
                }
            }

            FlowRow(Modifier.fillMaxWidth(), maxItemsInEachRow = if (largeText) 1 else 2,
                horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ReminderTile(
                    stringResource(R.string.reminder_pick_date), formatDate(selectedDate), mainPast,
                    Modifier.weight(1.35f), { Icon(AppIcons.CalendarToday, null, Modifier.size(22.dp)) },
                ) { errorMessage = null; showDatePicker = true }
                ReminderTile(
                    stringResource(R.string.reminder_pick_time), selectedTime.format(timeFormatter), mainPast,
                    Modifier.weight(1f), { Icon(AppIcons.AccessTime, null, Modifier.size(22.dp)) },
                ) { errorMessage = null; showTimePicker = true }
            }
            Surface(
                onClick = { showIntervals = true },
                shape = RoundedCornerShape(20.dp),
                color = when {
                    interval > 0 && !mainPast && !alreadySent -> colors.primaryContainer
                    else -> colors.surfaceContainerHigh
                },
            ) {
                Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(AppIcons.Schedule, null, Modifier.size(20.dp))
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.reminder_early_label), style = MaterialTheme.typography.titleSmall)
                        val label = earlyIntervalLabel(interval)
                        Text(if (alreadySent) stringResource(R.string.reminder_sent_value, label) else label,
                            style = MaterialTheme.typography.bodySmall)
                    }
                    Icon(AppIcons.OpenChoice, null, Modifier.size(18.dp))
                }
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

            if (!mainPast && !earlyPast && resolvedInstantMillis != null && (existingReminder != null ||
                    earlyAt != null || selectedDate != initialZoned.toLocalDate() || selectedTime != initialZoned.toLocalTime().withSecond(0).withNano(0))) {
                Surface(shape = RoundedCornerShape(16.dp), color = colors.surfaceContainer) {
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

            // Keep both actions readable when accessibility text needs the full row.
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                maxItemsInEachRow = if (largeText) 1 else 2,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (existingReminder != null) {
                    Button(
                        colors = ButtonDefaults.buttonColors(containerColor = colors.errorContainer, contentColor = colors.onErrorContainer),
                        onClick = { showRemoval = true },
                        enabled = !saving,
                        modifier = (if (largeText) Modifier.fillMaxWidth() else Modifier).heightIn(min = 48.dp),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp),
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

    if (explain) {
        val defer = { acknowledged = true; explain = false }
        AlertDialog(
            onDismissRequest = defer,
            icon = {
                Surface(shape = RoundedCornerShape(16.dp), color = colors.primaryContainer) {
                    Icon(AppIcons.NotificationsActive, null, Modifier.padding(12.dp).size(24.dp))
                }
            },
            title = { Text(stringResource(R.string.permission_explanation_title)) },
            text = { Text(stringResource(if (availability == NotificationAvailability.CHANNEL_BLOCKED)
                R.string.reminder_channel_detail else R.string.permission_explanation_body)) },
            confirmButton = {
                Button(onClick = {
                    defer()
                    if (!openNotificationSettings(context, availability)) {
                        onResultMessage(resources.getString(R.string.permission_settings_unavailable))
                    }
                }) { Text(stringResource(R.string.reminder_open_settings)) }
            },
            dismissButton = { TextButton(onClick = defer) { Text(stringResource(R.string.permission_later)) } },
        )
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
                Button(enabled = !saving, colors = ButtonDefaults.buttonColors(containerColor = colors.error, contentColor = colors.onError), onClick = {
                    if (!saving) {
                        saving = true
                        scope.launch {
                            try {
                                reminderService.cancelReminder(noteId)
                                onResultMessage(removedMsg)
                                onDismiss()
                            } finally {
                                saving = false
                            }
                        }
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
                Button(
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
        val window = LocalWindowInfo.current.containerSize
        val density = LocalDensity.current
        val safeInsets = WindowInsets.safeDrawing
        val safeHeight = window.height - safeInsets.getTop(density) - safeInsets.getBottom(density)
        val compactClock = with(density) { safeHeight.toDp() < 500.dp || window.width.toDp() < 350.dp || fontScale > 1.3f }
        val timePickerState = rememberTimePickerState(
            initialHour = selectedTime.hour,
            initialMinute = selectedTime.minute,
            is24Hour = true,
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text(text = stringResource(R.string.reminder_time_24h)) },
            text = {
                if (compactClock) {
                    TimeInput(state = timePickerState)
                } else {
                    TimePicker(state = timePickerState)
                }
            },
            confirmButton = {
                Button(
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
private fun ReminderTile(label: String, value: String, error: Boolean, modifier: Modifier,
    icon: @Composable () -> Unit, onClick: () -> Unit) {
    Surface(onClick = onClick, modifier = modifier, shape = RoundedCornerShape(16.dp),
        color = if (error) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceContainerHigh) {
        Row(Modifier.heightIn(min = 60.dp).padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            icon()
            Column {
                Text(label, style = MaterialTheme.typography.labelSmall)
                Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun ReminderPanel(title: String, message: String, advanceWarning: Boolean = false, actions: @Composable () -> Unit = {}) {
    Surface(shape = RoundedCornerShape(16.dp), color = if (advanceWarning) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.errorContainer) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(AppIcons.Warning, null, Modifier.size(20.dp))
                Text(title, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.titleSmall)
            }
            Text(message, style = MaterialTheme.typography.bodySmall)
            FlowRow { actions() }
        }
    }
}

@Composable
private fun ReminderSummary(label: String, value: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.labelMedium)
        Text(value, Modifier.weight(1.2f), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.End, fontWeight = FontWeight.SemiBold)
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
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                val colors = MaterialTheme.colorScheme
                Surface(color = colors.surfaceContainer, shape = RoundedCornerShape(16.dp)) {
                    FlowRow(Modifier.fillMaxWidth().selectableGroup().padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        for (value in listOf(1, 60, 1440)) {
                            val selected = unit == value
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) colors.primaryContainer else colors.surfaceContainer,
                                modifier = Modifier.clip(RoundedCornerShape(12.dp)).selectable(
                                    selected, role = Role.RadioButton, onClick = { unit = value }),
                            ) {
                                Box(Modifier.heightIn(min = 48.dp).padding(horizontal = 12.dp),
                                    contentAlignment = Alignment.Center) {
                                    Text(stringResource(unitLabel(value)), style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                    }
                }
            }
        },
        dismissButton = { TextButton(onClick = onCancel) { Text(stringResource(R.string.action_cancel)) } },
        confirmButton = { Button(onClick = { minutes?.let(onConfirm) }, enabled = minutes != null) {
            Text(stringResource(R.string.action_confirm))
        } },
    )
}

private fun unitLabel(minutes: Int): Int = when (minutes) {
    1440 -> R.string.reminder_unit_days
    60 -> R.string.reminder_unit_hours
    else -> R.string.reminder_unit_minutes
}
