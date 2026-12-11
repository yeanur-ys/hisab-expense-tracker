package com.hisab.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver

@Composable
fun HisabTheme(dark: Boolean, accentIndex: Int, content: @Composable () -> Unit) {
    val accent = Accents.getOrElse(accentIndex) { Accents.first() }
    val n = Neutrals

    val scheme = if (dark) {
        val primary = accent.dark
        val container = primary.copy(alpha = 0.16f).compositeOver(n.darkCard)
        darkColorScheme(
            primary = primary,
            onPrimary = Color(0xFF0B0E12),
            primaryContainer = container,
            onPrimaryContainer = primary,
            secondary = primary,
            onSecondary = Color(0xFF0B0E12),
            secondaryContainer = container,
            onSecondaryContainer = primary,
            tertiary = primary,
            background = n.darkBackground,
            onBackground = n.darkText,
            surface = n.darkBackground,
            onSurface = n.darkText,
            surfaceVariant = Color(0xFF1E2228),
            onSurfaceVariant = n.darkTextMuted,
            surfaceTint = Color.Transparent,
            outline = n.darkOutline,
            outlineVariant = n.darkBorder,
            surfaceContainerLowest = n.darkCard,
            surfaceContainerLow = n.darkCard,
            surfaceContainer = Color(0xFF15181D),
            surfaceContainerHigh = Color(0xFF1C2026),
            surfaceContainerHighest = Color(0xFF23272E),
            error = DarkMoneyColors.expense,
            errorContainer = Color(0xFF3B1D1D),
            onErrorContainer = Color(0xFFFECACA),
        )
    } else {
        val primary = accent.light
        val container = primary.copy(alpha = 0.10f).compositeOver(Color.White)
        lightColorScheme(
            primary = primary,
            onPrimary = Color.White,
            primaryContainer = container,
            onPrimaryContainer = primary,
            secondary = primary,
            onSecondary = Color.White,
            secondaryContainer = container,
            onSecondaryContainer = primary,
            tertiary = primary,
            background = n.lightBackground,
            onBackground = n.lightText,
            surface = n.lightBackground,
            onSurface = n.lightText,
            surfaceVariant = Color(0xFFEDEFF2),
            onSurfaceVariant = n.lightTextMuted,
            surfaceTint = Color.Transparent,
            outline = n.lightOutline,
            outlineVariant = n.lightBorder,
            surfaceContainerLowest = n.lightCard,
            surfaceContainerLow = n.lightCard,
            surfaceContainer = n.lightCard,
            surfaceContainerHigh = Color(0xFFF7F8FA),
            surfaceContainerHighest = Color(0xFFEDEFF2),
            error = LightMoneyColors.expense,
            errorContainer = Color(0xFFFDECEA),
            onErrorContainer = Color(0xFF8A1C12),
        )
    }

    CompositionLocalProvider(LocalMoneyColors provides if (dark) DarkMoneyColors else LightMoneyColors) {
        MaterialTheme(colorScheme = scheme, typography = AppTypography, content = content)
    }
}
