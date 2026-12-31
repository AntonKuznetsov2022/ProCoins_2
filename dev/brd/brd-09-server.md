# BRD-09. Сервер ProCoins (PocketBase)

## 1. Overview

**Фича.** Собственный сервер для GoPinkMoney на готовом PocketBase. Сервер хранит данные
пользователей и синхронизирует устройства, проверяет чеки (токен провайдера уходит из APK,
BRD-06 §9) и отдаёт курсы валют ЦБ РФ. Он работает на слабом VPS и обслуживается без
отдельной ops-команды.

**Зафиксированные решения.**

- **Legacy-протокол `procoins.ru` не воспроизводится.** Нет `api.php`, `ssid`/`sspc`,
  base64-пароля, `KEY`/`HMAC` и причуд синхронизации. Оригинальное приложение
  `ru.var.procoins.app` новый сервер не поддерживает.
- **Стек — официальный бинарь PocketBase без пересборки.** Своя логика пишется на JS-хуках
  (`pb_hooks/`), схема — на JS-миграциях (`pb_migrations/`). Go-тулчейн не нужен.
- **Синхронизация — через встроенный REST API PocketBase.** Изоляцию пользователей
  обеспечивают правила доступа коллекций, своего sync-эндпоинта нет.
- **Авторизация — стандартная PocketBase:** email и пароль, JWT-токен, `auth-refresh`.
  Своих refresh-семейств нет.
- **Перенос данных с procoins.ru отложен.** До переноса новый сервер — чистый старт.
  Страховка — разовая выгрузка своих данных прямо сейчас (§5, шаг 0.6).

**Фазы.**

| Фаза | Содержание | Критерий готовности |
|---|---|---|
| 0 | VPS, PocketBase, TLS, бэкап, коллекции и правила | `https://<домен>/api/health` отвечает, тест изоляции (AC-1…AC-3) пройден вручную |
| 1 | хуки: курсы ЦБ, прокси чеков | `GET /api/collections/tb_exchangerate/records` отдаёт курсы, `/v2/receipts/check` проходит AC-6…AC-9 |
| 2 | приложение: вход, синк, `ProxyReceiptSource` | два устройства одного пользователя видят правки друг друга |
| 3 | перенос из выгрузки, справочник банков (BRD-08), удаление аккаунта | перенос одного аккаунта воспроизводим скриптом |

**Out of scope.** Legacy-протокол и оригинальное приложение; push-уведомления, SMS-парсинг,
OAuth; веб-клиент; совместный доступ нескольких пользователей к одним данным; подтверждение
email и сброс пароля по почте (SMTP не настроен); оплата и смена тарифа подписки.

## 2. User Stories

1. Как пользователь, я хочу, чтобы мои данные хранились на сервере и синхронизировались между
   устройствами, даже если procoins.ru пропадёт.
2. Как пользователь, я хочу проверять чеки через сервер, чтобы токен провайдера не лежал в APK.
3. Как пользователь, я хочу видеть актуальные курсы валют.
4. Как владелец сервера, я хочу обновлять сервер заменой одного файла и иметь бэкап вне VPS.
5. Как новый пользователь, я хочу зарегистрироваться по email и сразу войти.
6. Как пользователь, я хочу, чтобы приложение помнило сессию и продлевало её без повторного
   ввода пароля.
7. Как пользователь, я хочу, чтобы уровень подписки по умолчанию был бесплатным (`free`).

## 3. Domain Model

### 3.1 Коллекции

Все коллекции данных — обычные (base) коллекции PocketBase. Поля повторяют контракт
`RemoteMappers.kt` с тремя заменами:

| В приложении | На сервере | Почему |
|---|---|---|
| `ID` | `client_id` (text) | PocketBase не допускает поле `ID` рядом со своим `id` (имена сравниваются без учёта регистра) |
| `UID` | `owner` (relation → `users`) | по нему работают правила доступа; ставится сервером, клиент не выбирает |
| `DATA_UP` | `updated` (autodate) | метку времени ставит PocketBase при каждой записи, UTC |

| Коллекция | Поля (кроме `id`, `owner`, `client_id`, `created`, `updated`) |
|---|---|
| `tb_transaction` | `TYPE`, `CATEGORY`, `FROMCATEGORY`, `SUBCATEGORY`, `VALUE`, `VALUE_CURRENCY`, `CURRENCY`, `DESCRIPTION`, `STATUS`, `PERIOD`, `ITERATION`, `IMAGE_URI`, `DATA`, `TIME`, `DATA2`, `CHILD`, `ID_SPLIT` |
| `tb_category` | `TYPE`, `ICON` (relation → `tb_icon`), `VALUE`, `CURRENCY`, `STATUS`, `NAME`, `PHONE`, `POSITION`, `SHOW_IN_REPORT`, `SUBTYPE`, `VALUE_LIMIT`, `MULTICURRENCY` — цвета из таблиц удалены |
| `tb_account` | `NAME`, `KIND`, `CURRENCY`, `OPENING_BALANCE_MINOR`, `POSITION`, `ARCHIVED`, `INCLUDE_IN_BALANCE`, `SHOW_IN_REPORT`, `ICON` (relation → `tb_icon`), `version`, `deleted_at` |
| `tb_icon` | `CODE`, `ICON_NAME`, `STYLE`, `LABEL_RU`, `SCOPES`, `LOGO`, `POSITION`, `ACTIVE` — глобальный справочник: чтение с токеном пользователя, запись только из миграций и суперпользователем |
| `tb_subcategory` | `NAME`, `STATUS`, `CATEGORY_ID`, `POSITION` |
| `tb_budget` | `ID_CATEGORY`, `VALUE`, `DATE`, `STATUS` |
| `tb_tags` | `NAME`, `STATUS` |
| `tb_tags_link` | `ID_OPERATION`, `ID_TAG`, `STATUS` |
| `tb_exchangerate` | `NAME` (код валюты, unique), `VALUE` (рублей за единицу) — без `owner`, общая |
| `tb_receipt_check` | `owner`, `qr_hash`, `day`, `timezone`, `outcome`, `receipt_json`, `expires_at`, `attempts`, `created`, `updated` — служебная, закрыта |
| `users` | встроенная auth-коллекция + поле `settings` (JSON) для 19 ключей настроек BRD-08 §3.5 |
| `users_subscriptions` | `user` (relation → `users`, один на пользователя), `tier` (`free`/`pro`/`family`), `status` (`active`/`past_due`/`canceled`/`expired`), `paid_until` (date, необязательно) — пишет только сервер |

