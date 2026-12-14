// HTML -> PNG/WebP via headless Chromium, ImageMagick and cwebp. No npm dependencies.
import { execFileSync } from 'node:child_process';
import { mkdtempSync, writeFileSync, rmSync, mkdirSync, statSync, existsSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { dirname, join } from 'node:path';

function which(names) {
    for (const n of names) {
        try {
            return execFileSync('sh', ['-c', `command -v ${n}`], { encoding: 'utf8' }).trim();
        } catch { /* try next */ }
    }
    return null;
}

const CHROMIUM = process.env.FOLIO_CHROMIUM ?? which(['chromium', 'chromium-browser', 'google-chrome', 'google-chrome-stable']);

/**
 * Renders an HTML string to an opaque (or transparent) sRGB PNG of exactly width x height.
 * @param {string} html full document
 * @param {string} out PNG path
 * @param {{width:number,height:number,scale?:number,transparent?:boolean}} o
 */
export function renderHtml(html, out, { width, height, scale = 1, transparent = false }) {
    if (!CHROMIUM) throw new Error('Chromium not found. Set FOLIO_CHROMIUM.');
    const dir = mkdtempSync(join(tmpdir(), 'folio-brand-'));
    const page = join(dir, 'page.html');
    const raw = join(dir, 'raw.png');
    writeFileSync(page, html);
    mkdirSync(dirname(out), { recursive: true });
    const args = [
        '--headless', '--disable-gpu', '--hide-scrollbars', '--no-first-run', '--no-default-browser-check',
        '--allow-file-access-from-files', '--force-color-profile=srgb', '--font-render-hinting=none',
        `--force-device-scale-factor=${scale}`, `--window-size=${width},${height}`,
        '--virtual-time-budget=4000', '--run-all-compositor-stages-before-draw',
        `--user-data-dir=${join(dir, 'profile')}`,
        ...(transparent ? ['--default-background-color=00000000'] : []),
        `--screenshot=${raw}`, `file://${page}`,
    ];
    execFileSync(CHROMIUM, args, { stdio: ['ignore', 'ignore', 'ignore'] });
    if (!existsSync(raw)) throw new Error(`Chromium produced no screenshot for ${out}`);
    // Opaque PNG24 (Google Play rejects alpha), metadata stripped, sRGB chunk kept.
    execFileSync('magick', [raw, '-strip', ...(transparent ? [] : ['-background', 'white', '-alpha', 'remove', '-alpha', 'off']),
        '-intent', 'Perceptual', '-define', 'png:compression-level=9', '-define', 'png:compression-filter=5',
        transparent ? `PNG32:${out}` : `PNG24:${out}`]);
    rmSync(dir, { recursive: true, force: true });
    return out;
}

/** Writes a WebP sibling next to a PNG. Lossless for flat art, q90 for screenshots. */
export function toWebp(png, { quality = 90, lossless = false } = {}) {
    const out = png.replace(/\.png$/, '.webp');
    execFileSync('cwebp', ['-quiet', '-metadata', 'none', '-m', '6',
        ...(lossless ? ['-lossless', '-z', '9'] : ['-q', String(quality), '-sharp_yuv']), png, '-o', out]);
    return out;
}

/** Downscales a PNG (Lanczos) to a new width. */
export function resizePng(src, out, width) {
    mkdirSync(dirname(out), { recursive: true });
    execFileSync('magick', [src, '-filter', 'Lanczos', '-resize', `${width}x`, '-strip', '-intent', 'Perceptual',
        '-define', 'png:compression-level=9', out]);
    return out;
}

/** Renders an SVG file to a transparent PNG with resvg. */
export function svgToPng(svg, out, { width, height } = {}) {
    mkdirSync(dirname(out), { recursive: true });
    const args = [svg, out];
    if (width) args.unshift('-w', String(width));
    else if (height) args.unshift('-h', String(height));
    execFileSync('resvg', args);
    return out;
}

export function describe(file) {
    const dims = execFileSync('magick', ['identify', '-format', '%wx%h', `${file}[0]`], { encoding: 'utf8' }).trim();
    return { file, dims, bytes: statSync(file).size };
}
