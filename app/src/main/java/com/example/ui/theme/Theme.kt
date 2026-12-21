package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val ClashDarkScheme = darkColorScheme(
    primary = SignalCyan,
    onPrimary = Color(0xFF042133),
    primaryContainer = SignalCyanContainer,
    onPrimaryContainer = Color(0xFFBAE6FD),
    secondary = VerifiedEmerald,
    onSecondary = Color(0xFF032A1F),
    secondaryContainer = VerifiedEmeraldContainer,
    onSecondaryContainer = Color(0xFFA7F3D0),
    tertiary = ProtocolViolet,
    onTertiary = Color(0xFF1E1042),
    tertiaryContainer = ProtocolVioletContainer,
    onTertiaryContainer = Color(0xFFDDD6FE),
    error = RejectRose,
    onError = Color(0xFF3E0A18),
    errorContainer = RejectRoseContainer,
    onErrorContainer = Color(0xFFFECDD3),
    background = ObsidianBg,
    onBackground = ObsidianTextPrimary,
    surface = ObsidianSurface,
    onSurface = ObsidianTextPrimary,
    surfaceVariant = ObsidianCard,
    onSurfaceVariant = ObsidianTextSecondary,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianCard,
    surfaceContainerHigh = ObsidianCardHigh,
    surfaceContainerHighest = Color(0xFF23304A),
    outline = ObsidianBorder,
    outlineVariant = Color(0xFF1C273A)
)

private val ClashLightScheme = lightColorScheme(
    primary = SignalCyanLight,
    onPrimary = Color.White,
    primaryContainer = SignalCyanLightContainer,
    onPrimaryContainer = Color(0xFF075985),
    secondary = VerifiedEmeraldLight,
    onSecondary = Color.White,
    secondaryContainer = VerifiedEmeraldLightContainer,
    onSecondaryContainer = Color(0xFF065F46),
    tertiary = ProtocolVioletLight,
    onTertiary = Color.White,
    tertiaryContainer = ProtocolVioletLightContainer,
    onTertiaryContainer = Color(0xFF5B21B6),
    error = RejectRoseLight,
    onError = Color.White,
    background = SlateBg,
    onBackground = SlateTextPrimary,
    surface = SlateSurface,
    onSurface = SlateTextPrimary,
    surfaceVariant = SlateCardHigh,
    onSurfaceVariant = SlateTextSecondary,
    surfaceContainerLowest = SlateBg,
    surfaceContainerLow = Color(0xFFF8FAFC),
    surfaceContainer = SlateSurface,
    surfaceContainerHigh = SlateCardHigh,
    surfaceContainerHighest = Color(0xFFDBE5F3),
    outline = SlateBorder,
    outlineVariant = Color(0xFFE2E8F0)
)

val ClashShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

val LocalYamlColors = staticCompositionLocalOf { DarkYamlColors }
val LocalIsDarkTheme = staticCompositionLocalOf { true }

object ClashThemeTokens {
    val yamlColors: YamlSyntaxColors
        @Composable
        @ReadOnlyComposable
        get() = LocalYamlColors.current

    val isDark: Boolean
        @Composable
        @ReadOnlyComposable
        get() = LocalIsDarkTheme.current
}

@Composable
fun ClashFlowTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) ClashDarkScheme else ClashLightScheme
    val yamlColors = if (darkTheme) DarkYamlColors else LightYamlColors

    CompositionLocalProvider(
        LocalYamlColors provides yamlColors,
        LocalIsDarkTheme provides darkTheme
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = ClashFlowTypography,
            shapes = ClashShapes,
            content = content
        )
    }
}
