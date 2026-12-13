# Folio brand guidelines

## Brand overview

Folio is a private, local-first Markdown notebook. The identity is a single document mark in **Folio Coral** on calm, near-neutral surfaces. Personality comes from the mark, interactive elements and tonal surfaces, never from large coloured areas.

**Personality:** warm, personal, quiet, quick. It invites writing and stays out of the way of the user's content.

## Logo

### Construction and master

The mark is a document with a softly integrated top-right fold (in colour, a pale flap on a solid coral page with no gap; in one-colour marks, one curved crease 14 units wide on a 512 grid) and three interior lines in a long-long-short rhythm. Geometry is approved and frozen; see `branding/logo/master/construction.md`.

| File | Use |
|---|---|
| `branding/logo/master/folio-mark.svg` | One-colour master (single path, even-odd holes) |
| `branding/logo/master/folio-mark-layered.svg` | Layered master: `document`, `fold`, `line-*` groups (for colour and future motion) |
| `branding/logo/master/folio-mark-small.svg` | Small cut for 16–24 px (two lines) |
| `branding/logo/color/` | Full colour: page `#FF817B`, fold `#FFD0CC`, lines `#491A19` |
| `branding/logo/light/` | One colour `#A33B39` for light surfaces |
| `branding/logo/dark/` | One colour `#FF817B` for dark surfaces |
| `branding/logo/monochrome/`, `inverse/` | Black / white |
| `branding/wordmark/` | Horizontal and stacked lockups (Inter SemiBold outlines, OFL) |

### Clear space and minimum sizes

- Clear space: at least the height of one interior line spacing (60 units on the 512 grid, ≈12 % of the mark) on every side.
- Master from 32 px; small cut from 16 to 24 px. Below 48 px the fold reads as a subtle tonal step; the silhouette carries recognition.

### Adaptive icon

- Background `#FFFAF9`, foreground: layered colour mark at scale 0.112 of the 108 dp canvas (inside the 66 dp safe circle), optically centred.
- Monochrome layer: the one-colour silhouette in black; Android tints it for themed icons. Never embed coral in it.
- Previews for circle, squircle, rounded-square and teardrop masks, light/dark wallpapers and themed icons: `build-icon-previews.py`.
- Known limit: the coral page on the off-white tile is 2.34:1; recognition relies on the silhouette and the `#491A19` lines (6.0:1 on coral).

### Correct and incorrect use

Do: use supplied files; keep the page exactly `#FF817B` in full colour; use the small cut at 16–24 px; use the one-colour variants on photos or busy backgrounds.

Don't: redraw, rotate, stretch or outline the mark; add letters, pencils, checkmarks or sparkles; recolour the fold or lines arbitrarily; add gradients, glow, shadows or glass effects; place the coral page on coral or red backgrounds; use coral as text on white.

## Colour

### Official seed

| Property | Value |
|---|---|
| Name | Folio Coral |
| HEX | `#FF817B` |
| RGB | 255, 129, 123 |
| HCT | hue 22.0, chroma 55, tone 68 |
| Kotlin | `FolioBrandColors.BrandSeed` |

Brand seed, primary and accent are distinct: in light mode the seed fills the main action container (`primaryContainer`) with very deep coral content, while text, icons and controls use the deeper `primary #A33B39`. In dark mode the seed is `primary`.

### Generation

`branding/scripts/generate-palette.mjs` (Material Color Utilities 0.4.0, `DynamicScheme` with tonal-spot tone mapping) builds the palettes:

| Palette | Hue | Chroma | Purpose |
|---|---|---|---|
| Primary | 22 | 55 | Coral |
| Secondary | 22 | 16 | Muted rose-taupe for selection containers |
| Tertiary | 70 | 24 | Warm amber-brown, occasional variety |
| Neutral / variant | 22 | 3 / 7 | Barely warm greys and graphites |
| Error | 16 | 96 | Crimson, cooler and far more saturated than coral |

Values are compiled into `design/FolioColors.kt`; every role is explicit so nothing falls back to Material's baseline purple. Output: `branding/colors/{light,dark,amoled,semantic,contrast}.json`.

### Light and dark schemes

