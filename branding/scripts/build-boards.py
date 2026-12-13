#!/usr/bin/env python3
"""Builds the brand, app-icon and theme presentation boards as PNG.

Usage: python3 branding/scripts/build-boards.py <out-dir> <icon-preview-dir> <screens-dir>
Needs rsvg-convert and the Inter font for labels. Outputs are regenerable review exports.
"""
import base64
import json
import re
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
B = ROOT / "branding"
OUT, ICONS, SCREENS = (Path(a) for a in sys.argv[1:4])
OUT.mkdir(parents=True, exist_ok=True)
FONT = "Inter, sans-serif"
INK, MUTED, PAPER, DARK = "#1F1A1A", "#534342", "#FFFAF9", "#151113"


def body(svg_file: Path) -> tuple[str, str]:
    text = svg_file.read_text()
    view = re.search(r'viewBox="([^"]+)"', text)
    inner = re.search(r"</title>\n(.*)</svg>", text, re.S)
    assert view and inner, f"unexpected SVG layout in {svg_file}"
    return view.group(1), inner.group(1)


def place(svg_file: Path, x: float, y: float, w: float, h: float) -> str:
    view, inner = body(svg_file)
    return f'<svg x="{x}" y="{y}" width="{w}" height="{h}" viewBox="{view}">{inner}</svg>'


def image(png: Path, x: float, y: float, w: float, h: float, extra: str = "") -> str:
    data = base64.b64encode(png.read_bytes()).decode()
    return f'<image x="{x}" y="{y}" width="{w}" height="{h}" {extra} href="data:image/png;base64,{data}"/>'


def text(x, y, s, size=28, fill=INK, weight=400, anchor="start", spacing: float = 0):
    return (f'<text x="{x}" y="{y}" font-family="{FONT}" font-size="{size}" font-weight="{weight}" '
            f'fill="{fill}" text-anchor="{anchor}" letter-spacing="{spacing}">{s}</text>')


def rect(x, y, w, h, fill, r=0, stroke=None):
    s = f' stroke="{stroke}" stroke-width="2"' if stroke else ""
    return f'<rect x="{x}" y="{y}" width="{w}" height="{h}" rx="{r}" fill="{fill}"{s}/>'


def render(name: str, w: int, h: int, parts: list[str], bg: str = PAPER) -> None:
    svg = f'<svg xmlns="http://www.w3.org/2000/svg" width="{w}" height="{h}">{rect(0, 0, w, h, bg)}{"".join(parts)}</svg>'
    src = OUT / f"{name}.svg"
    src.write_text(svg)
    subprocess.run(["rsvg-convert", str(src), "-o", str(OUT / f"{name}.png")], check=True)
    src.unlink()


def on_text(hex_color: str) -> str:
    r, g, b = (int(hex_color[i:i + 2], 16) / 255 for i in (1, 3, 5))
    lum = 0.2126 * r + 0.7152 * g + 0.0722 * b
    return INK if lum > 0.45 else "#FFFFFF"


palette = json.loads((B / "colors/brand-palette.json").read_text())["palettes"]
schemes = {m: json.loads((B / f"colors/{m}.json").read_text())["roles"] for m in ("light", "dark", "amoled")}
L = B / "logo"

# ---------------------------------------------------------------- Brand board 2400 x 1600
p = []
p.append(rect(0, 0, 1200, 1000, DARK))
p.append(place(L / "color/folio-mark-color.svg", 300, 140, 600, 600))
p.append(text(600, 860, "Folio", 92, "#EBE0DF", 600, "middle", -1.5))
p.append(text(1290, 140, "FOLIO · VISUAL IDENTITY · CORAL", 22, MUTED, 600, spacing=3))
p.append(text(1290, 200, "A page that turns over, softly.", 48, INK, 600))
p.append(text(1290, 250, "The All Notes document, rebuilt as Folio’s own mark: one silhouette,", 24, MUTED))
p.append(text(1290, 284, "a fine curved crease and three lines written long, long, short.", 24, MUTED))
p.append(place(B / "wordmark/folio-lockup-horizontal-light.svg", 1270, 340, 560, 210))
tiles = [("light/folio-mark-light.svg", PAPER, "On light", "#A33B39"), ("dark/folio-mark-dark.svg", DARK, "On dark", "#FF817B"),
         ("monochrome/folio-mark-black.svg", "#FFFFFF", "Monochrome", "#000000"), ("inverse/folio-mark-white.svg", "#491A19", "Inverse", "#FFFFFF")]
