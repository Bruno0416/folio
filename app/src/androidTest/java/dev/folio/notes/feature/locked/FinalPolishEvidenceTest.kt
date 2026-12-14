package dev.folio.notes.feature.locked

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.folio.notes.R
import dev.folio.notes.core.model.AppearanceSettings
import dev.folio.notes.core.model.ThemeMode
import dev.folio.notes.design.AppIcons
import dev.folio.notes.design.FolioEmptyState
import dev.folio.notes.design.FolioTheme
import dev.folio.notes.feature.settings.ResetAppearanceDialog
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Evidence images for the reset dialog, the Locked intro and the empty-state reference. */
@RunWith(AndroidJUnit4::class)
class FinalPolishEvidenceTest {
    @get:Rule val rule = createComposeRule()

    private val output = File(
        InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir(null),
        "polish-evidence",
    ).apply { mkdirs() }

    private val light = AppearanceSettings(themeMode = ThemeMode.LIGHT)
    private val dark = AppearanceSettings(themeMode = ThemeMode.DARK)
    private val amoled = AppearanceSettings(themeMode = ThemeMode.DARK, amoledEnabled = true)

    private fun save(name: String, node: SemanticsNodeInteraction) {
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(1_000)
        rule.waitForIdle()
        val bitmap = node.captureToImage().asAndroidBitmap()
        File(output, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun screen(name: String, settings: AppearanceSettings, content: @Composable () -> Unit) {
        rule.setContent {
            FolioTheme(settings) {
                Box(Modifier.testTag("evidence").width(411.dp).height(860.dp).background(MaterialTheme.colorScheme.surface)) {
                    content()
                }
            }
        }
        save(name, rule.onNodeWithTag("evidence"))
    }

    private fun resetDialog(name: String, settings: AppearanceSettings) {
        rule.setContent {
            FolioTheme(settings) {
                Box(Modifier.width(411.dp).height(860.dp).background(MaterialTheme.colorScheme.surface)) {
                    ResetAppearanceDialog(onDismissRequest = {}, onReset = {})
                }
            }
        }
        save(name, rule.onNode(isDialog()))
    }

    @Test fun resetDialogLight() = resetDialog("reset-dialog-light", light)

    @Test fun resetDialogDark() = resetDialog("reset-dialog-dark", dark)

    @Test fun resetDialogAmoled() = resetDialog("reset-dialog-amoled", amoled)

    @Test fun lockedIntroLight() = screen("locked-intro-light", light) { GateIntro {} }

    @Test fun lockedIntroDark() = screen("locked-intro-dark", dark) { GateIntro {} }

    @Test fun emptyStateFavoritesReference() = screen("empty-favorites-reference-light", light) {
        FolioEmptyState(
            icon = AppIcons.Star,
            title = stringResource(R.string.empty_favorites_title),
            subtitle = stringResource(R.string.empty_favorites_subtitle),
        )
    }
}
