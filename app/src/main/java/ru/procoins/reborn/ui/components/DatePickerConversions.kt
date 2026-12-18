package ru.procoins.reborn.ui.components

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * M3 DatePicker работает с полуночью UTC: день — это номер миллисекунд без времени и пояса.
 * Обе конверсии — один контракт для одиночного и диапазонного календарей.
 */
internal fun LocalDate.toUtcMillis(): Long =
    atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

internal fun Long.toLocalDate(): LocalDate =
    Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()
