package com.example.ui.phase2

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.core.ai.AiKeyTestResult
import com.example.core.ai.AiProvider
import com.example.core.ai.AiProviderConfigUi
import com.example.core.firebase.AppCheckProbeResult
import com.example.core.firebase.AppCheckStatusInfo
import com.example.ui.theme.SemanticIncome

@Composable
fun AiProviderSettingsScreen(
  providerConfigs: List<AiProviderConfigUi>,
  testResults: Map<AiProvider, AiKeyTestResult>,
  testingProvider: AiProvider?,
  appCheckStatus: AppCheckStatusInfo,
  appCheckProbeResult: AppCheckProbeResult?,
  isProbingAppCheck: Boolean,
  onTestKey: (AiProvider, String) -> Unit,
  onSaveKey: (AiProvider, String) -> Unit,
  onClearKey: (AiProvider) -> Unit,
  onToggleEnabled: (AiProvider, Boolean) -> Unit,
  onMoveProvider: (AiProvider, Int) -> Unit,
  onProbeAppCheck: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val draftInputs = remember { mutableStateMapOf<AiProvider, String>() }
  val visibleFlags = remember { mutableStateMapOf<AiProvider, Boolean>() }
  val saveFeedback = remember { mutableStateMapOf<AiProvider, String>() }

  val geminiConfig = providerConfigs.firstOrNull { it.provider == AiProvider.GEMINI }
  val activeGeminiModel = geminiConfig?.activeModelName ?: AiProvider.GEMINI_FIREBASE_FREE_MODEL

  LazyColumn(
    modifier = modifier.fillMaxSize().testTag("ai_provider_settings_list"),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    // Active Free Gemini & App Check Status Card
    item {
      Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth().testTag("app_check_status_card"),
      ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text(
              text = "AI Model & Firebase App Check Status",
              style = MaterialTheme.typography.titleMedium,
              modifier = Modifier.semantics { heading() },
            )
          }

          val fallbackModelLabel =
            if (geminiConfig?.hasSavedKey == true &&
              activeGeminiModel == AiProvider.GEMINI_DIRECT_FREE_MODEL
            ) {
              "${AiProvider.GEMINI_FIREBASE_FREE_MODEL} (Firebase AI)"
            } else {
              AiProvider.GEMINI_FIREBASE_FREE_LITE_MODEL
            }
          Surface(
            color = MaterialTheme.colorScheme.secondaryContainer,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(
              text = "Gemini Free-Tier Model: $activeGeminiModel (fallback: $fallbackModelLabel)",
              style = MaterialTheme.typography.labelLarge.copy(fontFamily = FontFamily.Monospace),
              color = MaterialTheme.colorScheme.onSecondaryContainer,
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp).testTag("gemini_active_model_badge"),
            )
          }

          Text(
            text = "Attestation Provider: ${appCheckStatus.activeProviderName}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Text(
            text =
              if (appCheckStatus.isDebugBuild) {
                if (appCheckStatus.hasDebugTokenPersisted) {
                  "Debug App Check token is stored for test builds."
                } else {
                  "Debug build will auto-generate a debug token in Logcat; add it in Firebase Console -> App Check before turning on enforcement."
                }
              } else {
                "Release reCAPTCHA Enterprise site key: ${if (appCheckStatus.hasRecaptchaSiteKey) "Configured" else "Missing"}."
              },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )

          appCheckStatus.initError?.let { err ->
            Text(
              text = "Init error: $err",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.error,
            )
          }

          OutlinedButton(
            onClick = onProbeAppCheck,
            enabled = !isProbingAppCheck,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("verify_app_check_btn"),
          ) {
            if (isProbingAppCheck) {
              CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
              Spacer(modifier = Modifier.width(8.dp))
              Text("Verifying App Check Token...")
            } else {
              Icon(Icons.Filled.VerifiedUser, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(8.dp))
              Text("Verify App Check Token")
            }
          }

          appCheckProbeResult?.let { probe ->
            Surface(
              color =
                if (probe.isValid) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.errorContainer,
              shape = MaterialTheme.shapes.small,
              modifier = Modifier.fillMaxWidth().testTag("app_check_probe_banner"),
            ) {
              Text(
                text = probe.summary,
                style = MaterialTheme.typography.bodySmall,
                color =
                  if (probe.isValid) MaterialTheme.colorScheme.onPrimaryContainer
                  else MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.padding(10.dp),
              )
            }
          }
        }
      }
    }

    // Priority Order & Automatic Fallback Card
    item {
      Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth().testTag("ai_priority_order_card"),
      ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text(
            text = "Provider Order & Automatic Fallback",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { heading() },
          )
          Text(
            text = "If the active provider fails (quota, timeout, invalid key, App Check, or server error), Birr Tracker automatically calls the next enabled & configured provider in this order.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          HorizontalDivider()

          providerConfigs.forEachIndexed { idx, config ->
            val p = config.provider
            val readyLabel =
              when {
                p == AiProvider.GEMINI && config.hasSavedKey -> "Personal Key + Free Model"
                p == AiProvider.GEMINI -> "Free Firebase AI Tier"
                config.hasSavedKey -> "Key in Keystore (${config.maskedKeyPreview ?: "Saved"})"
                else -> "No Key Saved"
              }
            val switchEnableAllowed = p == AiProvider.GEMINI || config.hasSavedKey || config.isEnabled

            Row(
              modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                  text = "#${idx + 1} · ${p.displayName}",
                  style = MaterialTheme.typography.titleSmall,
                  fontWeight = FontWeight.SemiBold,
                )
                Text(
                  text = "Model: ${config.activeModelName} · $readyLabel",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }

              IconButton(
                onClick = { onMoveProvider(p, -1) },
                enabled = idx > 0,
                modifier = Modifier.defaultMinSize(48.dp, 48.dp).testTag("ai_move_up_${p.storageKey}"),
              ) {
                Icon(Icons.Filled.ArrowUpward, contentDescription = "Move ${p.displayName} up")
              }
              IconButton(
                onClick = { onMoveProvider(p, +1) },
                enabled = idx < providerConfigs.lastIndex,
                modifier = Modifier.defaultMinSize(48.dp, 48.dp).testTag("ai_move_down_${p.storageKey}"),
              ) {
                Icon(Icons.Filled.ArrowDownward, contentDescription = "Move ${p.displayName} down")
              }
              Switch(
                checked = config.isEnabled,
                enabled = switchEnableAllowed,
                onCheckedChange = { enabled -> onToggleEnabled(p, enabled) },
                modifier = Modifier.testTag("ai_enable_switch_${p.storageKey}"),
              )
            }
            if (idx < providerConfigs.lastIndex) {
              HorizontalDivider()
            }
          }
        }
      }
    }

    // Per-Provider API Key Cards (Gemini, OpenAI, DeepSeek, Claude)
    items(providerConfigs, key = { it.provider.storageKey }) { config ->
      val provider = config.provider
      val inputVal = draftInputs[provider] ?: ""
      val showPlaintext = visibleFlags[provider] ?: false
      val isTesting = testingProvider == provider
      val testResult = testResults[provider]
      val feedback = saveFeedback[provider]

      Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth().testTag("ai_provider_card_${provider.storageKey}"),
      ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(Icons.Filled.Key, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
              Column {
                Text(provider.displayName, style = MaterialTheme.typography.titleSmall)
                Text(
                  text =
                    if (provider == AiProvider.GEMINI) "Free-tier model: ${config.activeModelName}"
                    else "Default model: ${config.activeModelName}",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
            if (config.hasSavedKey) {
              Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = MaterialTheme.shapes.small,
              ) {
                Text(
                  text = config.maskedKeyPreview ?: "Saved",
                  style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                  color = MaterialTheme.colorScheme.onPrimaryContainer,
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
              }
            }
          }

          OutlinedTextField(
            value = inputVal,
            onValueChange = {
              draftInputs[provider] = it
              saveFeedback.remove(provider)
            },
            label = {
              Text(
                if (provider == AiProvider.GEMINI) "Gemini API Key (optional override)"
                else "${provider.displayName} API Key"
              )
            },
            placeholder = { Text(provider.keyHint) },
            singleLine = true,
            visualTransformation =
              if (showPlaintext) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
              IconButton(
                onClick = { visibleFlags[provider] = !showPlaintext },
                modifier = Modifier.defaultMinSize(48.dp, 48.dp),
              ) {
                Icon(
                  imageVector = if (showPlaintext) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                  contentDescription = if (showPlaintext) "Hide API key" else "Show API key",
                )
              }
            },
            modifier = Modifier.fillMaxWidth().testTag("ai_key_input_${provider.storageKey}"),
          )

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            OutlinedButton(
              onClick = { onTestKey(provider, inputVal) },
              enabled = !isTesting && (provider == AiProvider.GEMINI || inputVal.isNotBlank()),
              modifier =
                Modifier.weight(1f).heightIn(min = 48.dp).testTag("ai_test_btn_${provider.storageKey}"),
            ) {
              if (isTesting) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Testing...")
              } else {
                Text("Test")
              }
            }

            Button(
              onClick = {
                val trimmed = inputVal.trim()
                if (trimmed.isNotEmpty()) {
                  onSaveKey(provider, trimmed)
                  draftInputs[provider] = ""
                  saveFeedback[provider] = "Encrypted & saved to Android Keystore."
                }
              },
              enabled = inputVal.isNotBlank() && !isTesting,
              modifier =
                Modifier.weight(1.2f).heightIn(min = 48.dp).testTag("ai_save_btn_${provider.storageKey}"),
            ) {
              Text("Save Key")
            }

            if (config.hasSavedKey) {
              TextButton(
                onClick = {
                  onClearKey(provider)
                  saveFeedback[provider] = "Key removed from Android Keystore."
                },
                modifier = Modifier.heightIn(min = 48.dp).testTag("ai_clear_btn_${provider.storageKey}"),
              ) {
                Icon(Icons.Filled.DeleteOutline, contentDescription = "Clear key")
              }
            }
          }

          if (testResult != null) {
            Surface(
              color =
                if (testResult.isSuccess) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.errorContainer,
              shape = MaterialTheme.shapes.small,
              modifier = Modifier.fillMaxWidth().testTag("ai_test_result_${provider.storageKey}"),
            ) {
              Row(
                modifier = Modifier.padding(10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top,
              ) {
                Icon(
                  imageVector =
                    if (testResult.isSuccess) Icons.Filled.CheckCircle else Icons.Filled.ErrorOutline,
                  contentDescription = null,
                  tint =
                    if (testResult.isSuccess) SemanticIncome else MaterialTheme.colorScheme.error,
                  modifier = Modifier.size(18.dp),
                )
                Text(
                  text = testResult.message,
                  style = MaterialTheme.typography.bodySmall,
                  color =
                    if (testResult.isSuccess) MaterialTheme.colorScheme.onPrimaryContainer
                    else MaterialTheme.colorScheme.onErrorContainer,
                )
              }
            }
          }

          feedback?.let { msg ->
            Text(
              text = msg,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.primary,
            )
          }
        }
      }
    }

    // Security Architecture & Production Proxy Notice
    item {
      Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = Modifier.fillMaxWidth().testTag("ai_security_notice_card"),
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(Icons.Filled.Security, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text("Keystore Security & Production Notice", style = MaterialTheme.typography.titleSmall)
          }
          Text(
            text =
              "API keys entered here are encrypted on-device with AES-256-GCM backed by Android Keystore in noBackupFilesDir and are never written to logs or backups. " +
                "Before any public production release, move client-side AI calls behind a backend proxy (such as Firebase Cloud Functions) so third-party keys are never shipped or held on client devices.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }
}
