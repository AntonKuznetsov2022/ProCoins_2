package ru.procoins.reborn.ui.screens.register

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
import ru.procoins.reborn.domain.usecase.RegisterUseCase
import ru.procoins.reborn.ui.FakeAuthRepository
import ru.procoins.reborn.ui.model.UiText

/** Регистрация: живая валидация под полями, отправка, ошибки сервера и SavedStateHandle. */
@OptIn(ExperimentalCoroutinesApi::class)
class RegisterViewModelTest {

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
    fun `ошибки закрываются и появляются во время ввода`() = runTest(dispatcher) {
        val viewModel = viewModel()

        viewModel.handleEvent(RegisterUiEvent.EmailChanged("user@example.com"))
        assertNull(viewModel.uiState.value.emailError)

        viewModel.handleEvent(RegisterUiEvent.PasswordChanged("123"))
        assertEquals(
            UiText.Res(R.string.register_error_password_short),
            viewModel.uiState.value.passwordError,
        )
        viewModel.handleEvent(RegisterUiEvent.PasswordChanged("12345678"))
        assertNull(viewModel.uiState.value.passwordError)

        viewModel.handleEvent(RegisterUiEvent.PasswordConfirmChanged("12345679"))
        assertEquals(
            UiText.Res(R.string.register_error_password_mismatch),
            viewModel.uiState.value.passwordConfirmError,
        )
        viewModel.handleEvent(RegisterUiEvent.PasswordConfirmChanged("12345678"))
        assertNull(viewModel.uiState.value.passwordConfirmError)

        viewModel.handleEvent(RegisterUiEvent.EmailChanged("   "))
        assertEquals(
            UiText.Res(R.string.register_error_email_empty),
            viewModel.uiState.value.emailError,
        )

        viewModel.handleEvent(RegisterUiEvent.PasswordVisibilityToggled)
        viewModel.handleEvent(RegisterUiEvent.PasswordConfirmVisibilityToggled)
        assertTrue(viewModel.uiState.value.passwordVisible)
        assertTrue(viewModel.uiState.value.passwordConfirmVisible)
    }

    @Test
    fun `пустой Submit показывает ошибки под полями и не зовёт сервер`() = runTest(dispatcher) {
        val auth = FakeAuthRepository()
        val viewModel = viewModel(auth = auth)

        viewModel.handleEvent(RegisterUiEvent.Submit)
        advanceUntilIdle()

        assertEquals(UiText.Res(R.string.register_error_email_empty), viewModel.uiState.value.emailError)
        assertEquals(UiText.Res(R.string.register_error_password_short), viewModel.uiState.value.passwordError)
        assertNull(viewModel.uiState.value.passwordConfirmError)
        assertEquals(0, auth.registers)
        assertEquals(0, auth.subscriptions)
    }

    @Test
    fun `Submit с незаполненным повтором показывает несовпадение`() = runTest(dispatcher) {
        val auth = FakeAuthRepository()
        val viewModel = viewModel(auth = auth)
        viewModel.handleEvent(RegisterUiEvent.EmailChanged("user@example.com"))
        viewModel.handleEvent(RegisterUiEvent.PasswordChanged("12345678"))

        viewModel.handleEvent(RegisterUiEvent.Submit)
        advanceUntilIdle()

        assertEquals(
            UiText.Res(R.string.register_error_password_mismatch),
            viewModel.uiState.value.passwordConfirmError,
        )
        assertEquals(0, auth.registers)
    }

