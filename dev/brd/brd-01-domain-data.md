# BRD-01. Домен и данные

## 1. Overview

**Продукт:** GoPinkMoney — Android-клиент личного учёта, совместимый по протоколу и данным
с официальным приложением ProCoins (`ru.var.procoins.app`, разбор в `../_apk_analysis/`, выгрузки
в `../procoins_data/`). Пользователь ведёт счета, доходы, расходы, переводы, бюджеты, цели
и долги; данные синхронизируются с `procoins.ru`.

**Зачем переписываем:** оригинал — Java/XML на `android.support.*`, логика расчётов размазана
по SQL-запросам в активити и лоадерах. Новый клиент сохраняет серверный контракт (те же таблицы,
поля, теги синхронизации и семантику сумм), но получает чистый Kotlin-домен, Room как источник
истины для UI и Compose/M3.

**Что даёт пользователю:** офлайн-работа, предсказуемые суммы, одинаковые цифры с официальным
клиентом, отсутствие потери данных при правке операции.

**Out of scope этого BRD:** экраны и UX (BRD-02, BRD-03), критерии приёмки (BRD-04),
SMS-парсинг, виджеты, магазин, кредитный калькулятор, импорт из сторонних приложений
(перечислены как Phase 3 в BRD-04).

## 2. User Stories

1. Как пользователь, я хочу видеть одинаковые остатки на счетах в обоих клиентах, чтобы не
   сомневаться, какое приложение врёт.
2. Как пользователь, я хочу править операцию и не терять скрытые серверные поля (`UID`,
   `PERIOD`, `ITERATION`, `CHILD`, `ID_SPLIT`), чтобы синхронизация не ломала повторяющиеся
   операции и долги.
3. Как пользователь, я хочу, чтобы операции, созданные офлайн, уходили на сервер при следующей
   синхронизации, а не пропадали.
4. Как пользователь, я хочу видеть суммы в валюте отображения (сейчас RUB), даже если счёт
   или категория в другой валюте.

## 3. Domain Model

### 3.1 Серверные сущности (совместимость обязательна)

| Сущность | Таблица оригинала | Ключевые поля | Назначение |
|---|---|---|---|
| Операция | `tb_transaction` | `ID`, `UID`, `TYPE`, `CATEGORY`, `FROMCATEGORY`, `SUBCATEGORY`, `VALUE`, `VALUE_CURRENCY`, `CURRENCY`, `DESCRIPTION`, `STATUS`, `PERIOD`, `ITERATION`, `IMAGE_URI`, `DATA`, `TIME`, `DATA2`, `CHILD`, `ID_SPLIT`, `DATA_UP` | все движения денег |
| Категория | `tb_category` | `ID`, `TYPE`, `SUBTYPE`, `ICON`, `VALUE`, `VALUE_LIMIT`, `CURRENCY`, `MULTICURRENCY`, `STATUS`, `NAME`, `COLOR`, `COLOR_FALSE`, `PHONE`, `POSITION`, `SHOW_IN_REPORT`, `DATA_UP` | статьи, цели, долги |
| Счёт | `tb_account` (gopinkmoney.ru) | `NAME`, `KIND`, `CURRENCY`, `OPENING_BALANCE_MINOR`, `POSITION`, `ARCHIVED`, `INCLUDE_IN_BALANCE`, `SHOW_IN_REPORT`, `ICON` (relation → `tb_icon`), `version`, `owner`, `deleted_at`, `created`, `updated` | счета; локальный кэш — таблица Room `accounts` |
| Иконка | `tb_icon` (gopinkmoney.ru) | `CODE`, `ICON_NAME`, `STYLE`, `LABEL_RU`, `SCOPES`, `LOGO`, `POSITION`, `ACTIVE`, `created`, `updated` | глобальный справочник иконок; локальный кэш — `icons` |
| Подкатегория | `tb_subcategory` | `ID`, `CATEGORY_ID`, `NAME`, `STATUS`, `POSITION`, `DATA_UP` | уточнение статьи |
| Бюджет | `tb_budget` | `ID`, `ID_CATEGORY`, `VALUE`, `DATE`, `STATUS`, `DATA_UP` | лимит на период |
| Тег | `tb_tags` | `ID`, `NAME`, `STATUS`, `DATA_UP` | метка операции |
| Связь тега | `tb_tags_link` | `ID`, `ID_OPERATION`, `ID_TAG`, `STATUS`, `DATA_UP` | M:N операция↔тег |
| Платёж по расписанию | `tb_job` | `ID`, `TRANSACTION_ID`, `DATA`, `DAY_OF_WEEK`, `STATUS`, `DATA_UP` | повтор операции |
| Шаблон | `tb_template` | `ID`, `NAME`, `TRANSACTION_ID`, `POSITION`, `STATUS`, `DATA_UP` | быстрый ввод |
| Разделение | `tb_percent` | `ID`, `TRANSACTION_ID`, `PERCENT`, `PERIOD`, `STATUS`, `DATA_UP` | split операции |
| Курс | `tb_exchangerate` | `NAME`, `VALUE`, `TYPE` | мультивалютность |
| Настройки | `SharedPreferences` | см. 3.5 | продуктовые флаги |

