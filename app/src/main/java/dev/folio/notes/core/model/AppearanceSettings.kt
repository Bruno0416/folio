package dev.folio.notes.core.model

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK,

    /** Dark theme whose primary backgrounds are true black for OLED displays. */
    AMOLED,
}

enum class ManualPalette {
    INDIGO,
    GREEN,
    ROSE,
    AMBER,
}

enum class LibraryLayoutMode {
    GRID,
    LIST,
}

enum class ContentDensity {
    COMFORTABLE,
    COMPACT,
}

enum class EditorTextSize {
    SMALL,
    NORMAL,
    LARGE,
}

enum class AppFont { FOLIO, SYSTEM }

data class AppearanceSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val useDynamicColor: Boolean = true,
    val manualPalette: ManualPalette = ManualPalette.INDIGO,
    val layoutMode: LibraryLayoutMode = LibraryLayoutMode.GRID,
    val density: ContentDensity = ContentDensity.COMFORTABLE,
    val editorTextSize: EditorTextSize = EditorTextSize.NORMAL,
    val font: AppFont = AppFont.FOLIO,
    /** Limits decorative movement in addition to the Android animation scale. Not part of appearance reset. */
    val reduceMotion: Boolean = false,
    /** Allows Folio's semantic haptic feedback, subject to the Android touch feedback setting. Not part of appearance reset. */
    val hapticsEnabled: Boolean = true,
)
