#!/usr/bin/env node
// Copies the frozen masters into assets/brand and exports transparent PNGs.
// SVGs are copied byte for byte; nothing is redrawn.
// Usage: node tools/branding/build-brand-kit.mjs
import { copyFileSync, mkdirSync } from 'node:fs';
import { join } from 'node:path';
import { BRANDING, REPO } from './lib/tokens.mjs';
import { svgToPng, describe } from './lib/render.mjs';

const ASSETS = join(REPO, 'assets/brand');
const produced = [];

function copy(srcRel, destRel) {
    const dest = join(ASSETS, destRel);
    mkdirSync(join(dest, '..'), { recursive: true });
    copyFileSync(join(BRANDING, srcRel), dest);
    produced.push(dest);
    return dest;
}
function png(svg, destRel, opts) {
    produced.push(svgToPng(svg, join(ASSETS, destRel), opts));
}

// Marks: official colour, one-colour for light and dark backgrounds, monochrome, inverse.
const marks = [
    ['logo/master/folio-mark-layered.svg', 'logo/folio-mark.svg'],
    ['logo/light/folio-mark-light.svg', 'logo/folio-mark-light-bg.svg'],
    ['logo/dark/folio-mark-dark.svg', 'logo/folio-mark-dark-bg.svg'],
    ['logo/monochrome/folio-mark-black.svg', 'logo/folio-mark-monochrome-black.svg'],
    ['logo/inverse/folio-mark-white.svg', 'logo/folio-mark-monochrome-white.svg'],
];
for (const [src, dest] of marks) png(copy(src, dest), dest.replace(/\.svg$/, '.png'), { width: 1024 });

// Small-size cuts (16-24 px), SVG only.
copy('logo/light/folio-mark-light-small.svg', 'logo/small/folio-mark-light-bg-small.svg');
copy('logo/dark/folio-mark-dark-small.svg', 'logo/small/folio-mark-dark-bg-small.svg');
copy('logo/monochrome/folio-mark-black-small.svg', 'logo/small/folio-mark-monochrome-black-small.svg');
copy('logo/inverse/folio-mark-white-small.svg', 'logo/small/folio-mark-monochrome-white-small.svg');

// App icon: the unmasked launcher composition (background #FFFAF9 + colour mark).
const icon = copy('app-icon/full-bleed.svg', 'icons/folio-icon.svg');
png(icon, 'icons/folio-icon-512.png', { width: 512 });
png(icon, 'icons/folio-icon-1024.png', { width: 1024 });

// Wordmark and lockups.
png(copy('wordmark/folio-wordmark.svg', 'lockups/folio-wordmark.svg'), 'lockups/folio-wordmark.png', { width: 1600 });
for (const layout of ['horizontal', 'stacked']) {
    for (const bg of ['light', 'dark']) {
        const name = `folio-lockup-${layout}-${bg}`;
        png(copy(`wordmark/${name}.svg`, `lockups/${name}.svg`), `lockups/${name}.png`,
            layout === 'horizontal' ? { width: 2048 } : { height: 2048 });
    }
}

for (const f of produced.filter((p) => p.endsWith('.png'))) {
    const d = describe(f);
    console.log(`${d.dims.padEnd(10)} ${String(d.bytes).padStart(8)}  ${f.replace(REPO + '/', '')}`);
}
console.log(`${produced.length} files`);
