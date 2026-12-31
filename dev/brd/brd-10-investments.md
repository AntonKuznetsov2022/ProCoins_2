# BRD-10. Инвестиции GoPinkMoney

## 1. Overview

**Фича.** Отдельный слой приложения для нового сервера `https://gopinkmoney.ru` (PocketBase):
публичные курсы ЦБ, справочник ценных бумаг MOEX с последними котировками и личные
инвестиционные операции пользователя. Старый кошелёк, его вход и синхронизация с procoins.ru
не меняются.

**Зафиксированные решения.**

- Новый слой живёт отдельно от `Protocol.kt` / `SyncRepositoryImpl`: базовые коллекции
  старого кошелька на новом сервере отсутствуют.
- Публичные коллекции читаются без авторизации: `tb_exchangerate`, `tb_security`, `tb_quote`.
- Личные данные — `tb_investment`: только владелец записи; `owner` — id пользователя
  общей сессии GoPinkMoney.
- Авторизация общая с приложением (PocketBase): токен из `gopinkmoney_session`, заголовок
  `Authorization: <token>`; отдельного входа в инвестиции нет.
- Room — источник истины для UI по бумагам, котировкам и инвестициям. Курсы остаются в
  существующем DataStore-кэше (AGENTS §7), но источник курсов меняется с procoins.ru на
  `tb_exchangerate`.
- Вход в модуль — из «Настройки → Инвестиции» под общей сессией GoPinkMoney; отдельного
  входа нет, старый вход в проcoins-кошелёк не затрагивается. Бренд в шапке приложения —
  GoPinkMoney.
- В интерфейсе нет служебных подписей (время обновления, «только активные», пояснения под
  списками): используются канонические подписи полей, разделов и пустых состояний.

**Out of scope.** Изменение сервера, его миграций и правил; перенос старой синхронизации
кошелька на PocketBase; торговля, заявки, портфельная доходность и графики; админские
токены и superuser-доступ; публичная регистрация; ручной ввод произвольных бумаг.

## 2. User Stories

1. Как пользователь, я хочу видеть актуальные курсы ЦБ и справочник бумаг MOEX без
   привязки к старому кошельку.
2. Как пользователь, я хочу видеть только активные бумаги и их последние котировки;
   для облигаций — НКД и тип облигации.
3. Как владелец личных операций, я хочу видеть только свои операции без повторного входа.
4. Как пользователь, я хочу создавать, править и мягко удалять операции без сети; при
   следующем подключении они должны уйти на сервер без дублей.
5. Как пользователь второго устройства, я хочу получить свои операции с другого устройства
   и не увидеть чужие данные.
6. Как пользователь, я хочу, чтобы ошибка сети не стирала уже сохранённые курсы и котировки,
   а при истечении авторизации приложение просило войти снова.

## 3. Domain Model

### 3.1 Коллекции PocketBase

| Коллекция | Доступ | Поля |
|---|---|---|
| `tb_exchangerate` | публичное чтение | `NAME`, `VALUE`, `updated` |
| `tb_security` | публичное чтение | `SECID`, `SHORTNAME`, `SECNAME`, `TYPE`, `BOARD`, `INSTRID`, `FACEUNIT`, `BOND_TYPE`, `STATUS`, `updated` |
| `tb_quote` | публичное чтение | `SECID`, `TYPE`, `VALUE`, `CHANGE`, `CHANGE_PCT`, `LAST`, `MARKETPRICE`, `ACCRUEDINT`, `CURRENTVALUE`, `LASTCHANGEPRC`, `LASTCHANGE`, `UPDATE_AT` |
| `tb_investment` | только владелец | `owner`, `client_id`, `TYPE`, `SECURITY`, `ACCOUNT`, `QTY`, `PRICE`, `VALUE`, `DATA`, `TIME`, `STATUS`, `created`, `updated` |
| `users` | auth | `id`, `email`, ... |

Семантика котировок: для stock/fund/bond `VALUE = LAST`, `CHANGE` и `CHANGE_PCT` — изменение
и процент, `MARKETPRICE` и `ACCRUEDINT` — из MOEX. Для index `VALUE = CURRENTVALUE`,
`CHANGE = LASTCHANGE`, `CHANGE_PCT = LASTCHANGEPRC`, остальные поля равны 0. Сервер хранит 0
вместо null. В интерфейс попадают только `tb_security.STATUS = 1`.

### 3.2 Доменные модели

