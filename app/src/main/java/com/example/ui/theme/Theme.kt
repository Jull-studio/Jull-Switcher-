package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val SessionDarkColorScheme = darkColorScheme(
    primary = NeuAccent,
    onPrimary = NeuOnAccent,
    primaryContainer = NeuAccentContainer,
    onPrimaryContainer = NeuTextPrimary,
    secondary = NeuSuccess,
    onSecondary = NeuOnAccent,
    secondaryContainer = NeuSuccessContainer,
    onSecondaryContainer = NeuTextPrimary,
    tertiary = NeuWarning,
    onTertiary = NeuOnAccent,
    tertiaryContainer = NeuWarningContainer,
    onTertiaryContainer = NeuTextPrimary,
    error = NeuDanger,
    onError = NeuOnAccent,
    errorContainer = NeuDangerContainer,
    onErrorContainer = NeuTextPrimary,
    background = NeuBase,
    onBackground = NeuTextPrimary,
    surface = NeuSurface,
    onSurface = NeuTextPrimary,
    surfaceVariant = NeuSurfaceElevated,
    onSurfaceVariant = NeuTextSecondary,
    surfaceContainerLowest = NeuSurfaceSunken,
    surfaceContainerLow = NeuBase,
    surfaceContainer = NeuSurface,
    surfaceContainerHigh = NeuSurfaceElevated,
    surfaceContainerHighest = NeuHighlight,
    outline = NeuOutline,
    outlineVariant = NeuShadow,
)

private val SessionShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun SessionSwitcherTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = SessionDarkColorScheme,
        typography = AppTypography,
        shapes = SessionShapes,
        content = content,
    )
}
