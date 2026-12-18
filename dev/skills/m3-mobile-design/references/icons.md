# Иконки M3

## Источники
1. Material Symbols — переменный шрифт/набор Google: варианты outlined / rounded /
   sharp, вес 400–700, fill 0/1, optical size 20/24/40/48. Рекомендуемый способ для
   новых макетов: одна семья, вес подбирается ролью (400 интерфейс, 500–700 акценты).
2. @material-design-icons/svg (npm) — фиксированные пути Filled/Outlined/… 24×24 —
   для встраивания SVG-путей в HTML-прототипы и справочников (так сделано в
   procoins-html-mockup/icons-data.js).
3. Свой лист-спрайт (паттерн ProCoins procoins_icons.webp): 96×96 px ячейки,
   16 колонок, токены a1..p5; в CSS — mask-image + background-color для тонировки.
   Так хранят брендовые иконки счетов/категорий.

## Канон
- Сетка 24×24 dp, живой штрих 2 dp, оптически выровненные глифы.
- Один вариант на весь экран (не смешивать outlined и filled для одной роли);
  filled — активное/выбранное, outlined — покой/вторичное (или наоборот, но
  консистентно).
- Размеры: 18 dp в кнопках/чипах, 20 dp в полях, 24 dp в барах и меню, 32–40 dp —
  крупные аватары-иллюстрации. Тач-зона всегда ≥ 48 dp вокруг иконки-кнопки.
- Цвет: onSurfaceVariant по умолчанию; primary — активное/ссылка; onPrimary — на
  заливке; error — только ошибки. Для тонированных аватаров: цвет категории с
  alpha-фоном 16–18% и tint = смесь 65% цвета + 35% onSurface.
- contentDescription обязателен у смысловых иконок; декоративные — null/aria-hidden.
- Не использовать эмодзи и иконки «из чужого набора» в одном ряду с Material.

## Скрипт
scripts/fetch-icons.py — скачивает нужные иконки из @material-design-icons/svg и
собирает файл вида window.ICONS = {filled: {...}, outlined: {...}} для HTML-прототипов.
Пример: python3 scripts/fetch-icons.py --set filled --set outlined home settings add
