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
SEED, DEEP = "#27F5CC", "#00382C"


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


def main() -> None:
    OUT.mkdir(parents=True, exist_ok=True)
    fg = inner(FG)
    for name, mask in MASKS.items():
        render(icon(mask, fg, SEED), OUT / f"mask-{name}.png", 432)
    # Themed icon: the launcher tints the monochrome layer over a tonal background.
    themed_fg = inner(MONO).replace("#000000", "#C9E9E2")
    render(icon(MASKS["circle"], themed_fg, "#2F4C47"), OUT / "themed-dark.png", 432)
    render(icon(MASKS["circle"], inner(MONO).replace("#000000", "#2F4C47"), "#C9E9E2"), OUT / "themed-light.png", 432)
    for size in (16, 24, 32, 48, 64, 96, 128, 192, 256, 512, 1024):
        render(icon(MASKS["circle"], fg, SEED), OUT / f"icon-circle-{size}.png", size)
    # Unmasked square artwork for stores and legacy contexts.
    full = f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="18 18 72 72"><rect width="108" height="108" fill="{SEED}"/>{fg}</svg>'
    render(full, OUT / "legacy-square-512.png", 512)
    for p in OUT.glob("*.svg"):
        p.unlink()
    print(OUT)


if __name__ == "__main__":
    main()
