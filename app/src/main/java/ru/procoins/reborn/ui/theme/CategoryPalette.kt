package ru.procoins.reborn.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * Fallback palette for a category whose color from the server is empty or unparsable.
 *
 * Server colors are dynamic data — they cannot live in the M3 `colorScheme`, and a screen must not
 * carry a private palette. Keeping the fallback next to the theme is the single place where a raw
 * hex value is allowed (`AGENTS.md` §6).
 */
internal val CategoryFallbackPalette = listOf(
    Color(0xFF4ADE80), Color(0xFF60A5FA), Color(0xFFF472B6), Color(0xFFFBBF24),
    Color(0xFFA78BFA), Color(0xFF22D3EE), Color(0xFFFB923C), Color(0xFF94A3B8),
)
