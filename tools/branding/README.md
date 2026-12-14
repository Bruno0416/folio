# Folio marketing graphics system

Templates and scripts that turn the frozen Folio identity (`branding/`) and real app captures into banners, store graphics and the promotional gallery. Everything is HTML/CSS and SVG rendered by headless Chromium, so the output is reproducible and needs no design tool.

The identity is frozen. These tools read the masters in `branding/` and never redraw, recolour or reproportion the mark, the wordmark or the app icon.

## Requirements

| Tool | Use |
|---|---|
| Node.js 20 or later | Runs the scripts (no npm packages) |
| Chromium or Chrome | HTML to PNG (`FOLIO_CHROMIUM` overrides the binary) |
| ImageMagick 7 (`magick`) | PNG normalisation, contact sheets |
| `cwebp` | WebP siblings |
| `resvg` | SVG masters to transparent PNG |
| Inter variable font (OFL) | All type; found in the usual font folders or set `FOLIO_INTER_FONT=/path/InterVariable.ttf` |

## Commands

```sh
node tools/branding/build-brand-kit.mjs           # assets/brand: SVG masters copied, PNG exports
node tools/branding/build-marketing.mjs           # banners, social, store, gallery, contact sheets
node tools/branding/build-marketing.mjs --only release,social   # pieces that need no captures
tools/branding/generate-release-banner --version 1.0.1 [--subtitle "Bug fixes"] [--variant light|dark] [--out file.png] [--scale 2] [--no-webp]
node tools/branding/scripts/shape-sheet.mjs       # review sheet of every expressive shape
node tools/branding/scripts/extract-fluent-icons.mjs   # refresh icons/fluent-filled.json from the Fluent composite build
```

Committed results go to `assets/`. 2x masters, contact sheets, validation renders and other review material go to `build/artifacts/<candidate>/` and stay outside Git.

## Layout

| Path | Content |
|---|---|
| `lib/tokens.mjs` | Palette (read from `branding/colors/*.json`), marketing themes, type scale, 8 px grid, Inter lookup |
| `lib/shapes.mjs` | Parametric Material 3 Expressive shapes |
| `lib/logo.mjs` | Inline access to the masters (mark, wordmark, lockups) |
| `lib/frame.mjs` | Thin generic Android device frame |
| `lib/icons.mjs`, `icons/` | Filled Fluent UI System Icons (MIT, copied with the licence) and the feature badge |
| `lib/page.mjs` | Page skeleton and the auto-fit script for long text |
| `lib/render.mjs` | Chromium, ImageMagick, cwebp and resvg wrappers |
| `templates/` | Release banner, social preview, repository banner, feature graphic, gallery frame |
| `content/gallery.mjs` | Gallery copy (English and Spanish), shapes, icons and backgrounds per image |

## Palette tokens

All values come from `branding/colors`. Marketing uses a small subset.

