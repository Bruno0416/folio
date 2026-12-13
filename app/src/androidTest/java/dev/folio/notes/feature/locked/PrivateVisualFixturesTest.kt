package dev.folio.notes.feature.locked

import android.graphics.Bitmap
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.folio.notes.R
import dev.folio.notes.core.model.AppearanceSettings
import dev.folio.notes.core.model.ThemeMode
import dev.folio.notes.design.AppIcons
import dev.folio.notes.design.FolioTheme
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Instrumentation-only visual fixtures. No database, vault session, key or user input is opened. */
@RunWith(AndroidJUnit4::class)
class PrivateVisualFixturesTest {
    @get:Rule val compose = createComposeRule()

    @OptIn(ExperimentalMaterial3Api::class)
    @Test fun renderSyntheticOnboardingAndSecurityStates() {
        val root = File(ApplicationProvider.getApplicationContext<android.content.Context>().cacheDir, "private-ui-fixtures").apply { mkdirs() }
        var screen by mutableStateOf("welcome")
        var dark by mutableStateOf(false)
        compose.setContent {
            FolioTheme(AppearanceSettings(themeMode = if (dark) ThemeMode.DARK else ThemeMode.LIGHT)) {
                Scaffold(topBar = {
                    TopAppBar(title = { Text(stringResource(if (screen == "security") R.string.private_security else R.string.private_section)) },
                        navigationIcon = { IconButton(onClick = {}) { Icon(AppIcons.ArrowBack, null) } })
                }) { padding ->
                    Column(Modifier.fillMaxSize().padding(padding)) {
                        when (screen) {
                            "welcome" -> GateIntro {}
                            "setup", "confirm", "mismatch", "unlock" -> PinPanel(
                                state = PinPresentation(when (screen) {
                                    "setup" -> PinStep.Create
                                    "unlock" -> PinStep.Unlock
                                    else -> PinStep.Confirm
                                }, digits = 2, length = 6, mismatch = screen == "mismatch"),
                                busy = false, feedback = 0, waitSeconds = 0, onDigit = {}, onDelete = {},
                                onContinue = {}, onBiometric = if (screen == "unlock") ({}) else null,
                            )
                            "biometrics" -> GateChoice(R.string.pin_quick, R.string.pin_quick_detail,
                                R.string.private_biometric, true, {}, {})
                            "empty" -> Column(Modifier.padding(horizontal = 16.dp)) {
                                IconButton(onClick = {}) { Icon(AppIcons.Search, null) }
                                GateHeading(stringResource(R.string.private_empty))
                                Spacer(Modifier.weight(1f))
                                ExtendedFloatingActionButton(onClick = {}, icon = { Icon(AppIcons.Edit, null) }, text = { Text(stringResource(R.string.private_new_note)) })
                            }
                            "security" -> PrivateSecurity(false, true, androidx.biometric.BiometricManager.BIOMETRIC_SUCCESS) {}
                        }
                    }
                }
            }
        }
        for (night in listOf(false, true)) {
            for (state in listOf("welcome", "setup", "confirm", "mismatch", "biometrics", "unlock", "empty", "security")) {
                compose.runOnIdle { dark = night; screen = state }
                compose.waitForIdle()
                val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
                File(root, "$state-${if (night) "dark" else "light"}.png").outputStream().use {
                    check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
                }
            }
        }
    }
}
