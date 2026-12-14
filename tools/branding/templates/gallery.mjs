// Promotional gallery frame, 1080 x 1920 (9:16, Google Play phone screenshot format).
//
// Fixed grid, identical in all eight images:
//   margins 80 left/right; feature badge 120 px at y 96, centred;
//   text block (headline 72/80 Inter SemiBold, max two lines, 920 wide; subtitle 40/54
//   Inter, max two lines, 880 wide, 20 below) centred vertically between y 232 and 568,
//   so one- and two-line headlines keep equal space above and below;
//   device top at y 584, 1276 px tall (screen 1252 x 562), centred; bottom margin 60.
// A large, soft echo of the badge shape sits behind the device, alternating sides
// from image to image so the set has a rhythm when shown side by side.
import { themes, type } from '../lib/tokens.mjs';
import { featureBadge } from '../lib/icons.mjs';
import { shapeSvg } from '../lib/shapes.mjs';
import { device, deviceSize, screenWidthForHeight } from '../lib/frame.mjs';
import { page, esc } from '../lib/page.mjs';

export const GALLERY_SIZE = { width: 1080, height: 1920 };

export const GRID = {
    margin: 80,
    badgeTop: 96,
    badgeSize: 120,
    textTop: 232, // headline + subtitle block, centred vertically in 232..568
    textBottom: 568,
    headlineSize: 72,
    headlineLeading: 80,
    subtitleGap: 20,
    subtitleSize: 40,
    subtitleLeading: 54,
    deviceTop: 584,
    deviceHeight: 1276,
};

function header({ t, headline, subtitle, shape, icon, rotate, clip }) {
    const g = GRID;
    return `
<div style="position:absolute;inset:0;${clip ?? ''}">
  <div style="position:absolute;left:${(1080 - g.badgeSize) / 2}px;top:${g.badgeTop}px">${featureBadge({ shape, icon, size: g.badgeSize, fill: t.accent, iconFill: t.onAccent, rotate })}</div>
  <div style="position:absolute;left:${g.margin}px;top:${g.textTop}px;height:${g.textBottom - g.textTop}px;width:${1080 - 2 * g.margin}px;text-align:center;display:flex;flex-direction:column;justify-content:center;align-items:center">
    <div data-fit data-lines="2" data-min="56" style="width:100%;font-size:${g.headlineSize}px;line-height:${g.headlineLeading}px;font-weight:${type.headline.weight};letter-spacing:${type.headline.tracking};color:${t.title};text-wrap:balance">${esc(headline)}</div>
    ${subtitle ? `<div data-fit data-lines="2" data-min="30" style="margin:${g.subtitleGap}px auto 0;width:880px;font-size:${g.subtitleSize}px;line-height:${g.subtitleLeading}px;font-weight:${type.body.weight};letter-spacing:${type.body.tracking};color:${t.body};text-wrap:balance">${esc(subtitle)}</div>` : ''}
  </div>
</div>`;
}

/**
 * @param {object} o
 * @param {'light'|'dark'|'amoled'|'split'} o.variant
 * @param {string|string[]} o.screenshot one capture, or [light, dark] for the split device
 */
const lines = (s) => esc(s).replace(/\n/g, '<br>');

/**
 * Day-and-night header: each half of a phrase sits on its own side of the seam, in that
 * side's colours (left half right-aligned to the seam, right half left-aligned), so the
 * seam always falls in the gap between words and no glyph is ever cut.
 * headline / subtitle are [left, right]; '\n' marks a line break.
 */
