#!/usr/bin/env node
// QR-код в PNG без установки зависимостей: кодировщик берётся у npm
// (qrcode-terminal несёт vendored QRCode), пиксели рисуются через zlib.
//
//   node dev/tools/qr-png.js "http://100.66.221.107:8787/" build/apk-drop/qr.png [scale]
"use strict";
const fs = require("fs");
const path = require("path");
const zlib = require("zlib");

function vendorDir() {
  const probes = [
    () => path.join(path.dirname(require.resolve("qrcode-terminal/package.json")), "vendor/QRCode"),
    () => path.join(path.dirname(require.resolve("npm/package.json")), "node_modules/qrcode-terminal/vendor/QRCode"),
    () => path.resolve(path.dirname(process.execPath), "../lib/node_modules/npm/node_modules/qrcode-terminal/vendor/QRCode"),
    () => "/usr/lib/node_modules/npm/node_modules/qrcode-terminal/vendor/QRCode",
  ];
  for (const probe of probes) {
    try {
      const dir = probe();
      if (fs.existsSync(path.join(dir, "index.js"))) return dir;
    } catch (_) { /* пробуем следующий вариант */ }
  }
  return null;
}

function crc32(buf) {
  let crc = 0xffffffff;
  for (const byte of buf) {
    crc ^= byte;
    for (let bit = 0; bit < 8; bit++) crc = crc & 1 ? (0xedb88320 ^ (crc >>> 1)) : crc >>> 1;
  }
  return (crc ^ 0xffffffff) >>> 0;
}

function chunk(type, data) {
  const head = Buffer.alloc(4);
  head.writeUInt32BE(data.length);
  const body = Buffer.from(type, "ascii");
  const tail = Buffer.alloc(4);
  tail.writeUInt32BE(crc32(Buffer.concat([body, data])));
  return Buffer.concat([head, body, data, tail]);
}

function encode(matrix, scale, quiet) {
  const count = matrix.length;
  const side = (count + quiet * 2) * scale;
  const raw = Buffer.alloc((side + 1) * side, 0xff);
  for (let row = 0; row < side; row++) raw[row * (side + 1)] = 0; // фильтр строки: none
  for (let y = 0; y < count; y++) {
    for (let x = 0; x < count; x++) {
      if (!matrix[y][x]) continue;
      for (let dy = 0; dy < scale; dy++) {
        const start = (quiet + y) * scale + dy;
        const offset = start * (side + 1) + 1 + (quiet + x) * scale;
        raw.fill(0x00, offset, offset + scale);
      }
    }
  }
  const ihdr = Buffer.alloc(13);
  ihdr.writeUInt32BE(side, 0);
  ihdr.writeUInt32BE(side, 4);
  ihdr[8] = 8;  // бит на канал
  ihdr[9] = 0;  // оттенки серого
  return Buffer.concat([
    Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]),
    chunk("IHDR", ihdr),
    chunk("IDAT", zlib.deflateSync(raw, { level: 9 })),
    chunk("IEND", Buffer.alloc(0)),
  ]);
}

const [text, target, scaleArg] = process.argv.slice(2);
if (!text || !target) {
  console.error("usage: node dev/tools/qr-png.js <text> <out.png> [scale]");
  process.exit(2);
}
const dir = vendorDir();
if (!dir) {
  console.error("qrcode-terminal не найден рядом с npm — QR пропущен");
  process.exit(1);
}
const QRCode = require(path.join(dir, "index.js"));
const ECL = require(path.join(dir, "QRErrorCorrectLevel.js"));
const qr = new QRCode(-1, ECL.M);
qr.addData(text);
qr.make();
const png = encode(qr.modules, Math.max(4, Number(scaleArg) || 8), 4);
fs.mkdirSync(path.dirname(path.resolve(target)), { recursive: true });
fs.writeFileSync(target, png);
console.log(target + " · " + png.length + " Б · " + qr.getModuleCount() + " модулей");