for i, (f, bg, label, hx) in enumerate(tiles):
    x = 1290 + i * 270
    p.append(rect(x, 600, 240, 260, bg, 28, "#EBE0DF" if bg in (PAPER, "#FFFFFF") else None))
    p.append(place(L / f, x + 40, 620, 160, 160))
    p.append(text(x + 120, 830, label, 20, on_text(bg), 500, "middle"))
    p.append(text(x + 120, 900, hx, 18, MUTED, 400, "middle"))
# Colour band
p.append(rect(0, 1000, 2400, 600, "#FFFFFF"))
p.append(rect(80, 1080, 420, 420, "#FF817B", 40))
p.append(text(110, 1420, "Folio Coral", 26, "#491A19", 600))
p.append(text(110, 1462, "#FF817B · RGB 255 129 123", 22, "#491A19"))
tones = ["10", "20", "30", "40", "50", "60", "70", "80", "87", "90", "95", "98"]
for i, t in enumerate(tones):
    hx = palette["primary"]["tones"][t]
    x = 560 + i * 118
    p.append(rect(x, 1080, 110, 300, hx, 18))
    p.append(text(x + 55, 1350, f"T{t}", 18, on_text(hx), 600, "middle"))
    p.append(text(x + 55, 1414, hx, 15, MUTED, 400, "middle"))
p.append(text(560, 1470, "Primary tonal palette · HCT hue 22, chroma 55", 20, MUTED))
icon = ICONS / "mask-squircle.png"
p.append(image(icon, 2000, 1090, 300, 300))
p.append(text(2150, 1440, "Launcher icon", 20, MUTED, 500, "middle"))
render("brand-board", 2400, 1600, p)

# ---------------------------------------------------------------- App icon board 2400 x 1500
p = []
p.append(rect(0, 0, 900, 1500, DARK))
p.append(image(ICONS / "mask-circle.png", 150, 260, 600, 600))
p.append(text(450, 980, "Adaptive icon", 36, "#EBE0DF", 600, "middle"))
p.append(text(450, 1030, "Coral #FF817B · fold #FFD0CC · lines #491A19 on #FFFAF9", 22, "#D8C2C0", 400, "middle"))
p.append(text(450, 1070, "Mark inside R28 dp of the R33 dp safe zone", 22, "#D8C2C0", 400, "middle"))
p.append(text(990, 130, "Masks", 30, INK, 600))
for i, m in enumerate(("circle", "rounded-square", "squircle", "teardrop")):
    x = 990 + i * 340
    p.append(image(ICONS / f"mask-{m}.png", x, 170, 280, 280))
    p.append(text(x + 140, 490, m.replace("-", " ").capitalize(), 22, MUTED, 500, "middle"))
p.append(text(990, 600, "Themed icon (monochrome layer)", 30, INK, 600))
p.append(image(ICONS / "themed-light.png", 990, 640, 220, 220))
p.append(image(ICONS / "themed-dark.png", 1250, 640, 220, 220))
p.append(text(990, 1140, "Size ladder (true pixels)", 30, INK, 600))
x = 990
for s in (16, 24, 32, 48, 64, 96, 128, 192):
    p.append(image(ICONS / f"icon-circle-{s}.png", x, 1400 - s, s, s))
    p.append(text(x + s / 2, 1440, str(s), 18, MUTED, 500, "middle"))
    x += s + 40
