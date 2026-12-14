#!/usr/bin/env node
// Builds every marketing image from the templates.
//
//   node tools/branding/build-marketing.mjs [--only release,social,banners,store,gallery,sheets]
//       [--originals build/artifacts/v1.0.0-candidate/originals] [--langs en,es]
//       [--key build/artifacts/v1.0.0-candidate/branding/screenshot-key.json]
//
// Committed outputs go to assets/ (1x PNG + WebP). 2x masters, contact sheets and other
// review material go to build/artifacts/v1.0.0-candidate/ (outside Git).
// Screenshot-based pieces read a screenshot key (see README.md) and never use anything
// but real captures.
import { existsSync, readFileSync, mkdirSync, readdirSync } from 'node:fs';
import { join, isAbsolute, resolve } from 'node:path';
import { parseArgs } from 'node:util';
import { execFileSync } from 'node:child_process';
import { REPO } from './lib/tokens.mjs';
import { renderHtml, toWebp, describe } from './lib/render.mjs';
import { releaseHtml, RELEASE_SIZE } from './templates/release.mjs';
import { socialHtml, SOCIAL_SIZE } from './templates/social.mjs';
import { repoBannerHtml, featureGraphicHtml, REPO_BANNER_SIZE, FEATURE_SIZE } from './templates/banners.mjs';
import { galleryHtml, GALLERY_SIZE } from './templates/gallery.mjs';
import { GALLERY, COPY, TAGLINE } from './content/gallery.mjs';

const { values: args } = parseArgs({
    options: {
        only: { type: 'string', default: 'release,social,banners,store,gallery,sheets' },
        originals: { type: 'string', default: 'build/artifacts/v1.0.0-candidate/originals' },
        langs: { type: 'string', default: 'en,es' },
        candidate: { type: 'string', default: 'build/artifacts/v1.0.0-candidate' },
        key: { type: 'string', default: 'build/artifacts/v1.0.0-candidate/branding/screenshot-key.json' },
    },
});
const only = new Set(args.only.split(','));
const langs = args.langs.split(',');
const ASSETS = join(REPO, 'assets');
const CANDIDATE = resolve(REPO, args.candidate);
const MASTERS = join(CANDIDATE, 'branding/masters');
const ORIGINALS = resolve(REPO, args.originals);
const produced = [];

/** Renders the 1x asset (PNG + WebP) and a 2x master outside Git. */
function emit(html, rel, size, { webp = true, lossless = false, master = true } = {}) {
    const out = join(ASSETS, rel);
    renderHtml(html, out, size);
    produced.push(out);
    if (webp) produced.push(toWebp(out, { lossless }));
    if (master) renderHtml(html, join(MASTERS, rel.replace(/\.png$/, '@2x.png')), { ...size, scale: 2 });
    return out;
}

// ---- Screenshot key -------------------------------------------------------------------
// A JSON file mapping each language to the captures to use (paths relative to the
// originals directory, or absolute):
//   { "en": { "01": "en/01_x.png", ..., "08-light": "...", "08-dark": "...", "banner-back": "..." } }
// Keys: 01..07, 08-light, 08-dark, optional 08-amoled, banner-back (light banner),
// banner-back-dark and banner-back-dark-statusbar (a capture whose top 110 rows replace
// the dark back device's status bar, so both devices show the same status-bar row).
function readKey() {
    const keyFile = resolve(REPO, args.key);
    if (!existsSync(keyFile)) return null;
    const json = JSON.parse(readFileSync(keyFile, 'utf8'));
    const map = {};
    for (const [lang, entries] of Object.entries(json)) {
        if (lang.startsWith('_')) continue;
        map[lang] = Object.fromEntries(Object.entries(entries).map(([k, f]) => [k, isAbsolute(f) ? f : join(ORIGINALS, f)]));
    }
    return map;
}

function shotsFor(key, lang) {
    const k = key?.[lang];
    if (!k) return null;
    for (const f of Object.values(k)) if (!existsSync(f)) throw new Error(`KEY_READY lists a missing file: ${f}`);
    return k;
}

