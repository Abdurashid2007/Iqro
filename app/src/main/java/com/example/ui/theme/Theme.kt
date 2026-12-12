package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private val DarkColorScheme = darkColorScheme(
    primary = IqroOrangeDarkPrimary,
    onPrimary = OnIqroOrangeDarkPrimary,
    primaryContainer = IqroOrangeDarkContainer,
    onPrimaryContainer = OnIqroOrangeDarkContainer,
    secondary = GraphiteDarkSecondary,
    onSecondary = OnGraphiteDarkSecondary,
    secondaryContainer = GraphiteDarkContainer,
    onSecondaryContainer = OnGraphiteDarkContainer,
    tertiary = WarmAmberDarkTertiary,
    onTertiary = OnWarmAmberDarkTertiary,
    tertiaryContainer = WarmAmberDarkContainer,
    onTertiaryContainer = OnWarmAmberDarkContainer,
    background = DeepDarkBackground,
    onBackground = LightTextOnDark,
    surface = SurfaceContainerLowDark,
    onSurface = LightTextOnDark,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = MutedTextOnDark,
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant,
    surfaceContainerLowest = SurfaceContainerLowestDark,
    surfaceContainerLow = SurfaceContainerLowDark,
    surfaceContainer = SurfaceContainerDark,
    surfaceContainerHigh = SurfaceContainerHighDark,
    error = ErrorDark
)

private val LightColorScheme = lightColorScheme(
    primary = IqroOrangePrimary,
    onPrimary = OnIqroOrangePrimary,
    primaryContainer = IqroOrangeContainer,
    onPrimaryContainer = OnIqroOrangeContainer,
    secondary = GraphiteSecondary,
    onSecondary = OnGraphiteSecondary,
    secondaryContainer = GraphiteContainer,
    onSecondaryContainer = OnGraphiteContainer,
    tertiary = WarmAmberTertiary,
    onTertiary = OnWarmAmberTertiary,
    tertiaryContainer = WarmAmberContainer,
    onTertiaryContainer = OnWarmAmberContainer,
    background = LightBackground,
    onBackground = LightOnBackground,
    surface = LightSurface,
    onSurface = LightOnBackground,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    outline = LightOutline,
    outlineVariant = LightOutlineVariant,
    surfaceContainerLowest = SurfaceContainerLowestLight,
    surfaceContainerLow = SurfaceContainerLowLight,
    surfaceContainer = SurfaceContainerLight,
    surfaceContainerHigh = SurfaceContainerHighLight,
    error = ErrorLight
)

val IqroShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun IqroTheme(
    darkTheme: Boolean = false,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = IqroTypography,
        shapes = IqroShapes,
        content = content
    )
}
