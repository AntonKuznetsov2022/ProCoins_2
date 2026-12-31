# TO-BE: целевой процесс дизайна экранов в GoPinkMoney

Как я вижу процесс после внедрения модуля m3-mobile-design и аудита 17.12.2026.

## 1. Принципы

1. Канон M3 — база; «осознанные девиации» — только из реестра (audit §10,
   переносится в AGENTS.md). Всё вне реестра — ошибка.
2. Токены — из кода (Theme.kt/dimens/Type), генерируются скриптом, а не копируются.
3. Прототип живёт в `dev/skills/` отдельно от кода приложения (в APK не входит); в
   GoPinkMoney код попадает после аппрува и по архитектуре (PROCESS.md v2).
4. Решения подтверждаются рендерами/скриншотами (evidence or nothing).
5. Доступность — гейт: ATF 0 ERROR, контраст по канону, font scale поддержан.

## 2. Роли и инструменты

Скилы:
- m3-mobile-design (в dev/skills/) — канон, генератор схемы, иконки, UX, чек-лист.
- procoins-design-system (установлен 17.12.2026) — проектные токены, реестр девиаций,
  правила «токен вместо на глаз», ссылки на AGENTS.md §5–6.
- procoins-html-mockup — кликабельный макет (`dev/skills/procoins-html-mockup/`) и
  его приёмка (mockup-qa — по необходимости).
- compose-catalog / compose-preview / compose-ui-builder / compose-design-review —
  компоненты, рендеры, дизайн-документы, авторевью (гайдлайны каталога + ATF).
- procoins-architecture — реализация по слоям проекта: переиспользование блоков и MVI-шаблон экрана.
- procoins-parity (создать после пилота) — сверка реализации с макетом.
- design-workflow (`dev/skills/design-workflow/`) — оркестрация (PROCESS.md v2 +
  шаблон задачи Vikunja).

Скрипты и CI:
- dev/skills/m3-mobile-design/scripts/make-scheme.mjs — схема из сидов;
  fetch-icons.py — иконки.
- compose-preview: рендер @Preview, check a11y (ATF), профили (в CI — --fail-on warnings;
  отдельный бинарь compose-render есть не в каждой версии CLI).
- GitHub Actions: на PR — рендеры + ATF + golden-скриншоты; на изменение схемы —
  diff tokens.json.

## 3. Конвейер (этапы 0–8)

| # | Этап | Вход | Инструменты | Выход / гейт |
|---|---|---|---|---|
| 0 | Задача | требование «Экран X» | Vikunja + dsh-vikunja-watch | сессия; чек-лист экрана |
| 1 | Канон и токены | задача | m3-mobile-design, procoins-design-system, make-scheme (при новом бренде) | гейт: схема воспроизводима; девиации только из реестра |
| 2 | Эскиз блока | токены | compose-catalog (каталог m3), compose-ui-builder | гейт: компоненты из канона |
| 3 | Прототип | эскиз | procoins-html-mockup (или Compose-прототип) | гейт: состояния/темы/переходы; Playwright без ошибок |
| 4 | Рендер и ревью | прототип | compose-preview; compose-design-review; checklist.md | гейт: ревью пройдено; скрины |
| 5 | Кликабельное демо | одобренный рендер | эмулятор/Appetize, Maestro; видео | гейт: сценарии пройдены |
| 6 | Аппрув | артефакты | Vikunja: скрины/видео/ссылка | гейт: approve (или возврат на 3) |
| 7 | Реализация | аппрув | procoins-architecture; AGENTS.md §3–5 | гейт: PR; моки не попали; UI-слой как в макете |
| 8 | Сверка и регресс | merge | procoins-parity: @Preview vs макет (pixel-diff); ATF; golden | гейт: diff = 0; ATF 0 ERROR |

## 4. Гейты качества (проверяется на каждом экране)

- Канон: компоненты/размеры/скругления из references модуля; реестр девиаций (D3′ — геометрия
  «Пульс»: шапка 56/titleLarge, карточки, тонкая графика; D8 принята; см. audit §10).
- Цвет: только роли; две темы; контраст по таблице audit §7.
- Типографика: 6 базовых размеров / 8 слотов + S7TopBar; соответствие M3-таблице (audit §2).
- Иконки: навигация — Material Symbols Outlined, остальные — Material Icons (D11); размеры 18/20/24; contentDescription.
- Состояния: loading/empty(с действием)/error(с выходом)/disabled.
- Движение: 100–500 мс, роли easing; вкладки — по D9.
- a11y: ATF 0 WARNING (как в CI); fontScale принудительно 1f — девиация D8, решение
  владельца: вёрстка проверяется на токене, а не на масштабе; семантика экранного читателя.
- Доказательства: скрины всех состояний и обеих тем в задаче Vikunja.

## 5. Definition of Done экрана

Рендер @Preview = одобренный макет (pixel-diff 0) · ATF 0 ERROR · оба превью
(Light/Dark) актуальны · пустое и ошибка показаны · PR прошёл ревью по AGENTS.md ·
golden-скриншот добавлен/обновлён.

## 6. Дорожная карта

1. ATF в CI и повторный прогон после «Пульса»; разобрать 4 WARNING + 12 INFO дубликатов
   speakable-текста.
2. Содержимое «Счетов» и действия пустых состояний «Бюджета» — отдельными задачами.
3. D8 (font scale) остаётся решением владельца; easing/fade-through — по запасу кадра.
4. Пилот: один экран по конвейеру 0–8 (макет → аппрув → реализация → parity) —
   procoins-architecture написан, остался procoins-parity.
5. Масштаб: Showkase-каталог компонентов проекта, M3 Expressive поэтапно,
   динамический цвет как опция.

## 7. Связь с существующими артефактами

- dev/skills/README.md — карта блока: скилы, прототип, процесс, проверки.
- dev/skills/design-workflow/ — PROCESS.md v2 и SKILLS.md (перенесены в проект);
  этот документ — целевое состояние процесса с модулем M3.
- dev/skills/m3-mobile-design/ — канон и скрипты (установлен 17.12.2026).
- dev/skills/procoins-design-system/ — проектная дизайн-система (17.12.2026).
- dev/skills/procoins-html-mockup/prototype/ — кликабельный макет (в репозитории,
  вне app/).
- ~/.agents/skills/compose-*/ — compose-ai-tools (рендер, каталог, ревью, UI Builder), глобальная установка.
- dev/docs/m3-audit-2026-12-17.md — отчёт о расхождениях (текущее состояние).
- dev/AGENTS.md — правила проекта; §15 указывает на этот блок.