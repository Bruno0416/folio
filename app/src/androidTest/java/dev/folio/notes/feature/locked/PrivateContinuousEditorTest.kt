package dev.folio.notes.feature.locked

import android.content.Context
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.folio.notes.core.model.AppearanceSettings
import dev.folio.notes.core.model.SystemFolioClock
import dev.folio.notes.data.db.FolioDatabase
import dev.folio.notes.design.FolioTheme
import dev.folio.notes.feature.editor.EDITOR_BODY_FIELD_TAG
import dev.folio.notes.feature.editor.domain.DefaultMarkdownEngine
import dev.folio.notes.feature.locked.data.VaultRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PrivateContinuousEditorTest {
    @get:Rule val compose = createComposeRule()

    @OptIn(ExperimentalTestApi::class)
    @Test fun editsLegacyTitleAcrossParagraphsAndReopensSealedDocument(): Unit = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = "continuous-${UUID.randomUUID()}.db"
        val db = FolioDatabase.create(context, name)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val engine = DefaultMarkdownEngine()
        val vault = VaultRepository(db, engine, SystemFolioClock)
        val password = "Synthetic document fixture".toCharArray()
        try {
            val writes = PrivateWrites(vault, scope)
            vault.setup(password)
            val id = vault.createNote().id
            writes.stage(id, "Title", "Body\nBody")
            writes.flush()
            compose.setContent {
                FolioTheme {
                    PrivateEditor(vault, writes, id, engine, AppearanceSettings(), actions = PrivateEditorActions(), onClose = {})
                }
            }
            compose.waitUntil(5_000) { compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isNotEmpty() }
            compose.onAllNodes(hasSetTextAction()).assertCountEquals(1)
            val field = compose.onNodeWithTag(EDITOR_BODY_FIELD_TAG)
            field.performTextInputSelection(TextRange(5))
            field.performTextInput("\n")
            field.performTextInput("Middle")
            compose.waitForIdle()
            writes.flush()
            vault.lock()
            vault.unlock(password)
            assertEquals("Title\nMiddle\nBody\nBody", vault.getNote(id)?.documentMarkdown)
        } finally {
            password.fill('\u0000')
            vault.lock()
            scope.cancel()
            db.close()
            context.deleteDatabase(name)
        }
    }
}
