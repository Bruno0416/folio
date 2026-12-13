package dev.folio.notes.core.model

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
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
    /**
     * Material You colours instead of Folio's official theme. Off for new installs so the brand
     * theme is the first impression; an explicit earlier choice is kept.
     */
    val useDynamicColor: Boolean = false,
    /**
     * True black backgrounds whenever the effective theme is dark. Independent of [themeMode]: it
     * is kept while the app is light and applies as soon as the theme resolves to dark.
     */
    val amoledEnabled: Boolean = false,
    val layoutMode: LibraryLayoutMode = LibraryLayoutMode.GRID,
    val density: ContentDensity = ContentDensity.COMFORTABLE,
    val editorTextSize: EditorTextSize = EditorTextSize.NORMAL,
    val font: AppFont = AppFont.FOLIO,
    /** Limits decorative movement in addition to the Android animation scale. Not part of appearance reset. */
    val reduceMotion: Boolean = false,
    /** Allows Folio's semantic haptic feedback, subject to the Android touch feedback setting. Not part of appearance reset. */
    val hapticsEnabled: Boolean = true,
)
