// Folio official palette generator. Material Color Utilities 0.4.0 (HCT, DynamicScheme).
import * as m from '@material/material-color-utilities';
import { writeFileSync, mkdirSync } from 'node:fs';

const OUT = process.argv[2];
const SEED = '#27F5CC';
const seedHct = m.Hct.fromInt(m.argbFromHex(SEED));
const H = seedHct.hue;

// Palettes. Primary keeps the seed's own hue and chroma (60).
const palettes = {
  primary: m.TonalPalette.fromHueAndChroma(H, seedHct.chroma),
  // Calm, slightly cooler aqua: harmonised with primary, never competing.
  secondary: m.TonalPalette.fromHueAndChroma(H + 8, 18),
  // Analogous cool blue for occasional semantic variety.
  tertiary: m.TonalPalette.fromHueAndChroma(232, 26),
  // Neutrals keep a light mint influence.
  neutral: m.TonalPalette.fromHueAndChroma(H, 6),
  neutralVariant: m.TonalPalette.fromHueAndChroma(H, 10),
  error: m.TonalPalette.fromHueAndChroma(25, 84),
};

function scheme(isDark) {
  return new m.DynamicScheme({
    sourceColorHct: seedHct,
    variant: m.Variant.TONAL_SPOT,
    contrastLevel: 0,
    isDark,
    primaryPalette: palettes.primary,
    secondaryPalette: palettes.secondary,
    tertiaryPalette: palettes.tertiary,
    neutralPalette: palettes.neutral,
    neutralVariantPalette: palettes.neutralVariant,
  });
}

const ROLES = ['primary','onPrimary','primaryContainer','onPrimaryContainer','inversePrimary',
  'secondary','onSecondary','secondaryContainer','onSecondaryContainer',
  'tertiary','onTertiary','tertiaryContainer','onTertiaryContainer',
  'background','onBackground','surface','onSurface','surfaceVariant','onSurfaceVariant','surfaceTint',
  'surfaceDim','surfaceBright','surfaceContainerLowest','surfaceContainerLow','surfaceContainer',
  'surfaceContainerHigh','surfaceContainerHighest','inverseSurface','inverseOnSurface',
  'outline','outlineVariant','scrim','error','onError','errorContainer','onErrorContainer',
  'primaryFixed','primaryFixedDim','onPrimaryFixed','onPrimaryFixedVariant',
  'secondaryFixed','secondaryFixedDim','onSecondaryFixed','onSecondaryFixedVariant',
  'tertiaryFixed','tertiaryFixedDim','onTertiaryFixed','onTertiaryFixedVariant'];

const hex = (argb) => m.hexFromArgb(argb).toUpperCase();
const tone = (p, t) => hex(palettes[p].tone(t));

function roles(isDark) {
  const s = scheme(isDark);
  const r = {};
  for (const name of ROLES) {
    const dc = m.MaterialDynamicColors[name];
    r[name] = dc ? hex(dc.getArgb(s)) : null;
  }
  // Creative-direction overrides (documented in visual-identity.md).
  if (isDark) {
    // The exact brand seed is the dark primary; the deep primary tone carries text on it.
    r.primary = SEED; r.surfaceTint = SEED;
    r.onPrimary = tone('primary', 20);
    r.primaryContainer = tone('primary', 30);
    r.onPrimaryContainer = tone('primary', 90);
    r.inversePrimary = tone('primary', 40);
  } else {
    // Deep tone-40 primary for legible text and controls; the seed itself fills containers.
    r.primary = tone('primary', 40); r.surfaceTint = r.primary;
    r.onPrimary = '#FFFFFF';
    r.primaryContainer = SEED;
    r.onPrimaryContainer = tone('primary', 20);
    r.inversePrimary = SEED;
  }
  r.background = r.surface; r.onBackground = r.onSurface;
  r.surfaceVariant = r.surfaceContainerHighest;
  r.scrim = '#000000';
  return r;
}

// Mirrors design/FolioTheme.kt ColorScheme.toAmoled().
function mix(a, b, f) {
  const pa = m.argbFromHex(a), pb = m.argbFromHex(b);
  const ch = (v, s) => (v >> s) & 255;
  const c = [16, 8, 0].map(s => Math.round(ch(pa, s) + (ch(pb, s) - ch(pa, s)) * f));
  return '#' + c.map(v => v.toString(16).padStart(2, '0')).join('').toUpperCase();
}
function amoled(d) {
  return { ...d, background: '#000000', surface: '#000000', surfaceDim: '#000000', surfaceContainerLowest: '#000000',
    surfaceContainerLow: mix(d.surfaceContainerLow, '#000000', 0.45),
    surfaceContainer: mix(d.surfaceContainer, '#000000', 0.3),
    surfaceContainerHigh: mix(d.surfaceContainerHigh, '#000000', 0.15) };
}

