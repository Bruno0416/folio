package dev.folio.notes.app

import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.folio.notes.reminders.ReminderIntents
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** The exported launcher activity must not accept note or navigation requests from other apps. */
@RunWith(AndroidJUnit4::class)
class ExternalEntryPointTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun reminderAliasIsPrivateAndTargetsMainActivity() {
        val info = context.packageManager.getActivityInfo(
            ComponentName(context, ReminderIntents.OPEN_NOTE_ALIAS_CLASS_NAME),
            PackageManager.MATCH_DISABLED_COMPONENTS,
        )
        assertFalse(info.exported)
        assertEquals(MainActivity::class.java.name, info.targetActivity)
    }

    @Test
    fun forgedOpenAndDeepLinkExtrasAreDroppedBeforeNavigation() {
        val forged = Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_MAIN
            putExtra(ReminderIntents.EXTRA_OPEN_NOTE_ID, "synthetic-note")
            putExtra("android-support-nav:controller:deepLinkIds", intArrayOf(0, 1))
        }
        ActivityScenario.launch<MainActivity>(forged).use { scenario ->
            scenario.onActivity { activity ->
                val extras = activity.intent.extras
                assertTrue(extras == null || extras.isEmpty)
            }
        }
    }
}
