package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import com.example.core.security.AnimationMode

import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import android.app.ActivityManager
import android.content.Context

private val NoOpHapticFeedback =
  object : HapticFeedback {
    override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) = Unit
  }

@Composable
fun rememberIsLowRamDevice(): Boolean {
  if (LocalInspectionMode.current) return false
  val context = LocalContext.current
  return remember(context) {
    runCatching {
      val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
      am?.isLowRamDevice() == true
    }.getOrDefault(false)
  }
}

private val DarkColorScheme =
  darkColorScheme(
    primary = DarkPrimary,
    onPrimary = DarkOnPrimary,
    primaryContainer = DarkPrimaryContainer,
    onPrimaryContainer = DarkOnPrimaryContainer,
    secondary = DarkSecondary,
    onSecondary = DarkOnSecondary,
    secondaryContainer = DarkSecondaryContainer,
    onSecondaryContainer = DarkOnSecondaryContainer,
    tertiary = SlateTertiary,
    background = DarkBackground,
    surface = DarkSurface,
    surfaceVariant = DarkSurfaceVariant,
    onBackground = DarkOnSurface,
    onSurface = DarkOnSurface,
    onSurfaceVariant = DarkOnSurfaceVariant,
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant,
  )

private val LightColorScheme =
  lightColorScheme(
    primary = EmeraldPrimary,
    onPrimary = EmeraldOnPrimary,
    primaryContainer = EmeraldPrimaryContainer,
    onPrimaryContainer = EmeraldOnPrimaryContainer,
    secondary = AmberSecondary,
    onSecondary = AmberOnSecondary,
    secondaryContainer = AmberSecondaryContainer,
    onSecondaryContainer = AmberOnSecondaryContainer,
    tertiary = SlateTertiary,
    tertiaryContainer = SlateTertiaryContainer,
    background = LightBackground,
    surface = LightSurface,
    surfaceVariant = LightSurfaceVariant,
    onBackground = LightOnSurface,
    onSurface = LightOnSurface,
    onSurfaceVariant = LightOnSurfaceVariant,
    outline = LightOutline,
    outlineVariant = LightOutlineVariant,
  )

@Composable
fun BirrTrackerTheme(
  darkTheme: Boolean = isSystemInDarkTheme(),
  isAmharic: Boolean = false,
  reduceMotionOverride: Boolean = false,
  animationModeOverride: AnimationMode? = null,
  hapticsEnabled: Boolean = true,
  content: @Composable () -> Unit,
) {
  val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
  val typography = remember(isAmharic) { birrTypography(isAmharic = isAmharic) }
  val systemReduceMotion = rememberSystemReduceMotion()
  val isLowRam = rememberIsLowRamDevice()
  val effectiveAnimationMode =
    when {
      animationModeOverride != null -> animationModeOverride
      reduceMotionOverride -> AnimationMode.REDUCED
      systemReduceMotion -> AnimationMode.REDUCED
      isLowRam -> AnimationMode.REDUCED
      else -> AnimationMode.FULL
    }
  val reduceMotion = effectiveAnimationMode != AnimationMode.FULL
  val platformHaptics = LocalHapticFeedback.current
  val resolvedHaptics = if (hapticsEnabled) platformHaptics else NoOpHapticFeedback

  CompositionLocalProvider(
    LocalAnimationMode provides effectiveAnimationMode,
    LocalReduceMotion provides reduceMotion,
    LocalHapticsEnabled provides hapticsEnabled,
    LocalHapticFeedback provides resolvedHaptics,
  ) {
    MaterialTheme(
      colorScheme = colorScheme,
      typography = typography,
      shapes = BirrShapes,
      content = content,
    )
  }
}
