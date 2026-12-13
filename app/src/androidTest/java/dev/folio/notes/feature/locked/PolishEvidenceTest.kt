package dev.folio.notes.feature.locked

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.folio.notes.core.model.AppearanceSettings
import dev.folio.notes.core.model.ThemeMode
import dev.folio.notes.design.FolioSnackbarHost
import dev.folio.notes.design.FolioTheme
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Component evidence for the 0.4.2 review. The private gate keeps FLAG_SECURE, so these images
 * render the real composables in isolation with synthetic state instead of the live screen.
 */
@RunWith(AndroidJUnit4::class)
class PolishEvidenceTest {
    @get:Rule val rule = createComposeRule()

    private val output = File(
        InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir(null),
        "polish-evidence",
    ).apply { mkdirs() }

    private val themes = mapOf(
        "light" to AppearanceSettings(themeMode = ThemeMode.LIGHT),
        "dark" to AppearanceSettings(themeMode = ThemeMode.DARK),
        "amoled" to AppearanceSettings(themeMode = ThemeMode.DARK, amoledEnabled = true),
    )

    private var scene by mutableStateOf<Pair<AppearanceSettings, @Composable () -> Unit>?>(null)
    private var started = false

    private fun capture(name: String, settings: AppearanceSettings, content: @Composable () -> Unit) {
        scene = settings to content
        if (!started) {
            started = true
            rule.setContent {
                val (s, c) = scene ?: return@setContent
                FolioTheme(s) {
                    Box(Modifier.testTag("evidence").width(411.dp).height(860.dp).background(MaterialTheme.colorScheme.surface)) {
                        key(s, c) { c() }
                    }
                }
            }
        }
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(1_000)
        rule.waitForIdle()
        val bitmap = rule.onNodeWithTag("evidence").captureToImage().asAndroidBitmap()
        File(output, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun pin(state: PinPresentation, feedback: Int = 0): @Composable () -> Unit = {
        PinPanel(state, busy = false, feedback = feedback, waitSeconds = 0, onDigit = {}, onDelete = {},
            onContinue = {}, onBiometric = {}, onUsePin = {})
    }

    @Test fun pinEmpty() = themes.forEach { (t, s) -> capture("pin-empty-$t", s, pin(PinPresentation(PinStep.Unlock, 0, 6))) }

    @Test fun pinPartial() = themes.forEach { (t, s) -> capture("pin-partial-3of6-$t", s, pin(PinPresentation(PinStep.Unlock, 3, 6))) }

    @Test fun pinError() = themes.forEach { (t, s) ->
        capture("pin-error-$t", s, pin(PinPresentation(PinStep.Unlock, 0, 4), dev.folio.notes.R.string.pin_wrong))
    }

    @Test fun biometric() = themes.forEach { (t, s) ->
        capture("biometric-$t", s, pin(PinPresentation(PinStep.Unlock, 0, 6, biometric = true)))
    }

    @Test fun snackbars() = themes.forEach { (t, s) ->
        listOf(
            "short" to "Reminder scheduled",
            "long" to "This note was moved to Trash. Notes in Trash are kept until you empty it from the navigation menu.",
        ).forEach { (kind, text) ->
            capture("snackbar-$kind-$t", s) {
                val host = remember { SnackbarHostState() }
                LaunchedEffect(Unit) { host.showSnackbar(text, actionLabel = "Undo", duration = SnackbarDuration.Indefinite) }
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                    FolioSnackbarHost(host, Modifier.fillMaxWidth())
                }
            }
        }
    }
}
