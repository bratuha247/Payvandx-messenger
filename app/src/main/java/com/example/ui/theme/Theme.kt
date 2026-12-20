package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

enum class ThemePreference(val key: String) {
    SYSTEM("system"),
    DARK("dark"),
    LIGHT("light");

    companion object {
        fun fromKey(key: String?): ThemePreference =
            entries.firstOrNull { it.key == key } ?: SYSTEM
    }
}

data class PayvandExtendedColors(
    val isDark: Boolean,
    val backgroundGradient: Brush,
    val primaryGradient: Brush,
    val glassSurface: Color,
    val glassElevated: Color,
    val glassBorder: Color,
    val outgoingBubbleGradient: Brush,
    val incomingBubbleColor: Color,
    val tealAccent: Color,
    val onlineDot: Color,
)

val LocalPayvandColors = staticCompositionLocalOf {
    PayvandExtendedColors(
        isDark = true,
        backgroundGradient = Brush.verticalGradient(listOf(CosmicIndigoDark, DeepIndigoSurface)),
        primaryGradient = Brush.linearGradient(listOf(RoyalIndigo, ElectricTeal)),
        glassSurface = Color(0xCC161F42),
        glassElevated = Color(0xE61F2B58),
        glassBorder = GlassBorderDark,
        outgoingBubbleGradient = Brush.linearGradient(listOf(RoyalIndigo, DeepTeal)),
        incomingBubbleColor = ElevatedIndigoCard,
        tealAccent = ElectricTeal,
        onlineDot = OnlineMint,
    )
}

private val DarkColorScheme = darkColorScheme(
    primary = VividIndigo,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF28326B),
    onPrimaryContainer = TextPrimaryDark,
    secondary = ElectricTeal,
    onSecondary = CosmicIndigoDark,
    secondaryContainer = Color(0xFF0B3B42),
    onSecondaryContainer = Color(0xFFA7F3D0),
    tertiary = CyanGlow,
    background = CosmicIndigoDark,
    onBackground = TextPrimaryDark,
    surface = DeepIndigoSurface,
    onSurface = TextPrimaryDark,
    surfaceVariant = ElevatedIndigoCard,
    onSurfaceVariant = TextSecondaryDark,
    outline = Color(0xFF334173),
    error = CallRejectRed,
    onError = Color.White,
)

private val LightColorScheme = lightColorScheme(
    primary = RoyalIndigo,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE0E7FF),
    onPrimaryContainer = Color(0xFF1E1B4B),
    secondary = DeepTeal,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFCCFBF1),
    onSecondaryContainer = Color(0xFF042F2E),
    tertiary = Color(0xFF0284C7),
    background = IceIndigoLight,
    onBackground = TextPrimaryLight,
    surface = LightSurface,
    onSurface = TextPrimaryLight,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = TextSecondaryLight,
    outline = Color(0xFFCBD5E1),
    error = CallRejectRed,
    onError = Color.White,
)

private val AppShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp),
)

@Composable
fun PayvandXTheme(
    themePreference: ThemePreference = ThemePreference.SYSTEM,
    content: @Composable () -> Unit
) {
    val useDarkTheme = when (themePreference) {
        ThemePreference.SYSTEM -> isSystemInDarkTheme()
        ThemePreference.DARK -> true
        ThemePreference.LIGHT -> false
    }

    val colorScheme = if (useDarkTheme) DarkColorScheme else LightColorScheme

    val extendedColors = if (useDarkTheme) {
        PayvandExtendedColors(
            isDark = true,
            backgroundGradient = Brush.verticalGradient(
                listOf(CosmicIndigoDark, DeepIndigoSurface, Color(0xFF0F2038))
            ),
            primaryGradient = Brush.linearGradient(listOf(RoyalIndigo, VividIndigo, ElectricTeal)),
            glassSurface = Color(0xCC161F42),
            glassElevated = Color(0xE6202C5C),
            glassBorder = GlassBorderDark,
            outgoingBubbleGradient = Brush.linearGradient(listOf(RoyalIndigo, Color(0xFF0E7490))),
            incomingBubbleColor = Color(0xFF1D274E),
            tealAccent = ElectricTeal,
            onlineDot = OnlineMint,
        )
    } else {
        PayvandExtendedColors(
            isDark = false,
            backgroundGradient = Brush.verticalGradient(
                listOf(Color(0xFFEEF2FF), IceIndigoLight, Color(0xFFE6FFFA))
            ),
            primaryGradient = Brush.linearGradient(listOf(RoyalIndigo, DeepTeal)),
            glassSurface = Color(0xEBFFFFFF),
            glassElevated = Color(0xFFF8FAFC),
            glassBorder = GlassBorderLight,
            outgoingBubbleGradient = Brush.linearGradient(listOf(RoyalIndigo, DeepTeal)),
            incomingBubbleColor = Color(0xFFFFFFFF),
            tealAccent = DeepTeal,
            onlineDot = OnlineMint,
        )
    }

    CompositionLocalProvider(LocalPayvandColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = AppShapes,
            content = content
        )
    }
}
