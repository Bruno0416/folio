#!/usr/bin/env node
// Renders every expressive shape with every feature icon, for review.
// Usage: node tools/branding/scripts/shape-sheet.mjs [out.png]
import { join } from 'node:path';
import { SHAPES } from '../lib/shapes.mjs';
import { featureBadge, ICON_NAMES } from '../lib/icons.mjs';
import { baseCss, themes, brand, REPO } from '../lib/tokens.mjs';
import { renderHtml } from '../lib/render.mjs';

const out = process.argv[2] ?? join(REPO, 'build/artifacts/v1.0.0-candidate/branding/shape-sheet.png');
const names = Object.keys(SHAPES);
const cell = 220;
const cols = 5;
const rows = Math.ceil(names.length / cols);
const t = themes.light;
const cells = names.map((n, i) => `
<div style="width:${cell}px;height:${cell}px;display:flex;flex-direction:column;align-items:center;justify-content:center;gap:12px">
  ${featureBadge({ shape: n, icon: ICON_NAMES[i % ICON_NAMES.length], size: 150, fill: brand.coral, iconFill: brand.ink })}
  <div style="font-size:18px;color:${t.body}">${n}</div>
</div>`).join('');
const html = `<!doctype html><html><head><style>${baseCss()} body{background:${t.background};display:grid;grid-template-columns:repeat(${cols},${cell}px);padding:20px}</style></head><body>${cells}</body></html>`;
renderHtml(html, out, { width: cols * cell + 40, height: rows * cell + 40 });
console.log(out);
