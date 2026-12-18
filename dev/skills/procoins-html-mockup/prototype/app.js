/* ============================================================
   ProCoins 2 — HTML-макет 1:1 с приложением (кликабельный прототип)
   Источник истины: код приложения ProCoins_2 (Theme.kt, Type.kt,
   dimens.xml, strings.xml, экраны и компоненты Compose) и рендеры
   @Preview от 16.12.2026. Прототип отдельный: приложение не меняется.
   ============================================================ */
(function () {
'use strict';

var ICONS = window.PROCOINS_ICONS || { filled: {}, outlined: {} };
function $(sel, root) { return (root || document).querySelector(sel); }
function $$(sel, root) { return Array.prototype.slice.call((root || document).querySelectorAll(sel)); }
function esc(s) {
  return String(s == null ? '' : s)
    .replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;');
}
function svg(set, name, cls) {
  var d = ICONS[set] && ICONS[set][name];
  if (!d) return '';
  var viewBox = set === 'symbols' ? '0 -960 960 960' : '0 0 24 24';
  return '<svg class="ic' + (cls ? ' ' + cls : '') + '" viewBox="' + viewBox + '" aria-hidden="true"><path fill="currentColor" d="' + d + '"/></svg>';
}
function icon(name) { return svg('filled', name); }
function oicon(name) { return svg('outlined', name); }

/* ---------- Спрайт иконок ProCoins (procoins_icons.webp) ---------- */
var SPRITE_COUNTS = [20, 29, 19, 9, 20, 9, 11, 14, 19, 12, 9, 5, 9, 8, 5, 5];
var SPRITE_OFFSETS = (function () { var a = [], r = 0; SPRITE_COUNTS.forEach(function (c) { a.push(r); r += c; }); return a; })();
function sprite(token) {
  var clean = String(token || '').trim().toLowerCase();
  if (clean.length < 2) return '';
  var li = clean.charCodeAt(0) - 97;
  if (li < 0 || li >= SPRITE_COUNTS.length) return '';
  var num = parseInt(clean.slice(1), 10);
  if (!(num >= 1 && num <= SPRITE_COUNTS[li])) return '';
  var idx = SPRITE_OFFSETS[li] + num - 1;
  var col = idx % 16, row = Math.floor(idx / 16);
  return '<span class="spr" style="--c:' + col + ';--r:' + row + '" aria-hidden="true"></span>';
}

/* ---------- Суммы: Money.kt ---------- */
var MINUS = '\u2212';
function symbol(currency) {
  var c = String(currency || 'RUB').toUpperCase();
  return { RUB: '₽', USD: '$', EUR: '€', KZT: '₸', BYN: 'Br', UAH: '₴' }[c] || currency;
}
function group(whole) { return String(whole).replace(/\B(?=(\d{3})+(?!\d))/g, '\u00A0'); }
function fmtMoney(value, currency) {
  currency = currency || 'RUB';
  var abs = Math.abs(value);
  var whole = Math.trunc(abs);
  var cents = Math.round((abs - whole) * 100);
  if (cents >= 100) { whole += 1; cents -= 100; }
  var sign = (value < 0 && (whole !== 0 || cents !== 0)) ? MINUS : '';
  var out = sign + group(whole);
  if (cents !== 0) out += ',' + String(cents).padStart(2, '0');
  return out + ' ' + symbol(currency);
}
function fmtCompact(value, currency) {
  currency = currency || 'RUB';
  var abs = Math.abs(value);
  if (abs < 10000) return fmtMoney(value, currency);
  var sign = value < 0 ? MINUS : '';
  if (abs < 1000000) return sign + group(Math.round(abs)) + ' ' + symbol(currency);
  var m = abs / 1000000;
  var r = Math.round(m * 10) / 10;
  var num = (r % 1 === 0) ? String(r) : r.toFixed(1).replace('.', ',');
  return sign + num + ' млн ' + symbol(currency);
}
function signedAmount(amount, kind, currency) {
  var pre = kind === 'income' ? '+' : (kind === 'expense' ? MINUS : '');
  return pre + fmtMoney(amount, currency || 'RUB');
}
function signedTotal(value) { return value > 0 ? '+' + fmtMoney(value) : fmtMoney(value); }
function formatAmountInput(value) {
  return Number(value).toFixed(2).replace('.', ',');
}
function parseAmountInput(input) {
  if (input == null) return null;
  var s = String(input).replace(/\s/g, '').replace(',', '.');
  if (s === '' || !/^-?\d+(\.\d+)?$/.test(s)) return null;
  var n = Number(s);
  return isFinite(n) ? n : null;
}
/** Сумма без символа валюты — для полей с префиксом валюты. */
function fmtAmountNumber(value, currency) {
  return fmtMoney(value, currency).replace(/\s+\S+$/, '');
}
function calendarAmount(value) {
  var rounded = Math.round(value);
  var abs = Math.abs(rounded);
  if (abs < 9000) return fmtMoney(rounded);
  function compact(unit, unitName, decimals) {
    var scaled = Math.abs(rounded) / unit;
    var factor = Math.pow(10, decimals);
    scaled = Math.round(scaled * factor) / factor;
    var num = decimals > 0 ? scaled.toFixed(decimals).replace('.', ',').replace(/,0$/, '') : String(Math.round(scaled));
    var sign = rounded < 0 && scaled !== 0 ? MINUS : '';
    return sign + num + '\u200A' + unitName + '₽';
  }
  if (abs < 99950) return compact(1000, 'тыс', 1);
  if (abs < 999500) return compact(1000, 'тыс', 0);
  if (abs < 99950000) return compact(1000000, 'млн', 1);
  return compact(1000000, 'млн', 0);
}

/* ---------- Даты ---------- */
var TODAY = '2026-12-12';
var YESTERDAY = '2026-12-11';
var MONTH_FULL = ['Январь', 'Февраль', 'Март', 'Апрель', 'Май', 'Июнь', 'Июль', 'Август', 'Сентябрь', 'Октябрь', 'Ноябрь', 'Декабрь'];
var MONTH_GEN = ['января', 'февраля', 'марта', 'апреля', 'мая', 'июня', 'июля', 'августа', 'сентября', 'октября', 'ноября', 'декабря'];
var MONTH_SHORT = ['янв', 'фев', 'мар', 'апр', 'май', 'июн', 'июл', 'авг', 'сен', 'окт', 'ноя', 'дек'];
var MONTH_KEYS = ['2026-09', '2026-10', '2026-11', '2026-12', '2027-01', '2027-02', '2027-03', '2027-04'];
function pad2(n) { return (n < 10 ? '0' : '') + n; }
function parseISO(s) { var p = String(s).split('-'); return { y: +p[0], m: +p[1], d: +p[2] }; }
function isoOf(y, m, d) { return y + '-' + pad2(m) + '-' + pad2(d); }
function monthKeyOf(dateStr) { return String(dateStr).slice(0, 7); }
function monthName(key) { return MONTH_FULL[parseISO(key + '-01').m - 1]; }
function monthTitle(key) { var p = parseISO(key + '-01'); return MONTH_FULL[p.m - 1] + ' ' + p.y; }
function monthShort(key) { return MONTH_SHORT[parseISO(key + '-01').m - 1]; }
function dayTitle(dateStr) { var p = parseISO(dateStr); return p.d + ' ' + MONTH_GEN[p.m - 1]; }
function dayHeading(dateStr) {
  if (dateStr === TODAY) return 'Сегодня, ' + dayTitle(dateStr);
  if (dateStr === YESTERDAY) return 'Вчера, ' + dayTitle(dateStr);
  return dayTitle(dateStr);
}
function daysInMonth(y, m) { return new Date(Date.UTC(y, m, 0)).getUTCDate(); }
function addDays(isoStr, n) {
  var p = parseISO(isoStr);
  var dt = new Date(Date.UTC(p.y, p.m - 1, p.d + n));
  return isoOf(dt.getUTCFullYear(), dt.getUTCMonth() + 1, dt.getUTCDate());
}
function fmtDateLong(isoStr) { var p = parseISO(isoStr); return p.d + ' ' + MONTH_GEN[p.m - 1] + ' ' + p.y; }
function fmtDateShort(isoStr) { var p = parseISO(isoStr); return pad2(p.d) + '.' + pad2(p.m) + '.' + p.y; }
function weekdayMon(isoStr) { var p = parseISO(isoStr); return (new Date(Date.UTC(p.y, p.m - 1, p.d)).getUTCDay() + 6) % 7; }
function chunk(arr, n) { var out = []; for (var i = 0; i < arr.length; i += n) out.push(arr.slice(i, i + n)); return out; }

/* ---------- Категории и палитра (CategoryPalette.kt) ---------- */
var FALLBACK_PALETTE = ['#4ADE80', '#60A5FA', '#F472B6', '#FBBF24', '#A78BFA', '#22D3EE', '#FB923C', '#94A3B8'];
function fallbackColor(i) { return FALLBACK_PALETTE[((i % 8) + 8) % 8]; }

/* ---------- Данные экранов (мок-данные прототипа) ---------- */
var ACCOUNTS = [
  { id: 'a1', name: 'Карта', color: '#60A5FA', icon: 'b12', balance: 45000, currency: 'RUB', inBalance: true },
  { id: 'a2', name: 'Наличные', color: '#22D3EE', icon: 'b4', balance: 3500, currency: 'RUB', inBalance: true },
  { id: 'a3', name: 'Накопительный', color: '#4ADE80', icon: 'b2', balance: 120000, currency: 'RUB', inBalance: true },
  { id: 'a4', name: 'Вклад', color: '#A78BFA', icon: 'h8', balance: 80000, currency: 'RUB', inBalance: true },
  { id: 'a5', name: 'Брокерский', color: '#FBBF24', icon: 'b10', balance: 15000, currency: 'RUB', inBalance: true },
  { id: 'a6', name: 'Кредитка', color: '#F472B6', icon: 'b8', balance: -45000, currency: 'RUB', inBalance: true }
];
var CURRENCY_RATES = { RUB: 1, USD: 90, EUR: 100 };
var INCOMES = [
  { id: 'i1', name: 'Зарплата', color: '#22D3EE', icon: 'payments', amount: 120000 },
  { id: 'i2', name: 'Премия', color: '#60A5FA', icon: 'payments', amount: 15000 },
  { id: 'i3', name: 'Отпускные', color: '#F472B6', icon: 'flight', amount: 0 },
  { id: 'i4', name: 'Проценты', color: '#A78BFA', icon: 'percent', amount: 2500 },
  { id: 'i5', name: 'Прочие', color: '#94A3B8', icon: 'payments', amount: 0 },
  { id: 'i6', name: 'Кэшбэк', color: '#FBBF24', icon: 'percent', amount: 0 }
];
var CATEGORIES = [
  { id: 'c1', name: 'Продукты', color: '#4ADE80', icon: 'local_grocery_store', plan: 30000, fact: 21400 },
  { id: 'c2', name: 'Кафе', color: '#FB923C', icon: 'local_cafe', plan: 10000, fact: 4200 },
  { id: 'c3', name: 'Транспорт', color: '#60A5FA', icon: 'directions_bus', plan: 8000, fact: 3500 },
  { id: 'c4', name: 'Здоровье', color: '#F472B6', icon: 'medical_services', plan: 5000, fact: 1200 },
  { id: 'c5', name: 'Дом', color: '#FBBF24', icon: 'home', plan: 15000, fact: 18500 },
  { id: 'c6', name: 'Связь', color: '#22D3EE', icon: 'wifi', plan: 1500, fact: 750 },
  { id: 'c7', name: 'Спорт', color: '#A78BFA', icon: 'fitness_center', plan: 2000, fact: 0 },
  { id: 'c8', name: 'Развлечения', color: '#F472B6', icon: 'celebration', plan: 5000, fact: 2500 },
  { id: 'c9', name: 'Одежда', color: '#60A5FA', icon: 'checkroom', plan: 8000, fact: 3100 },
  { id: 'c10', name: 'Подарки', color: '#FB923C', icon: 'card_giftcard', plan: 5000, fact: 0 },
  { id: 'c11', name: 'Красота', color: '#F472B6', icon: 'spa', plan: 4000, fact: 1000 },
  { id: 'c12', name: 'Рестораны', color: '#FB923C', icon: 'restaurant', plan: 7000, fact: 3600 },
  { id: 'c13', name: 'Такси', color: '#60A5FA', icon: 'directions_bus', plan: 3000, fact: 1200 },
  { id: 'c14', name: 'ЖКХ', color: '#FBBF24', icon: 'home', plan: 6000, fact: 6000 },
  { id: 'c15', name: 'Подписки', color: '#A78BFA', icon: 'subscriptions', plan: 2000, fact: 990 },
  { id: 'c16', name: 'Зоотовары', color: '#4ADE80', icon: 'pets', plan: 3000, fact: 0 },
  { id: 'c17', name: 'Досуг', color: '#F472B6', icon: 'celebration', plan: 4000, fact: 0 },
  { id: 'c18', name: 'Путешествия', color: '#22D3EE', icon: 'flight', plan: 50000, fact: 0 },
  { id: 'c19', name: 'Образование', color: '#60A5FA', icon: 'school', plan: 0, fact: 0 },
  { id: 'c20', name: 'Авто', color: '#FBBF24', icon: 'directions_car', plan: 12000, fact: 0 },
  { id: 'c21', name: 'Хозтовары', color: '#60A5FA', icon: 'storefront', plan: 3500, fact: 0 }
];

var TX = [
  /* 12 декабря — сегодня */
  { id: 't1', date: '2026-12-12', kind: 'expense', title: 'Wifi адаптер', subtitle: 'Аксессуары', amount: 755, categoryName: 'Аксессуары', color: '#60A5FA', icon: 'wifi', tags: ['Ozon'], account: 'Карта', comment: 'Адаптер Wi-Fi для ПК' },
  { id: 't2', date: '2026-12-12', kind: 'expense', title: 'Кладовка', subtitle: '', amount: 637.43, categoryName: 'Кладовка', color: '#4ADE80', icon: 'home', tags: [], account: 'Наличные', comment: '' },
  { id: 't3', date: '2026-12-12', kind: 'expense', title: 'Отпуск', subtitle: 'Филиппины', amount: 600, categoryName: 'Филиппины', color: '#22D3EE', icon: 'flight', tags: [], account: 'Карта', comment: '' },
  { id: 't4', date: '2026-12-12', kind: 'expense', title: 'Транспорт', subtitle: 'Такси', amount: 500, categoryName: 'Такси', color: '#60A5FA', icon: 'directions_bus', tags: [], account: 'Карта', comment: '' },
  /* 11 декабря */
  { id: 't5', date: '2026-12-11', kind: 'income', title: 'Зарплатный счёт', subtitle: 'CashBack', amount: 188.3, categoryName: 'CashBack', color: '#A78BFA', icon: 'payments', tags: [], account: 'Карта', comment: '' },
  { id: 't6', date: '2026-12-11', kind: 'expense', title: 'Кофе', subtitle: 'Кафе', amount: 320, categoryName: 'Кафе', color: '#FB923C', icon: 'local_cafe', tags: ['утро'], account: 'Карта', comment: '' },
  /* 10 декабря */
  { id: 't7', date: '2026-12-10', kind: 'expense', title: 'Продукты', subtitle: '', amount: 1450, split: true, categoryName: 'Продукты', color: '#4ADE80', icon: 'local_grocery_store', tags: [], account: 'Карта', comment: '',
    parts: [
      { id: 't7a', title: 'Хлебобулочные изделия', subtitle: 'Продукты', amount: 450, categoryName: 'Продукты', color: '#4ADE80', icon: 'local_grocery_store', kind: 'expense' },
      { id: 't7b', title: 'Молочные продукты', subtitle: 'Продукты', amount: 1000, categoryName: 'Продукты', color: '#4ADE80', icon: 'local_grocery_store', kind: 'expense' }
    ] },
  { id: 't8', date: '2026-12-10', kind: 'expense', title: 'Аптека', subtitle: 'Здоровье', amount: 780, categoryName: 'Здоровье', color: '#F472B6', icon: 'medical_services', tags: [], account: 'Карта', comment: '' },
  /* 7 декабря */
  { id: 't9', date: '2026-12-07', kind: 'expense', title: 'Корпоратив НТ', subtitle: 'Картинг', amount: 8000, categoryName: 'Картинг', color: '#A78BFA', icon: 'attractions', tags: [], account: 'Карта', comment: '' },
  /* 5 декабря */
  { id: 't10', date: '2026-12-05', kind: 'expense', title: 'Отпуск', subtitle: 'Филиппины', amount: 8000, categoryName: 'Филиппины', color: '#22D3EE', icon: 'flight', tags: [], account: 'Карта', comment: '' },
  /* 4 декабря */
  { id: 't11', date: '2026-12-04', kind: 'income', title: 'Зарплата', subtitle: 'Работа', amount: 11000, categoryName: 'Работа', color: '#FBBF24', icon: 'payments', tags: [], account: 'Карта', comment: '' },
  { id: 't12', date: '2026-12-04', kind: 'expense', title: 'Wifi адаптер', subtitle: 'Телефон Москва', amount: 500, categoryName: 'Телефон Москва', color: '#60A5FA', icon: 'wifi', tags: [], account: 'Карта', comment: '' },
  /* 2 декабря */
  { id: 't13', date: '2026-12-02', kind: 'transfer', title: 'Перевод', subtitle: 'Карта → Наличные', amount: 5000, categoryName: '', color: '#94A3B8', icon: 'sync_alt', tags: [], account: 'Карта', destination: 'Наличные', comment: '' },
  /* октябрь — данные @Preview «Операции» */
  { id: 'o1', date: '2026-10-24', kind: 'expense', title: 'Кофе', subtitle: 'Кафе', amount: 320, categoryName: 'Кафе', color: '#FB923C', icon: 'local_cafe', tags: [], account: 'Карта', comment: '' },
  { id: 'o2', date: '2026-10-24', kind: 'expense', title: 'Такси', subtitle: 'Транспорт', amount: 920, categoryName: 'Транспорт', color: '#60A5FA', icon: 'directions_bus', tags: [], account: 'Карта', comment: '' },
  { id: 'o3', date: '2026-10-24', kind: 'expense', title: 'Продукты', subtitle: '', amount: 1450, split: true, categoryName: 'Продукты', color: '#4ADE80', icon: 'local_grocery_store', tags: [], account: 'Карта', comment: '',
    parts: [
      { id: 'o3a', title: 'Хлебобулочные изделия', subtitle: 'Продукты', amount: 450, categoryName: 'Продукты', color: '#4ADE80', icon: 'local_grocery_store', kind: 'expense' },
      { id: 'o3b', title: 'Молочные продукты', subtitle: 'Продукты', amount: 1000, categoryName: 'Продукты', color: '#4ADE80', icon: 'local_grocery_store', kind: 'expense' }
    ] },
  /* ноябрь */
  { id: 'n1', date: '2026-11-30', kind: 'income', title: 'Зарплата', subtitle: 'Работа', amount: 120000, categoryName: 'Работа', color: '#FBBF24', icon: 'payments', tags: [], account: 'Карта', comment: '' },
  { id: 'n2', date: '2026-11-28', kind: 'expense', title: 'Продукты', subtitle: '', amount: 3400, categoryName: 'Продукты', color: '#4ADE80', icon: 'local_grocery_store', tags: [], account: 'Карта', comment: '' },
  { id: 'n3', date: '2026-11-27', kind: 'expense', title: 'Кафе', subtitle: 'Кафе', amount: 650, categoryName: 'Кафе', color: '#FB923C', icon: 'local_cafe', tags: [], account: 'Карта', comment: '' },
  { id: 'n4', date: '2026-11-15', kind: 'transfer', title: 'Перевод', subtitle: 'Карта → Наличные', amount: 10000, categoryName: '', color: '#94A3B8', icon: 'sync_alt', tags: [], account: 'Карта', destination: 'Наличные', comment: '' },
  /* сентябрь */
  { id: 's1', date: '2026-09-01', kind: 'income', title: 'Зарплата', subtitle: 'Работа', amount: 120000, categoryName: 'Работа', color: '#FBBF24', icon: 'payments', tags: [], account: 'Карта', comment: '' },
  { id: 's2', date: '2026-09-05', kind: 'expense', title: 'Продукты', subtitle: '', amount: 12500, categoryName: 'Продукты', color: '#4ADE80', icon: 'local_grocery_store', tags: [], account: 'Карта', comment: '' }
];

/* Суммы за 6 мес сходятся с рендером 03-analytics-half: 2 823 178,19 и 1 831 769,40 */
var ANALYTICS_MONTHS = [
  { m: '2026-01', inc: 320000, exp: 250000 },
  { m: '2026-02', inc: 560000, exp: 380000 },
  { m: '2026-03', inc: 280000, exp: 210000 },
  { m: '2026-04', inc: 610000, exp: 370000 },
  { m: '2026-05', inc: 420000, exp: 300000 },
  { m: '2026-06', inc: 633178.19, exp: 321769.40 },
  { m: '2026-07', inc: 410000, exp: 290000 },
  { m: '2026-08', inc: 380000, exp: 270000 },
  { m: '2026-09', inc: 430000, exp: 300000 },
  { m: '2026-10', inc: 470000, exp: 330000 },
  { m: '2026-11', inc: 450000, exp: 310000 },
  { m: '2026-12', inc: 490000, exp: 340000 }
];
/* Структура расходов за 6 мес — из рендера 03-analytics-half */
var STRUCTURE_BASE = [
  { name: 'Спорт', color: '#4ADE80', amount: 462931, share: 25 },
  { name: 'Отпуск', color: '#60A5FA', amount: 332961.92, share: 18 },
  { name: 'Ипотека, Аренда', color: '#F472B6', amount: 234000, share: 12 },
  { name: 'Рестораны/Бары/Кофейни', color: '#FBBF24', amount: 155934.07, share: 8 },
  { name: 'Подарки', color: '#A78BFA', amount: 151568, share: 8 },
  { name: 'Пожертвование', color: '#22D3EE', amount: 141000, share: 7 },
  { name: 'Продукты', color: '#FB923C', amount: 97270.03, share: 5 },
  { name: 'Sharing', color: '#94A3B8', amount: 52353.36, share: 2 },
  { name: 'Прочие', color: '#4ADE80', amount: 52064.99, share: 2 },
  { name: 'Одежда', color: '#60A5FA', amount: 23990, share: 1 }
];
var ANALYTICS_PERIODS = [
  { key: 'quarter', label: '3 мес', months: 3 },
  { key: 'half', label: '6 мес', months: 6 },
  { key: 'nine', label: '9 мес', months: 9 },
  { key: 'year', label: 'Год', months: 12 }
];
var PLANNING = {
  budgets: [
    { id: 'b1', name: 'Продукты', color: '', plan: 30000, fact: 21400, remaining: 8600, progress: 0.7133, overspent: false },
    { id: 'b2', name: 'Кафе', color: '', plan: 8000, fact: 9200, remaining: -1200, progress: 1.15, overspent: true }
  ],
  targets: [
    { id: 'g1', name: 'Отпуск', color: '', goal: 200000, accumulated: 74000, remaining: 126000, progress: 0.37, done: false }
  ],
  debts: [
    { id: 'd1', name: 'Друг', remaining: 30000, repaid: 20000, owedToMe: true }
  ]
};

/* Бюджет: демо-месяц из макета 01-budget-deck (100 000 / 69 480 / 16 дн.). */
var BUDGET = {
  '2026-12': {
    limit: 100000,
    spent: 69480,
    left: 30520,
    percent: 69,
    daysLeft: 16,
    daily: 1908,
    totalLimits: 8,
    limits: [
      { id: 'c1', name: 'Продукты', icon: 'local_grocery_store', color: '#4ADE80', plan: 32000, fact: 24560 },
      { id: 'c2', name: 'Кафе', icon: 'local_cafe', color: '#FB923C', plan: 12000, fact: 9840 },
      { id: 'c9', name: 'Одежда', icon: 'checkroom', color: '#60A5FA', plan: 8000, fact: 8600 },
      { id: 'c5', name: 'Дом', icon: 'home', color: '#FBBF24', plan: 15000, fact: 6400 },
      { id: 'c3', name: 'Транспорт', icon: 'directions_bus', color: '#60A5FA', plan: 10000, fact: 7200 },
      { id: 'c4', name: 'Здоровье', icon: 'medical_services', color: '#F472B6', plan: 8000, fact: 5200 },
      { id: 'c6', name: 'Связь', icon: 'wifi', color: '#22D3EE', plan: 3000, fact: 1800 },
      { id: 'c8', name: 'Развлечения', icon: 'celebration', color: '#F472B6', plan: 12000, fact: 5880 }
    ],
    alerts: [
      { type: 'overspent', name: 'Одежда', amount: 600, percent: 108 },
      { type: 'near', name: 'Кафе', amount: 0, percent: 82 }
    ]
  }
};

/* ---------- Состояние прототипа ---------- */
var state = {
  themeMode: 'system',
  variant: 'content',
  screen: 'quickadd',
  tab: 'quickadd',
  settingsReturnTab: 'quickadd',
  notificationsReturnTab: 'quickadd',
  budgetMonth: '2026-12',
  qaSelectedAccount: null,
  qaSheetAccount: null,
  qaAccountEditing: false,
  qaDraft: null,
  tx: { month: '2026-12', view: 'list', filter: 'all', query: '', accountFilter: null, selectedDate: null, sheetRowId: null, dayDate: null },
  an: { period: 'half', custom: null },
  set: { appLock: true, biometric: true, autoSync: true, busy: false, lastSync: '24.10.2025 14:00', email: 'user@example.com', ops: 128, quotaUsed: 3, quotaLimit: 15 },
  form: null,
  login: { email: 'demo@procoins.ru', password: 'secret', error: 'Не удалось войти. Проверьте email и пароль.', showPwd: false, loading: false },
  lock: { entered: '', error: '', attemptsLeft: 5, unlocking: false, merging: false },
  pin: null,
  sheet: null,
  sheetOpen: false,
  dialog: null,
  menu: null,
  datePicker: null,
  snackTimer: null
};
var TABS = ['budget', 'quickadd', 'transactions', 'accounts', 'analytics', 'planning'];
var PANEL_NAV = [
  { key: 'budget', label: 'Бюджет' },
  { key: 'quickadd', label: 'Быстрый ввод (главная)' },
  { key: 'transactions', label: 'Операции' },
  { key: 'transactions-calendar', label: 'Операции · календарь' },
  { key: 'accounts', label: 'Счета (пусто)' },
  { key: 'analytics', label: 'Аналитика' },
  { key: 'planning', label: 'Планы' },
  { key: 'settings', label: 'Настройки (аватар)' },
  { key: 'notifications', label: 'Уведомления (пусто)' },
  { key: 'form', label: 'Форма операции' },
  { key: 'login', label: 'Вход' },
  { key: 'lock', label: 'Замок' },
  { key: 'pinsetup', label: 'Создание кода' },
  { key: 'account-sheet', label: 'Шторка счёта (Карта)' }
];

/* ---------- Оболочка: тема, панель, вкладки, экраны ---------- */
function applyTheme() {
  var dark = state.themeMode === 'dark';
  document.documentElement.classList.toggle('dark', dark);
  var l = $('#th-light'), d = $('#th-dark');
  if (l) l.classList.toggle('on', !dark);
  if (d) d.classList.toggle('on', dark);
}
function syncPanelActive() {
  var active = state.screen;
  if (active === 'form') active = 'form';
  else if (active === 'pinsetup') active = 'pinsetup';
  else if (active === 'login') active = 'login';
  else if (active === 'lock') active = 'lock';
  else if (active === 'transactions') active = state.tx.view === 'calendar' ? 'transactions-calendar' : 'transactions';
  else if (active === 'quickadd' && state.sheetOpen && state.sheet && state.sheet.type === 'account') active = 'account-sheet';
  $$('#panel-nav button').forEach(function (b) { b.classList.toggle('on', b.dataset.panel === active); });
  $$('#variant-row button').forEach(function (b) { b.classList.toggle('on', b.dataset.variant === state.variant); });
}
function buildPanel() {
  var nav = $('#panel-nav');
  nav.innerHTML = '';
  PANEL_NAV.forEach(function (item) {
    var b = document.createElement('button');
    b.textContent = item.label;
    b.dataset.panel = item.key;
    nav.appendChild(b);
  });
}
function showBaseScreen(name) {
  $$('.screen').forEach(function (el) { el.classList.toggle('active', el.id === 'scr-' + name); });
  state.screen = name;
  var isTab = TABS.indexOf(name) >= 0;
  $('#toolbar-zone').classList.toggle('hidden', !isTab);
  $$('#ftoolbar .tab').forEach(function (t) { t.classList.toggle('active', isTab && t.dataset.tab === state.tab); });
  syncPanelActive();
}
function goTab(tab, opts) {
  opts = opts || {};
  state.tab = tab;
  if (tab === 'transactions') {
    if (opts.view) state.tx.view = opts.view;
    if (opts.month) state.tx.month = opts.month;
    if (opts.filter) state.tx.filter = opts.filter;
    if (opts.accountFilter !== undefined) state.tx.accountFilter = opts.accountFilter;
  }
  closeSheetNow(); closeDialog(); closeMenu();
  showBaseScreen(tab);
  renderCurrent();
}
function openSettings() {
  closeSheetNow(); closeDialog(); closeMenu();
  if (TABS.indexOf(state.screen) >= 0) state.settingsReturnTab = state.screen;
  showBaseScreen('settings');
  renderSettings();
}
function closeSettings() {
  var back = state.settingsReturnTab;
  if (TABS.indexOf(back) < 0) back = 'quickadd';
  goTab(back);
}
function openNotifications() {
  closeSheetNow(); closeDialog(); closeMenu();
  if (TABS.indexOf(state.screen) >= 0) state.notificationsReturnTab = state.screen;
  showBaseScreen('notifications');
}
function closeNotifications() {
  var back = state.notificationsReturnTab;
  if (TABS.indexOf(back) < 0) back = 'quickadd';
  goTab(back);
}
function showLogin() {
  closeSheetNow(); closeDialog(); closeMenu();
  state.login = { email: 'demo@procoins.ru', password: 'secret', error: '', showPwd: false, loading: false };
  showBaseScreen('login');
  renderLogin();
}
function showLock() {
  closeSheetNow(); closeDialog(); closeMenu();
  state.lock = { entered: '', error: '', attemptsLeft: 5, unlocking: false, merging: false };
  showBaseScreen('lock');
  renderLock();
}
function openPinSetup() {
  closeSheetNow(); closeDialog(); closeMenu();
  $$('.screen').forEach(function (el) { el.classList.toggle('active', el.id === 'scr-settings' || el.id === 'scr-pinsetup'); });
  state.screen = 'pinsetup';
  $('#toolbar-zone').classList.add('hidden');
  var el = $('#scr-pinsetup');
  el.classList.remove('leaving'); el.classList.add('entering');
  state.pin = { step: 'create', entered: '', first: '', error: '', saving: false, anim: 'right' };
  renderPinSetup();
  syncPanelActive();
  setTimeout(function () { el.classList.remove('entering'); }, 260);
}
function closePinSetup() {
  var el = $('#scr-pinsetup');
  el.classList.remove('entering');
  el.classList.add('leaving');
  state.pin = null;
  state.screen = 'settings';
  $$('.screen').forEach(function (sc) {
    if (sc.id === 'scr-pinsetup') return;
    sc.classList.toggle('active', sc.id === 'scr-settings');
  });
  $('#toolbar-zone').classList.add('hidden');
  $$('#ftoolbar .tab').forEach(function (t) { t.classList.remove('active'); });
  syncPanelActive();
  renderSettings();
  setTimeout(function () { el.classList.remove('leaving', 'active'); }, 250);
}
function openForm(formState) {
  closeSheetNow(); closeDialog(); closeMenu();
  state.form = formState;
  state.screen = 'form';
  var el = $('#scr-form');
  el.classList.add('active');
  el.classList.remove('leaving');
  el.classList.add('entering');
  $('#toolbar-zone').classList.add('hidden');
  renderForm();
  syncPanelActive();
  setTimeout(function () { el.classList.remove('entering'); }, 260);
}
function closeForm() {
  var el = $('#scr-form');
  el.classList.remove('entering');
  el.classList.add('leaving');
  state.form = null;
  state.screen = state.tab;
  $('#toolbar-zone').classList.remove('hidden');
  $$('#ftoolbar .tab').forEach(function (t) { t.classList.toggle('active', t.dataset.tab === state.tab); });
  syncPanelActive();
  setTimeout(function () { el.classList.remove('leaving', 'active'); }, 250);
  renderCurrent();
}
function getPhoneScale() {
  var ph = document.getElementById('phone');
  var r = ph.getBoundingClientRect();
  return r.width / 420;
}
function fitPhone() {
  var s = Math.min(1, (window.innerHeight - 48) / 888, (window.innerWidth - 340) / 420);
  s = Math.max(0.45, s);
  document.getElementById('phone').style.setProperty('--phone-scale', s);
  document.documentElement.style.setProperty('--phone-scale', s);
}

/* ---------- Снекбар ---------- */
function showSnack(text, detail) {
  var el = $('#snackbar');
  el.textContent = text;
  el.classList.toggle('detail', !!detail);
  el.classList.add('show');
  clearTimeout(state.snackTimer);
  state.snackTimer = setTimeout(function () { el.classList.remove('show'); }, 2800);
}

/* ============================================================
   БЫСТРЫЙ ВВОД (QuickAddScreen, главная вкладка)
   Поток «Поступления → Счета → Расходы»: единая плитка 4 колонок
   (кольцо 44 → имя → значение), подсказка drag и выбранный счёт.
   ============================================================ */
function qaRingHTML(progress, fillClass) {
  var r = 20, c = 2 * Math.PI * r;
  var fill = '';
  if (progress != null && progress > 0) {
    var clamped = Math.max(0, Math.min(1, progress));
    fill = '<circle class="fill' + (fillClass ? ' ' + fillClass : '') + '" cx="22" cy="22" r="' + r
      + '" stroke-dasharray="' + c.toFixed(2) + '" stroke-dashoffset="' + (c * (1 - clamped)).toFixed(2)
      + '" transform="rotate(-90 22 22)"/>';
  }
  return '<svg class="ring" viewBox="0 0 44 44" aria-hidden="true">'
    + '<circle class="track" cx="22" cy="22" r="' + r + '" fill="none" stroke-width="4"/>'
    + fill + '</svg>';
}
function qaTileHTML(o) {
  var cls = 'qa-tile' + (o.selected ? ' sel' : '');
  var attrs = ' data-ck-id="' + esc(o.id) + '" data-ck-kind="' + o.kind + '"';
  if (o.source) attrs += ' data-ck-source="' + o.source + '" data-ck-name="' + esc(o.name) + '"';
  if (o.target) attrs += ' data-ck-target="' + o.kind + '"';
  if (o.act) attrs += ' data-act="' + o.act + '"';
  return '<div class="' + cls + '"' + attrs + ' style="--c:' + o.color + '" aria-label="' + esc(o.ariaLabel) + '">'
    + '<div class="qa-ring">' + o.ringHtml + '<div class="qa-icon" style="--c:' + o.color + '">' + o.iconHtml + '</div></div>'
    + '<div class="qa-name">' + esc(o.name) + '</div>'
    + '<div class="qa-value' + (o.valueClass ? ' ' + o.valueClass : '') + '">' + esc(o.valueText) + '</div>'
    + '<div class="qa-meta">' + esc(o.metaText || '') + '</div>'
    + '</div>';
}
function incomeTileHTML(c) {
  var color = c.color || fallbackColor(0);
  return qaTileHTML({
    id: c.id, kind: 'income', source: 'income', name: c.name,
    iconHtml: oicon(c.icon), color: color, ringHtml: qaRingHTML(null, ''),
    valueText: '+' + fmtMoney(c.amount), valueClass: 'inc',
    ariaLabel: 'Источник дохода ' + c.name + ', поступления ' + fmtMoney(c.amount)
  });
}
function accountTileHTML(a) {
  var color = a.color || fallbackColor(0);
  var selected = state.qaSelectedAccount === a.id;
  return qaTileHTML({
    id: a.id, kind: 'account', source: 'account', target: true, name: a.name,
    iconHtml: a.icon ? sprite(a.icon) : oicon('credit_card'),
    color: color, ringHtml: qaRingHTML(null, ''),
    valueText: fmtMoney(a.balance, a.currency), selected: selected,
    ariaLabel: 'Счёт ' + a.name + ', остаток ' + fmtMoney(a.balance, a.currency)
  });
}
function expenseTileHTML(cat) {
  var color = cat.color || fallbackColor(0);
  var plan = cat.plan || 0, fact = cat.fact || 0;
  var hasLimit = plan > 0;
  var overspent = hasLimit && fact > plan;
  var progress = hasLimit ? fact / plan : null;
  var valueText = overspent ? '+' + fmtMoney(fact - plan) : fmtMoney(fact);
  var metaText = hasLimit ? fmtMoney(plan) + ' / ' + Math.round(fact / plan * 100) + '%' : '';
  return qaTileHTML({
    id: cat.id, kind: 'category', target: true, act: 'qa-expense', name: cat.name,
    iconHtml: oicon(cat.icon), color: color, ringHtml: qaRingHTML(progress, overspent ? 'err' : ''),
    valueText: valueText, valueClass: overspent ? 'err' : '', metaText: metaText,
    ariaLabel: 'Статья ' + cat.name + ', потрачено ' + fmtMoney(fact)
      + (overspent ? ', перерасход ' + fmtMoney(fact - plan) : '')
      + (hasLimit ? ', бюджет ' + fmtMoney(plan) + ', выполнено ' + Math.round(fact / plan * 100) + '%' : '')
  });
}
function qaPageHTML(page, renderTile, perPage) {
  var cells = [];
  for (var i = 0; i < perPage; i++) {
    cells.push(i < page.length ? renderTile(page[i]) : '<div class="qa-tile qa-empty" aria-hidden="true"></div>');
  }
  return '<div class="qa-page"><div class="qa-grid">' + cells.join('') + '</div></div>';
}
function qaSectionHTML(key, title, items, rows, renderTile, emptyText) {
  var h = '<div class="qa-section-head"><span class="qa-section-title">' + esc(title) + '</span></div>';
  if (!items.length) return h + '<div class="qa-empty-section">' + esc(emptyText) + '</div>';
  var perPage = 4 * rows;
  var pages = chunk(items, perPage);
  h += '<div class="qa-strip" data-strip="' + key + '">';
  pages.forEach(function (page) { h += qaPageHTML(page, renderTile, perPage); });
  h += '</div>';
  if (pages.length > 1) {
    h += '<div class="qa-dots" data-dots="' + key + '">';
    pages.forEach(function (_, i) {
      h += '<i' + (i === 0 ? ' class="on"' : '') + '" data-act="qa-dot" data-kind="' + key + '" data-page="' + i + '"></i>';
    });
    h += '</div>';
  }
  return h;
}
function qaHintHTML() {
  var selected = ACCOUNTS.filter(function (a) { return a.id === state.qaSelectedAccount; })[0];
  if (!selected) return '';
  return '<div class="qa-hint"><span class="qa-hint-ic">' + icon('auto_awesome') + '</span>'
    + '<span class="qa-hint-txt">Выбран счёт „' + esc(selected.name) + '“ — нажмите статью расхода</span>'
    + '<button class="qa-cancel" data-act="qa-cancel">Отмена</button></div>';
}
function boardHTML() {
  return '<div class="qa-head"><h1 class="qa-title">Быстрый ввод</h1>'
    + '<span class="qa-month">' + esc(monthTitle(monthKeyOf(TODAY))) + '</span></div>'
    + qaSectionHTML('incomes', 'Поступления', INCOMES, 1, incomeTileHTML, 'Статей дохода пока нет.')
    + qaSectionHTML('accounts', 'Счета', ACCOUNTS, 1, accountTileHTML, 'Счётов пока нет.')
    + qaHintHTML()
    + qaSectionHTML('expenses', 'Расходы', CATEGORIES, 2, expenseTileHTML, 'Статей расходов пока нет.');
}
function bindQuickAddStrips() {
  $$('#qa-content .qa-strip').forEach(function (strip) {
    strip.addEventListener('scroll', function () {
      var page = Math.round(strip.scrollLeft / strip.clientWidth);
      var dots = $('#qa-content .qa-dots[data-dots="' + strip.dataset.strip + '"]');
      if (!dots) return;
      var kids = dots.children;
      for (var i = 0; i < kids.length; i++) kids[i].classList.toggle('on', i === page);
    }, { passive: true });
  });
}
function renderQuickAdd(preserveScroll) {
  var host = $('#qa-content');
  if (!host) return;
  var scroll = preserveScroll ? host.scrollTop : 0;
  var strips = {};
  if (preserveScroll) {
    $$('.qa-strip', host).forEach(function (s) { strips[s.dataset.strip] = s.scrollLeft; });
  }
  if (state.variant === 'empty') {
    host.innerHTML = '<div class="qa-head"><h1 class="qa-title">Быстрый ввод</h1>'
      + '<span class="qa-month">' + esc(monthTitle(monthKeyOf(TODAY))) + '</span></div>'
      + '<div class="state-block" style="min-height:360px"><div>Добавьте счёт и категории — доска быстрого ввода появится сама.</div><div class="state-hint">Счета и категории загружаются при синхронизации — проверьте её в «Настройках»</div></div>';
    host.scrollTop = 0;
    return;
  }
  if (state.variant === 'error') {
    host.innerHTML = '<div class="state-block" style="min-height:360px"><div>Нет связи с сервером. Проверьте интернет и повторите.</div><button class="btn filled" data-act="variant-retry">Повторить</button></div>';
    host.scrollTop = 0;
    return;
  }
  host.innerHTML = boardHTML();
  bindQuickAddStrips();
  if (preserveScroll) {
    $$('.qa-strip', host).forEach(function (s) { s.scrollLeft = strips[s.dataset.strip] || 0; });
  }
  host.scrollTop = scroll;
}

/* --- Перетаскивание «источник → цель» (жест) --- */
var qaDrag = { sourceEl: null, source: null, ghost: null, startX: 0, startY: 0, active: false, hoverEl: null, hoverTarget: null, hoverKind: null, valid: false };
function onQaPointerDown(e) {
  if (state.screen !== 'quickadd') return;
  if (e.button !== undefined && e.button !== 0) return;
  var item = e.target.closest ? e.target.closest('.qa-tile[data-ck-source]') : null;
  if (!item) return;
  qaDrag.sourceEl = item;
  qaDrag.source = { id: item.dataset.ckId, kind: item.dataset.ckSource, name: item.dataset.ckName };
  qaDrag.startX = e.clientX; qaDrag.startY = e.clientY;
  qaDrag.active = false;
  qaDrag.hoverEl = null; qaDrag.hoverTarget = null; qaDrag.hoverKind = null; qaDrag.valid = false;
  window.addEventListener('pointermove', onQaPointerMove);
  window.addEventListener('pointerup', onQaPointerUp);
  window.addEventListener('pointercancel', onQaPointerUp);
  e.preventDefault();
}
function startQaGhost(e) {
  var ring = qaDrag.sourceEl.querySelector('.qa-ring');
  var icon = qaDrag.sourceEl.querySelector('.qa-icon');
  var scale = getPhoneScale();
  var color = qaDrag.sourceEl.style.getPropertyValue('--c') || fallbackColor(0);
  var ghost = document.createElement('div');
  ghost.className = 'ghost';
  ghost.style.width = (44 * scale) + 'px';
  ghost.style.height = (44 * scale) + 'px';
  ghost.style.background = 'color-mix(in srgb, ' + color + ' 45%, transparent)';
  ghost.style.color = icon ? getComputedStyle(icon).color : 'var(--on-surface)';
  ghost.innerHTML = icon ? icon.innerHTML : '';
  document.body.appendChild(ghost);
  qaDrag.ghost = ghost;
  qaDrag.sourceEl.classList.add('dragging');
  qaDrag.active = true;
  if (e && e.clientX != null) {
    ghost.style.left = e.clientX + 'px';
    ghost.style.top = e.clientY + 'px';
  }
}
function onQaPointerMove(e) {
  if (!qaDrag.sourceEl) return;
  var dx = e.clientX - qaDrag.startX, dy = e.clientY - qaDrag.startY;
  if (!qaDrag.active) {
    if (Math.sqrt(dx * dx + dy * dy) < 6) return;
    startQaGhost(e);
  }
  if (qaDrag.ghost) {
    qaDrag.ghost.style.left = e.clientX + 'px';
    qaDrag.ghost.style.top = e.clientY + 'px';
  }
  var prev = qaDrag.hoverEl;
  var under = document.elementFromPoint(e.clientX, e.clientY);
  var target = under && under.closest ? under.closest('#scr-quickadd [data-ck-target]') : null;
  if (target === qaDrag.sourceEl) target = null;
  if (target !== prev) {
    if (prev) prev.classList.remove('hover-valid', 'hover-invalid');
    qaDrag.hoverEl = target;
    qaDrag.hoverTarget = null; qaDrag.hoverKind = null; qaDrag.valid = false;
    if (target) {
      var dstKind = target.dataset.ckTarget;
      var src = qaDrag.source;
      var valid = false;
      if (src.kind === 'account') {
        if (dstKind === 'category') valid = true;
        else if (dstKind === 'account' && target.dataset.ckId !== src.id) valid = true;
      } else if (src.kind === 'income') {
        valid = dstKind === 'account';
      }
      target.classList.add(valid ? 'hover-valid' : 'hover-invalid');
      qaDrag.hoverTarget = target;
      qaDrag.hoverKind = dstKind;
      qaDrag.valid = valid;
    }
  }
  e.preventDefault();
}
function onQaPointerUp(e) {
  window.removeEventListener('pointermove', onQaPointerMove);
  window.removeEventListener('pointerup', onQaPointerUp);
  window.removeEventListener('pointercancel', onQaPointerUp);
  if (!qaDrag.sourceEl) return;
  var source = qaDrag.source;
  var wasActive = qaDrag.active;
  var target = qaDrag.hoverTarget;
  var valid = qaDrag.valid;
  var hoverKind = qaDrag.hoverKind;
  if (qaDrag.ghost) qaDrag.ghost.remove();
  if (qaDrag.hoverEl) qaDrag.hoverEl.classList.remove('hover-valid', 'hover-invalid');
  qaDrag.sourceEl.classList.remove('dragging');
  qaDrag.sourceEl = null; qaDrag.source = null; qaDrag.ghost = null; qaDrag.active = false;
  qaDrag.hoverEl = null; qaDrag.hoverTarget = null; qaDrag.hoverKind = null; qaDrag.valid = false;
  if (wasActive) {
    if (valid && target) {
      if (hoverKind === 'category') {
        completeQuickAction('expense', source, { categoryId: target.dataset.ckId });
      } else if (source.kind === 'account' && hoverKind === 'account') {
        completeQuickAction('transfer', source, { destinationId: target.dataset.ckId });
      } else if (source.kind === 'income' && hoverKind === 'account') {
        completeQuickAction('income', source, { accountId: target.dataset.ckId });
      }
    }
    return;
  }
  handleQaTap(source);
}
function handleQaTap(source) {
  if (source.kind === 'income') {
    var accountId = state.qaSelectedAccount || '';
    state.qaSelectedAccount = null;
    openForm(newForm({ kind: 'income', accountId: accountId, categoryId: source.id }));
  } else if (source.kind === 'account') {
    state.qaSelectedAccount = source.id;
    renderQuickAdd(true);
    openAccountSheet(source.id);
  }
}
function tapExpenseTile(id) {
  var accountId = state.qaSelectedAccount || '';
  state.qaSelectedAccount = null;
  openForm(newForm({ kind: 'expense', accountId: accountId, categoryId: id }));
}
function completeQuickAction(kind, source, dst) {
  state.qaSelectedAccount = null;
  if (kind === 'expense') openForm(newForm({ kind: 'expense', accountId: source.id, categoryId: dst.categoryId }));
  else if (kind === 'transfer') openForm(newForm({ kind: 'transfer', accountId: source.id, destinationId: dst.destinationId }));
  else if (kind === 'income') openForm(newForm({ kind: 'income', accountId: dst.accountId, categoryId: source.id }));
}

/* ============================================================
   ОПЕРАЦИИ (TransactionsScreen): лента месяцев, поиск, фильтры,
   список по дням, календарь, шторка операции и шторка дня
   ============================================================ */
function pluralParts(n) {
  var n10 = n % 10, n100 = n % 100;
  var word = (n10 === 1 && n100 !== 11) ? 'статья' : ((n10 >= 2 && n10 <= 4 && !(n100 >= 12 && n100 <= 14)) ? 'статьи' : 'статей');
  return n + ' ' + word;
}
function pluralChecks(n) {
  var n10 = n % 10, n100 = n % 100;
  if (n10 === 1 && n100 !== 11) return n + ' чек';
  if (n10 >= 2 && n10 <= 4 && !(n100 >= 12 && n100 <= 14)) return n + ' чека';
  return n + ' чеков';
}
function kv(label, value, valueClass) {
  return '<div class="kv"><span class="k">' + label + '</span><span class="v' + (valueClass ? ' ' + valueClass : '') + '">' + value + '</span></div>';
}
function operationCount(row) { return row.split ? row.parts.length : 1; }
function txHasQuery(row, q) {
  if (!q) return true;
  var hay = [row.title, row.subtitle, row.categoryName, row.account, row.destination, row.comment]
    .concat(row.tags || [])
    .concat((row.parts || []).map(function (p) { return p.title + ' ' + p.subtitle + ' ' + p.categoryName; }))
    .join(' ').toLowerCase();
  return hay.indexOf(q) >= 0;
}
function txPasses(row) {
  if (state.tx.filter !== 'all' && row.kind !== state.tx.filter) return false;
  if (state.tx.accountFilter && row.account !== state.tx.accountFilter && row.destination !== state.tx.accountFilter) return false;
  return txHasQuery(row, state.tx.query.trim().toLowerCase());
}
function txMonthRows(monthKey) {
  return TX.filter(function (t) { return monthKeyOf(t.date) === monthKey; });
}
function txMonthsCount() {
  var n = 0;
  txMonthRows(state.tx.month).forEach(function (r) { if (txPasses(r)) n += operationCount(r); });
  return n;
}
function txGroups() {
  var rows = txMonthRows(state.tx.month).filter(txPasses);
  var byDate = {};
  rows.forEach(function (r) { (byDate[r.date] = byDate[r.date] || []).push(r); });
  return Object.keys(byDate).sort().reverse().map(function (date) {
    var list = byDate[date];
    var income = 0, expense = 0;
    list.forEach(function (r) {
      if (r.kind === 'income') income += r.amount;
      else if (r.kind === 'expense') expense += r.amount;
    });
    return { date: date, rows: list, income: income, expense: expense };
  });
}
function monthBalanceRows(monthKey) {
  var sums = {};
  txMonthRows(monthKey).forEach(function (r) {
    var d = sums[r.date] = sums[r.date] || { income: 0, expense: 0 };
    if (r.kind === 'income') d.income += r.amount;
    else if (r.kind === 'expense') d.expense += r.amount;
  });
  return sums;
}
function txRowHTML(row, readonly) {
  var color = row.color || fallbackColor(0);
  var tags = (row.tags && row.tags.length)
    ? '<div class="tx-tags">' + row.tags.map(function (t) { return '#' + esc(t); }).join(' · ') + '</div>'
    : '';
  var subtitle = row.split ? pluralParts(row.parts.length) : (row.subtitle || '');
  var amountClass = row.kind === 'income' ? ' inc' : (row.kind === 'expense' ? ' exp' : ' tr');
  return '<div class="tx-row"' + (readonly ? '' : ' data-act="tx-open" data-id="' + esc(row.id) + '"') + '>'
    + '<div class="avatar" style="--c:' + color + '">' + oicon(row.icon) + '</div>'
    + '<div class="tx-main"><div class="tx-title">' + esc(row.title || 'Операция') + '</div>'
    + (subtitle ? '<div class="tx-sub">' + esc(subtitle) + '</div>' : '')
    + tags + '</div>'
    + '<div class="tx-amount' + amountClass + '">' + esc(signedAmount(row.amount, row.kind)) + '</div>'
    + '</div>';
}
function txGroupsHTML(groups) {
  if (!groups.length) {
    return '<div class="state-block" style="min-height:340px"><div>Пока нет операций</div><div class="state-hint">Нажмите +, чтобы добавить первую операцию</div></div>';
  }
  return groups.map(function (g) {
    var net = g.income - g.expense;
    var totalCls = net > 0 ? ' pos' : '';
    var rows = g.rows.map(function (r, i) {
      return (i > 0 ? '<div class="divider"></div>' : '') + txRowHTML(r);
    }).join('');
    return '<div class="day-group">'
      + '<div class="day-head"><span class="dt">' + esc(dayHeading(g.date)) + '</span>'
      + '<span class="tot' + totalCls + '">Итого: ' + esc(signedTotal(net)) + '</span></div>'
      + '<div class="tx-card">' + rows + '</div>'
      + '</div>';
  }).join('');
}
function calendarHTML(monthKey) {
  var p = parseISO(monthKey + '-01');
  var y = p.y, m = p.m;
  var total = daysInMonth(y, m);
  var firstWd = weekdayMon(isoOf(y, m, 1));
  var sums = monthBalanceRows(monthKey);
  var cells = [];
  for (var i = 0; i < firstWd; i++) cells.push(null);
  for (var d = 1; d <= total; d++) {
    var date = isoOf(y, m, d);
    var s = sums[date] || { income: 0, expense: 0 };
    cells.push({ date: date, day: d, income: s.income, expense: s.expense });
  }
  while (cells.length % 7 !== 0) cells.push(null);
  var weeks = [];
  for (var w = 0; w < cells.length; w += 7) weeks.push(cells.slice(w, w + 7));
  var wd = ['пн', 'вт', 'ср', 'чт', 'пт', 'сб', 'вс'];
  var h = '<div class="cal" style="padding:8px 0 0">';
  h += '<div class="cal-week">' + wd.map(function (x) { return '<div class="cal-wd">' + x + '</div>'; }).join('') + '</div>';
  h += '<div class="cal-month">';
  weeks.forEach(function (week) {
    h += '<div class="cal-week-row">';
    week.forEach(function (c) {
      if (!c) { h += '<div class="cal-day blank"></div>'; return; }
      var hasAmounts = c.income > 0 || c.expense > 0;
      var cls = 'cal-day';
      if (c.date === TODAY) cls += ' today';
      if (state.tx.selectedDate === c.date) cls += ' sel';
      if (hasAmounts) {
        if (c.income > c.expense) cls += ' inc';
        else if (c.expense > c.income) cls += ' exp';
      }
      var incomeText = calendarAmount(c.income);
      var expenseText = calendarAmount(c.expense);
      var amounts;
      if (hasAmounts) {
        amounts = '<span class="amt' + (c.income > 0 ? ' inc' : ' zero') + '">' + esc(incomeText) + '</span>'
          + '<span class="amt' + (c.expense > 0 ? ' exp' : ' zero') + '">' + esc(expenseText) + '</span>';
      } else {
        amounts = '<span class="amt zero">' + esc(incomeText) + '</span>';
      }
      h += '<div class="' + cls + '" data-act="cal-day" data-date="' + c.date + '">'
        + '<span class="num">' + c.day + '</span>' + amounts + '</div>';
    });
    h += '</div>';
  });
  h += '</div></div>';
  return h;
}
function monthStripHTML() {
  var selected = state.tx.month;
  var sp = parseISO(selected + '-01');
  var idx = MONTH_KEYS.indexOf(selected);
  if (idx < 0) idx = 3;
  var items = MONTH_KEYS.map(function (key, i) {
    var p = parseISO(key + '-01');
    var on = key === selected;
    var year = (p.y !== sp.y) ? '<span class="ms-year">' + p.y + '</span>' : '';
    return '<div class="ms-item' + (on ? ' on' : '') + '" data-act="tx-month" data-month="' + key + '">'
      + '<span class="ms-name">' + MONTH_FULL[p.m - 1] + '</span>' + year + '</div>';
  }).join('');
  return '<div class="month-strip"><div class="ms-track" style="transform:translateX(' + (141 - idx * 112) + 'px)">' + items + '</div></div>';
}
function txControlsHTML() {
  var q = state.tx.query;
  var filterItems = [
    { key: 'all', label: 'Все' }, { key: 'expense', label: 'Расходы' },
    { key: 'income', label: 'Поступления' }, { key: 'transfer', label: 'Переводы' }
  ];
  var chips = filterItems.map(function (f) {
    return '<button class="chip' + (state.tx.filter === f.key ? ' sel' : '') + '" data-act="tx-filter" data-filter="' + f.key + '">' + f.label + '</button>';
  }).join('');
  var accountChip = '';
  if (state.tx.accountFilter) {
    accountChip = '<div style="margin-bottom:8px"><button class="chip sel" data-act="tx-clear-account">Счёт: ' + esc(state.tx.accountFilter) + icon('close') + '</button></div>';
  }
  return monthStripHTML()
    + '<div class="search' + (q ? ' has-value' : '') + '" id="tx-search-wrap">'
    + '<span class="lead">' + icon('search') + '</span>'
    + '<input id="tx-search" data-input="tx-search" type="text" placeholder="Поиск операций…" value="' + esc(q) + '" autocomplete="off" spellcheck="false">'
    + '<button class="clear" data-act="tx-search-clear" title="Очистить">' + icon('close') + '</button>'
    + '</div>'
    + '<div class="tx-head"><div class="chips">' + chips + '</div></div>'
    + accountChip;
}
function renderTransactions() {
  var view = state.tx.view;
  var err = state.variant === 'error';
  var btn = $('#tx-view-btn');
  btn.innerHTML = icon(view === 'calendar' ? 'list' : 'calendar_month');
  btn.title = view === 'calendar' ? 'Показать списком' : 'Показать календарь';
  btn.style.display = err ? 'none' : '';
  $('#tx-subtitle').textContent = err ? '' : (txMonthsCount() + ' за ' + monthTitle(state.tx.month).toLowerCase());
  var controls = $('#tx-controls');
  var list = $('#tx-list');
  if (err) {
    controls.innerHTML = '';
    controls.style.display = 'none';
    list.innerHTML = '<div class="state-block" style="min-height:420px"><div>Нет связи с сервером. Проверьте интернет и повторите.</div><button class="btn filled" data-act="variant-retry">Повторить</button></div>';
    return;
  }
  controls.style.display = '';
  controls.innerHTML = txControlsHTML();
  if (view === 'calendar') {
    list.innerHTML = calendarHTML(state.tx.month);
  } else {
    list.innerHTML = txGroupsHTML(txGroups());
  }
}

/* ============================================================
   АНАЛИТИКА (AnalyticsScreen)
   ============================================================ */
function analyticsBaseExpense() {
  return ANALYTICS_MONTHS[0].exp + ANALYTICS_MONTHS[1].exp + ANALYTICS_MONTHS[2].exp
    + ANALYTICS_MONTHS[3].exp + ANALYTICS_MONTHS[4].exp + ANALYTICS_MONTHS[5].exp;
}
function analyticsState() {
  var empty = state.variant === 'empty';
  var months = [];
  var from = '', to = '';
  var selectedPeriod = state.an.period;
  if (selectedPeriod) {
    var p = ANALYTICS_PERIODS.filter(function (x) { return x.key === selectedPeriod; })[0] || ANALYTICS_PERIODS[1];
    from = '2026-01-01';
    to = isoOf(2026, p.months, daysInMonth(2026, p.months));
    months = ANALYTICS_MONTHS.slice(0, p.months);
  } else if (state.an.custom) {
    from = state.an.custom.from; to = state.an.custom.to;
    var fromM = monthKeyOf(from), toM = monthKeyOf(to);
    months = ANALYTICS_MONTHS.filter(function (m) { return m.m >= fromM && m.m <= toM; });
  }
  var totalIncome = 0, totalExpense = 0;
  months.forEach(function (m) { totalIncome += m.inc; totalExpense += m.exp; });
  var scale = totalExpense / analyticsBaseExpense();
  var structure = (empty || totalExpense <= 0) ? [] : STRUCTURE_BASE.map(function (s) {
    return { name: s.name, color: s.color, amount: s.amount * scale, share: s.share };
  });
  if (empty) { months = []; totalIncome = 0; totalExpense = 0; structure = []; }
  return { months: months, from: from, to: to, totalIncome: totalIncome, totalExpense: totalExpense, structure: structure, period: selectedPeriod, custom: state.an.custom, empty: empty };
}
function renderAnalytics() {
  var host = $('#an-content');
  if (state.variant === 'error') {
    host.innerHTML = '<div class="state-block" style="min-height:420px"><div>Нет связи с сервером. Проверьте интернет и повторите.</div><button class="btn filled" data-act="variant-retry">Повторить</button></div>';
    return;
  }
  var a = analyticsState();
  var custom = !a.period;
  var rangeText = '';
  if (a.from && a.to) rangeText = fmtDateLong(a.from) + ' — ' + fmtDateLong(a.to);
  var chips = ANALYTICS_PERIODS.map(function (p) {
    return '<button class="chip' + (a.period === p.key ? ' sel' : '') + '" data-act="an-period" data-period="' + p.key + '">' + p.label + '</button>';
  }).join('');
  var periodRow = '<div class="an-period-row"><div class="chips wrap">' + chips + '</div>'
    + '<button class="icon-btn an-cal-btn' + (custom ? ' on' : '') + '" data-act="an-custom" title="Свой период">' + icon('calendar_month') + '</button></div>';
  /* График */
  var maxValue = 1;
  a.months.forEach(function (m) { maxValue = Math.max(maxValue, m.inc, m.exp); });
  var chartInner;
  if (!a.months.length) {
    chartInner = '<div class="state-block" style="padding:28px 0 16px"><div>Недостаточно данных</div></div>';
  } else {
    chartInner = '<div class="chart">' + a.months.map(function (m) {
      var hi = m.inc > 0 ? Math.max(2, Math.round(110 * Math.min(1, m.inc / maxValue))) : 0;
      var he = m.exp > 0 ? Math.max(2, Math.round(110 * Math.min(1, m.exp / maxValue))) : 0;
      return '<div class="chart-group" data-act="an-month" data-month="' + m.m + '">'
        + '<div class="chart-bars"><div class="chart-bar inc" style="height:' + hi + 'px"></div><div class="chart-bar exp" style="height:' + he + 'px"></div></div>'
        + '<div class="chart-mo">' + monthShort(m.m) + '</div></div>';
    }).join('') + '</div>';
  }
  var dynamics = '<div class="card">'
    + '<div class="legend-row"><div class="legend-item"><span class="legend-dot" style="background:var(--success)"></span>Доход</div>'
    + '<div class="legend-item"><span class="legend-dot" style="background:var(--error)"></span>Расход</div></div>'
    + chartInner + '</div>';
  var totals = '<div class="an-totals">'
    + '<div class="card"><div class="stat-lbl">Доход</div><div class="stat-val inc">' + esc(fmtMoney(a.totalIncome)) + '</div></div>'
    + '<div class="card"><div class="stat-lbl">Расход</div><div class="stat-val exp">' + esc(fmtMoney(a.totalExpense)) + '</div></div>'
    + '</div>';
  var structureRows = a.structure.map(function (s) {
    var pct = Math.max(0, Math.min(100, s.share));
    return '<div class="cat-row"><span class="cat-dot" style="background:' + s.color + '"></span>'
      + '<div class="cat-main"><div class="cat-line"><span class="cat-name">' + esc(s.name) + '</span>'
      + '<span class="cat-val">' + esc(fmtMoney(s.amount)) + ' · ' + s.share + '%</span></div>'
      + '<div class="progress"><i style="width:' + pct + '%;background:' + s.color + '"></i></div></div></div>';
  }).join('');
  var structure = '<div class="card"><div class="section-header">Структура расходов</div><div class="spacer-8"></div>'
    + (a.structure.length ? structureRows : '<div class="hint">Пока нет расходов за выбранный период</div>')
    + '</div>';
  host.innerHTML = '<div class="stack">'
    + (rangeText ? '<div class="an-range">' + esc(rangeText) + '</div>' : '')
    + periodRow + dynamics + totals + structure
    + '</div>';
}

/* ============================================================
   ПЛАНЫ (PlanningScreen)
   ============================================================ */
function renderPlanning() {
  var host = $('#pl-content');
  if (state.variant === 'error') {
    host.innerHTML = '<div class="state-block" style="min-height:420px"><div>Нет связи с сервером. Проверьте интернет и повторите.</div><button class="btn filled" data-act="variant-retry">Повторить</button></div>';
    return;
  }
  var empty = state.variant === 'empty';
  var budgets = empty ? [] : PLANNING.budgets;
  var targets = empty ? [] : PLANNING.targets;
  var debts = empty ? [] : PLANNING.debts;
  var budgetsHTML = budgets.length ? budgets.map(function (b, i) {
    var color = b.color || fallbackColor(i);
    var pct = Math.max(0, Math.min(100, Math.round(b.progress * 100)));
    var note = b.overspent
      ? '<div class="plan-note err">Перерасход ' + esc(fmtMoney(-b.remaining)) + '</div>'
      : '<div class="plan-note">Осталось ' + esc(fmtMoney(b.remaining)) + '</div>';
    return '<div class="plan-row"><div class="plan-line"><span class="cat-dot" style="background:' + color + '"></span>'
      + '<span class="plan-name">' + esc(b.name) + '</span>'
      + '<span class="plan-val">' + esc(fmtMoney(b.fact)) + ' из ' + esc(fmtMoney(b.plan)) + '</span></div>'
      + '<div class="plan-progress' + (b.overspent ? ' err' : '') + '"><i style="width:' + pct + '%"></i></div>'
      + note + '</div>';
  }).join('') : '<div class="hint">Лимиты появятся, когда у категорий расходов будет план.</div>';
  var targetsHTML = targets.length ? targets.map(function (t, i) {
    var color = t.color || fallbackColor(i);
    var pct = Math.max(0, Math.min(100, Math.round(t.progress * 100)));
    var note = t.done
      ? '<div class="plan-note ok">Цель достигнута</div>'
      : '<div class="plan-note">Осталось ' + esc(fmtMoney(t.remaining)) + '</div>';
    return '<div class="plan-row"><div class="plan-line"><span class="cat-dot" style="background:' + color + '"></span>'
      + '<span class="plan-name">' + esc(t.name) + '</span>'
      + '<span class="plan-val"' + (t.done ? ' style="color:var(--success)"' : '') + '>' + esc(fmtMoney(t.accumulated)) + ' из ' + esc(fmtMoney(t.goal)) + '</span></div>'
      + '<div class="plan-progress"><i style="width:' + pct + '%"></i></div>' + note + '</div>';
  }).join('') : '<div class="hint">Целей пока нет.</div>';
  var debtsHTML = debts.length ? debts.map(function (d) {
    return '<div class="debt-row"><div class="debt-line"><span class="debt-name">' + esc(d.name) + '</span>'
      + '<span class="debt-val">' + esc(fmtMoney(d.remaining)) + '</span></div>'
      + '<div class="debt-meta">' + (d.owedToMe ? 'Мне должны' : 'Я должен') + '</div>'
      + '<div class="debt-sub">Погашено ' + esc(fmtMoney(d.repaid)) + '</div></div>';
  }).join('') : '<div class="hint">Долгов пока нет.</div>';
  host.innerHTML = '<div class="stack">'
    + '<div class="card"><div class="section-header">Бюджеты на месяц</div><div class="spacer-8"></div>' + budgetsHTML + '</div>'
    + '<div class="card"><div class="section-header">Цели</div><div class="spacer-8"></div>' + targetsHTML + '</div>'
    + '<div class="card"><div class="section-header">Долги</div><div class="spacer-8"></div>' + debtsHTML + '</div>'
    + '</div>';
}

/* ============================================================
   БЮДЖЕТ (BudgetScreen, вкладка 1)
   Месяц-навигатор → тёмная hero-карточка → статы → алерт →
   «Лимиты категорий» (топ-3). Пустой месяц — Content с пустым состоянием.
   ============================================================ */
function shiftBudgetMonth(key, delta) {
  var p = parseISO(key + '-01');
  var dt = new Date(Date.UTC(p.y, p.m - 1 + delta, 1));
  return dt.getUTCFullYear() + '-' + pad2(dt.getUTCMonth() + 1);
}
function budgetRingHTML(percent) {
  var r = 86, c = 2 * Math.PI * r;
  var p = Math.max(0, Math.min(1, percent / 100));
  return '<svg viewBox="0 0 184 184" aria-hidden="true">'
    + '<circle class="track" cx="92" cy="92" r="' + r + '"/>'
    + '<circle class="fill" cx="92" cy="92" r="' + r + '" stroke-dasharray="' + c.toFixed(2)
    + '" stroke-dashoffset="' + (c * (1 - p)).toFixed(2) + '" transform="rotate(-90 92 92)"/>'
    + '</svg>';
}
function budgetLimitHTML(item) {
  var pct = Math.round(item.fact / item.plan * 100);
  var over = item.fact > item.plan;
  var remaining = item.plan - item.fact;
  var width = Math.max(0, Math.min(100, pct));
  return '<div class="budget-limit' + (over ? ' over' : '') + '">'
    + '<div class="budget-limit-row">'
    + '<span class="budget-limit-ic" style="--c:' + item.color + '">' + oicon(item.icon) + '</span>'
    + '<div class="budget-limit-main">'
    + '<div class="budget-limit-head">'
    + '<span class="budget-limit-name">' + esc(item.name) + '</span>'
    + '<span class="budget-limit-pct' + (over ? ' err' : '') + '">' + pct + '%</span>'
    + '</div>'
    + '<div class="progress"><i style="width:' + width + '%"></i></div>'
    + '<div class="budget-limit-foot">'
    + '<span class="left' + (over ? ' err' : '') + '">' + esc(fmtMoney(remaining)) + (over ? ' перерасход' : ' осталось') + '</span>'
    + '<span>' + esc(fmtMoney(item.plan)) + '</span>'
    + '</div>'
    + '</div>'
    + '</div>'
    + '</div>';
}
function budgetAlertHTML(alert) {
  var text = alert.type === 'overspent'
    ? '«' + alert.name + '» превысила лимит на ' + fmtMoney(alert.amount) + '. Проверьте категорию.'
    : '«' + alert.name + '» израсходовано ' + alert.percent + '% лимита. Проверьте категорию.';
  return '<div class="budget-alert">' + icon('error_outline') + '<span>' + esc(text) + '</span></div>';
}
function budgetEmptyHTML(month) {
  var p = parseISO(month + '-01');
  var gen = MONTH_GEN[p.m - 1];
  return '<div class="budget-empty">'
    + '<div class="budget-empty-ic">' + oicon('account_balance_wallet') + '</div>'
    + '<div class="budget-empty-title">Бюджет ' + esc(gen) + ' не настроен</div>'
    + '<div class="budget-empty-text">Создайте лимиты категорий — они соберутся в общий бюджет месяца.</div>'
    + '</div>';
}
function renderBudget() {
  var host = $('#bud-content');
  var month = state.budgetMonth || '2026-12';
  var data = BUDGET[month] || null;
  var nav = '<div class="budget-month-nav">'
    + '<button class="nav-btn" data-act="budget-month" data-delta="-1" title="Предыдущий месяц">' + icon('keyboard_arrow_left') + '</button>'
    + '<span class="budget-month">' + esc(monthTitle(month)) + '</span>'
    + '<button class="nav-btn" data-act="budget-month" data-delta="1" title="Следующий месяц">' + icon('keyboard_arrow_right') + '</button>'
    + '</div>';
  if (state.variant === 'error') {
    host.innerHTML = nav + '<div class="state-block" style="min-height:420px"><div>Нет связи с сервером. Проверьте интернет и повторите.</div><button class="btn filled" data-act="variant-retry">Повторить</button></div>';
    return;
  }
  if (!data || state.variant === 'empty' || !data.limits || !data.limits.length) {
    host.innerHTML = nav + budgetEmptyHTML(month);
    return;
  }
  var top = data.limits.slice().sort(function (a, b) { return b.fact - a.fact; }).slice(0, 3)
    .map(budgetLimitHTML).join('');
  var alert = data.alerts && data.alerts.length ? budgetAlertHTML(data.alerts[0]) : '';
  host.innerHTML = nav
    + '<div class="budget-hero">'
    + '<div class="budget-ring">' + budgetRingHTML(data.percent)
    + '<div class="budget-ring-center">'
    + '<span class="budget-hero-cap">Осталось</span>'
    + '<span class="budget-hero-amount">' + esc(fmtMoney(data.left)) + '</span>'
    + '<span class="budget-hero-of">из ' + esc(fmtMoney(data.limit)) + '</span>'
    + '</div></div>'
    + '<div class="budget-hero-spent"><span class="budget-hero-dot"></span><span>Потрачено ' + esc(fmtMoney(data.spent)) + '</span></div>'
    + '</div>'
    + '<div class="budget-stats">'
    + '<div class="budget-stat"><span class="lbl">На день</span><span class="val">' + esc(fmtMoney(data.daily)) + '</span></div>'
    + '<div class="budget-stat"><span class="lbl">До конца</span><span class="val">' + data.daysLeft + ' дн.</span></div>'
    + '</div>'
    + alert
    + '<div class="budget-section-head"><span class="budget-section-title">Лимиты категорий</span></div>'
    + top;
  host.scrollTop = 0;
}

/* ============================================================
   НАСТРОЙКИ (SettingsScreen)
   ============================================================ */
function switchHTML(on, act, disabled) {
  return '<div class="sw' + (on ? ' on' : '') + (disabled ? ' disabled' : '') + '" data-act="' + act + '" role="switch" aria-checked="' + (on ? 'true' : 'false') + '"></div>';
}
function renderSettings() {
  var host = $('#set-content');
  if (state.variant === 'error') {
    host.innerHTML = '<div class="state-block" style="min-height:420px"><div>Нет связи с сервером. Проверьте интернет и повторите.</div><button class="btn filled" data-act="variant-retry">Повторить</button></div>';
    return;
  }
  var s = state.set;
  var remaining = Math.max(0, s.quotaLimit - s.quotaUsed);
  var low = remaining <= 3;
  var quotaClass = low ? ' style="color:var(--error)"' : '';
  var usedText = s.quotaUsed + ' из ' + s.quotaLimit;
  var hintChecks = 'Лимит API — ' + pluralChecks(s.quotaLimit) + ' в сутки. Счётчик локальный, время берётся из ответа proverkacheka.';
  var account = '<div class="card"><div class="section-header">Аккаунт</div><div class="spacer-8"></div>'
    + kv('Email', esc(s.email)) + kv('Последняя синхронизация', esc(s.lastSync)) + kv('Активных операций', String(s.ops)) + '</div>';
  var themes = [
    { key: 'system', label: 'Как в системе' }, { key: 'light', label: 'Светлая' }, { key: 'dark', label: 'Тёмная' }
  ].map(function (t) {
    return '<button class="chip' + (state.themeMode === t.key ? ' sel' : '') + '" data-act="set-theme" data-theme="' + t.key + '">' + t.label + '</button>';
  }).join('');
  var appearance = '<div class="card"><div class="card-head">' + icon('palette') + '<span class="section-header">Оформление</span></div><div class="spacer-8"></div>'
    + '<div class="chips wrap">' + themes + '</div><div class="spacer-8"></div>'
    + '<div class="hint">«Как в системе» повторяет ночной режим Android; выбор сохраняется на устройстве и не сбрасывается при выходе из аккаунта.</div></div>';
  var receipts = '<div class="card"><div class="section-header">Проверка чеков</div><div class="spacer-8"></div>'
    + '<div class="kv"><span class="k">Использовано за сутки</span><span class="v"' + quotaClass + '>' + usedText + '</span></div>'
    + '<div class="kv"><span class="k">Осталось</span><span class="v"' + quotaClass + '>' + remaining + '</span></div>'
    + kv('Лимит обновится (МСК)', '27.10.2026 00:00')
    + kv('Последний ответ API', '26.10.2026 12:14')
    + '<div class="spacer-8"></div><div class="hint">' + hintChecks + '</div></div>';
  var security = '<div class="card"><div class="card-head">' + icon('lock') + '<span class="section-header">Безопасность</span></div><div class="spacer-8"></div>'
    + '<div class="switch-row"><div class="sw-main"><div class="sw-t">Вход по коду</div><div class="sw-s">Код из 4 цифр спрашивается при запуске и возврате в приложение</div></div>'
    + switchHTML(s.appLock, 'set-applock') + '</div>'
    + (s.appLock ? '<div class="spacer-8"></div><div class="switch-row"><div class="sw-main"><div class="sw-t">Отпечаток пальца</div><div class="sw-s">Разблокировка отпечатком вместо ввода кода</div></div>'
      + switchHTML(s.biometric, 'set-biometric') + '</div>' : '')
    + '</div>';
  var autoSync = '<div class="card"><div class="switch-row"><div class="sw-main"><div class="sw-t">Автосинхронизация</div><div class="sw-s">Каждые 6 часов при наличии сети</div></div>'
    + switchHTML(s.autoSync, 'set-autosync') + '</div><div class="spacer-8"></div>'
    + '<button class="btn filled block' + (s.busy ? ' loading' : '') + '" data-act="set-sync">' + (s.busy ? '' : icon('refresh')) + 'Синхронизировать сейчас</button></div>';
  var dataCard = '<div class="card"><div class="section-header">Данные</div><div class="spacer-8"></div>'
    + '<button class="btn outlined block" data-act="set-csv">' + icon('download') + 'Выгрузить CSV</button></div>';
  var compat = '<div class="card"><div class="card-head">' + icon('shield') + '<span class="section-header">Совместимость</span></div><div class="spacer-8"></div>'
    + '<div class="hint">Используется тот же протокол, что у официального приложения: POST procoins.ru/ru/api/android/api.php, вход user.login, синхронизация по тегу synchronization. Данные совместимы — можно пользоваться обоими приложениями.</div></div>';
  var logout = '<button class="btn outlined danger block" data-act="set-logout">' + icon('logout') + 'Выйти из аккаунта</button>';
  host.innerHTML = '<div class="stack">' + account + appearance + receipts + security + autoSync + dataCard + compat + logout + '</div>';
}
/* ============================================================
   ФОРМА ОПЕРАЦИИ (TransactionFormScreen)
   ============================================================ */
var SUBCATS = {
  c1: ['Молочные продукты', 'Хлебобулочные изделия', 'Бакалея'],
  c2: ['Кофейни', 'Рестораны'],
  c3: ['Такси', 'Проездной'],
  c21: ['Бытовая химия']
};
var TAGS = [
  { id: 'tg1', name: 'Продукты' },
  { id: 'tg2', name: 'Командировка' },
  { id: 'tg3', name: 'Ozon' },
  { id: 'tg4', name: 'утро' },
  { id: 'tg5', name: 'семья' }
];
function findAccount(id) {
  return ACCOUNTS.filter(function (a) { return a.id === id; })[0] || null;
}
function findCategory(kind, id) {
  var list = kind === 'income' ? INCOMES : CATEGORIES;
  return list.filter(function (c) { return c.id === id; })[0] || null;
}
function findLine(f, key) {
  return f.lines.filter(function (l) { return l.key === key; })[0] || null;
}
function newForm(prefill) {
  prefill = prefill || {};
  var kind = prefill.kind || 'expense';
  var firstAccount = ACCOUNTS[0] ? ACCOUNTS[0].id : '';
  var accId = kind === 'income'
    ? (prefill.destinationId || prefill.accountId || firstAccount)
    : (prefill.accountId || firstAccount);
  var catId = prefill.categoryId || '';
  if (!catId) {
    if (kind === 'expense') catId = CATEGORIES[0].id;
    else if (kind === 'income') catId = INCOMES[0].id;
  }
  var form = {
    mode: 'new', kind: kind, amount: '', currency: 'RUB',
    accountId: accId,
    categoryId: kind === 'transfer' ? '' : catId,
    destinationId: kind === 'transfer' ? (prefill.destinationId || '') : '',
    date: TODAY, description: '',
    lines: [], tags: TAGS.slice(), selectedTags: {},
    receipt: null, receiptState: 'none', receiptFailure: null, receiptRetryable: true,
    saving: false, error: null,
    rowId: null, splitId: null, partId: null, customCategory: null
  };
  if (kind !== 'transfer') {
    form.lines = [{ key: 'line-1', title: '', categoryId: '', subcategoryId: '', amount: '' }];
  }
  return form;
}
function formTotal(f) {
  if (f.lines.length) {
    var sum = 0;
    f.lines.forEach(function (l) { var v = parseAmountInput(l.amount); if (v != null) sum += v; });
    return sum;
  }
  var v = parseAmountInput(f.amount);
  return v == null ? 0 : v;
}
function selectedTagNames(f) {
  return TAGS.filter(function (t) { return f.selectedTags[t.id]; }).map(function (t) { return t.name; });
}
function formCategoryLabel(f, line) {
  var catId = line ? (line.categoryId || f.categoryId) : f.categoryId;
  var subId = line ? line.subcategoryId : '';
  var cat = findCategory(f.kind, catId);
  if (!cat) {
    if (!line && f.customCategory) return f.customCategory.name || '';
    return '';
  }
  if (subId) return cat.name + ' › ' + subId;
  return cat.name;
}
/** Статья операции: у одной позиции главнее статья строки, иначе — статья формы. */
function formOperationCategory(f) {
  if (f.kind === 'transfer') return null;
  if (f.lines.length === 1 && f.lines[0].categoryId) return findCategory(f.kind, f.lines[0].categoryId);
  return f.categoryId ? findCategory(f.kind, f.categoryId) : null;
}
function dateFieldHTML(f) {
  return '<div class="fgroup"><div class="field-label">Дата</div>'
    + '<div class="field sel" data-act="form-date-open"><span class="val">' + esc(fmtDateShort(f.date)) + '</span>'
    + '<span class="toggle-txt" data-act="form-date-toggle">' + (f.date === TODAY ? 'Вчера' : 'Сегодня') + '</span>'
    + '<span class="trail">' + icon('calendar_month') + '</span></div></div>';
}
function renderForm() {
  var f = state.form;
  if (!f) return;
  var host = $('#form-content');
  var editing = f.mode === 'edit';
  $('#form-title').textContent = editing ? (f.splitId && !f.partId ? 'Покупка' : 'Операция') : 'Новая операция';
  var actions = '';
  if (editing) {
    actions = '<button class="icon-btn" data-act="form-delete" title="Удалить" aria-label="Удалить">' + icon('delete_outline') + '</button>';
  } else if (f.kind === 'expense') {
    actions = '<button class="icon-btn" data-act="form-scan" title="Сканировать QR чека" aria-label="Сканировать QR чека">' + icon('qr_code_scanner') + '</button>';
  }
  $('#form-actions').innerHTML = actions;
  if (f.kind === 'transfer') { host.innerHTML = renderTransferFormHTML(f); return; }
  if (f.kind === 'income') { host.innerHTML = renderIncomeFormHTML(f); return; }
  host.innerHTML = renderExpenseFormHTML(f);
}
function renderExpenseFormHTML(f) {
  var acc = f.accountId ? findAccount(f.accountId) : null;
  var cat = f.categoryId ? findCategory('expense', f.categoryId) : null;
  var catName = cat ? cat.name : (f.customCategory ? f.customCategory.name : '');
  var catIcon = cat ? cat.icon : (f.customCategory ? f.customCategory.icon : 'sell');
  var kinds = [{ k: 'expense', l: 'Расход' }, { k: 'income', l: 'Доход' }, { k: 'transfer', l: 'Перевод' }];
  var h = '<div class="chips form-kinds">' + kinds.map(function (x) {
    return '<button class="chip' + (f.kind === x.k ? ' sel' : '') + '" data-act="form-kind" data-kind="' + x.k + '">' + x.l + '</button>';
  }).join('') + '</div>';
  var total = formTotal(f);
  var cur = f.currency || 'RUB';
  var currencyBtn = '<button class="tf-currency" data-act="open-menu" data-menu="form-currency" aria-label="Валюта">'
    + '<span>' + esc(symbol(cur)) + '</span><span class="chev">' + icon('arrow_drop_down') + '</span></button>';
  var rateRows = '';
  if (cur !== 'RUB') {
    var rate = CURRENCY_RATES[cur] || 1;
    rateRows = '<div class="tf-rate">Курс: 1 ' + esc(symbol(cur)) + ' = ' + esc(fmtMoney(rate)) + '</div>';
    if (total > 0) rateRows += '<div class="tf-rate">В рублях: ' + esc(fmtMoney(total * rate)) + '</div>';
  }
  var line = f.lines.length === 1 ? f.lines[0] : null;
  if (line) {
    h += '<div class="card tf-amount-card"><div class="tf-amount-label">Сумма</div>'
      + '<div class="tf-amount-row">' + currencyBtn
      + '<input id="f-amount" data-input="line-amount" data-line="' + esc(line.key) + '" inputmode="text" autocomplete="off" value="' + esc(line.amount || '') + '">'
        + '</div>'
      + rateRows + '</div>';
  } else {
    h += '<div class="card tf-amount-card"><div class="tf-amount-label">Сумма</div>'
      + '<div class="tf-amount-row">' + currencyBtn
      + '<span class="tf-amount-total tnum" data-total="1">' + esc(fmtAmountNumber(total, cur)) + '</span></div>'
      + rateRows + '</div>';
  }
  h += '<div class="tf-select" data-act="open-menu" data-menu="account">'
    + '<span class="ico">' + oicon('arrow_upward') + '</span>'
    + '<span class="main">' + (acc ? '<span class="value">' + esc(acc.name) + '</span>' : '')
    + '<span class="label">Со счёта</span></span>'
    + '<span class="chev">' + icon('keyboard_arrow_right') + '</span></div>';
  h += '<div class="tf-select" data-act="open-menu" data-menu="category">'
    + '<span class="ico">' + oicon(catIcon) + '</span>'
    + '<span class="main">' + (catName ? '<span class="value">' + esc(catName) + '</span>' : '')
    + '<span class="label">На категорию</span></span>'
    + '<span class="chev">' + icon('keyboard_arrow_right') + '</span></div>';
  h += '<div><div class="tf-field-label">Дата</div>'
    + '<div class="tf-field sel" data-act="form-date-open">'
    + '<span class="ico">' + icon('calendar_month') + '</span>'
    + '<span class="val">' + esc(fmtDateLong(f.date)) + '</span>'
    + '<span class="tf-toggle" data-act="form-date-toggle">' + (f.date === TODAY ? 'Вчера' : 'Сегодня') + '</span>'
    + '<span class="chev">' + icon('keyboard_arrow_right') + '</span></div></div>';
  if (f.mode === 'new') h += renderReceiptBlockHTML(f);
  h += renderLinesBlockHTML(f);
  var tagNames = selectedTagNames(f);
  h += '<div><div class="tf-field-label">Метки</div>'
    + '<div class="tf-field sel" data-act="open-menu" data-menu="tags">'
    + '<span class="ico">' + oicon('sell') + '</span>'
    + '<span class="val' + (tagNames.length ? '' : ' ph') + '">' + esc(tagNames.length ? tagNames.join(', ') : 'Не выбрано') + '</span>'
    + '<span class="chev">' + icon('keyboard_arrow_right') + '</span></div></div>';
  var mismatch = f.lines.length && f.receipt && Math.abs(total - f.receipt.total) > 0.01;
  h += '<div id="form-mismatch" class="err-text"' + (mismatch ? '' : ' style="display:none"') + '>Сумма строк не совпадает с итогом чека — какая-то позиция пропущена.</div>';
  if (f.error) h += '<div class="err-text">' + esc(f.error) + '</div>';
  var disabled = f.saving || f.receiptState === 'loading';
  h += '<button class="btn filled block tf-save' + (f.saving ? ' loading' : '') + '" data-act="form-save"' + (disabled ? ' disabled' : '') + '>Сохранить расход</button>';
  return h;
}
function renderReceiptBlockHTML(f) {
  var r = f.receipt;
  if (!r) return '';
  var total = r.total != null ? fmtMoney(r.total, f.currency || 'RUB') : '';
  var shop = r.shop || '';
  var datePart = r.date ? fmtDateShort(r.date) + (r.time ? ' ' + r.time : '') : '';
  var title = shop ? 'Чек «' + esc(shop) + '»' : 'Чек от ' + datePart;
  var meta = f.receiptState === 'ready'
    ? (datePart ? datePart + ' · ' : '') + 'позиций: ' + f.lines.length
    : '';
  var h = '<div class="receipt-card' + (f.receiptState === 'error' ? ' is-error' : '') + '">';
  h += '<div class="receipt-row">'
    + '<span class="receipt-ico">' + oicon('receipt') + '</span>'
    + '<span class="receipt-main"><span class="receipt-title">' + title + '</span>'
    + '<span class="receipt-meta">' + esc(meta) + '</span></span>'
    + '<span class="receipt-side">'
    + '<span class="receipt-sum">' + esc(total) + '</span>'
    + '<button class="receipt-clear" data-act="form-receipt-clear">Убрать чек</button>'
    + '</span></div>';
  if (f.receiptState === 'loading') {
    h += '<div class="receipt-loading"><span class="mini-spinner"></span><span>Ищем позиции в чеке…</span></div>';
  } else if (f.receiptState === 'error') {
    h += '<div class="receipt-fail"><span class="t">' + esc(f.receiptFailure || 'Позиции получить не удалось — введите их вручную.') + '</span>'
      + (f.receiptRetryable !== false ? '<button class="btn text tf-action" data-act="form-receipt-retry">Повторить</button>' : '')
      + '</div>';
  } else if (r.demo) {
    h += '<div class="receipt-demo">Демо-позиции: токен proverkacheka не задан (сборка без прокси).</div>';
  }
  h += '</div>';
  return h;
}
function renderLinesBlockHTML(f) {
  if (!f.lines.length) return '';
  var showAmount = f.lines.length > 1;
  var canEdit = (f.mode === 'new' || !!f.splitId) && f.kind !== 'transfer';
  var canRemove = canEdit && f.lines.length > 1;
  var h = '<div class="section-header">Позиции</div>';
  f.lines.forEach(function (line) {
    var path = formCategoryLabel(f, line);
    h += '<div class="line-block"><div class="line-actions">';
    h += '<div class="tf-select line-cat" data-act="open-menu" data-menu="line-category" data-line="' + esc(line.key) + '"><span class="main"><span class="value">' + esc(path) + '</span><span class="label">Статья</span></span><span class="chev">' + icon('keyboard_arrow_right') + '</span></div>';
    if (showAmount) {
      h += '<div class="fgroup amount-col"><div class="tf-field-label">Сумма</div><div class="tf-field"><span class="pre">' + esc(symbol(f.currency || 'RUB')) + '</span><input data-input="line-amount" data-line="' + esc(line.key) + '" inputmode="text" autocomplete="off" value="' + esc(line.amount) + '"></div></div>';
    }
    if (canRemove) {
      h += '<button class="remove-line" data-act="form-line-remove" data-line="' + esc(line.key) + '" title="Удалить">' + icon('close') + '</button>';
    }
    h += '</div>';
    h += '<div><div class="tf-field-label">Комментарий</div><div class="tf-field"><span class="ico">' + icon('notes') + '</span>'
      + '<input data-input="line-comment" data-line="' + esc(line.key) + '" type="text" autocomplete="off" placeholder="Необязательно" value="' + esc(line.title) + '"></div></div>';
    h += '</div>';
  });
  if (canEdit) {
    h += '<button class="add-line" data-act="form-add-line">' + icon('add') + 'Добавить позицию</button>';
  }
  return h;
}
function renderTransferFormHTML(f) {
  var acc = f.accountId ? findAccount(f.accountId) : null;
  var dst = f.destinationId ? findAccount(f.destinationId) : null;
  var cur = f.currency || (acc && acc.currency) || 'RUB';
  var currencyBtn = '<button class="tf-currency" data-act="open-menu" data-menu="form-currency" aria-label="Валюта">'
    + '<span>' + esc(symbol(cur)) + '</span><span class="chev">' + icon('arrow_drop_down') + '</span></button>';
  var kinds = [{ k: 'expense', l: 'Расход' }, { k: 'income', l: 'Доход' }, { k: 'transfer', l: 'Перевод' }];
  var h = '<div class="chips form-kinds">' + kinds.map(function (x) {
    return '<button class="chip' + (f.kind === x.k ? ' sel' : '') + '" data-act="form-kind" data-kind="' + x.k + '">' + x.l + '</button>';
  }).join('') + '</div>';
  var rateRows = '';
  if (cur !== 'RUB') {
    var rate = CURRENCY_RATES[cur] || 1;
    rateRows = '<div class="tf-rate">Курс: 1 ' + esc(symbol(cur)) + ' = ' + esc(fmtMoney(rate)) + '</div>';
    if (formTotal(f) > 0) rateRows += '<div class="tf-rate">В рублях: ' + esc(fmtMoney(formTotal(f) * rate)) + '</div>';
  }
  h += '<div class="card tf-amount-card"><div class="tf-amount-label">Сумма</div>'
    + '<div class="tf-amount-row">' + currencyBtn
    + '<input id="f-amount" data-input="amount" inputmode="text" autocomplete="off" value="' + esc(f.amount || '') + '">'
    + '</div>'
    + rateRows + '</div>';
  h += '<div class="tf-select" data-act="open-menu" data-menu="account">'
    + '<span class="ico">' + oicon('arrow_upward') + '</span>'
    + '<span class="main">' + (acc ? '<span class="value">' + esc(acc.name) + '</span>' : '')
    + '<span class="label">Со счёта (из)</span></span>'
    + '<span class="chev">' + icon('keyboard_arrow_right') + '</span></div>';
  h += '<div class="tf-select" data-act="open-menu" data-menu="destination">'
    + '<span class="ico">' + oicon('arrow_downward') + '</span>'
    + '<span class="main">' + (dst ? '<span class="value">' + esc(dst.name) + '</span>' : '')
    + '<span class="label">На счёт (в)</span></span>'
    + '<span class="chev">' + icon('keyboard_arrow_right') + '</span></div>';
  var tagNames = selectedTagNames(f);
  h += '<div><div class="tf-field-label">Дата</div>'
    + '<div class="tf-field sel" data-act="form-date-open">'
    + '<span class="ico">' + icon('calendar_month') + '</span>'
    + '<span class="val">' + esc(fmtDateLong(f.date)) + '</span>'
    + '<span class="tf-toggle" data-act="form-date-toggle">' + (f.date === TODAY ? 'Вчера' : 'Сегодня') + '</span>'
    + '<span class="chev">' + icon('keyboard_arrow_right') + '</span></div></div>';
  h += '<div><div class="tf-field-label">Комментарий</div>'
    + '<div class="tf-field"><span class="ico">' + icon('notes') + '</span>'
    + '<input id="f-desc" data-input="desc" type="text" autocomplete="off" placeholder="Необязательно" value="' + esc(f.description) + '"></div></div>';
  h += '<div><div class="tf-field-label">Метки</div>'
    + '<div class="tf-field sel" data-act="open-menu" data-menu="tags">'
    + '<span class="ico">' + oicon('sell') + '</span>'
    + '<span class="val' + (tagNames.length ? '' : ' ph') + '">' + esc(tagNames.length ? tagNames.join(', ') : 'Не выбрано') + '</span>'
    + '<span class="chev">' + icon('keyboard_arrow_right') + '</span></div></div>';
  h += '<div class="tf-note"><span class="ico">' + oicon('info') + '</span><span>Перевод между своими счетами не меняет общий баланс.</span></div>';
  if (f.error) h += '<div class="err-text">' + esc(f.error) + '</div>';
  var disabled = f.saving || f.receiptState === 'loading';
  h += '<button class="btn filled block tf-cta' + (f.saving ? ' loading' : '') + '" data-act="form-save"' + (disabled ? ' disabled' : '') + '>Сохранить перевод</button>';
  return h;
}
function renderIncomeFormHTML(f) {
  var acc = f.accountId ? findAccount(f.accountId) : null;
  var cat = f.categoryId ? findCategory('income', f.categoryId) : null;
  var kinds = [{ k: 'expense', l: 'Расход' }, { k: 'income', l: 'Доход' }, { k: 'transfer', l: 'Перевод' }];
  var h = '<div class="chips form-kinds">' + kinds.map(function (x) {
    return '<button class="chip' + (f.kind === x.k ? ' sel' : '') + '" data-act="form-kind" data-kind="' + x.k + '">' + x.l + '</button>';
  }).join('') + '</div>';
  var total = formTotal(f);
  var cur = f.currency || 'RUB';
  var currencyBtn = '<button class="tf-currency" data-act="open-menu" data-menu="form-currency" aria-label="Валюта">'
    + '<span>' + esc(symbol(cur)) + '</span><span class="chev">' + icon('arrow_drop_down') + '</span></button>';
  var rateRows = '';
  if (cur !== 'RUB') {
    var rate = CURRENCY_RATES[cur] || 1;
    rateRows = '<div class="tf-rate">Курс: 1 ' + esc(symbol(cur)) + ' = ' + esc(fmtMoney(rate)) + '</div>';
    if (total > 0) rateRows += '<div class="tf-rate">В рублях: ' + esc(fmtMoney(total * rate)) + '</div>';
  }
  var line = f.lines.length === 1 ? f.lines[0] : null;
  if (line) {
    h += '<div class="card tf-amount-card"><div class="tf-amount-label">Сумма</div>'
      + '<div class="tf-amount-row">' + currencyBtn
      + '<input id="f-amount" data-input="line-amount" data-line="' + esc(line.key) + '" inputmode="text" autocomplete="off" value="' + esc(line.amount || '') + '">'
        + '</div>'
      + rateRows + '</div>';
  } else if (f.lines.length > 1) {
    h += '<div class="card tf-amount-card"><div class="tf-amount-label">Сумма</div>'
      + '<div class="tf-amount-row">' + currencyBtn
      + '<span class="tf-amount-total tnum" data-total="1">' + esc(fmtAmountNumber(total, cur)) + '</span></div>'
      + rateRows + '</div>';
  } else {
    h += '<div class="card tf-amount-card"><div class="tf-amount-label">Сумма</div>'
      + '<div class="tf-amount-row">' + currencyBtn
      + '<input id="f-amount" data-input="amount" inputmode="text" autocomplete="off" value="' + esc(f.amount || '') + '"></div>'
      + rateRows + '</div>';
  }
  var catName = cat ? cat.name : '';
  var catIcon = cat ? cat.icon : 'payments';
  var accName = acc ? acc.name : '';
  h += '<div class="tf-select" data-act="open-menu" data-menu="category">'
    + '<span class="ico">' + oicon(catIcon) + '</span>'
    + '<span class="main">' + (catName ? '<span class="value">' + esc(catName) + '</span>' : '')
    + '<span class="label">С категории</span></span>'
    + '<span class="chev">' + icon('keyboard_arrow_right') + '</span></div>';
  h += '<div class="tf-select" data-act="open-menu" data-menu="account">'
    + '<span class="ico">' + oicon('arrow_downward') + '</span>'
    + '<span class="main">' + (accName ? '<span class="value">' + esc(accName) + '</span>' : '')
    + '<span class="label">На счёт</span></span>'
    + '<span class="chev">' + icon('keyboard_arrow_right') + '</span></div>';
  h += '<div><div class="tf-field-label">Дата</div>'
    + '<div class="tf-field sel" data-act="form-date-open">'
    + '<span class="ico">' + icon('calendar_month') + '</span>'
    + '<span class="val">' + esc(fmtDateLong(f.date)) + '</span>'
    + '<span class="tf-toggle" data-act="form-date-toggle">' + (f.date === TODAY ? 'Вчера' : 'Сегодня') + '</span>'
    + '<span class="chev">' + icon('keyboard_arrow_right') + '</span></div></div>';
  if (!(f.lines.length && f.splitId)) {
    h += '<div><div class="tf-field-label">Комментарий</div>'
      + '<div class="tf-field"><span class="ico">' + icon('notes') + '</span>'
      + '<input id="f-desc" data-input="desc" type="text" autocomplete="off" placeholder="Необязательно" value="' + esc(f.description) + '"></div></div>';
  }
  if (f.lines.length && f.splitId) {
    h += renderLinesBlockHTML(f);
  }
  var tagNames = selectedTagNames(f);
  h += '<div><div class="tf-field-label">Метки</div>'
    + '<div class="tf-field sel" data-act="open-menu" data-menu="tags">'
    + '<span class="ico">' + oicon('sell') + '</span>'
    + '<span class="val' + (tagNames.length ? '' : ' ph') + '">' + esc(tagNames.length ? tagNames.join(', ') : 'Не выбрано') + '</span>'
    + '<span class="chev">' + icon('keyboard_arrow_right') + '</span></div></div>';
  if (f.error) h += '<div class="err-text">' + esc(f.error) + '</div>';
  var disabled = f.saving || f.receiptState === 'loading';
  h += '<button class="btn filled block tf-save' + (f.saving ? ' loading' : '') + '" data-act="form-save"' + (disabled ? ' disabled' : '') + '>Сохранить доход</button>';
  return h;
}
function setFormKind(kind) {
  var f = state.form;
  if (!f || f.kind === kind) return;
  var total = formTotal(f);
  f.kind = kind; f.error = null;
  if (kind === 'transfer') {
    f.categoryId = ''; f.customCategory = null;
    if (!f.destinationId) f.destinationId = ACCOUNTS[1] ? ACCOUNTS[1].id : '';
    f.amount = total > 0 ? formatAmountInput(total) : '';
  } else {
    f.destinationId = '';
    var list = kind === 'income' ? INCOMES : CATEGORIES;
    var ok = list.some(function (c) { return c.id === f.categoryId; });
    if (!ok) { f.categoryId = list[0].id; f.customCategory = null; }
    f.amount = '';
    var hasAmounts = f.lines.some(function (l) { return parseAmountInput(l.amount) != null; });
    if (!f.lines.length || !hasAmounts) {
      f.lines = [{ key: 'line-1', title: '', categoryId: '', subcategoryId: '', amount: total > 0 ? formatAmountInput(total) : '' }];
    }
    f.lines = f.lines.map(function (l) { return Object.assign({}, l, { categoryId: '', subcategoryId: '' }); });
  }
  renderForm();
}
function startReceiptScan() {
  var f = state.form;
  if (!f || f.receiptState === 'loading') return;
  f.receiptState = 'loading'; f.error = null; f.receiptFailure = null; f.receiptRetryable = true;
  if (!f.receipt) {
    f.receipt = { date: TODAY, time: '14:00', total: 1357.42, shop: '', demo: false };
  }
  f.date = f.receipt.date || f.date;
  renderForm();
  setTimeout(function () {
    if (state.form !== f || f.receiptState !== 'loading') return;
    f.receipt.shop = 'Магнит';
    f.receipt.demo = true;
    f.date = f.receipt.date || f.date;
    if (!f.description) f.description = f.receipt.shop;
    f.lines = [
      { key: 'line-1', title: 'Молоко 3,2%', categoryId: 'c1', subcategoryId: 'Молочные продукты', amount: '1102,90' },
      { key: 'line-2', title: 'Салфетки', categoryId: 'c21', subcategoryId: 'Бытовая химия', amount: '254,52' }
    ];
    f.receiptState = 'ready';
    renderForm();
  }, 650);
}
function clearReceipt() {
  var f = state.form;
  if (!f) return;
  f.receipt = null; f.receiptState = 'none'; f.receiptFailure = null; f.receiptRetryable = true;
  f.error = null;
  renderForm();
}
function addFormLine() {
  var f = state.form;
  if (!f || (f.mode !== 'new' && !f.splitId)) return;
  var key = 'line-' + (Date.now() % 100000);
  f.lines.push({ key: key, title: '', categoryId: '', subcategoryId: '', amount: '' });
  f.error = null;
  renderForm();
}
function removeFormLine(key) {
  var f = state.form;
  if (!f || f.lines.length <= 1) return;
  f.lines = f.lines.filter(function (l) { return l.key !== key; });
  f.error = null;
  renderForm();
}
function formFromRow(row, parent, partId) {
  var f = newForm({ kind: row.kind || 'expense' });
  f.mode = 'edit';
  f.rowId = partId ? null : row.id;
  f.splitId = row.split ? row.id : null;
  f.partId = partId || null;
  f.amount = formatAmountInput(row.amount);
  f.date = row.date || TODAY;
  f.accountId = '';
  var acc = ACCOUNTS.filter(function (a) { return a.name === row.account; })[0];
  if (acc) f.accountId = acc.id;
  f.currency = (acc && acc.currency) || 'RUB';
  f.destinationId = '';
  if (f.kind === 'transfer') {
    var dst = ACCOUNTS.filter(function (a) { return a.name === row.destination; })[0];
    if (dst) f.destinationId = dst.id;
    f.categoryId = '';
  } else if (row.split) {
    f.categoryId = '';
    var splitList = f.kind === 'income' ? INCOMES : CATEGORIES;
    f.lines = (row.parts || []).map(function (p, i) {
      var pcat = splitList.filter(function (c) { return c.name === (p.categoryName || p.subtitle); })[0];
      if (i === 0 && pcat) f.categoryId = pcat.id;
      return { key: 'line-' + i, title: p.title || '', categoryId: pcat ? pcat.id : '', subcategoryId: '', amount: formatAmountInput(p.amount) };
    });
    f.description = '';
  } else {
    var list = f.kind === 'income' ? INCOMES : CATEGORIES;
    var catName = row.categoryName || '';
    if (!catName && row.subtitle && row.subtitle !== '2 статьи') catName = row.subtitle;
    var cat = list.filter(function (c) { return c.name === catName; })[0];
    if (cat) f.categoryId = cat.id;
    else {
      f.categoryId = '';
      f.customCategory = { name: row.categoryName || row.subtitle || row.title || '', color: row.color || '', icon: row.icon || 'receipt' };
    }
    f.description = row.subtitle ? (row.title || '') : (partId ? (row.title || '') : '');
  }
  if (f.kind === 'income' && !f.splitId) {
    f.lines = [{ key: 'line-1', title: '', categoryId: '', subcategoryId: '', amount: f.amount }];
    f.amount = '';
  }
  if (f.kind === 'expense' && !f.splitId) {
    f.lines = [{ key: 'line-1', title: '', categoryId: '', subcategoryId: '', amount: f.amount }];
    f.amount = '';
  }
  f.selectedTags = {};
  (row.tags || []).forEach(function (name) {
    var t = TAGS.filter(function (x) { return x.name === name; })[0];
    if (t) f.selectedTags[t.id] = true;
  });
  return f;
}
function applyFormEdit(f, total) {
  var desc = f.description.trim();
  var acc = f.accountId ? findAccount(f.accountId) : null;
  var cat = formOperationCategory(f);
  var custom = f.customCategory || null;
  var catName = cat ? cat.name : (custom ? custom.name : '');
  var catColor = cat ? cat.color : (custom ? custom.color : '#4ADE80');
  var catIcon = cat ? cat.icon : (custom ? custom.icon : 'receipt');
  var tagNames = selectedTagNames(f);
  if (f.partId) {
    var info = findPartRow(f.partId);
    if (!info) return;
    var p = info.part;
    p.amount = total;
    p.kind = f.kind;
    p.title = desc || catName || p.title || 'Позиция';
    p.subtitle = catName || '';
    p.categoryName = catName;
    p.color = catColor;
    p.icon = catIcon;
    info.parent.amount = info.parent.parts.reduce(function (s, x) { return s + x.amount; }, 0);
    info.parent.tags = tagNames;
    return;
  }
  if (f.splitId) {
    var row = findRow(f.splitId);
    if (!row) return;
    row.kind = f.kind;
    row.date = f.date;
    row.tags = tagNames;
    if (acc) row.account = acc.name;
    row.parts = f.lines.map(function (l, i) {
      var lineCategory = l.categoryId || f.categoryId;
      var c = lineCategory ? findCategory(f.kind, lineCategory) : null;
      var cc = l.customCategory || null;
      var cn = c ? c.name : (cc ? cc.name : '');
      return {
        id: row.id + '-p' + Date.now() + '-i' + i,
        title: l.title.trim() || cn || 'Позиция', subtitle: cn,
        amount: parseAmountInput(l.amount) || 0,
        categoryName: cn, color: c ? c.color : (cc ? cc.color : '#94A3B8'),
        icon: c ? c.icon : (cc ? cc.icon : 'receipt'), kind: f.kind
      };
    });
    row.amount = row.parts.reduce(function (s, x) { return s + x.amount; }, 0);
    var firstCat = row.parts[0];
    if (firstCat) {
      row.title = desc || firstCat.categoryName || 'Покупка';
      row.categoryName = firstCat.categoryName;
      row.color = firstCat.color;
      row.icon = firstCat.icon;
    }
    row.subtitle = '';
    return;
  }
  var target = findRow(f.rowId);
  if (!target) return;
  target.kind = f.kind;
  target.amount = total;
  target.date = f.date;
  target.tags = tagNames;
  target.comment = '';
  if (acc) target.account = acc.name;
  if (f.kind === 'transfer') {
    var dst = f.destinationId ? findAccount(f.destinationId) : null;
    target.destination = dst ? dst.name : '';
    target.title = 'Перевод';
    target.subtitle = (acc ? acc.name : '') + ' → ' + (dst ? dst.name : '');
    target.categoryName = '';
    target.color = '#94A3B8';
    target.icon = 'sync_alt';
  } else {
    target.destination = '';
    target.categoryName = catName;
    target.color = catColor;
    target.icon = catIcon;
    target.title = desc || catName || 'Операция';
    target.subtitle = desc ? catName : '';
  }
}
function applyFormNew(f, total) {
  var desc = f.description.trim();
  var acc = f.accountId ? findAccount(f.accountId) : null;
  var tagNames = selectedTagNames(f);
  var base = {
    id: 'new-' + Date.now(), date: f.date, kind: f.kind, tags: tagNames,
    account: acc ? acc.name : '', comment: '', amount: total, subtitle: ''
  };
  if (f.lines.length >= 2) {
    var parts = f.lines.map(function (l, i) {
      var c = l.categoryId ? findCategory(f.kind, l.categoryId) : null;
      var cn = c ? c.name : '';
      return {
        id: base.id + '-p' + i, title: l.title.trim() || cn || 'Позиция', subtitle: cn,
        amount: parseAmountInput(l.amount) || 0, categoryName: cn,
        color: c ? c.color : '#94A3B8', icon: c ? c.icon : 'receipt', kind: f.kind
      };
    });
    var first = parts[0];
    base.split = true;
    base.parts = parts;
    base.amount = parts.reduce(function (s, x) { return s + x.amount; }, 0);
    base.title = desc || (first ? first.categoryName : '') || 'Покупка';
    base.categoryName = first ? first.categoryName : '';
    base.color = first ? first.color : '#4ADE80';
    base.icon = first ? first.icon : 'local_grocery_store';
    TX.push(base);
  } else {
    if (f.kind === 'transfer') {
      var dst = f.destinationId ? findAccount(f.destinationId) : null;
      base.title = 'Перевод';
      base.subtitle = (acc ? acc.name : '') + ' → ' + (dst ? dst.name : '');
      base.destination = dst ? dst.name : '';
      base.categoryName = ''; base.color = '#94A3B8'; base.icon = 'sync_alt';
    } else {
      var cat = formOperationCategory(f);
      var custom = f.customCategory || null;
      var catName = cat ? cat.name : (custom ? custom.name : '');
      base.categoryName = catName;
      base.color = cat ? cat.color : (custom ? custom.color : '#4ADE80');
      base.icon = cat ? cat.icon : (custom ? custom.icon : 'receipt');
      base.title = desc || catName || 'Операция';
      base.subtitle = desc ? catName : '';
      var boardCat = CATEGORIES.filter(function (c) { return c.name === catName; })[0];
      if (boardCat && f.kind === 'expense') boardCat.fact += total;
    }
    TX.push(base);
  }
  state.tx.month = monthKeyOf(f.date);
  state.tx.view = 'list';
  state.tx.filter = 'all';
  state.tx.query = '';
  state.tx.accountFilter = null;
  state.tx.selectedDate = null;
}
function saveForm() {
  var f = state.form;
  if (!f || f.saving || f.receiptState === 'loading') return;
  var total = formTotal(f);
  var err = null;
  var cat = formOperationCategory(f);
  if (!(total > 0)) err = 'Введите сумму больше нуля';
  else if (f.description.length > 500) err = 'Комментарий слишком длинный';
  else if (f.kind === 'transfer') {
    if (!f.accountId) err = 'Выберите счёт';
    else if (!f.destinationId) err = 'Выберите, куда зачислить';
    else if (f.destinationId === f.accountId) err = 'Счёт-источник и счёт-получатель совпадают';
  } else {
    if (!f.accountId) err = 'Выберите счёт';
    else if (f.lines.length >= 2) {
      var bad = f.lines.some(function (l) { return !(parseAmountInput(l.amount) > 0); });
      if (bad) err = 'Введите сумму больше нуля';
    } else if (!cat && !f.customCategory) err = 'Выберите категорию';
  }
  if (err) { f.error = err; renderForm(); return; }
  f.error = null; f.saving = true; renderForm();
  var wasEdit = f.mode === 'edit';
  setTimeout(function () {
    if (state.form !== f) return;
    if (wasEdit) applyFormEdit(f, total); else applyFormNew(f, total);
    closeForm();
    showSnack(wasEdit ? 'Операция сохранена' : 'Операция сохранена — уйдёт на сервер при синхронизации');
  }, 420);
}

/* ============================================================
   ШТОРКИ: операция, покупка, день календаря, счёт
   ============================================================ */
function openSheet(type, payload) {
  state.sheet = Object.assign({ type: type }, payload || {});
  state.sheetOpen = true;
  renderSheet();
  $('#scrim').classList.add('open');
  $('#sheet').classList.add('open');
  syncPanelActive();
}
function closeSheetNow() {
  state.sheetOpen = false;
  state.sheet = null;
  state.tx.sheetRowId = null;
  $('#scrim').classList.remove('open');
  $('#sheet').classList.remove('open');
  closeMenu();
  syncPanelActive();
}
function findRow(id) { return TX.filter(function (r) { return r.id === id; })[0] || null; }
function findPartRow(partId) {
  for (var i = 0; i < TX.length; i++) {
    var r = TX[i];
    if (r.split) {
      for (var j = 0; j < r.parts.length; j++) {
        if (r.parts[j].id === partId) {
          var merged = Object.assign({}, r.parts[j], {
            account: r.account, date: r.date, tags: r.tags || [], comment: r.comment || ''
          });
          return { part: r.parts[j], parent: r, merged: merged };
        }
      }
    }
  }
  return null;
}
function openAccountSheet(id) {
  var acc = ACCOUNTS.filter(function (a) { return a.id === id; })[0];
  if (!acc) return;
  state.qaSheetAccount = id;
  state.qaAccountEditing = false;
  state.qaDraft = null;
  state.qaPager = 0;
  openSheet('account', { accountId: id });
  syncPanelActive();
}
function openTransactionSheet(rowId) {
  state.tx.sheetRowId = rowId;
  openSheet('transaction', { rowId: rowId });
}
function openPartSheet(partId, parentId) {
  openSheet('part', { partId: partId, parentId: parentId });
}
function openDaySheet(date) {
  state.tx.dayDate = date;
  openSheet('day', { date: date });
}
function sheetTarget() {
  var s = state.sheet;
  if (!s) return null;
  if (s.type === 'transaction') {
    var row = findRow(s.rowId);
    return row ? { row: row, parent: null, part: null } : null;
  }
  if (s.type === 'part') {
    var info = findPartRow(s.partId);
    return info ? { row: info.merged, parent: info.parent, part: info.part } : null;
  }
  return null;
}
function txSheetHTML(row) {
  var split = !!row.split;
  var kind = row.kind || 'expense';
  var amountCls = kind === 'income' ? ' inc' : (kind === 'expense' ? ' exp' : ' tr');
  var h = '<div class="sheet-title">' + esc(row.title || (split ? 'Покупка' : 'Операция')) + '</div>';
  if (!split) h += '<div class="sheet-amount' + amountCls + '">' + esc(signedAmount(row.amount, kind)) + '</div>';
  h += '<div class="spacer-8"></div><div class="divider"></div>';
  h += kv('Дата', esc(dayTitle(row.date)));
  if (split) {
    h += '<div class="spacer-8"></div><div class="hint">' + pluralParts(row.parts.length) + '</div>';
    h += row.parts.map(function (p) {
      return '<div class="part-row" data-act="sheet-part" data-id="' + esc(p.id) + '">'
        + '<div class="pmain"><div class="pt">' + esc(p.title || 'Операция') + '</div>'
        + (p.subtitle ? '<div class="ps">' + esc(p.subtitle) + '</div>' : '') + '</div>'
        + '<div class="pa">' + esc(signedAmount(p.amount, p.kind || 'expense')) + '</div></div>';
    }).join('');
    h += '<div class="spacer-8"></div><div class="divider"></div>' + kv('Итого', esc(signedAmount(row.amount, kind)));
    h += '<div class="sheet-actions"><button class="btn filled" data-act="sheet-edit">Изменить всё</button></div>';
  } else {
    if (row.categoryName) h += kv('Категория', esc(row.categoryName));
    if (row.account) h += kv('Счёт', esc(row.account));
    if (row.destination) h += kv('Счёт зачисления', esc(row.destination));
    if (row.tags && row.tags.length) {
      h += '<div class="spacer-8"></div><div class="hint">Метки</div><div class="sheet-tags">' + row.tags.map(function (t) { return '#' + esc(t); }).join(' · ') + '</div>';
    }
    if (row.comment) {
      h += '<div class="spacer-8"></div><div class="hint">Комментарий</div><div style="font-size:14px;line-height:20px;margin-top:4px">' + esc(row.comment) + '</div>';
    }
    h += '<div class="sheet-actions"><button class="btn outlined" data-act="sheet-copy">Копировать</button><button class="btn filled" data-act="sheet-edit">Изменить</button></div>';
  }
  h += '<button class="btn text danger block sheet-delete" data-act="sheet-delete">Удалить</button>';
  return h;
}
function daySheetHTML(date) {
  var rows = txMonthRows(state.tx.month).filter(function (r) { return r.date === date; });
  var income = 0, expense = 0;
  rows.forEach(function (r) { if (r.kind === 'income') income += r.amount; else if (r.kind === 'expense') expense += r.amount; });
  var net = income - expense;
  var h = '<div class="day-head" style="padding:0 0 4px"><span class="dt">' + esc(dayHeading(date)) + '</span>'
    + '<span class="tot' + (net > 0 ? ' pos' : '') + '">Итого: ' + esc(signedTotal(net)) + '</span></div>';
  if (!rows.length) {
    h += '<div class="state-block" style="padding:16px 0"><div>В этот день нет операций</div></div>';
  } else {
    h += '<div class="tx-card">' + rows.map(function (r, i) { return (i > 0 ? '<div class="divider"></div>' : '') + txRowHTML(r, true); }).join('') + '</div>';
  }
  return h;
}
function accountOps(accName) {
  var rows = txMonthRows('2026-12').filter(function (r) { return r.account === accName || r.destination === accName; });
  var byDate = {};
  rows.forEach(function (r) { (byDate[r.date] = byDate[r.date] || []).push(r); });
  return Object.keys(byDate).sort().reverse().map(function (date) {
    var list = byDate[date];
    var net = 0;
    list.forEach(function (r) {
      if (r.kind === 'income') net += r.amount;
      else if (r.kind === 'transfer') net += (r.destination === accName ? r.amount : -r.amount);
      else net -= r.amount;
    });
    return { date: date, rows: list, net: net };
  });
}
function opRowHTML(r, accName) {
  var incoming = r.kind === 'income' || (r.kind === 'transfer' && r.destination === accName);
  var amount = incoming ? r.amount : -r.amount;
  var sub = r.subtitle || r.categoryName || (r.kind === 'transfer' ? 'Перевод' : '');
  return '<div class="op-row"><div class="om"><div class="ot">' + esc(r.title || 'Операция') + '</div>'
    + (sub ? '<div class="os">' + esc(sub) + '</div>' : '') + '</div>'
    + '<div class="oa ' + (incoming ? 'inc' : 'exp') + '">' + esc(signedTotal(amount)) + '</div></div>';
}
function accountSheetHTML() {
  var acc = ACCOUNTS.filter(function (a) { return a.id === state.qaSheetAccount; })[0];
  if (!acc) return '';
  var editing = state.qaAccountEditing;
  var d = state.qaDraft;
  var color = editing && d ? d.color : acc.color;
  var iconToken = editing && d ? d.icon : acc.icon;
  var name = editing && d ? d.name : acc.name;
  var balance = editing && d ? parseAmountInput(d.balanceText) : acc.balance;
  var currency = editing && d ? d.currency : acc.currency;
  var cur = (currency || 'RUB');
  var h = '<div class="acct-head">'
    + '<div class="acct-avatar" style="--c:' + color + '">' + (iconToken ? sprite(iconToken) : oicon('credit_card')) + '</div>'
    + '<div class="acct-info"><div class="acct-name">' + esc((name || '').trim() || 'Счёт') + '</div>'
    + '<div class="acct-balance">' + esc(fmtMoney(balance == null ? acc.balance : balance, cur)) + '</div></div>'
    + (editing ? '' : '<button class="icon-btn" data-act="acct-edit" title="Изменить">' + icon('edit') + '</button>')
    + '</div>';
  if (editing && d) {
    h += '<div class="acct-sec"></div>';
    h += '<div class="fgroup"><div class="field-label">Название</div><div class="field' + (d.nameError ? ' error' : '') + '"><input data-input="acct-name" type="text" value="' + esc(d.name) + '" autocomplete="off"></div></div>';
    if (d.nameError) h += '<div class="err-text" style="margin-top:4px">Введите название счёта</div>';
    h += '<div class="spacer-8"></div>';
    var icons = ['b1', 'b2', 'b3', 'b4', 'b5', 'b6', 'b7', 'b8', 'b9', 'b10', 'b11', 'b12', 'b13', 'b14', 'b15'];
    var colorNames = ['Зелёный', 'Синий', 'Розовый', 'Жёлтый', 'Фиолетовый', 'Голубой', 'Оранжевый', 'Серый'];
    var iconPage = '<div class="icon-grid">' + icons.map(function (t) {
      return '<button class="icon-cell' + (d.icon === t ? ' on' : '') + '" data-act="acct-icon" data-token="' + t + '" title="Иконка ' + t + '">' + sprite(t) + '</button>';
    }).join('') + '</div>';
    var colorPage = '<div class="color-grid">' + FALLBACK_PALETTE.map(function (c, i) {
      return '<button class="color-cell' + (String(d.color).toUpperCase() === c.toUpperCase() ? ' on' : '') + '" data-act="acct-color" data-color="' + c + '" title="' + colorNames[i] + '"><span class="swatch" style="background:' + c + '"></span></button>';
    }).join('') + '</div>';
    h += '<div class="acct-pager" id="acct-pager"><div class="acct-page">' + iconPage + '</div><div class="acct-page">' + colorPage + '</div></div>';
    h += '<div class="ck-dots" id="acct-dots" style="margin-top:4px"><i data-act="acct-page" data-page="0"></i><i data-act="acct-page" data-page="1"></i></div>';
    h += '<div class="spacer-8"></div>';
    h += '<div class="pair">'
      + '<div class="fgroup"><div class="field-label">Валюта</div><div class="field sel" data-act="open-menu" data-menu="currency"><span class="val">' + cur + ' · ' + symbol(cur) + '</span><span class="trail">' + icon('arrow_drop_down') + '</span></div></div>'
      + '<div class="fgroup"><div class="field-label">Баланс текущего счета</div><div class="field' + (d.balanceError ? ' error' : '') + '"><span class="pre" style="font-size:14px;font-weight:400">' + symbol(cur) + ' </span><input data-input="acct-balance" inputmode="decimal" value="' + esc(d.balanceText) + '" autocomplete="off"></div></div>'
      + '</div>';
    if (d.balanceError) h += '<div class="err-text" style="margin-top:4px">Введите корректный баланс</div>';
    h += '<div class="spacer-4"></div>';
    h += '<div class="switch-row"><div class="sw-main"><div class="sw-t">Учитывать в балансе</div></div>' + switchHTML(!!d.includeInBalance, 'acct-inbalance') + '</div>';
    h += '<div class="spacer-8"></div>';
    h += '<div class="sheet-actions"><button class="btn outlined" data-act="acct-cancel">Отмена</button><button class="btn filled" data-act="acct-save">Сохранить</button></div>';
    return h;
  }
  var groups = accountOps(acc.name);
  var opsCount = 0;
  var opsHTML = '';
  groups.forEach(function (g) {
    if (opsCount >= 10) return;
    opsHTML += '<div class="op-day-row"><span class="d">' + esc(dayTitle(g.date)) + '</span><span class="s">' + esc(signedTotal(g.net)) + '</span></div>';
    g.rows.forEach(function (r) {
      if (opsCount >= 10) return;
      opsCount++;
      opsHTML += opRowHTML(r, acc.name);
    });
  });
  h += '<div class="acct-sec"></div>';
  if (!groups.length) {
    h += '<div class="state-block" style="padding:16px 0"><div>За текущий месяц операций нет.</div></div>';
  } else {
    h += opsHTML;
  }
  h += '<div class="spacer-8"></div><button class="btn text block" data-act="acct-show-all">Показать все операции</button>';
  return h;
}
function initAccountPager() {
  var pager = $('#acct-pager');
  if (!pager) return;
  var dots = $$('#acct-dots i');
  var setPage = function (page) {
    state.qaPager = page;
    dots.forEach(function (d, i) { d.classList.toggle('on', i === page); });
  };
  setPage(state.qaPager || 0);
  pager.scrollLeft = (state.qaPager || 0) * 420;
  pager.addEventListener('scroll', function () {
    var page = Math.round(pager.scrollLeft / 420);
    if (page !== state.qaPager) setPage(Math.max(0, Math.min(1, page)));
  }, { passive: true });
}
function renderSheet() {
  var s = state.sheet;
  if (!s) return;
  var body = $('#sheet-body');
  if (s.type === 'account') {
    body.innerHTML = accountSheetHTML();
    initAccountPager();
  } else if (s.type === 'transaction') {
    var row = findRow(s.rowId);
    body.innerHTML = row ? txSheetHTML(row) : '';
  } else if (s.type === 'part') {
    var t = sheetTarget();
    body.innerHTML = t ? txSheetHTML(t.row) : '';
  } else if (s.type === 'day') {
    body.innerHTML = daySheetHTML(s.date);
  }
}

/* ============================================================
   МЕНЮ (ExposedDropdownMenu)
   ============================================================ */
function openMenu(type, anchor, extra) {
  state.menu = { type: type, anchor: anchor, extra: extra || {} };
  renderMenu();
}
function closeMenu() {
  state.menu = null;
  var pop = $('#menu-pop');
  if (pop) pop.classList.add('hidden');
}
function menuItems() {
  var m = state.menu;
  if (!m) return [];
  var f = state.form;
  if (m.type === 'account') return ACCOUNTS.map(function (a) { return { label: a.name, value: a.id, selected: f && f.accountId === a.id }; });
  if (m.type === 'destination') return ACCOUNTS.map(function (a) { return { label: a.name, value: a.id, selected: f && f.destinationId === a.id }; });
  if (m.type === 'category') {
    var list = f && f.kind === 'income' ? INCOMES : CATEGORIES;
    return list.map(function (c) { return { label: c.name, value: c.id, selected: f && f.categoryId === c.id }; });
  }
  if (m.type === 'line-category') {
    var line = f ? findLine(f, m.extra.line) : null;
    if (!line) return [];
    if (f.kind === 'income') {
      return INCOMES.map(function (c) {
        return { label: c.name, value: 'cat:' + c.id, selected: (line.categoryId || f.categoryId) === c.id };
      });
    }
    var currentId = line.categoryId || f.categoryId;
    if (m.extra.browseAll) {
      var mainCat = currentId ? findCategory('expense', currentId) : null;
      var all = [{ label: mainCat ? mainCat.name : 'Назад', value: '__back__', head: true }];
      CATEGORIES.forEach(function (c) {
        all.push({ label: c.name, value: 'cat:' + c.id, selected: currentId === c.id });
      });
      return all;
    }
    var pickId = m.extra.pickCategoryId || currentId;
    var cat = pickId ? findCategory('expense', pickId) : null;
    var items = [{ label: 'Другая статья…', value: '__other__', head: true }, { sep: true }];
    if (cat) {
      items.push({ label: 'Без подкатегории', value: 'sub:', selected: !line.subcategoryId });
      (SUBCATS[pickId] || []).forEach(function (s) {
        items.push({ label: s, value: 'sub:' + s, selected: line.subcategoryId === s });
      });
    }
    return items;
  }
  if (m.type === 'currency') {
    var d = state.qaDraft || {};
    return [['RUB', 'RUB · ₽'], ['EUR', 'EUR · €'], ['USD', 'USD · $']].map(function (x) {
      return { label: x[1], value: x[0], selected: (d.currency || 'RUB') === x[0] };
    });
  }
  if (m.type === 'form-currency') {
    return [['RUB', 'Рубль'], ['USD', 'Доллар'], ['EUR', 'Евро']].map(function (x) {
      return { label: x[1], value: x[0], selected: ((f && f.currency) || 'RUB') === x[0] };
    });
  }
  if (m.type === 'tags') {
    var sel = f ? f.selectedTags : {};
    return TAGS.map(function (t) { return { label: t.name, value: t.id, selected: !!sel[t.id] }; });
  }
  return [];
}
function renderMenu() {
  var m = state.menu;
  var pop = $('#menu-pop');
  if (!m || !m.anchor) { closeMenu(); return; }
  var items = menuItems();
  pop.innerHTML = items.map(function (it) {
    if (it.sep) return '<div class="menu-sep"></div>';
    return '<div class="menu-item' + (it.head ? ' head' : '') + '" data-act="menu-pick" data-value="' + esc(it.value) + '"><span class="mtxt">' + esc(it.label) + '</span>' + (it.selected ? '<span class="chk">' + icon('check') + '</span>' : '') + '</div>';
  }).join('');
  pop.classList.remove('hidden');
  var phone = $('#phone');
  var pr = phone.getBoundingClientRect();
  var ar = m.anchor.getBoundingClientRect();
  var scale = pr.width / 420;
  var ax = (ar.left - pr.left) / scale;
  var ay = (ar.bottom - pr.top) / scale + 4;
  pop.style.minWidth = Math.max(140, ar.width / scale) + 'px';
  pop.style.left = '0px';
  pop.style.top = '0px';
  var pw = pop.getBoundingClientRect().width / scale;
  var ph = pop.getBoundingClientRect().height / scale;
  var left = Math.min(Math.max(8, ax), 420 - pw - 8);
  var top = ay;
  if (top + ph > 872) top = Math.max(56, (ar.top - pr.top) / scale - ph - 4);
  pop.style.left = left + 'px';
  pop.style.top = top + 'px';
}
function menuPick(value) {
  var m = state.menu;
  if (!m) return;
  var f = state.form;
  if (m.type === 'account') { f.accountId = value; closeMenu(); renderForm(); }
  else if (m.type === 'destination') { f.destinationId = value; closeMenu(); renderForm(); }
  else if (m.type === 'category') { f.categoryId = value; f.customCategory = null; closeMenu(); renderForm(); }
  else if (m.type === 'currency') { state.qaDraft.currency = value; closeMenu(); renderSheet(); }
  else if (m.type === 'form-currency') { f.currency = value; closeMenu(); renderForm(); }
  else if (m.type === 'line-category') {
    var line = findLine(f, m.extra.line);
    if (!line) { closeMenu(); return; }
    if (value === '__other__') { m.extra.browseAll = true; renderMenu(); return; }
    if (value === '__back__') { m.extra.browseAll = false; m.extra.pickCategoryId = null; renderMenu(); return; }
    if (value.indexOf('sub:') === 0) {
      var pickId = m.extra.pickCategoryId || line.categoryId || f.categoryId;
      line.categoryId = pickId === f.categoryId ? '' : pickId;
      line.subcategoryId = value.slice(4);
      closeMenu(); renderForm();
    } else if (value.indexOf('cat:') === 0) {
      var cid = value.slice(4);
      if (f.kind !== 'income' && (SUBCATS[cid] || []).length > 0) {
        m.extra.pickCategoryId = cid;
        m.extra.browseAll = false;
        renderMenu();
      } else {
        line.categoryId = cid === f.categoryId ? '' : cid;
        line.subcategoryId = '';
        closeMenu(); renderForm();
      }
    }
  } else if (m.type === 'tags') {
    if (f.selectedTags[value]) delete f.selectedTags[value]; else f.selectedTags[value] = true;
    renderMenu();
    var tagField = document.querySelector('.tf-field[data-menu="tags"] .val');
    if (tagField) {
      var names = selectedTagNames(f);
      tagField.textContent = names.length ? names.join(', ') : 'Не выбрано';
      tagField.classList.toggle('ph', !names.length);
    }
  }
}

/* ============================================================
   ДИАЛОГИ (M3 AlertDialog): подтверждение, дата, период, Google,
   биометрия
   ============================================================ */
function openConfirm(opts) {
  state.dialog = {
    type: 'confirm',
    title: opts.title || '',
    text: opts.text || '',
    confirmLabel: opts.confirmLabel || 'ОК',
    cancelLabel: opts.cancelLabel || 'Отмена',
    destructive: !!opts.destructive,
    onConfirm: opts.onConfirm || null
  };
  renderDialog();
}
function openDialog(d) { state.dialog = d; renderDialog(); }
function closeDialog() {
  state.dialog = null;
  var scrim = $('#dialog-scrim');
  if (scrim) scrim.classList.remove('open');
  var box = $('#dialog-box');
  if (box) box.innerHTML = '';
}
function shiftMonthKey(key, delta) {
  var p = parseISO(key + '-01');
  var total = p.y * 12 + (p.m - 1) + delta;
  var y = Math.floor(total / 12);
  var m = (total % 12 + 12) % 12 + 1;
  return y + '-' + pad2(m);
}
function renderDatePicker(d) {
  var p = parseISO(d.month + '-01');
  var y = p.y, m = p.m;
  var total = daysInMonth(y, m);
  var firstWd = weekdayMon(isoOf(y, m, 1));
  var cells = [];
  for (var i = 0; i < firstWd; i++) cells.push(null);
  for (var day = 1; day <= total; day++) cells.push({ day: day, date: isoOf(y, m, day) });
  while (cells.length % 7 !== 0) cells.push(null);
  var wd = ['пн', 'вт', 'ср', 'чт', 'пт', 'сб', 'вс'];
  var h = '<div class="cal-head"><button class="icon-btn" data-act="dp-prev" title="Предыдущий месяц">' + icon('keyboard_arrow_left') + '</button>'
    + '<span class="mt">' + MONTH_FULL[m - 1] + ' ' + y + '</span>'
    + '<button class="icon-btn" data-act="dp-next" title="Следующий месяц">' + icon('keyboard_arrow_right') + '</button></div>';
  h += '<div class="cal-week">' + wd.map(function (x) { return '<div class="cal-wd">' + x + '</div>'; }).join('') + '</div>';
  h += '<div class="cal-grid">' + cells.map(function (c) {
    if (!c) return '<span></span>';
    var cls = 'cd';
    if (c.date === d.value) cls += ' on';
    if (c.date === TODAY) cls += ' today';
    return '<button class="' + cls + '" data-act="dp-pick" data-date="' + c.date + '">' + c.day + '</button>';
  }).join('') + '</div>';
  h += '<div class="d-actions" style="margin-top:12px"><button class="btn dlg" data-act="dialog-cancel">Отмена</button></div>';
  return h;
}
function renderRangeDialog(d) {
  return '<div class="d-title">Свой период</div>'
    + '<div class="d-text">Выберите начало и конец периода. По умолчанию — текущий диапазон аналитики.</div>'
    + '<div class="fgroup"><div class="field-label">Начало</div><div class="field"><input type="date" data-input="range-from" value="' + esc(d.from) + '"></div></div>'
    + '<div class="spacer-8"></div>'
    + '<div class="fgroup"><div class="field-label">Конец</div><div class="field"><input type="date" data-input="range-to" value="' + esc(d.to) + '"></div></div>'
    + '<div class="d-actions" style="margin-top:16px"><button class="btn dlg" data-act="dialog-cancel">Отмена</button><button class="btn dlg" data-act="range-apply">Готово</button></div>';
}
function renderDialog() {
  var d = state.dialog;
  var scrim = $('#dialog-scrim');
  var box = $('#dialog-box');
  if (!d) { closeDialog(); return; }
  var html = '';
  box.className = 'dialog';
  if (d.type === 'confirm') {
    html = '<div class="d-title">' + esc(d.title) + '</div><div class="d-text">' + esc(d.text) + '</div>'
      + '<div class="d-actions"><button class="btn dlg" data-act="dialog-cancel">' + esc(d.cancelLabel) + '</button>'
      + '<button class="btn dlg' + (d.destructive ? ' err' : '') + '" data-act="dialog-confirm">' + esc(d.confirmLabel) + '</button></div>';
  } else if (d.type === 'biometric') {
    html = '<div class="d-title">Подключить отпечаток?</div><div class="d-text">Входите в приложение без ввода кода</div>'
      + '<div class="d-actions"><button class="btn dlg" data-act="dialog-cancel">Не сейчас</button><button class="btn dlg" data-act="dialog-confirm">Подключить</button></div>';
  } else if (d.type === 'google') {
    html = '<div class="d-title">Аккаунты Google</div><div style="display:flex;flex-direction:column;gap:2px;margin:0 0 8px -8px">'
      + ['anton@gmail.com', 'a.ivanov@yandex.ru'].map(function (a) {
        return '<button class="btn text" style="width:100%;justify-content:flex-start;text-transform:none;font-size:14px;font-weight:400;letter-spacing:0" data-act="google-pick" data-account="' + esc(a) + '">' + esc(a) + '</button>';
      }).join('') + '</div><div class="d-actions"><button class="btn dlg" data-act="dialog-cancel">Отмена</button></div>';
  } else if (d.type === 'date') {
    box.className = 'dialog cal';
    html = renderDatePicker(d);
  } else if (d.type === 'range') {
    html = renderRangeDialog(d);
  }
  box.innerHTML = html;
  scrim.classList.add('open');
}
/* ============================================================
   ВХОД (LoginScreen)
   ============================================================ */
function renderLogin() {
  var l = state.login;
  var host = $('#login-content');
  var can = l.email.trim() !== '' && l.password !== '';
  var h = '<div class="login-sub">Новый клиент с той же синхронизацией</div>';
  h += '<div class="fgroup"><div class="field-label">Email</div><div class="field"><input id="login-email" data-input="login-email" type="email" autocomplete="off" spellcheck="false" value="' + esc(l.email) + '"></div></div>';
  h += '<div class="fgroup"><div class="field-label">Пароль</div><div class="field"><input id="login-pwd" data-input="login-pwd" type="' + (l.showPwd ? 'text' : 'password') + '" autocomplete="off" value="' + esc(l.password) + '">'
    + '<button class="field-ico-btn" data-act="login-pwd-toggle" title="Показать пароль">' + icon(l.showPwd ? 'visibility_off' : 'visibility') + '</button></div></div>';
  if (l.error) h += '<div class="err-text" id="login-err">' + esc(l.error) + '</div>';
  h += '<button class="btn filled block' + (l.loading ? ' loading' : '') + '" data-act="login-submit"' + ((!can || l.loading) ? ' disabled' : '') + '>Войти</button>';
  h += '<div class="or-row"><div class="divider"></div><span>или</span><div class="divider"></div></div>';
  h += '<button class="btn outlined block" data-act="login-google">Подставить аккаунт Google</button>';
  h += '<div class="spacer-8"></div><div class="login-disclaimer">Вход выполняется в аккаунт procoins.ru. Кнопка Google только подставляет адрес почты — пароль от аккаунта ProCoins всё равно нужен.</div>';
  host.innerHTML = h;
}
function syncLoginSubmit() {
  var l = state.login;
  var btn = $('[data-act="login-submit"]');
  if (btn) btn.disabled = !(l.email.trim() !== '' && l.password !== '') || l.loading;
}
function submitLogin() {
  var l = state.login;
  if (l.loading || state.screen !== 'login') return;
  if (l.email.trim() === '' || l.password === '') {
    l.error = 'Введите email и пароль';
    renderLogin();
    return;
  }
  l.error = ''; l.loading = true;
  var btn = $('[data-act="login-submit"]');
  var err = $('#login-err');
  if (err) err.remove();
  if (btn) { btn.classList.add('loading'); btn.disabled = true; }
  setTimeout(function () {
    l.loading = false;
    if (state.screen !== 'login') return;
    if (state.set.appLock) showLock(); else { state.tab = 'quickadd'; goTab('quickadd'); }
  }, 700);
}

/* ============================================================
   ЗАМОК (AppLockScreen): код 1234; отпечаток; «Забыли код?»
   ============================================================ */
function renderLock() {
  var l = state.lock;
  var dots = '';
  for (var i = 0; i < 4; i++) {
    dots += '<span class="d' + (i < l.entered.length ? ' filled' : '') + (l.unlocking ? ' bio' : '') + '" style="--i:' + i + '"></span>';
  }
  var keypad = '<div class="keypad' + (l.unlocking ? ' disabled' : '') + '">';
  ['1', '2', '3', '4', '5', '6', '7', '8', '9'].forEach(function (d) {
    keypad += '<button class="key" data-act="lock-digit" data-digit="' + d + '">' + d + '</button>';
  });
  keypad += '<button class="key bio" data-act="lock-bio" title="Разблокировать отпечатком">' + icon('fingerprint') + '</button>';
  keypad += '<button class="key" data-act="lock-digit" data-digit="0">0</button>';
  keypad += '<button class="key flat" data-act="lock-backspace" title="Удалить цифру">' + icon('backspace') + '</button>';
  keypad += '</div>';
  $('#lock-content').innerHTML = '<div class="pin-col">'
    + '<div class="pin-hero">' + icon('lock') + '</div>'
    + '<div class="pin-title">Введите код</div>'
    + '<div class="pin-sub">Данные на этом устройстве защищены</div>'
    + '<div class="pin-dots">' + dots + '<span class="pin-spinner"></span></div>'
    + '<div class="pin-err">' + esc(l.error) + '</div>'
    + keypad
    + '<div class="pin-footer"><button class="btn text" data-act="lock-forgot">Забыли код?</button></div>'
    + '</div>';
}
function lockDigit(d) {
  var l = state.lock;
  if (l.unlocking || state.screen !== 'lock') return;
  if (l.entered.length >= 4) return;
  l.entered += d;
  if (l.entered.length === 4) {
    if (l.entered === '1234') { startUnlock(); return; }
    l.attemptsLeft = Math.max(0, l.attemptsLeft - 1);
    l.error = 'Неверный код. Осталось попыток: ' + l.attemptsLeft;
    l.entered = '';
    renderLock();
    return;
  }
  renderLock();
}
function lockBackspace() {
  var l = state.lock;
  if (l.unlocking || state.screen !== 'lock') return;
  if (l.entered.length) { l.entered = l.entered.slice(0, -1); renderLock(); }
}
function startUnlock() {
  var l = state.lock;
  if (l.unlocking || state.screen !== 'lock') return;
  l.unlocking = true; l.error = '';
  renderLock();
  setTimeout(function () {
    var dots = $('#lock-content .pin-dots');
    if (dots) dots.classList.add('merging');
  }, 80);
  setTimeout(function () {
    if (state.screen !== 'lock') return;
    state.lock = { entered: '', error: '', attemptsLeft: 5, unlocking: false, merging: false };
    state.tab = 'quickadd';
    goTab('quickadd');
  }, 1050);
}

/* ============================================================
   СОЗДАНИЕ КОДА (PinSetupScreen): создать → повторить → отпечаток
   ============================================================ */
function renderPinSetup() {
  var p = state.pin;
  if (!p) return;
  var host = $('#pinsetup-content');
  var creating = p.step === 'create';
  var confirming = p.step === 'confirm';
  var saving = p.step === 'saving';
  var title = creating ? 'Создайте код' : 'Повторите код';
  var sub = creating ? '4 цифры. Код хранится только на этом устройстве — на сервере его нет.' : 'Введите тот же код ещё раз, чтобы не ошибиться';
  var dots = '';
  for (var i = 0; i < 4; i++) dots += '<span class="d' + (i < p.entered.length ? ' filled' : '') + '" style="--i:' + i + '"></span>';
  var keypad = '<div class="keypad' + (saving ? ' disabled' : '') + '">';
  ['1', '2', '3', '4', '5', '6', '7', '8', '9'].forEach(function (d) {
    keypad += '<button class="key" data-act="pinsetup-digit" data-digit="' + d + '">' + d + '</button>';
  });
  keypad += '<span style="width:64px;height:64px"></span>';
  keypad += '<button class="key" data-act="pinsetup-digit" data-digit="0">0</button>';
  keypad += '<button class="key flat" data-act="pinsetup-backspace" title="Удалить цифру">' + icon('backspace') + '</button>';
  keypad += '</div>';
  var footer = '';
  if (saving) footer = '<div class="pin-saving"><span class="mini-spinner"></span><span class="cap">Сохраняем код…</span></div>';
  else if (confirming) footer = '<button class="btn text" data-act="pinsetup-edit">Изменить код</button>';
  host.innerHTML = '<div class="pin-col ' + (p.anim === 'left' ? 'step-left' : 'step-right') + '">'
    + '<div class="pin-hero">' + icon('lock') + '</div>'
    + '<div class="pin-title">' + title + '</div>'
    + '<div class="pin-sub">' + sub + '</div>'
    + '<div class="pin-dots">' + dots + '<span class="pin-spinner"></span></div>'
    + '<div class="pin-err">' + esc(p.error) + '</div>'
    + keypad
    + '<div class="pin-footer">' + footer + '</div>'
    + '</div>';
}
function pinDigit(d) {
  var p = state.pin;
  if (!p || p.step === 'saving') return;
  if (p.entered.length >= 4) return;
  p.entered += d;
  if (p.entered.length === 4) {
    if (p.step === 'create') {
      p.first = p.entered; p.entered = ''; p.step = 'confirm'; p.error = ''; p.anim = 'right';
      renderPinSetup();
      return;
    }
    if (p.step === 'confirm') {
      if (p.entered !== p.first) {
        p.error = 'Коды не совпадают. Попробуйте ещё раз'; p.entered = '';
        renderPinSetup();
        return;
      }
      p.step = 'saving'; p.entered = ''; p.error = '';
      renderPinSetup();
      setTimeout(function () {
        if (!state.pin || state.pin !== p || state.pin.step !== 'saving') return;
        openDialog({ type: 'biometric' });
      }, 900);
      return;
    }
  }
  renderPinSetup();
}
function pinBackspace() {
  var p = state.pin;
  if (!p || p.step === 'saving') return;
  if (p.entered.length) { p.entered = p.entered.slice(0, -1); renderPinSetup(); }
}
function pinEdit() {
  var p = state.pin;
  if (!p || p.step === 'saving') return;
  p.step = 'create'; p.entered = ''; p.first = ''; p.error = ''; p.anim = 'left';
  renderPinSetup();
}
function pinBack() {
  var p = state.pin;
  if (!p) return;
  if (p.step === 'confirm') { pinEdit(); return; }
  if (p.step !== 'saving') closePinSetup();
}
function pinBiometricAnswer(connect) {
  state.set.appLock = true;
  state.set.biometric = !!connect;
  finishPinSetup();
}
function finishPinSetup() {
  state.pin = null;
  closePinSetup();
  showSnack(state.set.biometric ? 'Вход по коду включён, отпечаток подключён' : 'Вход по коду включён');
}

/* ============================================================
   ДЕЙСТВИЯ ШТОРОК И ФОРМЫ (удаление, копирование, счёт, синк)
   ============================================================ */
function deleteRow(id) {
  for (var i = 0; i < TX.length; i++) {
    if (TX[i].id === id) { TX.splice(i, 1); return; }
  }
  for (var k = 0; k < TX.length; k++) {
    var r = TX[k];
    if (r.split) {
      for (var j = 0; j < r.parts.length; j++) {
        if (r.parts[j].id === id) {
          r.parts.splice(j, 1);
          if (!r.parts.length) TX.splice(k, 1);
          else r.amount = r.parts.reduce(function (s, p) { return s + p.amount; }, 0);
          return;
        }
      }
    }
  }
}
function copyRowToToday(row) {
  var copy = JSON.parse(JSON.stringify(row));
  copy.id = 'copy-' + Date.now();
  copy.date = TODAY;
  if (copy.split && copy.parts) copy.parts.forEach(function (p, i) { p.id = copy.id + '-p' + i; });
  TX.push(copy);
  state.tx.month = monthKeyOf(TODAY);
  state.tx.view = 'list';
  state.tx.selectedDate = null;
}
function requestDelete(t) {
  var row = t.row, part = t.part, parent = t.parent;
  if (part) {
    openConfirm({
      title: 'Удалить позицию?',
      text: 'Позиция исчезнет из покупки и из отчётов, а покупка — из списка операций.',
      confirmLabel: 'Удалить', destructive: true,
      onConfirm: function () {
        closeSheetNow();
        deleteRow(part.id);
        renderTransactions();
        showSnack('Позиция удалена — уйдёт на сервер при синхронизации');
      }
    });
    return;
  }
  var isSplit = !!row.split;
  openConfirm({
    title: isSplit ? 'Удалить покупку?' : 'Удалить операцию?',
    text: isSplit ? 'Все позиции покупки исчезнут из отчётов и будут удалены на сервере при следующей синхронизации.' : 'Запись исчезнет из отчётов и будет удалена на сервере при следующей синхронизации.',
    confirmLabel: 'Удалить', destructive: true,
    onConfirm: function () {
      closeSheetNow();
      deleteRow(row.id);
      renderTransactions();
      showSnack(isSplit ? 'Покупка удалена — уйдёт на сервер при синхронизации' : 'Удалено — уйдёт на сервер при синхронизации');
    }
  });
}
function requestFormDelete(f) {
  var isSplit = !!f.splitId && !f.partId;
  var isPart = !!f.partId;
  openConfirm({
    title: isPart ? 'Удалить позицию?' : (isSplit ? 'Удалить покупку?' : 'Удалить операцию?'),
    text: isPart ? 'Позиция исчезнет из покупки и из отчётов, а покупка — из списка операций.'
      : (isSplit ? 'Все позиции покупки исчезнут из отчётов и будут удалены на сервере при следующей синхронизации.' : 'Запись исчезнет из отчётов и будет удалена на сервере при следующей синхронизации.'),
    confirmLabel: 'Удалить', destructive: true,
    onConfirm: function () {
      var id = f.partId || f.splitId || f.rowId;
      if (id) deleteRow(id);
      closeForm();
      showSnack(isPart ? 'Позиция удалена — уйдёт на сервер при синхронизации' : (isSplit ? 'Покупка удалена — уйдёт на сервер при синхронизации' : 'Удалено — уйдёт на сервер при синхронизации'));
    }
  });
}
function saveAccount() {
  var d = state.qaDraft;
  var acc = ACCOUNTS.filter(function (a) { return a.id === state.qaSheetAccount; })[0];
  if (!d || !acc) return;
  var cleanName = (d.name || '').trim();
  var bal = parseAmountInput(d.balanceText);
  d.nameError = cleanName === '';
  d.balanceError = (bal == null || !isFinite(bal));
  if (d.nameError || d.balanceError) { renderSheet(); return; }
  acc.name = cleanName;
  acc.color = d.color;
  acc.icon = d.icon;
  acc.currency = d.currency;
  acc.balance = bal;
  acc.inBalance = !!d.includeInBalance;
  state.qaAccountEditing = false;
  state.qaDraft = null;
  closeSheetNow();
  renderQuickAdd(true);
  showSnack('Счёт сохранён — уйдёт на сервер при синхронизации');
}
function requestAppLockToggle() {
  if (!state.set.appLock) { openPinSetup(); return; }
  openConfirm({
    title: 'Отключить вход по коду?',
    text: 'Приложение будет открываться без кода и отпечатка.',
    confirmLabel: 'Отключить', destructive: true,
    onConfirm: function () {
      state.set.appLock = false;
      state.set.biometric = false;
      renderSettings();
      showSnack('Вход по коду отключён');
    }
  });
}
function startSync() {
  if (state.set.busy) return;
  state.set.busy = true;
  renderSettings();
  setTimeout(function () {
    state.set.busy = false;
    state.set.lastSync = '12.12.2026 19:14';
    if (state.screen === 'settings') renderSettings();
    showSnack('Синхронизировано: отправлено 0, получено 0');
  }, 800);
}
function applyRangeDialog() {
  var d = state.dialog;
  if (!d || d.type !== 'range') return;
  var from = d.from, to = d.to;
  var ok = /^\d{4}-\d{2}-\d{2}$/.test(from) && /^\d{4}-\d{2}-\d{2}$/.test(to) && from <= to;
  if (!ok) { showSnack('Проверьте даты периода'); return; }
  state.an.period = null;
  state.an.custom = { from: from, to: to };
  closeDialog();
  if (state.screen === 'analytics') renderAnalytics();
  else { state.tab = 'analytics'; goTab('analytics'); }
}
function handleDialogConfirm() {
  var d = state.dialog;
  if (!d) return;
  if (d.type === 'biometric') { closeDialog(); pinBiometricAnswer(true); return; }
  if (d.type === 'confirm') {
    var cb = d.onConfirm;
    closeDialog();
    if (cb) cb();
    return;
  }
  closeDialog();
}
function handleDialogCancel() {
  var d = state.dialog;
  if (!d) return;
  if (d.type === 'biometric') { closeDialog(); pinBiometricAnswer(false); return; }
  closeDialog();
}

/* ============================================================
   СОБЫТИЯ
   ============================================================ */
function renderTxListOnly() {
  var list = $('#tx-list');
  if (!list) return;
  if (state.tx.view === 'calendar') list.innerHTML = calendarHTML(state.tx.month);
  else list.innerHTML = txGroupsHTML(txGroups());
  var sub = $('#tx-subtitle');
  if (sub) sub.textContent = txMonthsCount() + ' за ' + monthTitle(state.tx.month).toLowerCase();
}
var monthSwipeSuppress = false;
function onMonthStripDown(e) {
  if (state.screen !== 'transactions') return;
  var strip = e.target.closest ? e.target.closest('.month-strip') : null;
  if (!strip) return;
  var sx = e.clientX, sy = e.clientY, swiped = false;
  var move = function (ev) {
    var dx = ev.clientX - sx, dy = ev.clientY - sy;
    if (swiped || Math.abs(dx) < 42 || Math.abs(dx) <= Math.abs(dy)) return;
    swiped = true;
    monthSwipeSuppress = true;
    setTimeout(function () { monthSwipeSuppress = false; }, 350);
    shiftTxMonth(dx < 0 ? 1 : -1);
  };
  var up = function () {
    window.removeEventListener('pointermove', move);
    window.removeEventListener('pointerup', up);
    window.removeEventListener('pointercancel', up);
  };
  window.addEventListener('pointermove', move);
  window.addEventListener('pointerup', up);
  window.addEventListener('pointercancel', up);
}
function shiftTxMonth(delta) {
  var i = MONTH_KEYS.indexOf(state.tx.month);
  if (i < 0) return;
  var n = i + delta;
  if (n < 0 || n >= MONTH_KEYS.length) return;
  state.tx.month = MONTH_KEYS[n];
  state.tx.selectedDate = null;
  renderTransactions();
}
function onPhoneClick(e) {
  var el = e.target.closest ? e.target.closest('[data-act]') : null;
  var act = el ? el.dataset.act : null;
  if (state.menu && !e.target.closest('#menu-pop') && act !== 'open-menu') closeMenu();
  if (!act) return;
  if (act === 'tx-month' && monthSwipeSuppress) return;
  switch (act) {
    case 'tab': goTab(el.dataset.tab); break;
    case 'open-settings': openSettings(); break;
    case 'settings-back': closeSettings(); break;
    case 'open-notifications': openNotifications(); break;
    case 'notifications-back': closeNotifications(); break;
    case 'budget-month': {
      state.budgetMonth = shiftBudgetMonth(state.budgetMonth || '2026-12', Number(el.dataset.delta));
      renderBudget();
      break;
    }
    case 'fab': openForm(newForm({ kind: 'expense' })); break;
    case 'variant-retry': state.variant = 'content'; syncPanelActive(); renderCurrent(); break;
    case 'qa-cancel': state.qaSelectedAccount = null; renderQuickAdd(true); break;
    case 'qa-expense': tapExpenseTile(el.dataset.ckId); break;
    case 'qa-dot': {
      var strip = $('#qa-content .qa-strip[data-strip="' + el.dataset.kind + '"]');
      if (strip) strip.scrollTo({ left: Number(el.dataset.page) * strip.clientWidth, behavior: 'smooth' });
      break;
    }
    case 'tx-month': state.tx.month = el.dataset.month; state.tx.selectedDate = null; renderTransactions(); break;
    case 'tx-filter': state.tx.filter = el.dataset.filter; renderTransactions(); break;
    case 'tx-search-clear': state.tx.query = ''; renderTransactions(); break;
    case 'tx-view-toggle': state.tx.view = state.tx.view === 'list' ? 'calendar' : 'list'; state.tx.selectedDate = null; renderTransactions(); break;
    case 'tx-clear-account': state.tx.accountFilter = null; renderTransactions(); break;
    case 'tx-open': openTransactionSheet(el.dataset.id); break;
    case 'cal-day':
      state.tx.selectedDate = el.dataset.date;
      renderTransactions();
      openDaySheet(el.dataset.date);
      break;
    case 'sheet-dismiss':
      closeSheetNow();
      if (state.tx.selectedDate) { state.tx.selectedDate = null; renderTransactions(); }
      break;
    case 'sheet-edit': case 'sheet-edit-all': {
      var t = sheetTarget();
      if (t) {
        var row = t.row, parent = t.parent, part = t.part;
        closeSheetNow();
        openForm(formFromRow(row, parent, part ? part.id : null));
      }
      break;
    }
    case 'sheet-copy': {
      var t2 = sheetTarget();
      if (t2 && t2.row && !t2.part) {
        copyRowToToday(t2.row);
        closeSheetNow();
        renderTransactions();
        showSnack('Операция скопирована на сегодня');
      }
      break;
    }
    case 'sheet-delete': {
      var t3 = sheetTarget();
      if (t3) requestDelete(t3);
      break;
    }
    case 'sheet-part': openPartSheet(el.dataset.id, state.sheet ? state.sheet.id : null); break;
    case 'acct-edit': {
      var acc = ACCOUNTS.filter(function (a) { return a.id === state.qaSheetAccount; })[0];
      if (!acc) break;
      state.qaAccountEditing = true;
      state.qaPager = 0;
      state.qaDraft = {
        name: acc.name, icon: acc.icon, color: acc.color, currency: acc.currency,
        balanceText: formatAmountInput(acc.balance), includeInBalance: acc.inBalance,
        nameError: false, balanceError: false
      };
      renderSheet();
      break;
    }
    case 'acct-cancel': state.qaAccountEditing = false; state.qaDraft = null; renderSheet(); break;
    case 'acct-save': saveAccount(); break;
    case 'acct-show-all': {
      var acc2 = ACCOUNTS.filter(function (a) { return a.id === state.qaSheetAccount; })[0];
      if (!acc2) break;
      state.qaSelectedAccount = null;
      closeSheetNow();
      state.tab = 'transactions';
      state.tx.view = 'list';
      state.tx.month = '2026-12';
      state.tx.filter = 'all';
      state.tx.query = '';
      state.tx.accountFilter = acc2.name;
      state.tx.selectedDate = null;
      showBaseScreen('transactions');
      renderTransactions();
      break;
    }
    case 'acct-inbalance': if (state.qaDraft) { state.qaDraft.includeInBalance = !state.qaDraft.includeInBalance; renderSheet(); } break;
    case 'acct-icon': if (state.qaDraft) { state.qaDraft.icon = el.dataset.token; state.qaPager = 0; renderSheet(); } break;
    case 'acct-color': if (state.qaDraft) { state.qaDraft.color = el.dataset.color; state.qaPager = 1; renderSheet(); } break;
    case 'acct-page': {
      var pager = $('#acct-pager');
      if (pager) pager.scrollTo({ left: Number(el.dataset.page) * 420, behavior: 'smooth' });
      break;
    }
    case 'open-menu': openMenu(el.dataset.menu, el, { line: el.dataset.line }); break;
    case 'menu-pick': menuPick(el.dataset.value); break;
    case 'form-back': closeForm(); break;
    case 'form-kind': setFormKind(el.dataset.kind); break;
    case 'form-scan': startReceiptScan(); break;
    case 'form-receipt-retry': startReceiptScan(); break;
    case 'form-receipt-clear': clearReceipt(); break;
    case 'form-date-open': {
      var f0 = state.form;
      if (f0) openDialog({ type: 'date', month: monthKeyOf(f0.date), value: f0.date });
      break;
    }
    case 'form-date-toggle': {
      var f1 = state.form;
      if (f1) { f1.date = (f1.date === TODAY) ? YESTERDAY : TODAY; renderForm(); }
      break;
    }
    case 'form-add-line': addFormLine(); break;
    case 'form-line-remove': removeFormLine(el.dataset.line); break;
    case 'form-save': saveForm(); break;
    case 'form-delete': { var f2 = state.form; if (f2) requestFormDelete(f2); break; }
    case 'dp-prev': case 'dp-next': {
      var dd = state.dialog;
      if (dd && dd.type === 'date') { dd.month = shiftMonthKey(dd.month, act === 'dp-prev' ? -1 : 1); renderDialog(); }
      break;
    }
    case 'dp-pick': {
      var dd2 = state.dialog;
      if (dd2 && dd2.type === 'date' && state.form) {
        state.form.date = el.dataset.date;
        closeDialog();
        renderForm();
      }
      break;
    }
    case 'range-apply': applyRangeDialog(); break;
    case 'login-submit': submitLogin(); break;
    case 'login-pwd-toggle': state.login.showPwd = !state.login.showPwd; renderLogin(); break;
    case 'login-google': openDialog({ type: 'google' }); break;
    case 'google-pick': state.login.email = el.dataset.account; state.login.error = ''; closeDialog(); renderLogin(); break;
    case 'lock-digit': lockDigit(el.dataset.digit); break;
    case 'lock-backspace': lockBackspace(); break;
    case 'lock-bio': startUnlock(); break;
    case 'lock-forgot':
      openConfirm({
        title: 'Сбросить код?',
        text: 'Код будет удалён, сеанс завершён. Данные на сервере останутся — войти можно будет по email и паролю.',
        confirmLabel: 'Сбросить и выйти', destructive: true,
        onConfirm: function () { state.set.appLock = false; state.set.biometric = false; showLogin(); }
      });
      break;
    case 'pinsetup-digit': pinDigit(el.dataset.digit); break;
    case 'pinsetup-backspace': pinBackspace(); break;
    case 'pin-back': pinBack(); break;
    case 'pinsetup-edit': pinEdit(); break;
    case 'dialog-confirm': handleDialogConfirm(); break;
    case 'dialog-cancel': handleDialogCancel(); break;
    case 'set-theme': state.themeMode = el.dataset.theme; applyTheme(); renderSettings(); syncPanelActive(); break;
    case 'set-applock': requestAppLockToggle(); break;
    case 'set-biometric':
      state.set.biometric = !state.set.biometric;
      renderSettings();
      showSnack(state.set.biometric ? 'Отпечаток включён' : 'Отпечаток отключён');
      break;
    case 'set-autosync': state.set.autoSync = !state.set.autoSync; renderSettings(); break;
    case 'set-sync': startSync(); break;
    case 'set-csv': showSnack('CSV готов'); break;
    case 'set-logout':
      openConfirm({
        title: 'Выйти?',
        text: 'Локальная копия данных будет удалена. На сервере всё останется.',
        confirmLabel: 'Выйти', destructive: true,
        onConfirm: function () { showLogin(); }
      });
      break;
    case 'an-period': state.an.period = el.dataset.period; state.an.custom = null; renderAnalytics(); break;
    case 'an-month': {
      var mk = el.dataset.month;
      var mp = parseISO(mk + '-01');
      state.an.period = null;
      state.an.custom = { from: mk + '-01', to: isoOf(mp.y, mp.m, daysInMonth(mp.y, mp.m)) };
      renderAnalytics();
      break;
    }
    case 'an-custom': {
      var a = analyticsState();
      openDialog({ type: 'range', from: a.from || '2026-01-01', to: a.to || '2026-06-30' });
      break;
    }
  }
}
function onPhoneInput(e) {
  var t = e.target;
  if (!t || !t.dataset) return;
  var kind = t.dataset.input;
  if (!kind) return;
  if (kind === 'tx-search') {
    state.tx.query = t.value;
    var wrap = $('#tx-search-wrap');
    if (wrap) wrap.classList.toggle('has-value', t.value !== '');
    renderTxListOnly();
    return;
  }
  if (kind === 'login-email' || kind === 'login-pwd') {
    if (kind === 'login-email') state.login.email = t.value; else state.login.password = t.value;
    state.login.error = '';
    var err = $('#login-err');
    if (err) err.remove();
    syncLoginSubmit();
    return;
  }
  if (kind === 'range-from' || kind === 'range-to') {
    if (state.dialog && state.dialog.type === 'range') {
      if (kind === 'range-from') state.dialog.from = t.value; else state.dialog.to = t.value;
    }
    return;
  }
  if (kind === 'acct-name' || kind === 'acct-balance') {
    var d = state.qaDraft;
    if (!d) return;
    if (kind === 'acct-name') { d.name = t.value; d.nameError = false; } else { d.balanceText = t.value; d.balanceError = false; }
    return;
  }
  if (state.screen === 'form' && state.form) {
    var f = state.form;
    if (kind === 'amount') { f.amount = t.value; f.error = null; }
    else if (kind === 'desc') { f.description = t.value; }
    else if (kind === 'line-amount') {
      var line = findLine(f, t.dataset.line);
      if (line) line.amount = t.value;
      f.error = null;
      var totalEl = $('[data-total]');
      if (totalEl) totalEl.textContent = totalEl.classList.contains('tf-amount-total')
        ? fmtAmountNumber(formTotal(f)) : fmtMoney(formTotal(f));
      var mismatchEl = $('#form-mismatch');
      if (mismatchEl) {
        var showMismatch = f.lines.length && f.receipt && Math.abs(formTotal(f) - f.receipt.total) > 0.01;
        mismatchEl.style.display = showMismatch ? '' : 'none';
      }
    } else if (kind === 'line-comment') {
      var line2 = findLine(f, t.dataset.line);
      if (line2) line2.title = t.value;
    }
  }
}
function onPhoneKeydown(e) {
  if (e.key !== 'Enter') return;
  var t = e.target;
  if (!t || !t.dataset) return;
  if (state.screen === 'login' && (t.dataset.input === 'login-email' || t.dataset.input === 'login-pwd')) {
    e.preventDefault();
    submitLogin();
  }
}
function onPanelClick(e) {
  var b = e.target.closest ? e.target.closest('button') : null;
  if (!b) return;
  if (b.dataset.panel) {
    var p = b.dataset.panel;
    if (p === 'budget') goTab('budget');
    else if (p === 'quickadd') goTab('quickadd');
    else if (p === 'transactions') goTab('transactions', { view: 'list', month: '2026-12' });
    else if (p === 'transactions-calendar') goTab('transactions', { view: 'calendar', month: '2026-12' });
    else if (p === 'accounts') goTab('accounts');
    else if (p === 'analytics') goTab('analytics');
    else if (p === 'planning') goTab('planning');
    else if (p === 'settings') openSettings();
    else if (p === 'notifications') openNotifications();
    else if (p === 'form') {
      if (TABS.indexOf(state.screen) < 0) { state.tab = state.tab || 'quickadd'; showBaseScreen(state.tab); }
      openForm(newForm({ kind: 'expense' }));
    } else if (p === 'login') showLogin();
    else if (p === 'lock') showLock();
    else if (p === 'pinsetup') {
      if (TABS.indexOf(state.screen) >= 0) state.settingsReturnTab = state.screen;
      openPinSetup();
    }
    else if (p === 'account-sheet') {
      state.tab = 'quickadd';
      showBaseScreen('quickadd');
      renderQuickAdd();
      openAccountSheet('a1');
    }
    return;
  }
  if (b.dataset.variant) {
    state.variant = b.dataset.variant;
    syncPanelActive();
    if (TABS.indexOf(state.screen) >= 0) renderCurrent();
    else {
      closeSheetNow(); closeDialog(); closeMenu();
      state.tab = state.tab || 'quickadd';
      showBaseScreen(state.tab);
      renderCurrent();
    }
  }
}

/* ============================================================
   ИНИЦИАЛИЗАЦИЯ
   ============================================================ */
function renderCurrent() {
  var s = state.screen;
  if (s === 'budget') renderBudget();
  else if (s === 'quickadd') renderQuickAdd();
  else if (s === 'transactions') renderTransactions();
  else if (s === 'analytics') renderAnalytics();
  else if (s === 'planning') renderPlanning();
  else if (s === 'settings') renderSettings();
  else if (s === 'form') renderForm();
  else if (s === 'login') renderLogin();
  else if (s === 'lock') renderLock();
  else if (s === 'pinsetup') renderPinSetup();
}
function init() {
  buildPanel();
  var TAB_ICONS = {
    budget: 'account_balance_wallet', quickadd: 'grid_view', transactions: 'receipt_long',
    accounts: 'account_balance', analytics: 'bar_chart', planning: 'savings'
  };
  $$('#ftoolbar .tab').forEach(function (t) { t.innerHTML = svg('symbols', TAB_ICONS[t.dataset.tab]) + '<span class="pill"></span>'; });
  var fab = $('.fab');
  if (fab) fab.innerHTML = icon('add');
  $$('[data-icon]').forEach(function (el) { el.innerHTML = svg('filled', el.dataset.icon); });
  applyTheme();
  fitPhone();
  window.addEventListener('resize', fitPhone);
  $('#phone').addEventListener('click', onPhoneClick);
  $('#phone').addEventListener('input', onPhoneInput);
  $('#phone').addEventListener('keydown', onPhoneKeydown);
  $('#phone').addEventListener('scroll', function () { this.scrollTop = 0; this.scrollLeft = 0; });
  $('#phone').addEventListener('pointerdown', onQaPointerDown);
  $('#phone').addEventListener('pointerdown', onMonthStripDown);
  var panel = document.querySelector('.panel');
  if (panel) panel.addEventListener('click', onPanelClick);
  $('#th-light').addEventListener('click', function () {
    state.themeMode = 'light'; applyTheme();
    if (state.screen === 'settings') renderSettings();
  });
  $('#th-dark').addEventListener('click', function () {
    state.themeMode = 'dark'; applyTheme();
    if (state.screen === 'settings') renderSettings();
  });
  $('#dialog-scrim').addEventListener('click', function (e) {
    if (e.target !== this) return;
    var d = state.dialog;
    if (d && d.type === 'biometric') { closeDialog(); pinBiometricAnswer(false); }
    else closeDialog();
  });
  goTab('quickadd');
}
init();
})();
