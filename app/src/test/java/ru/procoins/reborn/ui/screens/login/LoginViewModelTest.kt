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
import ru.procoins.reborn.ui.FakeAuthRepository
import ru.procoins.reborn.ui.model.UiText

/** Вход: поля, сохранение почты в SavedStateHandle, проверка пустых значений, ошибки и эффект. */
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
        val auth = FakeAuthRepository()
        val viewModel = viewModel(auth = auth)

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
        assertEquals(0, auth.logins)
        assertEquals(0, auth.subscriptions)
        assertFalse(viewModel.uiState.value.loading)
    }

    @Test
    fun `успешный вход очищает пароль, читает подписку и отправляет LoggedIn`() =
        runTest(dispatcher) {
            val auth = FakeAuthRepository()
            val viewModel = viewModel(auth = auth)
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
            assertEquals(1, auth.logins)
            assertEquals(1, auth.subscriptions)
            assertEquals("user@example.com", auth.lastEmail)
            assertEquals("secret", auth.lastPassword)
            assertEquals(LoginUiEffect.LoggedIn, effect.await())
        }

    @Test
    fun `ошибка входа показывает текст ошибки и оставляет пароль`() = runTest(dispatcher) {
        val auth = FakeAuthRepository(loginResult = ApiResult.Failure(AppError.Network))
        val viewModel = viewModel(auth = auth)
        viewModel.handleEvent(LoginUiEvent.EmailChanged("user@example.com"))
        viewModel.handleEvent(LoginUiEvent.PasswordChanged("secret"))

        viewModel.handleEvent(LoginUiEvent.Submit)
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.loading)
        assertEquals("secret", viewModel.uiState.value.password)
        assertEquals(UiText.Res(R.string.error_network), viewModel.uiState.value.error)
        assertEquals(1, auth.logins)
        assertEquals(0, auth.subscriptions)
    }

    @Test
    fun `ошибка чтения подписки не валит успешный вход`() = runTest(dispatcher) {
        val auth = FakeAuthRepository(subscriptionResult = ApiResult.Failure(AppError.Network))
        val viewModel = viewModel(auth = auth)
        viewModel.handleEvent(LoginUiEvent.EmailChanged("user@example.com"))
        viewModel.handleEvent(LoginUiEvent.PasswordChanged("secret"))

        viewModel.handleEvent(LoginUiEvent.Submit)
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.loading)
        assertNull(viewModel.uiState.value.error)
        assertEquals("", viewModel.uiState.value.password)
    }

    @Test
    fun `повторный Submit во время загрузки не запускает второй вход`() = runTest(dispatcher) {
        val auth = FakeAuthRepository()
        val viewModel = viewModel(auth = auth)
        viewModel.handleEvent(LoginUiEvent.EmailChanged("user@example.com"))
        viewModel.handleEvent(LoginUiEvent.PasswordChanged("secret"))

        viewModel.handleEvent(LoginUiEvent.Submit)
        viewModel.handleEvent(LoginUiEvent.Submit)
        advanceUntilIdle()

        assertEquals(1, auth.logins)
        assertFalse(viewModel.uiState.value.loading)
    }

    private fun viewModel(
        handle: SavedStateHandle = SavedStateHandle(),
        auth: FakeAuthRepository = FakeAuthRepository(),
    ): LoginViewModel = LoginViewModel(savedStateHandle = handle, login = LoginUseCase(auth))
}
