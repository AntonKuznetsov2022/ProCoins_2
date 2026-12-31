# Скилы по итогам работ (каталог)

Дата: 17.12.2026. Основание: сессия «процесс макета 1:1» + сборка кликабельного
HTML-макета GoPinkMoney (9 экранов, оверлеи, две темы, Playwright-проверка).

Формат — Agent Skills (agentskills.io): папка + SKILL.md (frontmatter name/description
+ инструкции) + references/ + scripts/ + assets/. Совместим с Claude Code, OpenAI
Skills/Agents SDK, GitHub Copilot agent skills и DSH (~/.agents/skills + skill tool).

**Статус на 17.12.2026:** в проекте развёрнуты `dev/skills/`: m3-mobile-design,
procoins-design-system, procoins-html-mockup (+ `prototype/`), design-workflow (этот
каталог); compose-catalog / compose-design-review / compose-preview / compose-ui-builder
ставятся глобально в `~/.agents/skills/`. Аудит и TO-BE — в `dev/docs/`; карта — `dev/README-skills.md`.

---

## 1. Что вообще тянет на скил

Критерии: задача повторяется; есть проверяемый результат; есть процедура и ловушки,
которые дорого переоткрывать; источники либо стабильны, либо обновляются скриптом;
скил можно проверить на свежей сессии.

Не скил: разовые факты, копия AGENTS.md, конфиги CI/MCP (это reference или скрипт),
конкретный экран вместо процедуры.

---

## 2. Каталог

### A. Готовы к упаковке сейчас (материал уже есть в сессии)

#### 1. procoins-design-system — проектный
- **Зачем / триггер:** «сделай экран/блок в стилистике приложения», «1:1», «какие токены»,
  «как выглядит M3-элемент у нас», ревью вёрстки и макетов.
- **Содержимое:**
  - SKILL.md: правило «токен вместо подбора на глаз»; где источники (Theme.kt, Type.kt,
    dimens.xml, strings.xml, CategoryPalette.kt, CategoryIcons.kt); как мапить в CSS и
    Compose; выбор иконок; формат сумм; запрет «своих» hex/отступов.
  - references/design-system.md: таблица ролей light/dark, шкала S1–S6 и AppType,
    геометрия (13/8/24/80, 48, 56, 40, 32, 64, 60/48/4…), компоненты и их анатомия.
  - references/icons.md: правила CategoryIcons по ключевым словам; лист ProCoins
    (16 колонок × 96 px, токены a1..p5, счётчики и смещения); tint-формулы
    (color-mix 65% + onSurface, фон 16–18%).
  - references/money-and-dates.md: Money.format/formatCompact/calendarAmount, дни/месяцы,
    «Сегодня/Вчера», типографский минус и NBSP.
  - scripts/export-tokens.py: Theme.kt + Type.kt + dimens.xml → tokens.css / tokens.json
    (сейчас маппинг ручной в styles.css — генератор уберёт дрейф).
  - scripts/fetch-material-icons.py: скачивание Filled/Outlined из
    @material-design-icons/svg и сборка icons-data.js.
  - assets/procoins_icons.webp.
- **Доказательство:** styles.css (все токены и компоненты), icons-data.js,
  извлечённые рендеры @Preview 16.12.2026.
- **Статус:** готов; не хватает только генератора токенов и переноса таблиц в references.

#### 2. html-mockup-from-compose — универсальный
- **Зачем / триггер:** «построй кликабельный HTML-макет по приложению / экранам».
- **Содержимое SKILL.md (порядок работы):**
  1. Инвентаризация: свежие @Preview-рендеры (app/build/compose-previews/renders) —
     эталон; скриншоты устройства — вторичны; **старые прототипы сверять по дате/гиту**
     (design/prototype.html от 14.12 был уже неактуален к 16.12).
  2. Оболочка телефона: 420×888 (420×840 превью + статус-бар 24 и жест 24), масштаб под окно.
  3. Токены: Theme.kt → CSS-переменные; Type.kt → классы; dimens.xml → размеры; строки —
     из strings.xml; состояния — из экранов.
  4. Иконки: Material Filled/Outlined из @material-design-icons/svg; лист ProCoins через
     CSS-маску; иконки счетов — токены, категорий — правила CategoryIcons.
  5. Данные: фиксированный TODAY (совпадает со снимками), сходимость итогов (суммы
     месяцев = итоги; день = строки; count учитывает части покупки), мок-данные в одном
     месте, демо-креды и PIN — в README/панели.
  6. Переходы: из AppNav — форма/создание кода 240 мс FastOutSlowIn (cubic-bezier(.4,0,.2,1)),
     вкладки без анимации, тулбар fade+scale 150 мс, шторки снизу, шаги PIN — слайд 240.
  7. Интерактив: тапы, drag&drop, меню, шторки, диалоги, фильтры, поиск, валидация,
     состояния Content/Empty/Error.
  8. QA: Playwright (Firefox), консоль, elementFromPoint/геометрия, скриншоты, лист экранов.
  9. README: источники, сценарии, **осознанные упрощения**, демо-данные.
