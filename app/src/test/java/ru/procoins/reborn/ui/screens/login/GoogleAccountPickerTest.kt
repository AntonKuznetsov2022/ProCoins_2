package ru.procoins.reborn.ui.screens.login

import android.accounts.AccountManager
import android.app.Activity
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Обвязка выбора Google-аккаунта: разбор результата, отсутствие GMS и запасной список. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class GoogleAccountPickerTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val picker = GoogleAccountPicker(context)

    @Test
    fun `emailFrom возвращает выбранный адрес`() {
        val data = Intent().putExtra(AccountManager.KEY_ACCOUNT_NAME, "user@example.com")

        assertEquals("user@example.com", picker.emailFrom(Activity.RESULT_OK, data))
    }

    @Test
    fun `emailFrom не принимает отмену, пустые данные и пустой адрес`() {
        val data = Intent().putExtra(AccountManager.KEY_ACCOUNT_NAME, "user@example.com")

        assertNull(picker.emailFrom(Activity.RESULT_CANCELED, data))
        assertNull(picker.emailFrom(Activity.RESULT_OK, null))
        assertNull(picker.emailFrom(Activity.RESULT_OK, Intent().putExtra(AccountManager.KEY_ACCOUNT_NAME, "  ")))
    }

    @Test
    fun `visibleAccounts без Google-аккаунтов пуст`() {
        assertTrue(picker.visibleAccounts().isEmpty())
    }

    @Test
    fun `chooseAccountIntent собирает диалог выбора Google-аккаунта`() {
        val intent = picker.chooseAccountIntent()

        assertNotNull(intent)
        assertEquals("com.google.android.gms.common.account.CHOOSE_ACCOUNT", intent.action)
    }

    @Test
    fun `без Play Services выбор недоступен`() {
        assertFalse(picker.isAvailable())
    }
}
