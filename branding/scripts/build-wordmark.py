"""Outlines 'Folio' in Inter (SIL OFL 1.1) at wght 600 / opsz 32 and composes lockups with the mark.

Usage: python3 branding/scripts/build-wordmark.py /path/to/InterVariable.ttf branding
Needs fontTools (development tool only, never an app dependency).
"""
import re
import sys
from pathlib import Path
from fontTools.ttLib import TTFont
from fontTools.varLib.instancer import instantiateVariableFont
from fontTools.pens.svgPathPen import SVGPathPen
from fontTools.pens.transformPen import TransformPen
from fontTools.pens.boundsPen import BoundsPen

font = instantiateVariableFont(TTFont(sys.argv[1]), {"wght": 600, "opsz": 32})
BRAND = Path(sys.argv[2])
upm = font["head"].unitsPerEm
cmap, gs, hmtx = font.getBestCmap(), font.getGlyphSet(), font["hmtx"]
TRACK = -0.012 * upm                 # display tracking, slightly tight
KERN = {("F", "o"): -0.055 * upm,    # optical: tuck the o under the F arm
        ("l", "i"): 0.01 * upm}

text = "Folio"
x = 0.0
pen = SVGPathPen(gs)
bounds = BoundsPen(gs)
for i, ch in enumerate(text):
    g = cmap[ord(ch)]
    gs[g].draw(TransformPen(pen, (1, 0, 0, -1, x, 0)))
    gs[g].draw(TransformPen(bounds, (1, 0, 0, -1, x, 0)))
    x += hmtx[g][0] + TRACK
    if i + 1 < len(text):
        x += KERN.get((ch, text[i + 1]), 0)
xmin, ymin, xmax, ymax = bounds.bounds
cap = font["OS/2"].sCapHeight
word = pen.getCommands()
W, H = xmax - xmin, ymax - ymin

MARK = (BRAND / "logo/master/folio-mark.svg").read_text()
DOC = re.search(r'id="document"[^>]*\sd="([^"]+)"', MARK).group(1)
# Mark silhouette box on the 512 grid: x 84..428, y 41..471.


def lockup(kind: str, ink: str, mark_ink: str) -> str:
    if kind == "horizontal":
        # Mark height = 1.9 x cap height; gap = 0.34 x mark height. Baseline aligned to the mark's
        # optical centre so the word sits on the page's writing area.
        mh = cap * 1.9
        s = mh / 430
        mw = 344 * s
        gap = mh * 0.34
        total_w, total_h = mw + gap + W, mh
        ty = mh / 2 + cap / 2
        mark = f'<path fill="{mark_ink}" fill-rule="evenodd" transform="translate({-84*s:.2f} {-41*s:.2f}) scale({s:.5f})" d="{DOC}"/>'
        wordg = f'<path fill="{ink}" transform="translate({mw + gap - xmin:.2f} {ty:.2f})" d="{word}"/>'
    else:
        # Stacked: mark height = 2.6 x cap height, word centred below, gap = 0.55 x cap height.
        mh = cap * 2.6
        s = mh / 430
        mw = 344 * s
        gap = cap * 0.55
        total_w = max(mw, W)
        total_h = mh + gap + cap
        mark = f'<path fill="{mark_ink}" fill-rule="evenodd" transform="translate({(total_w-mw)/2 - 84*s:.2f} {-41*s:.2f}) scale({s:.5f})" d="{DOC}"/>'
        wordg = f'<path fill="{ink}" transform="translate({(total_w-W)/2 - xmin:.2f} {mh + gap + cap:.2f})" d="{word}"/>'
    pad = cap * 0.5
    vb = f"{-pad:.1f} {-pad:.1f} {total_w + 2*pad:.1f} {total_h + 2*pad:.1f}"
    return (f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="{vb}" role="img" aria-labelledby="t">\n'
            f'  <title id="t">Folio {kind} lockup</title>\n  <g id="folio-lockup">\n    <g id="folio-mark">{mark}</g>\n'
            f'    <g id="wordmark">{wordg}</g>\n  </g>\n</svg>\n')


out = BRAND / "wordmark"
out.mkdir(parents=True, exist_ok=True)
(out / "folio-wordmark.svg").write_text(
    f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="{xmin:.1f} {-cap - 0.25*cap:.1f} {W:.1f} {cap*1.5 + max(0, ymax):.1f}" role="img" aria-labelledby="t">\n'
    f'  <title id="t">Folio wordmark</title>\n  <path id="wordmark" fill="#1F1A1A" d="{word}"/>\n</svg>\n')
for kind in ("horizontal", "stacked"):
    (out / f"folio-lockup-{kind}-light.svg").write_text(lockup(kind, "#1F1A1A", "#A33B39"))
    (out / f"folio-lockup-{kind}-dark.svg").write_text(lockup(kind, "#EBE0DF", "#FF817B"))
print("ok", W, cap)
