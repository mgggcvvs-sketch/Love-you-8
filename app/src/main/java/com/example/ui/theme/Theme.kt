package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val SaarthiDarkColorScheme = darkColorScheme(
    primary = SaarthiGold,
    onPrimary = OnSaarthiGold,
    primaryContainer = SaarthiGoldContainer,
    onPrimaryContainer = SaarthiGoldBright,
    secondary = SaarthiCyan,
    onSecondary = OnSaarthiCyan,
    secondaryContainer = SaarthiCyanContainer,
    onSecondaryContainer = SaarthiCyan,
    tertiary = SaarthiEmerald,
    background = ObsidianVoid,
    onBackground = CrispWhite,
    surface = ObsidianSurface,
    onSurface = CrispWhite,
    surfaceVariant = ObsidianContainer,
    onSurfaceVariant = MutedSlate,
    surfaceContainerHigh = ObsidianElevated,
    outline = OutlineSubtle,
    error = SaarthiCoral,
    onError = CrispWhite
)

private val SaarthiLightColorScheme = lightColorScheme(
    primary = DeepAmber,
    onPrimary = LightCardSurface,
    primaryContainer = ColorTokens.LightAmberContainer,
    onPrimaryContainer = OnSaarthiGold,
    secondary = DeepCyan,
    onSecondary = LightCardSurface,
    secondaryContainer = ColorTokens.LightCyanContainer,
    onSecondaryContainer = OnSaarthiCyan,
    tertiary = SaarthiEmerald,
    background = WarmIvory,
    onBackground = DeepInk,
    surface = LightCardSurface,
    onSurface = DeepInk,
    surfaceVariant = LightContainer,
    onSurfaceVariant = ColorTokens.LightMutedInk,
    outline = ColorTokens.LightOutline,
    error = SaarthiCoral,
    onError = LightCardSurface
)

private object ColorTokens {
    val LightAmberContainer = androidx.compose.ui.graphics.Color(0xFFFEF3C7)
    val LightCyanContainer = androidx.compose.ui.graphics.Color(0xFFCFFAFE)
    val LightMutedInk = androidx.compose.ui.graphics.Color(0xFF475569)
    val LightOutline = androidx.compose.ui.graphics.Color(0xFFCBD5E1)
}

val SaarthiShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun SaarthiTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) SaarthiDarkColorScheme else SaarthiLightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = SaarthiTypography,
        shapes = SaarthiShapes,
        content = content
    )
}
