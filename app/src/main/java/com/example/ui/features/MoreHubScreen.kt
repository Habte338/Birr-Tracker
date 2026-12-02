package com.example.ui.features

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Cached
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Handshake
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Rule
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.theme.BirrCard
import com.example.ui.theme.BirrSectionHeader
import com.example.ui.theme.birrPressable
import com.example.ui.theme.birrStaggeredEntrance

@Composable
fun MoreHubScreen(
  onNavigateSubFeature: (String) -> Unit,
  modifier: Modifier = Modifier,
  listState: LazyListState = rememberLazyListState(),
) {
  LazyColumn(
    state = listState,
    modifier = modifier.fillMaxSize().testTag("more_hub_list"),
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 96.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      BirrSectionHeader(title = "Birr Tracker Advanced Hub")
    }

    val features = listOf(
      Triple("settings", "Settings", "Appearance, Security, Accounts & SMS, AI, Notifications, Backup & Data"),
      Triple("security", "App Lock, Themes & Calendar", "Configure PIN, biometric lock, light/dark themes & Ethiopian calendar"),
      Triple("scanner", "SMS Scanner, Paste & Senders", "Scan SMS inbox, paste bank/Telebirr SMS or detect bank senders"),
      Triple("accounts", "Accounts & Balances", "View and rename connected bank/Telebirr accounts & audit chains"),
      Triple("rules", "Categories & People Rules", "Manage auto-categorization rules, people mappings & custom categories"),
      Triple("sync_ai", "Cloud Sync & AI Insights", "Sync Firestore ledger backup and ask AI about your spending"),
      Triple("ai_settings", "AI Provider Keys & App Check", "Configure Gemini, OpenAI, DeepSeek, Claude keys & fallback order"),
      Triple("backup", "Encrypted Backup (.birrenc)", "Export and restore secure local AES-256 backup files"),
      Triple("ai_privacy", "AI Privacy & Prompt Preview", "Inspect AI payload previews and configure provider opt-outs"),
      Triple("equb", "Equb / Iqub Tracker", "Track contributions, payout turns & pot size"),
      Triple("recurring", "Recurring Bills & Subscriptions", "Manage rent, utilities, airtime & budget commitments"),
      Triple("savings", "Savings Goals", "Set targets, track progress % and watch goal completion"),
      Triple("review", "Review Queue", "Inspect low-confidence SMS parses and unparsed items"),
      Triple("loans", "Loan Ledger", "Money lent and borrowed with weekly reminders"),
      Triple("cash", "Quick Cash Log", "Category presets and daily cash expense totals"),
    )

    items(features.size, key = { features[it].first }) { idx ->
      val (key, title, subtitle) = features[idx]
      BirrCard(
        modifier =
          Modifier.fillMaxWidth()
            .birrStaggeredEntrance(idx)
            .birrPressable { onNavigateSubFeature(key) }
            .testTag("hub_item_$key"),
      ) {
        Row(
          modifier = Modifier.padding(16.dp),
          horizontalArrangement = Arrangement.spacedBy(14.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            imageVector = when (key) {
              "settings" -> Icons.Filled.Settings
              "security" -> Icons.Filled.Security
              "scanner" -> Icons.Filled.Sms
              "accounts" -> Icons.Filled.AccountBalanceWallet
              "rules" -> Icons.Filled.Rule
              "sync_ai" -> Icons.Filled.CloudSync
              "ai_settings" -> Icons.Filled.Key
              "backup" -> Icons.Filled.CloudSync
              "ai_privacy" -> Icons.Filled.AutoAwesome
              "equb" -> Icons.Filled.Groups
              "recurring" -> Icons.Filled.Cached
              "savings" -> Icons.Filled.Savings
              "review" -> Icons.Filled.ViewList
              "loans" -> Icons.Filled.Handshake
              "cash" -> Icons.Filled.Payments
              else -> Icons.Filled.AutoAwesome
            },
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
          )
          Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          }
        }
      }
    }
  }
}
