#!/usr/bin/env python3
"""Exports the logo variants as PNG (16-1024 px) and composes a true-pixel size-validation sheet.

Usage: python3 branding/scripts/build-size-sheet.py [out-dir]
Default out-dir: build/artifacts/v0.4.1-coral. Writes <out-dir>/logo-png/ and <out-dir>/size-sheet.png.
Needs rsvg-convert and the Inter font for labels. Outputs are regenerable review exports.
"""
import base64
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
OUT = Path(sys.argv[1]) if len(sys.argv) > 1 else ROOT / "build/artifacts/v0.4.1-coral"
LOGO = ROOT / "branding/logo"
PNG = OUT / "logo-png"
SIZES = (16, 24, 32, 48, 64, 96, 192, 512, 1024)
SMALL_SIZES = (16, 24, 32)
LIGHT_BG, DARK_BG = "#FFFAF9", "#151113"
FONT = "Inter, sans-serif"

# name -> svg path (relative to branding/logo). Every variant is exported at every size.
VARIANTS = {
    "color": "color/folio-mark-color.svg",
    "light": "light/folio-mark-light.svg",
    "dark": "dark/folio-mark-dark.svg",
    "black": "monochrome/folio-mark-black.svg",
    "white": "inverse/folio-mark-white.svg",
    "light-small": "light/folio-mark-light-small.svg",
    "dark-small": "dark/folio-mark-dark-small.svg",
    "black-small": "monochrome/folio-mark-black-small.svg",
    "white-small": "inverse/folio-mark-white-small.svg",
}


def export() -> None:
    PNG.mkdir(parents=True, exist_ok=True)
    for name, rel in VARIANTS.items():
        for size in (16, 24, 32, 48, 64, 96, 128, 192, 256, 512, 1024):
            dest = PNG / f"folio-mark-{name}-{size}.png"
            subprocess.run(["rsvg-convert", "-w", str(size), "-h", str(size), str(LOGO / rel), "-o", str(dest)], check=True)


def img(name: str, size: int, x: float, y: float) -> str:
    data = base64.b64encode((PNG / f"folio-mark-{name}-{size}.png").read_bytes()).decode()
    return f'<image x="{x}" y="{y}" width="{size}" height="{size}" href="data:image/png;base64,{data}"/>'


def label(x, y, s, fill, size=18, weight=500):
    return f'<text x="{x}" y="{y}" font-family="{FONT}" font-size="{size}" font-weight="{weight}" fill="{fill}">{s}</text>'


def panel(x0: float, bg: str, ink: str, rows: list[tuple[str, str, tuple[int, ...]]], title: str) -> tuple[list[str], float]:
    parts = [f'<rect x="{x0}" y="0" width="1780" height="3260" fill="{bg}"/>', label(x0 + 40, 60, title, ink, 30, 700)]
    y = 110
    for caption, name, sizes in rows:
        parts.append(label(x0 + 40, y + 22, caption, ink, 20, 600))
        x, base = x0 + 40, y + 40
        for s in sizes:
            parts.append(img(name, s, x, base))
            parts.append(label(x, base + 192 + 28, f"{s}", ink, 16))
            x += s + 36
        y += 40 + 192 + 56
    for i, (caption, name) in enumerate(((rows[0][0], rows[0][1]), (rows[1][0], rows[1][1]), (rows[2][0], rows[2][1]))):
        x = x0 + 40 + i * 580
        parts.append(img(name, 512, x, y + 30))
        parts.append(label(x, y + 30 + 512 + 30, f"{caption} 512", ink, 18))
    y += 30 + 512 + 70
    parts.append(img(rows[0][1], 1024, x0 + 40, y))
    parts.append(label(x0 + 1080, y + 40, f"{rows[0][0]} 1024", ink, 18))
    return parts, y + 1024


def main() -> None:
    export()
    light_rows = [("Official colour", "color", SIZES[:7]), ("Light one-colour #A33B39", "light", SIZES[:7]),
                  ("Monochrome black", "black", SIZES[:7]), ("Small cut, light one-colour", "light-small", SMALL_SIZES),
                  ("Small cut, black", "black-small", SMALL_SIZES)]
    dark_rows = [("Official colour", "color", SIZES[:7]), ("Dark one-colour #FF817B", "dark", SIZES[:7]),
                 ("Inverse white", "white", SIZES[:7]), ("Small cut, dark one-colour", "dark-small", SMALL_SIZES),
                 ("Small cut, white", "white-small", SMALL_SIZES)]
    a, _ = panel(0, LIGHT_BG, "#1F1A1A", light_rows, "Folio mark on #FFFAF9 (true pixels, 1 image px = 1 device px)")
    b, _ = panel(1780, DARK_BG, "#EBE0DF", dark_rows, "Folio mark on #151113")
    svg = f'<svg xmlns="http://www.w3.org/2000/svg" width="3560" height="3260">{"".join(a + b)}</svg>'
    src = OUT / "size-sheet.svg"
    src.write_text(svg)
    subprocess.run(["rsvg-convert", str(src), "-o", str(OUT / "size-sheet.png")], check=True)
    src.unlink()
    print(OUT / "size-sheet.png")


if __name__ == "__main__":
    main()
