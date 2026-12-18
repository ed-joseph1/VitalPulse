package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val LightColorScheme = lightColorScheme(
  primary = EmeraldPrimary,
  onPrimary = OnEmeraldPrimary,
  primaryContainer = EmeraldContainer,
  onPrimaryContainer = OnEmeraldContainer,
  secondary = CoralSecondary,
  onSecondary = OnCoralSecondary,
  secondaryContainer = CoralContainer,
  onSecondaryContainer = OnCoralContainer,
  tertiary = AmberTertiary,
  onTertiary = OnAmberTertiary,
  tertiaryContainer = AmberContainer,
  onTertiaryContainer = OnAmberContainer,
  background = AlabasterBackground,
  onBackground = CharcoalInk,
  surface = CreamSurface,
  onSurface = CharcoalInk,
  surfaceVariant = SageSurfaceVariant,
  onSurfaceVariant = MutedMossInk,
  outline = SubtleOutline,
)

private val DarkColorScheme = darkColorScheme(
  primary = DarkEmeraldPrimary,
  onPrimary = DarkOnEmeraldPrimary,
  primaryContainer = DarkEmeraldContainer,
  onPrimaryContainer = DarkOnEmeraldContainer,
  secondary = DarkCoralSecondary,
  onSecondary = DarkOnCoralSecondary,
  secondaryContainer = DarkCoralContainer,
  onSecondaryContainer = DarkOnCoralContainer,
  tertiary = DarkAmberTertiary,
  onTertiary = DarkOnAmberTertiary,
  tertiaryContainer = DarkAmberContainer,
  onTertiaryContainer = DarkOnAmberContainer,
  background = PineBackground,
  onBackground = MintInk,
  surface = PineSurface,
  onSurface = MintInk,
  surfaceVariant = PineSurfaceVariant,
  onSurfaceVariant = MutedMintInk,
  outline = PineOutline,
)

val VitalPulseShapes = Shapes(
  small = RoundedCornerShape(12.dp),
  medium = RoundedCornerShape(18.dp),
  large = RoundedCornerShape(24.dp),
  extraLarge = RoundedCornerShape(30.dp),
)

@Composable
fun VitalPulseTheme(
  darkTheme: Boolean = isSystemInDarkTheme(),
  content: @Composable () -> Unit,
) {
  val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

  MaterialTheme(
    colorScheme = colorScheme,
    typography = VitalPulseTypography,
    shapes = VitalPulseShapes,
    content = content,
  )
}
