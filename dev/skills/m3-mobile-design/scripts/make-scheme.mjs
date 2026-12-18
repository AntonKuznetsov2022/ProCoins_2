#!/usr/bin/env node
// make-scheme.mjs — генератор полной M3-схемы (48 ролей, light+dark) из сидов.
// Воспроизводит семантику Material Theme Builder (HCT, material-color-utilities).
//
// Два режима палитр (--palette):
//   web (по умолчанию) — как веб-конструктор: primary = fromHueAndChroma(hue, 36),
//     secondary = fromHueAndChroma(hue, 16), neutralVariant = fromHueAndChroma(hue, 8),
//     tertiary/neutral = fromHct(сид). Старый прогон teal
//     (#005C55 / #4A6360 / #005F29 / #F7F9FF, tonalSpot) больше не совпадает с Theme.kt:
//     текущая палитра «Пульс» собрана Fidelity и живёт только в ui/theme/Theme.kt.
//     Режим web фиксирует хрому primary = 36 и сам «Пульс» не воспроизводит.
//   hct — классика themeFromSourceColor: все палитры fromHct, secondary = primary.
//
// Использование:
//   node scripts/make-scheme.mjs --primary '#005C55' --secondary '#4A6360' \
//        --tertiary '#005F29' --neutral '#F7F9FF' --variant tonalSpot \
//        --contrast 0 --palette web --out ./demo
// Выходы: <out>/tokens.css (light + html.dark), <out>/tokens.json (48 ролей).
import { DynamicScheme, Hct, TonalPalette, MaterialDynamicColors, argbFromHex, hexFromArgb } from '@material/material-color-utilities';
import { Variant } from '../node_modules/@material/material-color-utilities/scheme/variant.js';
import fs from 'node:fs';
import path from 'node:path';

function arg(name, fallback) {
  const i = process.argv.indexOf(name);
  return i >= 0 && process.argv[i + 1] ? process.argv[i + 1] : fallback;
}
const PRIMARY = arg('--primary', '#6750A4');
const SECONDARY = arg('--secondary', '');
const TERTIARY = arg('--tertiary', '#7D5260');
const NEUTRAL = arg('--neutral', '#FFFFFF');
const VARIANT_KEY = arg('--variant', 'tonalSpot');
const CONTRAST = Number(arg('--contrast', '0'));
const PALETTE_MODE = arg('--palette', 'web');
const OUT = arg('--out', '.');

const VARIANTS = {
  monochrome: Variant.MONOCHROME, neutral: Variant.NEUTRAL, tonalSpot: Variant.TONAL_SPOT,
  vibrant: Variant.VIBRANT, expressive: Variant.EXPRESSIVE, fidelity: Variant.FIDELITY,
  content: Variant.CONTENT, rainbow: Variant.RAINBOW, fruitSalad: Variant.FRUIT_SALAD
};
const variant = VARIANTS[VARIANT_KEY];
if (variant === undefined) { console.error('unknown variant:', VARIANT_KEY); process.exit(2); }

const ROLES = [
  'primary', 'onPrimary', 'primaryContainer', 'onPrimaryContainer', 'inversePrimary',
  'secondary', 'onSecondary', 'secondaryContainer', 'onSecondaryContainer',
  'tertiary', 'onTertiary', 'tertiaryContainer', 'onTertiaryContainer',
  'background', 'onBackground', 'surface', 'onSurface', 'surfaceVariant', 'onSurfaceVariant',
  'surfaceTint', 'inverseSurface', 'inverseOnSurface',
  'error', 'onError', 'errorContainer', 'onErrorContainer',
  'outline', 'outlineVariant', 'scrim',
  'surfaceBright', 'surfaceDim', 'surfaceContainer', 'surfaceContainerHigh',
  'surfaceContainerHighest', 'surfaceContainerLow', 'surfaceContainerLowest',
  'primaryFixed', 'primaryFixedDim', 'onPrimaryFixed', 'onPrimaryFixedVariant',
  'secondaryFixed', 'secondaryFixedDim', 'onSecondaryFixed', 'onSecondaryFixedVariant',
  'tertiaryFixed', 'tertiaryFixedDim', 'onTertiaryFixed', 'onTertiaryFixedVariant'
];