```kotlin
enum class SecurityType { Stock, Fund, Bond, Index, Other }

data class Security(
    val secid: String,
    val shortName: String,
    val secName: String,
    val type: SecurityType,
    val board: String,
    val instrId: String,
    val faceUnit: String,
    val bondType: String,
    val status: Int,
    val updated: String,
)

data class Quote(
    val secid: String,
    val type: SecurityType,
    val value: Double,
    val change: Double,
    val changePct: Double,
    val last: Double,
    val marketPrice: Double,
    val accruedInt: Double,
    val currentValue: Double,
    val lastChangePrc: Double,
    val lastChange: Double,
    val updatedAt: String,
)

data class SecurityQuote(val security: Security, val quote: Quote?)

data class Investment(
    val owner: String,
    val clientId: String,
    val serverId: String?,
    val type: String,
    val security: String,
    val account: String,
    val qty: Double,
    val price: Double,
    val value: Double,
    val data: String,
    val time: String,
    val status: Int,
    val serverUpdated: String?,
    val dirty: Boolean,
)

```

Неизвестный `TYPE` бумаги не теряется: `SecurityType.Other`. Неизвестный `TYPE`
инвестиционной операции сохраняется строкой и показывается как есть.

### 3.3 Локальное хранилище

| Хранилище | Таблица / ключи | Правило |
|---|---|---|
| Room | `securities` | PK `SECID`, только активные из последнего снимка |
| Room | `quotes` | PK `SECID`, связь с бумагой по `SECID` |
| Room | `investments` | PK (`owner`, `client_id`), `server_id`, `dirty`, поля операции |
| Room | `investment_sync_state` | PK `owner`, курсор `updated` + `id` |
| DataStore `gopinkmoney_session` | `rates_json`, `rates_at` | существующий кэш курсов; источник — `tb_exchangerate` |

Снимок публичных данных обновляется одной транзакцией Room; при ошибке сети старые
строки остаются. Личные операции создаются офлайн: `client_id` — UUID, `owner` — id
текущего пользователя, `updated` — только серверное. Мягкое удаление ставит `STATUS = 0`
и `dirty = true`.

### 3.4 Контракты слоёв

- `domain/repository/MarketRepository`: `observeSecurities(): Flow<List<SecurityQuote>>`,
  `refresh(): ApiResult<Unit>` (курсы + справочник + котировки).
- `domain/repository/InvestmentRepository`: `observeInvestments()`, `save(draft)`,
  `delete(clientId)`, `sync()`. Владелец и токен — из `SessionRepository`.
- `data/remote/GopinkMoneyApi`: OkHttp + org.json, DTO/мапперы, пагинация по 500,
  auth-with-password, auth-refresh, 401/429.
- `data/mapper/PocketBaseMappers.kt`: JSON ↔ домен; в data-слое.
- `AppError.InvalidCredentials` и `AppError.RateLimited` — доменные ошибки с текстами из
  `strings.xml`.

## 4. Use Cases

| Use case | Вход | Результат | Правило |
|---|---|---|---|
| `RefreshMarketDataUseCase` | — | `ApiResult<Unit>` | Не чаще раза в 30 минут за жизнь процесса; при ошибке кэш не меняется |
| `ObserveSecuritiesUseCase` | — | `Flow<List<SecurityQuote>>` | Room + join по `SECID`, только `STATUS = 1` |
| `ObserveInvestmentsUseCase` | — | `Flow<List<Investment>>` | Room, владелец из общей сессии, только `STATUS = 1` |
| `SaveInvestmentUseCase` | черновик | `ApiResult<Unit>` | локально, `dirty = true`; форма валидируется в домене |
| `DeleteInvestmentUseCase` | `clientId` | `ApiResult<Unit>` | только `STATUS = 0`, локально и потом push |
| `SyncInvestmentsUseCase` | — | `ApiResult<InvestmentSyncReport>` | push dirty → pull по курсору `(updated, id)`; запускается только общей синхронизацией |
| `RefreshInvestmentsUseCase` | — | `ApiResult<Int>` | только pull по курсору, без отправки локальных правок; им пользуется открытие экрана |
| `GetRatesUseCase` (существующий) | — | `Map<String, Double>` | читает DataStore-кэш; источник обновлён на `tb_exchangerate` |

**Синхронизация инвестиций.**

- Сохранение и удаление операций — локальные: сеть не вызывается, `dirty = true` ждёт синхронизации.
- Push и полный pull запускает `SyncAllUseCase` по кнопке и при входе в приложение. Открытие экрана
  «Инвестиции» делает только pull без отправки локальных правок.

