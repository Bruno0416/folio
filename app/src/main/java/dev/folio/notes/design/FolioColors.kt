package dev.folio.notes.design

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * Folio's official colour identity, Folio Coral. Every role derives from the brand seed
 * [BrandSeed] through Material Color Utilities (HCT, tonal-spot tone mapping) with the overrides
 * recorded in docs/design/brand-guidelines.md; branding/scripts/generate-palette.mjs regenerates
 * these values and branding/colors holds the measured contrast report. Every role is explicit, so
 * nothing falls back to Material's baseline purple. Composables read roles from MaterialTheme,
 * never these values directly.
 */
object FolioBrandColors {

    /** Brand seed Folio Coral #FF817B (HCT hue 22.0, chroma 55, tone 68). */
    val BrandSeed = Color(0xFFFF817B)

    val Light: ColorScheme = lightColorScheme(
        primary = Color(0xFFA33B39),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = BrandSeed,
        onPrimaryContainer = Color(0xFF410004),
        inversePrimary = BrandSeed,
        secondary = Color(0xFF775654),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFFFDAD7),
        onSecondaryContainer = Color(0xFF5D3F3D),
        tertiary = Color(0xFF785831),
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFFFDDB8),
        onTertiaryContainer = Color(0xFF5E411C),
        background = Color(0xFFFFF8F7),
        onBackground = Color(0xFF1F1A1A),
        surface = Color(0xFFFFF8F7),
        onSurface = Color(0xFF1F1A1A),
        surfaceVariant = Color(0xFFEBE0DF),
        onSurfaceVariant = Color(0xFF514442),
        surfaceTint = Color(0xFFA33B39),
        inverseSurface = Color(0xFF352F2F),
        inverseOnSurface = Color(0xFFF9EEED),
        error = Color(0xFFBE0034),
        onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFFFFDADA),
        onErrorContainer = Color(0xFF920026),
        outline = Color(0xFF847372),
        outlineVariant = Color(0xFFD6C2C0),
        scrim = Color(0xFF000000),
        surfaceBright = Color(0xFFFFF8F7),
        surfaceContainer = Color(0xFFF6EBEA),
        surfaceContainerHigh = Color(0xFFF0E6E5),
        surfaceContainerHighest = Color(0xFFEBE0DF),
        surfaceContainerLow = Color(0xFFFCF1F0),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceDim = Color(0xFFE2D8D7),
        primaryFixed = Color(0xFFFFDAD7),
        primaryFixedDim = Color(0xFFFFB3AE),
        onPrimaryFixed = Color(0xFF410004),
        onPrimaryFixedVariant = Color(0xFF832424),
        secondaryFixed = Color(0xFFFFDAD7),
        secondaryFixedDim = Color(0xFFE7BDB9),
        onSecondaryFixed = Color(0xFF2C1514),
        onSecondaryFixedVariant = Color(0xFF5D3F3D),
        tertiaryFixed = Color(0xFFFFDDB8),
        tertiaryFixedDim = Color(0xFFEABF8F),
        onTertiaryFixed = Color(0xFF2B1700),
        onTertiaryFixedVariant = Color(0xFF5E411C),
    )

    val Dark: ColorScheme = darkColorScheme(
        primary = BrandSeed,
        onPrimary = Color(0xFF640C10),
        primaryContainer = Color(0xFF832424),
        onPrimaryContainer = Color(0xFFFFDAD7),
        inversePrimary = Color(0xFFA33B39),
        secondary = Color(0xFFE7BDB9),
        onSecondary = Color(0xFF442928),
        secondaryContainer = Color(0xFF5D3F3D),
        onSecondaryContainer = Color(0xFFFFDAD7),
        tertiary = Color(0xFFEABF8F),
        onTertiary = Color(0xFF452B07),
        tertiaryContainer = Color(0xFF5E411C),
        onTertiaryContainer = Color(0xFFFFDDB8),
        background = Color(0xFF171212),
        onBackground = Color(0xFFEBE0DF),
        surface = Color(0xFF171212),
        onSurface = Color(0xFFEBE0DF),
        surfaceVariant = Color(0xFF393333),
        onSurfaceVariant = Color(0xFFD6C2C0),
        surfaceTint = BrandSeed,
        inverseSurface = Color(0xFFEBE0DF),
        inverseOnSurface = Color(0xFF352F2F),
        error = Color(0xFFFF5165),
        onError = Color(0xFF40000B),
        errorContainer = Color(0xFF920026),
        onErrorContainer = Color(0xFFFFDADA),
        outline = Color(0xFF9E8D8B),
        outlineVariant = Color(0xFF514442),
        scrim = Color(0xFF000000),
        surfaceBright = Color(0xFF3E3837),
        surfaceContainer = Color(0xFF231E1E),
        surfaceContainerHigh = Color(0xFF2E2928),
        surfaceContainerHighest = Color(0xFF393333),
        surfaceContainerLow = Color(0xFF1F1A1A),
        surfaceContainerLowest = Color(0xFF110D0D),
        surfaceDim = Color(0xFF171212),
        primaryFixed = Color(0xFFFFDAD7),
        primaryFixedDim = Color(0xFFFFB3AE),
        onPrimaryFixed = Color(0xFF410004),
        onPrimaryFixedVariant = Color(0xFF832424),
        secondaryFixed = Color(0xFFFFDAD7),
        secondaryFixedDim = Color(0xFFE7BDB9),
        onSecondaryFixed = Color(0xFF2C1514),
        onSecondaryFixedVariant = Color(0xFF5D3F3D),
        tertiaryFixed = Color(0xFFFFDDB8),
        tertiaryFixedDim = Color(0xFFEABF8F),
        onTertiaryFixed = Color(0xFF2B1700),
        onTertiaryFixedVariant = Color(0xFF5E411C),
    )

    fun colorScheme(darkTheme: Boolean): ColorScheme = if (darkTheme) Dark else Light
}