Ссылки между таблицами (`CATEGORY`, `ID_TAG` и т. п.) остаются текстовыми `client_id`,
не relation: так маппер не меняется, а порядок отправки строк не важен. Исключение — `ICON`
в `tb_account` и `tb_category`: это relation на `tb_icon`; клиент хранит id иконки.

Индексы на каждой коллекции данных: `UNIQUE (owner, client_id)` и `(owner, updated)` для
pull. Дополнительно `tb_transaction (owner, DATA)` и `tb_tags_link (owner, ID_OPERATION)`.

### 3.2 Правила доступа

На этих правилах держится изоляция пользователей. Они задаются миграцией (§5, шаг 2.2),
руками в админке не меняются.

| Правило | Коллекции данных `tb_*` (кроме курсов) |
|---|---|
| list / view | `@request.auth.id != "" && owner = @request.auth.id` |
| create | `@request.auth.id != "" && @request.body.owner = @request.auth.id` |
| update | `@request.auth.id != "" && owner = @request.auth.id && (@request.body.owner:isset = false \|\| @request.body.owner = @request.auth.id)` |
| delete | `null` — физическое удаление запрещено, удаляем мягко через `STATUS = 0` |

`tb_account`: list/view/update — только владелец (как у остальных личных `tb_*`);
`ICON` должен быть записью `tb_icon` со `SCOPES`, содержащим `account`.
`tb_icon`: list/view — `@request.auth.id != ""` (нужен токен авторизованного пользователя),
create/update/delete — только superuser и миграции; для категории сервер отклоняет иконку без
`income`/`expense` в `SCOPES` и банковские логотипы.
`tb_exchangerate`: list/view — `""` (публично), запись — только superuser и cron-хук.
`tb_receipt_check`: все правила `null`, доступ только из хука. `users`: create — `""`
(публичная регистрация), list/view/update/delete — `id = @request.auth.id`.
`users_subscriptions`: list/view — `user = @request.auth.id`, create/update/delete — `null`
(клиент только читает свою запись).

### 3.3 Синхронизация

- **Pull** по каждой таблице: `GET /api/collections/<таблица>/records` с параметрами
  `filter=(updated > "<t>" || (updated = "<t>" && id > "<id>"))`, `sort=updated,id`,
  `perPage=500`, `skipTotal=1`. Курсор — пара последней полученной строки
  `(updated, id)`, пустой курсор — полный pull. Страницы запрашиваются, пока ответ не
  короче `perPage`. Пара вместо одной даты нужна, чтобы строки с одинаковым временем
  не терялись и не повторялись.
- **Push**: строки без серверного `id` — `POST` (create), с `id` — `PATCH`. Если в версии
  PocketBase включён batch API (Settings → Application → Batch), push отправляется одной
  пачкой `POST /api/batch` в транзакции. Повторный create той же строки ловится уникальным
  индексом `(owner, client_id)`: клиент находит запись по `client_id` и делает `PATCH`.
- **Удаление** — `PATCH STATUS = 0`, чтобы удаление доехало до других устройств.
- **Счета (`tb_account`)** — правка идёт оптимистичным `PATCH` с полем `version`:
  клиент отправляет `version = текущая + 1`; при несовпадении сервер отвечает `409`
  `Version_conflict`, клиент перечитывает запись. Список — `sort=POSITION`, `perPage=500`.
- **Иконки (`tb_icon`)** — `GET /api/collections/tb_icon/records?filter=ACTIVE=true&sort=POSITION&perPage=200`
  с токеном пользователя. Для счёта берутся записи со `SCOPES`, содержащим `account`; для
  категории — только `income`/`expense`. Файлы `LOGO` защищены: файловый токен
  `POST /api/files/token` живёт около трёх минут, файл —
  `GET /api/files/tb_icon/<id>/<LOGO>?token=<файловый токен>`; если `LOGO` пуст, клиент рисует
  Material-иконку `Icons.Outlined.<ICON_NAME>`.
- **Конфликты** — для остальных таблиц «последняя запись побеждает». Для семейного масштаба
  этого хватает.
- **Настройки** — `PATCH /api/collections/users/records/<id>` с полем `settings`. Клиент
  мержит объект сам: читает, дополняет, отправляет целиком, незнакомые ключи не выбрасывает.

### 3.4 Свои эндпоинты (JS-хуки)

