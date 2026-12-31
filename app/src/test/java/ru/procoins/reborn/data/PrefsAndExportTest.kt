package ru.procoins.reborn.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import java.io.File
import java.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import ru.procoins.reborn.data.export.CsvExporterImpl
import ru.procoins.reborn.data.local.db.AppDatabase
import ru.procoins.reborn.data.prefs.AppLockStore
import ru.procoins.reborn.data.prefs.ReceiptQuotaStore
import ru.procoins.reborn.data.prefs.SessionStore
import ru.procoins.reborn.data.prefs.deleteLegacyDataStore
import ru.procoins.reborn.data.prefs.migrateLegacyDataStore
import ru.procoins.reborn.domain.Fixtures
import ru.procoins.reborn.domain.model.AppLockSettings
import ru.procoins.reborn.domain.model.Dates
import ru.procoins.reborn.domain.model.PinHasher
import ru.procoins.reborn.domain.model.ReceiptQuota
import ru.procoins.reborn.domain.model.ReceiptQuotaDay
import ru.procoins.reborn.domain.model.Session
import ru.procoins.reborn.domain.model.ThemeMode

/** DataStore-хранилища на настоящем файле: сессия, тема, курсы, квота и замок. */
class PrefsStoresTest {

    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun `DataStore переезжает на новое имя, старый файл заменяет новый`() {
        val dir = temp.newFolder("datastore")
        val legacy = File(dir, "procoins_session.preferences_pb").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        File(dir, "gopinkmoney_session.preferences_pb").writeBytes(byteArrayOf(9))

        migrateLegacyDataStore(dir, "procoins_session", "gopinkmoney_session")

        assertFalse(legacy.exists())
        assertArrayEquals(
            byteArrayOf(1, 2, 3),
            File(dir, "gopinkmoney_session.preferences_pb").readBytes(),
        )
        // Без старого файла новый остаётся как есть.
        migrateLegacyDataStore(dir, "procoins_session", "gopinkmoney_session")
        assertArrayEquals(
            byteArrayOf(1, 2, 3),
            File(dir, "gopinkmoney_session.preferences_pb").readBytes(),
        )
    }

    @Test
    fun `старый файл квоты удаляется, новый не трогается`() {
        val dir = temp.newFolder("datastore")
        val legacy = File(dir, "procoins_receipt_quota.preferences_pb").apply { writeBytes(byteArrayOf(1)) }
        val current = File(dir, "gopinkmoney_receipt_quota.preferences_pb").apply { writeBytes(byteArrayOf(2)) }

        deleteLegacyDataStore(dir, "procoins_receipt_quota")

        assertFalse(legacy.exists())
        assertArrayEquals(byteArrayOf(2), current.readBytes())
    }

    @Test
    fun `сессия, тема и курсы сохраняются и очищаются`() = runTest {
        val data = PreferenceDataStoreFactory.create(
            scope = backgroundScope,
            produceFile = { File(temp.root, "session.preferences_pb") },
        )
        val store = SessionStore(data)

        assertNull(store.currentSession())
        assertEquals(ThemeMode.System, store.themeMode.first())
        assertNull(store.lastSyncAt.first())
        assertNull(store.cachedRates())
        assertNull(store.defaultAccountId.first())

        val token = Fixtures.jwt(4_102_444_800L, userId = "u1")
        val session = Session(
            userId = "u1",
            email = "u@example.com",
            token = token,
            expiresAt = 4_102_444_800_000L,
        )
        store.saveSession(session)
        assertEquals(session, store.currentSession())
        assertEquals(session, store.session.first())
        store.markSynced(123L)
        assertEquals(123L, store.lastSyncAt.first())
        store.setThemeMode(ThemeMode.Dark)
        assertEquals(ThemeMode.Dark, store.themeMode.first())
        store.setDefaultAccountId("a2")
        assertEquals("a2", store.defaultAccountId.first())

        store.saveRates(mapOf("usd" to 90.0, "EUR" to 100.0))
        val rates = store.cachedRates()
        assertNotNull(rates)
        assertEquals(90.0, rates!!["USD"]!!, DELTA)
        assertEquals(100.0, rates["EUR"]!!, DELTA)
        assertEquals(2, rates.size)

        store.clearSession()
        assertNull(store.currentSession())
        assertNull(store.lastSyncAt.first())
        assertEquals(ThemeMode.Dark, store.themeMode.first())
        assertNull(store.defaultAccountId.first())

        store.setDefaultAccountId("a2")
        store.setDefaultAccountId("")
        assertNull(store.defaultAccountId.first())

        // Неполная сессия и неизвестное значение темы не ломают чтение.
        store.saveSession(Session("", "e", token, 4_102_444_800_000L))
        assertNull(store.currentSession())
        data.edit { it[stringPreferencesKey("theme_mode")] = "Unknown" }
        assertEquals(ThemeMode.System, store.themeMode.first())

        // Битый кэш курсов отбрасывается, устаревший остаётся доступным офлайн.
        data.edit {
            it[stringPreferencesKey("rates_json")] = "not-json"
            it[longPreferencesKey("rates_at")] = System.currentTimeMillis()
        }
        assertNull(store.cachedRates())
        data.edit {
            it[stringPreferencesKey("rates_json")] = "{\"USD\":90.0}"
            it[longPreferencesKey("rates_at")] = System.currentTimeMillis() - 25 * 60 * 60 * 1000L
        }
        assertEquals(90.0, store.cachedRates()?.get("USD") ?: 0.0, DELTA)
    }