/**
 * Meanings outside the Material colour roles. Destructive equals the scheme's error role, a
 * crimson kept cooler and far more saturated than the coral brand so a routine action never
 * reads as a dangerous one. Pair every colour with an icon or explicit label.
 */
@Immutable
data class FolioSemanticColors(
    val destructive: Color,
    val onDestructive: Color,
    val warning: Color,
    val onWarning: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
    val success: Color,
    val onSuccess: Color,
    val successContainer: Color,
    val onSuccessContainer: Color,
    val info: Color,
    val onInfo: Color,
    val infoContainer: Color,
    val onInfoContainer: Color,
)

object FolioSemanticPalette {
    val Light = FolioSemanticColors(
        destructive = Color(0xFFBE0034),
        onDestructive = Color(0xFFFFFFFF),
        warning = Color(0xFF8A5100),
        onWarning = Color(0xFFFFFFFF),
        warningContainer = Color(0xFFFFDCBD),
        onWarningContainer = Color(0xFF2C1600),
        success = Color(0xFF1A6C31),
        onSuccess = Color(0xFFFFFFFF),
        successContainer = Color(0xFFA3F5AA),
        onSuccessContainer = Color(0xFF002108),
        info = Color(0xFF215FA6),
        onInfo = Color(0xFFFFFFFF),
        infoContainer = Color(0xFFD5E3FF),
        onInfoContainer = Color(0xFF001C3B),
    )

    val Dark = FolioSemanticColors(
        destructive = Color(0xFFFF5165),
        onDestructive = Color(0xFF40000B),
        warning = Color(0xFFFFB86E),
        onWarning = Color(0xFF492900),
        warningContainer = Color(0xFF693C00),
        onWarningContainer = Color(0xFFFFDCBD),
        success = Color(0xFF88D990),
        onSuccess = Color(0xFF003913),
        successContainer = Color(0xFF00531F),
        onSuccessContainer = Color(0xFFA3F5AA),
        info = Color(0xFFA6C8FF),
        onInfo = Color(0xFF003060),
        infoContainer = Color(0xFF004787),
        onInfoContainer = Color(0xFFD5E3FF),
    )

    /** Keeps destructive aligned with the active scheme's error role, dynamic colour included. */
    fun forScheme(scheme: ColorScheme, darkTheme: Boolean): FolioSemanticColors =
        (if (darkTheme) Dark else Light).copy(destructive = scheme.error, onDestructive = scheme.onError)
}

val LocalFolioSemanticColors = staticCompositionLocalOf { FolioSemanticPalette.Light }