| Метод и путь | Доступ | Ответ |
|---|---|---|
| `POST /v2/receipts/check` `{qr_raw}` | авторизованный пользователь | `200` нормализованный чек; `404 not_found`; `429 quota_exceeded` со `scope` и `resets_at`; `401` |
| `GET /v2/receipts/quota` | авторизованный пользователь | `200` `{"quota":{"limit":15,"used":3,"resets_at":"..."}}`; `401 {"error":"unauthorized"}`; `503 {"error":"provider_not_configured"}` |
| `GET /api/collections/tb_exchangerate/records?perPage=200` | публично | стандартный список PocketBase, `NAME` + `VALUE` |
| `GET /api/health` | публично | встроенный healthcheck PocketBase |

`GET /v2/receipts/quota` проверяет только сессию коллекции `users` и серверную конфигурацию провайдера: при неверной конфигурации — `503 provider_not_configured`. Провайдер чеков не вызывается, строки `tb_receipt_check` не создаются, `used` не меняется.

Формат ответа прокси чеков и маппинг ошибок — BRD-06 §9.2 без изменений:

```json
{"shop": "Пятёрочка", "total": 1234.56,
 "items": [{"name": "Молоко", "price": 89.90, "quantity": 1.0, "sum": 89.90}],
 "quota": {"limit": 15, "used": 3, "resets_at": "2026-11-14T00:00:00+03:00"}}
```

Логика прокси:

1. `qr_hash = sha256(qr_raw)`. Если в `tb_receipt_check` есть строка пользователя с этим хэшем
   и `expires_at` в будущем — ответ из кэша, квота не тратится.
2. В одной транзакции БД: посчитать строки пользователя за сутки МСК и все строки за сутки,
   сравнить с `RECEIPT_USER_DAILY_LIMIT` и `RECEIPT_SERVER_DAILY_LIMIT` (по умолчанию оба
   15), при остатке вставить строку резервирования. Иначе `429` со `scope: "user"` или
   `"server"`.
3. Вызов proverkacheka (`POST https://proverkacheka.com/api/v1/check/get`, форма
   `token` + `qrraw`), таймаут 30 с, один повтор при обрыве связи.
4. Разбор ответа по образцу `parseReceipt` (копейки → рубли). Найденный чек кэшируется на 24 ч,
   «не найден» — на 30 мин. Сбой провайдера не кэшируется, строка квоты остаётся.
5. В логи не пишутся QR-строки, позиции и суммы.

Общая квота сервера нужна потому, что лимит провайдера считается на токен, а токен один
на всех пользователей.

## 4. Use Cases

| UC | Актор | Что делает | Результат |
|---|---|---|---|
| UC-1 | Клиент | `POST /api/collections/users/auth-with-password` | токен + запись пользователя |
| UC-2 | Клиент | `POST /api/collections/users/auth-refresh`, когда до конца токена меньше половины срока | новый токен; на `401` — экран входа |
| UC-3 | Клиент | pull и push по таблицам (§3.3) | видит только свои строки, пишет только от своего имени |
| UC-4 | Клиент | `/v2/receipts/check` | чек, `404` или `429` |
| UC-5 | Сервер (cron) | курсы ЦБ в `tb_exchangerate` дважды в сутки | при сбое ЦБ остаются прежние значения |
| UC-6 | Владелец | создаёт аккаунт в админке | пользователь может войти |
| UC-7 | Владелец | бэкап и восстановление | ежесуточный zip в S3, восстановление из админки |
| UC-8 | Клиент | `POST /api/collections/users/records` с email, паролем и подтверждением | аккаунт (`verified = false`), затем автоматический вход |
| UC-9 | Клиент | `GET /api/collections/users_subscriptions/records?perPage=1` | запись подписки; пустой `items` — `free` |
| UC-10 | Клиент | `GET /v2/receipts/quota` | лимит, использовано и `resets_at` без вызова провайдера |

## 5. Настройка сервера: пошаговая инструкция

Инструкция рассчитана на Ubuntu 24.04 и VPS от 1 vCPU / 1 ГБ RAM. В примерах домен —
`api.example.ru`, его нужно заменить на свой. Команды выполняются по SSH от root или
через `sudo`.

### Шаг 0. Подготовка (вне сервера)

1. **VPS.** Ubuntu 24.04, публичный IPv4, диск от 10 ГБ. Для себя и семьи подходит
   любой провайдер, для посторонних пользователей — VPS в РФ (§7, 152-ФЗ).
2. **Домен.** Создай у регистратора A-запись `api.example.ru → <IP VPS>`. Проверь с
   домашнего компьютера: `nslookup api.example.ru` должен вернуть IP сервера. Пока DNS не
   обновился, TLS-сертификат не выпустится.
3. **S3-бакет под бэкапы — у другого провайдера**, не там, где VPS (Yandex Object Storage,
   Selectel, VK Cloud и т. п.). Отдельный бакет только под бэкапы и отдельный ключ доступа
   с правами только на этот бакет. Запиши: endpoint, region, bucket, access key, secret.
4. **Токен proverkacheka** — из личного кабинета провайдера.
5. **SSH-ключ.** Вход на сервер по ключу, не по паролю.
6. **Страховка данных procoins.ru.** Один раз выгрузи свои данные в файл: запрос
   `user.login` с датами `2000-01-01 12:12:12` во всех `*_data_up` возвращает все таблицы.
   Сохрани ответ в файл у себя (не в репозиторий). По нему позже делается перенос (Phase 3),
   даже если procoins.ru к тому времени закроется.

### Шаг 1. Базовая настройка VPS

