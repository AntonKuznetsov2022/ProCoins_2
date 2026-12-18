---
name: procoins-design-system
description: Дизайн-система ProCoins 2 по факту кода: 48 цветовых ролей, шкала типографики и AppType, геометрия из dimens.xml, компоненты ui/components, реестр осознанных девиаций от M3 и команды гейтов. Использовать перед любой правкой UI в ProCoins_2 — новый экран, ревью, сверка токенов, вопрос «как у нас принято», или при синхронизации макета.
---

# Дизайн-система ProCoins 2 (проектный скил)

Источник истины — код приложения, а не этот файл: AGENTS.md §5–§6 → ui/theme/Theme.kt,
Type.kt, res/values/dimens.xml, strings.xml → dev/docs/m3-audit-2026-12-17.md → HTML-прототип.
Канон M3 — ../m3-mobile-design/.

## Когда использовать

- Новый экран/блок/состояние в ProCoins_2 или правка существующего.
- Вопросы «какие токены/отступы/шрифты у нас», «как выглядит компонент».
- Ревью вёрстки, сверка макета с рендерами, проверка девиаций.
- Синхронизация HTML-прототипа после изменений приложения.

## Цвет

- 48 ролей ColorScheme в двух темах — ui/theme/Theme.kt (единственное место с Color(0x…) в UI).
  Все роли заданы явно; незаданная роль молча падает в baseline Material — это дефект.
