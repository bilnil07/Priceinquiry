package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class TierSemanticColors(
    val price1Container: Color,
    val onPrice1Container: Color,
    val price1Accent: Color,
    val price2Container: Color,
    val onPrice2Container: Color,
    val price2Accent: Color,
    val price3Container: Color,
    val onPrice3Container: Color,
    val price3Accent: Color,
    val cardBorder: Color,
)

private val LightTierColors = TierSemanticColors(
    price1Container = Emerald50,
    onPrice1Container = Emerald700,
    price1Accent = Emerald600,
    price2Container = Indigo50,
    onPrice2Container = Indigo700,
    price2Accent = Indigo600,
    price3Container = Amber50,
    onPrice3Container = Amber700,
    price3Accent = Amber600,
    cardBorder = Slate200,
)

private val DarkTierColors = TierSemanticColors(
    price1Container = Color(0xFF064E3B),
    onPrice1Container = Emerald100,
    price1Accent = Emerald500,
    price2Container = Color(0xFF312E81),
    onPrice2Container = Indigo100,
    price2Accent = Color(0xFF818CF8),
    price3Container = Color(0xFF78350F),
    onPrice3Container = Amber100,
    price3Accent = Color(0xFFFBBF24),
    cardBorder = Slate700,
)

val LocalTierColors = staticCompositionLocalOf { LightTierColors }

private val LightColorScheme = lightColorScheme(
    primary = Emerald600,
    onPrimary = Color.White,
    primaryContainer = Emerald100,
    onPrimaryContainer = Emerald700,
    secondary = Indigo600,
    onSecondary = Color.White,
    secondaryContainer = Indigo100,
    onSecondaryContainer = Indigo700,
    tertiary = Amber600,
    onTertiary = Color.White,
    tertiaryContainer = Amber100,
    onTertiaryContainer = Amber700,
    background = Slate50,
    onBackground = Slate900,
    surface = Color.White,
    onSurface = Slate900,
    surfaceVariant = Slate100,
    onSurfaceVariant = Slate700,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Slate50,
    surfaceContainer = Slate100,
    surfaceContainerHigh = Slate200,
    surfaceContainerHighest = Slate200,
    outline = Slate300,
    outlineVariant = Slate200,
    error = Rose600,
    onError = Color.White,
    errorContainer = Rose100,
    onErrorContainer = Rose900,
)

private val DarkColorScheme = darkColorScheme(
    primary = Emerald500,
    onPrimary = Slate950,
    primaryContainer = Color(0xFF064E3B),
    onPrimaryContainer = Emerald100,
    secondary = Color(0xFF818CF8),
    onSecondary = Slate950,
    secondaryContainer = Color(0xFF312E81),
    onSecondaryContainer = Indigo100,
    tertiary = Color(0xFFFBBF24),
    onTertiary = Slate950,
    tertiaryContainer = Color(0xFF78350F),
    onTertiaryContainer = Amber100,
    background = Slate950,
    onBackground = Slate50,
    surface = Slate900,
    onSurface = Slate50,
    surfaceVariant = Slate800,
    onSurfaceVariant = Slate300,
    surfaceContainerLowest = Slate950,
    surfaceContainerLow = Slate900,
    surfaceContainer = Slate800,
    surfaceContainerHigh = Slate700,
    surfaceContainerHighest = Slate700,
    outline = Slate400,
    outlineVariant = Slate600,
    error = Color(0xFFFB7185),
    onError = Slate950,
    errorContainer = Rose900,
    onErrorContainer = Rose100,
)

private val TierPriceShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun TierPriceTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val tierColors = if (darkTheme) DarkTierColors else LightTierColors

    CompositionLocalProvider(LocalTierColors provides tierColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = TierPriceTypography,
            shapes = TierPriceShapes,
            content = content,
        )
    }
}
