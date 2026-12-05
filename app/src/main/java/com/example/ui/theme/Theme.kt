package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val SmashCourtColorScheme = darkColorScheme(
    primary = ElectricLime,
    onPrimary = DeepOnLime,
    primaryContainer = LimeContainer,
    onPrimaryContainer = ElectricLime,
    secondary = CourtMint,
    onSecondary = DeepOnMint,
    secondaryContainer = ArenaSurfaceHighest,
    onSecondaryContainer = CourtMint,
    tertiary = ChampionshipGold,
    onTertiary = DeepOnGold,
    background = ArenaBlack,
    onBackground = TextPrimary,
    surface = ArenaSurface,
    onSurface = TextPrimary,
    surfaceVariant = ArenaSurfaceHigh,
    onSurfaceVariant = TextSecondary,
    outline = ArenaOutline,
    error = SmashCoral,
    onError = ArenaBlack
)

private val SmashCourtShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun SmashCourtTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = SmashCourtColorScheme,
        typography = Typography,
        shapes = SmashCourtShapes,
        content = content
    )
}