- Push: строка без `serverId` ищется на сервере по `(owner, client_id)`; если найдена —
  `PATCH`, иначе `POST`. Строка с `serverId` — `PATCH`. После успеха сохраняются
  серверные `id` и `updated`, `dirty = false`.
- Pull: `GET /api/collections/tb_investment/records` с `sort=updated,id`,
  `perPage=500`, `skipTotal=1`, фильтром по владельцу и курсору
  `(updated > "t" || (updated = "t" && id > "id"))`. Страницы ходятся, пока ответ не
  короче 500. Курсор сохраняется в Room. Грязные локальные строки pull не перезаписывает.
- 401: общий `AuthRepository.refreshAfterUnauthorized()` с текущим токеном (даже если срок
  ещё не подошёл). Успех — повторить запрос с новым токеном общей сессии; неудача — общая
  сессия очищается, приложение показывает общий вход GoPinkMoney.
- 429: до 3 попыток; задержка 1 с, затем 2 с (не больше 8 с), `Retry-After` учитывается
  (не больше 30 с). Ожидание — корутинный `delay`, не блокировка UI-потока.
- Ошибка сети/сервера при pull или push не удаляет локальные данные.

## 5. Screens & UX

- **Настройки → Инвестиции.** Карточка с кнопкой «Открыть инвестиции». Старый кошелёк не
  затрагивается.
- Отдельного экрана входа нет: экран инвестиций открывается сразу под сессией приложения.
- **Инвестиции.** Сегменты «Бумаги / Курс валюты / Операции».
  - «Бумаги»: поиск по тикеру/названию, фильтр «Все / Акции / Фонды / Облигации / Индексы»,
    строки цены и изменения; только активные бумаги. Тап открывает карточку нижней шторкой.
  - «Курс валюты»: список курсов ЦБ из кэша; без служебных подписей.
  - «Операции»: кнопка добавления в формате FAB с «+», список; в пустом состоянии текст
    «Пока нет операций» стоит над кнопкой. Тап по строке открывает форму редактирования.
- **Карточка бумаги** (нижняя шторка поверх списка). Тип, название, цена и изменение; для
  облигации — НКД и тип облигации. Время обновления и биржевой код не показываются.
- **Форма операции.** Тип (Покупка / Продажа / Дивиденд / Комиссия), бумага из шторки,
  счёт, количество и цена (для покупки/продажи), сумма, дата, время. «Сохранить», у
  редактирования — удаление с подтверждением (STATUS = 0). Ошибки — текстом.
- **Состояния.** Первый кадр — из Room/DataStore; сеть обновляет кэш в фоне. Ошибка
  обновления показывает баннер поверх сохранённых данных. При 401 общий refresh повторяет
  запрос; при неудаче общая сессия очищается и приложение возвращается к общему входу.
  Тёмная тема — по общим токенам приложения.
- **A11y.** Тач-цели не меньше 48 dp, иконки с `contentDescription`, ошибки текстом.
- **Строки и размеры.** Только `strings.xml`, `dimens.xml`, `AppType`; новые экраны
  используют `AppScreenScaffold`, `AppCard`, `AppTextField`, `AppButton`,
  `AppSearchField`, `AppChipRow`, `EmptyState`, `ErrorState`, `LoadingState`.

## 6. NFR

- `ui → domain → data`, domain не импортирует Android/OkHttp/JSON; ручной DI.
- Ни одного сетевого вызова из композабла или UI-потока; сеть — только из ViewModel/
  use case в корутинах.
- Публичные данные читаются страницами по 500 до конца; фильтр активных передаётся
  серверу (`STATUS=1`) и дублируется проверкой в data-слое.
- JSON-разбор и ошибки — в data-слое; в UI показываются тексты из `strings.xml`.
- В логи не попадают токены, логины, email, суммы, тела ответов; Logcat приложение не пишет.
- Токен — общая сессия `gopinkmoney_session`; личные инвестиции очищаются при выходе и смене
  аккаунта вместе с остальными локальными данными пользователя.
- Курсы сохраняют существующий интерфейс `SessionRepository.cachedRates/saveRates`;
  устаревший кэш не скрывается от пользователя, обновление идёт в фоне.
- Миграция Room — новая версия без `fallbackToDestructiveMigration` и `DROP TABLE`.

## 7. Acceptance Criteria

1. **Given** в DataStore уже есть курсы, **When** открыт экран «Инвестиции» без сети,
   **Then** показываются последние кэшированные курсы.
