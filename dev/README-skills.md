# Скилы GoPinkMoney — дизайн, прототип и процесс

В каталоге `skills/` живёт всё «дизайнерское»: каноны M3, проектная дизайн-система, кликабельный
HTML-прототип и процесс. Всё это вне `app/` — в APK не
попадает, код приложения не засоряет.

Скилы автоматически подхватываются агентами: в корне проекта лежат симлинки
`.dsh/skills` и `.agents/skills`, оба указывают на `dev/skills/`.

## С чего начать

| Задача | Что читать / запускать |
|---|---|
| Новый функционал в приложении | `skills/procoins-architecture/SKILL.md` — сначала переиспользование готовых блоков, потом шаблон экрана |
| Аудит качества кода | `skills/procoins-quality-report/SKILL.md` — `./gradlew qualityReport` и пересказ отчёта по §16 |
| Новый экран или блок (дизайн) | `skills/design-workflow/SKILL.md` → `skills/m3-mobile-design/SKILL.md` → `skills/procoins-design-system/SKILL.md` |
| Показать / поправить макет | `skills/procoins-html-mockup/prototype/index.html` + `skills/procoins-html-mockup/SKILL.md` |
| Рендер @Preview и ревью | `compose-preview`, `compose-design-review` (глобальные, `~/.agents/skills/`) |
| Что болит и что дальше | `docs/m3-audit-2026-12-17.md` (текущее состояние, девиации, бэклог) |
| Целевой процесс | `docs/m3-design-process-tobe.md` (конвейер 0–8, гейты, DoD) |
| Правила проекта | `AGENTS.md` (особенно §5–6 и §15) |
| Карта всего `dev/` | `README.md` |

## Состав

### Наши скилы (`skills/`)

- `m3-mobile-design/` — канон M3: 48 ролей, типографика, компоненты, иконки, UX-каноны,
  каналы отрисовки, чек-лист; генератор схемы `scripts/make-scheme.mjs` (HCT),
  `scripts/fetch-icons.py`; демо-витрина `demo/demo.html`.
- `procoins-design-system/` — проектная дизайн-система по коду: токены, `AppType`,
  геометрия, каркас и плавающий тулбар, компоненты `ui/components`, реестр осознанных
  девиаций D1′/D2/D3′/D4–D11, гейты. Спецификация вынесена из `AGENTS.md` §5–§6.
- `procoins-architecture/` — архитектура нового функционала: карта переиспользования
  готовых блоков и use case'ов, канонический MVI-шаблон экрана (ViewModel, `*Content`,
  `AppScreenScaffold`, `CollectUiEffects`, `AppRoutes` + `DETAIL_ROUTES`) и скелеты
  JVM/Compose-тестов; живой образец — `Settings`. Детали — `SKILL.md` + `references/`.
- `procoins-quality-report/` — аудит качества одной командой: `qualityReport` пишет
  `build/reports/quality/report.md`, агент пересказывает его без своих находок.
- `procoins-html-mockup/` — кликабельный прототип 1:1: `prototype/` (index.html,
  styles.css, app.js, icons-data.js, fonts/, assets/, preview.png, README) + скрипты
  снятия превью.
- `design-workflow/` — процесс и исследование: `PROCESS.md` (v2), `SKILLS.md` (каталог
  скилов), панели `01–06*.png`, `assets/`, `scripts/`.
- `android-kotlin/` — локальный скил по Android/Kotlin (перенесён из `.dsh/skills/`).
- `material-3/` — канон Material 3 и проектный overlay (перенесён из `.dsh/skills/`).

### Скилы compose-ai-tools (вне репозитория)

`compose-catalog`, `compose-design-review`, `compose-preview`, `compose-ui-builder` ставятся
глобально в `~/.agents/skills/` (compose-ai-tools, github.com/yschimke/compose-ai-tools) и
подхватываются агентами оттуда. Раньше в `skills/` лежали их копии; они удалены, чтобы агент
не видел каждый скил дважды и копии не расходились с оригиналом. На новой машине скилы
ставятся вместе с compose-ai-tools.

## Что где ещё лежит

- `docs/m3-audit-2026-12-17.md` — актуальный аудит M3 (17.12.2026, после «Пульса» и #254):
  цвет, типографика, компоненты, движение, состояния, доступность, ATF, реестр D1′/D2/D3′/D4–D11.
- `docs/m3-design-process-tobe.md` — TO-BE процесс дизайна.
- `AGENTS.md` — правила проекта.
- `../app/` — приложение (Compose, M3 Expressive); UI-тесты — `app/src/test`.
- `tools/` — быстрые проверки и отдача APK (`quick-check.sh`, `apk-drop.sh`).

## Проверки

Команды выполняются из корня репозитория:

    dev/tools/quick-check.sh
    ./gradlew :app:testDebugUnitTest :app:checkCoverage checkRules :app:lintDebug
    compose-preview check a11y --fail-on warnings   # как в CI; compose-render есть не в каждой версии CLI
    node dev/skills/procoins-html-mockup/scripts/capture-preview.js --out /tmp/shots
    python3 dev/skills/procoins-html-mockup/scripts/make-preview-montage.py --shots /tmp/shots

Важно: ATF-данные compose-render кешируются по превью; после семантических правок
без изменения пикселей сбросьте `app/build/compose-previews/{data,renders}` и прогоните
`check a11y` заново (см. audit §7). Прототип проверяется Playwright (Firefox, headless).

## Правила

- Прототип и скилы — только в `dev/skills/`; в `app/` попадает лишь реализация.
- Девиации от M3 — только из реестра (audit §10); новая девиация = запись + обоснование.
- Токены и геометрия — из кода (`Theme.kt`, `Type.kt`, `dimens.xml`); руками hex не подкручивать.
- UI-правки — с рендером/скриншотом (evidence or nothing).
- `node_modules/` скилов в git не попадает (см. `.gitignore`); после чистки его нужно
  поставить заново командой `npm install` в `m3-mobile-design/`.
- PNG в `dev/skills/` (превью прототипа, панели, скриншоты) — часть репозитория: в
  `.gitignore` есть исключение `!dev/skills/**/*.png`; общее правило `*.png` остаётся для
  рендеров/скриншотов приложения.
- `dev/docs/README.md` — индекс документов; `dev/docs/m3-audit-2026-12-17.md` — что болит и план.
