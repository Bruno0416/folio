package dev.folio.notes.feature.reminders.data

import dev.folio.notes.reminders.ReminderAlarmReceiver
import dev.folio.notes.reminders.ReminderIntents
import dev.folio.notes.feature.reminders.domain.AlarmScheduler
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import android.net.Uri

class AndroidAlarmScheduler(
    private val context: Context,
) : AlarmScheduler {

    private val appContext = context.applicationContext
    private val alarmManager: AlarmManager?
        get() = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager

    override fun scheduleInexact(
        noteId: String,
        scheduleVersion: Long,
        triggerAtEpochMillis: Long,
        early: Boolean,
    ) {
        val manager = alarmManager ?: return
        val pendingIntent = buildPendingIntent(
            noteId = noteId,
            scheduleVersion = scheduleVersion,
            early = early,
            flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        ) ?: return
        manager.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            triggerAtEpochMillis,
            pendingIntent,
        )
    }

    override fun cancel(
        noteId: String,
        scheduleVersion: Long,
    ) {
        for (early in listOf(false, true)) {
            val pendingIntent = buildPendingIntent(
                noteId = noteId,
                scheduleVersion = scheduleVersion,
                early = early,
                flags = PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
            ) ?: continue
            alarmManager?.cancel(pendingIntent)
            pendingIntent.cancel()
        }
    }

    private fun buildPendingIntent(
        noteId: String,
        scheduleVersion: Long,
        early: Boolean,
        flags: Int,
    ): PendingIntent? {
        val intent = Intent(appContext, ReminderAlarmReceiver::class.java).apply {
            action = ReminderIntents.ACTION_FIRE_REMINDER
            val mainUri = ReminderIntents.alarmDataUriString(noteId, scheduleVersion).toUri()
            data = if (early) Uri.withAppendedPath(mainUri, "early") else mainUri
            putExtra(ReminderIntents.EXTRA_EARLY, early)
            putExtra(ReminderIntents.EXTRA_NOTE_ID, noteId)
            putExtra(ReminderIntents.EXTRA_SCHEDULE_VERSION, scheduleVersion)
        }
        return PendingIntent.getBroadcast(
            appContext,
            ReminderIntents.alarmRequestCode(noteId, scheduleVersion),
            intent,
            flags,
        )
    }
}
