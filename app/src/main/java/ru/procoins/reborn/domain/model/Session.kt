package ru.procoins.reborn.domain.model

/** Сессия procoins.ru: uid + ssid/sspc, без которых сервер не принимает запросы. */
data class Session(
    val uid: String,
    val ssid: String,
    val sspc: String,
    val email: String,
)
