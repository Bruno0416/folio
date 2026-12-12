package dev.folio.notes.feature.locked

import androidx.activity.compose.setContent
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import dev.folio.notes.R
import dev.folio.notes.app.MainActivity
import dev.folio.notes.core.model.AppearanceSettings
import dev.folio.notes.core.model.SystemFolioClock
import dev.folio.notes.data.db.FolioDatabase
import dev.folio.notes.design.FolioTheme
import dev.folio.notes.feature.editor.domain.DefaultMarkdownEngine
import dev.folio.notes.feature.locked.data.VaultRepository
import java.util.UUID
import org.junit.Rule
import org.junit.Test

class FirstPrivateEntryTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun asynchronouslyLoadedEmptyVaultShowsWelcomeAndCompletesRealSetup() {
        val activity = compose.activity
        val name = "welcome-${UUID.randomUUID()}.db"
        val db = FolioDatabase.create(activity, name)
        val engine = DefaultMarkdownEngine()
        val vault = VaultRepository(db, engine, SystemFolioClock)
        fun label(id: Int) = activity.getString(id)
        fun visibleText(text: String): Boolean = compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        try {
            compose.runOnUiThread {
                activity.setContent {
                    FolioTheme { LockedScreen(vault, engine, AppearanceSettings(), onExit = {}) }
                }
            }
            compose.waitUntil(15_000) { visibleText(label(R.string.pin_create)) }
            compose.onNodeWithText(label(R.string.pin_create)).assertIsDisplayed().performClick()
            for (digit in "0126") compose.onNodeWithText(digit.toString()).performClick()
            compose.onNodeWithText(label(R.string.pin_continue)).performScrollTo().performClick()
            compose.onNodeWithText(label(R.string.pin_repeat)).assertIsDisplayed()
            for (digit in "0126") compose.onNodeWithText(digit.toString()).performClick()
            val newNote = hasContentDescription(label(R.string.private_new_note)) and hasClickAction()
            compose.waitUntil(45_000) {
                visibleText(label(R.string.pin_not_now)) || compose.onAllNodes(newNote).fetchSemanticsNodes().isNotEmpty()
            }
            if (visibleText(label(R.string.pin_not_now))) compose.onNodeWithText(label(R.string.pin_not_now)).performClick()
            compose.onNode(newNote).assertIsDisplayed()
        } finally {
            compose.runOnUiThread { activity.setContent {} }
            vault.lock()
            db.close()
            activity.deleteDatabase(name)
        }
    }
}