2. **Given** в Room уже есть бумаги и котировки, **When** сеть недоступна, **Then** список
   и карточка показывают сохранённые данные, а ошибка обновления не стирает кэш.
3. **Given** активная и неактивная бумаги в `tb_security`, **When** список загружен,
   **Then** неактивная бумага и её котировка не показываются.
4. **Given** сервер вернул 1200 записей `tb_security` или `tb_quote`, **When** идёт
   загрузка, **Then** запрашиваются страницы по 500 до конца.
5. **Given** бумага `SBER` и её котировка, **When** строится список, **Then** цена и
   изменение берутся из записи `tb_quote` с тем же `SECID`.
6. **Given** сервер отвечает 401 на личный запрос, **When** общий refresh успешен,
   **Then** запрос повторяется с новым токеном; если refresh неуспешен, общая сессия
   очищается и показывается общий вход GoPinkMoney.
7. **Given** сервер отвечает 429, **When** клиент повторяет запрос, **Then** ожидание идёт
   с backoff и не блокирует UI-поток; после исчерпания попыток показывается ошибка.
8. **Given** пользователь создал операцию без серверного id, **When** push прервался после
   создания на сервере, **Then** следующий push находит запись по `(owner, client_id)` и
   делает `PATCH`, а не второй `POST`.
9. **Given** у пользователя A есть операции, **When** входит пользователь B, **Then**
   локальные операции A очищены, B не видит операции A и получает только свои.
10. **Given** операция удалена локально, **When** выполнен pull на другом устройстве,
    **Then** строка приходит со `STATUS = 0` и не отображается в списке.
11. **Given** 1200 строк с одинаковым `updated`, **When** pull идёт по курсору
    `(updated, id)`, **Then** получены все строки без повторов и потерь.
12. **Given** пользователь уже вошёл в GoPinkMoney, **When** открывает
    «Настройки → Инвестиции», **Then** сразу видит экран «Инвестиции» без формы отдельного
    входа.
13. **Given** пользователь вышел из GoPinkMoney, **When** он возвращается в приложение,
    **Then** локальные личные операции прежнего владельца очищены, а отдельного входа в
    инвестиции нет.
14. **Given** старая синхронизация кошелька, **When** выполняется её sync/login, **Then**
    её протокол не изменился и старые экраны работают.

## 8. Test Matrix

| # | Тест | Что проверяет | AC |
|---|---|---|---|
| 1 | `PocketBaseJsonTest` | разбор курсов, бумаг, котировок, инвестиций и auth-ответа | 3, 5 |
| 2 | `GopinkMoneyApiTest` | пагинация по 500, фильтр `STATUS=1`, URL-кодирование, 401, 429/backoff | 3, 4, 6, 7 |
| 3 | `MarketRepositoryTest` | связка бумаги и котировки, только активные, ошибка сети не стирает кэш | 2, 3, 5 |
| 4 | `InvestmentRepositoryTest` | owner из общей сессии, идемпотентный push по `client_id`, курсор `(updated, id)`, мягкое удаление, 401 через общий refresh | 6, 8–11 |
| 5 | `InvestmentsViewModelTest` | экран сразу открывает список, вкладки, шторка, форма, сохранение/удаление без отправки на сервер | 1, 2, 12 |
| 6 | `InvestmentsScreenTest` | нет отдельного входа, список бумаг, шторка, форма | 1–3, 12 |
| 7 | `PrefsStoresTest` | курсы из DataStore не теряются | 1 |
| 8 | `SyncRepositoryTest` | старая синхронизация не сломана и больше не тянет старые курсы | 14 |
| 9 | `AuthRepositoryTest` | принудительный refresh после 401, выход и смена аккаунта очищают инвестиции | 6, 9, 13 |

## 9. Допущения и риски

- Курсы ЦБ остаются в DataStore, как зафиксировано в AGENTS §7; Room — источник истины
  для бумаг, котировок и инвестиций. Источник курсов — `tb_exchangerate`.
- `auth-refresh` после 401 выполняется принудительно один раз; при неудаче общая сессия
  очищается и требуется повторный вход в GoPinkMoney.
- Публичные данные обновляются полностью (справочник + котировки + курсы) одной операцией;
  частичное обновление не применяется, чтобы не смешивать снимки.
- Rate limiting: 429 повторяется с backoff; при долгом `Retry-After` ожидание ограничено
  30 с, затем ошибка.
- Тестовые пользователи на сервере создаются владельцем; до этого проверка личных данных
  идёт на моках и in-memory Room.