function splitHeader({ headline, subtitle, shape, icon, rotate }) {
    const g = GRID;
    const L = themes.light;
    const D = themes.dark;
    const gutter = 28;
    const col = 540 - gutter - g.margin;
    const cell = (text, t, side, role) => `<div data-fit data-fit-group="${role}" data-lines="${role === 'h' ? 1 : 2}" data-min="${role === 'h' ? 48 : 28}" style="width:${col}px;text-align:${side === 'left' ? 'right' : 'left'};${role === 'h'
        ? `font-size:${g.headlineSize}px;line-height:${g.headlineLeading}px;font-weight:${type.headline.weight};letter-spacing:${type.headline.tracking};color:${t.title};white-space:nowrap`
        : `font-size:${g.subtitleSize}px;line-height:${g.subtitleLeading}px;font-weight:${type.body.weight};letter-spacing:${type.body.tracking};color:${t.body}`}">${lines(text)}</div>`;
    return `
<div style="position:absolute;left:${(1080 - g.badgeSize) / 2}px;top:${g.badgeTop}px">${featureBadge({ shape, icon, size: g.badgeSize, fill: L.accent, iconFill: L.onAccent, rotate })}</div>
<div style="position:absolute;left:${g.margin}px;top:${g.textTop}px;height:${g.textBottom - g.textTop}px;width:${1080 - 2 * g.margin}px;display:grid;grid-template-columns:${col}px ${col}px;column-gap:${2 * gutter}px;align-content:center;row-gap:${g.subtitleGap}px">
  ${cell(headline[0], L, 'left', 'h')}${cell(headline[1], D, 'right', 'h')}
  ${subtitle ? cell(subtitle[0], L, 'left', 's') + cell(subtitle[1], D, 'right', 's') : ''}
</div>`;
}

/**
 * Optional magnified callout: a real crop of the same capture (x, y, w, h in capture
 * pixels), shown `width` px wide at `top`, over an empty part of the screen. Used when
 * the relevant UI is small on screen. Nothing is redrawn.
 */
function callout({ src, x, y, w, h, top, width }, t) {
    const scale = width / w;
    const height = Math.round(h * scale);
    return `
<div style="position:absolute;left:${(1080 - width) / 2}px;top:${top}px;width:${width}px;height:${height}px;border-radius:40px;overflow:hidden;box-shadow:${t.shadow};outline:1px solid rgba(73,26,25,0.08)">
  <img src="file://${src}" alt="" style="position:absolute;left:${-x * scale}px;top:${-y * scale}px;width:${1080 * scale}px;height:${2400 * scale}px">
</div>`;
}

export function galleryHtml({ headline, subtitle, shape, icon, rotate = 0, variant, screenshot, lang = 'en', backdropShape, side = 'right', zoom }) {
    const g = GRID;
    const split = variant === 'split';
    const t = themes[split ? 'light' : variant];
    const fit = screenWidthForHeight(g.deviceHeight);
    const screenWidth = fit - (fit % 2); // even, so a centre split lands on a whole pixel
    const dev = deviceSize(screenWidth);
    const left = Math.round((1080 - dev.width) / 2);
    const deviceTheme = split ? themes.dark : t;
    // Backdrop: the badge's shape at 1700 px, its upper contour forming a soft horizon
    // behind the device; `side` nudges it so neighbouring images do not repeat exactly.
    const bSize = 1700;
    const bx = 540 + (side === 'left' ? -90 : 90) - bSize / 2;
    const by = g.deviceTop + 420;
    const backdrop = (fill) => `<svg width="1080" height="1920" viewBox="0 0 1080 1920" style="position:absolute;inset:0" aria-hidden="true">${shapeSvg(backdropShape ?? shape, { x: bx, y: by, size: bSize, fill, rotate: rotate + 12 })}</svg>`;

    let body;
    if (split) {
        const L = themes.light;
        const D = themes.dark;
        body = `
<div style="position:absolute;left:0;top:0;width:540px;height:1920px;background:${L.background}"></div>
<div style="position:absolute;left:540px;top:0;width:540px;height:1920px;background:${D.background}"></div>
<div style="position:absolute;inset:0;clip-path:inset(0 540px 0 0)">${backdrop(L.backdrop)}</div>
<div style="position:absolute;inset:0;clip-path:inset(0 0 0 540px)">${backdrop(D.backdrop)}</div>
${splitHeader({ headline, subtitle, shape, icon, rotate })}
${device({ src: screenshot, screenWidth, theme: deviceTheme, style: `left:${left}px;top:${g.deviceTop}px` })}`;
    } else {
        body = `
${backdrop(t.backdrop)}
${header({ t, headline, subtitle, shape, icon, rotate })}
${device({ src: screenshot, screenWidth, theme: t, style: `left:${left}px;top:${g.deviceTop}px` })}
${zoom ? callout({ src: screenshot, ...zoom }, t) : ''}`;
    }
    return page({ ...GALLERY_SIZE, background: t.background, body, lang });
}