1. Обновить систему и поставить нужные утилиты:

   ```bash
   apt update && apt upgrade -y
   apt install -y unzip curl ufw
   timedatectl set-timezone Europe/Moscow
   ```

   Часовой пояс нужен только для удобного чтения логов: PocketBase хранит время в UTC,
   а cron-выражения в нём тоже считаются по UTC.

2. Файрвол — открыть только SSH, 80 и 443:

   ```bash
   ufw allow OpenSSH
   ufw allow 80/tcp
   ufw allow 443/tcp
   ufw enable
   ```

   Порт 80 нужен Let's Encrypt для выпуска сертификата и редиректа на HTTPS.

3. Отключить вход по паролю для SSH (после того как вход по ключу проверен): в
   `/etc/ssh/sshd_config` выставить `PasswordAuthentication no`, затем
   `systemctl restart ssh`.

4. Создать системного пользователя без shell, от которого будет работать сервер:

   ```bash
   useradd --system --home /opt/procoins --shell /usr/sbin/nologin procoins
   mkdir -p /opt/procoins
   ```

### Шаг 2. PocketBase

1. **Скачать бинарь.** Открой <https://github.com/pocketbase/pocketbase/releases>, выбери
   последнюю стабильную версию (не ниже 0.23 — под неё написаны миграции и хуки) и
   зафиксируй её номер. Дальше версия меняется только отдельной задачей с чтением
   changelog: до 1.0 PocketBase ломает обратную совместимость.

   ```bash
   cd /opt/procoins
   PB_VERSION=0.XX.Y          # подставить выбранную версию
   curl -LO https://github.com/pocketbase/pocketbase/releases/download/v${PB_VERSION}/pocketbase_${PB_VERSION}_linux_amd64.zip
   unzip pocketbase_${PB_VERSION}_linux_amd64.zip pocketbase
   rm pocketbase_${PB_VERSION}_linux_amd64.zip
   mkdir -p pb_data pb_migrations pb_hooks
   ./pocketbase --version
   ```

   Для ARM-сервера — архив `linux_arm64`.

2. **Миграция коллекций.** Создать файл `/opt/procoins/pb_migrations/1763000000_procoins_schema.js`.
   PocketBase применяет его сам при запуске.

   ```js
   /// <reference path="../pb_data/types.d.ts" />

   const OWN = '@request.auth.id != "" && owner = @request.auth.id'
   const CREATE = '@request.auth.id != "" && @request.body.owner = @request.auth.id'
   const UPDATE = OWN + ' && (@request.body.owner:isset = false || @request.body.owner = @request.auth.id)'

   const text = (name) => ({ type: "text", name })
   const num = (name) => ({ type: "number", name })

   const TABLES = {
     tb_transaction: [
       text("TYPE"), text("CATEGORY"), text("FROMCATEGORY"), text("SUBCATEGORY"),
       num("VALUE"), num("VALUE_CURRENCY"), text("CURRENCY"), text("DESCRIPTION"),
       num("STATUS"), num("PERIOD"), text("ITERATION"), text("IMAGE_URI"),
       text("DATA"), text("TIME"), text("DATA2"), text("CHILD"), text("ID_SPLIT"),
     ],
     tb_category: [
       text("TYPE"), text("ICON"), num("VALUE"), text("CURRENCY"), num("STATUS"),
       text("NAME"), text("COLOR"), text("COLOR_FALSE"), text("PHONE"), num("POSITION"),
       num("SHOW_IN_REPORT"), text("SUBTYPE"), num("VALUE_LIMIT"), text("MULTICURRENCY"),
     ],
     tb_subcategory: [text("NAME"), num("STATUS"), text("CATEGORY_ID"), num("POSITION")],
     tb_budget: [text("ID_CATEGORY"), num("VALUE"), text("DATE"), num("STATUS")],
     tb_tags: [text("NAME"), num("STATUS")],
     tb_tags_link: [text("ID_OPERATION"), text("ID_TAG"), num("STATUS")],
   }

   const EXTRA_INDEXES = {
     tb_transaction: ["CREATE INDEX idx_tb_transaction_owner_data ON tb_transaction (owner, DATA)"],
     tb_tags_link: ["CREATE INDEX idx_tb_tags_link_owner_op ON tb_tags_link (owner, ID_OPERATION)"],
   }

   const autodates = [
     { type: "autodate", name: "created", onCreate: true, onUpdate: false },
     { type: "autodate", name: "updated", onCreate: true, onUpdate: true },
   ]

   migrate((app) => {
     const users = app.findCollectionByNameOrId("users")

     for (const [name, fields] of Object.entries(TABLES)) {
       app.save(new Collection({
         type: "base",
         name,
         listRule: OWN,
         viewRule: OWN,
         createRule: CREATE,
         updateRule: UPDATE,
         deleteRule: null,
         fields: [
           { type: "relation", name: "owner", required: true, collectionId: users.id,
             maxSelect: 1, cascadeDelete: true },
           { type: "text", name: "client_id", required: true, max: 64 },
           ...fields,
           ...autodates,
         ],
         indexes: [
           `CREATE UNIQUE INDEX idx_${name}_owner_cid ON ${name} (owner, client_id)`,
           `CREATE INDEX idx_${name}_owner_updated ON ${name} (owner, updated, id)`,
           ...(EXTRA_INDEXES[name] || []),
         ],
       }))
     }

     app.save(new Collection({
       type: "base",
       name: "tb_exchangerate",
       listRule: "",
       viewRule: "",
       createRule: null,
       updateRule: null,
       deleteRule: null,
       fields: [
         { type: "text", name: "NAME", required: true, max: 3 },
         num("VALUE"),
         ...autodates,
       ],
       indexes: ["CREATE UNIQUE INDEX idx_tb_exchangerate_name ON tb_exchangerate (NAME)"],
     }))

     app.save(new Collection({
       type: "base",
       name: "tb_receipt_check",
       listRule: null,
       viewRule: null,
       createRule: null,
       updateRule: null,
       deleteRule: null,
       fields: [
         { type: "relation", name: "owner", required: true, collectionId: users.id,
           maxSelect: 1, cascadeDelete: true },
         text("qr_hash"),
         text("day"),
         text("outcome"),
         { type: "json", name: "receipt_json" },
         { type: "date", name: "expires_at" },
         ...autodates,
       ],
       indexes: [
         "CREATE INDEX idx_tb_receipt_check_cache ON tb_receipt_check (owner, qr_hash, expires_at)",
         "CREATE INDEX idx_tb_receipt_check_user_day ON tb_receipt_check (owner, day)",
         "CREATE INDEX idx_tb_receipt_check_day ON tb_receipt_check (day)",
       ],
     }))

     users.fields.add(new JSONField({ name: "settings" }))
     users.createRule = ""
     users.listRule = "id = @request.auth.id"
     users.viewRule = "id = @request.auth.id"
     users.updateRule = "id = @request.auth.id"
     users.deleteRule = null
     app.save(users)
   }, (app) => {
     for (const name of [...Object.keys(TABLES), "tb_exchangerate", "tb_receipt_check"]) {
       app.delete(app.findCollectionByNameOrId(name))
     }
     const users = app.findCollectionByNameOrId("users")
     users.fields.removeByName("settings")
     app.save(users)
   })
   ```

