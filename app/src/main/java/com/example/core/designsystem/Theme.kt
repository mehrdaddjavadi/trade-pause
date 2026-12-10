package com.example.core.designsystem

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

enum class TradePauseThemeMode {
  DARK,
  LIGHT,
  SYSTEM,
}

@Immutable
data class TradePauseExtendedColors(
  val success: Color,
  val warning: Color,
  val danger: Color,
  val info: Color,
  val cognitivePurple: Color,
  val secondaryText: Color,
  val divider: Color,
  val disabled: Color,
  val cardSurface: Color,
  val cardSurfaceAlt: Color,
  val isDark: Boolean,
)

private val DarkExtendedColors =
  TradePauseExtendedColors(
    success = TradePausePalette.Success,
    warning = TradePausePalette.Amber,
    danger = TradePausePalette.Danger,
    info = TradePausePalette.Info,
    cognitivePurple = TradePausePalette.CognitivePurple,
    secondaryText = TradePausePalette.SecondaryText,
    divider = TradePausePalette.Divider,
    disabled = TradePausePalette.Disabled,
    cardSurface = TradePausePalette.SurfaceBlueGray,
    cardSurfaceAlt = TradePausePalette.SurfaceBlueGrayAlt,
    isDark = true,
  )

private val LightExtendedColors =
  TradePauseExtendedColors(
    success = TradePausePalette.LightSuccess,
    warning = TradePausePalette.LightAmber,
    danger = TradePausePalette.LightDanger,
    info = TradePausePalette.LightInfo,
    cognitivePurple = Color(0xFF6D4AFF),
    secondaryText = TradePausePalette.LightSecondaryText,
    divider = TradePausePalette.LightDivider,
    disabled = Color(0xFF94A3B8),
    cardSurface = TradePausePalette.LightSurface,
    cardSurfaceAlt = TradePausePalette.LightSurfaceVariant,
    isDark = false,
  )

val LocalTradePauseColors = staticCompositionLocalOf { DarkExtendedColors }

private val DarkColorScheme =
  darkColorScheme(
    primary = TradePausePalette.Turquoise,
    onPrimary = TradePausePalette.DeepNavy,
    primaryContainer = Color(0xFF0E3D4B),
    onPrimaryContainer = TradePausePalette.SoftWhite,
    secondary = TradePausePalette.Amber,
    onSecondary = TradePausePalette.DeepNavy,
    secondaryContainer = Color(0xFF3F2E14),
    onSecondaryContainer = TradePausePalette.Amber,
    tertiary = TradePausePalette.Info,
    onTertiary = TradePausePalette.DeepNavy,
    background = TradePausePalette.DeepNavy,
    onBackground = TradePausePalette.SoftWhite,
    surface = TradePausePalette.SurfaceBlueGray,
    onSurface = TradePausePalette.SoftWhite,
    surfaceVariant = TradePausePalette.SurfaceBlueGrayAlt,
    onSurfaceVariant = TradePausePalette.SecondaryText,
    outline = TradePausePalette.Divider,
    outlineVariant = Color(0xFF23374C),
    error = TradePausePalette.Danger,
    onError = TradePausePalette.DeepNavy,
  )

private val LightColorScheme =
  lightColorScheme(
    primary = TradePausePalette.LightPrimary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD6F5F2),
    onPrimaryContainer = TradePausePalette.LightOnBackground,
    secondary = TradePausePalette.LightAmber,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFF0D4),
    onSecondaryContainer = Color(0xFF4A2C00),
    tertiary = TradePausePalette.LightInfo,
    onTertiary = Color.White,
    background = TradePausePalette.LightBackground,
    onBackground = TradePausePalette.LightOnBackground,
    surface = TradePausePalette.LightSurface,
    onSurface = TradePausePalette.LightOnBackground,
    surfaceVariant = TradePausePalette.LightSurfaceVariant,
    onSurfaceVariant = TradePausePalette.LightSecondaryText,
    outline = TradePausePalette.LightDivider,
    outlineVariant = Color(0xFFDDE6F0),
    error = TradePausePalette.LightDanger,
    onError = Color.White,
  )

val TradePauseShapes =
  Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(24.dp),
  )

object TradePauseTheme {
  val colors: TradePauseExtendedColors
    @Composable @ReadOnlyComposable get() = LocalTradePauseColors.current
}

@Composable
fun TradePauseTheme(
  themeMode: TradePauseThemeMode = TradePauseThemeMode.DARK,
  content: @Composable () -> Unit,
) {
  val useDark =
    when (themeMode) {
      TradePauseThemeMode.DARK -> true
      TradePauseThemeMode.LIGHT -> false
      TradePauseThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
  val colorScheme = if (useDark) DarkColorScheme else LightColorScheme
  val extendedColors = if (useDark) DarkExtendedColors else LightExtendedColors

  val view = LocalView.current
  if (!view.isInEditMode) {
    SideEffect {
      val activity = view.context as? Activity
      activity?.window?.let { window ->
        val controller = WindowCompat.getInsetsController(window, view)
        controller.isAppearanceLightStatusBars = !useDark
        controller.isAppearanceLightNavigationBars = !useDark
      }
    }
  }

  CompositionLocalProvider(
    LocalLayoutDirection provides LayoutDirection.Rtl,
    LocalTradePauseColors provides extendedColors,
  ) {
    MaterialTheme(
      colorScheme = colorScheme,
      typography = TradePauseTypography,
      shapes = TradePauseShapes,
      content = content,
    )
  }
}
