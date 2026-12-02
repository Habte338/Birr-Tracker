package com.example.ui.theme

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.compositionLocalOf
import com.example.core.security.AnimationMode

/**
 * Shared motion foundation across the entire app (A1):
 * - Durations: 150 to 300 ms
 * - One spring for bounces
 * - One ease for fades
 * - Full: springs + slides + bounces + fades
 * - Reduced: fades only (no bounce, slide, shake, shimmer sweep, or count-up)
 * - Off: zero duration / no motion
 */
object BirrMotion {
  const val FAST_MS = 160
  const val MEDIUM_MS = 240
  const val SLOW_MS = 300

  val EaseOut = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1.0f)
  val EaseIn = CubicBezierEasing(0.3f, 0.0f, 0.8f, 0.15f)
  val FadeEase = EaseOut

  val BounceSpring: FiniteAnimationSpec<Float> =
    spring(
      dampingRatio = 0.68f,
      stiffness = Spring.StiffnessMediumLow,
    )

  fun <T> bounceSpringSpec(): FiniteAnimationSpec<T> =
    spring(
      dampingRatio = 0.68f,
      stiffness = Spring.StiffnessMediumLow,
    )

  fun durationMs(mode: AnimationMode, baseMs: Int = MEDIUM_MS): Int =
    when (mode) {
      AnimationMode.FULL -> baseMs.coerceIn(150, 300)
      AnimationMode.REDUCED -> baseMs.coerceIn(150, 300)
      AnimationMode.OFF -> 0
    }

  fun <T> fadeSpec(mode: AnimationMode, baseMs: Int = MEDIUM_MS): FiniteAnimationSpec<T> =
    tween(
      durationMillis = durationMs(mode, baseMs),
      easing = FadeEase,
    )

  fun <T> motionSpec(mode: AnimationMode, baseMs: Int = MEDIUM_MS): FiniteAnimationSpec<T> =
    when (mode) {
      AnimationMode.FULL -> bounceSpringSpec()
      AnimationMode.REDUCED -> fadeSpec(mode, baseMs)
      AnimationMode.OFF -> tween(durationMillis = 0)
    }

  fun supportsFullMotion(mode: AnimationMode): Boolean = mode == AnimationMode.FULL

  fun supportsFades(mode: AnimationMode): Boolean = mode != AnimationMode.OFF

  fun floatSpec(mode: AnimationMode, baseMs: Int = MEDIUM_MS): AnimationSpec<Float> =
    motionSpec(mode, baseMs)
}

val LocalReduceMotion = compositionLocalOf { false }
val LocalAnimationMode = compositionLocalOf { AnimationMode.FULL }
val LocalHapticsEnabled = compositionLocalOf { true }
