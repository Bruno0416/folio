package dev.folio.notes.feature.reminders.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import dev.folio.notes.R

@Composable
internal fun earlyIntervalLabel(minutes: Int): String = when (minutes) {
    0 -> stringResource(R.string.reminder_early_none)
    -1 -> stringResource(R.string.reminder_early_custom)
    60, 120 -> stringResource(R.string.reminder_early_hours, minutes / 60)
    1440 -> stringResource(R.string.reminder_early_day)
    else -> stringResource(R.string.reminder_early_minutes, minutes)
}
