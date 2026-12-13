package dev.folio.notes.design

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import dev.folio.notes.core.model.AppearanceSettings
import dev.folio.notes.core.model.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class FolioThemeResolutionTest {

    private enum class Result { LIGHT, DARK, AMOLED }

    /** The twelve rows of the theme × system × AMOLED matrix, with and without Material You. */
    @Test
    fun themeAndAmoledMatrix() {
        val expected = mapOf(
            Triple(ThemeMode.SYSTEM, false, false) to Result.LIGHT,
            Triple(ThemeMode.SYSTEM, false, true) to Result.LIGHT,
            Triple(ThemeMode.SYSTEM, true, false) to Result.DARK,
            Triple(ThemeMode.SYSTEM, true, true) to Result.AMOLED,
            Triple(ThemeMode.LIGHT, false, false) to Result.LIGHT,
            Triple(ThemeMode.LIGHT, false, true) to Result.LIGHT,
            Triple(ThemeMode.LIGHT, true, false) to Result.LIGHT,
            Triple(ThemeMode.LIGHT, true, true) to Result.LIGHT,
            Triple(ThemeMode.DARK, false, false) to Result.DARK,
            Triple(ThemeMode.DARK, false, true) to Result.AMOLED,
            Triple(ThemeMode.DARK, true, false) to Result.DARK,
            Triple(ThemeMode.DARK, true, true) to Result.AMOLED,
        )
        assertEquals(12, expected.size)
        for (dynamic in listOf(false, true)) {
            for ((key, result) in expected) {
                val (mode, systemDark, amoled) = key
                val settings = AppearanceSettings(themeMode = mode, amoledEnabled = amoled, useDynamicColor = dynamic)
                val dark = isDarkThemeFor(mode, systemDark)
                val dynamicScheme = if (dynamic) (if (dark) DynamicDark else DynamicLight) else null
                val scheme = folioColorScheme(settings, dark, dynamicScheme)
                val actual = when {
                    !dark -> Result.LIGHT
                    scheme.background == AmoledBlack -> Result.AMOLED
                    else -> Result.DARK
                }
                assertEquals("$key dynamic=$dynamic", result, actual)
                val expectedPrimary = when {
                    dynamic && dark -> DynamicDark.primary
                    dynamic -> DynamicLight.primary
                    else -> FolioBrandColors.colorScheme(dark).primary
                }
                assertEquals("primary $key dynamic=$dynamic", expectedPrimary, scheme.primary)
            }
        }
    }

    @Test
    fun amoledKeepsDynamicAccentsAndLayeredContainers() {
        val scheme = folioColorScheme(AppearanceSettings(amoledEnabled = true, useDynamicColor = true), true, DynamicDark)
        assertEquals(DynamicDark.primary, scheme.primary)
        assertEquals(DynamicDark.secondary, scheme.secondary)
        assertEquals(DynamicDark.tertiary, scheme.tertiary)
        assertEquals(AmoledBlack, scheme.surface)
        assertNotEquals(AmoledBlack, scheme.surfaceContainer)
        assertNotEquals(AmoledBlack, scheme.surfaceContainerHigh)
    }

    @Test
    fun officialThemeIsCoralAndErrorIsNotTheBrand() {
        assertEquals(Color(0xFFFF817B), FolioBrandColors.BrandSeed)
        assertEquals(FolioBrandColors.BrandSeed, FolioBrandColors.Light.primaryContainer)
        assertEquals(FolioBrandColors.BrandSeed, FolioBrandColors.Dark.primary)
        assertNotEquals(FolioBrandColors.BrandSeed, FolioBrandColors.Light.error)
        assertNotEquals(FolioBrandColors.BrandSeed, FolioBrandColors.Dark.error)
        assertEquals(FolioBrandColors.Light.error, FolioSemanticPalette.forScheme(FolioBrandColors.Light, false).destructive)
    }

    private companion object {
        val DynamicLight = lightColorScheme(primary = Color(0xFF3F5F90), secondary = Color(0xFF555F71), tertiary = Color(0xFF6F5675))
        val DynamicDark = darkColorScheme(primary = Color(0xFFA8C8FF), secondary = Color(0xFFBDC7DC), tertiary = Color(0xFFDBBCE1))
    }
}
