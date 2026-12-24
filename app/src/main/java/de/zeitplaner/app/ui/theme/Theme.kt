package de.zeitplaner.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

private val LightColorScheme = lightColorScheme(
    primary = TealPrimary,
    onPrimary = androidx.compose.ui.graphics.Color.White,
    primaryContainer = TealPastel,
    onPrimaryContainer = TealDeep,
    secondary = GreenPrimary,
    onSecondary = androidx.compose.ui.graphics.Color.White,
    secondaryContainer = GreenPastel,
    onSecondaryContainer = androidx.compose.ui.graphics.Color(0xFF0B2B1B),
    tertiary = androidx.compose.ui.graphics.Color(0xFF00677A),
    onTertiary = androidx.compose.ui.graphics.Color.White,
    tertiaryContainer = androidx.compose.ui.graphics.Color(0xFFC4E8F2),
    onTertiaryContainer = androidx.compose.ui.graphics.Color(0xFF00323D),
    background = BackgroundLight,
    onBackground = TextPrimary,
    surface = SurfaceLight,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceVariantLight,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = androidx.compose.ui.graphics.Color.White,
    surfaceContainerLow = androidx.compose.ui.graphics.Color(0xFFF7FCFA),
    surfaceContainer = androidx.compose.ui.graphics.Color(0xFFEFF8F5),
    surfaceContainerHigh = androidx.compose.ui.graphics.Color(0xFFE8F4F0),
    surfaceContainerHighest = androidx.compose.ui.graphics.Color(0xFFE1EFEA),
    outline = OutlineLight,
    outlineVariant = OutlineVariantLight,
    error = ErrorRed,
    onError = androidx.compose.ui.graphics.Color.White,
    errorContainer = ErrorContainerLight,
    onErrorContainer = OnErrorContainerLight,
    scrim = androidx.compose.ui.graphics.Color(0xFF00110D),
)

private val DarkColorScheme = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = DarkOnPrimary,
    primaryContainer = DarkPrimaryContainer,
    onPrimaryContainer = DarkOnPrimaryContainer,
    secondary = DarkSecondary,
    onSecondary = DarkOnSecondary,
    secondaryContainer = DarkSecondaryContainer,
    onSecondaryContainer = DarkOnSecondaryContainer,
    tertiary = DarkTertiary,
    onTertiary = DarkOnTertiary,
    tertiaryContainer = DarkTertiaryContainer,
    onTertiaryContainer = DarkOnTertiaryContainer,
    background = DarkBackground,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    surfaceContainerLowest = androidx.compose.ui.graphics.Color(0xFF05130F),
    surfaceContainerLow = androidx.compose.ui.graphics.Color(0xFF0D2620),
    surfaceContainer = androidx.compose.ui.graphics.Color(0xFF122E27),
    surfaceContainerHigh = androidx.compose.ui.graphics.Color(0xFF18372F),
    surfaceContainerHighest = androidx.compose.ui.graphics.Color(0xFF1F4037),
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant,
    error = DarkError,
    onError = DarkOnError,
    errorContainer = DarkErrorContainer,
    onErrorContainer = DarkOnErrorContainer,
    scrim = androidx.compose.ui.graphics.Color.Black,
)

@Composable
fun ZeitPlanerTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme,
        typography = ZeitTypography,
        shapes = ZeitShapes,
        content = content,
    )
}