Новая статья сначала создаётся локально в `categories` с временным id и `data_up = ''` (`type = expense/profit`, `status = 1`, `SHOW_IN_REPORT = 1`, `currency = RUB`, `server_id = NULL`). При синхронизации строка уходит `POST tb_category` с `client_id` (или находится по `client_id`, если прошлый ответ потерялся): `NAME`, `KIND` (`expense`/`income`), `ICON` (relation → `tb_icon`), `POSITION`, `ARCHIVED`. Ответ сервера сохраняет `server_id` и `data_up = updated`; полный pull статей новой схемы в Phase 1 не входит.

### 3.2 Типы категорий (`Category.type`)

| Тип | Смысл | Участвует в остатках | Участвует в доходах/расходах |
|---|---|---|---|
| `purse` | счёт (кошелёк, карта, нал) + активная цель | да, как счёт/цель | как источник/приёмник |
| `purse_done` | счёт, выключенный из общего баланса («Не учитывать в балансе») | свой остаток — да; в общей сумме — нет | как источник/приёмник |
| `expense` | статья расхода | нет | да |
| `profit` | статья дохода | нет | да |
| `debt` | долг («я должен» / «мне должны») | нет | через `debt_*` операции |
| `target` | активная цель накопления | да, как цель | пополнение цели — расход |
| `target_done` | достигнутая цель | да | **исключается** из отчётов |

Счета в новой схеме — записи `tb_account`, а не `tb_category`. Для расчётных use case'ов
они по-прежнему представляются доменной `Category` с `rawType = purse/purse_done` и
`subtype = KIND`; в локальной таблице `categories` их уже нет. `KIND` счёта: `cash`, `card`,
`bank`, `broker`, `saving`, `credit`, `asset`, `other`. Пустой или неизвестный вид не теряет
счёт: домен относит его к `AccountType.Other` («Другие»). В доменной группировке `cash`,
`card` и `bank` сведены в одну группу `AccountGroupKind.CardsAndAccounts` («Карты и счета»),
накопления и кредиты остаются отдельными группами, `broker`, `asset` и прочие — в «Других».

Переключатель «Учитывать в балансе» — поле `INCLUDE_IN_BALANCE` `tb_account`: в доменную
модель он переводится в `purse`/`purse_done`. `SHOW_IN_REPORT` отдельно исключает операции
счёта из отчётов, `ARCHIVED` и заполненный `deleted_at` скрывают счёт из активных списков.
Цвета счёта в таблице нет; `ICON` — relation на `tb_icon` (у счёта допустимы записи, где
`SCOPES` содержит `account`). Если у иконки заполнен `LOGO`, рисуется логотип банка из
защищённого файла PocketBase, иначе — Material-иконка `Icons.Outlined` по `ICON_NAME`.
`OPENING_BALANCE_MINOR` — начальный остаток в копейках; текущий баланс правится через дельту
к нему.


### 3.3 Типы операций (`Transaction.type`)

