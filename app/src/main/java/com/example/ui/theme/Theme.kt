package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val DeadSectorColorScheme = darkColorScheme(
    primary = EmergencyAmber,
    onPrimary = BunkerVoid,
    primaryContainer = EmergencyAmberDim,
    onPrimaryContainer = ParchmentText,
    secondary = BiohazardAcid,
    onSecondary = BunkerVoid,
    secondaryContainer = BunkerArmorHigh,
    onSecondaryContainer = BiohazardAcid,
    tertiary = TacticalCyan,
    onTertiary = BunkerVoid,
    background = BunkerVoid,
    onBackground = ParchmentText,
    surface = BunkerConcrete,
    onSurface = ParchmentText,
    surfaceVariant = BunkerArmor,
    onSurfaceVariant = AshText,
    outline = BunkerLine,
    outlineVariant = OxidizedSteel,
    error = CriticalCrimson,
    onError = ParchmentText,
)

private val IndustrialShapes = Shapes(
    extraSmall = RoundedCornerShape(2.dp),
    small = RoundedCornerShape(4.dp),
    medium = RoundedCornerShape(6.dp),
    large = RoundedCornerShape(8.dp),
    extraLarge = RoundedCornerShape(12.dp),
)

@Composable
fun DeadSectorTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DeadSectorColorScheme,
        typography = AppTypography,
        shapes = IndustrialShapes,
        content = content,
    )
}
