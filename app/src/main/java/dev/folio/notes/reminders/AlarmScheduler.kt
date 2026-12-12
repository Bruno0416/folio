package dev.folio.notes.reminders

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri

interface AlarmScheduler {
    fun scheduleInexact(
        noteId: String,
        scheduleVersion: Long,
        triggerAtEpochMillis: Long,
    )

    fun cancel(
        noteId: String,
        scheduleVersion: Long,
    )
}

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
    ) {
        val manager = alarmManager ?: return
        val pendingIntent = buildPendingIntent(
            noteId = noteId,
            scheduleVersion = scheduleVersion,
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
        val pendingIntent = buildPendingIntent(
            noteId = noteId,
            scheduleVersion = scheduleVersion,
            flags = PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        ) ?: return
        alarmManager?.cancel(pendingIntent)
        pendingIntent.cancel()
    }

    private fun buildPendingIntent(
        noteId: String,
        scheduleVersion: Long,
        flags: Int,
    ): PendingIntent? {
        val intent = Intent(appContext, ReminderAlarmReceiver::class.java).apply {
            action = ReminderIntents.ACTION_FIRE_REMINDER
            data = Uri.parse(ReminderIntents.alarmDataUriString(noteId, scheduleVersion))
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
