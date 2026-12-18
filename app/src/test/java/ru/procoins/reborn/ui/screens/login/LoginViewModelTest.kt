package ru.procoins.reborn.ui.screens.login

import androidx.lifecycle.SavedStateHandle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import ru.procoins.reborn.R
import ru.procoins.reborn.domain.model.ApiResult
import ru.procoins.reborn.domain.model.AppError
import ru.procoins.reborn.domain.usecase.LoginUseCase
import ru.procoins.reborn.ui.FakeSyncRepository
import ru.procoins.reborn.ui.model.UiText

/** Вход: поля, сохранение почты в SavedStateHandle, проверка пустых значений, ошибки и Google. */
@OptIn(ExperimentalCoroutinesApi::class)
class LoginViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `почта восстанавливается из SavedStateHandle`() = runTest(dispatcher) {
        val handle = SavedStateHandle()
        val first = viewModel(handle)
        first.handleEvent(LoginUiEvent.EmailChanged("user@example.com"))

        val restored = viewModel(handle)

        assertEquals("user@example.com", restored.uiState.value.email)
        assertTrue(restored.uiState.value.canSubmit)
    }

    @Test
    fun `ввод полей и переключатель пароля обновляют состояние`() = runTest(dispatcher) {
        val viewModel = viewModel()

        viewModel.handleEvent(LoginUiEvent.Submit)
        assertEquals(UiText.Res(R.string.login_error_empty), viewModel.uiState.value.error)

        viewModel.handleEvent(LoginUiEvent.EmailChanged("user@example.com"))
        assertNull(viewModel.uiState.value.error)
        assertEquals("user@example.com", viewModel.uiState.value.email)

        viewModel.handleEvent(LoginUiEvent.PasswordChanged("secret"))
        assertEquals("secret", viewModel.uiState.value.password)

        viewModel.handleEvent(LoginUiEvent.PasswordVisibilityToggled)
        assertTrue(viewModel.uiState.value.passwordVisible)
        viewModel.handleEvent(LoginUiEvent.PasswordVisibilityToggled)
        assertFalse(viewModel.uiState.value.passwordVisible)
    }

    @Test
    fun `пустые почта или пароль не запускают вход`() = runTest(dispatcher) {
        val sync = FakeSyncRepository()
        val viewModel = viewModel(sync = sync)

        viewModel.handleEvent(LoginUiEvent.Submit)
        assertEquals(UiText.Res(R.string.login_error_empty), viewModel.uiState.value.error)

        viewModel.handleEvent(LoginUiEvent.EmailChanged("user@example.com"))
        viewModel.handleEvent(LoginUiEvent.Submit)
        assertEquals(UiText.Res(R.string.login_error_empty), viewModel.uiState.value.error)

        viewModel.handleEvent(LoginUiEvent.PasswordChanged("secret"))
        viewModel.handleEvent(LoginUiEvent.EmailChanged("   "))
        viewModel.handleEvent(LoginUiEvent.Submit)
        assertEquals(UiText.Res(R.string.login_error_empty), viewModel.uiState.value.error)

        advanceUntilIdle()
        assertEquals(0, sync.logins)
        assertFalse(viewModel.uiState.value.loading)
    }

    @Test
    fun `успешный вход очищает пароль и отправляет LoggedIn`() = runTest(dispatcher) {
        val sync = FakeSyncRepository()
        val viewModel = viewModel(sync = sync)
        val effect = backgroundScope.async { viewModel.uiEffect.first() }
        runCurrent()
        viewModel.handleEvent(LoginUiEvent.EmailChanged("user@example.com"))
        viewModel.handleEvent(LoginUiEvent.PasswordChanged("secret"))

        viewModel.handleEvent(LoginUiEvent.Submit)

        assertTrue(viewModel.uiState.value.loading)
        assertFalse(viewModel.uiState.value.canSubmit)
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.loading)
        assertEquals("", viewModel.uiState.value.password)
        assertEquals("user@example.com", viewModel.uiState.value.email)
        assertEquals(1, sync.logins)
        assertEquals(LoginUiEffect.LoggedIn, effect.await())
    }

    @Test
    fun `ошибка входа показывает текст ошибки и оставляет пароль`() = runTest(dispatcher) {
        val sync = FakeSyncRepository(loginResult = ApiResult.Failure(AppError.Network))
        val viewModel = viewModel(sync = sync)
        viewModel.handleEvent(LoginUiEvent.EmailChanged("user@example.com"))
        viewModel.handleEvent(LoginUiEvent.PasswordChanged("secret"))

        viewModel.handleEvent(LoginUiEvent.Submit)
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.loading)
        assertEquals("secret", viewModel.uiState.value.password)
        assertEquals(UiText.Res(R.string.error_network), viewModel.uiState.value.error)
        assertEquals(1, sync.logins)
    }

    @Test
    fun `повторный Submit во время загрузки не запускает второй вход`() = runTest(dispatcher) {
        val sync = FakeSyncRepository()
        val viewModel = viewModel(sync = sync)
        viewModel.handleEvent(LoginUiEvent.EmailChanged("user@example.com"))
        viewModel.handleEvent(LoginUiEvent.PasswordChanged("secret"))

        viewModel.handleEvent(LoginUiEvent.Submit)
        viewModel.handleEvent(LoginUiEvent.Submit)
        advanceUntilIdle()

        assertEquals(1, sync.logins)
        assertFalse(viewModel.uiState.value.loading)
    }

    @Test
    fun `пустой список аккаунтов показывает подсказку, непустой открывает диалог`() =
        runTest(dispatcher) {
            val viewModel = viewModel()

            viewModel.handleEvent(LoginUiEvent.GoogleAccountsLoaded(emptyList()))
            assertNull(viewModel.uiState.value.googleAccounts)
            assertEquals(
                UiText.Res(R.string.login_no_accounts),
                viewModel.uiState.value.googleHint,
            )

            viewModel.handleEvent(
                LoginUiEvent.GoogleAccountsLoaded(listOf("user@example.com", "other@example.com")),
            )
            assertEquals(
                listOf("user@example.com", "other@example.com"),
                viewModel.uiState.value.googleAccounts,
            )
            assertNull(viewModel.uiState.value.googleHint)
        }

    @Test
    fun `отмена выбора аккаунта убирает подсказку`() = runTest(dispatcher) {
        val viewModel = viewModel()
        viewModel.handleEvent(LoginUiEvent.GoogleAccountsLoaded(emptyList()))

        viewModel.handleEvent(LoginUiEvent.GoogleAccountPickCancelled)

        assertNull(viewModel.uiState.value.googleHint)
    }

    @Test
    fun `выбранный аккаунт подставляет почту и сохраняет ее в состоянии`() = runTest(dispatcher) {
        val handle = SavedStateHandle()
        val viewModel = viewModel(handle = handle)
        viewModel.handleEvent(LoginUiEvent.Submit)
        viewModel.handleEvent(LoginUiEvent.GoogleAccountsLoaded(listOf("user@example.com")))

        viewModel.handleEvent(LoginUiEvent.GoogleAccountPicked("user@example.com"))

        assertEquals("user@example.com", viewModel.uiState.value.email)
        assertNull(viewModel.uiState.value.googleAccounts)
        assertNull(viewModel.uiState.value.error)
        assertEquals("user@example.com", viewModel(handle).uiState.value.email)
    }

    @Test
    fun `закрытие диалога аккаунтов не трогает выбранную почту`() = runTest(dispatcher) {
        val viewModel = viewModel()
        viewModel.handleEvent(LoginUiEvent.GoogleAccountsLoaded(listOf("user@example.com")))

        viewModel.handleEvent(LoginUiEvent.GoogleAccountsDialogDismissed)

        assertNull(viewModel.uiState.value.googleAccounts)
    }

    private fun viewModel(
        handle: SavedStateHandle = SavedStateHandle(),
        sync: FakeSyncRepository = FakeSyncRepository(),
    ): LoginViewModel = LoginViewModel(savedStateHandle = handle, login = LoginUseCase(sync))
}
