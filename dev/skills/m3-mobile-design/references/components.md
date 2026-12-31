# Компоненты M3: что, когда и как

Канон: сначала смотрим готовый рендер в каталоге (скил compose-catalog, каталог m3),
потом используем. Размеры — dp; скругления — 4/8/12/16/28/полные по роли.

## Навигация и каркас
- Top app bar — заголовок экрана: центр-выравнивание 48 dp (compact) или 64 dp;
  слева навигация/назад, справа действия; цвет surface, скролл-контейнер surface.
- Bottom app bar — редко; предпочтительнее nav bar или FAB.
- Navigation bar — 3–5 вкладок-разделов одного уровня; активная — пилюля
  secondaryContainer с иконкой onSecondaryContainer; высота 80 dp.
- Navigation rail (планшеты/landscape) и Navigation drawer (глубокая иерархия) —
  альтернативы; drawer для редких/настроечных разделов.
- FAB — одно главное действие экрана: 56×56, primaryContainer; расширенный FAB
  (иконка+подпись) для главного действия с текстом. Два FAB на экран — ошибка.
- Tabs (secondary) + TabRow — фильтры/представления внутри экрана, не разделы.

## Кнопки (высота 40 dp, corner 8)
- Filled — главное действие, одна на экран.
- Filled tonal — второе по значимости, primaryContainer.
- Outlined — средняя важность, граница outline.
- Text — низкая важность (в карточках/меню).
Иконка 18 dp, подпись 14/500 капсом по стандарту (можно строчными по бренду).
Состояние disabled: onSurface 12% фон, 38% текст.

## Ввод
- Text field — filled (подпись внутри) или outlined (подпись снаружи): label,
  supporting text, leading/trailing icon, error-состояние (рамка error + текст ошибки).
  Высота 56 dp у filled/outlined стандарта; компактные проекты берут 40 dp.
- Switch — track 52×32, thumb 24; on = primary; off — контур outline.
- Checkbox / Radio — 18 dp, первичный цвет; радио для взаимоисключающего.
- Slider — 44 dp тач-зона, активный трек primary.
- Search bar — пилюля, surfaceContainerHigh, фокус меняет тон/высоту (см. GoPinkMoney).
- Date/time pickers — системные диалоги M3, не свои календари.

## Контент
- Card — 12 dp corner: filled (surfaceContainerHighest…/surfaceContainerLowest),
  outlined, elevated; единый стиль карточек на экране.
- List item — 1/2/3 строки: leading (аватар 40/иконка), headline, supporting, trailing;
  высоты 56/72/88 dp.
- Chip — 32 dp: assist (действие), filter (выбор, с галочкой), input (ввод/удаление),
  suggestion; выбранный filter — secondaryContainer или primary.
- Progress — linear 4 dp / circular 4 dp толщина; indeterminate и determinate.
- Badge, tooltip, divider (1 dp outlineVariant), menu (corner 4, 8 dp паддинги).

## Обратная связь и оверлеи
- Snackbar — inverseSurface/inverseOnSurface, 4 dp corner, одно действие, 4–10 с.
- Bottom sheet (modal) — 28 dp верхние углы, drag handle 32×4, surfaceContainerLow,
  скрим scrim; для выбора/деталей, не для больших форм без нужды.
- Dialog — 28 dp, заголовок 24/700, текст, 1–2 действия (destructive — error);
  ширина ~280–320 dp.
- Menu (dropdown) — corner 4, пункты 48 dp, выбранный с галочкой.
- Scroll behavior — верхний бар может скрываться; навигация остаётся.

## Ловушки
- Не путать nav bar (разделы) и tabs (представления).
- Не ставить Filled рядом с Filled; иерархия через один filled-акцент.
- В шторках/диалогах не делать вложенные скроллы без якоря.
- Состояния: у каждой интерактивной штуки — hover/pressed/focus/disabled/error.
- Пустое состояние — компонент, а не «пусто» (см. ux-canons.md).
