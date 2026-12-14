package dev.folio.notes.feature.about

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.folio.notes.core.model.AppearanceSettings
import dev.folio.notes.core.model.ThemeMode
import dev.folio.notes.design.FolioTheme
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Visual evidence for About in light, dark, AMOLED, 200 % font scale and right-to-left. */
@RunWith(AndroidJUnit4::class)
class AboutEvidenceTest {
    @get:Rule val rule = createComposeRule()

    private val output = File(
        InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir(null),
        "about-evidence",
    ).apply { mkdirs() }

    private data class Scene(
        val settings: AppearanceSettings,
        val fontScale: Float = 1f,
        val direction: LayoutDirection = LayoutDirection.Ltr,
    )

    private var scene by mutableStateOf<Scene?>(null)
    private var started = false

    private fun capture(name: String, next: Scene) {
        scene = next
        if (!started) {
            started = true
            rule.setContent {
                val s = scene ?: return@setContent
                val base = LocalDensity.current
                FolioTheme(s.settings) {
                    CompositionLocalProvider(
                        LocalDensity provides Density(base.density, s.fontScale),
                        LocalLayoutDirection provides s.direction,
                    ) {
                        Box(Modifier.testTag("evidence").width(411.dp).height(1400.dp).background(MaterialTheme.colorScheme.surface)) {
                            key(s) { AboutScreen(onNavigateBack = {}, onOpenPrivacyPolicy = {}, onOpenLicenses = {}, onOpenProjectLicense = {}) }
                        }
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

    private val light = AppearanceSettings(themeMode = ThemeMode.LIGHT)
    private val dark = AppearanceSettings(themeMode = ThemeMode.DARK)

    @Test fun aboutScreen() {
        capture("about-light", Scene(light))
        capture("about-dark", Scene(dark))
        capture("about-amoled", Scene(dark.copy(amoledEnabled = true)))
        capture("about-font-200", Scene(light, fontScale = 2f))
        capture("about-rtl", Scene(light, direction = LayoutDirection.Rtl))
        capture("about-rtl-dark-font-200", Scene(dark, fontScale = 2f, direction = LayoutDirection.Rtl))
    }
}
