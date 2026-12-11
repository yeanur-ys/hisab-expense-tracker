package com.hisab.app.ui.theme

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * Accent colors offered in Settings → Accent color.
 * Each has a deeper shade for light mode and a softer one for dark mode.
 */
data class Accent(val name: String, val light: Color, val dark: Color)

val Accents = listOf(
    Accent("Teal", Color(0xFF0F766E), Color(0xFF5EC7B8)),
    Accent("Indigo", Color(0xFF4338CA), Color(0xFFA5B4FC)),
    Accent("Blue", Color(0xFF1D4ED8), Color(0xFF93C5FD)),
    Accent("Green", Color(0xFF15803D), Color(0xFF86EFAC)),
    Accent("Plum", Color(0xFF86198F), Color(0xFFF0ABFC)),
    Accent("Rose", Color(0xFFBE123C), Color(0xFFFDA4AF)),
    Accent("Amber", Color(0xFFB45309), Color(0xFFFCD34D)),
    Accent("Graphite", Color(0xFF334155), Color(0xFFCBD5E1)),
)

/** Neutral surfaces. Change these to restyle the whole app. */
object Neutrals {
    val lightBackground = Color(0xFFF5F6F8)
    val lightCard = Color(0xFFFFFFFF)
    val lightText = Color(0xFF14171C)
    val lightTextMuted = Color(0xFF5F6670)
    val lightBorder = Color(0xFFE4E7EB)
    val lightOutline = Color(0xFFC5CBD3)

    val darkBackground = Color(0xFF0E1014)
    val darkCard = Color(0xFF171A1F)
    val darkText = Color(0xFFE7E9EC)
    val darkTextMuted = Color(0xFF9AA1AB)
    val darkBorder = Color(0xFF252A31)
    val darkOutline = Color(0xFF3B424C)
}

/** Colors with a money meaning. */
data class MoneyColors(
    val income: Color,
    val expense: Color,
    val transfer: Color,
    val warning: Color,
)

val LightMoneyColors = MoneyColors(
    income = Color(0xFF15803D),
    expense = Color(0xFFC0392B),
    transfer = Color(0xFF52606D),
    warning = Color(0xFFD97706),
)

val DarkMoneyColors = MoneyColors(
    income = Color(0xFF4ADE80),
    expense = Color(0xFFF87171),
    transfer = Color(0xFF9AA5B1),
    warning = Color(0xFFFBBF24),
)

val LocalMoneyColors = staticCompositionLocalOf { LightMoneyColors }

/** Colors offered when creating categories and accounts. */
val SwatchColors: List<Int> = listOf(
    0xFFE07A5F, 0xFFE09F3E, 0xFF6A994E, 0xFF2A9D8F,
    0xFF3D85C6, 0xFF577590, 0xFF6D597A, 0xFF9C6ADE,
    0xFFD1495B, 0xFFC06C84, 0xFF00838F, 0xFF8D99AE,
    0xFF0F766E, 0xFF1D4ED8, 0xFFBE185D, 0xFF2E7D32,
).map { it.toInt() }
