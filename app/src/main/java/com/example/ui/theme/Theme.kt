package com.example.ui.theme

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
import androidx.compose.foundation.shape.RoundedCornerShape

@Immutable
data class DeskSemanticColors(
  val profit: Color,
  val profitContainer: Color,
  val loss: Color,
  val lossContainer: Color,
  val warning: Color,
  val warningContainer: Color,
  val goldAccent: Color,
  val goldContainer: Color,
  val isDark: Boolean,
)

val LocalDeskColors = staticCompositionLocalOf {
  DeskSemanticColors(
    profit = ProfitGreenDark,
    profitContainer = ProfitBgDark,
    loss = LossRedDark,
    lossContainer = LossBgDark,
    warning = WarnAmberDark,
    warningContainer = WarnBgDark,
    goldAccent = GoldPrimaryDark,
    goldContainer = GoldContainerDark,
    isDark = true,
  )
}

private val DarkColorScheme = darkColorScheme(
  primary = GoldPrimaryDark,
  onPrimary = OnGoldPrimaryDark,
  primaryContainer = GoldContainerDark,
  onPrimaryContainer = OnGoldContainerDark,
  secondary = SlateSecondaryDark,
  onSecondary = OnSlateSecondaryDark,
  secondaryContainer = SlateContainerDark,
  onSecondaryContainer = OnSlateContainerDark,
  tertiary = TealTertiaryDark,
  onTertiary = OnTealTertiaryDark,
  tertiaryContainer = TealContainerDark,
  onTertiaryContainer = OnTealContainerDark,
  background = ObsidianBg,
  onBackground = TextPrimaryDark,
  surface = ObsidianSurface,
  onSurface = TextPrimaryDark,
  surfaceVariant = ObsidianSurfaceHigh,
  onSurfaceVariant = TextSecondaryDark,
  surfaceContainerLowest = ObsidianBg,
  surfaceContainerLow = ObsidianSurfaceLow,
  surfaceContainer = ObsidianSurface,
  surfaceContainerHigh = ObsidianSurfaceHigh,
  surfaceContainerHighest = ObsidianSurfaceHighest,
  outline = ObsidianOutline,
  outlineVariant = ObsidianOutlineVariant,
  error = LossRedDark,
  onError = Color.White,
  errorContainer = LossBgDark,
  onErrorContainer = Color(0xFFFECDD3),
)

private val LightColorScheme = lightColorScheme(
  primary = GoldPrimaryLight,
  onPrimary = OnGoldPrimaryLight,
  primaryContainer = GoldContainerLight,
  onPrimaryContainer = OnGoldContainerLight,
  secondary = SlateSecondaryLight,
  onSecondary = OnSlateSecondaryLight,
  secondaryContainer = SlateContainerLight,
  onSecondaryContainer = OnSlateContainerLight,
  tertiary = TealTertiaryLight,
  onTertiary = OnTealTertiaryLight,
  tertiaryContainer = TealContainerLight,
  onTertiaryContainer = OnTealContainerLight,
  background = IvoryBg,
  onBackground = TextPrimaryLight,
  surface = IvorySurface,
  onSurface = TextPrimaryLight,
  surfaceVariant = IvorySurfaceHigh,
  onSurfaceVariant = TextSecondaryLight,
  surfaceContainerLowest = IvorySurface,
  surfaceContainerLow = IvorySurfaceLow,
  surfaceContainer = IvorySurface,
  surfaceContainerHigh = IvorySurfaceHigh,
  surfaceContainerHighest = IvorySurfaceHighest,
  outline = IvoryOutline,
  outlineVariant = IvoryOutlineVariant,
  error = LossRedLight,
  onError = Color.White,
  errorContainer = LossBgLight,
  onErrorContainer = Color(0xFF7F1D1D),
)

val DeskShapes = Shapes(
  extraSmall = RoundedCornerShape(6.dp),
  small = RoundedCornerShape(10.dp),
  medium = RoundedCornerShape(14.dp),
  large = RoundedCornerShape(18.dp),
  extraLarge = RoundedCornerShape(24.dp),
)

@Composable
fun ChallengeRiskDeskTheme(
  darkTheme: Boolean = true,
  content: @Composable () -> Unit,
) {
  val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
  val semanticColors = if (darkTheme) {
    DeskSemanticColors(
      profit = ProfitGreenDark,
      profitContainer = ProfitBgDark,
      loss = LossRedDark,
      lossContainer = LossBgDark,
      warning = WarnAmberDark,
      warningContainer = WarnBgDark,
      goldAccent = GoldPrimaryDark,
      goldContainer = GoldContainerDark,
      isDark = true,
    )
  } else {
    DeskSemanticColors(
      profit = ProfitGreenLight,
      profitContainer = ProfitBgLight,
      loss = LossRedLight,
      lossContainer = LossBgLight,
      warning = WarnAmberLight,
      warningContainer = WarnBgLight,
      goldAccent = GoldPrimaryLight,
      goldContainer = GoldContainerLight,
      isDark = false,
    )
  }

  CompositionLocalProvider(LocalDeskColors provides semanticColors) {
    MaterialTheme(
      colorScheme = colorScheme,
      typography = Typography,
      shapes = DeskShapes,
      content = content,
    )
  }
}
