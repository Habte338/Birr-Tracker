package com.example.ui.theme

import android.provider.Settings
import androidx.compose.animation.core.LinearEasing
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.security.AnimationMode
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
  pressedScale: Float = 0.97f,
  onClick: () -> Unit,
): Modifier = composed {
  val animMode = LocalAnimationMode.current
  val allowScale = animMode == AnimationMode.FULL
  val interactionSource = remember { MutableInteractionSource() }
  val pressed by interactionSource.collectIsPressedAsState()
  val targetScale = if (pressed && allowScale && enabled) pressedScale else 1f
  val scale by
    animateFloatAsState(
      targetValue = targetScale,
      animationSpec = BirrMotion.motionSpec(animMode, BirrMotion.FAST_MS),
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
 * settled and respecting balance masking and the 3-mode Animation setting.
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
  val animMode = LocalAnimationMode.current
  val allowCountUp = animMode == AnimationMode.FULL
  val targetFloat = remember(amount) { amount.toFloat() }
  var animateTarget by remember { mutableStateOf(targetFloat) }

  LaunchedEffect(amount) {
    animateTarget = targetFloat
  }

  val animatedFloat by
    animateFloatAsState(
      targetValue = animateTarget,
      animationSpec =
        tween(
          durationMillis = if (!allowCountUp || masked) 0 else BirrMotion.SLOW_MS,
          easing = BirrMotion.FadeEase,
        ),
      label = "birrBalanceCountUp",
    )

  val displayAmount =
    if (!allowCountUp || masked || kotlin.math.abs(animatedFloat - targetFloat) < 0.05f) {
      amount
    } else {
      BigDecimal.valueOf(animatedFloat.toDouble()).setScale(2, RoundingMode.HALF_UP)
    }

  Text(
    text =
      Money.formatDisplayEtb(
        amount = displayAmount,
        masked = masked,
        currency = currency,
        includeSign = includeSign,
      ),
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
  val animMode = LocalAnimationMode.current
  val baseColor = MaterialTheme.colorScheme.surfaceVariant
  val brush =
    if (animMode == AnimationMode.FULL) {
      val transition = rememberInfiniteTransition(label = "birrSkeletonShimmer")
      val shimmerX by
        transition.animateFloat(
          initialValue = 0f,
          targetValue = 900f,
          animationSpec =
            infiniteRepeatable(
              animation = tween(durationMillis = 1100, easing = LinearEasing),
              repeatMode = RepeatMode.Restart,
            ),
          label = "shimmerX",
        )
      Brush.linearGradient(
        colors =
          listOf(
            baseColor.copy(alpha = 0.34f),
            baseColor.copy(alpha = 0.68f),
            baseColor.copy(alpha = 0.34f),
          ),
        start = Offset(shimmerX - 240f, 0f),
        end = Offset(shimmerX, 180f),
      )
    } else {
      val staticAlpha = if (animMode == AnimationMode.REDUCED) 0.48f else 0.42f
      Brush.linearGradient(listOf(baseColor.copy(alpha = staticAlpha), baseColor.copy(alpha = staticAlpha)))
    }

  BirrCard(modifier = modifier.fillMaxWidth().testTag("birr_skeleton_card")) {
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
              .background(brush)
        )
        Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
          Box(
            modifier =
              Modifier.fillMaxWidth(0.55f)
                .height(14.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(brush)
          )
          if (lines >= 2) {
            Box(
              modifier =
                Modifier.fillMaxWidth(0.35f)
                  .height(11.dp)
                  .clip(RoundedCornerShape(6.dp))
                  .background(brush)
            )
          }
        }
        Spacer(Modifier.width(8.dp))
        Box(
          modifier =
            Modifier.width(72.dp)
              .height(14.dp)
              .clip(RoundedCornerShape(6.dp))
              .background(brush)
        )
      }
    }
  }
}

@Composable
fun BirrFloatingEmptyState(
  icon: ImageVector,
  title: String,
  subtitle: String,
  modifier: Modifier = Modifier,
  tag: String = "birr_empty_state",
) {
  val animMode = LocalAnimationMode.current
  val floatOffsetY =
    if (animMode == AnimationMode.FULL) {
      val transition = rememberInfiniteTransition(label = "birrEmptyFloat")
      val animated by
        transition.animateFloat(
          initialValue = -4f,
          targetValue = 4f,
          animationSpec =
            infiniteRepeatable(
              animation = tween(durationMillis = 1500, easing = BirrMotion.FadeEase),
              repeatMode = RepeatMode.Reverse,
            ),
          label = "emptyFloatY",
        )
      animated
    } else {
      0f
    }

  BirrCard(
    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
    modifier = modifier.fillMaxWidth().testTag(tag),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(BirrSpacing.xl),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Box(
        modifier =
          Modifier.size(48.dp)
            .graphicsLayer { translationY = floatOffsetY }
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.onPrimaryContainer,
          modifier = Modifier.size(24.dp),
        )
      }
      Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
      )
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
      )
    }
  }
}

fun Modifier.birrStaggeredEntrance(index: Int): Modifier = composed {
  val animMode = LocalAnimationMode.current
  val instant = animMode == AnimationMode.OFF
  var visible by remember { mutableStateOf(instant) }
  LaunchedEffect(animMode) {
    if (animMode != AnimationMode.OFF && !visible) {
      if (animMode == AnimationMode.FULL) {
        kotlinx.coroutines.delay((index.coerceIn(0, 8) * 28L))
      }
      visible = true
    } else if (animMode == AnimationMode.OFF) {
      visible = true
    }
  }
  val progress by
    animateFloatAsState(
      targetValue = if (visible) 1f else 0f,
      animationSpec = BirrMotion.fadeSpec(animMode, BirrMotion.MEDIUM_MS),
      label = "birrStaggeredEntrance",
    )
  this.graphicsLayer {
    alpha = if (instant) 1f else progress
    translationY = if (animMode == AnimationMode.FULL) (1f - progress) * 24f else 0f
  }
}
