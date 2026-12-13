package dev.folio.notes.design

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

/**
 * Folio's official colour identity. Every role derives from the brand seed [BrandSeed] through
 * Material Color Utilities (HCT, tonal-spot tone mapping) with the overrides recorded in
 * branding/guidelines/visual-identity.md; branding/colors holds the generator and the measured
 * contrast report. Composables read roles from MaterialTheme, never these values directly.
 */
object FolioBrandColors {

    /** Brand seed #27F5CC (HCT hue 176.5, chroma 60, tone 87). */
    val BrandSeed = Color(0xFF27F5CC)

    val Light: ColorScheme = lightColorScheme(
        primary = Color(0xFF006B58),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = BrandSeed,
        onPrimaryContainer = Color(0xFF00382C),
        inversePrimary = BrandSeed,
        secondary = Color(0xFF46645E),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFC9E9E2),
        onSecondaryContainer = Color(0xFF2F4C47),
        tertiary = Color(0xFF3B6378),
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFC1E8FF),
        onTertiaryContainer = Color(0xFF214B5F),
        background = Color(0xFFF5FBF7),
        onBackground = Color(0xFF171D1B),
        surface = Color(0xFFF5FBF7),
        onSurface = Color(0xFF171D1B),
        surfaceVariant = Color(0xFFDEE4E0),
        onSurfaceVariant = Color(0xFF3D4945),
        surfaceTint = Color(0xFF006B58),
        surfaceDim = Color(0xFFD5DBD7),
        surfaceBright = Color(0xFFF5FBF7),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFEFF5F1),
        surfaceContainer = Color(0xFFE9EFEB),
        surfaceContainerHigh = Color(0xFFE3EAE6),
        surfaceContainerHighest = Color(0xFFDEE4E0),
        inverseSurface = Color(0xFF2B322F),
        inverseOnSurface = Color(0xFFECF2EE),
        outline = Color(0xFF6D7A75),
        outlineVariant = Color(0xFFBCCAC3),
        scrim = Color(0xFF000000),
        error = Color(0xFFBA1A1A),
        onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFFFFDAD6),
        onErrorContainer = Color(0xFF93000A),
        primaryFixed = Color(0xFF39FED4),
        primaryFixedDim = Color(0xFF00E0B9),
        onPrimaryFixed = Color(0xFF002019),
        onPrimaryFixedVariant = Color(0xFF005141),
        secondaryFixed = Color(0xFFC9E9E2),
        secondaryFixedDim = Color(0xFFADCDC6),
        onSecondaryFixed = Color(0xFF01201C),
        onSecondaryFixedVariant = Color(0xFF2F4C47),
        tertiaryFixed = Color(0xFFC1E8FF),
        tertiaryFixedDim = Color(0xFFA3CCE4),
        onTertiaryFixed = Color(0xFF001E2B),
        onTertiaryFixedVariant = Color(0xFF214B5F),
    )

    val Dark: ColorScheme = darkColorScheme(
        primary = BrandSeed,
        onPrimary = Color(0xFF00382C),
        primaryContainer = Color(0xFF005141),
        onPrimaryContainer = Color(0xFF39FED4),
        inversePrimary = Color(0xFF006B58),
        secondary = Color(0xFFADCDC6),
        onSecondary = Color(0xFF183531),
        secondaryContainer = Color(0xFF2F4C47),
        onSecondaryContainer = Color(0xFFC9E9E2),
        tertiary = Color(0xFFA3CCE4),
        onTertiary = Color(0xFF023547),
        tertiaryContainer = Color(0xFF214B5F),
        onTertiaryContainer = Color(0xFFC1E8FF),
        background = Color(0xFF0F1513),
        onBackground = Color(0xFFDEE4E0),
        surface = Color(0xFF0F1513),
        onSurface = Color(0xFFDEE4E0),
        surfaceVariant = Color(0xFF303634),
        onSurfaceVariant = Color(0xFFBCCAC3),
        surfaceTint = BrandSeed,
        surfaceDim = Color(0xFF0F1513),
        surfaceBright = Color(0xFF343B38),
        surfaceContainerLowest = Color(0xFF090F0D),
        surfaceContainerLow = Color(0xFF171D1B),
        surfaceContainer = Color(0xFF1B211F),
        surfaceContainerHigh = Color(0xFF252B29),
        surfaceContainerHighest = Color(0xFF303634),
        inverseSurface = Color(0xFFDEE4E0),
        inverseOnSurface = Color(0xFF2B322F),
        outline = Color(0xFF86948E),
        outlineVariant = Color(0xFF3D4945),
        scrim = Color(0xFF000000),
        error = Color(0xFFFFB4AB),
        onError = Color(0xFF690005),
        errorContainer = Color(0xFF93000A),
        onErrorContainer = Color(0xFFFFDAD6),
        primaryFixed = Color(0xFF39FED4),
        primaryFixedDim = Color(0xFF00E0B9),
        onPrimaryFixed = Color(0xFF002019),
        onPrimaryFixedVariant = Color(0xFF005141),
        secondaryFixed = Color(0xFFC9E9E2),
        secondaryFixedDim = Color(0xFFADCDC6),
        onSecondaryFixed = Color(0xFF01201C),
        onSecondaryFixedVariant = Color(0xFF2F4C47),
        tertiaryFixed = Color(0xFFC1E8FF),
        tertiaryFixedDim = Color(0xFFA3CCE4),
        onTertiaryFixed = Color(0xFF001E2B),
        onTertiaryFixedVariant = Color(0xFF214B5F),
    )

    fun colorScheme(darkTheme: Boolean): ColorScheme = if (darkTheme) Dark else Light
}
