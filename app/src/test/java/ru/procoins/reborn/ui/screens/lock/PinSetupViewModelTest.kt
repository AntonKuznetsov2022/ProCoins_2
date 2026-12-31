package ru.procoins.reborn.ui.screens.lock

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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import ru.procoins.reborn.domain.FakeAppLockRepository
import ru.procoins.reborn.domain.model.AppLockSession
import ru.procoins.reborn.domain.repository.BiometricStatus
import ru.procoins.reborn.domain.usecase.CheckBiometricAvailabilityUseCase
import ru.procoins.reborn.domain.usecase.EnableAppLockUseCase
import ru.procoins.reborn.domain.usecase.SetBiometricUseCase

/**
 * Создание кода: 4 цифры → повтор → сохранение → опционально биометрия.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class PinSetupViewModelTest {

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
    fun `начинаем с шага создания`() = runTest(dispatcher) {
        val harness = Harness()

        assertEquals(PinSetupStep.Create, harness.state().step)
        assertEquals("", harness.state().entered)
        assertEquals(4, harness.state().pinLength)
    }

    @Test
    fun `четыре цифры сразу открывают повтор`() = runTest(dispatcher) {
        val harness = Harness()

        harness.digits("1234")

        assertEquals(PinSetupStep.Confirm, harness.state().step)
        assertEquals(4, harness.state().pinLength)
        assertEquals("", harness.state().entered)
    }

    @Test
    fun `три цифры остаются на создании`() = runTest(dispatcher) {
        val harness = Harness()

        harness.digits("123")

        assertEquals(PinSetupStep.Create, harness.state().step)
        assertEquals("123", harness.state().entered)
    }

    @Test
    fun `совпавший повтор сохраняет код и завершает без биометрии`() = runTest(dispatcher) {
        val harness = Harness(biometricAvailable = false)
        val done = backgroundScope.async { harness.viewModel.uiEffect.first() }
        runCurrent()

        harness.digits("4321")
        harness.digits("4321")
        advanceUntilIdle()

        assertTrue(harness.repository.current().hasPin)
        assertEquals(4, harness.repository.current().pinLength)
        assertFalse(harness.repository.current().biometricEnabled)
        assertEquals(PinSetupUiEffect.Done, done.await())
    }

    @Test
    fun `при доступной биометрии после сохранения предлагаем отпечаток`() = runTest(dispatcher) {
        val harness = Harness(biometricAvailable = true)
        val offer = backgroundScope.async { harness.viewModel.uiEffect.first() }
        runCurrent()

        harness.digits("4321")
        harness.digits("4321")
        advanceUntilIdle()

        assertEquals(PinSetupUiEffect.OfferBiometric, offer.await())
        assertTrue(harness.repository.current().hasPin)
    }

    @Test
    fun `успешный отпечаток включает биометрию и закрывает поток`() = runTest(dispatcher) {
        val harness = Harness(biometricAvailable = true)
        val offer = backgroundScope.async { harness.viewModel.uiEffect.first() }
        runCurrent()

        harness.digits("4321")
        harness.digits("4321")
        advanceUntilIdle()
        assertEquals(PinSetupUiEffect.OfferBiometric, offer.await())

        val done = backgroundScope.async { harness.viewModel.uiEffect.first() }
        runCurrent()
        harness.viewModel.handleEvent(PinSetupUiEvent.BiometricSucceeded)
        advanceUntilIdle()

        assertTrue(harness.repository.current().biometricEnabled)
        assertEquals(PinSetupUiEffect.Done, done.await())
    }

    @Test
    fun `пропуск отпечатка оставляет биометрию выключенной`() = runTest(dispatcher) {
        val harness = Harness(biometricAvailable = true)
        val offer = backgroundScope.async { harness.viewModel.uiEffect.first() }
        runCurrent()

        harness.digits("4321")
        harness.digits("4321")
        advanceUntilIdle()
        assertEquals(PinSetupUiEffect.OfferBiometric, offer.await())

        val done = backgroundScope.async { harness.viewModel.uiEffect.first() }
        runCurrent()
        harness.viewModel.handleEvent(PinSetupUiEvent.BiometricSkipped)
        advanceUntilIdle()

        assertFalse(harness.repository.current().biometricEnabled)
        assertEquals(PinSetupUiEffect.Done, done.await())
    }

    @Test
    fun `несовпавший повтор не сохраняет код и очищает ввод`() = runTest(dispatcher) {
        val harness = Harness()

        harness.digits("4321")
        harness.digits("1111")
        advanceUntilIdle()

        assertFalse(harness.repository.current().hasPin)
        assertEquals(PinSetupStep.Confirm, harness.state().step)
        assertEquals("", harness.state().entered)
        assertNotNull(harness.state().error)
    }

    @Test
    fun `после промаха можно повторить тот же код`() = runTest(dispatcher) {
        val harness = Harness()

        harness.digits("4321")
        harness.digits("1111")
        advanceUntilIdle()
        harness.digits("4321")
        advanceUntilIdle()

        assertTrue(harness.repository.current().hasPin)
    }

    @Test
    fun `возврат назад очищает весь ввод и возвращает на первый шаг`() = runTest(dispatcher) {
        val harness = Harness()

        harness.digits("4321")
        harness.viewModel.handleEvent(PinSetupUiEvent.EditCode)

        assertEquals(PinSetupStep.Create, harness.state().step)
        assertEquals("", harness.state().entered)
        assertNull(harness.state().error)
    }

    @Test
    fun `после возврата код вводится заново с четырёх цифр`() = runTest(dispatcher) {
        val harness = Harness()

        harness.digits("4321")
        harness.viewModel.handleEvent(PinSetupUiEvent.EditCode)
        harness.viewModel.handleEvent(PinSetupUiEvent.Digit("9"))

        assertEquals(PinSetupStep.Create, harness.state().step)
        assertEquals("9", harness.state().entered)

        harness.digits("876")
        assertEquals(PinSetupStep.Confirm, harness.state().step)
        assertEquals("", harness.state().entered)
    }

    @Test
    fun `стереть можно до пустого ввода`() = runTest(dispatcher) {
        val harness = Harness()

        harness.digits("12")
        harness.viewModel.handleEvent(PinSetupUiEvent.Backspace)
        harness.viewModel.handleEvent(PinSetupUiEvent.Backspace)
        harness.viewModel.handleEvent(PinSetupUiEvent.Backspace)

        assertEquals("", harness.state().entered)
    }

    private inner class Harness(
        biometricAvailable: Boolean = false,
    ) {
        val session = AppLockSession()
        val repository = FakeAppLockRepository()
        val viewModel = PinSetupViewModel(
            enableAppLock = EnableAppLockUseCase(repository, session),
            setBiometric = SetBiometricUseCase(repository),
            checkBiometricAvailability = CheckBiometricAvailabilityUseCase(
                { if (biometricAvailable) BiometricStatus.Available else BiometricStatus.NoHardware },
                dispatcher,
            ),
        )

        fun state(): PinSetupUiState.Content = viewModel.uiState.value as PinSetupUiState.Content

        fun digits(value: String) {
            value.forEach { viewModel.handleEvent(PinSetupUiEvent.Digit(it.toString())) }
        }
    }
}
