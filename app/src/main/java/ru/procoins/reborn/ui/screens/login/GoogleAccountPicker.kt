package ru.procoins.reborn.ui.screens.login

import android.accounts.AccountManager
import android.app.Activity
import android.content.Context
import android.content.Intent
import com.google.android.gms.common.AccountPicker
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability

/**
 * Выбор аккаунта Google для подстановки адреса почты.
 *
 * `AccountManager.getAccountsByType("com.google")` напрямую на Android 13+ отдаёт пустой
 * список: Play services скрывает аккаунты от приложений, не авторизованных через Google
 * Sign-In. Диалог `AccountPicker` из Play services работает в его процессе, видит все
 * аккаунты устройства и возвращает выбранный адрес — без разрешений и без OAuth-клиента.
 */
class GoogleAccountPicker(private val context: Context) {

    fun isAvailable(): Boolean =
        GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(context) ==
            ConnectionResult.SUCCESS

    fun chooseAccountIntent(): Intent = AccountPicker.newChooseAccountIntent(
        AccountPicker.AccountChooserOptions.Builder()
            .setAllowableAccountsTypes(listOf(GOOGLE_ACCOUNT_TYPE))
            .setAlwaysShowAccountPicker(true)
            .build()
    )

    fun emailFrom(resultCode: Int, data: Intent?): String? {
        if (resultCode != Activity.RESULT_OK) return null
        return data?.getStringExtra(AccountManager.KEY_ACCOUNT_NAME)?.takeIf { it.isNotBlank() }
    }

    /** Запасной путь, если Play services нет (эмулятор без GMS, урезанные прошивки). */
    fun visibleAccounts(): List<String> = runCatching {
        AccountManager.get(context).getAccountsByType(GOOGLE_ACCOUNT_TYPE).map { it.name }
    }.getOrDefault(emptyList())

    private companion object {
        const val GOOGLE_ACCOUNT_TYPE = "com.google"
    }
}
