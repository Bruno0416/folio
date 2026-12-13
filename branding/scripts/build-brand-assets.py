#!/usr/bin/env python3
"""Builds Folio's logo variants and Android launcher layers from the master SVG.

Source of truth: branding/logo/master/folio-mark.svg (one colour, evenodd holes; its crease channel is kept for one-colour marks) and
folio-mark-small.svg (two-line cut for 16-20 px). Colours come from branding/colors.
Run from the repository root:  python3 branding/scripts/build-brand-assets.py
"""
import re
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
MASTER = ROOT / "branding/logo/master"
LOGO = ROOT / "branding/logo"
ICON = ROOT / "branding/app-icon"
RES = ROOT / "app/src/main/res/drawable"

SEED = "#FF817B"          # Folio Coral, the brand seed
DEEP = "#491A19"          # Dark coral: crease and writing lines
LIGHT_PRIMARY = "#A33B39"  # Primary tone 40: mark on light backgrounds
FOLD_TINT = "#FFD0CC"     # Pale coral: lit underside of the curled leaf
ICON_BG = "#FFFAF9"       # Warm off-white launcher tile

# Adaptive icon: 108 dp canvas, 66 dp safe circle. The mark's enclosing circle is about
# R251 around (256, 262) on the 512 grid. 0.112 keeps it within R28 dp, leaving about 5 dp of air
# inside the safe circle so masks never crowd it. The centre sits 4 units right of the box centre
# because the diagonal fold lightens the right side.
SCALE = 0.112
TX = round(54 - 260 * SCALE, 3)
TY = round(54 - 262 * SCALE, 3)


def _lerp(a, b, t):
    return (a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t)


def _split(curve, t):
    """De Casteljau split of a quadratic Bezier into (before, after) at t."""
    a, b, c = curve
    ab, bc = _lerp(a, b, t), _lerp(b, c, t)
    m = _lerp(ab, bc, t)
    return (a, ab, m), (m, bc, c)


def _n(v: float) -> str:
    return f"{v:.2f}".rstrip("0").rstrip(".")


def solid_document() -> str:
    """Colour-mark page: the full silhouette with no crease channel.

    The pale fold is painted on top of this coral page, so the two colours meet edge to edge
    with no hole, stroke or background showing through. Along the fold's own outline the page
    is pulled 4 units inside the diagonal (hidden under the fold), so no coral fringe or
    anti-aliased seam appears on the outer edge. Page and fold never share an edge.
    """
    top = ((246, 41), (276, 41), (297.21, 62.21))
    right = ((406.79, 171.79), (428, 193), (428, 223))
    before, _ = _split(top, 0.8)           # ends right of the fold edge x=283
    d_start, d_rest = _split(right, 0.24)  # ends above the fold's lower edge y=186
    a, d = before[2], d_start[2]
    return (f"M168 41H246Q{_n(before[1][0])} 41 {_n(a[0])} {_n(a[1])}"
            f"L292 62.7L407.3 178L{_n(d[0])} {_n(d[1])}"
            f"Q{_n(d_rest[1][0])} {_n(d_rest[1][1])} 428 223"
            "V411C428 448 405 471 368 471H144C107 471 84 448 84 411V125C84 73 116 41 168 41Z")


def write_layered_master() -> None:
    """Rewrite the colour-only `document` path of the layered master (fold and lines unchanged)."""
    path = MASTER / "folio-mark-layered.svg"
    text = path.read_text()
    text = re.sub(r'(<path id="document" fill="[^"]+")( fill-rule="evenodd")? d="[^"]+"',
                  lambda m: f'{m.group(1)} d="{solid_document()}"', text)
    path.write_text(text)
    print(path.relative_to(ROOT))


def paths(svg: Path) -> dict[str, str]:
    text = svg.read_text()
    return {m.group(1): m.group(2) for m in re.finditer(r'<path id="([\w-]+)"[^>]*?\sd="([^"]+)"', text)}


def svg(title: str, body: str, background: str | None = None, view: str = "0 0 512 512") -> str:
    bg = f'  <rect id="background" width="100%" height="100%" fill="{background}"/>\n' if background else ""
    return (f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="{view}" role="img" aria-labelledby="t">\n'
            f'  <title id="t">{title}</title>\n{bg}{body}</svg>\n')


def mark(p: dict[str, str], document: str) -> str:
    """One-colour mark: the crease and the writing lines are evenodd holes in the page."""
    return ('  <g id="folio-mark">\n'
            f'    <path id="document" fill="{document}" fill-rule="evenodd" d="{p["document"]}"/>\n'
            '  </g>\n')


