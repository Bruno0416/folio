// Repository banner (2400 x 800) and Google Play feature graphic (1024 x 500).
import { themes, type, brand, roles } from '../lib/tokens.mjs';
import { lockupColorTight, wordmark } from '../lib/logo.mjs';
import { shapeSvg } from '../lib/shapes.mjs';
import { device, deviceSize, screenWidthForHeight } from '../lib/frame.mjs';
import { page, esc } from '../lib/page.mjs';

export const REPO_BANNER_SIZE = { width: 2400, height: 800 };
export const FEATURE_SIZE = { width: 1024, height: 500 };

/**
 * Repository banner. Left: horizontal lockup with the official colour mark (mark body
 * 168 px) and the tagline.
 * Right: up to two devices, 656 px tall, both showing captures in the banner's theme; the
 * pair (back one 32 px lower) is centred vertically, leaving 56 px above and below.
 * Margins 160 left/right.
 * @param {{tagline:string, variant:'light'|'dark', front:string, back?:string}} o
 */
export function repoBannerHtml({ tagline, variant = 'light', front, back, backStatusBar, lang = 'en' }) {
    const t = themes[variant];
    const { width, height } = REPO_BANNER_SIZE;
    const dark = variant !== 'light';
    const deco = dark
        ? { big: roles.dark.surfaceContainer, small: roles.dark.primaryContainer }
        : { big: roles.light.secondaryContainer, small: roles.light.primaryFixedDim };
    const devH = 656;
    const sw = screenWidthForHeight(devH);
    const d = deviceSize(sw);
    const drop = back ? 32 : 0;
    const top = Math.round((height - d.height - drop) / 2);
    const frontLeft = 1820 - d.width / 2;
    const backLeft = frontLeft - d.width + 36;
    const shapes = `
<svg width="${width}" height="${height}" viewBox="0 0 ${width} ${height}" style="position:absolute;inset:0" aria-hidden="true">
  ${shapeSvg('cookie9', { x: 1330, y: -180, size: 1160, fill: deco.big, rotate: 6 })}
  ${shapeSvg('clover4', { x: 2196, y: 560, size: 150, fill: deco.small })}
</svg>`;
    const devices = (back ? device({ src: back, statusBar: backStatusBar, screenWidth: sw, theme: t, style: `left:${backLeft}px;top:${top + drop}px` }) : '')
        + device({ src: front, screenWidth: sw, theme: t, style: `left:${frontLeft}px;top:${top}px` });
    const body = `
${shapes}
${devices}
<div style="position:absolute;left:160px;top:0;height:${height}px;width:980px;display:flex;flex-direction:column;justify-content:center">
  <div style="height:168px">${lockupColorTight(dark ? 'lockupHorizontalDark' : 'lockupHorizontalLight', 168)}</div>
  <div data-fit data-lines="2" data-min="40" style="margin-top:64px;font-size:64px;line-height:1.22;font-weight:${type.body.weight};letter-spacing:-0.012em;color:${t.body};text-wrap:balance">${esc(tagline)}</div>
</div>`;
    return page({ width, height, background: t.background, body, lang });
}

/**
 * Google Play feature graphic, 1024 x 500, opaque. Focal content stays inside the
 * central 824 x 400 area (Play may crop or overlay the edges); the background is a
 * coral tone, never pure white or dark grey. No app icon: the wordmark carries the
 * name, so the graphic extends the icon instead of repeating it.
 */
export function featureGraphicHtml({ tagline, screenshot, lang = 'en' }) {
    const { width, height } = FEATURE_SIZE;
    const bg = roles.light.secondaryContainer; // #FFDAD7
    const title = roles.light.onSurface;
    const body = roles.light.onSecondaryContainer; // #5D3F3D, 7.2:1 on the background
    const devH = 420;
    const sw = screenWidthForHeight(devH);
    const d = deviceSize(sw);
    const html = `
<svg width="${width}" height="${height}" viewBox="0 0 ${width} ${height}" style="position:absolute;inset:0" aria-hidden="true">
  ${shapeSvg('cookie9', { x: 560, y: -40, size: 560, fill: roles.light.primaryFixedDim, rotate: 4 })}
  ${shapeSvg('clover4', { x: -70, y: 360, size: 210, fill: roles.light.primaryFixedDim })}
  ${shapeSvg('sunny', { x: 900, y: 26, size: 84, fill: brand.coral })}
</svg>
${device({ src: screenshot, screenWidth: sw, theme: themes.light, style: `left:${742 - d.width / 2}px;top:${(height - d.height) / 2}px` })}
<div style="position:absolute;left:112px;top:0;height:${height}px;width:450px;display:flex;flex-direction:column;justify-content:center">
  <div>${wordmark(title, 88)}</div>
  <div data-fit data-lines="2" data-min="26" style="margin-top:32px;font-size:36px;line-height:1.25;font-weight:500;letter-spacing:-0.01em;color:${body};text-wrap:balance">${esc(tagline)}</div>
</div>`;
    return page({ width, height, background: bg, body: html, lang });
}
