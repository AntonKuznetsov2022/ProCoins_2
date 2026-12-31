# Вайб-кодинг на Kotlin/Android и путь GoPinkMoney в промышленную разработку

**Дата:** 13 декабря 2026 г.
**Метод:** обзор публичных источников (Google, DORA, Stack Overflow, JetBrains, отраслевые статьи) и аудит репозитория GoPinkMoney: `dev/AGENTS.md`, `dev/APK.md`, `build.gradle.kts`, `app/build.gradle.kts`, `gradle/libs.versions.toml`, манифест, тесты, `app/schemas`, собранный release-APK.

---

## 0. Резюме

1. **Мир в 2026-м не спорит «можно ли вайб-кодить», а разделил режимы.** Vibe coding остался для черновиков и прототипов; для продакшена индустрия говорит про *agentic engineering* и *spec-driven development*: человек пишет спеку, проверяет план и дифф, а агент выполняет маленькие шаги. Ключевая метрика — не «сколько кода сгенерировано», а «сколько изменений доехало до продакшена без откатов».
2. **Данные отрезвляют.** DORA 2025: 90 % используют AI, но 30 % мало доверяют его коду, а высокая адопция связана и с ростом throughput, и с ростом нестабильности доставки. Stack Overflow 2025: 46 % не доверяют точности AI против 33 % доверяющих. State of Kotlin 2026: 93 % Kotlin-разработчиков используют AI-инструменты, но лишь 0,3 % пропускают сгенерированный код без проверки.
3. **Google занял двойственную позицию.** Инструменты — максимально агентные (Agent Mode, Antigravity, Android CLI, 40+ сторонних агентов в Android Studio), а официальная позиция по качеству — осторожная: DORA, Android Bench 2.0 (лучшие модели проходят около 40 % длинных Android-задач), GSoC-гайд «не присылайте код, который не понимаете и не тестировали». Google прямо пишет, что ревью больших агентских изменений — отдельная проблема.
4. **Требования Play на конец 2026:** targetSdk 36 с 31.08.2026, поддержка 16 KB page size с 01.02.2027, edge-to-edge и predictive back для targetSdk 35/36, Play App Signing, Data safety, Android Vitals, pre-launch report, staged rollout.
5. **GoPinkMoney — сильный инженерный каркас, но не производственный контур.** Уже есть то, чего нет у большинства AI-проектов: 41 КБ нормативного `AGENTS.md`, 9 BRD, бюджет change-set, `checkRules` с проверкой цепочки миграций Room, 298 JVM-тестов без падений и пропусков, R8 + shrink, Baseline Profile, `allowBackup=false`, PBKDF2 с constant-time сравнением, 0 lint-ошибок и подтверждённая 16 KB-совместимость.
6. **Чего не хватает:** автоматического CI, подписанного релиза с версионированием и Play-пайплайна, наблюдаемости crash/ANR, тестов на границах (Room-миграции, UI, устройство), устранения риска потери локальных правок при синхронизации и выноса токена чеков из APK. Архитектуру и домен переделывать не нужно — нужен «последний контур»: доставка, эксплуатация и проверка границ.

**Оценка:** до состояния «промышленная разработка» — 4–6 недель сфокусированной работы (при одном разработчике и текущем темпе), из них первые 3–5 дней дают наибольший эффект.

---

## 1. Как в мире описывают процесс

### 1.1 Термины: от «забыть про код» до «человек над циклом»

