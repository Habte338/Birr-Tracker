package com.example.ui.theme

import android.provider.Settings
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.model.Money
import java.math.BigDecimal
import java.math.RoundingMode

object BirrRadius {
  val xs = 8.dp
  val sm = 12.dp
  val md = 18.dp
  val lg = 22.dp
  val xl = 28.dp
}

object BirrElevation {
  val none = 0.dp
  val subtle = 2.dp
  val card = 3.dp
  val floating = 6.dp
}

object BirrMotion {
  const val FAST_MS = 160
  const val MEDIUM_MS = 240
  const val SLOW_MS = 300

  val EaseOut = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1.0f)
  val EaseIn = CubicBezierEasing(0.3f, 0.0f, 0.8f, 0.15f)
}

val LocalReduceMotion = compositionLocalOf { false }

@Composable
fun rememberSystemReduceMotion(): Boolean {
  if (LocalInspectionMode.current) return false
  val context = LocalContext.current
  return remember(context) {
    runCatching {
      Settings.Global.getFloat(
        context.contentResolver,
        Settings.Global.ANIMATOR_DURATION_SCALE,
        1.0f,
      ) == 0f
    }
      .getOrDefault(false)
  }
}

fun Modifier.birrPressable(
  enabled: Boolean = true,
  onClick: () -> Unit,
): Modifier = composed {
  val reduceMotion = LocalReduceMotion.current
  val interactionSource = remember { MutableInteractionSource() }
  val pressed by interactionSource.collectIsPressedAsState()
  val targetScale = if (pressed && !reduceMotion && enabled) 0.97f else 1f
  val scale by
    animateFloatAsState(
      targetValue = targetScale,
      animationSpec = tween(durationMillis = BirrMotion.FAST_MS, easing = BirrMotion.EaseOut),
      label = "birrPressScale",
    )
  this.graphicsLayer {
      scaleX = scale
      scaleY = scale
    }
    .clickable(
      interactionSource = interactionSource,
      indication = androidx.compose.foundation.LocalIndication.current,
      enabled = enabled,
      onClick = onClick,
    )
}

/**
 * Animated rolling/counting balance display using exact [BigDecimal] display formatting once
 * settled and respecting balance masking and system reduce-motion settings.
 */
@Composable
fun AnimatedBirrBalanceText(
  amount: BigDecimal,
  masked: Boolean,
  modifier: Modifier = Modifier,
  currency: String = Money.DEFAULT_CURRENCY,
  includeSign: Boolean = false,
  style: TextStyle = MaterialTheme.typography.headlineLarge,
  color: Color = MaterialTheme.colorScheme.onPrimary,
  maxLines: Int = 1,
) {
  val reduceMotion = LocalReduceMotion.current
  val targetFloat = remember(amount) { amount.toFloat() }
  var previousAmount by remember { mutableStateOf(amount) }
  var animateTarget by remember { mutableStateOf(targetFloat) }

  LaunchedEffect(amount) {
    previousAmount = amount
    animateTarget = targetFloat
  }

  val animatedFloat by
    animateFloatAsState(
      targetValue = animateTarget,
      animationSpec =
        tween(
          durationMillis = if (reduceMotion || masked) 0 else BirrMotion.SLOW_MS,
          easing = BirrMotion.EaseOut,
        ),
      label = "birrBalanceCountUp",
    )

  val displayAmount =
    if (reduceMotion || masked || kotlin.math.abs(animatedFloat - targetFloat) < 0.05f) {
      amount
    } else {
      BigDecimal.valueOf(animatedFloat.toDouble()).setScale(2, RoundingMode.HALF_UP)
    }

  Text(
    text = Money.formatDisplayEtb(displayAmount, masked = masked, currency = currency, includeSign = includeSign),
    style = style,
    color = color,
    maxLines = maxLines,
    overflow = TextOverflow.Ellipsis,
    modifier = modifier,
  )
}

@Composable
fun BirrSkeletonCard(
  modifier: Modifier = Modifier,
  lines: Int = 2,
) {
  val reduceMotion = LocalReduceMotion.current
  val alpha =
    if (reduceMotion) {
      0.45f
    } else {
      val transition = rememberInfiniteTransition(label = "birrSkeleton")
      val animated by
        transition.animateFloat(
          initialValue = 0.28f,
          targetValue = 0.62f,
          animationSpec =
            infiniteRepeatable(
              animation = tween(durationMillis = 750, easing = BirrMotion.EaseOut),
              repeatMode = RepeatMode.Reverse,
            ),
          label = "skeletonAlpha",
        )
      animated
    }

  val base = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = alpha)
  BirrCard(modifier = modifier.fillMaxWidth()) {
    Column(
      modifier = Modifier.padding(BirrSpacing.lg),
      verticalArrangement = Arrangement.spacedBy(BirrSpacing.sm),
    ) {
      Row(horizontalArrangement = Arrangement.spacedBy(BirrSpacing.md)) {
        Box(
          modifier =
            Modifier.width(40.dp)
              .height(40.dp)
              .clip(RoundedCornerShape(BirrRadius.sm))
              .background(base)
        )
        Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
          Box(
            modifier =
              Modifier.fillMaxWidth(0.55f)
                .height(14.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(base)
          )
          if (lines >= 2) {
            Box(
              modifier =
                Modifier.fillMaxWidth(0.35f)
                  .height(11.dp)
                  .clip(RoundedCornerShape(6.dp))
                  .background(base)
            )
          }
        }
        Spacer(Modifier.width(8.dp))
        Box(
          modifier =
            Modifier.width(72.dp)
              .height(14.dp)
              .clip(RoundedCornerShape(6.dp))
              .background(base)
        )
      }
    }
  }
}

fun Modifier.birrStaggeredEntrance(index: Int): Modifier = composed {
  val reduceMotion = LocalReduceMotion.current
  var visible by remember { mutableStateOf(reduceMotion) }
  LaunchedEffect(reduceMotion) {
    if (!reduceMotion && !visible) {
      kotlinx.coroutines.delay((index.coerceIn(0, 8) * 30L))
      visible = true
    }
  }
  val progress by
    animateFloatAsState(
      targetValue = if (visible) 1f else 0f,
      animationSpec =
        tween(
          durationMillis = if (reduceMotion) 0 else BirrMotion.MEDIUM_MS,
          easing = BirrMotion.EaseOut,
        ),
      label = "birrStaggeredEntrance",
    )
  this.graphicsLayer {
    alpha = progress
    translationY = if (reduceMotion) 0f else (1f - progress) * 28f
  }
}

