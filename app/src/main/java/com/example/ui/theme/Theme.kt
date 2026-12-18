package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val VigieRouteDarkColorScheme = darkColorScheme(
    primary = HazardYellow,
    onPrimary = OnHazardYellow,
    primaryContainer = ColorTokens.YellowContainer,
    onPrimaryContainer = HighVisAmber,
    secondary = SafetyOrange,
    onSecondary = TextPrimary,
    secondaryContainer = ColorTokens.OrangeContainer,
    onSecondaryContainer = TextPrimary,
    tertiary = BlueprintCyan,
    onTertiary = OnHazardYellow,
    tertiaryContainer = ColorTokens.CyanContainer,
    onTertiaryContainer = TextPrimary,
    background = AsphaltBlack,
    onBackground = TextPrimary,
    surface = SteelPlate,
    onSurface = TextPrimary,
    surfaceVariant = CarbonSurface,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = AsphaltBlack,
    surfaceContainerLow = SteelPlate,
    surfaceContainer = CarbonSurface,
    surfaceContainerHigh = ElevatedSteel,
    surfaceContainerHighest = BrushedBorder,
    outline = BrushedBorder,
    outlineVariant = ColorTokens.SubtleBorder,
    error = CriticalRed,
    onError = TextPrimary,
    errorContainer = ColorTokens.RedContainer,
    onErrorContainer = TextPrimary
)

private object ColorTokens {
    val YellowContainer = androidx.compose.ui.graphics.Color(0xFF332500)
    val OrangeContainer = androidx.compose.ui.graphics.Color(0xFF3D190A)
    val CyanContainer = androidx.compose.ui.graphics.Color(0xFF0E2B3D)
    val RedContainer = androidx.compose.ui.graphics.Color(0xFF3B1214)
    val SubtleBorder = androidx.compose.ui.graphics.Color(0xFF212936)
}

val VigieRouteShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(10.dp),
    large = RoundedCornerShape(14.dp),
    extraLarge = RoundedCornerShape(18.dp)
)

@Composable
fun VigieRouteTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = VigieRouteDarkColorScheme,
        typography = VigieRouteTypography,
        shapes = VigieRouteShapes,
        content = content
    )
}