3. **Хук курсов ЦБ.** Создать `/opt/procoins/pb_hooks/rates.pb.js`. Cron в PocketBase
   считается по UTC: `10 3,15 * * *` — это 06:10 и 18:10 по Москве.

   ```js
   /// <reference path="../pb_data/types.d.ts" />

   cronAdd("cbr_rates", "10 3,15 * * *", () => {
     let res
     try {
       res = $http.send({ url: "https://www.cbr.ru/scripts/XML_daily.asp", method: "GET", timeout: 30 })
     } catch (e) {
       console.log("cbr_rates: network error, keeping previous rates")
       return
     }
     if (res.statusCode !== 200) {
       console.log("cbr_rates: status " + res.statusCode + ", keeping previous rates")
       return
     }

     const xml = toString(res.body)
     const rates = { RUB: 1.0 }
     const re = /<Valute[^>]*>([\s\S]*?)<\/Valute>/g
     let m
     while ((m = re.exec(xml)) !== null) {
       const code = (/<CharCode>(\w{3})<\/CharCode>/.exec(m[1]) || [])[1]
       const nominal = parseFloat(((/<Nominal>([\d,.]+)<\/Nominal>/.exec(m[1]) || [])[1] || "").replace(",", "."))
       const value = parseFloat(((/<Value>([\d,.]+)<\/Value>/.exec(m[1]) || [])[1] || "").replace(",", "."))
       if (code && nominal > 0 && value > 0) rates[code] = value / nominal
     }
     if (Object.keys(rates).length < 10) {
       console.log("cbr_rates: unexpected response, keeping previous rates")
       return
     }

     $app.runInTransaction((txApp) => {
       const col = txApp.findCollectionByNameOrId("tb_exchangerate")
       for (const [code, value] of Object.entries(rates)) {
         let rec
         try {
           rec = txApp.findFirstRecordByData("tb_exchangerate", "NAME", code)
         } catch (_) {
           rec = new Record(col)
           rec.set("NAME", code)
         }
         rec.set("VALUE", value)
         txApp.save(rec)
       }
     })
     console.log("cbr_rates: updated " + Object.keys(rates).length + " currencies")
   })
   ```

   Прокси чеков (`pb_hooks/receipts.pb.js`) пишется по логике §3.4 отдельной задачей
   Phase 1. Сервер запускается и без него.

4. **Ключ шифрования настроек.** PocketBase шифрует сохранённые ключи S3 и SMTP, чтобы их
   не было в бэкапе в открытом виде. Сгенерировать ключ ровно из 32 символов:

   ```bash
   openssl rand -hex 16
   ```

   Ключ сохрани ещё и в менеджере паролей: без него восстановленный бэкап не прочитает
   настройки S3 и SMTP.

5. **Файл окружения** `/opt/procoins/procoins.env`:

   ```bash
   PB_ENCRYPTION_KEY=<32 символа из шага 2.4>
   RECEIPT_TOKEN=<токен proverkacheka>
   RECEIPT_USER_DAILY_LIMIT=15
   RECEIPT_SERVER_DAILY_LIMIT=15
   ```

6. **Права.** Всё принадлежит `procoins`, env-файл читает только владелец:

   ```bash
   chown -R procoins:procoins /opt/procoins
   chmod 600 /opt/procoins/procoins.env
   chmod 750 /opt/procoins/pocketbase
   ```

### Шаг 3. systemd-юнит

