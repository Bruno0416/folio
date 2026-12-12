package dev.folio.notes.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dev.folio.notes.core.model.ReconcileTrigger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class ReminderBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val trigger = when (intent?.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            -> ReconcileTrigger.BOOT_COMPLETED

            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            -> ReconcileTrigger.TIME_OR_TIMEZONE_CHANGED

            else -> return
        }

        val entryPoint = context.applicationContext as? ReminderServiceEntryPoint ?: return
        val pendingResult = goAsync()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope.launch {
            try {
                entryPoint.reminderService.reconcileReminders(trigger)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
