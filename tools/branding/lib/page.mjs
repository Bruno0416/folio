// Page skeleton shared by every composition.
import { baseCss } from './tokens.mjs';

export const esc = (s) => String(s).replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' })[c]);

// Shrinks any [data-fit] element (font-size steps of 1 %) until it fits its own box,
// both horizontally and in `data-lines` lines, then evens out [data-fit-group] sets.
// Runs after the webfont has loaded.
const FIT_SCRIPT = `
document.fonts.ready.then(() => {
  for (const el of document.querySelectorAll('[data-fit]')) {
    const maxLines = Number(el.dataset.lines || 1);
    const min = Number(el.dataset.min || 8);
    let size = parseFloat(getComputedStyle(el).fontSize);
    const lineH = () => parseFloat(getComputedStyle(el).lineHeight) || size * 1.2;
    const pad = () => { const cs = getComputedStyle(el); return parseFloat(cs.paddingTop) + parseFloat(cs.paddingBottom); };
    const fits = () => el.scrollWidth <= el.clientWidth + 0.5 && Math.floor((el.scrollHeight - pad()) / lineH() + 0.25) <= maxLines;
    while (!fits() && size > min) { size *= 0.99; el.style.fontSize = size + 'px'; }
  }
  // Elements sharing data-fit-group end at the smallest size any of them needed.
  const groups = {};
  for (const el of document.querySelectorAll('[data-fit-group]')) (groups[el.dataset.fitGroup] ??= []).push(el);
  for (const els of Object.values(groups)) {
    const min = Math.min(...els.map((el) => parseFloat(getComputedStyle(el).fontSize)));
    for (const el of els) el.style.fontSize = min + 'px';
  }
  document.body.dataset.ready = '1';
});`;

export function page({ width, height, background, css = '', body, lang = 'en' }) {
    return `<!doctype html>
<html lang="${lang}"><head><meta charset="utf-8">
<style>${baseCss()}
html, body { width: ${width}px; height: ${height}px; }
body { position: relative; background: ${background}; }
${css}</style></head>
<body>${body}<script>${FIT_SCRIPT}</script></body></html>`;
}