// ---- Pieces ---------------------------------------------------------------------------
if (only.has('release')) {
    emit(releaseHtml({ version: '1.0.0', subtitle: 'First public release', variant: 'light' }),
        'banners/releases/release-v1.0.0.png', RELEASE_SIZE, { lossless: true });
}

if (only.has('social')) {
    // GitHub: PNG under 1 MB, 1280 x 640. No WebP needed for the upload.
    emit(socialHtml({ tagline: TAGLINE.en, variant: 'dark' }), 'banners/social/folio-social-preview.png', SOCIAL_SIZE, { webp: false });
}

const key = readKey();
const needShots = ['banners', 'store', 'gallery'].some((p) => only.has(p));
if (needShots && !key) console.warn(`No screenshot key at ${args.key}: skipping screenshot-based pieces.`);

if (key && only.has('banners')) {
    const k = shotsFor(key, 'en');
    for (const variant of ['light', 'dark']) {
        const front = variant === 'light' ? k['08-light'] : k['08-dark'];
        const back = variant === 'light' ? (k['banner-back'] ?? k['02']) : k['banner-back-dark'];
        const backStatusBar = variant === 'dark' && k['banner-back-dark-statusbar']
            ? { src: k['banner-back-dark-statusbar'], rows: 110 } : undefined;
        emit(repoBannerHtml({ tagline: TAGLINE.en, variant, front, back, backStatusBar }),
            `banners/repository/folio-banner-${variant}.png`, REPO_BANNER_SIZE);
    }
}

if (key && only.has('store')) {
    const k = shotsFor(key, 'en');
    emit(featureGraphicHtml({ tagline: TAGLINE.en, screenshot: k['08-light'] ?? k['01'] }),
        'banners/store/folio-feature-graphic.png', FEATURE_SIZE, { webp: false });
}

if (key && only.has('gallery')) {
    for (const lang of langs) {
        const k = shotsFor(key, lang);
        if (!k) { console.warn(`No ${lang} captures in KEY_READY: skipping the ${lang} gallery.`); continue; }
        for (const g of GALLERY) {
            const [headline, subtitle] = COPY[lang][g.id];
            const screenshot = g.variant === 'split' ? [k['08-light'], k['08-dark']] : k[g.shot];
            if (!screenshot || (Array.isArray(screenshot) && screenshot.some((s) => !s))) {
                console.warn(`Missing capture for ${lang}/${g.id}`);
                continue;
            }
            emit(galleryHtml({ ...g, headline, subtitle, screenshot, lang }), `screenshots/${lang}/${g.id}.png`, GALLERY_SIZE);
        }
    }
}

if (only.has('sheets')) {
    // Contact sheets: full size (8 x 1080 + gaps) and at store-gallery size (~270 px).
    const sheets = join(CANDIDATE, 'marketing');
    mkdirSync(sheets, { recursive: true });
    for (const lang of langs) {
        const dir = join(ASSETS, 'screenshots', lang);
        if (!existsSync(dir)) continue;
        const files = readdirSync(dir).filter((f) => /^0\d-.*\.png$/.test(f)).sort().map((f) => join(dir, f));
        if (files.length === 0) continue;
        const full = join(sheets, `contact-sheet-${lang}.png`);
        execFileSync('magick', ['-background', '#E9E1E0', ...files.flatMap((f) => [f]), '-bordercolor', '#E9E1E0', '-border', '24', '+append', '-strip', full]);
        const small = join(sheets, `contact-sheet-${lang}-store-size.png`);
        execFileSync('magick', ['-background', '#FFFFFF', ...files.flatMap((f) => ['(', f, '-filter', 'Lanczos', '-resize', '270x', ')']), '-bordercolor', '#FFFFFF', '-border', '8', '+append', '-strip', small]);
        produced.push(full, small);
    }
}

let total = 0;
for (const f of produced) {
    const d = describe(f);
    total += d.bytes;
    console.log(`${d.dims.padEnd(10)} ${String(d.bytes).padStart(9)}  ${f.replace(REPO + '/', '')}`);
}
console.log(`${produced.length} files, ${(total / 1024 / 1024).toFixed(2)} MiB`);
