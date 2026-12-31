/* ============================================================
   GoPinkMoney — HTML-макет 1:1 с приложением (кликабельный прототип)
   Источник истины: код приложения GoPinkMoney (Theme.kt, Type.kt,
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

/* ---------- Справочник tb_icon (gopinkmoney.ru) ---------- */
var TB_ICONS = window.GOPINK_ICONS || [];
var TB_ICON_BY_ID = {};
TB_ICONS.forEach(function (ic) { TB_ICON_BY_ID[ic.id] = ic; });
function tbIcon(id) { return TB_ICON_BY_ID[id] || null; }
function tbScopeIcons(scope) {
  return TB_ICONS.filter(function (ic) { return ic.active && ic.scopes.indexOf(scope) >= 0; })
    .sort(function (a, b) { return (a.position || 0) - (b.position || 0); });
}
function tbAccountIcons() { return tbScopeIcons('account'); }
/* ICON_NAME tb_icon («ShoppingCart») → ключ Material-иконки прототипа («shopping_cart»). */
function tbIconNameKey(name) {
  return String(name || '').replace(/([a-z0-9])([A-Z])/g, '$1_$2')
    .replace(/([A-Z])([A-Z][a-z])/g, '$1_$2').toLowerCase();
}
function tbIconHtml(ic) {
  if (ic && ic.logo) return '<img class="tb-logo" src="assets/bank-logos/' + encodeURIComponent(ic.logo) + '" alt="">';
  if (ic) return oicon(tbIconNameKey(ic.iconName));
  return oicon('credit_card');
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
  var s = Number(value).toFixed(2).replace(/\.?0+$/, '');
  return s.replace('.', ',');
}
function sanitizeAmountInput(raw) {
  var out = '', sep = false, decimals = 0;
  String(raw || '').split('').forEach(function (ch) {
    if (ch >= '0' && ch <= '9') {
      if (!sep) out += ch;
      else if (decimals < 2) { out += ch; decimals++; }
    } else if ((ch === ',' || ch === '.') && !sep) {
      out += ',';
      sep = true;
    }
  });
  return out;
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
/* #304: цвет с сервера больше не приходит — персональных цветов у счетов нет.
   icon — id записи tb_icon; если LOGO пуст, рисуется Icons.Outlined по ICON_NAME. */
var ACCOUNTS = [
  { id: 'a1', name: 'Карта', icon: 'mybkb6nb0acrz8d', kind: 'card', balance: 45000, currency: 'RUB', inBalance: true, showInReport: true },
  { id: 'a2', name: 'Наличные', icon: 'lgqfco92hsh1rly', kind: 'cash', balance: 3500, currency: 'RUB', inBalance: true, showInReport: true },
  { id: 'a3', name: 'Накопительный', icon: 'oaly4r33fla1y07', kind: 'saving', balance: 120000, currency: 'RUB', inBalance: true, showInReport: true },
  { id: 'a4', name: 'Вклад', icon: 'pzqhoc2pkw4n7ue', kind: 'bank', balance: 80000, currency: 'RUB', inBalance: true, showInReport: true },
  { id: 'a5', name: 'Брокерский', icon: 't8seeibu82ooi3g', kind: 'broker', balance: 15000, currency: 'RUB', inBalance: true, showInReport: true },
  { id: 'a6', name: 'Кредитка', icon: 'y9xdf5ae1tc1gwx', kind: 'credit', balance: -45000, currency: 'RUB', inBalance: true, showInReport: true }
];
/* Тип счёта tb_account.KIND — те же коды, что в AccountType (приложение). */
var ACCOUNT_KINDS = [
  ['cash', 'Наличные'],
  ['card', 'Карта'],
  ['bank', 'Банковский счёт'],
  ['broker', 'Брокерский счёт'],
  ['saving', 'Накопительный счёт'],
  ['credit', 'Кредитный счёт'],
  ['asset', 'Имущество'],
  ['other', 'Другое']
];
function accountKindLabel(kind) {
  var found = ACCOUNT_KINDS.filter(function (x) { return x[0] === kind; })[0];
  return found ? found[1] : 'Другое';
}
var ACCOUNT_KIND_ICONS = {
  cash: 'payments', card: 'credit_card', bank: 'account_balance', broker: 'show_chart',
  saving: 'savings', credit: 'request_quote', asset: 'home', other: 'more_horiz'
};
function accountKindIcon(kind) { return oicon(ACCOUNT_KIND_ICONS[kind] || 'more_horiz'); }
/* Курсы для пересчёта в формах — из tb_exchangerate (gopinkmoney.ru), не из procoins. */
var CURRENCY_RATES = { RUB: 1, USD: 82.0458, EUR: 87.6085 };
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


/* ---------- Инвестиции (задача #275): публичные данные gopinkmoney.ru, демо-срез ---------- */
var INVEST_RATES = [['AED',22.3406],['AMD',0.229698],['AUD',53.4857],['AZN',48.2622],['BDT',0.655827],['BHD',218.1598],['BOB',7.02447],['BRL',14.5047],['BYN',27.2858],['CAD',57.0674],['CHF',94.8178],['CNY',12.2587],['CUP',3.41858],['CZK',3.58044],['DKK',11.7193],['DZD',0.586242],['EGP',1.52171],['ETB',0.507595],['EUR',87.6085],['GBP',104.5017],['GEL',31.7478],['HKD',10.4664],['HUF',0.238887],['IDR',0.004449],['INR',0.883818],['IRR',0.00004],['JPY',0.50705],['KGS',0.938202],['KRW',0.061311],['KZT',0.177719],['MDL',4.36391],['MMK',0.039069],['MNT',0.022617],['NGN',0.058607],['NOK',8.24548],['NZD',44.1324],['OMR',213.3831],['PLN',19.7501],['QAR',22.5401],['RON',16.3892],['RSD',0.744368],['RUB',1],['SAR',21.8789],['SEK',7.80581],['SGD',63.1607],['THB',2.41226],['TJS',8.86397],['TMT',23.4417],['TRY',1.59481],['UAH',1.82384],['USD',82.0458],['UZS',0.0068],['VND',0.003191],['XDR',108.9199],['ZAR',4.62157]];
var INVEST_RATES_UPDATED = '12.12.2026 06:10';
var INVEST_QUOTES_UPDATED = '12.12.2026 14:30';
var INVEST_QUOTES = {
  SBER: { value: 277.98, change: 3.2, changePct: 1.1646, last: 277.98, marketprice: 276.3, accruedint: 0, currentvalue: 0, lastchangeprc: 0, lastchange: 0 },
  GAZP: { value: 92.7, change: 1.27, changePct: 1.389, last: 92.7, marketprice: 91.74, accruedint: 0, currentvalue: 0, lastchangeprc: 0, lastchange: 0 },
  LKOH: { value: 5298, change: 61.5, changePct: 1.1744, last: 5298, marketprice: 5240, accruedint: 0, currentvalue: 0, lastchangeprc: 0, lastchange: 0 },
  YDEX: { value: 3243.5, change: 71.5, changePct: 2.2541, last: 3243.5, marketprice: 3205.5, accruedint: 0, currentvalue: 0, lastchangeprc: 0, lastchange: 0 },
  OZON: { value: 3389, change: 48, changePct: 1.4367, last: 3389, marketprice: 3355.5, accruedint: 0, currentvalue: 0, lastchangeprc: 0, lastchange: 0 },
  T: { value: 274.24, change: 3.18, changePct: 1.1732, last: 274.24, marketprice: 271.48, accruedint: 0, currentvalue: 0, lastchangeprc: 0, lastchange: 0 },
  MTSS: { value: 169.35, change: 0.55, changePct: 0.3258, last: 169.35, marketprice: 168.8, accruedint: 0, currentvalue: 0, lastchangeprc: 0, lastchange: 0 },
  AFLT: { value: 32.53, change: 0.9, changePct: 2.8454, last: 32.53, marketprice: 31.64, accruedint: 0, currentvalue: 0, lastchangeprc: 0, lastchange: 0 },
  AIIQ: { value: 10.293, change: 0.163, changePct: 1.6091, last: 10.293, marketprice: 10.211, accruedint: 0, currentvalue: 0, lastchangeprc: 0, lastchange: 0 },
  AKAI: { value: 98.42, change: 0.96, changePct: 0.985, last: 98.42, marketprice: 97.3, accruedint: 0, currentvalue: 0, lastchangeprc: 0, lastchange: 0 },
  AKBC: { value: 86.8, change: 1.2, changePct: 1.4019, last: 86.8, marketprice: 86, accruedint: 0, currentvalue: 0, lastchangeprc: 0, lastchange: 0 },
  RU000A10DQA8: { value: 92.953, change: 0.104, changePct: 0.112, last: 92.953, marketprice: 92.804, accruedint: 446.707028, currentvalue: 0, lastchangeprc: 0, lastchange: 0 },
  RU000A10DQB6: { value: 97.91, change: -0.34, changePct: -0.3461, last: 97.91, marketprice: 98.207, accruedint: 2357.715771, currentvalue: 0, lastchangeprc: 0, lastchange: 0 },
  RU000A10FAK6: { value: 92.4, change: -0.3, changePct: -0.3236, last: 92.4, marketprice: 92.803, accruedint: 667.976563, currentvalue: 0, lastchangeprc: 0, lastchange: 0 },
  EPSI: { value: 1216.94, change: -4.18, changePct: -0.34, last: 0, marketprice: 0, accruedint: 0, currentvalue: 1216.94, lastchangeprc: -0.34, lastchange: -4.18 },
  ESGI: { value: 673.88, change: -0.84, changePct: -0.12, last: 0, marketprice: 0, accruedint: 0, currentvalue: 673.88, lastchangeprc: -0.12, lastchange: -0.84 },
  IMOEX: { value: 2206.22, change: 24.45, changePct: 1.12, last: 0, marketprice: 0, accruedint: 0, currentvalue: 2206.22, lastchangeprc: 1.12, lastchange: 24.45 }
};
var INVEST_SECURITIES = [
  { secid: 'SBER', shortname: 'Сбербанк России ПАО ао', type: 'stock', board: 'TQBR', bondType: '', faceUnit: '' },
  { secid: 'GAZP', shortname: '"Газпром" (ПАО) ао', type: 'stock', board: 'TQBR', bondType: '', faceUnit: '' },
  { secid: 'LKOH', shortname: 'НК ЛУКОЙЛ (ПАО) - ао', type: 'stock', board: 'TQBR', bondType: '', faceUnit: '' },
  { secid: 'YDEX', shortname: 'Яндекс ПАО ао', type: 'stock', board: 'TQBR', bondType: '', faceUnit: '' },
  { secid: 'OZON', shortname: 'МКПАО Озон', type: 'stock', board: 'TQBR', bondType: '', faceUnit: '' },
  { secid: 'T', shortname: 'Т-Технологии ПАО ао', type: 'stock', board: 'TQBR', bondType: '', faceUnit: '' },
  { secid: 'MTSS', shortname: 'Мобильные ТелеСистемы ПАО ао', type: 'stock', board: 'TQBR', bondType: '', faceUnit: '' },
  { secid: 'AFLT', shortname: 'Аэрофлот-росс.авиалин(ПАО)ао', type: 'stock', board: 'TQBR', bondType: '', faceUnit: '' },
  { secid: 'AIIQ', shortname: 'БПИФ Первая ИИнтеллект', type: 'fund', board: 'TQBR', bondType: '', faceUnit: '' },
  { secid: 'AKAI', shortname: 'БПИФ Антиинфляционный', type: 'fund', board: 'TQBR', bondType: '', faceUnit: '' },
  { secid: 'AKBC', shortname: 'БПИФ Альфа Индекс голуб фишек', type: 'fund', board: 'TQBR', bondType: '', faceUnit: '' },
  { secid: 'RU000A10DQA8', shortname: 'ОФЗ-ПД 12156121V 01/06/33', type: 'bond', board: 'TQOB', bondType: 'ОФЗ', faceUnit: 'CNY' },
  { secid: 'RU000A10DQB6', shortname: 'ОФЗ-ПД 12156120V 28/02/29', type: 'bond', board: 'TQOB', bondType: 'ОФЗ', faceUnit: 'CNY' },
  { secid: 'RU000A10FAK6', shortname: 'ОФЗ-ПД 12156124V 21/05/36', type: 'bond', board: 'TQOB', bondType: 'ОФЗ', faceUnit: 'CNY' },
  { secid: 'EPSI', shortname: 'Субиндекс акций', type: 'index', board: 'SBER_INDICES', bondType: '', faceUnit: '' },
  { secid: 'ESGI', shortname: 'Индекс МосБиржи Рейтинги УР', type: 'index', board: 'SBER_INDICES', bondType: '', faceUnit: '' },
  { secid: 'IMOEX', shortname: 'Индекс МосБиржи', type: 'index', board: 'SBER_INDICES', bondType: '', faceUnit: '' }
];
var INVEST_TYPE_LABELS = { stock: 'Акция', fund: 'Фонд', bond: 'Облигация', index: 'Индекс' };
var INVEST_FILTERS = [
  { key: 'all', label: 'Все' }, { key: 'stock', label: 'Акции' }, { key: 'fund', label: 'Фонды' },
  { key: 'bond', label: 'Облигации' }, { key: 'index', label: 'Индексы' }
];
var INVEST_OP_TYPES = [
  { key: 'buy', label: 'Покупка', icon: 'trending_up', flow: 'exp' },
  { key: 'sell', label: 'Продажа', icon: 'sell', flow: 'inc' },
  { key: 'dividend', label: 'Дивиденд', icon: 'payments', flow: 'inc' },
  { key: 'fee', label: 'Комиссия', icon: 'receipt', flow: 'exp' }
];
var INVEST_DEMO_OPS = [
  { id: 'io1', type: 'buy', secid: 'SBER', account: 'Брокерский', qty: 10, price: 270, value: 2700, date: '2026-12-12', time: '14:30', status: 1 },
  { id: 'io2', type: 'dividend', secid: 'SBER', account: 'Брокерский', qty: 0, price: 0, value: 536.2, date: '2026-12-10', time: '10:00', status: 1 },
  { id: 'io3', type: 'buy', secid: 'RU000A10DQA8', account: 'Брокерский', qty: 5, price: 93, value: 465, date: '2026-12-05', time: '12:15', status: 1 },
  { id: 'io4', type: 'fee', secid: 'SBER', account: 'Брокерский', qty: 0, price: 0, value: 0.99, date: '2026-12-05', time: '12:15', status: 1 },
  { id: 'io5', type: 'sell', secid: 'GAZP', account: 'Брокерский', qty: 20, price: 91.5, value: 1830, date: '2026-12-01', time: '16:40', status: 1 }
];
function cloneInvestOps(items) {
  return (items || []).map(function (op) { return Object.assign({}, op); });
}

/* ---------- Состояние прототипа ---------- */
var state = {
  themeMode: 'system',
  variant: 'content',
  screen: 'quickadd',
  tab: 'quickadd',
  settingsReturnTab: 'quickadd',
  notificationsReturnTab: 'quickadd',
  budgetMonth: '2026-12',
  qaSheetAccount: null,
  qaDefaultAccount: 'a1',
  qaDraft: null,
  qaNewCategory: null,
  emptyBoard: { accounts: [], incomes: [], cells: [] },
  tx: { month: '2026-12', view: 'list', filter: 'all', query: '', accountFilter: null, selectedDate: null, sheetRowId: null, dayDate: null },
  an: { period: 'half', custom: null },
  set: { appLock: true, biometric: true, busy: false, lastSync: '24.10.2025 14:00', email: 'user@example.com', ops: 128, quotaUsed: 3, quotaLimit: 15 },
  invest: {
    tab: 'securities',
    query: '',
    type: 'all',
    securityId: null,
    ops: cloneInvestOps(INVEST_DEMO_OPS),
    form: null
  },
  form: null,
  login: { email: 'demo@gopinkmoney.ru', password: 'secret', error: 'Не удалось войти. Проверьте email и пароль.', showPwd: false, loading: false },
  register: { email: '', password: '', passwordConfirm: '', name: '', showPwd: false, showPwd2: false, emailTouched: false, passwordTouched: false, confirmTouched: false, submitted: false, loading: false },
  lock: { entered: '', error: '', attemptsLeft: 5, unlocking: false, stage: '', rejected: false },
  pin: null,
  sheet: null,
  sheetOpen: false,
  dialog: null,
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
  { key: 'invest-securities', label: 'Инвестиции · бумаги' },
  { key: 'invest-stock', label: 'Бумага · акция (SBER)' },
  { key: 'invest-bond', label: 'Бумага · облигация (ОФЗ)' },
  { key: 'invest-rates', label: 'Инвестиции · курсы' },
  { key: 'invest-ops', label: 'Инвестиции · операции' },
  { key: 'invest-form', label: 'Инвестиции · форма' },
  { key: 'notifications', label: 'Уведомления (пусто)' },
  { key: 'form', label: 'Форма операции' },
  { key: 'login', label: 'Вход' },
  { key: 'register', label: 'Регистрация' },
  { key: 'pinsetup-after-login', label: 'Создание кода после входа' },
  { key: 'lock', label: 'Замок' },
  { key: 'pinsetup', label: 'Создание кода' },
  { key: 'account-sheet', label: 'Шторка счёта (Карта)' },
  { key: 'account-edit', label: 'Правка счёта (экран)' },
  { key: 'new-account', label: 'Новый счёт (экран)' },
  { key: 'new-category-expense', label: 'Новый расход (экран)' },
  { key: 'new-category-income', label: 'Новое поступление (экран)' }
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
  else if (active === 'pinsetup') active = state.pinSkip ? 'pinsetup-after-login' : 'pinsetup';
  else if (active === 'login') active = 'login';
  else if (active === 'register') active = 'register';
  else if (active === 'lock') active = 'lock';
  else if (active === 'transactions') active = state.tx.view === 'calendar' ? 'transactions-calendar' : 'transactions';
  else if (active === 'quickadd' && state.sheetOpen && state.sheet && state.sheet.type === 'account') active = 'account-sheet';
  else if (active === 'new-category') active = state.qaNewCategory && state.qaNewCategory.kind === 'income' ? 'new-category-income' : 'new-category-expense';
  else if (active === 'investments') {
    if (state.sheetOpen && state.sheet && state.sheet.type === 'security') {
      var invSheetSec = investFindSecurity(state.invest.securityId);
      active = invSheetSec && invSheetSec.type === 'bond' ? 'invest-bond' : 'invest-stock';
    } else {
      active = state.invest.tab === 'rates' ? 'invest-rates' : (state.invest.tab === 'operations' ? 'invest-ops' : 'invest-securities');
    }
  }
  else if (active === 'invest-form') active = 'invest-form';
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
  closeSheetNow(); closeDialog();
  showBaseScreen(tab);
  renderCurrent();
}
function openSettings() {
  closeSheetNow(); closeDialog();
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
  closeSheetNow(); closeDialog();
  if (TABS.indexOf(state.screen) >= 0) state.notificationsReturnTab = state.screen;
  showBaseScreen('notifications');
}
function closeNotifications() {
  var back = state.notificationsReturnTab;
  if (TABS.indexOf(back) < 0) back = 'quickadd';
  goTab(back);
}
function showLogin() {
  closeSheetNow(); closeDialog();
  state.login = { email: 'demo@gopinkmoney.ru', password: 'secret', error: '', showPwd: false, loading: false };
  showBaseScreen('login');
  renderLogin();
}
function showRegister() {
  closeSheetNow(); closeDialog();
  state.register = { email: '', password: '', passwordConfirm: '', name: '', showPwd: false, showPwd2: false, emailTouched: false, passwordTouched: false, confirmTouched: false, submitted: false, loading: false };
  showBaseScreen('register');
  renderRegister();
}
function showLock() {
  closeSheetNow(); closeDialog();
  state.lock = { entered: '', error: '', attemptsLeft: 5, unlocking: false, stage: '', rejected: false };
  showBaseScreen('lock');
  renderLock();
}
function openPinSetup(returnTo, skip) {
  closeSheetNow(); closeDialog();
  state.pinReturn = returnTo || 'settings';
  state.pinSkip = !!skip;
  $$('.screen').forEach(function (el) {
    el.classList.toggle('active', el.id === 'scr-' + state.pinReturn || el.id === 'scr-pinsetup');
  });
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
  state.pinSkip = false;
  var target = state.pinReturn || 'settings';
  state.pinReturn = null;
  state.screen = target;
  $$('.screen').forEach(function (sc) {
    if (sc.id === 'scr-pinsetup') return;
    sc.classList.toggle('active', sc.id === 'scr-' + target);
  });
  var isTab = TABS.indexOf(target) >= 0;
  if (isTab) state.tab = target;
  $('#toolbar-zone').classList.toggle('hidden', !isTab);
  $$('#ftoolbar .tab').forEach(function (t) {
    t.classList.toggle('active', isTab && t.dataset.tab === target);
  });
  syncPanelActive();
  if (target === 'settings') renderSettings();
  else renderCurrent();
  setTimeout(function () { el.classList.remove('leaving', 'active'); }, 250);
}
function openForm(formState) {
  closeSheetNow(); closeDialog();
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
   (кольцо 44 → имя → значение), drag-пары; выбора счёта тапом нет.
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
  var cls = 'qa-tile';
  var attrs = ' data-ck-id="' + esc(o.id) + '" data-ck-kind="' + o.kind + '"';
  if (o.source) attrs += ' data-ck-source="' + o.source + '" data-ck-name="' + esc(o.name) + '"';
  if (o.target) attrs += ' data-ck-target="' + o.kind + '"';
  if (o.act) attrs += ' data-act="' + o.act + '"';
  return '<div class="' + cls + '"' + attrs + ' style="--c:' + o.color + '" aria-label="' + esc(o.ariaLabel) + '">'
    + '<div class="qa-ring">' + o.ringHtml + '<div class="qa-icon" style="--c:' + o.color + '">' + o.iconHtml + '</div></div>'
    + '<div class="qa-name">' + esc(o.name) + '</div>'
    + '<div class="qa-value' + (o.valueClass ? ' ' + o.valueClass : '') + '">' + esc(o.valueText) + '</div>'
    + '<div class="qa-meta">' + esc(o.metaText || '') + '</div>'
    + (o.extra || '')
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
  var color = 'var(--primary)';
  var isDefault = state.qaDefaultAccount === a.id;
  return qaTileHTML({
    id: a.id, kind: 'account', source: 'account', target: true, name: a.name,
    iconHtml: tbIconHtml(tbIcon(a.icon)),
    color: color, ringHtml: qaRingHTML(null, ''),
    valueText: fmtMoney(a.balance, a.currency),
    ariaLabel: 'Счёт ' + a.name + ', остаток ' + fmtMoney(a.balance, a.currency)
      + (isDefault ? ', по умолчанию' : ''),
    extra: isDefault ? '<span class="qa-star" aria-hidden="true">' + icon('star') + '</span>' : ''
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
    ariaLabel: 'Категория ' + cat.name + ', потрачено ' + fmtMoney(fact)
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
/* Плитка «+» в конце блока: пунктирный контур и пунктирное кольцо с плюсом.
   Подписи нет — в колонке 4 плиток длинный текст обрезается; действие читается
   по контексту блока, а TalkBack получает aria-label «Добавить ...». */
function qaAddTileHTML(kind, label) {
  return '<div class="qa-tile qa-add" data-act="qa-add" data-kind="' + kind + '" aria-label="Добавить: ' + esc(label) + '">'
    + '<div class="qa-add-ring">' + icon('add') + '</div>'
    + '</div>';
}
function qaSectionHTML(key, title, items, rows, renderTile, compact, addLabel) {
  var h = '<div class="qa-section-head"><span class="qa-section-title">' + esc(title) + '</span></div>';
  var cells = items.slice();
  if (addLabel) cells.push({ qaAdd: key, qaAddLabel: addLabel });
  var perPage = 4 * rows;
  var pages = chunk(cells, perPage);
  h += '<div class="qa-strip' + (compact ? ' qa-compact' : '') + '" data-strip="' + key + '">';
  pages.forEach(function (page) {
    h += qaPageHTML(page, function (item) {
      return item && item.qaAdd ? qaAddTileHTML(item.qaAdd, item.qaAddLabel) : renderTile(item);
    }, perPage);
  });
  h += '</div>';
  if (pages.length > 1) {
    h += '<div class="qa-dots" data-dots="' + key + '">';
    pages.forEach(function (_, i) {
      h += '<i' + (i === 0 ? ' class="on"' : '') + ' data-act="qa-dot" data-kind="' + key + '" data-page="' + i + '"></i>';
    });
    h += '</div>';
  }
  return h;
}
function boardData() {
  if (state.variant === 'empty') return state.emptyBoard;
  return { incomes: INCOMES, accounts: ACCOUNTS, cells: CATEGORIES };
}
function boardHTML() {
  var data = boardData();
  return qaSectionHTML('incomes', 'Поступления', data.incomes, 1, incomeTileHTML, true, 'Новое поступление')
    + qaSectionHTML('accounts', 'Счета', data.accounts, 1, accountTileHTML, true, 'Новый счёт')
    + qaSectionHTML('expenses', 'Расходы', data.cells, 2, expenseTileHTML, false, 'Новый расход');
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
    /* Пустая доска: те же три блока с плюс-плитками, чтобы можно было создать первые данные. */
    host.innerHTML = boardHTML();
    bindQuickAddStrips();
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
var qaDrag = { sourceEl: null, source: null, ghost: null, startX: 0, startY: 0, lastX: 0, lastY: 0, active: false, hoverEl: null, hoverTarget: null, hoverKind: null, valid: false, pageStrip: null, pageDir: 0, pageDist: 0 };
/* Листание ленты горизонтальным движением удерживаемой плитки: сдвиг на треть
   страницы влево даёт следующую страницу, вправо — предыдущую. */
var QA_PAGE_TURN_FRACTION = 1 / 3;
function qaResetPageGesture() {
  qaDrag.pageStrip = null;
  qaDrag.pageDir = 0;
  qaDrag.pageDist = 0;
}
function qaPageGestureMove(x, y, dx, dy) {
  if (!qaDrag.active) { qaResetPageGesture(); return; }
  var under = document.elementFromPoint(x, y);
  var strip = under && under.closest ? under.closest('#qa-content .qa-strip') : null;
  if (!strip || strip.children.length < 2) { qaResetPageGesture(); return; }
  if (strip !== qaDrag.pageStrip) {
    qaDrag.pageStrip = strip;
    qaDrag.pageDir = 0;
    qaDrag.pageDist = 0;
    return;
  }
  if (Math.abs(dx) <= Math.abs(dy)) {
    qaDrag.pageDir = 0;
    qaDrag.pageDist = 0;
    return;
  }
  var dir = dx > 0 ? 1 : -1;
  if (dir !== qaDrag.pageDir) {
    qaDrag.pageDir = dir;
    qaDrag.pageDist = 0;
  }
  qaDrag.pageDist += dx;
  var step = strip.clientWidth * QA_PAGE_TURN_FRACTION;
  var turned = false;
  while (Math.abs(qaDrag.pageDist) >= step) {
    qaDrag.pageDist -= dir * step;
    var current = Math.round(strip.scrollLeft / Math.max(1, strip.clientWidth));
    var target = Math.max(0, Math.min(strip.children.length - 1, current - dir));
    if (target !== current) {
      strip.scrollTo({ left: target * strip.clientWidth, behavior: 'smooth' });
      turned = true;
    }
  }
  if (turned) {
    // После остановки прокрутки под тем же пальцем может оказаться другая плитка.
    setTimeout(function () {
      if (qaDrag.active) qaUpdateHover(qaDrag.lastX, qaDrag.lastY);
    }, 360);
  }
}
function onQaPointerDown(e) {
  if (state.screen !== 'quickadd') return;
  if (e.button !== undefined && e.button !== 0) return;
  if (e.target.closest && e.target.closest('[data-act="qa-star"]')) return;
  var item = e.target.closest ? e.target.closest('.qa-tile[data-ck-source]') : null;
  if (!item) return;
  qaDrag.sourceEl = item;
  qaDrag.source = { id: item.dataset.ckId, kind: item.dataset.ckSource, name: item.dataset.ckName };
  qaDrag.startX = e.clientX; qaDrag.startY = e.clientY;
  qaDrag.lastX = e.clientX; qaDrag.lastY = e.clientY;
  qaDrag.active = false;
  qaResetPageGesture();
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
  var moveX = e.clientX - qaDrag.lastX;
  var moveY = e.clientY - qaDrag.lastY;
  qaUpdateHover(e.clientX, e.clientY);
  qaPageGestureMove(e.clientX, e.clientY, moveX, moveY);
  qaDrag.lastX = e.clientX;
  qaDrag.lastY = e.clientY;
  e.preventDefault();
}
function qaUpdateHover(x, y) {
  if (!qaDrag.active) return;
  var prev = qaDrag.hoverEl;
  var under = document.elementFromPoint(x, y);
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
}
function onQaPointerUp(e) {
  window.removeEventListener('pointermove', onQaPointerMove);
  window.removeEventListener('pointerup', onQaPointerUp);
  window.removeEventListener('pointercancel', onQaPointerUp);
  qaResetPageGesture();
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
    openForm(newForm({ kind: 'income', accountId: '', categoryId: source.id }));
  } else if (source.kind === 'account') {
    openAccountSheet(source.id);
  }
}
function tapExpenseTile(id) {
  openForm(newForm({ kind: 'expense', accountId: '', categoryId: id }));
}
function completeQuickAction(kind, source, dst) {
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
  var word = (n10 === 1 && n100 !== 11) ? 'категория' : ((n10 >= 2 && n10 <= 4 && !(n100 >= 12 && n100 <= 14)) ? 'категории' : 'категорий');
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
    ? '<div class="tx-tags tag-chips">' + tagChipItems(row.tags.map(function (t) { return '#' + t; })) + '</div>'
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
      var marks = '';
      if (hasAmounts) {
        amounts = '<span class="amt' + (c.income > 0 ? ' inc' : ' zero') + '">' + esc(incomeText) + '</span>'
          + '<span class="amt' + (c.expense > 0 ? ' exp' : ' zero') + '">' + esc(expenseText) + '</span>';
        if (c.income > 0) marks += '<span class="mark inc"></span>';
        if (c.expense > 0) marks += '<span class="mark exp"></span>';
      } else {
        amounts = '<span class="amt zero">' + esc(incomeText) + '</span>';
      }
      h += '<div class="' + cls + '" data-act="cal-day" data-date="' + c.date + '">'
        + '<span class="num">' + c.day + '</span>' + amounts
        + '<span class="cal-marks" aria-hidden="true">' + marks + '</span></div>';
    });
    h += '</div>';
  });
  h += '</div></div>';
  return h;
}
function fitCalendarCells() {
  var list = $('#tx-list');
  if (!list) return;
  $$('.cal-day', list).forEach(function (cell) {
    var amounts = $$('.amt', cell);
    if (!amounts.length) return;
    cell.classList.remove('is-compact');
    var overflow = amounts.some(function (a) { return a.scrollWidth > a.clientWidth + 0.5; });
    var marks = $('.cal-marks', cell);
    if (overflow && marks && !marks.children.length) {
      amounts.forEach(function (a) {
        var dot = document.createElement('span');
        dot.className = 'mark ' + (a.classList.contains('inc') ? 'inc' : 'exp');
        marks.appendChild(dot);
      });
    }
    cell.classList.toggle('is-compact', overflow);
  });
}
function monthStripHTML(selected, act) {
  var sp = parseISO(selected + '-01');
  var idx = MONTH_KEYS.indexOf(selected);
  if (idx < 0) idx = 3;
  var action = act || 'tx-month';
  var items = MONTH_KEYS.map(function (key, i) {
    var p = parseISO(key + '-01');
    var on = key === selected;
    var year = (p.y !== sp.y) ? '<span class="ms-year">' + p.y + '</span>' : '';
    return '<div class="ms-item' + (on ? ' on' : '') + '" data-act="' + action + '" data-month="' + key + '">'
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
  return monthStripHTML(state.tx.month)
    + '<div class="search' + (q ? ' has-value' : '') + '" id="tx-search-wrap">'
    + '<span class="lead">' + icon('search') + '</span>'
    + '<input id="tx-search" data-input="tx-search" type="text" placeholder="Поиск операций…" value="' + esc(q) + '" autocomplete="off" spellcheck="false">'
    + '<button class="clear" data-act="tx-search-clear" title="Очистить">' + icon('close') + '</button>'
    + '</div>'
    + '<div class="tx-head"><div class="chips">' + chips + '</div></div>'
    + accountChip;
}
function monthDir(oldMonth, newMonth) {
  var a = MONTH_KEYS.indexOf(oldMonth), b = MONTH_KEYS.indexOf(newMonth);
  return b > a ? 1 : b < a ? -1 : 0;
}
function setMonthPageClass(el, dir) {
  if (!el) return;
  el.classList.remove('month-next', 'month-prev');
  if (!dir) return;
  void el.offsetWidth;
  el.classList.add(dir > 0 ? 'month-next' : 'month-prev');
}
function renderTransactions(dir) {
  var view = state.tx.view;
  var err = state.variant === 'error';
  var btn = $('#tx-view-btn');
  btn.innerHTML = icon(view === 'calendar' ? 'list' : 'calendar_month');
  btn.title = view === 'calendar' ? 'Показать списком' : 'Показать календарь';
  btn.style.display = err ? 'none' : '';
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
    fitCalendarCells();
  } else {
    list.innerHTML = txGroupsHTML(txGroups());
  }
  setMonthPageClass(list, dir);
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
   «Лимиты категорий» (все позиции с выполнением >75%). Пустой месяц — Content с пустым состоянием.
   ============================================================ */
function shiftBudgetMonth(delta) {
  var month = state.budgetMonth || '2026-12';
  var i = MONTH_KEYS.indexOf(month);
  if (i < 0) return;
  var n = i + delta;
  if (n < 0 || n >= MONTH_KEYS.length) return;
  state.budgetMonth = MONTH_KEYS[n];
  renderBudget(delta);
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
function renderBudget(dir) {
  var host = $('#bud-content');
  var month = state.budgetMonth || '2026-12';
  var data = BUDGET[month] || null;
  var nav = monthStripHTML(month, 'budget-month-select');
  var pageClass = dir > 0 ? ' month-next' : dir < 0 ? ' month-prev' : '';
  if (state.variant === 'error') {
    host.innerHTML = nav + '<div class="month-page' + pageClass + '"><div class="state-block" style="min-height:420px"><div>Нет связи с сервером. Проверьте интернет и повторите.</div><button class="btn filled" data-act="variant-retry">Повторить</button></div></div>';
    return;
  }
  if (!data || state.variant === 'empty' || !data.limits || !data.limits.length) {
    host.innerHTML = nav + '<div class="month-page' + pageClass + '">' + budgetEmptyHTML(month) + '</div>';
    return;
  }
  var hot = data.limits.filter(function (item) {
    return item.plan > 0 && Math.round(item.fact / item.plan * 100) > 75;
  }).sort(function (a, b) {
    var overA = a.fact > a.plan ? 1 : 0, overB = b.fact > b.plan ? 1 : 0;
    if (overA !== overB) return overB - overA;
    var pa = Math.round(a.fact / a.plan * 100), pb = Math.round(b.fact / b.plan * 100);
    if (pa !== pb) return pb - pa;
    return b.fact - a.fact;
  });
  var top = hot.map(budgetLimitHTML).join('');
  var limits = hot.length
    ? '<div class="budget-section-head"><span class="budget-section-title">Лимиты категорий</span></div>' + top
    : '';
  var alert = data.alerts && data.alerts.length ? budgetAlertHTML(data.alerts[0]) : '';
  host.innerHTML = nav
    + '<div class="month-page' + pageClass + '">'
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
    + limits
    + '</div>';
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
  var hintChecks = 'Лимит проверок — ' + pluralChecks(s.quotaLimit) + ' в сутки.';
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
  var syncCard = '<div class="card">'
    + '<button class="btn filled block' + (s.busy ? ' loading' : '') + '" data-act="set-sync">' + (s.busy ? '' : icon('refresh')) + 'Синхронизировать сейчас</button></div>';
  var dataCard = '<div class="card"><div class="section-header">Данные</div><div class="spacer-8"></div>'
    + '<button class="btn outlined block" data-act="set-csv">' + icon('download') + 'Выгрузить CSV</button></div>';
  var investments = '<div class="card"><div class="card-head">' + oicon('trending_up') + '<span class="section-header">Инвестиции</span></div><div class="spacer-8"></div>'
    + '<button class="btn outlined block" data-act="open-investments">Открыть инвестиции</button></div>';
  var logout = '<button class="btn outlined danger block" data-act="set-logout">' + icon('logout') + 'Выйти из аккаунта</button>';
  host.innerHTML = '<div class="stack">' + account + investments + appearance + receipts + security + syncCard + dataCard + logout + '</div>';
}

/* ============================================================
   ИНВЕСТИЦИИ (задача #275: GoPinkMoney, макет до кода)
   ============================================================ */
function investFmtNumber(value, maxDec) {
  var n = Number(value);
  if (!isFinite(n)) return '—';
  var abs = Math.abs(n);
  var s = abs.toFixed(maxDec);
  s = s.replace(/(\.\d*?)0+$/, '$1').replace(/\.$/, '');
  var parts = s.split('.');
  parts[0] = group(parts[0]);
  var sign = n < 0 && Number(s) !== 0 ? MINUS : '';
  return sign + parts[0] + (parts[1] ? ',' + parts[1] : '');
}
function investFmtSigned(value, maxDec) {
  var n = Number(value);
  if (!isFinite(n)) return '—';
  if (n > 0) return '+' + investFmtNumber(n, maxDec);
  if (n < 0) return investFmtNumber(n, maxDec);
  return '0';
}
function investFmtRate(value) {
  return investFmtNumber(value, Math.abs(Number(value)) >= 1 ? 4 : 6);
}
function investChangeClass(value) {
  return Number(value) > 0 ? 'invest-up' : (Number(value) < 0 ? 'invest-down' : 'invest-flat');
}
function investFindSecurity(secid) {
  return INVEST_SECURITIES.filter(function (s) { return s.secid === secid; })[0] || null;
}
function investFindQuote(secid) { return INVEST_QUOTES[secid] || null; }
function investTypeLabel(type) { return INVEST_TYPE_LABELS[type] || type || '—'; }
function investOpInfo(type) {
  return INVEST_OP_TYPES.filter(function (t) { return t.key === type; })[0]
    || { key: type, label: type, icon: 'notes', flow: 'exp' };
}
function investFilteredSecurities() {
  var inv = state.invest;
  var q = inv.query.trim().toLowerCase();
  return INVEST_SECURITIES.filter(function (s) {
    if (inv.type !== 'all' && s.type !== inv.type) return false;
    if (!q) return true;
    return s.secid.toLowerCase().indexOf(q) >= 0 || s.shortname.toLowerCase().indexOf(q) >= 0;
  });
}
function investActiveOps() {
  return state.invest.ops.filter(function (op) { return op.status === 1; })
    .slice()
    .sort(function (a, b) {
      var ka = a.date + ' ' + a.time;
      var kb = b.date + ' ' + b.time;
      return ka < kb ? 1 : (ka > kb ? -1 : 0);
    });
}
function investOpSubtitle(op) {
  var parts = [];
  if (op.type === 'buy' || op.type === 'sell') {
    parts.push(investFmtNumber(op.qty, 2) + ' × ' + investFmtNumber(op.price, 3));
  }
  if (op.account) parts.push(op.account);
  parts.push(fmtDateShort(op.date) + ' ' + op.time);
  return parts.join(' · ');
}
function investOpAmountText(op) {
  var info = investOpInfo(op.type);
  var prefix = info.flow === 'inc' ? '+' : MINUS;
  return prefix + fmtMoney(Math.abs(Number(op.value) || 0));
}
function investEmpty(title, hint, iconName) {
  return '<div class="card"><div class="state-block invest-empty">' + oicon(iconName || 'info')
    + '<div>' + esc(title) + '</div>'
    + (hint ? '<div class="state-hint">' + esc(hint) + '</div>' : '') + '</div></div>';
}
function openInvestFromSettings() {
  closeSheetNow(); closeDialog();
  state.variant = 'content';
  state.invest.tab = 'securities';
  state.invest.query = '';
  state.invest.type = 'all';
  state.invest.securityId = null;
  showBaseScreen('investments');
  renderInvestments();
  syncPanelActive();
}
function closeInvestments() {
  closeSheetNow(); closeDialog();
  state.variant = 'content';
  showBaseScreen('settings');
  renderSettings();
  syncPanelActive();
}
function renderInvestments() {
  var host = $('#invest-content');
  if (!host) return;
  var tabs = [
    { key: 'securities', label: 'Бумаги' },
    { key: 'rates', label: 'Курс валюты' },
    { key: 'operations', label: 'Операции' }
  ];
  var h = '<div class="segmented invest-tabs">' + tabs.map(function (t) {
    return '<button class="seg-btn' + (state.invest.tab === t.key ? ' sel' : '') + '" data-act="invest-tab" data-tab="' + t.key + '">' + t.label + '</button>';
  }).join('') + '</div>';
  if (state.variant === 'error') {
    h += '<div class="invest-banner">' + icon('error_outline') + '<span>Нет связи с сервером. Показаны сохранённые данные.</span></div>';
  }
  h += '<div id="invest-body"></div>';
  host.innerHTML = h;
  renderInvestBody();
}
function renderInvestBody() {
  var host = $('#invest-body');
  if (!host) return;
  host.classList.toggle('invest-body-fill', state.invest.tab === 'operations');
  if (state.invest.tab === 'rates') {
    host.innerHTML = renderInvestRatesTab();
  } else if (state.invest.tab === 'operations') {
    host.innerHTML = renderInvestOperationsTab();
  } else {
    host.innerHTML = renderInvestSecuritiesTab();
    renderInvestSecuritiesResults();
  }
}
function renderInvestSecuritiesTab() {
  if (state.variant === 'empty') {
    return investEmpty('Бумаг пока нет', '', 'search');
  }
  var h = '<div class="search' + (state.invest.query ? ' has-value' : '') + '" id="invest-search-wrap">'
    + '<span class="lead">' + icon('search') + '</span>'
    + '<input id="invest-search" data-input="invest-search" type="text" placeholder="Поиск по тикеру или названию" value="' + esc(state.invest.query) + '" autocomplete="off" spellcheck="false">'
    + '<button class="clear" data-act="invest-search-clear" title="Очистить">' + icon('close') + '</button>'
    + '</div>';
  h += '<div id="invest-securities-results"></div>';
  return h;
}
function renderInvestSecuritiesResults() {
  var host = $('#invest-securities-results');
  if (!host) return;
  var chips = '<div class="chips">' + INVEST_FILTERS.map(function (f) {
    return '<button class="chip' + (state.invest.type === f.key ? ' sel' : '') + '" data-act="invest-type" data-type="' + f.key + '">' + f.label + '</button>';
  }).join('') + '</div>';
  var items = investFilteredSecurities();
  var body;
  if (!items.length) {
    body = '<div class="state-block invest-empty">' + oicon('search') + '<div>Ничего не найдено</div><div class="state-hint">Измените запрос или фильтр.</div></div>';
  } else {
    body = '<div class="card">' + items.map(function (sec) {
      var q = investFindQuote(sec.secid);
      var cls = q ? investChangeClass(q.change) : 'invest-flat';
      var change = q ? investFmtSigned(q.change, 3) + ' (' + investFmtSigned(q.changePct, 2) + '%)' : '—';
      return '<button class="invest-row" data-act="invest-open" data-secid="' + esc(sec.secid) + '">'
        + '<span class="invest-main"><span class="invest-ticker">' + esc(sec.secid) + '</span><span class="invest-name">' + esc(sec.shortname) + '</span></span>'
        + '<span class="invest-side"><span class="invest-price">' + (q ? investFmtNumber(q.value, 3) : '—') + '</span>'
        + '<span class="invest-change ' + cls + '">' + esc(change) + '</span></span></button>';
    }).join('') + '</div>';
  }
  host.innerHTML = chips + body;
}
function renderInvestRatesTab() {
  if (state.variant === 'empty') {
    return investEmpty('Курсов пока нет', '', 'info');
  }
  var h = '<div class="card">' + INVEST_RATES.map(function (r) {
    return '<div class="rate-row"><div class="rate-code">' + esc(r[0]) + '</div>'
      + '<div class="rate-value">' + esc(investFmtRate(r[1])) + ' ₽</div></div>';
  }).join('') + '</div>';
  return h;
}
function renderInvestOperationsTab() {
  var ops = state.variant === 'empty' ? [] : investActiveOps();
  var add = '<button class="fab" data-act="invest-op-add" aria-label="Добавить операцию">' + icon('add') + '</button>';
  if (!ops.length) {
    return '<div class="invest-ops invest-ops-empty">'
      + '<div class="invest-ops-empty-text">Пока нет операций</div>'
      + add + '</div>';
  }
  var h = '<div class="invest-ops">'
    + '<div class="invest-ops-add">' + add + '</div>'
    + '<div class="card">';
  ops.forEach(function (op) {
    var info = investOpInfo(op.type);
    h += '<button class="invest-op-row" data-act="invest-op-open" data-id="' + esc(op.id) + '">'
      + '<span class="invest-op-ico">' + oicon(info.icon) + '</span>'
      + '<span class="invest-op-main"><span class="invest-op-title">' + esc(info.label + ' · ' + op.secid) + '</span>'
      + '<span class="invest-op-sub">' + esc(investOpSubtitle(op)) + '</span></span>'
      + '<span class="invest-op-amount">' + esc(investOpAmountText(op)) + '</span></button>';
  });
  h += '</div></div>';
  return h;
}
function openInvestSecurity(secid) {
  var sec = investFindSecurity(secid);
  if (!sec) return;
  closeSheetNow(); closeDialog();
  state.invest.tab = 'securities';
  state.invest.securityId = secid;
  showBaseScreen('investments');
  renderInvestments();
  openSheet('security', { secid: secid });
}
function investSecuritySheetHTML(secid) {
  var sec = investFindSecurity(secid);
  if (!sec) return investEmpty('Бумага не найдена', 'Вернитесь к списку и выберите другую бумагу.', 'info');
  var q = investFindQuote(sec.secid);
  var change = q ? investFmtSigned(q.change, 3) + ' (' + investFmtSigned(q.changePct, 2) + '%)' : '—';
  var priceLabel = sec.type === 'index' ? 'Значение' : 'Цена';
  var h = '<div class="sheet-title">' + esc(sec.secid) + '</div><div class="spacer-8"></div>'
    + '<div class="card invest-hero"><div class="invest-hero-name">' + esc(sec.shortname) + '</div><div class="spacer-8"></div>'
    + '<div class="tag-chips"><span class="tag-chip">' + esc(investTypeLabel(sec.type)) + '</span></div>'
    + '<div class="section-header">' + esc(priceLabel) + '</div>'
    + '<div class="invest-hero-price">' + (q ? investFmtNumber(q.value, 3) : '—') + '</div>'
    + '<div class="invest-hero-change ' + (q ? investChangeClass(q.change) : 'invest-flat') + '">' + esc(change) + '</div></div>';
  if (sec.type === 'bond') {
    h += '<div class="spacer-8"></div><div class="card">' + kv('НКД', q ? esc(fmtMoney(q.accruedint)) : '—')
      + kv('Тип облигации', esc(sec.bondType || '—')) + '</div>';
  }
  return h;
}
function openInvestForm(op) {
  closeSheetNow(); closeDialog();
  state.invest.tab = 'operations';
  if (op) {
    state.invest.form = {
      mode: 'edit', id: op.id, type: op.type, secid: op.secid, account: op.account,
      qty: formatAmountInput(op.qty), price: formatAmountInput(op.price), value: formatAmountInput(op.value),
      date: op.date, time: op.time, error: '', saving: false
    };
  } else {
    state.invest.form = {
      mode: 'new', id: null, type: 'buy', secid: 'SBER', account: 'Брокерский',
      qty: '10', price: '270', value: '2700', date: TODAY, time: '14:30', error: '', saving: false
    };
  }
  showBaseScreen('invest-form');
  renderInvestForm();
  syncPanelActive();
}
function closeInvestForm() {
  state.invest.form = null;
  state.invest.tab = 'operations';
  showBaseScreen('investments');
  renderInvestments();
  syncPanelActive();
}
function renderInvestForm() {
  var f = state.invest.form;
  var host = $('#invest-form-content');
  var title = $('#invest-form-title');
  var actions = $('#invest-form-actions');
  if (!f || !host) return;
  var editing = f.mode === 'edit';
  if (title) title.textContent = editing ? 'Изменить операцию' : 'Новая операция';
  if (actions) actions.innerHTML = editing ? '<button class="icon-btn" data-act="invest-form-delete" title="Удалить" aria-label="Удалить">' + icon('delete_outline') + '</button>' : '';
  var types = '<div class="segmented invest-form-kinds">' + INVEST_OP_TYPES.map(function (t) {
    return '<button class="seg-btn' + (f.type === t.key ? ' sel' : '') + '" data-act="invest-form-type" data-type="' + t.key + '">' + t.label + '</button>';
  }).join('') + '</div>';
  var sec = investFindSecurity(f.secid);
  var secLabel = sec ? (sec.secid + ' · ' + sec.shortname) : 'Выберите бумагу';
  var h = types;
  h += '<div class="tf-select" data-act="invest-pick-security"><span class="ico">' + oicon('trending_up') + '</span>'
    + '<span class="main"><span class="label">Бумага</span><span class="value' + (sec ? '' : ' ph') + '">' + esc(secLabel) + '</span></span></div>';
  h += '<div class="fgroup"><div class="tf-field-label">Счёт</div><div class="tf-field"><input id="invest-account" data-input="invest-account" type="text" value="' + esc(f.account || '') + '" placeholder="Например, Брокерский" autocomplete="off"></div></div>';
  if (f.type === 'buy' || f.type === 'sell') {
    h += '<div class="invest-field-row"><div class="fgroup"><div class="tf-field-label">Количество</div><div class="tf-field"><input id="invest-qty" data-input="invest-qty" type="text" inputmode="decimal" value="' + esc(f.qty) + '" placeholder="0"></div></div>'
      + '<div class="fgroup"><div class="tf-field-label">Цена</div><div class="tf-field"><input id="invest-price" data-input="invest-price" type="text" inputmode="decimal" value="' + esc(f.price) + '" placeholder="0"></div></div></div>';
  }
  h += '<div class="fgroup"><div class="tf-field-label">Сумма</div><div class="tf-field"><span class="pre">₽</span><input id="invest-value" data-input="invest-value" type="text" inputmode="decimal" value="' + esc(f.value) + '" placeholder="0"></div></div>';
  h += '<div class="invest-field-row">';
  h += '<div class="fgroup"><div class="tf-field-label">Дата</div><div class="tf-field sel" data-act="invest-form-date-open"><span class="ico">' + icon('calendar_month') + '</span><span class="val">' + esc(fmtDateShort(f.date)) + '</span></div></div>';
  h += '<div class="fgroup"><div class="tf-field-label">Время</div><div class="tf-field"><input id="invest-time" data-input="invest-time" type="text" inputmode="numeric" value="' + esc(f.time) + '" placeholder="ЧЧ:ММ" maxlength="5"></div></div>';
  h += '</div>';
  if (f.error) h += '<div class="err-text" id="invest-form-err">' + esc(f.error) + '</div>';
  h += '<button class="btn filled block tf-cta' + (f.saving ? ' loading' : '') + '" data-act="invest-form-save"' + (f.saving ? ' disabled' : '') + '>' + (editing ? 'Сохранить изменения' : 'Сохранить операцию') + '</button>';
  host.innerHTML = h;
}
function saveInvestForm() {
  var f = state.invest.form;
  if (!f || f.saving) return;
  var err = null;
  if (f.type !== 'buy' && f.type !== 'sell' && f.type !== 'dividend' && f.type !== 'fee') err = 'Выберите тип операции';
  if (!err && !investFindSecurity(f.secid)) err = 'Выберите бумагу';
  if (!err && !f.account.trim()) err = 'Укажите счёт';
  var value = parseAmountInput(f.value);
  if (!err && (value == null || value <= 0)) err = 'Введите сумму больше нуля';
  var qty = parseAmountInput(f.qty || '0');
  var price = parseAmountInput(f.price || '0');
  if (!err && (f.type === 'buy' || f.type === 'sell')) {
    if (qty == null || qty <= 0) err = 'Введите количество больше нуля';
    else if (price == null || price <= 0) err = 'Введите цену больше нуля';
  }
  if (!err && !/^\d{4}-\d{2}-\d{2}$/.test(f.date)) err = 'Выберите дату';
  if (!err && !/^\d{2}:\d{2}$/.test(f.time)) err = 'Введите время в формате ЧЧ:ММ';
  if (err) { f.error = err; renderInvestForm(); return; }
  f.error = '';
  f.saving = true;
  renderInvestForm();
  setTimeout(function () {
    if (state.invest.form !== f) return;
    var valueNum = parseAmountInput(f.value);
    var qtyNum = (f.type === 'buy' || f.type === 'sell') ? parseAmountInput(f.qty) : 0;
    var priceNum = (f.type === 'buy' || f.type === 'sell') ? parseAmountInput(f.price) : 0;
    var wasEdit = f.mode === 'edit';
    if (wasEdit) {
      var existing = state.invest.ops.filter(function (op) { return op.id === f.id; })[0];
      if (existing) {
        existing.type = f.type; existing.secid = f.secid; existing.account = f.account.trim();
        existing.qty = qtyNum; existing.price = priceNum; existing.value = valueNum;
        existing.date = f.date; existing.time = f.time;
      }
    } else {
      state.invest.ops.push({
        id: 'io' + Date.now(), type: f.type, secid: f.secid, account: f.account.trim(),
        qty: qtyNum, price: priceNum, value: valueNum, date: f.date, time: f.time, status: 1
      });
    }
    state.invest.form = null;
    state.invest.tab = 'operations';
    showBaseScreen('investments');
    renderInvestments();
    showSnack(wasEdit ? 'Операция сохранена — изменения уйдут на сервер' : 'Операция сохранена — уйдёт на сервер при синхронизации');
  }, 420);
}
function requestInvestDelete() {
  var f = state.invest.form;
  if (!f || f.mode !== 'edit') return;
  openConfirm({
    title: 'Удалить операцию?',
    text: 'Операция будет помечена удалённой (STATUS = 0) и уйдёт на сервер при синхронизации.',
    confirmLabel: 'Удалить', destructive: true,
    onConfirm: function () {
      var op = state.invest.ops.filter(function (x) { return x.id === f.id; })[0];
      if (op) op.status = 0;
      state.invest.form = null;
      state.invest.tab = 'operations';
      showBaseScreen('investments');
      renderInvestments();
      showSnack('Операция помечена удалённой');
    }
  });
}
function investSecurityPickerHTML() {
  var selected = state.invest.form ? state.invest.form.secid : '';
  var rows = INVEST_SECURITIES.map(function (sec) {
    var q = investFindQuote(sec.secid);
    return '<button class="fp-row' + (selected === sec.secid ? ' sel' : '') + '" data-act="invest-sec-pick" data-secid="' + esc(sec.secid) + '">'
      + '<span class="ico">' + oicon('trending_up') + '</span>'
      + '<span class="fp-name">' + esc(sec.secid + ' · ' + sec.shortname) + '</span>'
      + '<span class="fp-amount">' + (q ? investFmtNumber(q.value, 3) : '—') + '</span></button>';
  }).join('');
  return '<div class="fp-title">Выберите бумагу</div><div class="fp-divider"></div><div class="fp-list invest-security-pick">' + rows + '</div>';
}
function renderInvestSearchOnly() {
  var wrap = $('#invest-search-wrap');
  if (wrap) wrap.classList.toggle('has-value', state.invest.query !== '');
  renderInvestSecuritiesResults();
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
  var defaultAcc = ACCOUNTS.filter(function (a) { return a.id === state.qaDefaultAccount; })[0];
  var firstAccount = defaultAcc ? defaultAcc.id : (ACCOUNTS[0] ? ACCOUNTS[0].id : '');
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
function tagChipItems(labels) {
  return labels.map(function (t) { return '<span class="tag-chip">' + esc(t) + '</span>'; }).join('');
}
function removableTagChipHTML(name) {
  return '<span class="tag-chip tag-chip-removable">' + esc(name)
    + '<button class="tag-x" data-act="tag-remove" data-name="' + esc(name) + '" aria-label="Убрать метку ' + esc(name) + '">'
    + icon('close') + '</button></span>';
}
function tagFieldValueHTML(names) {
  if (!names.length) return '<span class="val ph">Не выбрано</span>';
  return '<span class="val tag-val"><span class="tag-chips">' + names.map(removableTagChipHTML).join('') + '</span></span>';
}
function formCategoryLabel(f, line) {
  if (!line) return '';
  return line.subcategoryId || 'Без подкатегории';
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
function formPickerTitle(picker, s) {
  if (picker === 'account') return 'Счёт';
  if (picker === 'destination') return 'На счёт';
  if (picker === 'category') return 'Категория';
  if (picker === 'currency') return 'Валюта';
  if (picker === 'account-kind') return 'Тип счёта';
  if (picker === 'account-currency') return 'Валюта';
  if (picker === 'tags') return 'Метки';
  if (picker === 'line-category') return s && s.browseAll ? 'Категория' : 'Подкатегория';
  return '';
}
function formPickerRows(s) {
  var f = state.form;
  var picker = s.picker;
  if (picker === 'account-kind') {
    var kindDraft = state.qaDraft || {};
    return ACCOUNT_KINDS.map(function (x) {
      return {
        label: x[1], value: x[0], selected: (kindDraft.kind || 'other') === x[0],
        icon: accountKindIcon(x[0])
      };
    });
  }
  if (picker === 'account-currency') {
    var currencyDraft = state.qaDraft || {};
    return [['RUB', 'RUB · ₽'], ['EUR', 'EUR · €'], ['USD', 'USD · $']].map(function (x) {
      return {
        label: x[1], value: x[0], selected: (currencyDraft.currency || 'RUB') === x[0],
        icon: esc(symbol(x[0]))
      };
    });
  }
  if (picker === 'account') {
    return ACCOUNTS.map(function (a) {
      return {
        label: a.name, value: a.id, selected: f.accountId === a.id,
        icon: tbIconHtml(tbIcon(a.icon)),
        trailing: fmtMoney(a.balance, a.currency)
      };
    });
  }
  if (picker === 'destination') {
    return ACCOUNTS.map(function (a) {
      return {
        label: a.name, value: a.id, selected: f.destinationId === a.id,
        icon: tbIconHtml(tbIcon(a.icon)),
        trailing: fmtMoney(a.balance, a.currency)
      };
    });
  }
  if (picker === 'category') {
    var list = f.kind === 'income' ? INCOMES : CATEGORIES;
    return list.map(function (c) {
      return {
        label: c.name, value: c.id, selected: f.categoryId === c.id,
        icon: oicon(c.icon)
      };
    });
  }
  if (picker === 'currency') {
    return [['RUB', 'Рубль'], ['USD', 'Доллар'], ['EUR', 'Евро']].map(function (x) {
      return {
        label: x[1], value: x[0], selected: ((f.currency) || 'RUB') === x[0],
        icon: esc(symbol(x[0]))
      };
    });
  }
  if (picker === 'tags') {
    return TAGS.map(function (t) {
      return {
        label: t.name, value: t.id, selected: !!f.selectedTags[t.id],
        icon: oicon('sell')
      };
    });
  }
  if (picker === 'line-category') {
    var line = f ? findLine(f, s.line) : null;
    if (!line) return [];
    if (f.kind === 'income') {
      return INCOMES.map(function (c) {
        return {
          label: c.name, value: 'cat:' + c.id,
          selected: (line.categoryId || f.categoryId) === c.id,
          icon: oicon(c.icon)
        };
      });
    }
    var currentId = line.categoryId || f.categoryId;
    if (s.browseAll) {
      var mainCat = currentId ? findCategory('expense', currentId) : null;
      var all = [{
        label: mainCat ? mainCat.name : 'Назад', value: '__back__',
        icon: icon('arrow_back')
      }];
      CATEGORIES.forEach(function (c) {
        all.push({
          label: c.name, value: 'cat:' + c.id, selected: currentId === c.id,
          icon: oicon(c.icon)
        });
      });
      return all;
    }
    var pickId = s.pickCategoryId || currentId;
    var cat = pickId ? findCategory('expense', pickId) : null;
    var items = [];
    if (s.allowCategoryChange) {
      items.push({
        label: 'Другая категория…', value: '__other__',
        icon: icon('swap_horiz')
      });
    }
    if (cat) {
      items.push({
        label: 'Без подкатегории', value: 'sub:', selected: !line.subcategoryId,
        icon: oicon(cat.icon)
      });
      (SUBCATS[pickId] || []).forEach(function (name) {
        items.push({
          label: name, value: 'sub:' + name, selected: line.subcategoryId === name,
          icon: oicon(cat.icon)
        });
      });
    }
    return items;
  }
  return [];
}
function formPickerHTML() {
  var s = state.sheet;
  if (!s || s.type !== 'form-picker') return '';
  var rows = formPickerRows(s);
  var h = '<div class="fp-title">' + esc(formPickerTitle(s.picker, s)) + '</div>'
    + '<div class="fp-divider"></div><div class="fp-list">';
  rows.forEach(function (r) {
    h += '<button class="fp-row' + (r.selected ? ' sel' : '') + '" data-act="form-pick-pick" data-value="' + esc(r.value) + '">'
      + '<span class="ico">' + r.icon + '</span>'
      + '<span class="fp-name">' + esc(r.label) + '</span>'
      + (r.trailing ? '<span class="fp-amount">' + esc(r.trailing) + '</span>' : '') + '</button>';
  });
  return h + '</div>';
}
function openFormPicker(picker, lineKey) {
  var f = state.form;
  var payload = {
    picker: picker, line: lineKey || null, browseAll: false, pickCategoryId: null,
    allowCategoryChange: picker === 'line-category' && !!(f && (f.receipt || f.splitId))
  };
  if (picker === 'line-category' && f) {
    var line = findLine(f, lineKey);
    payload.pickCategoryId = line ? (line.categoryId || f.categoryId) : f.categoryId;
  }
  openSheet('form-picker', payload);
}
function formPickerPick(value) {
  var s = state.sheet;
  if (!s || s.type !== 'form-picker') return;
  var picker = s.picker;
  var accountDraft = state.qaDraft;
  if (picker === 'account-kind' && accountDraft) {
    accountDraft.kind = value;
    closeSheetNow();
    renderAccountDraft();
    return;
  }
  if (picker === 'account-currency' && accountDraft) {
    accountDraft.currency = value;
    closeSheetNow();
    renderAccountDraft();
    return;
  }
  var f = state.form;
  if (!f) return;
  if (picker === 'account') { f.accountId = value; closeSheetNow(); renderForm(); return; }
  if (picker === 'destination') { f.destinationId = value; closeSheetNow(); renderForm(); return; }
  if (picker === 'category') { f.categoryId = value; f.customCategory = null; closeSheetNow(); renderForm(); return; }
  if (picker === 'currency') { f.currency = value; closeSheetNow(); renderForm(); return; }
  if (picker === 'tags') {
    if (f.selectedTags[value]) delete f.selectedTags[value]; else f.selectedTags[value] = true;
    renderForm();
    renderSheet();
    return;
  }
  if (picker === 'line-category') {
    var line = findLine(f, s.line);
    if (!line) { closeSheetNow(); return; }
    if (value === '__other__') { s.browseAll = true; renderSheet(); return; }
    if (value === '__back__') { s.browseAll = false; s.pickCategoryId = null; renderSheet(); return; }
    if (value.indexOf('sub:') === 0) {
      var pickId = s.pickCategoryId || line.categoryId || f.categoryId;
      line.categoryId = pickId === f.categoryId ? '' : pickId;
      line.subcategoryId = value.slice(4);
      closeSheetNow(); renderForm();
    } else if (value.indexOf('cat:') === 0) {
      var cid = value.slice(4);
      if (f.kind !== 'income' && (SUBCATS[cid] || []).length > 0) {
        s.pickCategoryId = cid;
        s.browseAll = false;
        renderSheet();
      } else {
        line.categoryId = cid === f.categoryId ? '' : cid;
        line.subcategoryId = '';
        closeSheetNow(); renderForm();
      }
    }
  }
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
function amountRateColHTML(cur, total) {
  if (cur === 'RUB') return '';
  var rate = CURRENCY_RATES[cur] || 1;
  return '<div class="tf-rate-col">'
    + (total > 0 ? '<div class="tf-rate">' + esc(fmtMoney(total * rate)) + '</div>' : '')
    + '<div class="tf-rate">1 ' + esc(symbol(cur)) + ' = ' + esc(fmtMoney(rate)) + '</div>'
    + '</div>';
}
function renderExpenseFormHTML(f) {
  var acc = f.accountId ? findAccount(f.accountId) : null;
  var cat = f.categoryId ? findCategory('expense', f.categoryId) : null;
  var catName = cat ? cat.name : (f.customCategory ? f.customCategory.name : '');
  var catIcon = cat ? cat.icon : (f.customCategory ? f.customCategory.icon : 'sell');
  var kinds = [{ k: 'expense', l: 'Расход' }, { k: 'income', l: 'Доход' }, { k: 'transfer', l: 'Перевод' }];
  var h = '<div class="segmented form-kinds">' + kinds.map(function (x) {
    return '<button class="seg-btn' + (f.kind === x.k ? ' sel' : '') + '" data-act="form-kind" data-kind="' + x.k + '">' + x.l + '</button>';
  }).join('') + '</div>';
  var total = formTotal(f);
  var cur = f.currency || 'RUB';
  var currencyBtn = '<button class="tf-currency" data-act="form-pick" data-pick="currency" aria-label="Валюта">'
    + '<span>' + esc(symbol(cur)) + '</span></button>';
  var rateCol = amountRateColHTML(cur, total);
  var line = f.lines.length === 1 ? f.lines[0] : null;
  if (line) {
    h += '<div class="card tf-amount-card"><div class="tf-amount-row">' + currencyBtn
      + '<input id="f-amount" data-input="line-amount" data-line="' + esc(line.key) + '" inputmode="text" autocomplete="off" value="' + esc(line.amount || '') + '">'
        + rateCol + '</div></div>';
  } else {
    h += '<div class="card tf-amount-card"><div class="tf-amount-row">' + currencyBtn
      + '<span class="tf-amount-total tnum" data-total="1">' + esc(fmtAmountNumber(total, cur)) + '</span>'
      + rateCol + '</div></div>';
  }
  h += '<div class="tf-select" data-act="form-pick" data-pick="account">'
    + '<span class="ico">' + oicon('credit_card') + '</span>'
    + '<span class="main">' + (acc ? '<span class="value">' + esc(acc.name) + '</span>' : '')
    + '</span>'
    + '</div>';
  h += '<div class="tf-select" data-act="form-pick" data-pick="category">'
    + '<span class="ico">' + oicon(catIcon) + '</span>'
    + '<span class="main">' + (catName ? '<span class="value">' + esc(catName) + '</span>' : '')
    + '</span>'
    + '</div>';
  h += '<div><div class="tf-field-label">Дата</div>'
    + '<div class="tf-field sel" data-act="form-date-open">'
    + '<span class="ico">' + icon('calendar_month') + '</span>'
    + '<span class="val">' + esc(fmtDateLong(f.date)) + '</span>'
    + '<span class="tf-toggle" data-act="form-date-toggle">' + (f.date === TODAY ? 'Вчера' : 'Сегодня') + '</span>'
    + '</div></div>';
  if (f.mode === 'new') h += renderReceiptBlockHTML(f);
  h += renderLinesBlockHTML(f);
  var tagNames = selectedTagNames(f);
  h += '<div><div class="tf-field-label">Метки</div>'
    + '<div class="tf-field sel" data-act="form-pick" data-pick="tags">'
    + '<span class="ico">' + oicon('sell') + '</span>'
    + tagFieldValueHTML(tagNames)
    + '</div></div>';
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
    h += '<div class="receipt-demo">Демо-позиции: сборка без проверки чеков на сервере.</div>';
  }
  h += '</div>';
  return h;
}
function renderLinesBlockHTML(f) {
  if (!f.lines.length) return '';
  var showAmount = f.lines.length > 1;
  var canEdit = (f.mode === 'new' || !!f.splitId) && f.kind !== 'transfer';
  var canRemove = canEdit && f.lines.length > 1;
  var h = '';
  f.lines.forEach(function (line) {
    var path = formCategoryLabel(f, line);
    var lineCategory = findCategory(f.kind, line.categoryId || f.categoryId);
    var lineIcon = lineCategory ? lineCategory.icon : 'receipt';
    h += '<div class="line-block">';
    h += '<div><div class="tf-field-label">Комментарий</div><div class="tf-field"><span class="ico">' + icon('notes') + '</span>'
      + '<input data-input="line-comment" data-line="' + esc(line.key) + '" type="text" autocomplete="off" placeholder="Необязательно" value="' + esc(line.title) + '"></div></div>';
    h += '<div class="line-actions">';
    h += '<div class="line-cat-wrap"><div class="tf-field-label">Подкатегория</div>'
      + '<div class="tf-select line-cat" data-act="form-pick" data-pick="line-category" data-line="' + esc(line.key) + '"><span class="ico">' + oicon(lineIcon) + '</span><span class="main"><span class="value">' + esc(path) + '</span></span></div></div>';
    if (showAmount) {
      h += '<div class="fgroup amount-col"><div class="tf-field-label">Сумма</div><div class="tf-field"><span class="pre">' + esc(symbol(f.currency || 'RUB')) + '</span><input data-input="line-amount" data-line="' + esc(line.key) + '" inputmode="text" autocomplete="off" value="' + esc(line.amount) + '"></div></div>';
    }
    if (canRemove) {
      h += '<button class="remove-line" data-act="form-line-remove" data-line="' + esc(line.key) + '" title="Удалить">' + icon('close') + '</button>';
    }
    h += '</div>';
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
  var currencyBtn = '<button class="tf-currency" data-act="form-pick" data-pick="currency" aria-label="Валюта">'
    + '<span>' + esc(symbol(cur)) + '</span></button>';
  var kinds = [{ k: 'expense', l: 'Расход' }, { k: 'income', l: 'Доход' }, { k: 'transfer', l: 'Перевод' }];
  var h = '<div class="segmented form-kinds">' + kinds.map(function (x) {
    return '<button class="seg-btn' + (f.kind === x.k ? ' sel' : '') + '" data-act="form-kind" data-kind="' + x.k + '">' + x.l + '</button>';
  }).join('') + '</div>';
  var rateCol = amountRateColHTML(cur, formTotal(f));
  h += '<div class="card tf-amount-card"><div class="tf-amount-row">' + currencyBtn
    + '<input id="f-amount" data-input="amount" inputmode="text" autocomplete="off" value="' + esc(f.amount || '') + '">'
    + rateCol + '</div></div>';
  h += '<div class="tf-select" data-act="form-pick" data-pick="account">'
    + '<span class="ico">' + oicon('credit_card') + '</span>'
    + '<span class="main">' + (acc ? '<span class="value">' + esc(acc.name) + '</span>' : '')
    + '</span>'
    + '</div>';
  h += '<div class="tf-select" data-act="form-pick" data-pick="destination">'
    + '<span class="ico">' + oicon('credit_card') + '</span>'
    + '<span class="main">' + (dst ? '<span class="value">' + esc(dst.name) + '</span>' : '')
    + '</span>'
    + '</div>';
  var tagNames = selectedTagNames(f);
  h += '<div><div class="tf-field-label">Дата</div>'
    + '<div class="tf-field sel" data-act="form-date-open">'
    + '<span class="ico">' + icon('calendar_month') + '</span>'
    + '<span class="val">' + esc(fmtDateLong(f.date)) + '</span>'
    + '<span class="tf-toggle" data-act="form-date-toggle">' + (f.date === TODAY ? 'Вчера' : 'Сегодня') + '</span>'
    + '</div></div>';
  h += '<div><div class="tf-field-label">Комментарий</div>'
    + '<div class="tf-field"><span class="ico">' + icon('notes') + '</span>'
    + '<input id="f-desc" data-input="desc" type="text" autocomplete="off" placeholder="Необязательно" value="' + esc(f.description) + '"></div></div>';
  h += '<div><div class="tf-field-label">Метки</div>'
    + '<div class="tf-field sel" data-act="form-pick" data-pick="tags">'
    + '<span class="ico">' + oicon('sell') + '</span>'
    + tagFieldValueHTML(tagNames)
    + '</div></div>';
  if (f.error) h += '<div class="err-text">' + esc(f.error) + '</div>';
  var disabled = f.saving || f.receiptState === 'loading';
  h += '<button class="btn filled block tf-cta' + (f.saving ? ' loading' : '') + '" data-act="form-save"' + (disabled ? ' disabled' : '') + '>Сохранить перевод</button>';
  return h;
}
function renderIncomeFormHTML(f) {
  var acc = f.accountId ? findAccount(f.accountId) : null;
  var cat = f.categoryId ? findCategory('income', f.categoryId) : null;
  var kinds = [{ k: 'expense', l: 'Расход' }, { k: 'income', l: 'Доход' }, { k: 'transfer', l: 'Перевод' }];
  var h = '<div class="segmented form-kinds">' + kinds.map(function (x) {
    return '<button class="seg-btn' + (f.kind === x.k ? ' sel' : '') + '" data-act="form-kind" data-kind="' + x.k + '">' + x.l + '</button>';
  }).join('') + '</div>';
  var total = formTotal(f);
  var cur = f.currency || 'RUB';
  var currencyBtn = '<button class="tf-currency" data-act="form-pick" data-pick="currency" aria-label="Валюта">'
    + '<span>' + esc(symbol(cur)) + '</span></button>';
  var rateCol = amountRateColHTML(cur, total);
  var line = f.lines.length === 1 ? f.lines[0] : null;
  if (line) {
    h += '<div class="card tf-amount-card"><div class="tf-amount-row">' + currencyBtn
      + '<input id="f-amount" data-input="line-amount" data-line="' + esc(line.key) + '" inputmode="text" autocomplete="off" value="' + esc(line.amount || '') + '">'
        + rateCol + '</div></div>';
  } else if (f.lines.length > 1) {
    h += '<div class="card tf-amount-card"><div class="tf-amount-row">' + currencyBtn
      + '<span class="tf-amount-total tnum" data-total="1">' + esc(fmtAmountNumber(total, cur)) + '</span>'
      + rateCol + '</div></div>';
  } else {
    h += '<div class="card tf-amount-card"><div class="tf-amount-row">' + currencyBtn
      + '<input id="f-amount" data-input="amount" inputmode="text" autocomplete="off" value="' + esc(f.amount || '') + '">'
      + rateCol + '</div></div>';
  }
  var catName = cat ? cat.name : '';
  var catIcon = cat ? cat.icon : 'payments';
  var accName = acc ? acc.name : '';
  h += '<div class="tf-select" data-act="form-pick" data-pick="category">'
    + '<span class="ico">' + oicon(catIcon) + '</span>'
    + '<span class="main">' + (catName ? '<span class="value">' + esc(catName) + '</span>' : '')
    + '</span>'
    + '</div>';
  h += '<div class="tf-select" data-act="form-pick" data-pick="account">'
    + '<span class="ico">' + oicon('credit_card') + '</span>'
    + '<span class="main">' + (accName ? '<span class="value">' + esc(accName) + '</span>' : '')
    + '</span>'
    + '</div>';
  h += '<div><div class="tf-field-label">Дата</div>'
    + '<div class="tf-field sel" data-act="form-date-open">'
    + '<span class="ico">' + icon('calendar_month') + '</span>'
    + '<span class="val">' + esc(fmtDateLong(f.date)) + '</span>'
    + '<span class="tf-toggle" data-act="form-date-toggle">' + (f.date === TODAY ? 'Вчера' : 'Сегодня') + '</span>'
    + '</div></div>';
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
    + '<div class="tf-field sel" data-act="form-pick" data-pick="tags">'
    + '<span class="ico">' + oicon('sell') + '</span>'
    + tagFieldValueHTML(tagNames)
    + '</div></div>';
  if (f.error) h += '<div class="err-text">' + esc(f.error) + '</div>';
  var disabled = f.saving || f.receiptState === 'loading';
  h += '<button class="btn filled block tf-save' + (f.saving ? ' loading' : '') + '" data-act="form-save"' + (disabled ? ' disabled' : '') + '>Сохранить доход</button>';
  return h;
}
function formKindOrder(kind) {
  if (kind === 'income') return 1;
  if (kind === 'transfer') return 2;
  return 0;
}
function nextFormKind(kind) {
  if (kind === 'expense') return 'income';
  if (kind === 'income') return 'transfer';
  return null;
}
function previousFormKind(kind) {
  if (kind === 'transfer') return 'income';
  if (kind === 'income') return 'expense';
  return null;
}
function setFormKind(kind) {
  var f = state.form;
  if (!f || f.kind === kind) return;
  var oldKind = f.kind;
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
  var host = $('#form-content');
  if (host) {
    host.classList.remove('kind-in-left', 'kind-in-right');
    void host.offsetWidth;
    host.classList.add(formKindOrder(kind) > formKindOrder(oldKind) ? 'kind-in-left' : 'kind-in-right');
  }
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
      { key: 'line-1', title: 'Молоко 3,2%', categoryId: 'c1', subcategoryId: 'Молочные продукты', amount: '1102,9', fromReceipt: true },
      { key: 'line-2', title: 'Салфетки', categoryId: 'c21', subcategoryId: 'Бытовая химия', amount: '254,52', fromReceipt: true }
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
  var kept = f.lines.filter(function (l) { return !l.fromReceipt; });
  f.lines = kept.length ? kept : [{ key: 'line-1', title: '', categoryId: '', subcategoryId: '', amount: '' }];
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
    if (!catName && row.subtitle && row.subtitle !== '2 категории') catName = row.subtitle;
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
  var wasSecurity = !!(state.sheet && state.sheet.type === 'security');
  state.sheetOpen = false;
  state.sheet = null;
  state.tx.sheetRowId = null;
  if (wasSecurity) state.invest.securityId = null;
  $('#scrim').classList.remove('open');
  $('#sheet').classList.remove('open');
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
  state.qaDraft = null;
  state.qaPager = 0;
  openSheet('account', { accountId: id });
  syncPanelActive();
}
function openNewAccountScreen() {
  closeSheetNow(); closeDialog();
  var icons = tbAccountIcons();
  state.qaDraft = {
    name: '', kind: 'card', icon: icons.length ? icons[0].id : '', currency: 'RUB',
    balanceText: '0', includeInBalance: true, showInReport: true,
    nameError: false, balanceError: false
  };
  state.screen = 'new-account';
  var el = $('#scr-new-account');
  el.classList.remove('leaving');
  el.classList.add('active', 'entering');
  $('#toolbar-zone').classList.add('hidden');
  renderNewAccountScreen();
  syncPanelActive();
  setTimeout(function () { el.classList.remove('entering'); }, 260);
}
function closeNewAccountScreen() {
  var el = $('#scr-new-account');
  el.classList.remove('entering');
  el.classList.add('leaving');
  state.qaDraft = null;
  state.screen = 'quickadd';
  state.tab = 'quickadd';
  $('#toolbar-zone').classList.remove('hidden');
  $$('#ftoolbar .tab').forEach(function (t) { t.classList.toggle('active', t.dataset.tab === 'quickadd'); });
  syncPanelActive();
  setTimeout(function () { el.classList.remove('leaving', 'active'); }, 250);
  renderQuickAdd();
}
function renderNewAccountScreen() {
  var host = $('#newacct-content');
  if (host) host.innerHTML = newAccountScreenHTML();
  initAccountIconGrid();
}
function renderAccountDraft() {
  if (state.screen === 'new-account') renderNewAccountScreen();
  else if (state.screen === 'account-edit') renderAccountEditScreen();
  else renderSheet();
}
function openAccountEdit(id) {
  var targetId = id || state.qaSheetAccount;
  var acc = ACCOUNTS.filter(function (a) { return a.id === targetId; })[0];
  if (!acc) return;
  state.qaSheetAccount = targetId;
  state.qaDraft = {
    name: acc.name, kind: acc.kind, icon: acc.icon, currency: acc.currency,
    balanceText: formatAmountInput(acc.balance), includeInBalance: acc.inBalance,
    showInReport: acc.showInReport,
    nameError: false, balanceError: false
  };
  closeSheetNow(); closeDialog();
  state.screen = 'account-edit';
  var el = $('#scr-account-edit');
  el.classList.remove('leaving');
  el.classList.add('active', 'entering');
  $('#toolbar-zone').classList.add('hidden');
  renderAccountEditScreen();
  syncPanelActive();
  setTimeout(function () { el.classList.remove('entering'); }, 260);
}
function closeAccountEditScreen() {
  var el = $('#scr-account-edit');
  el.classList.remove('entering');
  el.classList.add('leaving');
  state.qaDraft = null;
  state.screen = 'quickadd';
  state.tab = 'quickadd';
  $('#toolbar-zone').classList.remove('hidden');
  $$('#ftoolbar .tab').forEach(function (t) { t.classList.toggle('active', t.dataset.tab === 'quickadd'); });
  syncPanelActive();
  setTimeout(function () { el.classList.remove('leaving', 'active'); }, 250);
  renderQuickAdd();
}
function renderAccountEditScreen() {
  var host = $('#acct-edit-content');
  if (host) host.innerHTML = accountEditScreenHTML();
  initAccountIconGrid();
}
function openNewCategoryScreen(kind) {
  closeSheetNow(); closeDialog();
  var icons = tbScopeIcons(kind);
  // Нейтральная иконка по умолчанию — «Другое» (MoreHoriz); иначе первая из набора.
  var defaultIcon = icons.filter(function (ic) { return ic.iconName === 'MoreHoriz'; })[0] || icons[0];
  state.qaNewCategory = {
    kind: kind,
    name: '',
    icon: defaultIcon ? defaultIcon.id : '',
    nameError: false
  };
  state.screen = 'new-category';
  var el = $('#scr-new-category');
  el.classList.remove('leaving');
  el.classList.add('active', 'entering');
  $('#toolbar-zone').classList.add('hidden');
  renderNewCategoryScreen();
  syncPanelActive();
  setTimeout(function () { el.classList.remove('entering'); }, 260);
}
function closeNewCategoryScreen() {
  var el = $('#scr-new-category');
  el.classList.remove('entering');
  el.classList.add('leaving');
  state.qaNewCategory = null;
  state.screen = 'quickadd';
  state.tab = 'quickadd';
  $('#toolbar-zone').classList.remove('hidden');
  $$('#ftoolbar .tab').forEach(function (t) { t.classList.toggle('active', t.dataset.tab === 'quickadd'); });
  syncPanelActive();
  setTimeout(function () { el.classList.remove('leaving', 'active'); }, 250);
  renderQuickAdd();
}
function renderNewCategoryScreen() {
  var d = state.qaNewCategory;
  if (!d) return;
  var title = $('#newcat-title');
  if (title) title.textContent = d.kind === 'income' ? 'Новое поступление' : 'Новый расход';
  var host = $('#newcat-content');
  if (host) host.innerHTML = categoryNewScreenHTML();
  initAccountIconGrid();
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
      h += '<div class="spacer-8"></div><div class="hint">Метки</div><div class="sheet-tags tag-chips">' + tagChipItems(row.tags.map(function (t) { return '#' + t; })) + '</div>';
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
  var h = '<div class="acct-head">'
    + '<div class="acct-avatar" style="--c:var(--primary)">' + tbIconHtml(tbIcon(acc.icon)) + '</div>'
    + '<div class="acct-info"><div class="acct-name">' + esc((acc.name || '').trim() || 'Счёт') + '</div>'
    + '<div class="acct-balance">' + esc(fmtMoney(acc.balance, acc.currency || 'RUB')) + '</div></div>'
    + '<button class="icon-btn acct-star' + (state.qaDefaultAccount === acc.id ? ' on' : '') + '" data-act="qa-star" data-id="' + esc(acc.id) + '" title="' + (state.qaDefaultAccount === acc.id ? 'Снять счёт по умолчанию' : 'Сделать счётом по умолчанию') + '" aria-label="' + (state.qaDefaultAccount === acc.id ? 'Снять счёт по умолчанию' : 'Сделать счётом по умолчанию') + '">' + icon('star') + '</button>'
    + '<button class="icon-btn" data-act="acct-edit" title="Изменить">' + icon('edit') + '</button>'
    + '</div>';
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
  h += '<div class="divider"></div>';
  h += '<div class="spacer-8"></div>';
  h += '<div class="acct-recent-title">Последние операции</div>';
  h += '<div class="spacer-8"></div>';
  if (!groups.length) {
    h += '<div class="state-block" style="padding:16px 0"><div>За текущий месяц операций нет.</div></div>';
  } else {
    h += opsHTML;
  }
  h += '<div class="spacer-8"></div><button class="btn text block" data-act="acct-show-all">Показать все операции</button>';
  return h;
}
/* Экран нового счёта (отдельное окно): те же поля, что у правки, но без «Последних операций»
   и звезды; после сохранения счёт добавляется в конец блока «Счета» перед плюс-плиткой. */
function newAccountScreenHTML() {
  var d = state.qaDraft;
  if (!d) return '';
  var cur = d.currency || 'RUB';
  var h = '<div>';
  h += '<div class="fgroup"><div class="field-label">Название</div><div class="field' + (d.nameError ? ' error' : '') + '"><input data-input="acct-name" type="text" value="' + esc(d.name) + '" autocomplete="off"></div></div>';
  if (d.nameError) h += '<div class="err-text" style="margin-top:4px">Введите название счёта</div>';
  h += '<div class="spacer-8"></div>';
  h += '<div class="fgroup"><div class="field-label">Тип счёта</div><div class="field sel" data-act="form-pick" data-pick="account-kind"><span class="val">' + esc(accountKindLabel(d.kind)) + '</span></div></div>';
  h += '<div class="spacer-8"></div>';
  h += '<div class="fgroup"><div class="field-label">Иконка</div>'
    + accountIconPagerHTML(d.icon)
    + '</div>';
  h += '<div class="spacer-8"></div>';
  h += '<div class="pair">'
    + '<div class="fgroup"><div class="field-label">Валюта</div><div class="field sel" data-act="form-pick" data-pick="account-currency"><span class="val">' + cur + ' · ' + symbol(cur) + '</span></div></div>'
    + '<div class="fgroup"><div class="field-label">Баланс текущего счета</div><div class="field' + (d.balanceError ? ' error' : '') + '"><span class="pre" style="font-size:14px;font-weight:400">' + symbol(cur) + ' </span><input data-input="acct-balance" inputmode="decimal" value="' + esc(d.balanceText) + '" autocomplete="off"></div></div>'
    + '</div>';
  if (d.balanceError) h += '<div class="err-text" style="margin-top:4px">Введите корректный баланс</div>';
  h += '<div class="spacer-8"></div>';
  h += '<div class="switch-row"><div class="sw-main"><div class="sw-t">Учитывать в балансе</div></div>' + switchHTML(!!d.includeInBalance, 'acct-inbalance') + '</div>';
  h += '<div class="spacer-8"></div>';
  h += '<div class="switch-row"><div class="sw-main"><div class="sw-t">Учитывать в отчётах</div></div>' + switchHTML(!!d.showInReport, 'acct-inreport') + '</div>';
  h += '<div class="spacer-8"></div>';
  h += '<button class="btn filled block tf-save" data-act="newacct-save">Сохранить</button>';
  h += '</div>';
  return h;
}

/* Экран правки счёта (отдельный экран, не шторка): те же поля, что у нового счёта,
   с текущими значениями; «Назад» — в топбаре, «Сохранить» — внизу формы. */
function accountEditScreenHTML() {
  var d = state.qaDraft;
  if (!d) return '';
  var cur = d.currency || 'RUB';
  var h = '<div>';
  h += '<div class="fgroup"><div class="field-label">Название</div><div class="field' + (d.nameError ? ' error' : '') + '"><input data-input="acct-name" type="text" value="' + esc(d.name) + '" autocomplete="off"></div></div>';
  if (d.nameError) h += '<div class="err-text" style="margin-top:4px">Введите название счёта</div>';
  h += '<div class="spacer-8"></div>';
  h += '<div class="fgroup"><div class="field-label">Тип счёта</div><div class="field sel" data-act="form-pick" data-pick="account-kind"><span class="val">' + esc(accountKindLabel(d.kind)) + '</span></div></div>';
  h += '<div class="spacer-8"></div>';
  h += '<div class="fgroup"><div class="field-label">Иконка</div>'
    + accountIconPagerHTML(d.icon)
    + '</div>';
  h += '<div class="spacer-8"></div>';
  h += '<div class="pair">'
    + '<div class="fgroup"><div class="field-label">Валюта</div><div class="field sel" data-act="form-pick" data-pick="account-currency"><span class="val">' + cur + ' · ' + symbol(cur) + '</span></div></div>'
    + '<div class="fgroup"><div class="field-label">Баланс текущего счета</div><div class="field' + (d.balanceError ? ' error' : '') + '"><span class="pre" style="font-size:14px;font-weight:400">' + symbol(cur) + ' </span><input data-input="acct-balance" inputmode="decimal" value="' + esc(d.balanceText) + '" autocomplete="off"></div></div>'
    + '</div>';
  if (d.balanceError) h += '<div class="err-text" style="margin-top:4px">Введите корректный баланс</div>';
  h += '<div class="spacer-8"></div>';
  h += '<div class="switch-row"><div class="sw-main"><div class="sw-t">Учитывать в балансе</div></div>' + switchHTML(!!d.includeInBalance, 'acct-inbalance') + '</div>';
  h += '<div class="spacer-8"></div>';
  h += '<div class="switch-row"><div class="sw-main"><div class="sw-t">Учитывать в отчётах</div></div>' + switchHTML(!!d.showInReport, 'acct-inreport') + '</div>';
  h += '<div class="spacer-8"></div>';
  h += '<button class="btn filled block tf-save" data-act="acct-save">Сохранить</button>';
  h += '</div>';
  return h;
}

/* Экран новой статьи (расход/поступление): в tb_category есть только имя, вид и иконка,
   поэтому полей два — название и иконка из tb_icon с нужным SCOPES. */
function categoryNewScreenHTML() {
  var d = state.qaNewCategory;
  if (!d) return '';
  var h = '<div>';
  h += '<div class="fgroup"><div class="field-label">Название</div><div class="field' + (d.nameError ? ' error' : '') + '"><input data-input="newcat-name" type="text" value="' + esc(d.name) + '" autocomplete="off"></div></div>';
  if (d.nameError) h += '<div class="err-text" style="margin-top:4px">Введите название</div>';
  h += '<div class="spacer-8"></div>';
  h += '<div class="fgroup"><div class="field-label">Иконка</div>' + categoryIconPagerHTML(d.kind, d.icon) + '</div>';
  h += '<div class="spacer-8"></div>';
  h += '<button class="btn filled block tf-save" data-act="newcat-save">Сохранить</button>';
  h += '</div>';
  return h;
}

var ACCOUNT_ICON_COLUMNS = 5;
var ACCOUNT_ICON_ROWS = 3;
function iconPagerHTML(icons, selected, act) {
  var perPage = ACCOUNT_ICON_COLUMNS * ACCOUNT_ICON_ROWS;
  var pages = chunk(icons, perPage);
  var selectedIndex = icons.findIndex(function (ic) { return ic.id === selected; });
  var current = selectedIndex >= 0 ? Math.floor(selectedIndex / perPage) : 0;
  var h = '<div class="acct-icon-pager" id="acct-icon-pager">';
  pages.forEach(function (page) {
    var cells = [];
    for (var i = 0; i < perPage; i++) {
      var ic = page[i];
      cells.push(ic ? iconCellHTML(ic, selected, act) : '<span class="icon-cell" aria-hidden="true"></span>');
    }
    h += '<div class="acct-icon-page"><div class="icon-grid">' + cells.join('') + '</div></div>';
  });
  h += '</div>';
  if (pages.length > 1) {
    h += '<div class="acct-icon-dots" id="acct-icon-dots">';
    pages.forEach(function (_, i) {
      h += '<i' + (i === current ? ' class="on"' : '') + '></i>';
    });
    h += '</div>';
  }
  return h;
}
function iconCellHTML(ic, selected, act) {
  return '<button class="icon-cell' + (selected === ic.id ? ' on' : '')
    + '" data-act="' + act + '" data-icon="' + esc(ic.id) + '" title="' + esc(ic.labelRu)
    + '" aria-label="' + esc(ic.labelRu) + '">' + tbIconHtml(ic) + '</button>';
}
function accountIconPagerHTML(selected) { return iconPagerHTML(tbAccountIcons(), selected, 'acct-icon'); }
function categoryIconPagerHTML(kind, selected) { return iconPagerHTML(tbScopeIcons(kind), selected, 'newcat-icon'); }
function initAccountIconGrid() {
  var pager = $('#acct-icon-pager');
  if (!pager) return;
  var dots = $('#acct-icon-dots');
  var pages = pager.children;
  var current = 0;
  for (var i = 0; i < pages.length; i++) {
    if (pages[i].querySelector('.icon-cell.on')) { current = i; break; }
  }
  function sync() {
    if (!dots || !pager.clientWidth) return;
    var page = Math.round(pager.scrollLeft / pager.clientWidth);
    for (var k = 0; k < dots.children.length; k++) dots.children[k].classList.toggle('on', k === page);
  }
  pager.addEventListener('scroll', sync, { passive: true });
  if (current > 0) pager.scrollLeft = current * pager.clientWidth;
  sync();
}
function renderSheet() {
  var s = state.sheet;
  if (!s) return;
  var body = $('#sheet-body');
  if (s.type === 'account') {
    body.innerHTML = accountSheetHTML();
    initAccountIconGrid();
  } else if (s.type === 'transaction') {
    var row = findRow(s.rowId);
    body.innerHTML = row ? txSheetHTML(row) : '';
  } else if (s.type === 'part') {
    var t = sheetTarget();
    body.innerHTML = t ? txSheetHTML(t.row) : '';
  } else if (s.type === 'day') {
    body.innerHTML = daySheetHTML(s.date);
  } else if (s.type === 'form-picker') {
    body.innerHTML = formPickerHTML();
  } else if (s.type === 'invest-security') {
    body.innerHTML = investSecurityPickerHTML();
  } else if (s.type === 'security') {
    body.innerHTML = investSecuritySheetHTML(s.secid);
  }
}

/* ============================================================
   ДИАЛОГИ (M3 AlertDialog): подтверждение, дата, период,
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
  var h = '<div class="fgroup"><div class="field-label">Email</div><div class="field"><input id="login-email" data-input="login-email" type="email" autocomplete="off" spellcheck="false" value="' + esc(l.email) + '"></div></div>';
  h += '<div class="fgroup"><div class="field-label">Пароль</div><div class="field"><input id="login-pwd" data-input="login-pwd" type="' + (l.showPwd ? 'text' : 'password') + '" autocomplete="off" value="' + esc(l.password) + '">'
    + '<button class="field-ico-btn" data-act="login-pwd-toggle" title="Показать пароль">' + icon(l.showPwd ? 'visibility_off' : 'visibility') + '</button></div></div>';
  if (l.error) h += '<div class="err-text" id="login-err">' + esc(l.error) + '</div>';
  h += '<button class="btn filled block' + (l.loading ? ' loading' : '') + '" data-act="login-submit"' + ((!can || l.loading) ? ' disabled' : '') + '>Войти</button>';
  h += '<button class="btn text block auth-link" data-act="login-register">Зарегистрироваться</button>';
  host.innerHTML = h;
}
function registerErrors() {
  var r = state.register;
  return {
    email: (r.emailTouched || r.submitted) && r.email.trim() === '' ? 'Введите email' : '',
    password: (r.passwordTouched || r.submitted) && r.password.length < 8 ? 'Пароль должен быть не короче 8 символов' : '',
    confirm: (r.confirmTouched || r.submitted) && r.passwordConfirm !== r.password ? 'Пароли не совпадают' : ''
  };
}
function errorDiv(id, message) {
  return '<div class="err-text" id="' + id + '"' + (message ? '>' + esc(message) : ' style="display:none">') + '</div>';
}
function renderRegister() {
  var r = state.register;
  var host = $('#register-content');
  var errors = registerErrors();
  var h = '<div class="fgroup"><div class="field-label">Email</div><div class="field"><input id="register-email" data-input="register-email" type="email" autocomplete="off" spellcheck="false" value="' + esc(r.email) + '"></div></div>';
  h += errorDiv('register-err-email', errors.email);
  h += '<div class="fgroup"><div class="field-label">Пароль</div><div class="field"><input id="register-pwd" data-input="register-pwd" type="' + (r.showPwd ? 'text' : 'password') + '" autocomplete="off" value="' + esc(r.password) + '">'
    + '<button class="field-ico-btn" data-act="register-pwd-toggle" title="' + (r.showPwd ? 'Скрыть пароль' : 'Показать пароль') + '">' + icon(r.showPwd ? 'visibility_off' : 'visibility') + '</button></div></div>';
  h += errorDiv('register-err-password', errors.password);
  h += '<div class="fgroup"><div class="field-label">Повторите пароль</div><div class="field"><input id="register-pwd2" data-input="register-pwd2" type="' + (r.showPwd2 ? 'text' : 'password') + '" autocomplete="off" value="' + esc(r.passwordConfirm) + '">'
    + '<button class="field-ico-btn" data-act="register-pwd2-toggle" title="' + (r.showPwd2 ? 'Скрыть пароль' : 'Показать пароль') + '">' + icon(r.showPwd2 ? 'visibility_off' : 'visibility') + '</button></div></div>';
  h += errorDiv('register-err-confirm', errors.confirm);
  h += '<div class="fgroup"><div class="field-label">Имя (необязательно)</div><div class="field"><input id="register-name" data-input="register-name" type="text" autocomplete="off" value="' + esc(r.name) + '"></div></div>';
  h += '<button class="btn filled block' + (r.loading ? ' loading' : '') + '" data-act="register-submit"' + (r.loading ? ' disabled' : '') + '>Зарегистрироваться</button>';
  host.innerHTML = h;
}
function updateRegisterError() {
  var errors = registerErrors();
  [['register-err-email', errors.email], ['register-err-password', errors.password], ['register-err-confirm', errors.confirm]].forEach(function (pair) {
    var el = $('#' + pair[0]);
    if (!el) return;
    el.textContent = pair[1];
    el.style.display = pair[1] ? '' : 'none';
  });
}
function submitRegister() {
  var r = state.register;
  if (r.loading || state.screen !== 'register') return;
  r.submitted = true;
  var errors = registerErrors();
  if (errors.email || errors.password || errors.confirm) {
    renderRegister();
    return;
  }
  r.loading = true;
  renderRegister();
  setTimeout(function () {
    r.loading = false;
    if (state.screen !== 'register') return;
    openPinSetup('quickadd', true);
  }, 700);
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
    openPinSetup('quickadd', true);
  }, 700);
}

/* Общий каркас PIN-экранов (замок и создание кода): одна вёрстка и одни слоты,
   поэтому подсказка, ошибка, кнопка и спиннер не двигают точки и клавиатуру. */
var REJECT_HOLD_MILLIS = 400;
var REJECT_ANIMATION_MILLIS = 580;

function pinDotsHTML(filledCount, total, stage) {
  var dots = '';
  for (var i = 0; i < total; i++) {
    var filled = i < filledCount;
    dots += '<span class="d' + (filled ? ' filled' : '') + '" style="--i:' + i + '">'
      + (filled ? '<i></i>' : '') + '</span>';
  }
  return '<div class="pin-dots' + (stage ? ' stage-' + stage : '') + '">'
    + dots + '<span class="pin-spinner"></span></div>';
}
function pinKeypadHTML(o) {
  var keypad = '<div class="keypad' + (o.disabled ? ' disabled' : '') + '">';
  ['1', '2', '3', '4', '5', '6', '7', '8', '9'].forEach(function (d) {
    keypad += '<button class="key" data-act="' + o.digitAct + '" data-digit="' + d + '">' + d + '</button>';
  });
  keypad += o.leftSlot || '<span class="key-slot"></span>';
  keypad += '<button class="key" data-act="' + o.digitAct + '" data-digit="0">0</button>';
  keypad += '<button class="key flat" data-act="' + o.backspaceAct + '" title="Удалить цифру">' + icon('backspace') + '</button>';
  keypad += '</div>';
  return keypad;
}
function pinScreenHTML(o) {
  return '<div class="pin-col' + (o.colClass ? ' ' + o.colClass : '') + '">'
    + '<div class="pin-hero">' + icon('lock') + '</div>'
    + '<div class="pin-title">' + o.title + '</div>'
    + '<div class="pin-sub">' + (o.subtitle || '') + '</div>'
    + pinDotsHTML(o.filled, o.total, o.stage)
    + '<div class="pin-err">' + o.error + '</div>'
    + o.keypad
    + '<div class="pin-footer">' + (o.footer || '') + '</div>'
    + '</div>';
}
function rejectLock(l) {
  setTimeout(function () {
    if (state.lock !== l || state.screen !== 'lock') return;
    setLockStage('reset');
  }, REJECT_HOLD_MILLIS);
  setTimeout(function () {
    if (state.lock !== l || state.screen !== 'lock') return;
    l.rejected = false;
    l.entered = '';
    l.stage = '';
    renderLock();
  }, REJECT_ANIMATION_MILLIS);
}

/* ============================================================
   ЗАМОК (AppLockScreen): код 1234; отпечаток; «Забыли код?»
   ============================================================ */
function renderLock() {
  var l = state.lock;
  var filled = l.unlocking ? 4 : l.entered.length;
  $('#lock-content').innerHTML = pinScreenHTML({
    title: 'Введите код',
    subtitle: '',
    filled: filled,
    total: 4,
    stage: l.stage,
    error: esc(l.error),
    keypad: pinKeypadHTML({
      disabled: l.unlocking || l.rejected,
      digitAct: 'lock-digit',
      backspaceAct: 'lock-backspace',
      leftSlot: '<button class="key bio" data-act="lock-bio" title="Разблокировать отпечатком">' + icon('fingerprint') + '</button>',
    }),
    footer: l.unlocking ? '' : '<button class="btn text" data-act="lock-forgot">Забыли код?</button>',
  });
}
function lockDigit(d) {
  var l = state.lock;
  if (l.unlocking || l.rejected || state.screen !== 'lock') return;
  if (l.entered.length >= 4) return;
  l.entered += d;
  if (l.entered.length === 4) {
    if (l.entered === '1234') { startUnlock(); return; }
    l.attemptsLeft = Math.max(0, l.attemptsLeft - 1);
    l.error = 'Неверный код. Осталось попыток: ' + l.attemptsLeft;
    l.rejected = true;
    l.stage = 'reject';
    renderLock();
    rejectLock(l);
    return;
  }
  renderLock();
}
function lockBackspace() {
  var l = state.lock;
  if (l.unlocking || l.rejected || state.screen !== 'lock') return;
  if (l.entered.length) { l.entered = l.entered.slice(0, -1); renderLock(); }
}
function setLockStage(stage) {
  var dots = $('#lock-content .pin-dots');
  if (dots) dots.classList.add('stage-' + stage);
  if (state.lock) state.lock.stage = stage;
}
function startUnlock() {
  var l = state.lock;
  if (l.unlocking || l.rejected || state.screen !== 'lock') return;
  l.unlocking = true; l.error = ''; l.stage = 'fill';
  renderLock();
  // Таймлайн входа (задача #263): точки появляются цветом ввода с всплеском, перекрашиваются
  // в success, сходятся в одну, точка сворачивается — на её месте индикатор загрузки.
  var advance = function (stage, ms) {
    setTimeout(function () {
      if (state.lock === l && state.screen === 'lock') setLockStage(stage);
    }, ms);
  };
  advance('tint', 200);
  advance('merge', 480);
  advance('collapse', 880);
  setTimeout(function () {
    if (state.lock !== l || state.screen !== 'lock') return;
    state.lock = { entered: '', error: '', attemptsLeft: 5, unlocking: false, stage: '', rejected: false };
    state.tab = 'quickadd';
    goTab('quickadd');
  }, 1260);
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
  var back = $('#scr-pinsetup .pin-back');
  var skipBtn = $('#pinsetup-skip');
  if (back) back.style.display = state.pinSkip ? 'none' : '';
  if (skipBtn) {
    skipBtn.style.display = state.pinSkip ? '' : 'none';
    skipBtn.disabled = saving;
  }
  var title = creating ? 'Введите 4 цифры' : 'Введите код ещё раз';
  var footer = '';
  if (saving) footer = '<div class="pin-saving"><span class="mini-spinner"></span><span class="cap">Сохраняем код…</span></div>';
  else if (confirming) footer = '<button class="btn text" data-act="pinsetup-edit">Изменить код</button>';
  host.innerHTML = pinScreenHTML({
    colClass: p.anim === 'left' ? 'step-left' : 'step-right',
    title: title,
    subtitle: '',
    filled: p.entered.length,
    total: 4,
    stage: '',
    error: esc(p.error),
    keypad: pinKeypadHTML({
      disabled: saving,
      digitAct: 'pinsetup-digit',
      backspaceAct: 'pinsetup-backspace',
    }),
    footer: footer,
  });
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
  if (d.nameError || d.balanceError) { renderAccountDraft(); return; }
  acc.name = cleanName;
  acc.kind = d.kind;
  acc.icon = d.icon;
  acc.currency = d.currency;
  acc.balance = bal;
  acc.inBalance = !!d.includeInBalance;
  acc.showInReport = !!d.showInReport;
  closeAccountEditScreen();
  showSnack('Счёт сохранён — уйдёт на сервер при синхронизации');
}
function scrollQuickAddToEnd(key) {
  var strip = $('#qa-content .qa-strip[data-strip="' + key + '"]');
  if (strip) strip.scrollLeft = strip.scrollWidth;
}
function saveNewAccount() {
  var d = state.qaDraft;
  if (!d) return;
  var cleanName = (d.name || '').trim();
  var bal = parseAmountInput(d.balanceText);
  d.nameError = cleanName === '';
  d.balanceError = (bal == null || !isFinite(bal));
  if (d.nameError || d.balanceError) { renderNewAccountScreen(); return; }
  var data = boardData();
  data.accounts.push({
    id: 'na' + Date.now(), name: cleanName, icon: d.icon, kind: d.kind,
    balance: bal, currency: d.currency, inBalance: !!d.includeInBalance,
    showInReport: !!d.showInReport
  });
  closeNewAccountScreen();
  scrollQuickAddToEnd('accounts');
  showSnack('Счёт создан');
}
function saveNewCategory() {
  var d = state.qaNewCategory;
  if (!d) return;
  var cleanName = (d.name || '').trim();
  d.nameError = cleanName === '';
  if (d.nameError) { renderNewCategoryScreen(); return; }
  var ic = tbIcon(d.icon);
  var iconKey = ic ? tbIconNameKey(ic.iconName) : '';
  var data = boardData();
  if (d.kind === 'income') {
    data.incomes.push({ id: 'ni' + Date.now(), name: cleanName, color: '', icon: iconKey, amount: 0 });
  } else {
    data.cells.push({ id: 'nc' + Date.now(), name: cleanName, color: '', icon: iconKey, plan: 0, fact: 0 });
  }
  var kindKey = d.kind === 'income' ? 'incomes' : 'expenses';
  var doneText = d.kind === 'income' ? 'Новое поступление создано' : 'Новый расход создан';
  closeNewCategoryScreen();
  scrollQuickAddToEnd(kindKey);
  showSnack(doneText);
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
  syncPanelActive();
}

/* ============================================================
   СОБЫТИЯ
   ============================================================ */
function renderTxListOnly() {
  var list = $('#tx-list');
  if (!list) return;
  if (state.tx.view === 'calendar') { list.innerHTML = calendarHTML(state.tx.month); fitCalendarCells(); }
  else list.innerHTML = txGroupsHTML(txGroups());
}
var monthSwipeSuppress = false;
function onFormSwipeDown(e) {
  if (state.screen !== 'form' || state.sheetOpen) return;
  if (!e.target.closest || !e.target.closest('#form-content')) return;
  if (e.target.closest('input, button, .tf-select, .tf-field.sel, .tf-currency')) return;
  var sx = e.clientX, sy = e.clientY, swiped = false;
  var move = function (ev) {
    var dx = ev.clientX - sx, dy = ev.clientY - sy;
    if (swiped || Math.abs(dx) < 42 || Math.abs(dx) <= Math.abs(dy)) return;
    swiped = true;
    var kind = dx < 0 ? nextFormKind(state.form.kind) : previousFormKind(state.form.kind);
    if (kind) setFormKind(kind);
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
function onMonthStripDown(e) {
  var screen = state.screen;
  if (screen !== 'transactions' && screen !== 'budget') return;
  var strip = e.target.closest ? e.target.closest('.month-strip') : null;
  if (!strip) return;
  var sx = e.clientX, sy = e.clientY, swiped = false;
  var move = function (ev) {
    var dx = ev.clientX - sx, dy = ev.clientY - sy;
    if (swiped || Math.abs(dx) < 42 || Math.abs(dx) <= Math.abs(dy)) return;
    swiped = true;
    monthSwipeSuppress = true;
    setTimeout(function () { monthSwipeSuppress = false; }, 350);
    if (screen === 'transactions') shiftTxMonth(dx < 0 ? 1 : -1);
    else shiftBudgetMonth(dx < 0 ? 1 : -1);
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
  renderTransactions(delta);
}
function onPhoneClick(e) {
  var el = e.target.closest ? e.target.closest('[data-act]') : null;
  var act = el ? el.dataset.act : null;
  if (!act) return;
  if ((act === 'tx-month' || act === 'budget-month-select') && monthSwipeSuppress) return;
  switch (act) {
    case 'tab': goTab(el.dataset.tab); break;
    case 'open-settings': openSettings(); break;
    case 'settings-back': closeSettings(); break;
    case 'open-investments': openInvestFromSettings(); break;
    case 'invest-back': closeInvestments(); break;
    case 'invest-tab': state.invest.tab = el.dataset.tab; renderInvestments(); syncPanelActive(); break;
    case 'invest-search-clear': {
      state.invest.query = '';
      var invSearchInput = $('#invest-search');
      if (invSearchInput) invSearchInput.value = '';
      renderInvestSearchOnly();
      break;
    }
    case 'invest-type': state.invest.type = el.dataset.type; renderInvestSecuritiesResults(); break;
    case 'invest-open': openInvestSecurity(el.dataset.secid); break;
    case 'invest-op-add': openInvestForm(null); break;
    case 'invest-op-open': {
      var invOpenOp = state.invest.ops.filter(function (op) { return op.id === el.dataset.id; })[0];
      if (invOpenOp) openInvestForm(invOpenOp);
      break;
    }
    case 'invest-form-back': closeInvestForm(); break;
    case 'invest-form-type': {
      var invFormType = state.invest.form;
      if (invFormType) { invFormType.type = el.dataset.type; invFormType.error = ''; renderInvestForm(); }
      break;
    }
    case 'invest-pick-security': openSheet('invest-security'); break;
    case 'invest-sec-pick': {
      var invFormSec = state.invest.form;
      if (invFormSec) {
        invFormSec.secid = el.dataset.secid;
        invFormSec.error = '';
        closeSheetNow();
        renderInvestForm();
      }
      break;
    }
    case 'invest-form-date-open': {
      var invFormDate = state.invest.form;
      if (invFormDate) openDialog({ type: 'date', month: monthKeyOf(invFormDate.date), value: invFormDate.date });
      break;
    }
    case 'invest-form-save': saveInvestForm(); break;
    case 'invest-form-delete': requestInvestDelete(); break;
    case 'open-notifications': openNotifications(); break;
    case 'notifications-back': closeNotifications(); break;
    case 'budget-month-select': {
      var oldBudgetMonth = state.budgetMonth || '2026-12';
      state.budgetMonth = el.dataset.month;
      renderBudget(monthDir(oldBudgetMonth, state.budgetMonth));
      break;
    }
    case 'fab': openForm(newForm({ kind: 'expense' })); break;
    case 'variant-retry': state.variant = 'content'; syncPanelActive(); renderCurrent(); break;
    case 'qa-star': {
      var starAcc = ACCOUNTS.filter(function (a) { return a.id === el.dataset.id; })[0];
      if (!starAcc) break;
      if (state.qaDefaultAccount === starAcc.id) {
        state.qaDefaultAccount = null;
        showSnack(starAcc.name + ' перестал быть по умолчанию');
      } else {
        state.qaDefaultAccount = starAcc.id;
        showSnack(starAcc.name + ' выбран по умолчанию');
      }
      renderCurrent();
      if (state.sheet) renderSheet();
      break;
    }
    case 'qa-expense': tapExpenseTile(el.dataset.ckId); break;
    case 'qa-add': {
      if (el.dataset.kind === 'incomes') openNewCategoryScreen('income');
      else if (el.dataset.kind === 'accounts') openNewAccountScreen();
      else openNewCategoryScreen('expense');
      break;
    }
    case 'qa-dot': {
      var strip = $('#qa-content .qa-strip[data-strip="' + el.dataset.kind + '"]');
      if (strip) strip.scrollTo({ left: Number(el.dataset.page) * strip.clientWidth, behavior: 'smooth' });
      break;
    }
    case 'tx-month': {
      var oldTxMonth = state.tx.month;
      state.tx.month = el.dataset.month;
      state.tx.selectedDate = null;
      renderTransactions(monthDir(oldTxMonth, state.tx.month));
      break;
    }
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
    case 'acct-edit': openAccountEdit(); break;
    case 'acct-edit-back': closeAccountEditScreen(); break;
    case 'newcat-icon': if (state.qaNewCategory) { state.qaNewCategory.icon = el.dataset.icon; renderNewCategoryScreen(); } break;
    case 'newcat-save': saveNewCategory(); break;
    case 'newcat-back': closeNewCategoryScreen(); break;
    case 'newacct-save': saveNewAccount(); break;
    case 'newacct-back': closeNewAccountScreen(); break;
    case 'acct-save': saveAccount(); break;
    case 'acct-show-all': {
      var acc2 = ACCOUNTS.filter(function (a) { return a.id === state.qaSheetAccount; })[0];
      if (!acc2) break;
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
    case 'acct-inbalance': if (state.qaDraft) { state.qaDraft.includeInBalance = !state.qaDraft.includeInBalance; renderAccountDraft(); } break;
    case 'acct-inreport': if (state.qaDraft) { state.qaDraft.showInReport = !state.qaDraft.showInReport; renderAccountDraft(); } break;
    case 'acct-icon': if (state.qaDraft) { state.qaDraft.icon = el.dataset.icon; renderAccountDraft(); } break;
    case 'form-pick': openFormPicker(el.dataset.pick, el.dataset.line); break;
    case 'form-pick-pick': formPickerPick(el.dataset.value); break;
    case 'form-back': closeForm(); break;
    case 'form-kind': setFormKind(el.dataset.kind); break;
    case 'tag-remove': {
      var fTag = state.form;
      if (!fTag) break;
      var tagToRemove = TAGS.filter(function (t) { return t.name === el.dataset.name; })[0];
      if (tagToRemove) { delete fTag.selectedTags[tagToRemove.id]; renderForm(); }
      break;
    }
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
      } else if (dd2 && dd2.type === 'date' && state.invest.form) {
        state.invest.form.date = el.dataset.date;
        closeDialog();
        renderInvestForm();
      }
      break;
    }
    case 'range-apply': applyRangeDialog(); break;
    case 'login-submit': submitLogin(); break;
    case 'login-pwd-toggle': state.login.showPwd = !state.login.showPwd; renderLogin(); break;
    case 'login-register': showRegister(); break;
    case 'register-back': showLogin(); break;
    case 'register-submit': submitRegister(); break;
    case 'register-pwd-toggle': state.register.showPwd = !state.register.showPwd; renderRegister(); break;
    case 'register-pwd2-toggle': state.register.showPwd2 = !state.register.showPwd2; renderRegister(); break;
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
    case 'pinsetup-skip':
      if (state.pin && state.pin.step !== 'saving') closePinSetup();
      break;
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
  if (kind === 'register-email' || kind === 'register-pwd' || kind === 'register-pwd2' || kind === 'register-name') {
    if (kind === 'register-email') { state.register.email = t.value; state.register.emailTouched = true; }
    else if (kind === 'register-pwd') { state.register.password = t.value; state.register.passwordTouched = true; }
    else if (kind === 'register-pwd2') { state.register.passwordConfirm = t.value; state.register.confirmTouched = true; }
    else state.register.name = t.value;
    updateRegisterError();
    return;
  }
  if (kind === 'invest-search') {
    state.invest.query = t.value;
    renderInvestSearchOnly();
    return;
  }
  if (state.screen === 'invest-form' && state.invest.form) {
    var invForm = state.invest.form;
    if (kind === 'invest-account') {
      invForm.account = t.value;
    } else if (kind === 'invest-qty' || kind === 'invest-price' || kind === 'invest-value') {
      var invClean = sanitizeAmountInput(t.value);
      if (invClean !== t.value) t.value = invClean;
      if (kind === 'invest-qty') invForm.qty = invClean;
      else if (kind === 'invest-price') invForm.price = invClean;
      else invForm.value = invClean;
    } else if (kind === 'invest-time') {
      var invDigits = t.value.replace(/[^0-9]/g, '').slice(0, 4);
      var invTime = invDigits.length >= 3 ? invDigits.slice(0, 2) + ':' + invDigits.slice(2) : invDigits;
      if (invTime !== t.value) t.value = invTime;
      invForm.time = invTime;
    }
    invForm.error = '';
    var invFormErr = $('#invest-form-err');
    if (invFormErr) invFormErr.remove();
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
  if (kind === 'newcat-name') {
    if (state.qaNewCategory) { state.qaNewCategory.name = t.value; state.qaNewCategory.nameError = false; }
    return;
  }
  if (state.screen === 'form' && state.form) {
    var f = state.form;
    if (kind === 'amount' || kind === 'line-amount') {
      var cleanAmount = sanitizeAmountInput(t.value);
      if (cleanAmount !== t.value) t.value = cleanAmount;
    }
    if (kind === 'amount') { f.amount = cleanAmount; f.error = null; }
    else if (kind === 'desc') { f.description = t.value; }
    else if (kind === 'line-amount') {
      var line = findLine(f, t.dataset.line);
      if (line) line.amount = cleanAmount;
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
  if (state.screen === 'register' && (t.dataset.input === 'register-email' || t.dataset.input === 'register-pwd' || t.dataset.input === 'register-pwd2' || t.dataset.input === 'register-name')) {
    e.preventDefault();
    submitRegister();
  }
}
function onPanelClick(e) {
  var b = e.target.closest ? e.target.closest('button') : null;
  if (!b) return;
  if (b.dataset.panel) {
    var p = b.dataset.panel;
    if (p.indexOf('invest') === 0) closeSheetNow();
    if (p === 'budget') goTab('budget');
    else if (p === 'quickadd') goTab('quickadd');
    else if (p === 'transactions') goTab('transactions', { view: 'list', month: '2026-12' });
    else if (p === 'transactions-calendar') goTab('transactions', { view: 'calendar', month: '2026-12' });
    else if (p === 'accounts') goTab('accounts');
    else if (p === 'analytics') goTab('analytics');
    else if (p === 'planning') goTab('planning');
    else if (p === 'settings') openSettings();
    else if (p === 'invest-securities') {
      state.variant = 'content';
      state.invest.tab = 'securities'; state.invest.query = ''; state.invest.type = 'all';
      showBaseScreen('investments'); renderInvestments(); syncPanelActive();
    }
    else if (p === 'invest-rates') {
      state.variant = 'content';
      state.invest.tab = 'rates';
      showBaseScreen('investments'); renderInvestments(); syncPanelActive();
    }
    else if (p === 'invest-ops') {
      state.variant = 'content';
      state.invest.tab = 'operations';
      showBaseScreen('investments'); renderInvestments(); syncPanelActive();
    }
    else if (p === 'invest-stock') {
      state.variant = 'content';
      openInvestSecurity('SBER');
    }
    else if (p === 'invest-bond') {
      state.variant = 'content';
      openInvestSecurity('RU000A10DQA8');
    }
    else if (p === 'invest-form') {
      state.variant = 'content';
      openInvestForm(null);
    }
    else if (p === 'notifications') openNotifications();
    else if (p === 'form') {
      if (TABS.indexOf(state.screen) < 0) { state.tab = state.tab || 'quickadd'; showBaseScreen(state.tab); }
      openForm(newForm({ kind: 'expense' }));
    } else if (p === 'login') showLogin();
    else if (p === 'register') showRegister();
    else if (p === 'pinsetup-after-login') openPinSetup('quickadd', true);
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
    else if (p === 'new-account') {
      closeSheetNow();
      state.variant = 'content';
      state.tab = 'quickadd';
      showBaseScreen('quickadd');
      renderQuickAdd();
      openNewAccountScreen();
    }
    else if (p === 'account-edit') {
      closeSheetNow();
      state.variant = 'content';
      state.tab = 'quickadd';
      showBaseScreen('quickadd');
      renderQuickAdd();
      openAccountEdit('a1');
    }
    else if (p === 'new-category-expense' || p === 'new-category-income') {
      closeSheetNow();
      state.variant = 'content';
      state.tab = 'quickadd';
      showBaseScreen('quickadd');
      renderQuickAdd();
      openNewCategoryScreen(p === 'new-category-income' ? 'income' : 'expense');
    }
    return;
  }
  if (b.dataset.variant) {
    state.variant = b.dataset.variant;
    syncPanelActive();
    if (TABS.indexOf(state.screen) >= 0) renderCurrent();
    else if (state.screen === 'investments' || state.screen === 'invest-form') renderCurrent();
    else {
      closeSheetNow(); closeDialog();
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
  else if (s === 'investments') renderInvestments();
  else if (s === 'invest-form') renderInvestForm();
  else if (s === 'form') renderForm();
  else if (s === 'new-category') renderNewCategoryScreen();
  else if (s === 'new-account') renderNewAccountScreen();
  else if (s === 'account-edit') renderAccountEditScreen();
  else if (s === 'login') renderLogin();
  else if (s === 'register') renderRegister();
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
  window.addEventListener('resize', fitCalendarCells);
  $('#phone').addEventListener('click', onPhoneClick);
  $('#phone').addEventListener('input', onPhoneInput);
  $('#phone').addEventListener('keydown', onPhoneKeydown);
  $('#phone').addEventListener('scroll', function () { this.scrollTop = 0; this.scrollLeft = 0; });
  $('#phone').addEventListener('pointerdown', onQaPointerDown);
  $('#phone').addEventListener('pointerdown', onMonthStripDown);
  $('#phone').addEventListener('pointerdown', onFormSwipeDown);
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
    else { closeDialog(); syncPanelActive(); }
  });
  goTab('quickadd');
}
init();
})();