    @Test
    fun `квота чеков хранит ответ сервера и сбрасывается в новые сутки`() = runTest {
        var now = Instant.parse("2026-10-26T12:00:00Z").toEpochMilli()
        val store = ReceiptQuotaStore(
            dataStore = PreferenceDataStoreFactory.create(
                scope = backgroundScope,
                produceFile = { File(temp.root, "quota.preferences_pb") },
            ),
            clock = { now },
        )

        val initial = store.current()
        assertEquals(15, initial.limit)
        assertEquals(0, initial.used)
        assertFalse(initial.exhausted)
        assertEquals(ReceiptQuotaDay.resetsAt(Instant.ofEpochMilli(now)), initial.resetsAt)
        assertEquals(initial, store.observe().first())

        val resetsAt = Instant.parse("2026-10-26T21:00:00Z")
        store.save(
            ReceiptQuota(
                limit = 2,
                used = 1,
                resetsAt = resetsAt,
                checkedAt = Instant.ofEpochMilli(now),
            )
        )
        val saved = store.current()
        assertEquals(2, saved.limit)
        assertEquals(1, saved.used)
        assertEquals(resetsAt, saved.resetsAt)
        assertEquals(Instant.ofEpochMilli(now), saved.checkedAt)
        assertFalse(saved.exhausted)

        store.save(saved.copy(used = 2))
        assertTrue(store.current().exhausted)

        // Следующие сутки по Москве сбрасывают счётчик.
        now = Instant.parse("2026-10-26T21:30:00Z").toEpochMilli()
        val nextDay = store.current()
        assertEquals(0, nextDay.used)
        assertFalse(nextDay.exhausted)
        assertEquals(ReceiptQuotaDay.resetsAt(Instant.ofEpochMilli(now)), nextDay.resetsAt)
    }

    @Test
    fun `замок хранит только хеш кода и проверяет его`() = runTest {
        val store = AppLockStore(
            PreferenceDataStoreFactory.create(
                scope = backgroundScope,
                produceFile = { File(temp.root, "lock.preferences_pb") },
            ),
        )

        assertEquals(AppLockSettings(), store.settings.first())
        assertFalse(store.verify("1234"))

        store.enable("1234", biometricEnabled = true)
        val enabled = store.settings.first()
        assertTrue(enabled.enabled)
        assertTrue(enabled.hasPin)
        assertEquals(4, enabled.pinLength)
        assertEquals(PinHasher.DEFAULT_ITERATIONS, enabled.iterations)
        assertTrue(enabled.biometricEnabled)
        assertTrue(enabled.pinHash.isNotBlank())
        assertTrue(enabled.salt.isNotBlank())
        assertFalse(enabled.pinHash.contains("1234"))
        assertTrue(store.verify("1234"))
        assertFalse(store.verify("0000"))

        store.setBiometricEnabled(false)
        assertFalse(store.settings.first().biometricEnabled)

        store.disable()
        assertEquals(AppLockSettings(), store.settings.first())
        assertFalse(store.verify("1234"))
        store.disable()
    }

    private companion object {
        const val DELTA = 0.0001
    }
}

