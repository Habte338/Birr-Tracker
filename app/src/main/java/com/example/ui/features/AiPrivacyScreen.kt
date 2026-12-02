package com.example.ui.features

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.ai.AiProvider
import com.example.ui.theme.BirrCard

@Composable
fun AiPrivacyScreen(
  optedOutProviders: Set<AiProvider>,
  onToggleOptOut: (AiProvider, Boolean) -> Unit,
  onBuildPayloadPreview: (String) -> String,
  onOpenAiProviderSettings: () -> Unit,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onBack)

  var previewText by remember {
    mutableStateOf(onBuildPayloadPreview("Summarize my spending and fees in ETB."))
  }

  Column(
    modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      IconButton(
        onClick = onBack,
        modifier = Modifier.testTag("ai_privacy_back_btn"),
      ) {
        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
      }
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = "AI Privacy & Prompt Preview",
          style = MaterialTheme.typography.titleLarge,
          fontWeight = FontWeight.Bold,
        )
        Text(
          text = "Control which AI providers can receive anonymized ledger summaries",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }

    BirrCard(modifier = Modifier.fillMaxWidth().testTag("ai_privacy_opt_out_card")) {
      Column(
        modifier = Modifier.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(
            imageVector = Icons.Filled.PrivacyTip,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
          )
          Text("Provider Opt-Out Controls", style = MaterialTheme.typography.titleMedium)
        }
        Text(
          text = "Opted-out providers are skipped even if configured with an API key or fallback rule.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        AiProvider.entries.forEachIndexed { idx, provider ->
          if (idx > 0) HorizontalDivider()
          val optedOut = provider in optedOutProviders
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
              Text(provider.displayName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
              Text(
                text = if (optedOut) "Opted out — blocked from AI requests" else "Allowed when enabled",
                style = MaterialTheme.typography.labelSmall,
                color =
                  if (optedOut) MaterialTheme.colorScheme.error
                  else MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Switch(
              checked = optedOut,
              onCheckedChange = { onToggleOptOut(provider, it) },
              modifier = Modifier.testTag("ai_opt_out_switch_${provider.storageKey}"),
            )
          }
        }

        OutlinedButton(
          onClick = onOpenAiProviderSettings,
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("ai_privacy_open_keys_btn"),
        ) {
          Icon(Icons.Filled.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(8.dp))
          Text("Configure API Keys & Provider Order")
        }
      }
    }

    BirrCard(modifier = Modifier.fillMaxWidth().testTag("ai_payload_preview_card")) {
      Column(
        modifier = Modifier.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              imageVector = Icons.Filled.Visibility,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
            )
            Text("Exact Payload Sent to AI", style = MaterialTheme.typography.titleMedium)
          }
          Button(
            onClick = {
              previewText = onBuildPayloadPreview("Summarize my spending and fees in ETB.")
            },
            modifier = Modifier.heightIn(min = 48.dp).testTag("ai_privacy_refresh_preview_btn"),
          ) {
            Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Refresh")
          }
        }
        Text(
          text = "Raw SMS bodies, phone numbers, PINs, and encrypted vault keys are never included.",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Surface(
          color = MaterialTheme.colorScheme.surfaceVariant,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(
            text = previewText,
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
            modifier = Modifier.padding(12.dp).testTag("ai_payload_preview_text"),
          )
        }
      }
    }
  }
}
