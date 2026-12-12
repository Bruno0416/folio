package dev.folio.notes.reminders

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.folio.notes.core.model.NotificationAvailability
import dev.folio.notes.feature.reminders.ui.openNotificationSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NotificationSettingsNavigationTest {
    @Test fun routeTargetsTheDisabledLayerAndFallsBackToPackageDetails() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val launches = mutableListOf<Intent>()
        var rejectSpecific = false
        val recorder = object : ContextWrapper(context) {
            override fun startActivity(intent: Intent) {
                launches.add(intent)
                if (rejectSpecific && intent.action != Settings.ACTION_APPLICATION_DETAILS_SETTINGS) {
                    throw ActivityNotFoundException()
                }
            }
        }
        assertTrue(openNotificationSettings(recorder, NotificationAvailability.CHANNEL_BLOCKED))
        assertEquals(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS, launches.last().action)
        assertEquals(ReminderIntents.CHANNEL_ID, launches.last().getStringExtra(Settings.EXTRA_CHANNEL_ID))
        assertEquals(context.packageName, launches.last().getStringExtra(Settings.EXTRA_APP_PACKAGE))
        assertTrue(openNotificationSettings(recorder, NotificationAvailability.PERMISSION_DENIED))
        assertEquals(Settings.ACTION_APP_NOTIFICATION_SETTINGS, launches.last().action)
        rejectSpecific = true
        assertTrue(openNotificationSettings(recorder, NotificationAvailability.NOTIFICATIONS_DISABLED))
        assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, launches.last().action)
        assertEquals("package:${context.packageName}", launches.last().dataString)
    }
}