/** Экспорт CSV поверх in-memory Room и Robolectric-контекста. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CsvExportTest {

    private lateinit var db: AppDatabase
    private lateinit var session: FakeSessionRepository
    private lateinit var exporter: CsvExporterImpl
    private lateinit var context: android.content.Context

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        db = roomDatabase()
        session = FakeSessionRepository()
        exporter = CsvExporterImpl(context, db, session)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `CSV сортирует операции, пересчитывает валюту и экранирует поля`() = runBlocking {
        session.rates = mapOf("USD" to 90.0)
        db.accounts().upsert(listOf(accountEntity(id = "card", name = "Карта")))
        db.categories().upsert(
            listOf(
                categoryEntity(id = "food", name = "Еда"),
                categoryEntity(id = "hidden", name = "Скрытая", status = 0),
            ),
        )
        db.subcategories().upsert(listOf(subcategoryEntity(id = "coffee", name = "Кофе", categoryId = "food")))
        db.transactions().upsert(
            listOf(
                txEntity(
                    id = "income",
                    type = "profit",
                    categoryId = "card",
                    fromCategoryId = "food",
                    value = 100.0,
                    valueCurrency = 100.0,
                    data = "2026-10-10",
                    time = "09:00:00",
                    description = "зарплата",
                ),
                txEntity(
                    id = "expense",
                    type = "purse",
                    categoryId = "food",
                    fromCategoryId = "card",
                    subcategoryId = "coffee",
                    value = 10.0,
                    valueCurrency = 900.0,
                    currency = "USD",
                    data = "2026-10-10",
                    time = "10:00:00",
                    description = "кофе; \"утро\"\nвторая строка",
                ),
                txEntity(
                    id = "transfer",
                    type = "transfer",
                    categoryId = "",
                    fromCategoryId = "card",
                    value = 5.5,
                    valueCurrency = 5.5,
                    currency = "XYZ",
                    data = "2026-10-09",
                    time = "08:00:00",
                    description = "перевод",
                ),
                txEntity(
                    id = "debt",
                    type = "debt_custom",
                    categoryId = "food",
                    fromCategoryId = "card",
                    value = 7.0,
                    valueCurrency = 7.0,
                    data = "2026-10-11",
                    time = "08:00:00",
                ),
                txEntity(
                    id = "other",
                    type = "mystery",
                    categoryId = "hidden",
                    fromCategoryId = "card",
                    value = 1.0,
                    valueCurrency = 1.0,
                    data = "2026-10-12",
                    time = "08:00:00",
                ),
                txEntity(id = "deleted", status = 0, data = "2026-10-08"),
            ),
        )

        val file = File(exporter.export())

        assertEquals(File(context.cacheDir, "exports"), file.parentFile)
        assertEquals("procoins_${Dates.today()}.csv", file.name)
        val text = file.readText()
        assertTrue(text.startsWith("\uFEFFid;date;time;direction;type;status;amount;currency;amount_rub;category;account;subcategory;description\n"))
        val incomeLine = text.lines().first { it.startsWith("income;") }
        assertEquals(
            "income;2026-10-10;09:00:00;income;profit;1;100.00;RUB;100.00;Карта;Еда;;зарплата",
            incomeLine,
        )
        val transferLine = text.lines().first { it.startsWith("transfer;") }
        assertEquals(
            "transfer;2026-10-09;08:00:00;transfer;transfer;1;5.50;XYZ;5.50;;Карта;;перевод",
            transferLine,
        )
        val debtLine = text.lines().first { it.startsWith("debt;") }
        assertEquals(
            "debt;2026-10-11;08:00:00;debt;debt_custom;1;7.00;RUB;7.00;Еда;Карта;;",
            debtLine,
        )
        val otherLine = text.lines().first { it.startsWith("other;") }
        assertEquals(
            "other;2026-10-12;08:00:00;mystery;mystery;1;1.00;RUB;1.00;;Карта;;",
            otherLine,
        )
        val expenseLine = text.substringAfter("expense;").substringBefore("\ndebt;")
        assertTrue(expenseLine.contains(";expense;purse;1;10.00;USD;900.00;Еда;Карта;Кофе;"))
        assertTrue(expenseLine.contains("\"кофе; \"\"утро\"\"\nвторая строка\""))
        assertFalse(text.contains("deleted;"))
        assertFalse(text.contains("Скрытая"))
        val order = listOf("transfer;", "income;", "expense;", "debt;", "other;")
            .map { text.indexOf(it) }
        assertEquals(order.sorted(), order)
    }

    @Test
    fun `пустая база даёт CSV только с заголовком`() = runBlocking {
        val file = File(exporter.export())

        assertEquals(
            "\uFEFFid;date;time;direction;type;status;amount;currency;amount_rub;category;account;subcategory;description\n",
            file.readText(),
        )
    }
}
