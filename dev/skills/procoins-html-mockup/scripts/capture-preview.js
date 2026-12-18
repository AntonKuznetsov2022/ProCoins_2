#!/usr/bin/env node
// Снимает 16 состояний HTML-прототипа ProCoins 2 в PNG (Playwright, Firefox headless).
// Запуск: node scripts/capture-preview.js [--out /tmp/procoins-shots]
// Зависимость: playwright (npm i playwright && npx playwright install firefox)
//   либо путь: PLAYWRIGHT_PATH=/path/to/playwright node scripts/capture-preview.js
const path = require('path');
const fs = require('fs');
const pwPath = process.env.PLAYWRIGHT_PATH || 'playwright';
const { firefox } = require(pwPath);
const args = process.argv;
const outDir = args.includes('--out') ? args[args.indexOf('--out') + 1] : '/tmp/procoins-shots';
const proto = path.resolve(__dirname, '..', 'prototype');

(async () => {
  fs.mkdirSync(outDir, { recursive: true });
  const b = await firefox.launch({ headless: true });
  const p = await b.newPage({ viewport: { width: 1440, height: 1000 } });
  const errs = [];
  p.on('pageerror', (e) => errs.push(e.message));
  await p.goto('file://' + path.join(proto, 'index.html'));
  await p.waitForTimeout(700);
  const phone = p.locator('#phone');
  const shot = async (name) => {
    await p.waitForTimeout(450);
    await phone.screenshot({ path: path.join(outDir, name + '.png') });
  };
  const panel = async (key) => {
    await p.click('#panel-nav button[data-panel="' + key + '"]');
    await p.waitForTimeout(500);
  };
  await shot('01-quickadd');
  await panel('transactions'); await shot('02-transactions');
  await panel('transactions-calendar'); await shot('03-calendar');
  await panel('analytics'); await shot('04-analytics');
  await panel('planning'); await shot('05-planning');
  await panel('settings'); await shot('06-settings');
  await panel('quickadd'); await p.click('.fab'); await p.waitForTimeout(550);
  await p.click('[data-act="form-scan"]'); await p.waitForTimeout(1100);
  await shot('07-form');
  await p.click('[data-act="form-back"]'); await p.waitForTimeout(450);
  await panel('login'); await shot('08-login');
  await panel('lock'); await shot('09-lock');
  await panel('pinsetup'); await shot('10-pinsetup');
  await panel('account-sheet'); await shot('11-account');
  await panel('transactions'); await p.click('.tx-row[data-id="t1"]'); await shot('12-tx-sheet');
  await panel('budget'); await shot('13-budget');
  await p.click('#scr-budget [data-act="budget-month"][data-delta="1"]'); await shot('14-budget-empty');
  await panel('notifications'); await shot('15-notifications');
  await panel('accounts'); await shot('16-accounts');
  console.log('shots ->', outDir, '| page errors:', JSON.stringify(errs));
  await b.close();
})().catch((e) => { console.error('FAIL', e.message); process.exit(1); });
