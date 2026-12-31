---
name: procoins-html-mockup
description: Кликабельный HTML-прототип GoPinkMoney (18 экранов и оверлеев, светлая и тёмная темы) — открыть, обновить под изменения приложения, прогнать сценарии и переснять превью. Использовать, когда нужно показать или поправить макет, сверить его с рендерами @Preview, добавить экран или состояние, либо провести UX-ревью до реализации в коде.
---

# HTML-прототип GoPinkMoney

Кликабельный макет 1:1 лежит в [prototype/](prototype/): 18 экранов + оверлеи (шторки,
диалоги, меню), включая бюджет, пустые экраны счетов и уведомлений, раздел «Инвестиции»
GoPinkMoney (бумаги, курсы, операции, форма); две темы, переходы 240/150 мс,
данные декабря 2026. Собирается без
сборки и SDK — открывается в браузере. В APK не входит и модуль приложения не трогает
(живёт в блоке `dev/skills/`, не в `app/`).

## Быстрый старт

1. Открыть `prototype/index.html` в браузере (двойной клик или
   `python3 -m http.server` в папке `prototype/`).
2. Вход: `demo@procoins.ru` / `secret`; PIN `1234`. Демо-дата зафиксирована:
   «сегодня» — 12.12.2026, «вчера» — 11.12.2026.
3. Панель слева: экраны, оверлеи, варианты Content / Empty / Error, тема (светлая/тёмная).
4. Подробности — [prototype/README.md](prototype/README.md): таблица источников 1:1,
   сценарии, упрощения, проверка.

## Когда использовать

- Показать/согласовать UX экрана или нового блока до кода.
- Проверить состояния: loading / empty / error / disabled, обе темы.
- Сверить поведение и переходы с приложением (сценарии Playwright).
- Обновить макет после изменений в приложении.

Не использовать как источник истины по геометрии и цвету: истина — код
(`Theme.kt`, `Type.kt`, `dimens.xml`, `strings.xml`) и рендеры `@Preview`.
Канон M3 — скил `m3-mobile-design`; процесс — `design-workflow`.

## Структура

| Файл | Что внутри |
|---|---|
| `prototype/index.html` | оболочка: панель, телефон, каркас экранов и оверлеев |
| `prototype/styles.css` | токены (48 ролей light/dark), типографика, геометрия, компоненты |
| `prototype/app.js` | данные, рендер экранов, состояния, переходы, обработчики |
| `prototype/icons-data.js` | пути Material Icons (Filled/Outlined) и Material Symbols Outlined для нового appbar |
| `prototype/tb-icons.js` | справочник `tb_icon` с gopinkmoney.ru (120 записей, 65 со SCOPES = account) |
| `prototype/fonts/` | Roboto Regular/Medium/Bold/Black из `res/font` приложения |
| `prototype/assets/bank-logos/` | 53 логотипа банков из `tb_icon.LOGO` |
| `prototype/preview.png` | лист 28 состояний |
| `scripts/capture-preview.js` | снимает 28 состояний Playwright'ом |
| `scripts/make-preview-montage.py` | собирает `preview.png` из снимков (PIL) |

## Обновление после изменений приложения

Порядок синхронизации (после правок темы, типографики или экрана):

1. **Цвет** — роли из `Theme.kt` → CSS-переменные `:root` и `html.dark` в `styles.css`.
   Имена ролей — kebab-case (`--primary-container`), значения — как в `Theme.kt`.
2. **Типографика** — `AppType`/`Type.kt` → классы `.t-*` и размеры в `styles.css`
   (6 базовых размеров / 8 слотов + `S7TopBar`: шапка 56 dp, 22/28 Regular, подзаголовок 12/16;
   новые размеры под экран не заводятся).
3. **Геометрия** — `dimens.xml` → CSS (желоб 16, карточка 20, кнопка 52/r14, поле 40/r14,
   app bar 56, FAB 80/r20, тулбар 64/r32, тач-цель 48; порог компактной пары — 404 dp
   (`floating_bar_pair_width`; на прототипе пара центрируется): FAB 56, padding 4,
   ниже 360 dp — горизонтальный скролл).
4. **Строки и данные** — `strings.xml` и мок-данные в `app.js`; денежный формат —
   типографский минус U+2212 и NBSP, как в `Money.kt`.
5. **Иконки** — Material: `../m3-mobile-design/scripts/fetch-icons.py`; счета и статьи —
   `tb_icon`: `prototype/tb-icons.js` и логотипы `prototype/assets/bank-logos/`.
6. **Переходы** — `AppNav.kt`: слайд 240 мс FastOutSlowIn, тулбар 150 мс.
7. Зафиксировать изменение в разделе «Синхронизация» `prototype/README.md` и переснять
   превью (ниже).

## Сборка превью

    node scripts/capture-preview.js --out /tmp/procoins-shots
    python3 scripts/make-preview-montage.py --shots /tmp/procoins-shots

Нужны Playwright (Firefox) и Pillow. Если Playwright установлен не глобально, указать
путь: `PLAYWRIGHT_PATH=/path/to/playwright node scripts/capture-preview.js`.

## Приёмка макета (перед аппрувом)

- [ ] Сценарии Playwright проходят, ошибок консоли нет (вход, форма, операции, аналитика,
      планы, настройки, замок, создание кода, шторки, Empty/Error).
- [ ] Обе темы; токены совпадают с `Theme.kt`; шрифты и иконки локальные.
- [ ] Состояния Empty/Error показывают подсказку/повтор; формы валидируются.
- [ ] Все переходы и анимации совпадают с `AppNav.kt`.
- [ ] Суммы сходятся (день/месяц/структура), TODAY фиксирован.
- [ ] После синхронизации `preview.png` переснят.

## Упрощения и границы

Биометрия и QR-скан — заглушки; «свой период» — два поля дат; нет реального бэкенда,
Android-кнопки «назад» и глубоких ссылок; a11y-дерево неполное (ARIA у части элементов).
Подробнее — `prototype/README.md`.