1. Создать `/etc/systemd/system/procoins.service`:

   ```ini
   [Unit]
   Description=ProCoins server (PocketBase)
   After=network-online.target
   Wants=network-online.target

   [Service]
   Type=simple
   User=procoins
   Group=procoins
   WorkingDirectory=/opt/procoins
   EnvironmentFile=/opt/procoins/procoins.env
   ExecStart=/opt/procoins/pocketbase serve api.example.ru --encryptionEnv=PB_ENCRYPTION_KEY
   Restart=on-failure
   RestartSec=5
   LimitNOFILE=4096

   AmbientCapabilities=CAP_NET_BIND_SERVICE
   CapabilityBoundingSet=CAP_NET_BIND_SERVICE
   NoNewPrivileges=true
   ProtectSystem=strict
   ProtectHome=true
   PrivateTmp=true
   ReadWritePaths=/opt/procoins

   [Install]
   WantedBy=multi-user.target
   ```

   `serve api.example.ru` сам слушает 80 и 443 и выпускает сертификат Let's Encrypt.
   `CAP_NET_BIND_SERVICE` разрешает непривилегированному пользователю занять эти порты.

2. Запустить и проверить:

   ```bash
   systemctl daemon-reload
   systemctl enable --now procoins
   systemctl status procoins
   journalctl -u procoins -f
   ```

   В логе должна быть строка о старте сервера и применении миграции. Проверка с
   домашнего компьютера:

   ```bash
   curl https://api.example.ru/api/health
   ```

   Ответ — `{"message":"API is healthy.", ...}`. Если сертификат не выпускается, проверь
   DNS (шаг 0.2) и что порт 80 открыт (шаг 1.2).

### Шаг 4. Superuser и настройки в админке

1. Создать superuser (администратора сервера):

   ```bash
   sudo -u procoins /opt/procoins/pocketbase superuser upsert you@example.ru '<длинный пароль>' --dir /opt/procoins/pb_data
   ```

2. Открыть админку `https://api.example.ru/_/` и войти этим superuser.

3. **Settings → Application:**
   - Application name — `ProCoins`, Application URL — `https://api.example.ru`;
   - **Rate limiting — включить.** Оставить правила по умолчанию и добавить
     `*:auth` — 5 запросов за 60 с, `/v2/receipts/check` — 10 за 60 с,
     `/v2/receipts/quota` — 60 за 60 с. Это защита от подбора пароля и нагрузки на API
     квоты по IP;
   - **Batch API — включить**, если приложение будет делать push пачкой (§3.3); max requests — 200.

4. **Collections → users → ⚙ (Edit collection) → Options:**
   - Auth with password — включён, identity — `email`;
   - OAuth2 и OTP — выключены;
   - Password min length — 8 (Fields → password → min);
   - Auth token duration — 1209600 (14 дней), приложение продлевает токен через `auth-refresh`;
   - на вкладке API Rules: Create rule — пустой и не заблокирован (регистрация открыта);
     list/view/update/delete — `id = @request.auth.id`.

5. **Проверить правила остальных коллекций.** Открой любую `tb_*` → API Rules: должны
   стоять правила из §3.2. Если там замки (superuser only), миграция не применилась —
   смотри `journalctl -u procoins`.

6. **Settings → Backups:**
   - Auto backups — включить, cron `30 0 * * *` (03:30 МСК), Max kept — 14;
   - Use S3 storage — включить, ввести endpoint, bucket, region, access key, secret из
     шага 0.3; нажать «Test connection»;
   - нажать «Initialize new backup» и убедиться, что архив появился в бакете.

7. **Settings → Mail settings** — по желанию. SMTP нужен только для сброса пароля по почте.
   Без него пароль меняет владелец сервера в админке.

8. **Аккаунты пользователей:** новый пользователь регистрируется сам; `Verified = false`
   вход не блокирует (SMTP не настроен).

### Шаг 5. Проверка изоляции (AC-1…AC-3)

С домашнего компьютера, два тестовых аккаунта A и B:

```bash
# вход A
curl -s -X POST https://api.example.ru/api/collections/users/auth-with-password \
  -H "Content-Type: application/json" \
  -d '{"identity":"a@example.ru","password":"..."}'
# из ответа взять token и record.id

# A создаёт категорию от своего имени — ожидается 200
curl -s -X POST https://api.example.ru/api/collections/tb_category/records \
  -H "Authorization: <TOKEN_A>" -H "Content-Type: application/json" \
  -d '{"owner":"<ID_A>","client_id":"1","NAME":"Карта","TYPE":"purse","STATUS":1}'

# A пытается создать строку от имени B — ожидается 400
curl -s -X POST https://api.example.ru/api/collections/tb_category/records \
  -H "Authorization: <TOKEN_A>" -H "Content-Type: application/json" \
  -d '{"owner":"<ID_B>","client_id":"2","NAME":"Чужая"}'

# B читает категории — ожидается пустой список
curl -s https://api.example.ru/api/collections/tb_category/records -H "Authorization: <TOKEN_B>"

# без токена — пустой список
curl -s https://api.example.ru/api/collections/tb_category/records
```

После проверки тестовые записи удалить в админке.

### Шаг 6. Эксплуатация

- **Обновление PocketBase:** прочитать changelog, скачать новый бинарь рядом,
  `systemctl stop procoins`, заменить `/opt/procoins/pocketbase`, `systemctl start procoins`,
  проверить `/api/health`. Перед обновлением — ручной бэкап из админки.
- **Обновление хуков:** заменить файлы в `pb_hooks/` и сделать `systemctl restart procoins`.
- **Обновление схемы:** новый файл в `pb_migrations/` с большим числом в имени, затем
  restart. Готовые миграции не правятся. Изменения схемы, сделанные в админке, PocketBase
  сам сохраняет файлом в `pb_migrations/`: такой файл нужно забрать в репозиторий.
