# Design system

Folio uses Material 3 Expressive through `MaterialExpressiveTheme`. Shared tokens and components live in `app/src/main/java/dev/folio/notes/design`. Feature packages compose these components and keep no private copies of them.

## Interaction geometry

Every pressable surface clips its feedback to the shape the user sees.

- Use `Modifier.shapedClickable(shape, …)` (`FolioInteraction.kt`) for cards, rows and tiles. It applies `clip(shape)` before `combinedClickable`. If the clickable modifier sits outside the `Surface` clip, Android draws a rectangular ripple past rounded corners, which was the 0.3.1 defect.
- Do not use `shapedClickable` on a surface that casts a shadow. The clip removes the shadow. Pass the click to the `Surface` overload instead.
- Inline controls inside text, such as Markdown checkboxes, keep a 48 dp touch width. Their toggle band never extends into the next or previous line. Feedback is a rounded halo concentric with the visible box: the halo radius equals the box radius plus the gap.

## Concentric radii

The outer radius equals the inner radius plus the padding between them: `R_ext = R_int + padding`.

| Token (`SettingsGeometry`) | Value |
| --- | --- |
| Content padding, all four sides | 12 dp |
| Icon container | 36 dp, 12 dp radius |
| Group outer radius | 24 dp (12 + 12) |
| Inner radius between rows of one group | 4 dp |
| Gap between rows | 2 dp |
| Section spacing above headers | twice the spacing below them |

`SettingsListItem`, `SettingsGroup` and `SettingsSectionHeader` apply these values. Bottom sheet rows (`SheetItems.kt`) and the private security screen use the same tokens. At font scale 1.5 and above, trailing content moves below the text so labels do not truncate.

## Note cards

`NoteCard` is the only card used for notes, in the public library and in Locked notes alike.

- With pin or favorite indicators, the header is one row: the indicators sit at the start and the overflow button at the end. The title and preview follow at full width.
- With no indicators, the title shares its row with the overflow button.
- Pinned cards use `surfaceContainerHigh`. Other cards use `surfaceContainer`.
- A long press opens the same actions as the overflow button.

## Text fields

`FolioTextField` has two variants: `Filled`, used for search, and `Outlined`, used for dialogs and forms. Both share these behaviors:

- a 56 dp minimum height;
- a corner radius of 18 dp that morphs to 24 dp on focus;
- a 2 dp outline;
- a keyboard-only focus ring;
- a reserved clear-button slot, so the text does not reflow;
- error semantics announced as a live region.

The Markdown editor and the PIN keypad do not use it.

## Dialogs

`FolioAlertDialog` replaces `AlertDialog`.

- Buttons run their action through `FolioDialogScope.dismiss { … }`.
- The action is applied immediately and the dialog plays its exit afterwards.
- `onDismissRequest` runs only after the exit animation settles.

The date picker stays native.

## Themes

`ThemeMode` is `SYSTEM`, `LIGHT` or `DARK`. AMOLED is a separate boolean (`amoledEnabled`) that applies only when the effective theme is dark; a stored 0.3.x `AMOLED` theme migrates to `DARK` with the switch on.

AMOLED is the dark scheme with these changes:

- background, surface, `surfaceDim` and `surfaceContainerLowest` are true black (`0xFF000000`);
- the low, default and high containers are blended towards black, so that they still form ordered tonal steps;
- accents, the highest container and Material You or the official Folio theme are unchanged.

The window background is stored in a small preference (`WindowBackgroundHint`) so the next cold start draws the right colour before Compose runs, with no white or grey flash.

## Official colour identity (0.4.0 proposal)

Folio has one official theme, derived from the brand seed Folio Coral `#FF817B` and defined only in `design/FolioColors.kt` (`FolioBrandColors`). Material You is the single alternative colour source. Manual palettes were removed. AMOLED applies `toAmoled()` to either source. The roles, the generator and the measured contrast are in `branding/colors`, and the rationale is in `docs/design/brand-guidelines.md`. Semantic colours (destructive, warning, success, information) live in `FolioSemanticColors` and are read through `LocalFolioSemanticColors`. Composables read `MaterialTheme.colorScheme` only.