| Token | Light | Dark | AMOLED |
|---|---|---|---|
| Background | `#FFF8F7` | `#171212` | `#000000` |
| Backdrop shape | `#FFDAD7` secondaryContainer | `#2E2928` surfaceContainerHigh | `#2E2928` surfaceContainerHigh |
| Title text | `#1F1A1A` | `#EBE0DF` | `#EBE0DF` |
| Body text | `#514442` | `#D6C2C0` | `#D6C2C0` |
| Primary (version suffix, accents) | `#A33B39` | `#FF817B` | `#FF817B` |
| Accent shapes | `#FF817B`, `#FFB3AE` | `#FF817B`, `#832424` | as dark |
| Feature badge | `#FF817B` shape, `#491A19` icon (the mark's page and line colours, 6.2:1) | same | same |
| Device frame | `#2B2524` with a 1 px `#4A4240` / `#5A504E` edge | | |

The feature graphic uses `#FFDAD7` as its background with `#5D3F3D` text (7.2:1), because Google Play advises against pure white and dark grey.

## Type

Inter only, with optical sizing on. Weights: 600 for display and headlines (the wordmark's weight), 450 for body, 500 for small labels.

| Role | Size / line | Tracking | Where |
|---|---|---|---|
| Display | 176 / 1.04 | 0 | Release version |
| Headline | 72 / 80 | -0.018 em | Gallery headlines, max two lines |
| Banner body | 64 / 1.22 | -0.012 em | Repository tagline |
| Body | 40 / 54 (gallery), 52 (release), 46 (social) | -0.004 em | Subtitles |

Text that can vary (versions, subtitles, translations) carries `data-fit`: it shrinks in 1 % steps until it fits its width and line limit, so long versions such as `12.10.100-beta.12+build.2026` never break the layout. Headlines use `text-wrap: balance`.

## Grid, margins and safe areas

8 px base unit. Every composition has fixed positions; only the content changes.

| Piece | Size | Margins and safe area |
|---|---|---|
| Gallery | 1080 x 1920 | 80 px sides; badge 120 px at y 96; headline from y 256; device top y 584, 1276 px tall (screen 562 x 1252), bottom margin 60 |
| Repository banner | 2400 x 800 | 160 px sides; lockup mark 168 px tall; devices 688 px tall, 56 px top and bottom |
| Release banner | 1920 x 640 | 128 px left margin; text column 1056 px; shape group x 1290 to 1824 |
| Social preview | 1280 x 640 | Text and lockup in the central 880 x 400 area (link cards crop to about 1.91:1) |
| Feature graphic | 1024 x 500 | Focal content inside the central 824 x 400; decorative shapes only at the edges |

## Expressive shapes

`lib/shapes.mjs` builds shapes on a unit box. Polygons and stars have every corner filleted with a true circular arc (`roundedPath`), which is how `androidx.graphics.shapes` builds `MaterialShapes`; cookies and clovers are smooth polar curves so their valleys stay round.

| Name | Construction |
|---|---|
| `sunny`, `verySunny`, `softBurst` | Rounded stars (8, 8 and 10 points) |
| `cookie9`, `cookie6` | Scalloped circles, valley depth 12 % and 16 % |
| `clover4`, `clover8` | Lobed polar curves |
| `diamond`, `pentagon`, `clamshell`, `gem` | Rounded polygons |
| `squircle` | Superellipse, exponent 4 |
| `arch`, `pill`, `circle` | Arcs and lines |

Shapes are flat fills from the palette. No gradients, glows, glass or outlines. Each gallery image uses a different badge shape; the same shape, at 1700 px, forms the soft horizon behind the device. Supporting shapes stay at the edges and never overlap text.

## Logo placement

- Use the masters through `lib/logo.mjs`. Wherever the mark appears in a composition (banners, release banner, social preview), use the official colour mark (`folio-mark-layered.svg`: `#FF817B` page, `#FFD0CC` fold, `#491A19` lines, no crease channel). The one-colour masters cut the crease as a channel, which reads as a separation line at banner sizes; they belong to the logo kit only.
- Lockups in compositions come from `lockupColorTight()`: the lockup master with its mark swapped for the colour mark at the master's own transform, so position, scale and spacing are unchanged. The word colour comes from the light (`#1F1A1A`) or dark (`#EBE0DF`) master.
- Where the pale fold would merge with a pink surface (the light release banner's cookie), the mark sits on the approved launcher tile (`branding/app-icon/full-bleed.svg`, `#FFFAF9`) with a circular mask.
- Horizontal lockups keep the master ratios: mark body 1.9 x cap height, gap 0.34 x mark height, word centred on the mark.
- Clear space is at least 1/8 of the mark height on every side. The masters in `branding/wordmark` include it.
- The feature graphic uses the wordmark without the mark, because Play shows the app icon next to it.

## Device frame

`lib/frame.mjs` draws a thin, unbranded Android phone: bezel 2.2 % of the screen width, screen corner radius 7.8 %, outer radius = screen radius + bezel (concentric), a centred punch-hole camera over the status bar, power and volume keys on the right. No perspective, no reflections. One soft, two-layer shadow tinted with the ink colour (`0 2 6` and `0 28 64 -12`). The screenshot fills the screen at its native 1080 x 2400 ratio, top aligned, and is never cropped.

When the relevant UI is small on screen, a gallery entry can add a `zoom` callout: a magnified crop of the same capture in a rounded card over an empty part of the screen (used for the checklist image). It is a crop of the real capture, never a redrawn component.

The split device in the day-and-night image places the left half of the light capture and the right half of the dark capture in one frame. The screen width is even, so the seam falls on a whole pixel and on the same capture column (540). The header follows the seam without crossing it: each half of the headline and subtitle sits on its own side in that side's colours (left half right-aligned, right half left-aligned, 28 px from the seam, both halves at one shared size), so no glyph is ever cut.

Two devices side by side must show the same status-bar row. A device can take `statusBar: { src, rows }`, which replaces only the top rows (status bar, identical demo values and background) with those of another real capture.

## Screenshot key

Screenshot-based pieces read a JSON key (default `build/artifacts/<candidate>/branding/screenshot-key.json`, or `--key`). It maps each language to the captures to use, relative to the originals directory:

```json
{ "en": { "01": "en/01_library.png", "02": "...", "08-light": "...", "08-dark": "...", "banner-back": "..." } }
```

Keys: `01` to `07`, `08-light`, `08-dark`, optional `08-amoled` and `banner-back`. A language without entries is skipped. Only real captures are used; nothing in the app UI is redrawn.

## Export rules

- sRGB PNG, 8-bit, no alpha for everything that has a background (Google Play rejects alpha), metadata stripped, sRGB intent chunk kept.
- WebP siblings: lossy q90 with sharp YUV for screenshot-based art, lossless for flat art.
- Brand kit PNGs are transparent and rendered with resvg from the SVG masters.
- 1x goes to `assets/`; 2x masters go to `build/artifacts/<candidate>/branding/masters`.
- Check before committing: review the contact sheets at full size and at about 270 px wide per image, spelling, alignment, no cropping, no test strings.
