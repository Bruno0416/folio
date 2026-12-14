package dev.folio.notes.app

import android.content.Intent
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.folio.notes.reminders.OpenNoteToken
import dev.folio.notes.reminders.ReminderIntents
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** The exported launcher activity must not accept note or navigation requests from other apps. */
@RunWith(AndroidJUnit4::class)
class ExternalEntryPointTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun openNoteTokenIsStableAndUnguessable() {
        val first = OpenNoteToken.get(context)
        assertEquals(64, first.length)
        assertEquals(first, OpenNoteToken.get(context))
        assertTrue(java.io.File(context.noBackupFilesDir, "open_note_token").isFile)
    }

    @Test
    fun forgedOpenAndDeepLinkExtrasAreDroppedBeforeNavigation() {
        val forged = Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_MAIN
            putExtra(ReminderIntents.EXTRA_OPEN_NOTE_ID, "synthetic-note")
            putExtra(ReminderIntents.EXTRA_OPEN_NOTE_TOKEN, "f".repeat(64))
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
