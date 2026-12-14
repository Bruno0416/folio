// Inline access to the frozen Folio masters in branding/. Geometry and colours are read
// from the master files verbatim; only ids and titles are removed so several copies can
// live in one HTML page, and the outer size is set by the caller.
import { readFileSync } from 'node:fs';
import { join } from 'node:path';
import { BRANDING } from './tokens.mjs';

const read = (rel) => readFileSync(join(BRANDING, rel), 'utf8');

function inline(svg, { width, height, label }) {
    return svg
        .replace(/<\?xml[^>]*>\s*/, '')
        .replace(/<title[^>]*>[\s\S]*?<\/title>\s*/g, '')
        .replace(/\s(id|aria-labelledby)="[^"]*"/g, '')
        // Size attributes are replaced on the root <svg> only (child shapes keep theirs).
        .replace(/<svg\b[^>]*>/, (tag) => tag.replace(/\s(width|height)="[^"]*"/g, ''))
        .replace('<svg ', `<svg width="${width}" height="${height}" ${label ? `aria-label="${label}" ` : 'aria-hidden="true" '}`);
}

export const MASTERS = {
    color: 'logo/master/folio-mark-layered.svg',
    oneColour: 'logo/master/folio-mark.svg',
    small: 'logo/master/folio-mark-small.svg',
    light: 'logo/light/folio-mark-light.svg',
    dark: 'logo/dark/folio-mark-dark.svg',
    black: 'logo/monochrome/folio-mark-black.svg',
    white: 'logo/inverse/folio-mark-white.svg',
    appIcon: 'app-icon/full-bleed.svg',
    wordmark: 'wordmark/folio-wordmark.svg',
    lockupHorizontalLight: 'wordmark/folio-lockup-horizontal-light.svg',
    lockupHorizontalDark: 'wordmark/folio-lockup-horizontal-dark.svg',
    lockupStackedLight: 'wordmark/folio-lockup-stacked-light.svg',
    lockupStackedDark: 'wordmark/folio-lockup-stacked-dark.svg',
};

/** The mark (512 grid, body spans 84..428 x 41..471) at `size` px square. */
export function mark(variant = 'color', size = 128) {
    return inline(read(MASTERS[variant]), { width: size, height: size, label: 'Folio' });
}

/**
 * The mark cropped to its body box (viewBox 84 41 344 430), so layout can align to the
 * page edges. `height` is the body height in px.
 */
export function markTight(variant = 'color', height = 128) {
    const width = Math.round((height * 344) / 430 * 100) / 100;
    return inline(read(MASTERS[variant]).replace(/viewBox="[^"]*"/, 'viewBox="84 41 344 430"'), { width, height, label: 'Folio' });
}

/**
 * The outlined "Folio" wordmark (Inter SemiBold, from branding/wordmark). Its viewBox is
 * tightened to the ink box (measured with resvg --query-all): x 123.5..4205.1,
 * y -1499.8 (ascender of "l"; the F cap is at -1490) .. 24 (round overshoot). `capHeight` sets the F height in px.
 */
export function wordmark(fill, capHeight) {
    const svg = read(MASTERS.wordmark).replace(/fill="#1F1A1A"/g, `fill="${fill}"`);
    const ink = { x: 123.5, y: -1499.8, w: 4081.6, h: 1523.8 };
    const scale = capHeight / 1490;
    return inline(svg.replace(/viewBox="[^"]*"/, `viewBox="${ink.x} ${ink.y} ${ink.w} ${ink.h}"`),
        { width: +(ink.w * scale).toFixed(2), height: +(ink.h * scale).toFixed(2), label: 'Folio' });
}

/** A lockup master as-is (includes its own clear-space padding). */
export function lockup(name, width) {
    const svg = read(MASTERS[name]);
    const [, , w, h] = svg.match(/viewBox="([^"]*)"/)[1].split(/\s+/).map(Number);
    return inline(svg, { width, height: +((width * h) / w).toFixed(2), label: 'Folio' });
}

/**
 * A lockup master cropped to its artwork (the masters carry 745 units of clear space on
 * every side). `height` is the artwork height in px; the mark's body defines it.
 */
export function lockupTight(name, height) {
    const svg = read(MASTERS[name]);
    const [x, y, w, h] = svg.match(/viewBox="([^"]*)"/)[1].split(/\s+/).map(Number);
    const pad = 745;
    const box = [x + pad, y + pad, w - 2 * pad, h - 2 * pad];
    return inline(svg.replace(/viewBox="[^"]*"/, `viewBox="${box.join(' ')}"`),
        { width: +((height * box[2]) / box[3]).toFixed(2), height, label: 'Folio' });
}

/**
 * A lockup master with its one-colour mark swapped for the official colour mark
 * (folio-mark-layered.svg: page, fold and lines, no crease channel). The mark keeps
 * the master's exact transform, so position, scale and spacing are the lockup's own;
 * only the word colour comes from the light or dark master. Cropped like lockupTight.
 */
export function lockupColorTight(name, height) {
    const layered = read(MASTERS.color);
    const inner = layered.match(/<g id="folio-mark">([\s\S]*?)<\/g>\s*<\/svg>/)[1];
    const svg = read(MASTERS[name]).replace(
        /<g id="folio-mark"><path [^>]*?transform="([^"]+)"[^>]*\/><\/g>/,
        (_, transform) => `<g id="folio-mark" transform="${transform}">${inner}</g>`,
    );
    if (svg === read(MASTERS[name])) throw new Error(`Could not swap the mark in ${name}`);
    const [x, y, w, h] = svg.match(/viewBox="([^"]*)"/)[1].split(/\s+/).map(Number);
    const pad = 745;
    const box = [x + pad, y + pad, w - 2 * pad, h - 2 * pad];
    return inline(svg.replace(/viewBox="[^"]*"/, `viewBox="${box.join(' ')}"`),
        { width: +((height * box[2]) / box[3]).toFixed(2), height, label: 'Folio' });
}

/** Raw master text, for copying into the asset kit. */
export const masterSource = read;
