package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.example.data.model.AccentPalette
import com.example.data.model.SurfaceStyle
import com.example.data.model.ThemeMode

@Immutable
data class MyEqExtraColors(
  val boostAccent: Color = BoostAmber,
  val boostDanger: Color = BoostDangerCoral,
  val signalActive: Color = SignalGreen,
)

val LocalMyEqExtraColors = staticCompositionLocalOf { MyEqExtraColors() }

@Composable
fun MyEqTheme(
  themeMode: ThemeMode = ThemeMode.DARK,
  accentPalette: AccentPalette = AccentPalette.ELECTRIC_CYAN,
  surfaceStyle: SurfaceStyle = SurfaceStyle.DEEP_SLATE,
  content: @Composable () -> Unit,
) {
  val systemDark = isSystemInDarkTheme()
  val isDark =
    when (themeMode) {
      ThemeMode.DARK -> true
      ThemeMode.LIGHT -> false
      ThemeMode.SYSTEM -> systemDark
    }

  val context = LocalContext.current
  val colorScheme: ColorScheme =
    if (accentPalette == AccentPalette.DYNAMIC_YOU && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else {
      buildCustomColorScheme(isDark, accentPalette, surfaceStyle)
    }

  val extras =
    MyEqExtraColors(
      boostAccent = if (isDark) AmberSecondaryDark else AmberSecondaryLight,
      boostDanger = BoostDangerCoral,
      signalActive = SignalGreen,
    )

  CompositionLocalProvider(LocalMyEqExtraColors provides extras) {
    MaterialTheme(
      colorScheme = colorScheme,
      typography = Typography,
      content = content,
    )
  }
}

private fun buildCustomColorScheme(
  isDark: Boolean,
  accent: AccentPalette,
  surfaceStyle: SurfaceStyle,
): ColorScheme {
  val primary =
    when (accent) {
      AccentPalette.ELECTRIC_CYAN -> if (isDark) CyanPrimaryDark else CyanPrimaryLight
      AccentPalette.AMBER_STUDIO -> if (isDark) AmberSecondaryDark else AmberSecondaryLight
      AccentPalette.EMERALD_PULSE -> if (isDark) EmeraldPrimaryDark else EmeraldPrimaryLight
      AccentPalette.CRIMSON_SYNTH -> if (isDark) CrimsonPrimaryDark else CrimsonPrimaryLight
      AccentPalette.VIOLET_WAVE -> if (isDark) VioletPrimaryDark else VioletPrimaryLight
      AccentPalette.DYNAMIC_YOU -> if (isDark) CyanPrimaryDark else CyanPrimaryLight
    }

  val secondary =
    when (accent) {
      AccentPalette.AMBER_STUDIO -> if (isDark) CyanPrimaryDark else CyanPrimaryLight
      else -> if (isDark) AmberSecondaryDark else AmberSecondaryLight
    }

  return if (isDark) {
    val bg = if (surfaceStyle == SurfaceStyle.OLED_BLACK) OledBackground else SlateBackground
    val surf = if (surfaceStyle == SurfaceStyle.OLED_BLACK) OledSurface else SlateSurface
    val surfVar =
      if (surfaceStyle == SurfaceStyle.OLED_BLACK) OledSurfaceVariant else SlateSurfaceVariant

    darkColorScheme(
      primary = primary,
      onPrimary = Color(0xFF071018),
      primaryContainer = primary.copy(alpha = 0.18f),
      onPrimaryContainer = primary,
      secondary = secondary,
      onSecondary = Color(0xFF1A1100),
      secondaryContainer = secondary.copy(alpha = 0.18f),
      onSecondaryContainer = secondary,
      background = bg,
      onBackground = Color(0xFFF0F4FA),
      surface = surf,
      onSurface = Color(0xFFF0F4FA),
      surfaceVariant = surfVar,
      onSurfaceVariant = Color(0xFF98A5BD),
      outline = Color(0xFF2B354A),
      error = BoostDangerCoral,
    )
  } else {
    lightColorScheme(
      primary = primary,
      onPrimary = Color.White,
      primaryContainer = primary.copy(alpha = 0.14f),
      onPrimaryContainer = primary,
      secondary = secondary,
      onSecondary = Color.White,
      secondaryContainer = secondary.copy(alpha = 0.16f),
      onSecondaryContainer = secondary,
      background = CrispBackground,
      onBackground = Color(0xFF101623),
      surface = CrispSurface,
      onSurface = Color(0xFF101623),
      surfaceVariant = CrispSurfaceVariant,
      onSurfaceVariant = Color(0xFF536079),
      outline = Color(0xFFD0D9E8),
      error = BoostDangerCoral,
    )
  }
}
