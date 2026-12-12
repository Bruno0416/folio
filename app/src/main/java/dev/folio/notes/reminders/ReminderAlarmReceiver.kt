package dev.folio.notes.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class ReminderAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != ReminderIntents.ACTION_FIRE_REMINDER) return
        val noteId = intent.getStringExtra(ReminderIntents.EXTRA_NOTE_ID)
        val scheduleVersion = intent.getLongExtra(ReminderIntents.EXTRA_SCHEDULE_VERSION, -1L)
        if (noteId.isNullOrBlank() || scheduleVersion <= 0L) return

        val entryPoint = context.applicationContext as? ReminderServiceEntryPoint ?: return
        val pendingResult = goAsync()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope.launch {
            try {
                entryPoint.reminderService.onAlarmFired(
                    noteId = noteId,
                    scheduleVersion = scheduleVersion,
                    early = intent.getBooleanExtra(ReminderIntents.EXTRA_EARLY, false),
                )
            } finally {
                pendingResult.finish()
            }
        }
    }
}
