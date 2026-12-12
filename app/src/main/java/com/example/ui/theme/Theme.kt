package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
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
    secondary = PineDarkSecondary,
    onSecondary = OnPineDarkSecondary,
    secondaryContainer = PineDarkContainer,
    onSecondaryContainer = OnPineDarkContainer,
    tertiary = FrostBlueDarkTertiary,
    onTertiary = OnFrostBlueDarkTertiary,
    tertiaryContainer = FrostBlueDarkContainer,
    onTertiaryContainer = OnFrostBlueDarkContainer,
    background = DeepObsidianBackground,
    onBackground = SnowOnDark,
    surface = DeepObsidianBackground,
    onSurface = SnowOnDark,
    surfaceVariant = DeepSlateSurfaceVariant,
    onSurfaceVariant = WarmGrayOnDark,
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
    secondary = PineSecondary,
    onSecondary = OnPineSecondary,
    secondaryContainer = PineContainer,
    onSecondaryContainer = OnPineContainer,
    tertiary = FrostBlueTertiary,
    onTertiary = OnFrostBlueTertiary,
    tertiaryContainer = FrostBlueContainer,
    onTertiaryContainer = OnFrostBlueContainer,
    background = SnowIvoryBackground,
    onBackground = ObsidianOnBackground,
    surface = SnowSurface,
    onSurface = ObsidianOnBackground,
    surfaceVariant = CoolSlateSurfaceVariant,
    onSurfaceVariant = MutedSlateOnSurfaceVariant,
    outline = SoftOutline,
    outlineVariant = SoftOutlineVariant,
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
    darkTheme: Boolean = isSystemInDarkTheme(),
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