- **2 февраля 2025, Андрей Карпаты** ввёл «vibe coding»: полностью отдаться вайбам, «forget that the code even exists», принимать диффы не читая. Сам автор оговаривал, что это для одноразовых выходных проектов, а не для продакшена. [OpenSSF Glossary](https://glossary.openssf.org/vibe-coding/) фиксирует то же определение: принятие AI-кода без ревью и понимания.
- **19 марта 2025, Саймон Уиллисон:** «Vibe coding is not the same thing as writing code with the help of LLMs!» — [пост](https://simonwillison.net/2025/Mar/19/vibe-coding/). Критерий продакшена простой: нельзя коммитить код, который не можешь объяснить.
- **7 октября 2025, он же:** «vibe engineering» — профессиональная разработка с LLM, где есть спека, тесты, ревью и ответственность за результат ([пост](https://simonwillison.net/2025/Oct/7/vibe-engineering/)).
- **2026:** Карпаты и отрасль всё чаще говорят про *agentic engineering* — агент как исполнитель, человек как постановщик, ревьюер и владелец риска. Параллельно оформился **spec-driven development** (GitHub Spec Kit, Amazon Kiro): спецификация → план → задачи → реализация → проверка.
- **Важная тонкость.** Spec-driven сам по себе не гарантирует качество: Киф Моррис (Thoughtworks, [martinfowler.com](https://martinfowler.com/articles/exploring-gen-ai/humans-and-agents.html)) замечает, что если человек описывает только «что», не входя в «как», это тот же вайб-кодинг, просто с документом. Зрелая альтернатива — «человек на цикле» (*on the loop*): улучшать не отдельный артефакт, а систему правил, проверок и гейтов, которая его производит.

| Режим | Кто принимает решения | Что проверяется | Где применим |
|---|---|---|---|
| Vibe coding | модель, человек «принимает всё» | ничего или почти ничего | прототип, демо, одноразовый скрипт |
| AI-assisted | человек ведёт, модель помогает | дифф, тесты, сборка | обычная фича |
| Spec-driven | человек пишет спеку, агент — код | спека, план, тесты, дифф | крупная фича, миграция |
| Agentic engineering | человек оркестрирует и владеет риском | гейты, evals, прод-метрики | продакшен, команда |

### 1.2 Данные: адопция высокая, доверие низкое, эффект двойной

- **DORA 2025** (отчёт [24.09.2025](https://cloud.google.com/blog/products/ai-machine-learning/announcing-the-2025-dora-report)): 90 % технических специалистов используют AI (+14 п.п. за год), более 80 % верят в рост продуктивности. Но 30 % сообщают о малом доверии или его отсутствии к сгенерированному коду, а высокая адопция связана одновременно с ростом пропускной способности и с ростом нестабильности доставки. Вывод DORA: AI — **усилитель**; на сильной платформе он ускоряет, на слабой — быстрее производит техдолг. [Разбор DORA, 10.03.2026](https://dora.dev/insights/balancing-ai-tensions/) добавляет «verification tax»: сэкономленное на генерации время уходит на аудит и проверку.
- **DORA 2026 (ROI)** ([отчёт](https://dora.dev/ai/roi/report/)): отдача идёт по J-кривой — временная просадка продуктивности и нестабильности на старте внедрения; ROI определяется инженерной зрелостью, а не мощностью агента.
- **Stack Overflow 2025** ([29.07.2025](https://survey.stackoverflow.co/2025/ai)): 84 % используют или планируют использовать AI; 46 % активно не доверяют точности, 33 % доверяют, 3 % — «полностью доверяют»; 66 % тратят больше времени на починку «почти правильного» кода.
- **State of Kotlin 2026** ([JetBrains](https://kotlinlang.org/assets/state-of-kotlin-2026.pdf)): 93 % Kotlin-разработчиков используют хотя бы один AI-инструмент, 81 % используют агентов или планируют; только 0,3 % пропускают AI-код без проверки. Отдельный аргумент в пользу Kotlin: когда модель выдумывает метод или путает nullable-тип, код просто не компилируется — ошибка ловится на сборке, а не в проде.
- **Android Bench 2.0** (Google, [17.09.2026](https://android-developers.googleblog.com/2026/09/android-bench-2-long-horizon-tasks.html)): лучшие модели проходят около 40 % из 30 длинных Android-задач при completion rate 87,7 %. **Kotlin Benchmark 2.0** ([20.11.2026](https://kotlinlang.org/benchmark/)): лучший результат — 75,3 % (Claude Code + Opus 5.5), Junie — 69,7 %, Antigravity + Gemini 3.8 Flash — 62,7 %. То есть агент уже полезен, но автономным инженером не является.
- **Культурный маркер:** Collins Dictionary назвал «vibe coding» словом года 2025 (06.11.2025) — термин вышел за пределы индустрии.

### 1.3 Как выглядит процесс, который доходит до продакшена

Общий знаменатель у команд, которые не тонут в AI-коде:

1. **Контекст как код.** `AGENTS.md` / `CLAUDE.md` / `.cursor/rules` с командами сборки, тестов, линта, архитектурными запретами и «ловушками». По данным [agents.md](https://agents.md/), файл используют более 60 тыс. open-source проектов; ближайший файл выигрывает у родительского.
2. **Спека и план — артефакты.** Сначала спека/PLAN.md, потом код; человек ревьюит план до реализации. Это дешевле, чем ревьюить 800 строк.
3. **Один агент — одна задача, маленький дифф.** Изоляция по ветке/worktree, лимит файлов и строк, отдельный агент на задачу — ровно то, что уже описано в `AGENTS.md` §13.
4. **Тесты как контракт.** Не «агент написал тесты», а независимые оракулы: домен, миграции, скриншоты, устройство. Тест, сгенерированный тем же агентом, часто закрепляет его же ошибку.
5. **CI-гейты.** Сборка, тесты, линт, release-сборка, проверка зависимостей — на каждый PR, а не «когда вспомнили».
6. **Человек ревьюит дифф и владеет риском.** Правило объяснимости: если не можешь объяснить строку — она не мержится. Запрет «агент ревьюит сам себя».
7. **Зависимости и supply chain.** Версии пинятся, включается dependency verification, лицензии и SBOM проверяются; агентские «пакеты-галлюцинации» (slopsquatting) — реальный вектор атаки.
8. **Метрики после релиза.** Crash/ANR, старт, размер, конверсия — иначе «AI ускорил» неотличимо от «AI сломал».

### 1.4 Почему Android/Kotlin — отдельный случай

- **Матрица версий важнее логики.** Gradle, AGP, Kotlin, KSP, Compose BOM, Room, CameraX должны быть совместимы. Агент, обученный на старом стеке, тянет `kapt`, `kotlinOptions {}`, XML-разметку, `LiveData` — и в проекте с AGP 9 / Kotlin 2.4 это либо не собирается, либо тихо нарушает правила. Известный кейс: агент мигрировал навигацию и взял Navigation 3 **rc1** вместо stable, после чего счёл рефакторинг успешным, хотя проект не компилировался (разбор Ingage Partners, 04.02.2026).
- **Сборка ломается на окружении, а не на синтаксисе.** Исследование 200 OSS-проектов ([arXiv 2511.06186](https://arxiv.org/abs/2511.06186)): 135 не собирались; ошибки — окружение, зависимости/Gradle, конфигурация, API; жизнеспособный фикс LLM предложил в 53,3 % случаев.
- **Compose компилируется, но может быть неправильным.** Рекомпозиция, hoisting состояния, insets, доступность, каретка — это не ловит компилятор. Нужны screenshot/device-тесты.
- **R8 и reflection.** ML Kit, Room, `org.json` ломаются только в release после shrink — поэтому `assembleRelease` обязателен, что в проекте уже принято.
- **Безопасность.** Veracode (30.07.2025): в 45 % задач LLM вносили уязвимость из OWASP Top 10. Секреты в `BuildConfig`, отсутствие network security config, доверие телу ответа — типовые следы.
- **Шум ревью.** Агент генерирует быстрее, чем человек читает; отсюда рост «AI slop»-PR и выгорание ревьюеров. Лечится не запретом AI, а бюджетом change-set и автоматическими гейтами.

---

## 2. Что говорит Google

### 2.1 Инструменты: агент встроен в цикл сборки

| Дата | Событие | Значение |
|---|---|---|
| 20–21.05.2025 | Google I/O: анонс Agent Mode в Gemini для Android Studio | агент строит план, правит несколько файлов, запускает сборку |
| 07.2025 | [Narwhal Feature Drop](https://android-developers.googleblog.com/2025/07/android-studio-narwhal-feature-drop-stable-agent-mode.html) | Agent Mode стабилен: «iteratively fixing bugs» |
| 18.11.2025 | [Gemini 3](https://blog.google/innovation-and-ai/technology/developers-tools/gemini-3-developers/) + [Antigravity](https://antigravity.google/blog/introducing-google-antigravity) | Google сам использует слово «vibe coding» в анонсе и выпускает агентную платформу |
| 28.10.2026 | [Android Dev Summit / Rabbit 2](https://developer.android.com/blog/posts/android-dev-summit-26-developer-tools-performance) | 40+ сторонних агентов (ACP), Android CLI, Change Review; мотив ревью назван прямо: «how hard it is to review large changes your agents made» |
| 31.12.2026 | [Jules turndown](https://jules.google/docs/changelog/2026-10-29) | асинхронный облачный агент закрывается, наработки уходят в Antigravity |

Google Cloud отдельно объясняет [«What is vibe coding?»](https://cloud.google.com/discover/what-is-vibe-coding): итеративный диалог «описал → сгенерировал → проверил → уточнил», доступный людям без многолетнего опыта. То есть Google не маргинализирует термин — он продаёт его как режим быстрого создания приложений.

### 2.2 Позиция по качеству: исключения для AI-кода нет

- **DORA принадлежит Google**, и её выводы — часть официальной позиции: AI усиливает существующие практики, а не заменяет их; нестабильность доставки растёт вместе с адопцией.
- **Android Bench 2.0** — собственный бенчмарк Google, показывающий предел автономности агентов на Android-задачах (около 40 %).
- **Google Engineering Practices** не делают скидки на авторство: «The primary purpose of code review is to make sure that the overall code health of Google's code base is improving over time» ([стандарт ревью](https://google.github.io/eng-practices/review/reviewer/standard.html)).
- **GSoC AI guidance** формулирует жёстко: «Never submit pull requests that contain AI generated code that you do not fully understand and have not fully tested» ([документ](https://developers.google.com/open-source/gsoc/resources/ai_guidance)).
- **CodeMender** (DeepMind, 06.10.2025) — пример того, что Google применяет AI и к безопасности кода, но это инструмент поиска и починки уязвимостей, а не замена ревью.
- **Отдельного требования «помечать AI-код» в Play нет.** Политика AI-контента касается приложений, которые генерируют контент для пользователей, — GoPinkMoney к таким не относится (но отправка фото чеков третьей стороне — это тема Data safety).

### 2.3 Требования Play/Android к production на конец 2026

| Требование | Срок/статус | Комментарий для проекта |
|---|---|---|
| targetSdk | с 31.08.2026 новые приложения и обновления — Android 16 (API 36); существующие — минимум 35 | у проекта targetSdk 37 — с запасом |
| 16 KB page size | с 01.02.2027 обновления без поддержки на 64-битных устройствах не пройдут | **уже выполнено**: все `.so` имеют LOAD-выравнивание `0x4000`, `zipalign -c -P 16` — OK |
| Edge-to-edge | принудительно для targetSdk 35+; opt-out для 36 отключён | `enableEdgeToEdge` уже есть |
| Predictive back | для targetSdk 36 на Android 16+ включён по умолчанию | `enableOnBackInvokedCallback="true"` уже есть |
| Play App Signing | стандарт для AAB | **не настроен** |
| Data safety | обязательная форма | **не подготовлена** |
| Android Vitals | пороги crash/ANR влияют на видимость | данных пока нет — нет публикации |
| Pre-launch report | автоматически в closed/open testing | появится после первой загрузки |
| Staged rollout | инструмент, не требование | **не настроен** |

---

## 3. Аудит GoPinkMoney

### 3.1 Что уже сделано на уровне мировой практики

| Область | Факт | Почему это сильно |
|---|---|---|
| Контекст для агента | `AGENTS.md` ~41 КБ: слои, MVI, запреты, ловушки, бюджет change-set | это ровно тот «harness», к которому мир пришёл в 2026-м |
| Спеки | 9 BRD с Acceptance Criteria и Test Matrix | спека как артефакт, а не «промпт в чате» |
| Механические правила | `checkRules`: hex-цвета, типографика, `.dp`, `GlobalScope`, `TODO`, `android.*` в domain, `Text("…")`, 1000 строк, цепочка миграций Room | редкость даже в зрелых репозиториях |
| Тесты | 298 JVM-тестов, 0 failures, 0 skipped; 23 файла domain | домен покрыт честно, есть fakes |
| Сборка | `allWarningsAsErrors`, 0 lint-ошибок, R8 + shrink, keep-правила ML Kit | «зелёная сборка» значит больше, чем «скомпилировалось» |
| Приватность | `allowBackup=false` + `dataExtractionRules`, PBKDF2-HMAC-SHA256 60 000, соль 16 байт, constant-time, ноль логов | соответствует §8 и здравому смыслу |
| Данные | Room 3 версии, миграции 1→2→3, схемы экспортированы, `fallbackToDestructiveMigration` нет, скрытые поля протокола сохраняются | редкая дисциплина для AI-проекта |
| Производительность | Baseline Profile подключён, StrictMode в debug, `LedgerSnapshotCache`, замер старта release 0,21 с | не «на словах» |
| Release-гигиена | отдельный `-PdebugSign` для dogfood, unsigned release, `deadCodeAudit`, APK-drop с sha/QR | процесс отдачи продуман |
| 16 KB | проверено `readelf`: `0x4000` у всех библиотек; `zipalign -c -P 16` — success | требование Play уже закрыто |

### 3.2 Карта пробелов

| Область | Сейчас | Риск | Что нужно |
|---|---|---|---|
| CI/CD | нет `.github`, `.gitlab-ci`, `Jenkinsfile`; `checkRules` не привязан к `check` | **высокий** | workflow на PR: rules + tests + lint + assembleRelease; branch protection |
| Подпись и релиз | `versionCode = 1`, `versionName = "0.1.0"` захардкожены; release без `signingConfig`; AAB не собирается | **высокий** | keystore в CI-секретах, `bundleRelease`, Play App Signing, версия из git |
| Наблюдаемость | нет Crashlytics/Sentry, нет выгрузки mapping, нет метрик синхронизации; логирование запрещено | **высокий** | Play Vitals + собственный crash-endpoint или self-hosted Sentry; mapping в архив |
| Целостность данных | `sync()` делает pushAll → pull; pull делает `upsert` поверх локальных строк, даже если push этой таблицы упал | **высокий** | не перезаписывать `data_up = ''`; вынести правило в чистую функцию и покрыть тестом |
| Секреты | `RECEIPT_TOKEN` в `BuildConfig`; при релизе с токеном он извлекается из APK | **высокий** | серверный прокси (BRD-06 §9), токен — в CI-секретах |
| Тесты границ | нет `androidTest`, Robolectric, screenshot-тестов, `room-testing`; 2 ViewModel-теста на 10 ViewModel | **высокий** | MigrationTestHelper, Roborazzi на 2–3 экрана, smoke 9 экранов, VM-тесты |
| Store/privacy | нет privacy policy, Data safety, store listing, скриншотов, changelog | **высокий** | пакет артефактов до первой загрузки в Play |
| Зависимости | `material3 = 1.5.0-rc01`; Kotlin 2.5.0 и CameraX 1.7.0 уже доступны; нет Renovate/Dependabot | средний | stable-версии, автоматические PR обновлений |
| Воспроизводимость | wrapper без `distributionSha256Sum`, нет dependency verification/lock | средний | sha256, `--write-verification-metadata`, lock-файлы |
| Process death | нет `SavedStateHandle`; форма теряет введённое при смерти процесса | средний | восстановление состояния или явное решение |
| Доступность | `fontScale = 1f` принудительно; 20 `contentDescription = null`; автопроверок нет | средний | политика large text, a11y-аудит, тесты |
| Документация | нет README, LICENSE, CHANGELOG, ADR; в `AGENTS.md` §10 всё ещё «282 теста», в BRD-04 — «224» | низкий | README/CHANGELOG, актуализация счётчиков |

### 3.3 Топ-10 пробелов с действиями

1. **CI отсутствует полностью.** Гейты §10 держатся на дисциплине агента и человека. Один забытый прогон — и в `main` уезжает красное дерево. *Действие:* GitHub Actions (JDK 17, кэш Gradle) с двумя job'ами: PR — `checkRules`, `testDebugUnitTest`, `lintDebug`, `assembleRelease`; тег — `bundleRelease` и артефакт. Включить branch protection. *Оценка: 1–2 дня.*
2. **Релиз не подписан и не версионируется.** `versionCode = 1` навсегда; release остаётся `app-release-unsigned.apk`; `-PdebugSign` — удобный, но опасный флаг: им можно случайно опубликовать debug-подпись. *Действие:* `signingConfigs.release` из env, `versionCode = git rev-list --count HEAD`, `versionName = git describe`, `bundleRelease`, guard «debugSign запрещён при публикации». *Оценка: 2–3 дня.*
3. **Нет наблюдаемости.** После публикации об ANR и крашах узнать неоткуда; `mapping.txt` (73 МБ) не архивируется. *Действие:* Play Vitals (бесплатно, без SDK) + минимальный crash-endpoint на `procoins.ru` (класс ошибки, версия, устройство — без сумм и email) или self-hosted Sentry; mapping — в артефакты релиза. *Оценка: 2–4 дня.*
4. **Синхронизация может затереть локальную правку.** В `SyncRepositoryImpl.sync()` после `pushAll` безусловно вызывается `pull`, а `applyPayload` делает `upsert` серверной строки. Если push таблицы упал, а серверная версия строки пришла в pull, локальная правка исчезает без следа. *Действие:* в pull пропускать строки с `data_up = ''`; правило — в чистую функцию; JVM-тест на конфликт; `SyncReport.warnings` показывать пользователю. *Оценка: 2–3 дня.*
5. **Токен провайдера чеков лежит в APK.** Сейчас `local.properties` содержит только `sdk.dir`, поэтому сборка идёт в demo-режиме; но релизная сборка с токеном отдаёт его любому, кто распакует APK. *Действие:* endpoint-прокси на сервере (BRD-06 §9), удалить `RECEIPT_TOKEN` из `defaultConfig`. *Оценка: 3–5 дней вместе с сервером.*
6. **Нет тестов на границах.** Миграции Room проверяются глазами на устройстве; Compose-экраны — вручную; камера, биометрия, WorkManager — никак. *Действие:* `androidTest` + `MigrationTestHelper` для 1→2→3; Robolectric/Roborazzi на 2–3 ключевых экрана; smoke-тест «9 экранов открываются»; тесты ViewModel с fakes. *Оценка: 1–2 недели.*
7. **Нет store-артефактов.** Без privacy policy и Data safety приложение нельзя опубликовать, даже если код идеален. *Действие:* политика конфиденциальности (ru/en), Data safety, скриншоты, content rating, `resConfigs("ru")` + `localeConfig`. *Оценка: 2–3 дня.*
8. **Зависимости: RC в проде и нет автоматизации.** `material3 1.5.0-rc01` — release candidate, а не stable; Kotlin 2.5.0 и CameraX 1.7.0 уже вышли. *Действие:* обновление отдельной задачей, Renovate/Dependabot, dependency verification, `distributionSha256Sum`. *Оценка: 1–2 дня + регулярный процесс.*
9. **Process death и доступность.** Форма операции живёт в ViewModel без `SavedStateHandle`; `fontScale` жёстко 1; 20 `contentDescription = null` (часть — законно декоративные, но аудита нет). *Действие:* решение по large text (поддержать 1.15–1.3 с переверсткой или задокументировать отказ), `SavedStateHandle` для формы, a11y-аудит. *Оценка: 3–5 дней.*
10. **Воспроизводимость и гигиена.** Нет README/LICENSE/CHANGELOG/ADR; `checkRules` не входит в `check`; счётчики тестов в документации устарели. *Действие:* README, CHANGELOG, ADR на 2–3 ключевых решения, `check` → `checkRules`, актуализация чисел. *Оценка: 1 день.*

---

## 4. План перехода

| Этап | Что сделать | Результат | Срок |
|---|---|---|---|
| 0. Заморозить процесс | CI на PR, branch protection, guard для `debugSign`, `versionCode` из git, актуализация счётчиков | гейты нельзя забыть | 3–5 дней |
| 1. Релиз | keystore + Play App Signing, `bundleRelease`, internal track, staged rollout, changelog, privacy policy + Data safety | приложение можно загрузить и откатить | 1–2 недели |
| 2. Эксплуатация | Play Vitals + crash-endpoint/Sentry, mapping, фикс конфликта синхронизации + тест, MigrationTestHelper, macrobenchmark старта | о проблемах узнаём раньше пользователей | 2–3 недели |
| 3. Качество | Roborazzi на 9 экранов, VM-тесты, Kover-тренд, Renovate, a11y, вынос токена чеков | регрессии ловятся до релиза | постоянно |

**Definition of Done для «промышленной» версии:**

- каждый PR — зелёный CI, `main` защищён;
- релиз: тег → подписанный AAB → internal → staged rollout; `versionCode` монотонен; mapping в архиве;
- crash-free sessions ≥ 99,5 %, ANR ниже порога Vitals, холодный старт p95 < 1 с на среднем устройстве, бюджет размера AAB;
- каждая миграция Room покрыта тестом; конфликт синхронизации покрыт тестом;
- в APK нет секретов; токен чеков — только на сервере;
- privacy policy и Data safety опубликованы; есть план отката (halt rollout + серверный kill switch);
- известен владелец поддержки и срок реакции на краш.

---

## 5. Источники

1. OpenSSF Glossary, «Vibe coding» — https://glossary.openssf.org/vibe-coding/
2. Simon Willison, «Not all AI-assisted programming is vibe coding», 19.03.2025 — https://simonwillison.net/2025/Mar/19/vibe-coding/
3. Simon Willison, «Vibe engineering», 07.10.2025 — https://simonwillison.net/2025/Oct/7/vibe-engineering/
4. Kief Morris, «Humans and Agents in Software Engineering Loops», 04.03.2026 — https://martinfowler.com/articles/exploring-gen-ai/humans-and-agents.html
5. DORA, «Balancing AI tensions», 10.03.2026 — https://dora.dev/insights/balancing-ai-tensions/
6. Google Cloud, «Announcing the 2025 DORA Report», 24.09.2025 — https://cloud.google.com/blog/products/ai-machine-learning/announcing-the-2025-dora-report
7. DORA, «ROI of AI-assisted Software Development», 2026 — https://dora.dev/ai/roi/report/
8. Stack Overflow Developer Survey 2025, AI — https://survey.stackoverflow.co/2025/ai
9. JetBrains, «State of Kotlin 2026» — https://kotlinlang.org/assets/state-of-kotlin-2026.pdf
10. Android Developers, «Android Bench 2.0», 17.09.2026 — https://android-developers.googleblog.com/2026/09/android-bench-2-long-horizon-tasks.html
11. Kotlin Benchmark 2.0, 20.11.2026 — https://kotlinlang.org/benchmark/
12. Android Developers, «Narwhal Feature Drop», 07.2025 — https://android-developers.googleblog.com/2025/07/android-studio-narwhal-feature-drop-stable-agent-mode.html
13. Google, «Start building with Gemini 3», 18.11.2025 — https://blog.google/innovation-and-ai/technology/developers-tools/gemini-3-developers/
14. Google Antigravity, 18.11.2025 — https://antigravity.google/blog/introducing-google-antigravity
15. Android Developers, «Android Dev Summit 2026: developer tools & performance», 28.10.2026 — https://developer.android.com/blog/posts/android-dev-summit-26-developer-tools-performance
16. Jules, «Jules Turndown», 29.10.2026 — https://jules.google/docs/changelog/2026-10-29
17. Google Cloud, «What is vibe coding?» — https://cloud.google.com/discover/what-is-vibe-coding
18. Google Engineering Practices, «The Standard of Code Review» — https://google.github.io/eng-practices/review/reviewer/standard.html
19. Google Summer of Code, AI guidance — https://developers.google.com/open-source/gsoc/resources/ai_guidance
20. Google Play, target API level requirement — https://developer.android.com/google/play/requirements/target-sdk
21. Android Developers, 16 KB page sizes — https://developer.android.com/guide/practices/page-sizes
22. Android Developers, Android 16 behavior changes — https://developer.android.com/about/versions/16/behavior-changes-16
23. Android Developers, Android vitals — https://developer.android.com/google/play/vitals
24. arXiv 2511.06186, «Build repair» — https://arxiv.org/abs/2511.06186
25. Veracode, AI-generated code security, 30.07.2025 — https://www.veracode.com/press-release/ai-generated-code-poses-major-security-risks-in-nearly-half-of-all-development-tasks-veracode-research-reveals

---

## Приложение. Как проверялось

```bash
./gradlew :app:testDebugUnitTest        # 298 tests, 0 failures, 0 skipped
./gradlew :app:lintDebug                # 0 errors, 10 warnings (только версии)
./gradlew :app:assembleRelease          # app-release-unsigned.apk, 26,7 МБ
unzip -l app-release-unsigned.apk | grep '\.so'   # 20 библиотек, 4 ABI
readelf -lW lib/arm64-v8a/*.so          # LOAD Align 0x4000
zipalign -c -P 16 -v 4 app-release-unsigned.apk    # Verification successful
```

Проверено вручную: отсутствие `.github` и любых CI-конфигов; `versionCode = 1`; release без `signingConfig`; `checkRules` не привязан к `check`; отсутствие `androidTest`, Robolectric, `room-testing`; 10 ViewModel при 2 VM-тестах; `material3 1.5.0-rc01`; `RECEIPT_TOKEN` в `BuildConfig`; `sync()` push→pull с `upsert`.
