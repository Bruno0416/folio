# Folio visual identity: round 1 proposal

Status: **proposal, pending the owner's approval.** Nothing here is final until approved.

## Idea

A soft, upright page whose top-right corner turns over along one fine curved crease. The fold is part of the page's own silhouette, not a separate piece. Three writing lines run long, long, short, like a note being written.

The mark evolves the Fluent `document_text_24_filled` glyph that Folio uses for **All Notes** in the drawer. That glyph is an upright filled page with a detached triangular flap and three equal lines. Folio's mark keeps the upright page, the top-right fold and the writing lines. It changes the following:

- an 0.80 width-to-height body with a generous top-left squircle (84) and softer bottom corners (60);
- a fold cut on a 45° diagonal (in the colour mark the flap is a second tone on the solid page with no gap; one-colour marks keep a crease channel so the fold still reads) from the silhouette, with one crease channel 14 units wide. The channel stops short of both outer edges, so the flap stays joined to the page;
- concentric crease radii (51 on the page side, 37 on the flap side, both around the same centre) give the turn a soft, paper-like curve;
- capsule lines 32 thick, with a long, long, short rhythm.

No Fluent path or coordinate was reused or traced. The geometry is new and is recorded in `logo/master/construction.md`. Fluent UI System Icons are MIT licensed (© Microsoft). They remain the reference for the drawer icon only, so no attribution is needed in the mark.

## Files

| Path | Content |
|---|---|
| `logo/master/folio-mark.svg` | One-colour master on a 512 grid. The crease and lines are evenodd holes. |
| `logo/master/folio-mark-layered.svg` | Solid page, flap painted over it with no gap, and lines as separate shapes (`document`, `fold`, `lines > line-top, line-middle, line-bottom`). This is the official colour version and is ready for later animation. |
| `logo/master/folio-mark-small.svg` | Small-size cut: two lines 40 thick and a crease 22 wide. |
| `logo/master/iterations/` | v1–v8, kept for review. v1–v4 have a detached leaf (rejected). v5–v8 have an integrated fold. |
| `logo/{color,light,dark,monochrome,inverse}/` | Applications of the same mark, each with a `-small` cut. |
| `wordmark/` | Outlined “Folio” in Inter SemiBold, and horizontal and stacked lockups for light and dark backgrounds. |
| `app-icon/` | Adaptive foreground, background, monochrome layer and an unmasked composition. |
| `colors/` | `brand-palette.json` (tonal palettes), `light.json`, `dark.json`, `amoled.json` and `contrast.json`. |
| `scripts/` | Generators for the palette (`generate-palette.mjs`), variants and Android layers (`build-brand-assets.py`), icon previews (`build-icon-previews.py`) and the wordmark (`build-wordmark.py`). |

Regenerable PNG exports, presentation boards and screenshots live outside Git, in `build/artifacts/v0.4.1-coral/`.

## Usage