- **references/pitfalls.md:** z-index потомка выходит из экрана → isolation: isolate на
  .screen; .phone overflow: hidden всё равно скроллится → overflow: clip + сброс
  scrollTop; свежие рендеры важнее старых скриншотов; фиксированный TODAY; read-tool
  обрезает большие файлы → писать частями и склеивать, не read-modify-write; проверять
  node --check; не тащить Figma.
- **scripts:** playwright-тур по экранам, композит preview.png, каркас проверок.
- **Доказательство:** вся папка procoins-html-mockup; 12-состояний preview.png; тесты
  test1–test5 (тапы, drag&drop, шторки, формы, аналитика, PIN, ошибки).
- **Статус:** готов (эта сессия — прогон); осталось обобщить app.js-паттерны и вынести
  ловушки.

#### 3. procoins-html-mockup — проектный (сопровождение макета)
- **Зачем / триггер:** «добавь/обнови экран в макете GoPinkMoney», «покажи макет»,
  «почему макет разошёлся с приложением».
- **Содержимое:** где лежит папка (`dev/skills/procoins-html-mockup/prototype/`);
  карта экранов/оверлеев/состояний; демо-данные (декабрь из снимков 12.12, октябрь из
  @Preview; PIN 1234; demo@procoins.ru / secret); известные упрощения; как добавить экран
  (render → state → action → тест → preview); как обновить после изменений приложения
  (свежие рендеры → diff → данные/токены/строки → тесты → preview); запрет менять
  GoPinkMoney; ссылки на README и PROCESS.md.
- **Статус:** готов (17.12.2026): `dev/skills/procoins-html-mockup/` — SKILL.md,
  README, prototype, скрипты превью.

#### 4. mockup-qa — универсальный (приёмка кликабельного макета)
- **Зачем / триггер:** «проверь макет перед аппрувом», «найди расхождения с приложением».
- **Содержимое:** чек-лист (данные и сходимость, состояния, переходы, темы, скроллы и
  перекрытия, фокус/ввод, оверлеи, мёртвые зоны, консоль, роли/a11y, набор скриншотов);
  Playwright-паттерны (console/pageerror, elementFromPoint, getBoundingClientRect,
  getAnimations, скролл-контейнеры, сравнение до/после); таблица типовых багов:
  z-index-escape → isolation; телефонный скролл; stale-артефакты; фиксированная дата;
  шрифты/иконки не загрузились; подмена данных в тесте; ошибочные селекторы.
- **Доказательство:** test1–test5, диагностики diag4–diag8, preview.png.
- **Статус:** готов; нужно вынести общие хелперы из тестов.

#### 5. design-workflow — оркестратор процесса (из PROCESS.md v2)
- **Зачем / триггер:** пришла задача «Экран X» / «новый блок» / «макет на аппрув».
- **Содержимое:** этапы 0–8 (Vikunja → снимок стиля → макет/эскиз → код прототипа →
  рендер/ревью → кликабельный демо → аппрув → реализация в GoPinkMoney → pixel-diff/golden);
  границы (прототип отдельно, приложение не трогаем до аппрува, моки не переносятся);
  роли инструментов (dsh-vikunja-watch, compose-preview, UI Builder, compose-catalog,
  design-review, Playwright/эмулятор, Roborazzi/Paparazzi, CMP Web, Appetize, Maestro;
  Anthropic/OpenAI/GitHub skills как формат; Figma не используется); шаблон задачи в
  Vikunja; Definition of Done; карта артефактов (PROCESS.md, панели 05/06).
- **Статус:** документ есть; оформить в SKILL.md + шаблон задачи + DoD.

### B. Следующие — писать после первого реального прохода

#### 6. procoins-implement — проектный
Перенос одобренного макета в GoPinkMoney по архитектуре: слои, ViewModel/UiState,
навигация, DI, строки/ресурсы; чек-лист «моки не попали в приложение»; как использовать
AGENTS.md §3–5; ревью PR. **Нужен пилот:** один экран, реализованный по процессу.

#### 7. procoins-parity — проектный
Сверка реализации с одобренным макетом: рендер @Preview против эталонного PNG/макета,
diff, golden-тесты (Roborazzi/Paparazzi) в CI, действия при расхождении; связка с
procoins-sync из PROCESS.md. **Нужен пилот:** после procoins-implement.

