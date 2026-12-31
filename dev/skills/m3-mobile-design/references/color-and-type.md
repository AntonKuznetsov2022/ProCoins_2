# Цвет и типографика M3

## Цветовая система

M3-схема — это **48 ролей** (primary, onPrimary, primaryContainer, …, surfaceContainer*,
outline*, fixed*). Роли, а не конкретные hex: компонент ссылается на роль, и та же
вёрстка переживает смену бренда и тёмную тему. Список ролей — в ROLES внутри
scripts/make-scheme.mjs (совпадает с полями ColorScheme Compose).

Семантика ролей:
- primary / onPrimary — главный акцент (кнопки, активные элементы, доходы/плюсы).
- primaryContainer / onPrimaryContainer — тональный акцент (FAB, tonal-кнопки,
  выделения, бейджи).
- secondary / secondaryContainer — второстепенный акцент (пилюля активной вкладки,
  иконки-подписи разделов).
- tertiary / tertiaryContainer — только декор (акценты роста, зелёный успех, chip-декор).
- error / errorContainer — ошибки, деструктив, перерасход/минус; не для декора.
- surface* — фоны и контейнеры: surface (экран), surfaceContainerLow…Highest (поля,
  поиск, диалоги, треки прогресса), surfaceContainerLowest (карточки).
- onSurface / onSurfaceVariant — текст и вторичный текст/иконки.
- outline / outlineVariant — рамки полей, разделители, контур плавающего тулбара.
- inverseSurface/OnSurface — снекбар, тултипы, ghost-элементы.
- scrim — затемнение под шторками/диалогами.
- fixed* — пары для экспрессив-поверхностей (M3 2024+).

Тёмная тема — не «инвертировать», а пересчитать роли из тех же сидов (скрипт делает
обе схемы). В тёмной primary — светлый тон (например #81D5CB), контейнеры — тёмные.

### Генерация схемы

    node scripts/make-scheme.mjs --primary '#6750A4' --secondary '#625B71' \
         --tertiary '#7D5260' --neutral '#FFFFFF' --variant tonalSpot \
         --contrast 0 --palette web --out ./myapp
    # Учебный вызов, не схема GoPinkMoney. Режим web фиксирует хрому primary = 36
    # и палитру «Пульс» не строит. Готовые роли — ui/theme/Theme.kt.
    # Прежние teal-сиды #005C55 / #005F29 / #FCFCFF тоже больше не совпадают с темой.

Входы:
- --primary — сид главного цвета (любой hex, HCT сам вытащит тон/хрому).
- --secondary (необязательно; по умолчанию = primary) — сид второстепенного.
- --tertiary — сид декоративного акцента.
- --neutral — сид нейтрали (обычно почти-белый, например #FFFFFF или #F7F9FF).
- --variant — tonalSpot (по умолчанию), vibrant, expressive, neutral, monochrome,
  fidelity, content, rainbow, fruitSalad.
- --contrast — 0 (стандарт), 1 (medium), -1 (reduced).
- --palette web — семантика веб-конструктора (primary chroma 36, secondary 16,
  neutralVariant 8); --palette hct — классика themeFromSourceColor.

Выходы: tokens.css (все 48 ролей, светлая + html.dark), tokens.json. CSS-имена ролей —
как переменные var(--primary) и т.д.; в Compose — поля ColorScheme с теми же именами.

Для точных ролей проекта читай `Theme.kt`. Команда выше — иллюстрация флагов под
текущие сиды «Пульс», а не второе место, где палитра задаётся.

### Контраст

- Текст нормальный 4.5:1, крупный (≥24 px или ≥18.7 px bold) 3:1 — пары onSurface/
  surface, onPrimary/primary и т.д. уже подобраны системой; проверять только
  нестандартные комбинации (цвет на цвет).
- Границы и иконки интерфейса: 3:1 (outline на surface, тумблер в off-состоянии).
- Цвет не единственный носитель смысла: + иконка/текст/подчёркивание.

## Типографика

Шкала M3 (размер / межстрочный / трекинг):
- displayLarge 57/64 (-0.25), displayMedium 45/52 (0), displaySmall 36/44 (0);
- headlineLarge 32/40 (0), headlineMedium 28/36 (0), headlineSmall 24/32 (0);
- titleLarge 22/28 (0), titleMedium 16/24 (0.15), titleSmall 14/20 (0.1);
- bodyLarge 16/24 (0.5), bodyMedium 14/20 (0.25), bodySmall 12/16 (0.4);
- labelLarge 14/20 (0.1), labelMedium 12/16 (0.5), labelSmall 11/16 (0.5).

Правила:
- Экран строим на ограниченном наборе: 1 display + 1–2 headline + 1 title +
  bodyMedium/bodyLarge + label. Обычно достаточно 4–6 слотов (в GoPinkMoney — 6/8).
- Основной текст ≥ 16 sp (bodyLarge) или 14 с оговоркой; подписи не меньше 11–12.
- Вес: Regular 400 / Medium 500 / Bold 700; иерархия — размером, весом и цветом
  (onSurface vs onSurfaceVariant), не капсом для основного текста.
- Цифры в таблицах/суммах — табличные (font-feature tnum), чтобы колонки не прыгали.
- Шрифт: системный (Roboto на Android) или брендовый с лицензией; в HTML-прототипах
  подключать файлы локально (как в procoins-html-mockup/fonts).
- Проверять font scale 200% (крупный шрифт системы): лейауты не должны ломаться.
