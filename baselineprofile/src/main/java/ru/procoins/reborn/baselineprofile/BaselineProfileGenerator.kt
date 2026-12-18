package ru.procoins.reborn.baselineprofile

import androidx.benchmark.macro.junit4.BaselineProfileRule
import org.junit.Rule
import org.junit.Test

/**
 * Baseline-профиль для первого запуска: оболочка приложения и главный экран быстрого ввода.
 * Профиль — это правила для ART: указанные методы компилируются AOT при установке, поэтому
 * первый запуск не идёт через интерпретатор (ускорение ~30 % по документации Android).
 */
class BaselineProfileGenerator {

    @get:Rule
    val rule = BaselineProfileRule()

    @Test
    fun startup() = rule.collect(
        packageName = TARGET_PACKAGE,
        includeInStartupProfile = true,
    ) {
        startActivityAndWait()
        device.waitForIdle()
    }

    private companion object {
        const val TARGET_PACKAGE = "ru.procoins.reborn"
    }
}