| Тип | `CATEGORY` (to) | `FROMCATEGORY` (from) | `VALUE` | `VALUE_CURRENCY` | `CURRENCY` |
|---|---|---|---|---|---|
| `purse` (расход) | статья расхода | счёт-источник | сумма в валюте счёта | сумма в валюте статьи | валюта статьи |
| `profit` (доход) | счёт-приёмник | статья дохода | сумма в валюте статьи | сумма в валюте счёта | валюта счёта |
| `transfer` | счёт/цель-приёмник | счёт-источник | сумма в валюте источника | сумма в валюте приёмника | валюта приёмника |
| `purse` (пополнение цели) | цель | счёт-источник | сумма в валюте счёта | сумма в валюте цели | валюта цели |
| `debt_purse` | счёт | долг | сумма в валюте счёта | сумма в валюте долга | валюта долга |
| `debt_profit` | долг | статья дохода | сумма в валюте статьи | сумма в валюте долга | валюта долга |
| `debt_child_purse` / `debt_child_profit` | как у родителя | как у родителя | сумма погашения | — | — |
| `sms` | распознанная категория | счёт | — | — | — |

Правило: **`CHILD`** у родительской операции `"0"`; у операции-погашения/разделения `CHILD`
содержит `UID` родителя. `ITERATION = "close"` означает закрытую рассрочку/долг и исключается
из остатка долга.

### 3.4 Доменные модели (Kotlin, без Android)

```kotlin
enum class CategoryKind { Account, Expense, Income, Target, Debt, Other }

data class Category(
    val id: String,
    val name: String,
    val rawType: String,          // purse | expense | profit | debt | target | ...
    val subtype: String = "",
    val icon: String = "",
    val color: String = "",
    val currency: String = "RUB",
    val value: Double = 0.0,      // начальный остаток счёта / лимит / цель
    val valueLimit: Double = 0.0,
    val showInReport: Boolean = true,
    val position: Int = 0,
    val status: Int = 1,
)

data class Transaction(
    val id: String,
    val rawType: String,
    val categoryId: String,       // «to»: статья расхода / счёт / цель / долг
    val accountId: String,        // «from»: счёт / статья дохода / долг
    val subcategoryId: String,
    val amount: Double,           // VALUE
    val amountRub: Double,        // VALUE_CURRENCY
    val currency: String,
    val description: String,
    val date: String,             // yyyy-MM-dd
    val time: String,
    val status: Int,
    val uid: String = "",
    val period: Int = 0,
    val iteration: String = "",
    val imageUri: String = "",
    val data2: String = "",
    val child: String = "0",
    val idSplit: String = "0",
)

data class Budget(val id: String, val categoryId: String, val value: Double, val date: String, val status: Int)
data class Tag(val id: String, val name: String, val status: Int)
data class TagLink(val id: String, val operationId: String, val tagId: String, val status: Int)
```

### 3.5 Настройки, влияющие на расчёты

| Ключ | Тип | Влияние | Статус Core |
|---|---|---|---|
| `currency` | String | валюта отображения всех сумм | фиксирована `RUB`; выбор — Phase 2 |
| `isRound` | Boolean | округлять суммы до целых в отчётах | не влияет, Phase 2 |
| `budgetPeriod` | Int | календарный (`0`) или пользовательский период бюджета | текущий календарный месяц |
| `budgetDateStart` | `yyyy-MM-dd` | начало текущего бюджетного периода | вычисляется как 1-е число месяца |
| `profitShow` / `debtShow` / `budget` | Boolean | видимость блоков на главном экране | блоки видны всегда |
| `balanceValueShow` / `expenseValueShow` / `profitValueShow` / `budgetValueShow` | Boolean | скрытие сумм (privacy) | Phase 2 |
| `isSynchronization` | Boolean | автосинхронизация | удалено: синхронизация только по кнопке и при входе, фонового механизма нет |
| `isSmsParse` | Boolean | SMS-парсинг (Phase 3) | вне объёма |

Настройки, не влияющие на Core, не читаются и не создают ложного ощущения поддержки: экран
настроек показывает только реально поддержанные пункты (кнопка синхронизации, тема, замок,
проверка чеков, выгрузка CSV), остальное переносится в Phase 2 (BRD-04 §2.2).

### 3.6 Локальный замок (не серверная настройка)

| Хранилище | Ключи | Правило |
|---|---|---|
| DataStore `gopinkmoney_app_lock` | `lock_enabled`, `pin_hash`, `pin_salt`, `pin_length`, `pin_iterations`, `biometric_enabled` | PBKDF2-HMAC-SHA256, 60 000 итераций, 16-байтовая соль; открытый код не хранится |
| Память процесса | `AppLockSession.unlocked` | после перезапуска всегда `false`; возврат из фона блокирует при паузе ≥ 30 с |