def layered(p: dict[str, str], document: str, fold: str, lines: str) -> str:
    """Official colour mark: solid page, flap painted on top and writing lines as separate animatable shapes."""
    rows = "".join(f'      <path id="{k}" d="{p[k]}"/>\n' for k in ("line-top", "line-middle", "line-bottom"))
    return ('  <g id="folio-mark">\n'
            f'    <path id="document" fill="{document}" d="{p["document"]}"/>\n'
            f'    <path id="fold" fill="{fold}" d="{p["fold"]}"/>\n'
            f'    <g id="lines" fill="{lines}">\n{rows}    </g>\n'
            '  </g>\n')


def vector(name: str, p: dict[str, str], color: str, comment: str, layers: dict[str, str] | None = None) -> str:
    """VectorDrawable; with layers (document, fold, lines colours) the official colour mark is emitted."""
    if layers:
        shapes = [("document", layers["document"], p["document"], "nonZero"),
                  ("fold", layers["fold"], p["fold"], "nonZero")]
        shapes += [(k, layers["lines"], p[k], "nonZero") for k in ("line-top", "line-middle", "line-bottom")]
    else:
        shapes = [("document", color, p["document"], "evenOdd")]
    body = "".join(f"""        <path
            android:name="{n}"
            android:fillColor="{c}"
            android:fillType="{ft}"
            android:pathData="{d}" />
""" for n, c, d, ft in shapes)
    return f"""<?xml version="1.0" encoding="utf-8"?>
<!-- {comment} Generated by branding/scripts/build-brand-assets.py from {name}. -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="108dp"
    android:height="108dp"
    android:viewportWidth="108"
    android:viewportHeight="108">
    <group
        android:name="folio_mark"
        android:scaleX="{SCALE}"
        android:scaleY="{SCALE}"
        android:translateX="{TX}"
        android:translateY="{TY}">
{body}    </group>
</vector>
"""


def write(path: Path, text: str) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(text)
    print(path.relative_to(ROOT))


def main() -> None:
    write_layered_master()
    p = paths(MASTER / "folio-mark.svg")
    small = paths(MASTER / "folio-mark-small.svg")
    write(LOGO / "color/folio-mark-color.svg",
          svg("Folio mark, official colour", layered(paths(MASTER / "folio-mark-layered.svg"), SEED, FOLD_TINT, DEEP)))
    variants = {
        "light/folio-mark-light.svg": ("Folio mark for light backgrounds", LIGHT_PRIMARY),
        "dark/folio-mark-dark.svg": ("Folio mark for dark backgrounds", SEED),
        "monochrome/folio-mark-black.svg": ("Folio mark, monochrome", "#000000"),
        "inverse/folio-mark-white.svg": ("Folio mark, inverse", "#FFFFFF"),
    }
    for rel, (title, doc) in variants.items():
        write(LOGO / rel, svg(title, mark(p, doc)))
        write(LOGO / rel.replace(".svg", "-small.svg"), svg(title + ", small-size cut", mark(small, doc)))

    # App icon layers on the 108 grid, as SVG for review and VectorDrawable for the app.
    t = f'transform="translate({TX} {TY}) scale({SCALE})"'
    lp = paths(MASTER / "folio-mark-layered.svg")
    fg = f'  <g id="folio-mark" {t}>\n' + layered(lp, SEED, FOLD_TINT, DEEP).split("\n", 1)[1]
    mono = (f'  <g id="folio-mark" {t}>\n'
            f'    <path id="document" fill="#000000" fill-rule="evenodd" d="{p["document"]}"/>\n  </g>\n')
    write(ICON / "foreground/ic_launcher_foreground.svg", svg("Folio adaptive foreground", fg, view="0 0 108 108"))
    write(ICON / "background/ic_launcher_background.svg", svg("Folio adaptive background", "", ICON_BG, "0 0 108 108"))
    write(ICON / "monochrome/ic_launcher_monochrome.svg", svg("Folio themed icon layer", mono, view="0 0 108 108"))
    write(ICON / "full-bleed.svg", svg("Folio app icon, unmasked", fg, ICON_BG, "0 0 108 108"))

    write(RES / "ic_launcher_foreground.xml", vector("folio-mark-layered.svg", lp, DEEP, "Folio Coral mark with pale flap and dark lines.",
                                                                  {"document": SEED, "fold": FOLD_TINT, "lines": DEEP}))
    write(RES / "ic_launcher_monochrome.xml", vector("folio-mark.svg", p, "#FF000000", "Themed-icon layer: the launcher supplies the colour."))
    write(RES / "ic_launcher_background.xml", f"""<?xml version="1.0" encoding="utf-8"?>
<!-- Warm off-white launcher tile #FFFAF9. Generated by branding/scripts/build-brand-assets.py. -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="108dp"
    android:height="108dp"
    android:viewportWidth="108"
    android:viewportHeight="108">
    <path
        android:fillColor="{ICON_BG}"
        android:pathData="M0,0h108v108h-108z" />
</vector>
""")


if __name__ == "__main__":
    main()
