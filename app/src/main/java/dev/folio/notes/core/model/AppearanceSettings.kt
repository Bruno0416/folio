package dev.folio.notes.core.model

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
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
)