#### 8. skill-forge — мета
Как из сессии рождать скилы: наблюдение → правило/скрипт → SKILL.md → проверка на свежей
сессии; шаблон; качество описания (когда вызывать / когда не вызывать); версионирование;
переносимость между агентами. **Полезен после 2–3 скилов.**

---

## 3. Что переиспользуем из уже сделанного

| Артефакт | Куда идёт |
|---|---|
| PROCESS.md v2 | design-workflow (SKILL.md + DoD) |
| styles.css, icons-data.js, fonts/, assets/procoins_icons.webp | procoins-design-system + html-mockup-from-compose |
| README.md макета | procoins-html-mockup |
| app.js (данные, рендер, действия) | procoins-html-mockup + html-mockup-from-compose (паттерны) |
| test1–test5, diag-скрипты | mockup-qa (хелперы и сценарии) |
| preview.png, панели 05/06 | демо и reference |
| Рендеры @Preview 16.12, device-shots 12.12 | design-system + html-mockup-from-compose (эталоны) |
| Ошибки и фиксы сессии (z-index/isolation, scroll, read-обрезка, поиск data-input, findRow) | references/pitfalls.md |

---

## 4. Анатомия одного скила (пример)

    ~/.agents/skills/procoins-design-system/
      SKILL.md                     — когда вызывать, порядок работы, правила, проверка
      references/design-system.md  — роли, шкала, геометрия, компоненты
      references/icons.md          — правила иконок, лист ProCoins, tint
      references/money-and-dates.md
      scripts/export-tokens.py     — источник → tokens.css/json
      scripts/fetch-icons.py       — источник → icons-data.js
      assets/procoins_icons.webp

Frontmatter SKILL.md:

    ---
    name: procoins-design-system
    description: Дизайн-система GoPinkMoney (Theme.kt, Type.kt, dimens.xml, строки,
      иконки, суммы). Использовать при создании/правке любого экрана, блока, макета
      или ревью вёрстки GoPinkMoney — чтобы брать токены и компоненты приложения, а не
      подбирать значения на глаз.
    ---

Разделы: Когда использовать / Не использовать · Источники истины и как их обновить ·
Порядок работы · Правила (что можно, чего нельзя) · Проверка · Ловушки · Ссылки на
references. Прогрессивное раскрытие: SKILL.md короткий (1–2 экрана), детали — в references.

---

## 5. Приоритеты и объём

| # | Скил | Тип | Готовность | Что сделать | Оценка |
|---|---|---|---|---|---|
| 1 | procoins-design-system | проектный | материал есть | генератор токенов + references | 1–2 ч |
| 2 | html-mockup-from-compose | универсальный | прогон есть | обобщить паттерны, pitfalls, scripts | 2–3 ч |
| 3 | procoins-html-mockup | проектный | README есть | карта + процедура обновления | ~0,5 ч |
| 4 | mockup-qa | универсальный | тесты есть | чек-лист + хелперы | 1–2 ч |
| 5 | design-workflow | универсальный | PROCESS.md есть | SKILL.md + шаблон задачи | ~1 ч |
| 6 | procoins-implement | проектный | не начат | после пилота реализации | — |
| 7 | procoins-parity | проектный | не начат | после внедрения | — |
| 8 | skill-forge | мета | идея | после 2–3 скилов | — |

Рекомендация: сразу делать №1–3 (они дают немедленную пользу и опираются на проверенный
материал), затем №4–5. №6–7 не писать «на веру» — сначала прогнать процесс на одном
экране до реализации.

---

## 6. Антипаттерны

- Дублировать значения Theme.kt/AGENTS.md в тексте скила: скил ссылается на источники,
  значения генерируются скриптом (иначе дрейф и «забытые» роли).
- Замораживать факты сессии (число категорий, даты) без пометки «на 17.12.2026»; данные —
  в references, не в SKILL.md.
- Смешивать универсальное и проектное: общие скилы — в ~/.agents/skills, проектные — в
  репозитории/папке прототипа.
- Скрипты с абсолютными путями этой машины вместо переменных (PROCOINS_APP, MOCKUP_DIR).
- Скил «под конкретный экран» вместо процедуры.
- Обещать непроверенное (биометрия, QR, pixel-diff) — статус должен быть честным.
- Думать, что скил заменяет эталон: эталон — свежие рендеры @Preview и скриншоты, скил
  лишь направляет и ловит ловушки.

---

## 7. Definition of Done для скила

- Свежая сессия с задачей-триггером: скил находится по одному description и даёт
  воспроизводимый результат.
- Результат воспроизводит эталон (рендер/скриншот) или проходит тест-скрипт.
- Ссылки на источники актуальны; скрипты идемпотентны; секретов и личных данных нет.
- Формат совместим с Claude Code / Codex / Copilot / DSH (папка + SKILL.md).
- Есть проверка «до/после»: время, число ошибок, отсутствие регрессий.