- **Логи:** `journalctl -u procoins` плюс Logs в админке.
- **Пробное восстановление раз в месяц:** поднять PocketBase на локальной машине, в
  Settings → Backups восстановить последний архив из S3, сверить число записей в
  `tb_transaction`. RPO — 24 ч, RTO — около часа (новый VPS, шаги 1–3, restore).
- **Всё состояние сервера** — каталог `/opt/procoins/pb_data`. Плюс в репозитории сервера
  лежат `pb_migrations/`, `pb_hooks/` и этот юнит. Env-файл в репозиторий не кладётся.

## 6. Изменения в приложении (Phase 2)

1. Адрес сервера — из `local.properties` через `BuildConfig.GOPINKMONEY_URL` (ключ
   `gopinkmoney.url`); в коде адрес не хардкодится, `local.properties` не коммитится.
2. Вход и регистрация — стандартный PocketBase (`users`): `POST /api/collections/users/records`
   с email, паролем (минимум 8 символов), подтверждением и необязательным именем, затем
   `auth-with-password`. Токен — JWT на 14 суток, срок берётся из `exp`. Продление —
   `auth-refresh`, когда до конца меньше половины срока (7 суток): проверка идёт при
   запуске и возврате в foreground, `refresh` single-flight. Истёкший токен очищает сессию
   без запроса; на `401` — `SessionExpired`, сессия очищается, показывается экран входа.
   В DataStore `gopinkmoney_session` хранятся только `user_id`, `email`, `token`;
   `ssid`/`sspc` и легаси-вход удалены, старые сессии не переносятся. Выход забывает токен,
   локальные данные и PIN.
3. Экран входа — общая форма с инвестициями, по центру; кнопка Google, подзаголовки и
   поясняющие тексты убраны. Добавлен дочерний экран регистрации (`AppRoutes.REGISTER`) с
   ошибками под полями во время ввода. Видимые строки — `strings.xml`, размеры — `dimens.xml`.
   После успешного входа или регистрации сразу открывается создание кода с кнопкой
   «Пропустить» сверху справа; отказ возвращает в приложение и не меняет прежний код.
   Отпечаток по-прежнему предлагается после ввода кода.
4. Подписка: после входа/регистрации клиент читает
   `GET /api/collections/users_subscriptions/records?perPage=1` с токеном; пустой `items` — `free`,
   сетевая ошибка оставляет уровень неизвестным и не валит вход. Клиент не пишет в
   `users_subscriptions`; в UI уровень пока не показывается.
5. Легаси-синхронизация таблиц кошелька на PocketBase не переносится: операции, бюджеты и
   метки остаются в Room, `ProCoinsApi` / `Protocol` / `SyncRepositoryImpl` сохранены до
   отдельной задачи Phase 2. Счета, статьи и инвестиции синхронизирует единый `SyncAllUseCase`,
   он запускается только по кнопке в настройках и при входе в приложение (первый запуск и
   каждый возврат из фона). Фоновой автосинхронизации нет: WorkManager и его настройка удалены.
6. Новый слой синхронизации вместо `Protocol.kt` (§3.3) — следующая задача Phase 2:
   маппер переводит `ID ↔ client_id` и `DATA_UP ↔ updated`, `owner` подставляет из сессии,
   курсор `(updated, id)` хранится отдельно по каждой таблице. Счета, статьи и справочник иконок
   уже переведены: `AccountSyncRepositoryImpl` тянет `tb_icon`/`tb_account`, создаёт новые счета
   POST с `client_id`, отправляет PATCH изменённых с `version + 1` и один раз переносит старые
   локальные счета из `categories` в `tb_account` с перепривязкой ссылок в операциях.
   `CategorySyncRepositoryImpl` создаёт статьи локально и отправляет их в `tb_category` при
   синхронизации. `InvestmentRepository` сохраняет операции локально, а при синхронизации
   отправляет грязные и забирает изменения по курсору.
7. `ProverkaChekaReceiptSource` заменяется на `ProxyReceiptSource`, токен провайдера
   убирается из APK (BRD-06 §9.3). Остаток квоты в настройках берётся из ответа
   `GET /v2/receipts/quota`.
8. Курсы: `GET /api/collections/tb_exchangerate/records?perPage=200` вместо `currency.json`
   (уже используется инвестициями).

## 7. NFR

- **Производительность:** PocketBase в покое занимает < 50 МБ RAM; pull 10 000 операций
  постранично по 500 — p95 < 300 мс на страницу при 1 vCPU.
- **Безопасность:** HTTPS через встроенный Let's Encrypt; пароли — bcrypt PocketBase,
  минимум 8 символов; регистрация открыта через пустое `createRule`, подтверждение email
  пока не требуется (SMTP не настроен); изоляция — правила коллекций (§3.2); rate limit
  на вход по IP; ключи S3/SMTP зашифрованы `PB_ENCRYPTION_KEY`; env-файл с правами 600.
- **Приватность:** в логи хуков не пишутся пароли, email, токены, QR-строки, суммы.
- **Надёжность:** cron курсов не стирает прежние значения при ошибке ЦБ; бэкап вне VPS,
  ежемесячная проверка восстановления.
- **Масштаб:** до ~50 пользователей на SQLite.
- **Персональные данные:** для себя и семьи 152-ФЗ не применяется. До подключения
  посторонних людей — VPS и бэкап в РФ, уведомление РКН, политика обработки данных.

## 8. Acceptance Criteria

