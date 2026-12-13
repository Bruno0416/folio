package dev.folio.notes.feature.locked

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.folio.notes.R
import dev.folio.notes.core.model.AppearanceSettings
import dev.folio.notes.core.model.SystemFolioClock
import dev.folio.notes.data.db.FolioDatabase
import dev.folio.notes.design.FolioTheme
import dev.folio.notes.feature.editor.domain.DefaultMarkdownEngine
import dev.folio.notes.feature.locked.data.VaultRepository
import java.util.UUID
import kotlinx.coroutines.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PrivateActionLabelTest {
    @get:Rule val compose = createComposeRule()

    @Test fun privateLibraryNewNoteControlHasAnAccessibleActionName(): Unit = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val name = "label-${UUID.randomUUID()}.db"
        val db = FolioDatabase.create(context, name)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val engine = DefaultMarkdownEngine()
            val vault = VaultRepository(db, engine, SystemFolioClock)
            val writes = PrivateWrites(vault, scope)
            vault.setup("Synthetic test passphrase".toCharArray())
            compose.setContent {
                FolioTheme {
                    PrivateLibrary(vault, writes, 0, false, "", AppearanceSettings(), engine, {}, {}, {}, {})
                }
            }
            val label = context.getString(R.string.private_new_note)
            compose.onNode(hasContentDescription(label) and hasClickAction()).assertIsDisplayed()
        } finally {
            scope.cancel()
            db.close()
            context.deleteDatabase(name)
        }
    }
}
