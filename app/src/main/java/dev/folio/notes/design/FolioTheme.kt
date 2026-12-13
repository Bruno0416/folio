package dev.folio.notes.design

import dev.folio.notes.core.model.AppFont
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalHapticFeedback
import io.github.bruno0416.motion.LocalReducedMotion
import io.github.bruno0416.motion.rememberReducedMotion
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.folio.notes.core.model.AppearanceSettings
import dev.folio.notes.core.model.ContentDensity
import dev.folio.notes.core.model.ThemeMode

@Immutable
data class FolioSpacingTokens(
    val screenMargin: Dp = 16.dp,
    val noteItemGap: Dp = 12.dp,
    val cardPaddingHorizontal: Dp = 16.dp,
    val cardPaddingVertical: Dp = 14.dp,
    val listRowPaddingVertical: Dp = 12.dp,
    val sectionHeaderToContent: Dp = 8.dp,
    val cardRadius: Dp = 20.dp,
) {
    val sectionToNextHeader: Dp get() = sectionHeaderToContent * 2
}

val LocalFolioSpacing = staticCompositionLocalOf { FolioSpacingTokens() }

fun spacingForDensity(density: ContentDensity): FolioSpacingTokens =
    when (density) {
        ContentDensity.COMFORTABLE -> FolioSpacingTokens(
            screenMargin = 16.dp,
            noteItemGap = 12.dp,
            cardPaddingHorizontal = 16.dp,
            cardPaddingVertical = 14.dp,
            listRowPaddingVertical = 12.dp,
            sectionHeaderToContent = 8.dp,
            cardRadius = 20.dp,
        )
        ContentDensity.COMPACT -> FolioSpacingTokens(
            screenMargin = 16.dp,
            noteItemGap = 8.dp,
            cardPaddingHorizontal = 14.dp,
            cardPaddingVertical = 10.dp,
            listRowPaddingVertical = 8.dp,
            sectionHeaderToContent = 8.dp,
            cardRadius = 16.dp,
        )
    }

val FolioShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

val FolioTypography = Typography(
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 26.sp,
        lineHeight = 32.sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
)


private val systemTypography = FolioTypography.run {
    copy(
        displayLarge = displayLarge.copy(fontFamily = FontFamily.Default),
        displayMedium = displayMedium.copy(fontFamily = FontFamily.Default),
        displaySmall = displaySmall.copy(fontFamily = FontFamily.Default),
        headlineLarge = headlineLarge.copy(fontFamily = FontFamily.Default),
        headlineMedium = headlineMedium.copy(fontFamily = FontFamily.Default),
        headlineSmall = headlineSmall.copy(fontFamily = FontFamily.Default),
        titleLarge = titleLarge.copy(fontFamily = FontFamily.Default),
        titleMedium = titleMedium.copy(fontFamily = FontFamily.Default),
        titleSmall = titleSmall.copy(fontFamily = FontFamily.Default),
        bodyLarge = bodyLarge.copy(fontFamily = FontFamily.Default),
        bodyMedium = bodyMedium.copy(fontFamily = FontFamily.Default),
        bodySmall = bodySmall.copy(fontFamily = FontFamily.Default),
        labelLarge = labelLarge.copy(fontFamily = FontFamily.Default),
        labelMedium = labelMedium.copy(fontFamily = FontFamily.Default),
        labelSmall = labelSmall.copy(fontFamily = FontFamily.Default),
    )
}

fun isDarkThemeFor(themeMode: ThemeMode, systemInDarkTheme: Boolean): Boolean =
    when (themeMode) {
        ThemeMode.SYSTEM -> systemInDarkTheme
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

fun supportsDynamicColor(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

/** AMOLED is a separate switch that only takes effect when the effective theme is dark. */
fun isAmoledActive(settings: AppearanceSettings, darkTheme: Boolean): Boolean =
    darkTheme && settings.amoledEnabled

/**
 * Final scheme: the device's dynamic scheme when Material You is on and available, Folio Coral
 * otherwise, then AMOLED applied to the dark result. A dynamic scheme is never re-seeded.
 */
fun folioColorScheme(
    settings: AppearanceSettings,
    darkTheme: Boolean,
    dynamicScheme: ColorScheme?,
): ColorScheme {
    val base = dynamicScheme ?: FolioBrandColors.colorScheme(darkTheme)
    return if (isAmoledActive(settings, darkTheme)) base.toAmoled() else base
}

@Composable
fun resolveFolioColorScheme(
    settings: AppearanceSettings,
    darkTheme: Boolean,
): ColorScheme {
    val context = LocalContext.current
    val dynamic = if (settings.useDynamicColor && supportsDynamicColor()) {
        if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else {
        null
    }
    return folioColorScheme(settings, darkTheme, dynamic)
}

/** True black used by AMOLED backgrounds. */
val AmoledBlack = Color(0xFF000000)

/**
 * Converts a dark scheme, dynamic or manual, into its AMOLED variant. Primary backgrounds become
 * true black, while containers keep a reduced tonal step above black so cards, sheets, menus and
 * fields remain distinguishable. Accent and content roles are preserved, so contrast stays that
 * of the source dark scheme or higher.
 */
fun ColorScheme.toAmoled(): ColorScheme = copy(
    background = AmoledBlack,
    surface = AmoledBlack,
    surfaceDim = AmoledBlack,
    surfaceContainerLowest = AmoledBlack,
    surfaceContainerLow = lerp(surfaceContainerLow, AmoledBlack, 0.45f),
    surfaceContainer = lerp(surfaceContainer, AmoledBlack, 0.3f),
    surfaceContainerHigh = lerp(surfaceContainerHigh, AmoledBlack, 0.15f),
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun FolioTheme(
    settings: AppearanceSettings = AppearanceSettings(),
    hapticTrace: HapticTraceSink? = null,
    content: @Composable () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val darkTheme = isDarkThemeFor(settings.themeMode, systemDark)
    val colorScheme = resolveFolioColorScheme(settings, darkTheme)
    val spacing = spacingForDensity(settings.density)
    val motionMode = MotionMode.resolve(
        userReduceMotion = settings.reduceMotion,
        animatorDurationScale = if (rememberReducedMotion()) 0f else 1f,
    )
    val (haptics, hapticsEnabled) = rememberFolioHaptics(settings.hapticsEnabled, hapticTrace)
    val platformHaptics = LocalHapticFeedback.current
    val gatedHaptics = remember(platformHaptics) { GatedHapticFeedback(platformHaptics, hapticsEnabled) }

    CompositionLocalProvider(
        LocalFolioSpacing provides spacing,
        LocalMotionMode provides motionMode,
        LocalReducedMotion provides motionMode.reduced,
        LocalFolioHaptics provides haptics,
        LocalHapticFeedback provides gatedHaptics,
        LocalFolioSemanticColors provides FolioSemanticPalette.forScheme(colorScheme, darkTheme),
    ) {
        MaterialExpressiveTheme(
            colorScheme = colorScheme,
            // Reduced and Disabled modes make Material's own movement land at once (sheets, drawer,
            // menus, switches, selection controls); see ReducedMotionScheme.
            motionScheme = materialMotionScheme(motionMode),
            shapes = FolioShapes,
            typography = if (settings.font == AppFont.SYSTEM) systemTypography else FolioTypography,
            content = content,
        )
    }
}
