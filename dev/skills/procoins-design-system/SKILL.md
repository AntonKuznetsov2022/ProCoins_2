---
name: procoins-design-system
description: "Дизайн-система GoPinkMoney по факту кода: 48 цветовых ролей, шкала типографики и AppType, геометрия из dimens.xml, каркас и плавающий тулбар, компоненты ui/components, реестр осознанных девиаций от M3 и команды гейтов. Использовать перед любой правкой UI в GoPinkMoney — новый экран, ревью, сверка токенов, вопрос «как у нас принято», или при синхронизации макета."
---

# Дизайн-система GoPinkMoney (проектный скил)

Запреты — AGENTS.md §5–§6. Спецификация каркаса, палитры и геометрии — этот файл
(вынесена из AGENTS.md, чтобы правила проекта оставались короткими). Значения — код:
ui/theme/Theme.kt, Type.kt, res/values/dimens.xml, strings.xml. Дальше — audit
dev/docs/m3-audit-2026-12-17.md и HTML-прототип. Если этот файл и код разошлись, файл
правится тем же change-set'ом. Канон M3 — ../m3-mobile-design/.

## Когда использовать

- Новый экран/блок/состояние в GoPinkMoney или правка существующего.
- Вопросы «какие токены/отступы/шрифты у нас», «как выглядит компонент».
- Ревью вёрстки, сверка макета с рендерами, проверка девиаций.
- Синхронизация HTML-прототипа после изменений приложения.

## Цвет

- 48 ролей ColorScheme в двух темах — ui/theme/Theme.kt (единственное место с Color(0x…) в UI).
  Все роли заданы явно; незаданная роль молча падает в baseline Material — это дефект.
