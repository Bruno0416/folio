// Release banner, 1920 x 640 at 1x. Wordmark, version and an optional subtitle on the
// left; the official colour mark inside a scalloped cookie on the right, with two quiet
// accent shapes. The one-colour masters (crease cut as a channel) are never used here.
// No screenshots, so it can be generated for any version without new captures.
import { themes, type, brand, roles } from '../lib/tokens.mjs';
import { mark, wordmark } from '../lib/logo.mjs';
import { shapeSvg } from '../lib/shapes.mjs';
import { page, esc } from '../lib/page.mjs';

export const RELEASE_SIZE = { width: 1920, height: 640 };

export function normalizeVersion(input) {
    const v = String(input ?? '').trim().replace(/^v/i, '');
    if (!/^\d+\.\d+\.\d+(?:-[0-9A-Za-z.-]+)?(?:\+[0-9A-Za-z.-]+)?$/.test(v)) {
        throw new Error(`"${input}" is not a semantic version (expected e.g. 1.0.0 or 1.0.0-rc.1)`);
    }
    return v;
}

export function releaseHtml({ version, subtitle, variant = 'light' }) {
    const t = themes[variant];
    if (!t) throw new Error(`Unknown variant ${variant} (light|dark)`);
    const { width, height } = RELEASE_SIZE;
    const v = normalizeVersion(version);
    const [core, pre] = v.split(/-(.*)/s);
    const margin = 128; // safe margin on all sides (16 x 8)
    const textWidth = 1056; // text column x 128..1184; the shape group starts at 1290
    const dark = variant !== 'light';
    const c = dark
        ? { cookie: roles.dark.surfaceContainerHigh, accentA: brand.coral, accentB: roles.dark.primaryContainer }
        : { cookie: roles.light.secondaryContainer, accentA: brand.coral, accentB: roles.light.primaryFixedDim };
    // Shape group: a 464 cookie centred at (1592, 320); mark body 248 tall inside it.
    const cookie = { size: 464, cx: 1592, cy: 320 };
    const markSize = 288; // 512-grid canvas; the body is 0.84 of it (430/512)
    const tile = 352; // launcher tile on light: 108 dp canvas, mark at its 0.112 launcher scale
    const shapes = `
<svg width="${width}" height="${height}" viewBox="0 0 ${width} ${height}" style="position:absolute;inset:0" aria-hidden="true">
  ${shapeSvg('clover4', { x: 1300, y: 74, size: 152, fill: c.accentB, rotate: 0 })}
  ${shapeSvg('cookie9', { x: cookie.cx - cookie.size / 2, y: cookie.cy - cookie.size / 2, size: cookie.size, fill: c.cookie, rotate: 0 })}
  ${shapeSvg('sunny', { x: 1760, y: 424, size: 112, fill: c.accentA, rotate: 0 })}
</svg>
${dark
        ? `<div style="position:absolute;left:${cookie.cx - markSize / 2 + 4}px;top:${cookie.cy - markSize / 2 - 6}px;width:${markSize}px;height:${markSize}px">${mark('color', markSize)}</div>`
        // On light, the pale fold would merge with the pink cookie, so the colour mark sits
        // on the approved launcher tile (branding/app-icon/full-bleed.svg, #FFFAF9), circle mask.
        : `<div style="position:absolute;left:${cookie.cx - tile / 2}px;top:${cookie.cy - tile / 2}px;width:${tile}px;height:${tile}px;border-radius:50%;overflow:hidden;box-shadow:0 1px 3px rgba(73,26,25,0.10), 0 10px 28px -8px rgba(73,26,25,0.18)">${mark('appIcon', tile)}</div>`}`;
    const body = `
${shapes}
<div style="position:absolute;left:${margin}px;top:0;height:${height}px;width:${textWidth}px;display:flex;flex-direction:column;justify-content:center">
  <div style="height:64px;display:flex;align-items:flex-end">${wordmark(t.title, 62)}</div>
  <div data-fit data-lines="1" data-min="40" style="margin-top:40px;font-size:176px;font-weight:${type.display.weight};letter-spacing:0;line-height:1.04;color:${t.title};white-space:nowrap;overflow:hidden;font-variant-numeric:lining-nums">v${esc(core)}${pre ? `<span style="color:${t.primary}">-${esc(pre)}</span>` : ''}</div>
  ${subtitle ? `<div data-fit data-lines="2" data-min="24" style="margin-top:28px;font-size:52px;font-weight:${type.body.weight};letter-spacing:${type.body.tracking};line-height:1.22;color:${t.body};overflow:hidden;text-wrap:balance">${esc(subtitle)}</div>` : ''}
</div>`;
    return page({ width, height, background: t.background, body });
}
