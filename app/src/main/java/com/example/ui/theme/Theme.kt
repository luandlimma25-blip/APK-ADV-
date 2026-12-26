package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

val ApkAdvDarkColorScheme = darkColorScheme(
    primary = ElectricCyan,
    onPrimary = OnElectricCyan,
    primaryContainer = CyanContainer,
    onPrimaryContainer = OnCyanContainer,
    secondary = VerifiedEmerald,
    onSecondary = OnVerifiedEmerald,
    secondaryContainer = EmeraldContainer,
    onSecondaryContainer = OnEmeraldContainer,
    tertiary = AmberKey,
    onTertiary = OnAmberKey,
    tertiaryContainer = AmberContainer,
    onTertiaryContainer = OnAmberContainer,
    error = AlertCrimson,
    onError = OnAlertCrimson,
    errorContainer = CrimsonContainer,
    onErrorContainer = OnCrimsonContainer,
    background = ObsidianBg,
    onBackground = TextPrimaryDark,
    surface = SlateVoid,
    onSurface = TextPrimaryDark,
    surfaceVariant = SlateContainer,
    onSurfaceVariant = TextSecondaryDark,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = SlateContainerLow,
    surfaceContainer = SlateContainer,
    surfaceContainerHigh = SlateContainerHigh,
    surfaceContainerHighest = SlateContainerHighest,
    outline = OutlineDark,
    outlineVariant = OutlineVariantDark,
)

val ApkAdvLightColorScheme = lightColorScheme(
    primary = CyberTeal,
    onPrimary = OnCyberTeal,
    primaryContainer = CyberTealContainer,
    onPrimaryContainer = OnCyberTealContainer,
    secondary = SecureForest,
    onSecondary = OnSecureForest,
    secondaryContainer = ForestContainer,
    onSecondaryContainer = OnForestContainer,
    tertiary = AmberGold,
    onTertiary = OnAmberGold,
    tertiaryContainer = AmberGoldContainer,
    onTertiaryContainer = OnAmberGoldContainer,
    error = AlertRed,
    onError = OnAlertRed,
    errorContainer = AlertRedContainer,
    onErrorContainer = OnAlertRedContainer,
    background = AlabasterBg,
    onBackground = TextPrimaryLight,
    surface = FrostSurface,
    onSurface = TextPrimaryLight,
    surfaceVariant = FrostContainer,
    onSurfaceVariant = TextSecondaryLight,
    surfaceContainerLowest = FrostSurface,
    surfaceContainerLow = FrostContainerLow,
    surfaceContainer = FrostContainer,
    surfaceContainerHigh = FrostContainerHigh,
    surfaceContainerHighest = FrostContainerHighest,
    outline = OutlineLight,
    outlineVariant = OutlineVariantLight,
)

val ApkAdvShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun ApkAdvTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) ApkAdvDarkColorScheme else ApkAdvLightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = ApkAdvTypography,
        shapes = ApkAdvShapes,
        content = content,
    )
}
