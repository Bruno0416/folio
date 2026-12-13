#!/usr/bin/env python3
"""Renders the launcher icon under the common Android masks, the themed icon and a size ladder.

Masks are applied to the central 72 dp of the 108 dp adaptive canvas, as launchers do. Output goes
to the folder given as the first argument (default build/brand/app-icon). Needs rsvg-convert.
"""
import re
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
OUT = Path(sys.argv[1]) if len(sys.argv) > 1 else ROOT / "build/brand/app-icon"
FG = (ROOT / "branding/app-icon/foreground/ic_launcher_foreground.svg").read_text()
MONO = (ROOT / "branding/app-icon/monochrome/ic_launcher_monochrome.svg").read_text()
BG = "#FFFAF9"  # launcher tile; the coral mark carries the colour


def inner(svg: str) -> str:
    match = re.search(r"</title>\n(.*)</svg>", svg, re.S)
    assert match, "unexpected SVG layout"
    return match.group(1)


def squircle(n: float = 4.0, steps: int = 120) -> str:
    import math
    pts = []
    for i in range(steps):
        t = 2 * math.pi * i / steps
        c, s = math.cos(t), math.sin(t)
        x = 54 + 36 * math.copysign(abs(c) ** (2 / n), c)
        y = 54 + 36 * math.copysign(abs(s) ** (2 / n), s)
        pts.append(f"{x:.2f} {y:.2f}")
    return "M" + "L".join(pts) + "Z"


MASKS = {
    "circle": '<circle cx="54" cy="54" r="36"/>',
    "rounded-square": '<rect x="18" y="18" width="72" height="72" rx="14"/>',
    "squircle": f'<path d="{squircle()}"/>',
    "teardrop": '<path d="M54 18A36 36 0 0 1 90 54V82A8 8 0 0 1 82 90H54A36 36 0 0 1 54 18Z"/>',
}


def icon(mask: str, fg: str, bg: str) -> str:
    return (f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="18 18 72 72">'
            f'<defs><clipPath id="m">{mask}</clipPath></defs>'
            f'<g clip-path="url(#m)"><rect width="108" height="108" fill="{bg}"/>{fg}</g></svg>')


def render(svg: str, path: Path, size: int) -> None:
    src = path.with_suffix(".svg")
    src.write_text(svg)
    subprocess.run(["rsvg-convert", "-w", str(size), "-h", str(size), str(src), "-o", str(path)], check=True)


def on_wallpaper(mask: str, fg: str, wall: str, glow: str) -> str:
    """The masked icon centred on a wallpaper-like gradient, as on a home screen."""
    return (f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 160 160"><defs>'
            f'<linearGradient id="w" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="{wall}"/>'
            f'<stop offset="1" stop-color="{glow}"/></linearGradient>'
            f'<clipPath id="m">{mask}</clipPath></defs><rect width="160" height="160" fill="url(#w)"/>'
            f'<g transform="translate(44 44)"><g clip-path="url(#m)" transform="translate(-18 -18)">'
            f'<rect width="108" height="108" fill="{BG}"/>{fg}</g></g></svg>')


def main() -> None:
    OUT.mkdir(parents=True, exist_ok=True)
    fg = inner(FG)
    for name, mask in MASKS.items():
        render(icon(mask, fg, BG), OUT / f"mask-{name}.png", 432)
    # The same masks on light and dark wallpapers (the icon is 72 of 160 units).
    for name, mask in MASKS.items():
        render(on_wallpaper(mask, fg, "#F3D9D4", "#E9E4EC"), OUT / f"wallpaper-light-{name}.png", 432)
        render(on_wallpaper(mask, fg, "#1B1416", "#0E1620"), OUT / f"wallpaper-dark-{name}.png", 432)
    # Themed icon: the launcher tints the monochrome layer over a tonal background.
    themed_fg = inner(MONO).replace("#000000", "#FFDAD7")
    render(icon(MASKS["circle"], themed_fg, "#5A3A38"), OUT / "themed-dark.png", 432)
    render(icon(MASKS["circle"], inner(MONO).replace("#000000", "#5A3A38"), "#FFDAD7"), OUT / "themed-light.png", 432)
    for size in (16, 24, 32, 48, 64, 96, 128, 192, 256, 512, 1024):
        render(icon(MASKS["circle"], fg, BG), OUT / f"icon-circle-{size}.png", size)
    # Unmasked square artwork for stores and legacy contexts.
    full = f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="18 18 72 72"><rect width="108" height="108" fill="{BG}"/>{fg}</svg>'
    render(full, OUT / "legacy-square-512.png", 512)
    for p in OUT.glob("*.svg"):
        p.unlink()
    print(OUT)


if __name__ == "__main__":
    main()