Код принадлежит устройству, а не аккаунту: `LogoutUseCase` стирает замок, чтобы следующий
пользователь не упёрся в чужой PIN. Биометрия — только разрешение: отпечаток хранит система,
приложение получает результат диалога.

## 4. Use Cases

| Use case | Вход | Выход | Правило |
|---|---|---|---|
| `LoadLedgerSnapshotUseCase` | — | операции + категории и счета + подкатегории + бюджеты + курсы + иконки | один согласованный снимок для расчётов |
| `ObserveMonthTransactionsUseCase` / `ObserveCategoriesUseCase` / `ObserveSubcategoriesUseCase` | месяц (для первого) | `Flow` списков | Room, без polling |
| `SyncAllUseCase` | — | `SyncReport` | единая синхронизация счетов, статей и инвестиций: push накопленных правок и pull; запускается только по кнопке в настройках и при входе в приложение через `ObserveForegroundSyncUseCase` (первый запуск, каждый возврат из фона, вход после выхода); параллельные вызовы идут по очереди |
| `LoginUseCase` / `LogoutUseCase` | email/пароль | сессия | при смене `UID` локальные данные удаляются |
| `GetRatesUseCase` | — | `Map<currency, rate>` | RUB = 1.0; кэш DataStore |
| `BuildMonthSummaryUseCase` / `BuildAccountsUseCase` | операции, категории, display, курсы | сводка и остатки | см. BRD-02 §3.1 |
| `BuildCategoryStructureUseCase` / `BuildAnalyticsUseCase` | операции, категории, display, курсы, месяцы, `from`/`to` | структура и динамика | только отчётные расходы; `from`/`to` отсекают неполные месяцы произвольного периода |
| `BuildBudgetsUseCase` / `BuildTargetsUseCase` / `BuildDebtsUseCase` | операции, категории, бюджеты, период | план/факт, цели, долги | см. BRD-02 §3.1 |
| `BuildQuickAddCellsUseCase` | операции, категории, бюджеты, период | ячейки доски быстрого ввода | `plan = 0` — категория без лимита остаётся целью жеста: обрамление есть, заливки и процента нет |
| `resolveQuickAdd` | источник и цель жеста | `QuickAddPrefill?` | счёт → категория = расход, счёт → счёт = перевод, доход → счёт = поступление; иначе `null` |
| `BuildAccountCardUseCase` / `UpdateAccountUseCase` | счёт, операции, сегодня / `AccountEdit` (имя, тип `KIND`, иконка tb_icon, валюта, баланс, участие в балансе и отчётах), операции | карточка счёта / результат правки | карточка — остаток и не более 10 последних активных операций текущего месяца по дням; правка меняет `NAME`/`KIND`/`ICON`/`CURRENCY`/`OPENING_BALANCE_MINOR`/`INCLUDE_IN_BALANCE`/`SHOW_IN_REPORT` (текущий баланс — через дельту к начальному остатку), помечает строку грязной для PATCH |
| `CreateAccountUseCase` | `AccountDraft` (имя, тип `KIND`, иконка, валюта, баланс, «Учитывать в балансе» и «Учитывать в отчётах») | `AccountUpdateResult` | валидирует имя/баланс/валюту; строка сразу кладётся в Room с локальным id (`server_id = NULL`, `dirty = true`); при синхронизации новый счёт уходит POST `tb_account` с `client_id` и `NAME`/`KIND`/`CURRENCY`/`OPENING_BALANCE_MINOR`/`POSITION` (после всех счетов)/`ARCHIVED=false`/`INCLUDE_IN_BALANCE`/`SHOW_IN_REPORT`/`ICON`, серверный id сохраняется в `server_id` |
| `CreateCategoryUseCase` | `CategoryKind` (только `Expense`/`Income`), название, id иконки | `CategoryCreateResult` | проверяет вид и непустое имя; строка сразу кладётся в локальные `categories` с временным id и `data_up = ''`; при синхронизации уходит `POST tb_category` с `NAME`/`KIND`/`POSITION` (после активных статей)/`ARCHIVED=false`/`ICON`/`client_id` |
| `ObserveThemeModeUseCase` / `SetThemeModeUseCase` | — / `ThemeMode` | режим темы | `System` / `Light` / `Dark` хранятся на устройстве |
| `ExportCsvUseCase` | операции | CSV-файл | выгрузка отдаётся через системный share-лист |
| `BuildPeriodRangeUseCase` / `BuildStatisticsUseCase` | период, «сегодня», границы | диапазон и статистика | день/неделя/месяц/квартал/год/всё/свой |
| `LoadTransactionFormUseCase` / `SaveTransactionUseCase` / `DeleteTransactionUseCase` | id / черновик | данные формы / результат | сборка `CATEGORY`/`FROMCATEGORY` в `TransactionFactory` |
| `CopyTransactionUseCase` | id | `ApiResult<String>` | копия на сегодня: новый `ID`, `ID_SPLIT` = `"0"`, скрытые поля не переносятся |
| `LoadTransactionFormUseCase(splitId)` / `SaveSplitPurchaseUseCase` / `DeleteSplitPurchaseUseCase` | группа `ID_SPLIT` / позиции | данные формы / результат | позиции правятся по `id`, убранные мягко удаляются, группа живёт, пока позиций больше одной |
| `BuildAccountGroupsUseCase` / `MoveAccountUseCase` | счета / группа, счёт, направление | группы / `Boolean` | группы по `KIND` в фиксированном порядке; меняется только `POSITION` двух соседей внутри группы |
| `SyncAccountsUseCase` | — | `ApiResult<AccountSyncReport>` | pull `tb_icon` и `tb_account` в Room; новые счета — POST с `client_id`, изменённые — PATCH с `version + 1`, на 409 — перечитать сервер |
| `EnableAppLockUseCase` / `DisableAppLockUseCase` | код + повтор | `AppLockResult` | ровно 4 цифры, при отключении код стирается |
| `VerifyPinUseCase` / `PrepareAfterUnlockUseCase` / `UnlockSessionUseCase` | код / — / — | `AppLockResult` / снимок / флаг разблокировки | PBKDF2-сравнение; верный код сам не разблокирует: сначала прогрев снимка, потом флаг (он только в памяти); синхронизацию запускает вход в приложение |