function build(isDark) {
  const pHct = Hct.fromInt(argbFromHex(PRIMARY));
  const sHct = SECONDARY ? Hct.fromInt(argbFromHex(SECONDARY)) : pHct;
  const tHct = Hct.fromInt(argbFromHex(TERTIARY));
  const nHct = Hct.fromInt(argbFromHex(NEUTRAL));
  let primaryPalette, secondaryPalette, tertiaryPalette, neutralPalette, neutralVariantPalette;
  if (PALETTE_MODE === 'hct') {
    primaryPalette = TonalPalette.fromHct(pHct);
    secondaryPalette = TonalPalette.fromHct(sHct);
    tertiaryPalette = TonalPalette.fromHct(tHct);
    neutralPalette = TonalPalette.fromHct(nHct);
    neutralVariantPalette = TonalPalette.fromHct(nHct);
  } else {
    // веб-конструктор: хромы по канону (36/16/8), hue из сидов
    primaryPalette = TonalPalette.fromHueAndChroma(pHct.hue, 36);
    secondaryPalette = TonalPalette.fromHueAndChroma(sHct.hue, 16);
    tertiaryPalette = TonalPalette.fromHct(tHct);
    neutralPalette = TonalPalette.fromHct(nHct);
    neutralVariantPalette = TonalPalette.fromHueAndChroma(nHct.hue, 8);
  }
  const scheme = new DynamicScheme({
    sourceColorHct: pHct,
    variant: variant,
    isDark: isDark,
    contrastLevel: CONTRAST,
    primaryPalette: primaryPalette,
    secondaryPalette: secondaryPalette,
    tertiaryPalette: tertiaryPalette,
    neutralPalette: neutralPalette,
    neutralVariantPalette: neutralVariantPalette
  });
  const out = {};
  ROLES.forEach(function (role) {
    const color = MaterialDynamicColors[role];
    if (!color) { console.error('no MaterialDynamicColors member for role:', role); process.exit(3); }
    out[role] = hexFromArgb(color.getArgb(scheme)).toUpperCase();
  });
  return out;
}

const light = build(false);
const dark = build(true);
fs.mkdirSync(OUT, { recursive: true });

const cssHeader = [
  '/* M3-схема, сгенерирована scripts/make-scheme.mjs',
  '   primarySeed=' + PRIMARY + ' secondarySeed=' + (SECONDARY || PRIMARY) + ' tertiarySeed=' + TERTIARY + ' neutralSeed=' + NEUTRAL,
  '   variant=' + VARIANT_KEY + ' contrastLevel=' + CONTRAST + ' palette=' + PALETTE_MODE,
  '   Библиотека: @material/material-color-utilities@0.2.7 (HCT, DynamicScheme) */'
].join('\n');
let css = cssHeader + '\n:root {\n';
ROLES.forEach(function (role) { css += '  --' + role + ': ' + light[role] + ';\n'; });
css += '}\n';
css += '/* Тёмная тема: включается классом .dark (в Compose — darkColorScheme) */\nhtml.dark {\n';
ROLES.forEach(function (role) { css += '  --' + role + ': ' + dark[role] + ';\n'; });
css += '}\n';
fs.writeFileSync(path.join(OUT, 'tokens.css'), css);
fs.writeFileSync(path.join(OUT, 'tokens.json'), JSON.stringify({
  meta: {
    primarySeed: PRIMARY, secondarySeed: SECONDARY || PRIMARY, tertiarySeed: TERTIARY, neutralSeed: NEUTRAL,
    variant: VARIANT_KEY, contrastLevel: CONTRAST, palette: PALETTE_MODE,
    library: '@material/material-color-utilities@0.2.7'
  },
  light: light, dark: dark
}, null, 2));

console.log('scheme:', PRIMARY, SECONDARY || PRIMARY, TERTIARY, NEUTRAL, VARIANT_KEY, 'contrast', CONTRAST, 'palette', PALETTE_MODE);
console.log('  light.primary=' + light.primary + ' light.surface=' + light.surface + ' light.background=' + light.background);
console.log('  dark.primary=' + dark.primary + ' dark.surface=' + dark.surface);
console.log('  wrote: ' + path.join(OUT, 'tokens.css') + ', ' + path.join(OUT, 'tokens.json'));