launcher = SCREENS / "launcher-home.png"
if launcher.exists():
    p.append(f'<clipPath id="lc"><rect x="1600" y="560" width="700" height="480" rx="28"/></clipPath>')
    p.append(f'<g clip-path="url(#lc)">{image(launcher, 1600, -360, 700, 1556)}</g>')
    p.append(text(1950, 1080, "Launcher (emulator, API 37)", 20, MUTED, 500, "middle"))
render("app-icon-board", 2400, 1500, p)

# ---------------------------------------------------------------- Theme board 2400 x 1900
roles = ["primary", "onPrimary", "primaryContainer", "onPrimaryContainer", "secondary", "secondaryContainer",
         "tertiary", "tertiaryContainer", "background", "surfaceContainerLow", "surfaceContainer",
         "surfaceContainerHigh", "surfaceContainerHighest", "onSurface", "onSurfaceVariant", "outline",
         "outlineVariant", "error", "errorContainer", "inverseSurface"]
p = []
p.append(text(80, 110, "Folio official theme", 48, INK, 600))
p.append(text(80, 160, "Material Color Utilities · Tonal Spot mapping · Folio Coral #FF817B kept as light primaryContainer and dark primary", 24, MUTED))
for c, (mode, bg) in enumerate((("light", "#FFFFFF"), ("dark", DARK), ("amoled", "#000000"))):
    x0 = 80 + c * 760
    r = schemes[mode]
    p.append(rect(x0, 210, 720, 1060, bg, 32, "#EBE0DF"))
    p.append(text(x0 + 36, 270, mode.upper(), 26, on_text(bg), 700, spacing=3))
    for i, role in enumerate(roles):
        col, row = i % 2, i // 2
        x, y = x0 + 36 + col * 330, 300 + row * 96
        hx = r[role]
        p.append(rect(x, y, 312, 80, hx, 16, "#534342" if hx in ("#000000", bg) else None))
        p.append(text(x + 18, y + 34, role, 19, on_text(hx), 600))
        p.append(text(x + 18, y + 62, hx, 17, on_text(hx), 400))
p.append(text(80, 1350, "Tonal palettes", 30, INK, 600))
names = [("primary", "Primary"), ("secondary", "Secondary"), ("tertiary", "Tertiary"), ("neutral", "Neutral"), ("neutralVariant", "Neutral variant")]
ptones = ["0", "10", "20", "30", "40", "50", "60", "70", "80", "87", "90", "95", "98", "100"]
for j, (k, label) in enumerate(names):
    y = 1380 + j * 92
    p.append(text(80, y + 50, label, 22, MUTED, 500))
    for i, t in enumerate(ptones):
        hx = palette[k]["tones"][t]
        x = 330 + i * 145
        p.append(rect(x, y, 137, 78, hx, 12, "#EBE0DF" if t == "100" else None))
        p.append(text(x + 12, y + 30, f"T{t}", 16, on_text(hx), 600))
        p.append(text(x + 12, y + 58, hx, 15, on_text(hx)))
render("theme-board", 2400, 1900, p)

# ---------------------------------------------------------------- Product comparison boards
sheets = SCREENS / "brand-screens"
if sheets.exists():
    for name in sorted({f.stem.rsplit("-", 1)[0] for f in sheets.glob("*.png")}):
        p = [text(80, 90, name.split("-", 1)[1].replace("-", " ").capitalize(), 40, INK, 600)]
        for c, mode in enumerate(("light", "dark", "amoled")):
            f = sheets / f"{name}-{mode}.png"
            if f.exists():
                x = 80 + c * 600
                p.append(f'<clipPath id="c{c}"><rect x="{x}" y="130" width="540" height="1200" rx="36"/></clipPath>')
                p.append(f'<g clip-path="url(#c{c})">{image(f, x, 130, 540, 1200)}</g>')
                p.append(text(x + 270, 1390, ("Material You " if "material" in name else "") + mode.upper(), 22, MUTED, 600, "middle", 3))
        render(f"compare-{name}", 1880, 1440, p)
print(OUT)