| Role | Light | Dark |
|---|---|---|
| primary | `#A33B39` | `#FF817B` |
| onPrimary | `#FFFFFF` | `#640C10` |
| primaryContainer | `#FF817B` | `#832424` |
| onPrimaryContainer | `#410004` | `#FFDAD7` |
| inversePrimary | `#FF817B` | `#A33B39` |
| secondary | `#775654` | `#E7BDB9` |
| secondaryContainer | `#FFDAD7` | `#5D3F3D` |
| onSecondaryContainer | `#5D3F3D` | `#FFDAD7` |
| tertiary | `#785831` | `#EABF8F` |
| tertiaryContainer | `#FFDDB8` | `#5E411C` |
| background / surface | `#FFF8F7` | `#171212` |
| onSurface | `#1F1A1A` | `#EBE0DF` |
| onSurfaceVariant | `#514442` | `#D6C2C0` |
| surfaceContainerLowest | `#FFFFFF` | `#110D0D` |
| surfaceContainerLow | `#FCF1F0` | `#1F1A1A` |
| surfaceContainer (cards) | `#F6EBEA` | `#231E1E` |
| surfaceContainerHigh (emphasised cards, sheets) | `#F0E6E5` | `#2E2928` |
| surfaceContainerHighest | `#EBE0DF` | `#393333` |
| surfaceDim / surfaceBright | `#E2D8D7` / `#FFF8F7` | `#171212` / `#3E3837` |
| inverseSurface / inverseOnSurface | `#352F2F` / `#F9EEED` | `#EBE0DF` / `#352F2F` |
| outline / outlineVariant | `#847372` / `#D6C2C0` | `#9E8D8B` / `#514442` |
| error / onError | `#BE0034` / `#FFFFFF` | `#FF5165` / `#40000B` |
| errorContainer / onErrorContainer | `#FFDADA` / `#920026` | `#920026` / `#FFDADA` |
| primaryFixed / Dim | `#FFDAD7` / `#FFB3AE` | same |
| onPrimaryFixed / Variant | `#410004` / `#832424` | same |
| secondaryFixed / Dim | `#FFDAD7` / `#E7BDB9` | same |
| tertiaryFixed / Dim | `#FFDDB8` / `#EABF8F` | same |
| scrim | `#000000` | `#000000` |

Full lists including every `on*` role are in `branding/colors/light.json` and `dark.json`.

### AMOLED behaviour

AMOLED is a boolean independent of the theme choice (System, Light, Dark). It applies only when the effective theme is dark, to the final dark scheme, official or dynamic. `background`, `surface`, `surfaceDim` and `surfaceContainerLowest` become `#000000`; containers keep a reduced step so cards, sheets, menus and fields stay distinct (Folio Coral AMOLED: low `#110E0E`, container `#191515`, high `#272322`, highest `#393333`). Accents are untouched. Starting window and splash use `#000000` when Folio's theme is Dark with AMOLED; following the system, the window hint paints the last resolved background.

### Dynamic colour

Material You is an optional switch (off for new installs) on Android 12 and later. When on, Android's dynamic scheme is used as-is; Folio never re-seeds it. AMOLED combines with it. On older devices the switch is disabled and Folio Coral is used. The full-colour launcher icon is always Folio's; themed icons are tinted by the launcher from the monochrome layer.

### Semantic colours

| Use | Light | Dark |
|---|---|---|
| Brand | `#FF817B` | `#FF817B` |
| Error / destructive | `#BE0034` | `#FF5165` |
| Warning | `#8A5100` (container `#FFDCBD`) | `#FFB86E` (container `#693C00`) |
| Success | `#1A6C31` (container `#A3F5AA`) | `#88D990` (container `#00531F`) |
| Information | `#215FA6` (container `#D5E3FF`) | `#A6C8FF` (container `#004787`) |

`FolioSemanticColors` (via `LocalFolioSemanticColors`) holds them; destructive always equals the active scheme's `error`, including Material You. Never use coral for destructive actions. Always pair colour with an icon and an explicit label.

### Contrast validation

`generate-palette.mjs` measures 28 pairs per mode (text 4.5:1, controls and large text 3:1). All pass: light minimum 3.67 (outline on sheets), dark 4.52, AMOLED 4.90. Body text 16.4 (light) / 14.4 (dark); coral `primary` on surface 6.18 / 7.67; destructive on surface 6.18 / 5.85.

## Typography

The app uses its existing type scale (Folio font, or the system font when chosen). The wordmark is Inter SemiBold (opsz 32, −1.2 % tracking) converted to outlines; it appears only in presentation material.

## Shape language

Soft geometry: the mark's rounded corners echo Material 3 Expressive shapes. Keep radii concentric and use the shared shape tokens in `design/`.

## Asset generation

From the repository root:

```
A=build/artifacts/v0.4.1-coral
node <bundle of branding/scripts/generate-palette.mjs> branding/colors   # needs @material/material-color-utilities 0.4.0
python3 branding/scripts/build-brand-assets.py
python3 branding/scripts/build-wordmark.py /usr/share/fonts/inter/InterVariable.ttf branding   # needs fonttools
python3 branding/scripts/build-icon-previews.py $A/icon-previews
python3 branding/scripts/build-size-sheet.py $A
python3 branding/scripts/build-boards.py $A $A/icon-previews <screens-dir>
```

After regenerating colours, copy the role values into `design/FolioColors.kt` and run the unit tests.
