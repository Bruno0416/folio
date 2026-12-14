# Folio brand guidelines

Folio's identity is a single document mark in **Folio Coral `#FF817B`** on calm, near-neutral surfaces. It should feel warm, personal and quiet, and stay out of the way of the user's writing.

This page is an index. The sources of truth live in the folders below; do not copy their values into other documents.

## Where things live

| Location | Contents |
| --- | --- |
| [`branding/guidelines/visual-identity.md`](../../branding/guidelines/visual-identity.md) | Full visual identity: mark construction, clear space, minimum sizes, colour rationale, correct and incorrect use |
| [`branding/logo/`](../../branding/logo) | Logo masters (`master/`, with [construction notes](../../branding/logo/master/construction.md)) and colour, light, dark, monochrome and inverse variants |
| [`branding/wordmark/`](../../branding/wordmark) | Horizontal and stacked lockups |
| [`branding/app-icon/`](../../branding/app-icon) | Adaptive launcher icon layers (background, foreground, monochrome) |
| [`branding/colors/`](../../branding/colors) | Generated light, dark and AMOLED colour roles, semantic colours and measured contrast |
| [`branding/scripts/`](../../branding/scripts) | Palette generator and asset build scripts |
| `assets/brand/` | Exported brand files for use outside the app (README, releases, presentations) |
| `assets/banners/` | Repository and release banners |
| `tools/branding/` | Tooling that renders `assets/` from the `branding/` sources |

In the app, the colour roles are compiled into `design/FolioColors.kt` (`FolioBrandColors`) and semantic colours into `FolioSemanticColors`. After regenerating colours, update that file and run the unit tests.

## Essentials

- Use the supplied files. Do not redraw, rotate, stretch, outline or recolour the mark, and do not add letters, pencils, checkmarks, sparkles, gradients, glows or shadows.
- In full colour, the page is exactly `#FF817B`. Use the small cut of the mark at 16–24 px and the one-colour variants on photos or busy backgrounds.
- Coral is a brand and accent colour, never a destructive or error colour, and never body text on white.
- Material You is an optional alternative to Folio Coral on Android 12 and later; the launcher icon always stays Folio's own.
- Screenshots and marketing images show synthetic notes only.

Who may use the name and logo, and how official builds are identified, is described in [TRADEMARKS.md](../../TRADEMARKS.md). That policy does not restrict any right granted by Folio's licence (GPL-3.0-only).

For in-app tokens, shapes, motion and haptics, see the [design system](design-system.md).