- Палитра «Пульс», material-color-utilities 0.2.6 (17.12.2026): primary и нейтрали — Fidelity
  seed #FF692D; secondary — #FFD7C4 (chroma 16); tertiary — #00A2C7 (chroma 24); error —
  #CE2C31 (chroma 84); blend off. Fixed-роли primary — Fidelity, secondary/tertiary — свои
  палитры (тона 90/80/10/30). Старые teal-входы (#005C55/#005F29/#FCFCFF) устарели.
- Ключевые значения: light primary #AA3700, primaryContainer #FF692D, surface #FFF8F6,
  error #BA1823; dark primary #FFB59B, surface #1D100C, error #FFB3AE; оба primaryContainer
  #FF692D. Остальное — Theme.kt или styles.css прототипа.
- AppColors.success: #1A6B46 / #89D7A8 (контраст к surface 6,18 / 10,91).
- Семантика D1′: доход → AppColors.success; расход и ошибки → error; бренд-заливки (CTA, FAB,
  выбранные чипы) → primaryContainer/onPrimaryContainer; тонкая графика (прогресс, кольца,
  столбцы) → primary, на inverseSurface — inversePrimary; tertiary — только циан-декор.
  primaryContainer нельзя использовать как текст или мелкую иконку на светлом, белый текст
  на нём запрещён. Контраст не-текстовой графики — ≥3:1 (primaryContainer на светлом и на
  inverseSurface не проходит — проверено расчётом).
- Карточки: светлая тема — surfaceContainerLowest, тёмная — surfaceContainerLow (светлее
  surface) + контур outlineVariant. Тёмный surfaceContainerLowest темнее surface — не брать.

## Типографика

Шкала BRD-05: 6 базовых размеров / 8 слотов + S7TopBar для шапки M3:

| Стиль | Размер/интерлиньяж | Вес | Где |
|---|---|---|---|
| S1 | 40/48 | Bold | displayLarge; крупные суммы-герои |
| S2 | 24/30 | Bold | displaySmall: amountPrimary, H1 быстрого ввода |
| S3 | 20/26 | Bold | headlineMedium: amountField |
| S4 | 16/22 | Medium | titleLarge/Medium/Small: bodyEmphasis, dialogTitle, dialogButton |
| S5 | 14/20 | Regular | bodyLarge/Medium: body, amountRow |
| S6 | 12/16 | Regular/Medium/Bold | labelLarge (cta, капс), labelMedium (meta +0.2), bodySmall (supporting) |
| S7 | 22/28 | Regular | topBarTitle (слот Typography.titleLarge) для шапки 56 |

- Type.kt — единственное место с fontSize/FontWeight/FontFamily; в экранах — только AppType:
  amountPrimary, amountField, amountRow, amountEmphasis, sectionHeader, cardHeader,
  bodyEmphasis, body, supporting, meta, metaNumeric, topBarTitle, dialogTitle, dialogButton,
  fieldLabel, field, cta. MaterialTheme.typography.* в экранах запрещён.
- Новые размеры и роли под конкретный экран не заводятся (BRD-05 §3.3, AC-10). S8–S11 и роли
  screenTitle/sectionTitle/tileName/tileValue/tileMeta удалены в #254; быстрый ввод использует
  amountPrimary / bodyEmphasis / supporting / metaNumeric.
- tnum для сумм; типографский минус U+2212 и NBSP в Money.kt; даты «Сегодня/Вчера».
- Системный fontScale принудительно 1f — осознанное решение, девиация D8 (audit §10).

## Геометрия (dimens.xml)

- Жёлоб экрана 16; верх 8, низ 24; под FAB 88; шапка 56 (expandedHeight); кнопка 52 / r14;
  поле 40 / r14; карточка 20, паддинги 14/12; строка 12/9; чипы 32 / r8; прогресс 5;
  аватар списка 40, иконка 20; тулбар 64 / r32, padding 8×12, индикатор 48, иконка 24;
  FAB 64 / r20, иконка 32; компакт пары (при ширине <388 dp) — FAB 56, padding 4, ниже 360 dp —
  горизонтальный скролл ряда; диалог/шторка 28; поиск 40→48 пилюля; тач-цель 48;
  иконки 18/20/24/32/40; сетка 8 dp, крупные зазоры 20–24 — только между блоками.
- Быстрый ввод: плитка 128 dp, r16, 4 колонки, gap 10×8, кольцо 44, мета бюджета 12/16 до двух строк (слот 32 dp).
- Бюджет: месяц-пилюля 32, hero-кольцо 184/толщина 12, иконка лимита 34, заглушка 72/40.

## Компоненты (ui/components/)

AppScreenScaffold (шапка+snackbar+FAB+insets, свой Scaffold в экране запрещён) ·
AppButton/AppTextButton/AppOutlinedButton · AppCard (цвет карточки — appCardContainerColor) ·
AppTextField/AppFieldBox/AppSelectField · AppSwitchRow · AppSearchField ·
AppChipRow/AppDismissChip · EmptyState (text + hint) · ErrorState (текст + «Повторить») ·
LoadingState (LoadingIndicator + подпись «Загрузка…») · AppConfirmDialog/AppDatePickerDialog/
AppDateRangePickerDialog · TransactionSheet · AccountSheet · TransactionListRow ·
TransactionAvatar · CategoryColorDot · CategoryStructureRow · MonthStrip · PageDots ·
PagedRow · PinKeypad · PinScreenLayout · TagPickerField · QrScanDialog · AppDivider ·
CollectUiEffects · CategoryIcons.

Экраны: ui/screens/{budget,quickadd,transactions,accounts,analytics,planning,settings,
notifications,form,login,lock}. Навигация — ui/navigation/AppNav.kt: 6 вкладок, плавающий
тулбар, вкладки без анимации, детали — слайд 240 мс FastOutSlowIn, тулбар 150 мс.
Строки — только strings.xml; литералы в Text запрещены, кроме разделителей (·, ›).

## Реестр осознанных девиаций от M3

Полный — dev/docs/m3-audit-2026-12-17.md §10:

- D1′ семантика; D2 tertiary только декор; D3′ геометрия «Пульс» (включая шапку 56 и карточки);
  D4 палитра «Пульс»; D5 плавающий тулбар 6 вкладок + FAB вместо NavigationBar; D6 CTA 12/16
  Bold капсом; D7 поиск 40→48; D8 fontScale 1f; D9 вкладки без анимации; D10 карточки
  light/lowest, dark/low + контур; D11 Material Symbols для навигации, Material Icons для
  остальных иконок.

Всё, что не в реестре, — ошибка по канону; новая девиация = запись в реестр + обоснование.

## Команды

    dev/tools/quick-check.sh                      # checkRules + ресурсы + компиляция
    ./gradlew :app:testDebugUnitTest                # все JVM/Robolectric-тесты
    ./gradlew :app:checkCoverage                    # пороги: domain 92.4 / ui 81.8 / data 93.6
    ./gradlew :app:lintDebug                        # 0 error
    compose-render check a11y --fail-on errors      # ATF; при семантических правках без смены пикселей сбросить build/compose-previews/{data,renders}
    compose-render render --filter "<PreviewName>"  # рендер @Preview в PNG

## Продолжение работ

- Новый экран: design-workflow (конвейер 0–8) → канон m3-mobile-design → макет
  procoins-html-mockup → рендер compose-preview → ревью compose-design-review → код → сверка.
- Синхронизация макета: ../procoins-html-mockup/SKILL.md.
- Аудит и план: ../../docs/m3-audit-2026-12-17.md,
  ../../docs/m3-design-process-tobe.md.
