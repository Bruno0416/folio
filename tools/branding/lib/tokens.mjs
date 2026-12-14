// Folio marketing tokens. Colours come from the frozen brand palette in branding/colors;
// spacing, type and radii are the marketing grid documented in tools/branding/README.md.
import { readFileSync, existsSync } from 'node:fs';
import { dirname, join, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

export const TOOLS_DIR = resolve(dirname(fileURLToPath(import.meta.url)), '..');
export const REPO = resolve(TOOLS_DIR, '../..');
export const BRANDING = join(REPO, 'branding');

const scheme = (name) => JSON.parse(readFileSync(join(BRANDING, 'colors', `${name}.json`), 'utf8')).roles;
const light = scheme('light');
const dark = scheme('dark');
const amoled = scheme('amoled');

/** Brand constants (identity, never themed). */
export const brand = {
    coral: '#FF817B', // Folio Coral, the mark's page
    fold: '#FFD0CC', // the mark's flap
    ink: '#491A19', // the mark's lines
    launcherBackground: '#FFFAF9',
};

/**
 * Marketing themes. Each one maps Material roles from branding/colors to the few
 * surfaces a composition needs. `accent` fills feature shapes, `onAccent` draws the icon.
 */
export const themes = {
    light: {
        name: 'light',
        background: light.background, // #FFF8F7
        backdrop: light.secondaryContainer, // large supportive shape
        backdropSoft: light.surfaceContainer,
        title: light.onSurface,
        body: light.onSurfaceVariant,
        primary: light.primary, // #A33B39
        accent: brand.coral,
        onAccent: brand.ink,
        frame: '#2B2524',
        frameEdge: '#4A4240',
        shadow: '0 2px 6px rgba(73, 26, 25, 0.10), 0 28px 64px -12px rgba(73, 26, 25, 0.22)',
        lockup: 'light',
    },
    dark: {
        name: 'dark',
        background: dark.background, // #171212
        backdrop: dark.surfaceContainerHigh, // #2E2928
        backdropSoft: dark.surfaceContainer,
        title: dark.onSurface,
        body: dark.onSurfaceVariant,
        primary: dark.primary, // #FF817B
        accent: brand.coral,
        onAccent: brand.ink,
        frame: '#2B2524',
        frameEdge: '#5A504E',
        shadow: '0 2px 6px rgba(0, 0, 0, 0.35), 0 28px 64px -12px rgba(0, 0, 0, 0.55)',
        lockup: 'dark',
    },
    amoled: {
        name: 'amoled',
        background: amoled.background, // #000000
        backdrop: dark.surfaceContainerHigh, // #2E2928, a warm lift that keeps the black screen readable
        backdropSoft: amoled.surfaceContainer,
        title: amoled.onSurface,
        body: amoled.onSurfaceVariant,
        primary: amoled.primary,
        accent: brand.coral,
        onAccent: brand.ink,
        frame: '#2B2524',
        frameEdge: '#6A5F5D',
        shadow: '0 2px 6px rgba(0, 0, 0, 0.4), 0 28px 64px -12px rgba(0, 0, 0, 0.6)',
        lockup: 'dark',
    },
};

/** Type scale in px at 1x, Inter only. */
export const type = {
    family: "'Folio Inter', 'Inter', sans-serif",
    display: { weight: 600, tracking: '-0.022em', leading: 1.06 },
    headline: { weight: 600, tracking: '-0.018em', leading: 1.12 },
    body: { weight: 450, tracking: '-0.004em', leading: 1.36 },
    label: { weight: 500, tracking: '0.01em', leading: 1.2 },
};

/** 8 px base grid. */
export const space = (n) => n * 8;

export const roles = { light, dark, amoled };

/** Inter variable font. FOLIO_INTER_FONT overrides the system path. */
export function interFontUrl() {
    const candidates = [
        process.env.FOLIO_INTER_FONT,
        '/usr/share/fonts/inter/InterVariable.ttf',
        '/usr/share/fonts/TTF/InterVariable.ttf',
        '/usr/share/fonts/truetype/inter/InterVariable.ttf',
        '/usr/local/share/fonts/InterVariable.ttf',
        join(process.env.HOME ?? '', '.local/share/fonts/InterVariable.ttf'),
    ].filter(Boolean);
    const found = candidates.find((p) => existsSync(p));
    if (!found) {
        throw new Error('InterVariable.ttf not found. Install Inter (OFL) or set FOLIO_INTER_FONT.');
    }
    return `file://${found}`;
}

export function baseCss() {
    return `
@font-face { font-family: 'Folio Inter'; src: url('${interFontUrl()}') format('truetype'); font-weight: 100 900; font-style: normal; }
* { box-sizing: border-box; margin: 0; padding: 0; }
html, body { overflow: hidden; }
body { font-family: ${type.family}; font-optical-sizing: auto; -webkit-font-smoothing: antialiased; text-rendering: geometricPrecision; }
svg { display: block; }
`;
}
