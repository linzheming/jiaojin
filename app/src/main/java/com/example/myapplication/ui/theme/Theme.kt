package com.example.myapplication.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DashboardColorScheme = darkColorScheme(
    primary = Mint,
    onPrimary = MintOn,
    primaryContainer = Color(0xFF123B36),
    onPrimaryContainer = MintSoft,
    secondary = Color(0xFF9CC0BB),
    onSecondary = Color(0xFF12211F),
    secondaryContainer = Color(0xFF1A2C2A),
    onSecondaryContainer = Color(0xFFCDE8E2),
    tertiary = Color(0xFFFFB86B),
    onTertiary = Color(0xFF4A2800),
    tertiaryContainer = Color(0xFF3A2A12),
    onTertiaryContainer = Color(0xFFFFDCBE),
    error = Color(0xFFFF8A80),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF4A1717),
    onErrorContainer = Color(0xFFFFDAD6),
    background = InkBackground,
    onBackground = Color(0xFFE9F4F2),
    surface = InkSurface,
    onSurface = Color(0xFFE9F4F2),
    surfaceVariant = InkSurfaceVariant,
    onSurfaceVariant = InkTextSecondary,
    outline = InkOutline,
    outlineVariant = InkOutlineVariant,
    surfaceContainerLowest = Color(0xFF060B0B),
    surfaceContainerLow = Color(0xFF0C1414),
    surfaceContainer = Color(0xFF111C1B),
    surfaceContainerHigh = Color(0xFF182626),
    surfaceContainerHighest = Color(0xFF1F302E),
)

@Composable
fun MyApplicationTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DashboardColorScheme,
        typography = Typography,
        content = content,
    )
}
