// GitHub social preview, 1280 x 640 (GitHub recommends 1280 x 640, PNG under 1 MB).
// Everything that must be read sits in a central 880 x 400 safe zone, because link
// cards crop to about 1.91:1 and are often shown at 300-500 px wide. Shapes live at
// the edges only.
import { themes, type, brand, roles } from '../lib/tokens.mjs';
import { mark, wordmark } from '../lib/logo.mjs';
import { shapeSvg } from '../lib/shapes.mjs';
import { page, esc } from '../lib/page.mjs';

export const SOCIAL_SIZE = { width: 1280, height: 640 };

export function socialHtml({ tagline, variant = 'dark', lang = 'en' }) {
    const t = themes[variant];
    const { width, height } = SOCIAL_SIZE;
    const dark = variant !== 'light';
    const c = dark
        ? { big: roles.dark.surfaceContainer, mid: roles.dark.primaryContainer, accent: brand.coral, mark: 'color' }
        : { big: roles.light.secondaryContainer, mid: roles.light.primaryFixedDim, accent: brand.coral, mark: 'color' };
    const shapes = `
<svg width="${width}" height="${height}" viewBox="0 0 ${width} ${height}" style="position:absolute;inset:0" aria-hidden="true">
  ${shapeSvg('cookie9', { x: -170, y: 300, size: 480, fill: c.big })}
  ${shapeSvg('clover4', { x: 150, y: 470, size: 132, fill: c.mid })}
  ${shapeSvg('cookie6', { x: 1010, y: -190, size: 440, fill: c.big })}
  ${shapeSvg('sunny', { x: 1004, y: 92, size: 96, fill: c.accent })}
</svg>`;
    // Horizontal lockup built to the master ratios: mark body = 1.9 x cap height,
    // gap = 0.34 x mark body height, word centred on the mark.
    const cap = 104;
    const body = Math.round(cap * 1.9); // 198
    const markCanvas = Math.round(body * 512 / 430);
    const gap = Math.round(body * 0.34);
    const lockupHtml = `
<div style="display:flex;align-items:center;gap:${gap}px">
  <div style="width:${Math.round(markCanvas * 344 / 512)}px;height:${body}px;overflow:visible;position:relative">
    <div style="position:absolute;left:${-Math.round(markCanvas * 84 / 512)}px;top:${-Math.round(markCanvas * 41 / 512)}px">${mark(c.mark, markCanvas)}</div>
  </div>
  ${wordmark(t.title, cap)}
</div>`;
    const html = `
${shapes}
<div style="position:absolute;left:200px;top:120px;width:880px;height:400px;display:flex;flex-direction:column;align-items:center;justify-content:center;text-align:center">
  ${lockupHtml}
  <div data-fit data-lines="1" data-min="28" style="margin-top:44px;width:880px;font-size:46px;font-weight:${type.body.weight};letter-spacing:${type.body.tracking};line-height:1.2;color:${t.body};white-space:nowrap">${esc(tagline)}</div>
</div>`;
    return page({ width, height, background: t.background, body: html, lang });
}
