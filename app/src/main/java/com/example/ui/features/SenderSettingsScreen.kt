package com.example.ui.features

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.security.SenderChannelCatalog
import com.example.domain.model.Account
import com.example.domain.model.SenderConfiguration
import com.example.ui.theme.BirrCard

@Composable
fun SenderSettingsScreen(
  senderConfiguration: SenderConfiguration,
  accounts: List<Account>,
  disabledSenders: Set<String>,
  onToggleSender: (senderId: String, enabled: Boolean) -> Unit,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onBack)

  val options =
    remember(senderConfiguration, accounts) {
      val configured =
        senderConfiguration.telebirrSenders +
          senderConfiguration.boaSenders +
          senderConfiguration.cbeSenders
      val accountKeys = accounts.map { it.senderKey }.toSet()
      SenderChannelCatalog.buildOptions(configuredSenderIds = configured, extraAccountKeys = accountKeys)
    }

  Column(modifier = modifier.fillMaxSize()) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      IconButton(
        onClick = onBack,
        modifier =
          Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .testTag("sender_settings_back_btn"),
      ) {
        Icon(
          imageVector = Icons.AutoMirrored.Filled.ArrowBack,
          contentDescription = "Back to Settings",
        )
      }
      Spacer(modifier = Modifier.width(4.dp))
      Text(
        text = "Bank & Wallet Senders",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.semantics { heading() },
      )
    }
    HorizontalDivider()

    LazyColumn(
      modifier = Modifier.fillMaxSize().testTag("sender_settings_list"),
      contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 96.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      item {
        Text(
          text =
            "Choose which Ethiopian banks and mobile wallets can automatically import SMS transactions. Disabled senders are skipped.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
        )
      }
      items(options, key = { it.id }) { option ->
        val isEnabled = !SenderChannelCatalog.isSenderDisabled(option.id, disabledSenders)
        val icon =
          if (option.id in setOf("TELEBIRR", "CBE_BIRR", "MPESA")) {
            Icons.Filled.PhoneAndroid
          } else {
            Icons.Filled.AccountBalance
          }
        BirrCard(modifier = Modifier.fillMaxWidth()) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Icon(
              imageVector = icon,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
              Text(
                text = option.displayName,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
              )
              Text(
                text =
                  if (option.isCustom) {
                    "Custom sender · ${if (isEnabled) "Active" else "Paused"}"
                  } else {
                    "${option.shortTag} · ${if (isEnabled) "Active" else "Paused"}"
                  },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Switch(
              checked = isEnabled,
              onCheckedChange = { checked -> onToggleSender(option.id, checked) },
              modifier = Modifier.testTag("sender_toggle_${option.id}"),
            )
          }
        }
      }
    }
  }
}