- Палитра «Пульс», material-color-utilities 0.2.6 (офлайн, 17.12.2026): primary-семейство
  и нейтрали — Fidelity, seed #FF692D, contrast 0, Match выкл.; secondary — кастомная
  тональная палитра от #FFD7C4, chroma 16; tertiary — от #00A2C7, chroma 24; error —
  от #CE2C31, chroma 84, blend off. Fixed-роли primary — из Fidelity, secondary/tertiary —
  из своих палитр (тона 90/80/10/30). Входы, версия и дата — KDoc шапки Theme.kt; сверка —
  m3-scheme.json, styles.css прототипа и dev/skills/procoins-html-mockup/prototype/.
  Старые teal-входы (#005C55/#005F29/#FCFCFF, Tonal Spot) устарели. Руками hex не крутить;
  новых зависимостей для генерации не добавлять (у m3-mobile-design свой package.json).
- Ключевые значения: light primary #AA3700, primaryContainer #FF692D, surface #FFF8F6,
  error #BA1823; dark primary #FFB59B, surface #1D100C, error #FFB3AE; оба primaryContainer
  #FF692D. Остальное — Theme.kt или styles.css прототипа.
- AppColors — четыре роли вне схемы: success/onSuccess/successContainer/onSuccessContainer,
  доступ через MaterialTheme.appColors. Seed #2B9A66, chroma 40, тона 40/80, контейнеры 90/30.
  Роли ColorScheme не заменяются. Производство читает success (#1A6B46 / #89D7A8, контраст
  к surface 6,18 / 10,91); остальные три закреплены AppColorsTest и не удаляются как мёртвые.
- Семантика D1′: доход → AppColors.success; расход и ошибки → error; бренд-заливки (CTA, FAB,
  выбранные чипы) → primaryContainer/onPrimaryContainer; тонкая графика (прогресс, кольца,
  столбцы) → primary, на inverseSurface — inversePrimary; tertiary — только циан-декор.
  primaryContainer нельзя использовать как текст или мелкую иконку на светлом, белый текст
  на нём запрещён. Контраст не-текстовой графики — ≥3:1 (primaryContainer на светлом и на
  inverseSurface не проходит — проверено расчётом).
- Карточки: светлая тема — surfaceContainerLowest, тёмная — surfaceContainerLow (светлее
  surface) + контур outlineVariant. Тёмный surfaceContainerLowest темнее surface — не брать.

## Типографика

Шкала BRD-05: 6 базовых размеров / 8 слотов + S6-small (caption 10/12) + S7TopBar для шапки M3:

| Стиль | Размер/интерлиньяж | Вес | Где |
|---|---|---|---|
| S1 | 40/48 | Bold | displayLarge; крупные суммы-герои |
| S2 | 24/30 | Bold | displaySmall: amountPrimary, H1 быстрого ввода |
| S3 | 20/26 | Bold | headlineMedium: amountField |
| S4 | 16/22 | Medium | titleLarge/Medium/Small: bodyEmphasis, dialogTitle, dialogButton |
| S5 | 14/20 | Regular | bodyLarge/Medium: body, amountRow |
| S6 | 12/16 | Regular/Medium/Bold | labelLarge (cta, капс), labelMedium (meta +0.2), bodySmall (supporting) |
| S6-small | 10/12 | Regular | caption: плотная мета плитки быстрого ввода (бюджет / процент) |
| S7 | 22/28 | Regular | topBarTitle (слот Typography.titleLarge) для шапки 56 |

- Type.kt — единственное место с fontSize/FontWeight/FontFamily; в экранах — только AppType:
  amountPrimary, amountField, amountRow, amountEmphasis, sectionHeader, cardHeader,
  bodyEmphasis, body, supporting, caption, meta, metaNumeric, topBarTitle, dialogTitle,
  dialogButton, fieldLabel, field, cta. MaterialTheme.typography.* в экранах запрещён.
- Новые размеры и роли под конкретный экран не заводятся (BRD-05 §3.3, AC-10). S8–S11 и роли
  screenTitle/sectionTitle/tileName/tileValue/tileMeta удалены в #254; быстрый ввод использует
  bodyEmphasis / supporting / metaNumeric / caption (H1 не выводится).
- Поля (ввод, выбор, дата, метки, подкатегория): текст и placeholder внутри поля —
  AppType.field (S5 14/20 Regular), подпись над полем — supporting (S6 12/16);
  bodyEmphasis внутри поля не используется. В прототипе это .tf-field и .tf-select .value.
  Выбор значения из поля — только нижняя шторка FormPickerSheet, не выпадающий список;
  поле открывает AppPickerField (40) или FormSelectField (52), без стрелки и меню.
- tnum для сумм; типографский минус U+2212 и NBSP в Money.kt; даты «Сегодня/Вчера».
- Системный fontScale принудительно 1f — осознанное решение, девиация D8 (audit §10).

## Геометрия (dimens.xml)

- Жёлоб экрана 16; верх 8, низ 24; под FAB 104; шапка 56 (expandedHeight); кнопка 52 — пилюля
  (Expressive CornerFull, без радиуса button_corner); поле 40 / r14; карточка 20, паддинги
  14/12; строка 12/9; чипы 32 / r8; прогресс 5;
  аватар списка 40, иконка 20; тулбар 64 / r32, padding 8×12, индикатор 48, иконка 24;
  FAB 80 / r20, иконка 28; компакт пары (при ширине <404 dp) — FAB 56, padding 4, ниже 360 dp —
  горизонтальный скролл ряда; диалог/шторка 28; поиск 40→48 пилюля; тач-цель 48;
  иконки 18/20/24/32/40; сетка 8 dp, крупные зазоры 20–24 — только между блоками.
- Быстрый ввод: плитка расходов 108 dp, поступлений и счетов 96 dp (без пустого слота меты), r16, 4 колонки, gap 10×8, кольцо 44, мета бюджета — caption 10/12 в одну строку (слот 12 dp), цвет onSurfaceVariant 80%; заголовка H1 нет, только месяц. У плитки счёта по умолчанию внутри контура справа сверху — звезда-маркер (иконка 12 dp, отступ из `dimens.xml`, только у выбранного счёта, не нажимается); у остальных плиток звезды нет. В шапке шторки — звезда-переключатель (тач-цель 48 dp, иконка 24 dp): заполненная primary у выбранного, контурная onSurfaceVariant у остальных. В конце каждого блока — плитка «+»: пунктирный контур r16 (штрих из `quickadd_add_dash`), иконка 24 dp `primary`, без видимой подписи (только contentDescription для TalkBack), последняя в ленте блока; в пустом блоке она единственная. Пустая доска показывает те же три блока с плюс-плитками и не выводит подсказок.
- Бюджет: месяц — общая лента месяцев (48, индикатор 3, свайп 48), hero-кольцо 184/толщина 12, иконка лимита 34, заглушка 72/40.

## Каркас и плавающий тулбар

Нормативная спецификация, раньше жившая в AGENTS.md §5. Запреты (один каркас, нет
NavigationBar / DockedToolbar / FAB-меню) остаются в §5.

- Каркас экрана — AppScreenScaffold (топбар, отступы, insets). Шапка — app_bar_height
  (56) через expandedHeight, не Modifier.height: M3 small — 64, девиация D3′ (audit §10).
  Заголовок — AppType.topBarTitle (titleLarge 22/28), подзаголовок — meta 12/16; две строки
  помещаются.
- На вкладках шапка — бренд «GoPinkMoney» с колоколом (пустой экран уведомлений) и аватаром
  → «Настройки». «Настройки» — дочерний экран с «Назад», в панель вкладок не входит.
  Вкладок шесть: Бюджет (первая), Быстрый ввод, Операции, Счета, Аналитика, Планы.
  «Счета» — пустой экран-заглушка.
- Иконки вкладок — Material Symbols Outlined (векторные drawable) без подписей, подпись —
  в contentDescription. Остальные иконки — Material Icons Filled/Outlined/AutoMirrored (D11).
- Панель вкладок живёт в MainScaffold: плавающий HorizontalFloatingToolbar поверх контента.
  Полосы-подложки под ним нет, список скроллится под таблеткой (tabContentPadding), пара
  «таблетка + кнопка» центрируется целиком.
- Высота пары — floating_toolbar_height. Скругление таблетки — floating_toolbar_corner (32),
  FAB — floating_corner (20), размер FAB — floating_fab_size. Индикатор выбранной вкладки —
  круг floating_toolbar_indicator_size, иконка вкладки — floating_toolbar_icon_size.
  Тень floating_toolbar_elevation и волосяной контур floating_toolbar_border, чтобы панель
  не сливалась с текстом, который уходит под неё.
- Светлая тема: контейнер surfaceContainerLowest (белый, как на макете), контур outlineVariant.
  Тёмная: surfaceContainerHigh и контур outline (outlineVariant там не читается).
- Нажатие вкладки красится ровно в secondaryContainer (тот же цвет, что у активного круглого
  индикатора), без полупрозрачного ripple.
- Рядом — FloatingActionButton Expressive-размера 80 dp, r20, иконка 28: открывает форму
  операции и доступен на каждой вкладке. Кнопка добавления принадлежит каркасу.
- Пара из 404 dp (floating_bar_pair_width) на экранах уже 404 dp переходит в компакт: FAB 56,
  горизонтальный padding тулбара 4 (floating_fab_size_compact,
  floating_toolbar_padding_horizontal_compact). При ширине меньше 360 dp
  (floating_bar_compact_width) ряд прокручивается по горизонтали — тач-цели 48 dp не сжимаются.

## Компоненты (ui/components/)

Перед созданием нового компонента — пройтись по этому списку, `ui/components` и прототипу:
если аналог есть, переиспользуем или расширяем его; новый компонент заводим только при
отсутствии аналога и добавляем сюда же в список.

AppScreenScaffold (шапка+snackbar+FAB+insets, свой Scaffold в экране запрещён) ·
AppButton/AppTextButton/AppOutlinedButton · AppFab (плавающая кнопка «+»: 80 dp/r20, компакт 56/24) · AppCard (цвет карточки — appCardContainerColor) ·
AppTextField/AppFieldBox/AppPasswordField/AppPickerField/FormSelectField · AppLoginForm · AppSwitchRow · AppSearchField ·
AppChipRow/AppDismissChip/AppTagChip · EmptyState (text + hint) · ErrorState (текст + «Повторить») ·
LoadingState (LoadingIndicator + подпись «Загрузка…») · AppConfirmDialog/AppDatePickerDialog/
AppDateRangePickerDialog · TransactionSheet · AccountSheet · AccountDefaultStar/AccountDefaultStarBadge · TransactionListRow ·
TransactionAvatar · CategoryColorDot · CategoryStructureRow · MonthStrip · PageDots ·
PagedRow · PinKeypad · PinScreenLayout · TagPickerField · FormPickerSheet · QrScanDialog · AppDivider ·
CollectUiEffects · CategoryIcons · TbIconPicker (сетка иконок tb_icon по SCOPES для счёта и статьи: страницы
без поиска, выбранная — secondaryContainer).

Экраны: ui/screens/{budget,quickadd,transactions,accounts,analytics,planning,settings,
notifications,form,login,register,lock}. Навигация — ui/navigation/AppNav.kt: 6 вкладок, плавающий
тулбар, вкладки без анимации, детали — слайд 240 мс FastOutSlowIn, тулбар 150 мс.
Строки — только strings.xml; литералы в Text запрещены, кроме разделителей (·, ›).

- AppSearchField — пилюля без рамки на surfaceContainerHigh, высота search_field_height →
  search_field_height_focused по фокусу.
- AppPickerField — поле выбора 40 dp с подписью над ним: значение и тап по всей рамке;
  открывает FormPickerSheet, выбранный пункт подсвечен primaryContainer/onPrimaryContainer.
  Выпадающего списка у поля нет (D12); FormSelectField — то же для 52 dp формы.
- AppChipRow (FilterChip) — фильтры и выбор меток; выбранный чип — primaryContainer/onPrimaryContainer.
  Переключатель вида операции — M3 Expressive connected button group (`ToggleButton` +
  `ButtonGroupDefaults.connected*ButtonShapes`, зазор `ConnectedSpaceBetween`, высота 40,
  без иконок, выбранная кнопка — капсула `primaryContainer` / `onPrimaryContainer`,
  невыбранная — `surfaceContainer` / `onSurfaceVariant`); свой не рисовать.
- AppTagChip — метка-чип только для показа (32 dp, chip_corner, surfaceContainerLow/onSurfaceVariant):
  строки операций, шторка и выбранные метки в форме.
- CategoryColorDot — декоративный маркер, контраст к surface не нормируется, тач-цель — вся строка.
  CategoryIcons подмешивает onSurface (categoryIconTint), чтобы читаться на заливке 16 % в обеих темах.

## Реестр осознанных девиаций от M3

Полный — dev/docs/m3-audit-2026-12-17.md §10:

- D1′ семантика; D2 tertiary только декор; D3′ геометрия «Пульс» (включая шапку 56 и карточки);
  D4 палитра «Пульс»; D5 плавающий тулбар 6 вкладок + FAB вместо NavigationBar; D6 CTA 12/16
  Bold капсом; D7 поиск 40→48; D8 fontScale 1f; D9 вкладки без анимации; D10 карточки
  light/lowest, dark/low + контур; D11 Material Symbols для навигации, Material Icons для
  остальных иконок; D12 выбор значения — нижняя шторка, выпадающих списков нет.

Всё, что не в реестре, — ошибка по канону; новая девиация = запись в реестр + обоснование.

## Команды

    dev/tools/quick-check.sh                      # checkRules + ресурсы + компиляция
    ./gradlew :app:testDebugUnitTest                # все JVM/Robolectric-тесты
    ./gradlew :app:checkCoverage                    # пороги: domain 96.3 / ui 87.1 / data 94.6
    ./gradlew :app:lintDebug                        # 0 error
    compose-preview check a11y --fail-on warnings   # ATF как в CI (compose-render есть не в каждой версии CLI); при семантических правках без смены пикселей сбросить build/compose-previews/{data,renders}
    compose-render render --filter "<PreviewName>"  # рендер @Preview в PNG

## Продолжение работ

- Новый экран: design-workflow (конвейер 0–8) → канон m3-mobile-design → макет
  procoins-html-mockup → рендер compose-preview → ревью compose-design-review → код → сверка.
- Синхронизация макета: ../procoins-html-mockup/SKILL.md.
- Аудит и план: ../../docs/m3-audit-2026-12-17.md,
  ../../docs/m3-design-process-tobe.md.