    @Test
    fun `успешная регистрация чистит пароли, зовёт сервер и шлёт Registered`() =
        runTest(dispatcher) {
            val auth = FakeAuthRepository()
            val viewModel = viewModel(auth = auth)
            val effect = backgroundScope.async { viewModel.uiEffect.first() }
            runCurrent()
            viewModel.handleEvent(RegisterUiEvent.EmailChanged("  user@example.com "))
            viewModel.handleEvent(RegisterUiEvent.PasswordChanged("secret12"))
            viewModel.handleEvent(RegisterUiEvent.PasswordConfirmChanged("secret12"))
            viewModel.handleEvent(RegisterUiEvent.NameChanged("  Антон "))

            viewModel.handleEvent(RegisterUiEvent.Submit)
            assertTrue(viewModel.uiState.value.loading)
            assertFalse(viewModel.uiState.value.canSubmit)
            advanceUntilIdle()

            assertFalse(viewModel.uiState.value.loading)
            assertEquals("", viewModel.uiState.value.password)
            assertEquals("", viewModel.uiState.value.passwordConfirm)
            assertNull(viewModel.uiState.value.error)
            assertEquals(1, auth.registers)
            assertEquals(1, auth.subscriptions)
            assertEquals("user@example.com", auth.lastEmail)
            assertEquals("secret12", auth.lastPassword)
            assertEquals("secret12", auth.lastPasswordConfirm)
            assertEquals("Антон", auth.lastRegisterName)
            assertEquals(RegisterUiEffect.Registered, effect.await())
        }

    @Test
    fun `ошибка занятого email показывается под email`() = runTest(dispatcher) {
        val auth = FakeAuthRepository(registerResult = ApiResult.Failure(AppError.EmailTaken))
        val viewModel = viewModel(auth = auth)
        fillValid(viewModel)

        viewModel.handleEvent(RegisterUiEvent.Submit)
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.loading)
        assertEquals(
            UiText.Res(R.string.register_error_email_taken),
            viewModel.uiState.value.emailError,
        )
        assertNull(viewModel.uiState.value.error)
        assertEquals(0, auth.subscriptions)
    }

    @Test
    fun `сетевая ошибка регистрации показывается общей строкой`() = runTest(dispatcher) {
        val auth = FakeAuthRepository(registerResult = ApiResult.Failure(AppError.Network))
        val viewModel = viewModel(auth = auth)
        fillValid(viewModel)

        viewModel.handleEvent(RegisterUiEvent.Submit)
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.loading)
        assertEquals(UiText.Res(R.string.error_network), viewModel.uiState.value.error)
        assertNull(viewModel.uiState.value.emailError)
    }

    @Test
    fun `ошибка чтения подписки не валит успешную регистрацию`() = runTest(dispatcher) {
        val auth = FakeAuthRepository(subscriptionResult = ApiResult.Failure(AppError.Network))
        val viewModel = viewModel(auth = auth)
        val effect = backgroundScope.async { viewModel.uiEffect.first() }
        runCurrent()
        fillValid(viewModel)

        viewModel.handleEvent(RegisterUiEvent.Submit)
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.error)
        assertEquals("", viewModel.uiState.value.password)
        assertEquals(RegisterUiEffect.Registered, effect.await())
    }

    @Test
    fun `повторный Submit во время загрузки не запускает вторую регистрацию`() =
        runTest(dispatcher) {
            val auth = FakeAuthRepository()
            val viewModel = viewModel(auth = auth)
            fillValid(viewModel)

            viewModel.handleEvent(RegisterUiEvent.Submit)
            viewModel.handleEvent(RegisterUiEvent.Submit)
            advanceUntilIdle()

            assertEquals(1, auth.registers)
            assertFalse(viewModel.uiState.value.loading)
        }

    @Test
    fun `email и имя восстанавливаются из SavedStateHandle`() = runTest(dispatcher) {
        val handle = SavedStateHandle()
        val first = viewModel(handle = handle)
        first.handleEvent(RegisterUiEvent.EmailChanged("user@example.com"))
        first.handleEvent(RegisterUiEvent.NameChanged("Имя"))

        val restored = viewModel(handle = handle)

        assertEquals("user@example.com", restored.uiState.value.email)
        assertEquals("Имя", restored.uiState.value.name)
    }

    private fun fillValid(viewModel: RegisterViewModel) {
        viewModel.handleEvent(RegisterUiEvent.EmailChanged("user@example.com"))
        viewModel.handleEvent(RegisterUiEvent.PasswordChanged("secret12"))
        viewModel.handleEvent(RegisterUiEvent.PasswordConfirmChanged("secret12"))
    }

    private fun viewModel(
        handle: SavedStateHandle = SavedStateHandle(),
        auth: FakeAuthRepository = FakeAuthRepository(),
    ): RegisterViewModel = RegisterViewModel(handle, RegisterUseCase(auth))
}
