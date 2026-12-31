# m3-mobile-design — модуль дизайна мобильных приложений по канонам M3

Полноценный скил-комплект (Agent Skills, agentskills.io) для проектирования мобильных
экранов и модулей: цветовая схема (генерация из сидов, HCT), типографика, канон
компонентов, иконки, UX-правила, доступность и каналы отрисовки. Работает с Claude
Code / Codex / Copilot / DSH.

## Состав

- SKILL.md — когда вызывать, порядок работы, жёсткие правила, интеграция.
- references/color-and-type.md — 48 ролей, семантика, генерация схемы, контраст,
  шкала M3, тёмная тема.
- references/components.md — компоненты: что, когда и как (размеры, скругления,
  состояния, ловушки).
- references/icons.md — Material Symbols / @material-design-icons/svg / спрайты;
  канон иконок.
- references/ux-canons.md — сетка, иерархия, тач-цели, состояния, навигация,
  копирайтинг, движение, тёмная тема.
- references/render-options.md — как отрисовывать (6 каналов) и сводка готовых
  решений Anthropic/GitHub.
- references/checklist.md — приёмочный чек-лист (M3 + UX + доступность + прототипы).
- scripts/make-scheme.mjs — генератор полной схемы (48 ролей, light+dark) из сидов,
  два режима палитр (web / hct).
- scripts/fetch-icons.py — набор Material-иконок для HTML-прототипов.
- assets/baseline/tokens.css — базовая схема (сид #6750A4, tonalSpot).
- demo/ — витрина: tokens.css + demo.html (компоненты на сгенерированной схеме,
  светлая/тёмная) + preview.png.

## Быстрый старт

1. Схема для бренда:
   node scripts/make-scheme.mjs --primary '#...' --secondary '#...' --tertiary '#...'
   --neutral '#FFFFFF' --variant tonalSpot --contrast 0 --out ./myapp
2. Дизайн экрана: SKILL.md → references/ (компоненты, иконки, UX).
3. Отрисовка: рендеры @Preview (compose-preview), каталог (compose-catalog),
   UI Builder, или HTML-прототип по паттерну procoins-html-mockup
   (`dev/skills/procoins-html-mockup/`).
4. Приёмка: references/checklist.md + compose-design-review + compose-preview check a11y.

## Проверка генератора

Текущие сиды приложения — палитра «Пульс» (`Theme.kt`, AGENTS.md §6): primary `#FF692D`
(Fidelity), secondary `#FFD7C4`, tertiary `#00A2C7`, error `#CE2C31`. Старый прогон
`#005C55 / #4A6360 / #005F29 / #F7F9FF` (tonalSpot) к текущему `Theme.kt` не относится.
Источник истины — `Theme.kt`, не пример команды генератора.

## Установка как скил

- DSH: скопировать папку в ~/.agents/skills/m3-mobile-design.
- Claude Code: в ~/.claude/skills/m3-mobile-design (или .claude/skills в проекте);
  плагин-маркетплейс — по образцу anthropics/skills.
- Codex / OpenAI skills: та же папка (SKILL.md + references) — формат совместим.
- GitHub Copilot: каталог скилов агента (VS Code/VS).

## Что уже есть в мире (сводка)

- Anthropic anthropics/skills: brand-guidelines, theme-factory, canvas-design,
  frontend-design, skill-creator — кирпичи, но готового «мобильного M3» нет.
- GitHub: awesome-skills/mobile-app-design (общий мобильный UX), wshobson/agents
  ui-design (9 скилов, включая mobile-android-design M3+Compose), ui-ux-pro-max
  (стили/палитры, не M3), material-foundation/material-color-utilities (HCT),
  google/material-design-icons, marella/material-symbols, android/compose-samples,
  emertozd/Compose-Material-3-Expressive-Catalog, m3.material.io + Material Theme
  Builder (веб). Подробнее — references/render-options.md.
Этот модуль связывает их в один процесс: канон → схема → иконки → экран →
отрисовка → UX/приёмка.

## Лицензии

@material/material-color-utilities — Apache-2.0 (material-foundation).
Material Icons — Apache-2.0. Тексты модуля — ваши; используйте свободно.