- **Sizes.** Use the master from 32 px up and the small cut from 16 to 24 px. At 24 px the master's crease is about 0.65 px wide and faint, although the diagonal silhouette still reads as a fold.
- **Clear space.** Leave space equal to the crease-to-top distance (about 1/8 of the mark's height) on every side.
- **One colour.** The mark is complete in one colour. Use deep coral `#A33B39` (primary tone 40) on light backgrounds, Folio Coral `#FF817B` on dark backgrounds, and black or white for monochrome and inverse use.
- **Official colour.** The page is Folio Coral `#FF817B`, the flap is pale coral `#FFD0CC` (about primary tone 87) and the lines are dark coral `#491A19`. Use it on dark or neutral surfaces. On white or off-white the coral page edge is weak (about 2.3:1), so prefer the light one-colour version there.
- **Do not** add outlines, shadows, gradients or glass effects, detach the flap, rotate the mark, recolour the lines independently in the one-colour version, or set the word in another typeface.

### Wordmark

“Folio” is set in Inter SemiBold (wght 600, opsz 32), converted to outlines, with −1.2 % tracking and a −5.5 % F–o optical kern. Inter is licensed under the SIL Open Font License 1.1. The app's own typography is unchanged: `AppFont.FOLIO` uses Android's sans-serif.

- **Horizontal lockup.** The mark is 1.9 × the cap height, separated from the word by 0.34 × the mark height. The word is centred on the mark.
- **Stacked lockup.** The mark is 2.6 × the cap height, with a gap of 0.55 × the cap height.

## Launcher icon

- The background is warm off-white `#FFFAF9` and the foreground is the official colour mark: coral page `#FF817B`, pale flap `#FFD0CC` and dark coral lines `#491A19` (lines on the page about 6.2:1). The coral page on the off-white tile is only about 2.3:1, so the silhouette relies on size and shape; the dark lines carry the contrast.
- The mark is scaled to 0.112 on the 108 dp canvas. Its enclosing circle is about R28 dp, inside the R33 dp safe circle, which leaves air under every mask. It is centred 4 grid units right of its box centre, because the diagonal fold lightens the right side.
- The monochrome layer has the same geometry as a single black silhouette with no coral, and the launcher supplies the tint.
- `ic_launcher` and `ic_launcher_round` point to the same adaptive icon. Since `minSdk` is 26, every supported device uses adaptive icons, so no density-specific PNGs ship. `legacy-square-512.png` in the review package covers store-style uses.
- On Android 12 and later, the system starting window shows this icon on Folio's window colour. No custom splash animation is added in this round.

## Colour system

The brand seed is Folio Coral `#FF817B`, HCT hue 22, chroma 55, tone 68. Palettes come from Material Color Utilities 0.4.0, using the Tonal Spot tone mapping with Folio's own palettes:

| Palette | Hue | Chroma | Purpose |
|---|---|---|---|
| Primary | 22 | 55 | The seed's own hue and chroma. |
| Secondary | 22 | 16 | A quiet, desaturated coral for chips, selection and navigation. |
| Tertiary | 70 | 24 | A muted warm olive-gold for occasional variety, kept low in chroma so it never acts as a second identity. |
| Neutral / variant | 22 | 3 / 7 | A faint warm-coral influence on surfaces. |
| Error | 16 | 96 | Standard Material error, never replaced by the brand colour. |

These roles are overridden on purpose:

- **Light.** `primary` is tone 40, `#A33B39`, for legible text and controls. `primaryContainer` is the exact seed `#FF817B`, with its dark foreground from branding/colors/light.json. `inversePrimary` is the seed.
- **Dark.** `primary` is the exact seed `#FF817B`, with tone 20 as `onPrimary`. `primaryContainer` is tone 30 and `onPrimaryContainer` is tone 90.
- **AMOLED.** This is the dark scheme passed through the existing `toAmoled()`. `background`, `surface`, `surfaceDim` and `surfaceContainerLowest` are `#000000`, and the higher containers keep reduced tonal steps. Accents are unchanged, so no tint lands on black.

The seed never appears as text on light backgrounds, where it reaches only 1.3:1. Composables never use it directly: every role is defined in `design/FolioColors.kt` and read through `MaterialTheme.colorScheme`.

### Measured contrast (WCAG 2 ratios from HCT tone)

| Pair | Use | Min | Light | Dark | AMOLED |
|---|---|---|---|---|---|
| onPrimary / primary | Filled button / FAB label | 4.5 | 6.47 | 9.38 | 9.38 |
| onPrimaryContainer / primaryContainer | Tonal / FAB container label | 4.5 | 9.38 | 7.23 | 7.23 |
| onSecondaryContainer / secondaryContainer | Selected chip, drawer item, nav indicator | 4.5 | 7.23 | 7.23 | 7.23 |
| onSecondary / secondary | Secondary filled | 4.5 | 6.47 | 7.74 | 7.74 |
| onTertiaryContainer / tertiaryContainer | Tertiary container | 4.5 | 7.27 | 7.27 | 7.27 |
| onSurface / surface | Body text | 4.5 | 16.31 | 14.32 | 16.28 |
| onSurfaceVariant / surface | Metadata / supporting text | 4.5 | 8.95 | 10.88 | 12.37 |
| onSurface / surfaceContainerHigh | Card / sheet text | 4.5 | 13.99 | 11.18 | 12.08 |
| onSurfaceVariant / surfaceContainerHighest | Filled field / search text | 4.5 | 7.28 | 7.27 | 7.27 |
| primary / surface | Switch, radio, checkbox, cursor, focus | 3 | 6.17 | 13.21 | 15.02 |
| primary / surfaceContainerHigh | Selection controls on cards / sheets | 3 | 5.30 | 10.31 | 11.15 |
| primary / surfaceContainer | Primary text buttons on containers | 4.5 | 5.55 | 11.70 | 12.93 |
| outline / surface | Outlined field / unchecked control border | 3 | 4.27 | 5.84 | 6.64 |
| outline / surfaceContainerHigh | Outlined field border on sheets | 3 | 3.66 | 4.56 | 4.93 |
| error / surface | Error text | 4.5 | 6.16 | 10.88 | 12.37 |
| onError / error | Error filled | 4.5 | 6.46 | 7.72 | 7.72 |
| onErrorContainer / errorContainer | Error container | 4.5 | 7.24 | 7.24 | 7.24 |
| inverseOnSurface / inverseSurface | Inverse surface text | 4.5 | 11.56 | 10.17 | 10.17 |
| secondary / surface | Secondary indicators | 3 | 6.17 | 10.84 | 12.32 |
| tertiary / surface | Tertiary accents | 3 | 6.18 | 10.83 | 12.31 |

Every pair passes in all three modes. The brand mark pairs are measured in branding/colors/contrast.json; the lines `#491A19` on the coral page measure about 6.2:1. Material You schemes come from Android and are not measured here.

## Theme behaviour

| Brightness | Colour source |
|---|---|
| System, Light, Dark, AMOLED | Folio official theme (default) or Material You (Android 12 and later) |

- **New installs.** Brightness follows the system, the colour source is Folio, and Material You is off.
- **Upgrades from 0.3.x.**
  - Brightness and AMOLED are kept.
  - An explicitly stored Material You choice is kept.
  - A stored manual palette is ignored, so the official theme shows. Its key is removed on the next preference write.
  - Users who never touched Material You were on the old implicit default (on). They now see the official theme, as the brief intends.
- **Without Material You.** The switch is disabled on Android 11 and earlier. Folio colours apply and the supporting text says so.