1. **Given** пользователи A и B, **When** B запрашивает список `tb_category`, **Then** строк A
   в ответе нет.
2. **Given** токен A, **When** create с `owner = B`, **Then** `400`, запись не создана.
3. **Given** запрос без токена, **When** список любой `tb_*` или `tb_receipt_check`, **Then**
   данных нет.
4. **Given** 1200 строк `tb_transaction` с одинаковым `updated`, **When** pull страницами
   по 500 с курсором `(updated, id)`, **Then** получено ровно 1200 строк без повторов.
5. **Given** строка помечена `STATUS = 0` на устройстве 1, **When** устройство 2 делает pull,
   **Then** строка пришла с `STATUS = 0`.
6. **Given** найденный чек, **When** тот же QR повторно в течение 24 ч, **Then** провайдер не
   вызывается, квота не тратится.
7. **Given** «не найден», **When** тот же QR через 30 мин, **Then** провайдер вызывается снова.
8. **Given** `RECEIPT_SERVER_DAILY_LIMIT = 15`, A сделал 10 проверок, B — 5, **When**
   следующая проверка, **Then** `429` со `scope: "server"`.
9. **Given** две параллельные проверки при остатке 1, **When** обе обработаны, **Then**
   провайдер вызван один раз, вторая получила `429`.
10. **Given** ЦБ недоступен, **When** сработал cron, **Then** `tb_exchangerate` не изменилась.
11. **Given** ежесуточный бэкап, **When** восстановление на чистом PocketBase, **Then**
    число строк совпадает.
12. **Given** анонимный `POST /api/collections/users/records` с валидным email и паролем
    не короче 8 символов, **When** выполнен, **Then** `200`, запись создана с `verified = false`
    и вход `auth-with-password` проходит.
13. **Given** новый пользователь, **When** приложение читает его `users_subscriptions`, **Then**
    `items` пуст, а уровень считается `free`.
14. **Given** действующий токен и остаток меньше 7 суток, **When** приложение выходит
    в foreground, **Then** вызывается `auth-refresh` и сохраняется новый токен.
15. **Given** валидная сессия `users`, **When** запрошен `GET /v2/receipts/quota`, **Then**
    `200` с `limit`, `used` и `resets_at`; **Given** нет или истёк токен, **Then** `401
    unauthorized`; **Given** неверная конфигурация, **Then** `503 provider_not_configured`;
    провайдер не вызывается, строки `tb_receipt_check` не создаются, `used` не меняется.

## 9. Test Matrix

| # | Тест | Что проверяет | AC |
|---|---|---|---|
| S1 | ручной скрипт `curl` (§5, шаг 5) | изоляция, открытая регистрация | 1–3, 12 |
| S2 | `SyncCursorTest` (приложение) | курсор `(updated, id)`, страницы, мягкое удаление | 4, 5 |
| S3 | `PocketBaseMappersTest` (приложение) | `ID ↔ client_id`, `DATA_UP ↔ updated`, round-trip полей | — |
| S4 | `ProxyReceiptSourceTest` (приложение) | ответы 200 / 404 / 429 / 401 | 6–9 |
| S5 | ручная проверка хука чеков на сервере | кэш, квоты, гонка | 6–9 |
| S6 | ручной запуск cron курсов с выключенной сетью | прежние значения сохраняются | 10 |
| S7 | ежемесячное пробное восстановление | бэкап рабочий | 11 |
| S8 | `AuthRepositoryTest` (приложение) | вход, регистрация, refresh single-flight, 401, подписка, выход, сигнал UI о новом входе | 12–14 |
| S9 | `SessionTest` (приложение) | срок токена из `exp`, порог 7 суток, правила регистрации | 13, 14 |
| S10 | `GopinkMoneyApiTest`, `PocketBaseJsonTest` (приложение) | register/users_subscriptions, коды ошибок PocketBase | 12, 13 |
| S11 | `RegisterViewModelTest`, `RegisterScreenTest` (приложение) | валидация под полями, поля экрана и переход | — |
| S12 | `ProxyReceiptQuotaSourceTest` (приложение) и ручная проверка хука | `GET /v2/receipts/quota`: 200, 401, 503, разбор `quota`; провайдер и `tb_receipt_check` не задействованы | 15 |

## 10. Допущения и риски

| # | Риск | Смягчение |
|---|---|---|
| 1 | PocketBase до 1.0 ломает совместимость между версиями | версия фиксируется, обновление — отдельной задачей с changelog и бэкапом |
| 2 | Токен PocketBase нельзя отозвать точечно, выход с одного устройства не гасит токен | «выйти везде» — смена пароля в админке; срок токена 14 дней |
| 3 | Защита от подбора только по IP, без растущей паузы по `(email, IP)` | открытая регистрация закрыта rate limit и минимальной длиной пароля; при необходимости — подтверждение email или хук позже |
| 4 | «Последняя запись побеждает»: долго офлайн-устройство может затереть свежую правку | семейный масштаб; проверку версии можно добавить хуком `onRecordUpdateRequest` |
| 5 | Лимит провайдера чеков — один на всех | общая квота сервера с понятным `429`; при росте — платный тариф |
| 6 | Перенос данных отложен | выгрузка-страховка (шаг 0.6), скрипт переноса — Phase 3 |
| 7 | Один VPS — единственная точка отказа | бэкап в S3 у другого провайдера, RTO около часа |
| 8 | Потеря `PB_ENCRYPTION_KEY` | ключ хранится в менеджере паролей отдельно от сервера |