const light = roles(false), dark = roles(true), amo = amoled(dark);

const contrast = (a, b) => m.Contrast.ratioOfTones(m.Hct.fromInt(m.argbFromHex(a)).tone, m.Hct.fromInt(m.argbFromHex(b)).tone);
const PAIRS = [
  ['onPrimary','primary',4.5,'Filled button / FAB label'],
  ['onPrimaryContainer','primaryContainer',4.5,'Tonal / FAB container label'],
  ['onSecondaryContainer','secondaryContainer',4.5,'Selected chip, drawer item, nav indicator'],
  ['onSecondary','secondary',4.5,'Secondary filled'],
  ['onTertiaryContainer','tertiaryContainer',4.5,'Tertiary container'],
  ['onSurface','surface',4.5,'Body text'],
  ['onSurfaceVariant','surface',4.5,'Metadata / supporting text'],
  ['onSurface','surfaceContainerHigh',4.5,'Card / sheet text'],
  ['onSurfaceVariant','surfaceContainerHighest',4.5,'Filled field / search text'],
  ['primary','surface',3,'Switch, radio, checkbox, cursor, focus vs background'],
  ['primary','surfaceContainerHigh',3,'Selection controls on cards / sheets'],
  ['primary','surfaceContainer',4.5,'Primary text buttons on containers'],
  ['outline','surface',3,'Outlined field / unchecked control border'],
  ['outline','surfaceContainerHigh',3,'Outlined field border on sheets'],
  ['error','surface',4.5,'Error text'],
  ['onError','error',4.5,'Error filled'],
  ['onErrorContainer','errorContainer',4.5,'Error container'],
  ['inverseOnSurface','inverseSurface',4.5,'Inverse surface text'],
  ['secondary','surface',3,'Secondary indicators'],
  ['tertiary','surface',3,'Tertiary accents'],
];
const report = {};
for (const [mode, r] of [['light', light], ['dark', dark], ['amoled', amo]]) {
  report[mode] = PAIRS.map(([fg, bg, min, use]) => ({ fg, bg, use, fgHex: r[fg], bgHex: r[bg], ratio: +contrast(r[fg], r[bg]).toFixed(2), min, pass: contrast(r[fg], r[bg]) >= min }));
}

const TONES = [0, 4, 6, 10, 12, 17, 20, 22, 24, 30, 40, 50, 60, 70, 80, 87, 90, 92, 94, 95, 96, 98, 99, 100];
const tonal = Object.fromEntries(Object.entries(palettes).map(([k, p]) => [k, { hue: +p.hue.toFixed(1), chroma: +p.chroma.toFixed(1), tones: Object.fromEntries(TONES.map(t => [t, hex(p.tone(t))])) }]));

mkdirSync(OUT, { recursive: true });
const meta = { generator: '@material/material-color-utilities 0.4.0 DynamicScheme (Variant.TONAL_SPOT tone mapping, custom palettes, documented overrides)', seed: SEED, seedHct: { hue: +H.toFixed(2), chroma: +seedHct.chroma.toFixed(2), tone: +seedHct.tone.toFixed(2) } };
writeFileSync(`${OUT}/brand-palette.json`, JSON.stringify({ ...meta, palettes: tonal }, null, 2) + '\n');
writeFileSync(`${OUT}/light.json`, JSON.stringify({ ...meta, mode: 'light', roles: light }, null, 2) + '\n');
writeFileSync(`${OUT}/dark.json`, JSON.stringify({ ...meta, mode: 'dark', roles: dark }, null, 2) + '\n');
writeFileSync(`${OUT}/amoled.json`, JSON.stringify({ ...meta, mode: 'amoled', roles: amo }, null, 2) + '\n');
writeFileSync(`${OUT}/contrast.json`, JSON.stringify(report, null, 2) + '\n');
for (const [mode, rows] of Object.entries(report)) {
  console.log(`\n== ${mode}`);
  for (const r of rows) console.log(`${r.pass ? 'PASS' : 'FAIL'} ${r.ratio.toFixed(2).padStart(5)} (min ${r.min}) ${r.fg} ${r.fgHex} on ${r.bg} ${r.bgHex}`);
}
console.log('\nLIGHT', JSON.stringify(light)); console.log('\nDARK', JSON.stringify(dark));
