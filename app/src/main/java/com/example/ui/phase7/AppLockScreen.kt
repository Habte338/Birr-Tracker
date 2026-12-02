package com.example.ui.phase7

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.security.BiometricHardwareStatus
import com.example.core.security.PinHashManager
import com.example.ui.theme.LocalReduceMotion

@Composable
fun AppLockScreen(
  state: AppLockUiState,
  biometricStatus: BiometricHardwareStatus,
  onDigitPressed: (Char) -> Unit,
  onBackspace: () -> Unit,
  onClearPin: () -> Unit,
  onRequestBiometric: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val config = state.securityConfig
  val pinLength = config.pinLength.coerceIn(
    PinHashManager.MIN_PIN_LENGTH,
    PinHashManager.MAX_PIN_LENGTH,
  )
  val canUseBiometric = config.biometricEnabled && biometricStatus == BiometricHardwareStatus.AVAILABLE
  val isLockedOut = state.cooldownRemainingSeconds > 0

  LaunchedEffect(canUseBiometric, state.isLocked) {
    if (state.isLocked && canUseBiometric && !isLockedOut) {
      onRequestBiometric()
    }
  }

  Scaffold(
    contentWindowInsets = WindowInsets.safeDrawing,
    modifier = modifier.fillMaxSize(),
  ) { innerPadding ->
    Box(
      modifier =
        Modifier.fillMaxSize()
          .padding(innerPadding)
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 24.dp, vertical = 16.dp),
      contentAlignment = Alignment.Center,
    ) {
      Column(
        modifier = Modifier.widthIn(max = 400.dp).fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(18.dp),
      ) {
        Surface(
          color = MaterialTheme.colorScheme.primaryContainer,
          shape = CircleShape,
          modifier = Modifier.size(68.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Filled.Lock,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onPrimaryContainer,
              modifier = Modifier.size(32.dp),
            )
          }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(
            text = stringResource(R.string.app_lock_title),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
          )
          Text(
            text = "Enter your $pinLength-digit PIN to access your Birr ledger.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
          )
        }

        // Animated PIN Dots Row (spring pop, color transition & error shake)
        val reduceMotion = LocalReduceMotion.current
        val shakeOffset = remember { Animatable(0f) }
        LaunchedEffect(state.failedAttempts, state.errorMessage) {
          if (!reduceMotion && state.errorMessage != null && state.failedAttempts > 0) {
            listOf(-18f, 18f, -12f, 12f, -6f, 0f).forEach { target ->
              shakeOffset.animateTo(target, animationSpec = tween(durationMillis = 45))
            }
          }
        }
        val dotSpacing = if (pinLength > 6) 10.dp else 14.dp
        val dotSize = if (pinLength > 6) 15.dp else 18.dp
        Row(
          modifier =
            Modifier.padding(vertical = 6.dp)
              .graphicsLayer { translationX = shakeOffset.value }
              .testTag("pin_dots_row"),
          horizontalArrangement = Arrangement.spacedBy(dotSpacing),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          repeat(pinLength) { index ->
            val filled = index < state.enteredPin.length
            val hasError = state.errorMessage != null && state.enteredPin.isEmpty()
            val dotScale by
              animateFloatAsState(
                targetValue = if (reduceMotion) 1f else if (filled) 1.22f else 0.92f,
                animationSpec =
                  if (reduceMotion) tween(0)
                  else spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
                label = "pinDotScale_$index",
              )
            val fillColor by
              animateColorAsState(
                targetValue =
                  when {
                    filled -> MaterialTheme.colorScheme.primary
                    hasError -> MaterialTheme.colorScheme.errorContainer
                    else -> MaterialTheme.colorScheme.surface
                  },
                animationSpec = tween(durationMillis = if (reduceMotion) 0 else 160),
                label = "pinDotFill_$index",
              )
            val borderColor by
              animateColorAsState(
                targetValue =
                  when {
                    filled -> MaterialTheme.colorScheme.primary
                    hasError -> MaterialTheme.colorScheme.error
                    else -> MaterialTheme.colorScheme.outline
                  },
                animationSpec = tween(durationMillis = if (reduceMotion) 0 else 160),
                label = "pinDotBorder_$index",
              )
            Box(
              modifier =
                Modifier.size(dotSize)
                  .graphicsLayer {
                    scaleX = dotScale
                    scaleY = dotScale
                  }
                  .clip(CircleShape)
                  .background(fillColor)
                  .border(
                    width = 2.dp,
                    color = borderColor,
                    shape = CircleShape,
                  )
            )
          }
        }

        // Lockout / Error Feedback
        if (isLockedOut) {
          Card(
            colors =
              CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
              ),
            modifier = Modifier.fillMaxWidth().testTag("lockout_banner"),
          ) {
            Text(
              text = "Too many failed attempts. Retry in ${state.cooldownRemainingSeconds}s.",
              style = MaterialTheme.typography.bodySmall,
              textAlign = TextAlign.Center,
              modifier = Modifier.fillMaxWidth().padding(12.dp),
            )
          }
        } else if (state.errorMessage != null) {
          Text(
            text = state.errorMessage,
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodySmall,
            textAlign = TextAlign.Center,
            modifier = Modifier.testTag("pin_error_text"),
          )
        } else {
          Spacer(modifier = Modifier.height(16.dp))
        }

        // Custom Numeric Keypad (all buttons >= 48.dp touch target)
        val keypadRows =
          listOf(
            listOf('1', '2', '3'),
            listOf('4', '5', '6'),
            listOf('7', '8', '9'),
          )

        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
          keypadRows.forEach { rowDigits ->
            Row(
              horizontalArrangement = Arrangement.spacedBy(20.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              rowDigits.forEach { digit ->
                PinDigitButton(
                  digit = digit,
                  enabled = !isLockedOut,
                  onClick = { onDigitPressed(digit) },
                )
              }
            }
          }

          Row(
            horizontalArrangement = Arrangement.spacedBy(20.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            // Left Slot: Biometric trigger or Clear
            if (canUseBiometric) {
              IconButton(
                onClick = onRequestBiometric,
                enabled = !isLockedOut,
                modifier = Modifier.size(68.dp).testTag("pin_key_biometric"),
              ) {
                Icon(
                  imageVector = Icons.Filled.Fingerprint,
                  contentDescription = stringResource(R.string.action_unlock_biometric),
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(30.dp),
                )
              }
            } else {
              TextButton(
                onClick = onClearPin,
                enabled = !isLockedOut && state.enteredPin.isNotEmpty(),
                modifier = Modifier.size(68.dp).testTag("pin_key_clear"),
              ) {
                Text("Clear", style = MaterialTheme.typography.labelLarge)
              }
            }

            PinDigitButton(
              digit = '0',
              enabled = !isLockedOut,
              onClick = { onDigitPressed('0') },
            )

            IconButton(
              onClick = onBackspace,
              enabled = !isLockedOut && state.enteredPin.isNotEmpty(),
              modifier = Modifier.size(68.dp).testTag("pin_key_backspace"),
            ) {
              Icon(
                imageVector = Icons.AutoMirrored.Filled.Backspace,
                contentDescription = "Delete digit",
                modifier = Modifier.size(26.dp),
              )
            }
          }
        }

        if (canUseBiometric) {
          OutlinedButton(
            onClick = onRequestBiometric,
            enabled = !isLockedOut,
            modifier = Modifier.testTag("unlock_biometric_btn"),
          ) {
            Icon(
              imageVector = Icons.Filled.Fingerprint,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Text("  " + stringResource(R.string.action_unlock_biometric))
          }
        }

        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Icon(
            imageVector = Icons.Filled.Shield,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(16.dp),
          )
          Text(
            text = "Protected by Keystore AES-256 + SQLCipher",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }
}

@Composable
private fun PinDigitButton(
  digit: Char,
  enabled: Boolean,
  onClick: () -> Unit,
) {
  FilledTonalButton(
    onClick = onClick,
    enabled = enabled,
    shape = CircleShape,
    colors =
      ButtonDefaults.filledTonalButtonColors(
        containerColor = MaterialTheme.colorScheme.surfaceVariant,
        contentColor = MaterialTheme.colorScheme.onSurface,
      ),
    modifier = Modifier.size(68.dp).testTag("pin_key_$digit"),
  ) {
    Text(
      text = digit.toString(),
      style =
        MaterialTheme.typography.headlineSmall.copy(
          fontFamily = FontFamily.Monospace,
          fontWeight = FontWeight.SemiBold,
        ),
    )
  }
}
