package dev.folio.notes.feature.reminders.data

import dev.folio.notes.reminders.OpenNoteToken
import dev.folio.notes.reminders.ReminderIntents
import dev.folio.notes.feature.reminders.domain.NotificationController
import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.net.toUri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import dev.folio.notes.R
import dev.folio.notes.core.model.NotificationAvailability

class AndroidNotificationController(
    private val context: Context,
) : NotificationController {

    private val appContext = context.applicationContext
    private val notificationManager: NotificationManager?
        get() = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager

    override fun ensureChannel() {
        val manager = notificationManager ?: return
        val channel = NotificationChannel(
            ReminderIntents.CHANNEL_ID,
            appContext.getString(R.string.reminders_channel_name),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = appContext.getString(R.string.reminders_channel_description)
            lockscreenVisibility = Notification.VISIBILITY_PRIVATE
        }
        manager.createNotificationChannel(channel)
    }

    override fun getAvailability(): NotificationAvailability {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val permissionState = ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.POST_NOTIFICATIONS,
            )
            if (permissionState != PackageManager.PERMISSION_GRANTED) {
                return NotificationAvailability.PERMISSION_DENIED
            }
        }

        if (!NotificationManagerCompat.from(appContext).areNotificationsEnabled()) {
            return NotificationAvailability.NOTIFICATIONS_DISABLED
        }

        ensureChannel()
        val channel = notificationManager?.getNotificationChannel(ReminderIntents.CHANNEL_ID)
        if (channel != null && channel.importance == NotificationManager.IMPORTANCE_NONE) {
            return NotificationAvailability.CHANNEL_BLOCKED
        }

        return NotificationAvailability.AVAILABLE
    }

    override fun showReminderNotification(
        noteId: String,
        noteTitle: String,
        triggerAtEpochMillis: Long,
        early: Boolean,
        isPrivate: Boolean,
    ): Boolean {
        ensureChannel()
        if (getAvailability() != NotificationAvailability.AVAILABLE) {
            return false
        }

        val notificationId = ReminderIntents.notificationIdForNote(noteId)
        val openIntent = Intent().apply {
            component = ComponentName(appContext, ReminderIntents.MAIN_ACTIVITY_CLASS_NAME)
            action = Intent.ACTION_VIEW
            data = ReminderIntents.openNoteDataUriString(noteId).toUri()
            putExtra(ReminderIntents.EXTRA_OPEN_NOTE_ID, noteId)
            putExtra(ReminderIntents.EXTRA_OPEN_NOTE_TOKEN, OpenNoteToken.get(appContext))
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            appContext,
            notificationId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val publicNotification = NotificationCompat.Builder(appContext, ReminderIntents.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_folio_reminder)
            .setContentTitle(appContext.getString(R.string.reminders_notification_public_title))
            .setContentText(appContext.getString(R.string.reminders_notification_public_text))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .build()

        val displayTitle = noteTitle.trim().ifEmpty {
            appContext.getString(R.string.reminders_notification_untitled_note)
        }

        val notification = NotificationCompat.Builder(appContext, ReminderIntents.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_folio_reminder)
            .setContentTitle(if (isPrivate) appContext.getString(R.string.private_reminder_title) else displayTitle)
            .setContentText(appContext.getString(when {
                isPrivate -> R.string.private_reminder_body
                early -> R.string.reminder_early_notification
                else -> R.string.reminders_notification_content_text
            }))
            .setWhen(triggerAtEpochMillis)
            .setShowWhen(true)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(publicNotification)
            .setContentIntent(contentPendingIntent)
            .build()

        if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.POST_NOTIFICATIONS,
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }

        return try {
            NotificationManagerCompat.from(appContext).notify(notificationId, notification)
            true
        } catch (_: SecurityException) {
            false
        }
    }

    override fun cancelNotification(noteId: String) {
        NotificationManagerCompat.from(appContext).cancel(
            ReminderIntents.notificationIdForNote(noteId),
        )
    }
}
