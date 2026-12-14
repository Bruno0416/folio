// Filled Fluent UI System Icons (MIT, (c) Microsoft) vendored in icons/fluent-filled.json.
import { readFileSync } from 'node:fs';
import { join } from 'node:path';
import { TOOLS_DIR } from './tokens.mjs';
import { shapeSvg } from './shapes.mjs';

const { icons } = JSON.parse(readFileSync(join(TOOLS_DIR, 'icons/fluent-filled.json'), 'utf8'));

export const ICON_NAMES = Object.keys(icons);

/** Inline SVG group for an icon in a 24 grid, scaled to `size` at (x, y). */
export function iconGroup(name, { x = 0, y = 0, size = 24, fill }) {
    const icon = icons[name];
    if (!icon) throw new Error(`Unknown icon ${name}; run scripts/extract-fluent-icons.mjs`);
    const s = size / 24;
    return `<g transform="translate(${x} ${y}) scale(${s})" fill="${fill}">${icon.paths
        .map((p) => `<path d="${p.d}"${p.evenOdd ? ' fill-rule="evenodd"' : ''}/>`).join('')}</g>`;
}

/**
 * Feature badge: a filled expressive shape with a centred icon. The icon is 44 % of the
 * shape, which keeps it inside the inner circle of every shape in the catalogue.
 */
export function featureBadge({ shape, icon, size, fill, iconFill, rotate = 0, iconRatio = 0.44 }) {
    const iconSize = size * iconRatio;
    const o = (size - iconSize) / 2;
    return `<svg width="${size}" height="${size}" viewBox="0 0 ${size} ${size}" aria-hidden="true">${shapeSvg(shape, { size, fill, rotate })}${iconGroup(icon, { x: o, y: o, size: iconSize, fill: iconFill })}</svg>`;
}
