#!/usr/bin/env node
// Copies the filled Fluent UI System Icons used by the marketing templates into
// tools/branding/icons/fluent-filled.json, so the templates do not need the private
// composite build at render time. Fluent UI System Icons: MIT, (c) Microsoft Corporation.
//
// Usage: node tools/branding/scripts/extract-fluent-icons.mjs [path/to/FilledIcons.kt]
import { readFileSync, writeFileSync, copyFileSync } from 'node:fs';
import { dirname, join, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const here = dirname(fileURLToPath(import.meta.url));
const repo = resolve(here, '../../..');
const fluentRoot = join(repo, 'third_party/fluent-icons-compose/library/src/main');
const source = process.argv[2] ?? join(fluentRoot, 'java/io/github/bruno0416/fluent/icons/FilledIcons.kt');

// Semantic name -> Kotlin builder name (ic_fluent_<x>_24_filled).
const WANTED = {
    document: 'DocumentText',
    pen: 'Edit',
    checklist: 'CheckboxChecked',
    folder: 'Folder',
    bell: 'Alert',
    lockShield: 'LockShield',
    paintBrush: 'PaintBrush',
    moon: 'WeatherMoon',
    sun: 'WeatherSunny',
};

const kotlin = readFileSync(source, 'utf8');
const icons = {};
for (const [key, builder] of Object.entries(WANTED)) {
    const block = kotlin.match(new RegExp(`private fun build${builder}\\(\\)[^{]*\\{([\\s\\S]*?)\\n\\}`));
    if (!block) throw new Error(`Icon ${builder} not found in ${source}`);
    const paths = [...block[1].matchAll(/fluentPath\("([^"]+)"(?:,\s*(true|false|evenOdd\s*=\s*true))?/g)]
        .map((m) => ({ d: m[1], evenOdd: Boolean(m[2] && m[2].includes('true')) }));
    icons[key] = { fluent: builder, viewBox: '0 0 24 24', paths };
}

const out = join(here, '../icons/fluent-filled.json');
writeFileSync(out, JSON.stringify({
    source: 'Fluent UI System Icons, 24 px filled (MIT License, (c) Microsoft Corporation)',
    icons,
}, null, 2) + '\n');
copyFileSync(join(fluentRoot, 'assets/licenses/fluent-ui-system-icons-LICENSE.txt'), join(here, '../icons/LICENSE-fluent-ui-system-icons.txt'));
console.log(`Wrote ${Object.keys(icons).length} icons to ${out}`);