**Инварианты данных**

- Локальные правки не уходят на сервер сразу — только при синхронизации по кнопке или при входе в приложение.
- Любая локальная правка обнуляет `DATA_UP` → строка уходит на сервер при синхронизации.
- Серверный `ID` не перегенерируется при правке; новые `ID` — числовая строка.
- Удаление — мягкое: `STATUS = 0`, `DATA_UP = ''`.
- `UID` операции всегда равен `UID` сессии.
- При logout локальные таблицы пользователя очищаются.

## 5. Screens & UX

BRD-01 не вводит экранов: это контракт данных. Все пользовательские строки — `strings.xml`,
все размеры — `dimens.xml`, типографика — роли `AppType`.

## 6. NFR

- **Офлайн-first:** UI читает только Room; сеть не блокирует первый кадр.
- **Совместимость:** JSON-ключи и значения полей — как у оригинала, без переименований.
- **Производительность:** снимок всей базы ≤ 50 000 операций читается вне main thread;
  синхронизация — корутина, не в `Application.onCreate`.
- **Надёжность:** при неизвестном `TYPE` операция не теряется: сохраняются все поля,
  в отчётах классифицируется как `Other`.
- **A11y/UI:** см. BRD-02 §6.

## 7. Acceptance Criteria

1. **Given** сервер вернул категорию с `SHOW_IN_REPORT = 0`, **When** строится отчёт,
   **Then** операции этой категории не попадают в доходы/расходы.
2. **Given** операция с `TYPE = debt_purse`, **When** определяется направление,
   **Then** она классифицируется как расход (содержит `purse`), а не как долг.
3. **Given** правка описания операции, **When** сохраняем, **Then** `UID`, `PERIOD`,
   `ITERATION`, `IMAGE_URI`, `CHILD`, `ID_SPLIT` не меняются, `DATA_UP` становится пустым.
4. **Given** нет сети, **When** создаём операцию, **Then** она сохраняется локально,
   видна в списке и уходит на сервер при следующей успешной синхронизации.
5. **Given** вход другим `UID`, **When** логин завершён, **Then** данные предыдущего
   пользователя удалены и не показываются.
6. **Given** неизвестный `TYPE` от сервера, **When** строим список, **Then** операция
   отображается, а не отбрасывается.
7. **Given** счёт выключен из баланса (`INCLUDE_IN_BALANCE = false`), **When** считаем общий
   остаток, **Then** его сумма не входит в общий остаток, а собственный остаток счёта и операции
   доступны.
