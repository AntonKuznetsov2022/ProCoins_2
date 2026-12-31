# Как отрисовывать мобильные экраны: варианты

## Каналы отрисовки (от точного к быстрому)

1. Compose @Preview → PNG (скил compose-preview / compose-render).
   Рендер реального кода без устройства (Robolectric). Самый точный: 1:1 с тем, что
   будет в приложении; поддерживает тёмную тему, font scale, multi-preview и
   ATF-проверки (compose-preview check a11y). Использовать для итераций и приёмки.
2. Каталог компонентов (скил compose-catalog, preview.coo.ee, каталоги m3 и wear-m3).
   Смотреть/рендерить библиотечные M3-компоненты без проекта и сборки; каталог
   публикует и гайдлайны (ui-builder.guidelines.json), по которым работает
   compose-design-review.
3. UI Builder (скил compose-ui-builder): дизайн как документ из компонентов каталога
   (.uid), live-правки в браузере и по MCP, экспорт в Compose Kotlin / PNG / SVG.
   Удобно для «придумать новый блок» и совместной правки.
4. HTML/CSS-прототип (паттерн procoins-html-mockup): кликабельный макет из токенов
   Theme.kt/Type.kt/dimens.xml, иконки Material + спрайты, переходы 240/150 мс,
   Playwright-проверка. Быстро, делится ссылкой, работает без SDK; точность держится
   дисциплиной токенов. Лучший канал для UX-ревью и аппрува до написания кода.
5. Compose Multiplatform (desktop/web): тот же UI выполняется кликабельно в браузере —
   «живой» прототип без отдельной вёрстки (нужна KMP-структура проекта).
6. Эмулятор/устройство: android-simulator (скрины/видео), Appetize/Firebase App
   Distribution (APK по ссылке), Maestro (сценарные прогоны). Для проверки жестов
   и переходов на реальной среде.

Выбор: правка существующего экрана приложения → (1); показать компонент/выбрать →
(2); придумать блок → (3) или (2); UX-ревью/аппрув без кода → (4); живое демо →
(5)/(6).

## Что уже проработано (Anthropic / GitHub) — сводка

Anthropic (официальный репозиторий anthropics/skills и стандарт agentskills.io):
- brand-guidelines — дизайн-токены и стиль бренда; theme-factory — генерация тем;
  canvas-design — визуальный дизайн (постеры/графика, SVG); frontend-design и
  web-artifacts-builder — веб-UI; skill-creator — как писать скилы.
- Готового скила «мобильный M3-дизайн» нет: этот модуль закрывает дыру, опираясь
  на перечисленное.

GitHub (проверенные находки):
- awesome-skills/mobile-app-design — общий мобильный UX: платформенные конвенции
  iOS/Android, тач-цели, типографика, контраст, React Native. Хорош как база, но не
  M3-специфичен (нет схемы/компонентов/иконок/отрисовки).
- wshobson/agents plugins/ui-design — набор из 9 скилов: mobile-android-design
  (M3 + Compose, с references/), design-system-patterns (токены, темы),
  accessibility-compliance, interaction-design и др. Ближайший «проработанный»
  аналог для Android.
- ui-ux-pro-max (nextlevelbuilder/ui-ux-pro-max-skill) — 161 правило/67 стилей/
  палитры/шрифты и генератор дизайн-системы; про веб/лендинги в основном, не M3.
- material-foundation/material-color-utilities — HCT и генерация схем (используется
  нашим scripts/make-scheme.mjs; вариант Tonal Spot, DynamicScheme).
- google/material-design-icons + @material-design-icons/svg — исходники иконок.
- marella/material-symbols — документация Material Symbols (шрифт).
- android/compose-samples и emertozd/Compose-Material-3-Expressive-Catalog —
  эталонные экраны/компоненты Compose M3.
- m3.material.io и Material Theme Builder (веб) — канон и онлайн-генератор;
  наш скрипт воспроизводит его семантику локально.

Вывод: готовые «кирпичи» есть (скилы-аналоги, библиотеки, каталоги), а связка
«каноны M3 + генерация схемы + иконки + отрисовка + UX/приёмка» в одном модуле —
не была; именно её собирает m3-mobile-design.
