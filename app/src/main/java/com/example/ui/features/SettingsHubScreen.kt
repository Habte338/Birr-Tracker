package com.example.ui.features

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.security.AnimationMode
import com.example.core.security.BirrNumberFormat
import com.example.core.security.LedgerDefaultPeriod
import com.example.core.security.NotificationSettingsConfig
import com.example.core.security.SecuritySettingsConfig
import com.example.domain.model.Account
import com.example.ui.theme.BirrCard
import com.example.ui.theme.birrPressable
import com.example.ui.theme.rememberIsLowRamDevice
import com.example.ui.theme.rememberSystemReduceMotion

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsHubScreen(
  securitySettings: SecuritySettingsConfig,
  cloudSyncEnabled: Boolean,
  onSelectAnimationMode: (AnimationMode) -> Unit,
  onToggleCloudSync: (Boolean) -> Unit,
  onNavigateDestination: (String) -> Unit,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
  notificationSettings: NotificationSettingsConfig = NotificationSettingsConfig(),
  accounts: List<Account> = emptyList(),
  disabledSendersCount: Int = 0,
  ownTransferMatchingEnabled: Boolean = true,
  ledgerDefaultPeriod: LedgerDefaultPeriod = LedgerDefaultPeriod.MONTHLY,
  widgetEnabled: Boolean = true,
  widgetAccountIds: Set<Long> = emptySet(),
  equbCount: Int = 0,
  savingsGoalsCount: Int = 0,
  recurringBillsCount: Int = 0,
  recurringSubscriptionsCount: Int = 0,
  onToggleHaptics: (Boolean) -> Unit = {},
  onToggleBalanceMaskDefault: (Boolean) -> Unit = {},
  onToggleOwnTransferMatching: (Boolean) -> Unit = {},
  onToggleDailySummary: (Boolean) -> Unit = {},
  onToggleWeeklySummary: (Boolean) -> Unit = {},
  onToggleMonthlySummary: (Boolean) -> Unit = {},
  onSetSummaryDeliveryTime: (Int, Int) -> Unit = { _, _ -> },
  onToggleBudgetAlert80: (Boolean) -> Unit = {},
  onToggleBudgetAlert100: (Boolean) -> Unit = {},
  onSelectNumberFormat: (BirrNumberFormat) -> Unit = {},
  onSelectLedgerDefaultPeriod: (LedgerDefaultPeriod) -> Unit = {},
  onToggleWidgetEnabled: (Boolean) -> Unit = {},
  onSelectAllWidgetAccounts: () -> Unit = {},
  onToggleWidgetAccount: (Long) -> Unit = {},
) {
  BackHandler(onBack = onBack)
  val systemReduceMotion = rememberSystemReduceMotion()
  val isLowRam = rememberIsLowRamDevice()
  val activeAnimationMode = securitySettings.effectiveAnimationMode(systemReduceMotion, isLowRam)

  Column(modifier = modifier.fillMaxSize()) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      IconButton(
        onClick = onBack,
        modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp).testTag("settings_back_btn"),
      ) {
        Icon(
          imageVector = Icons.AutoMirrored.Filled.ArrowBack,
          contentDescription = "Back to More",
        )
      }
      Spacer(modifier = Modifier.width(4.dp))
      Text(
        text = "Settings",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.semantics { heading() },
      )
    }
    HorizontalDivider()

    LazyColumn(
      modifier = Modifier.fillMaxSize().testTag("settings_hub_list"),
      contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 96.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      // 1. Appearance
      item {
        SettingsGroupHeader(title = "Appearance", testTag = "settings_section_appearance")
      }
      item {
        BirrCard(modifier = Modifier.fillMaxWidth()) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SettingsLinkRow(
              icon = Icons.Filled.Palette,
              title = "Theme, Language, Masking & Motion",
              subtitle = "Theme (${securitySettings.themeMode.label}), Amharic/English, calendar, animations (${activeAnimationMode.label})",
              testTag = "settings_item_appearance",
              onClick = { onNavigateDestination("security") },
            )
            HorizontalDivider()
            SettingsToggleRow(
              title = "Haptic feedback",
              subtitle = "Tactile vibration for keypad presses, swipes, and PIN errors",
              checked = securitySettings.hapticsEnabled,
              onCheckedChange = onToggleHaptics,
              testTag = "settings_haptics_switch",
            )
          }
        }
      }

      // 2. Accounts & SMS
      item {
        SettingsGroupHeader(title = "Accounts & SMS", testTag = "settings_section_accounts_sms")
      }
      item {
        BirrCard(modifier = Modifier.fillMaxWidth()) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SettingsLinkRow(
              icon = Icons.Filled.AccountBalance,
              title = "Bank & Wallet Senders",
              subtitle =
                if (disabledSendersCount == 0) {
                  "All supported banks & mobile wallets enabled"
                } else {
                  "$disabledSendersCount sender(s) paused — tap to manage"
                },
              testTag = "settings_item_senders",
              onClick = { onNavigateDestination("senders") },
            )
            HorizontalDivider()
            SettingsToggleRow(
              title = "Own-transfer matching",
              subtitle = "Automatically pair matching transfers between your own accounts",
              checked = ownTransferMatchingEnabled,
              onCheckedChange = onToggleOwnTransferMatching,
              testTag = "settings_own_transfer_switch",
            )
            HorizontalDivider()
            SettingsLinkRow(
              icon = Icons.Filled.AccountBalanceWallet,
              title = "Accounts & Balances",
              subtitle = "Rename connected bank/Telebirr accounts and audit balance chains",
              testTag = "settings_item_accounts",
              onClick = { onNavigateDestination("accounts") },
            )
            HorizontalDivider()
            SettingsLinkRow(
              icon = Icons.Filled.Sms,
              title = "SMS Scanner & Paste",
              subtitle = "Scan SMS inbox, paste messages & bind own phone numbers",
              testTag = "settings_item_scanner",
              onClick = { onNavigateDestination("scanner") },
            )
          }
        }
      }

      // 3. Notifications
      item {
        SettingsGroupHeader(title = "Notifications", testTag = "settings_section_notifications")
      }
      item {
        NotificationsSettingsCard(
          notificationSettings = notificationSettings,
          onSetSummaryDeliveryTime = onSetSummaryDeliveryTime,
          onToggleBudgetAlert80 = onToggleBudgetAlert80,
          onToggleBudgetAlert100 = onToggleBudgetAlert100,
          onOpenSecurityNotifications = { onNavigateDestination("security") },
        )
      }

      // 4. Money plans
      item {
        SettingsGroupHeader(title = "Money plans", testTag = "settings_section_money_plans")
      }
      item {
        BirrCard(modifier = Modifier.fillMaxWidth()) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            MoneyPlanRow(
              icon = Icons.Filled.Groups,
              title = "Equb",
              count = equbCount,
              countLabel = "$equbCount active group(s)",
              emptyLabel = "No Equb groups yet",
              testTag = "settings_plan_equb",
              buttonTestTag = "settings_plan_equb_btn",
              onClick = { onNavigateDestination(if (equbCount == 0) "equb_add" else "equb") },
            )
            HorizontalDivider()
            MoneyPlanRow(
              icon = Icons.Filled.Savings,
              title = "Savings goals",
              count = savingsGoalsCount,
              countLabel = "$savingsGoalsCount goal(s) tracked",
              emptyLabel = "No savings goals yet",
              testTag = "settings_plan_savings",
              buttonTestTag = "settings_plan_savings_btn",
              onClick = { onNavigateDestination(if (savingsGoalsCount == 0) "savings_add" else "savings") },
            )
            HorizontalDivider()
            MoneyPlanRow(
              icon = Icons.Filled.ReceiptLong,
              title = "Bills",
              count = recurringBillsCount,
              countLabel = "$recurringBillsCount recurring bill(s)",
              emptyLabel = "No recurring bills yet",
              testTag = "settings_plan_bills",
              buttonTestTag = "settings_plan_bills_btn",
              onClick = { onNavigateDestination(if (recurringBillsCount == 0) "recurring_add" else "recurring") },
            )
            HorizontalDivider()
            MoneyPlanRow(
              icon = Icons.Filled.Repeat,
              title = "Subscriptions",
              count = recurringSubscriptionsCount,
              countLabel = "$recurringSubscriptionsCount subscription(s)",
              emptyLabel = "No subscriptions yet",
              testTag = "settings_plan_subscriptions",
              buttonTestTag = "settings_plan_subscriptions_btn",
              onClick = { onNavigateDestination(if (recurringSubscriptionsCount == 0) "recurring_subscription_add" else "recurring") },
            )
          }
        }
      }

      // 5. Money and display
      item {
        SettingsGroupHeader(title = "Money and display", testTag = "settings_section_money_display")
      }
      item {
        MoneyAndDisplaySettingsCard(
          numberFormat = securitySettings.numberFormat,
          ledgerDefaultPeriod = ledgerDefaultPeriod,
          onSelectNumberFormat = onSelectNumberFormat,
          onSelectLedgerDefaultPeriod = onSelectLedgerDefaultPeriod,
        )
      }

      // 5. Home widget
      item {
        SettingsGroupHeader(title = "Home widget", testTag = "settings_section_home_widget")
      }
      item {
        HomeWidgetSettingsCard(
          widgetEnabled = widgetEnabled,
          accounts = accounts,
          selectedAccountIds = widgetAccountIds,
          onToggleWidgetEnabled = onToggleWidgetEnabled,
          onSelectAllAccounts = onSelectAllWidgetAccounts,
          onToggleAccount = onToggleWidgetAccount,
        )
      }

      // 6. Security
      item {
        SettingsGroupHeader(title = "Security", testTag = "settings_section_security")
      }
      item {
        BirrCard(modifier = Modifier.fillMaxWidth()) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SettingsLinkRow(
              icon = Icons.Filled.Lock,
              title = "App Lock, PIN (4–7 Digits) & Auto-Lock",
              subtitle =
                if (securitySettings.hasPinConfigured && securitySettings.appLockEnabled) {
                  "Active (${securitySettings.pinLength}-digit PIN) · Auto-lock ${formatAutoLockLabel(securitySettings.autoLockTimeoutSeconds)} · FLAG_SECURE"
                } else {
                  "Configure 4–7 digit PIN, biometrics, auto-lock delay & screenshot shield"
                },
              testTag = "settings_item_security",
              onClick = { onNavigateDestination("security") },
            )
          }
        }
      }

      // 7. AI
      item {
        SettingsGroupHeader(title = "AI", testTag = "settings_section_ai")
      }
      item {
        BirrCard(modifier = Modifier.fillMaxWidth()) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SettingsLinkRow(
              icon = Icons.Filled.Key,
              title = "AI Provider Keys & Fallback Order",
              subtitle = "Configure Gemini, OpenAI, DeepSeek, Claude keys and provider priority",
              testTag = "settings_item_ai_settings",
              onClick = { onNavigateDestination("ai_settings") },
            )
            HorizontalDivider()
            SettingsLinkRow(
              icon = Icons.Filled.PrivacyTip,
              title = "AI Privacy & Prompt Preview",
              subtitle = "Inspect exact anonymized AI payloads and provider opt-out controls",
              testTag = "settings_item_ai_privacy",
              onClick = { onNavigateDestination("ai_privacy") },
            )
            HorizontalDivider()
            SettingsLinkRow(
              icon = Icons.Filled.AutoAwesome,
              title = "AI Spending Insights",
              subtitle = "Ask questions about your ledger with confirm-before-send preview",
              testTag = "settings_item_sync_ai_insights",
              onClick = { onNavigateDestination("sync_ai") },
            )
          }
        }
      }

      // 8. Backup & Data
      item {
        SettingsGroupHeader(title = "Backup & Data", testTag = "settings_section_backup_data")
      }
      item {
        BirrCard(modifier = Modifier.fillMaxWidth()) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SettingsToggleRow(
              title = "Cloud Sync",
              subtitle =
                if (cloudSyncEnabled) {
                  "Enabled — syncs structured ledger data to your Google account"
                } else {
                  "Off — keeps Google Sign-In active with zero uploads"
                },
              checked = cloudSyncEnabled,
              onCheckedChange = onToggleCloudSync,
              testTag = "settings_cloud_sync_switch",
            )
            HorizontalDivider()
            SettingsLinkRow(
              icon = Icons.Filled.CloudSync,
              title = "Cloud Sync & Restore Status",
              subtitle = "Inspect cloud counts and run manual sync when enabled",
              testTag = "settings_item_sync_ai",
              onClick = { onNavigateDestination("sync_ai") },
            )
            HorizontalDivider()
            SettingsLinkRow(
              icon = Icons.Filled.Lock,
              title = "Encrypted Backup (.birrenc)",
              subtitle = "Export and restore AES-256-GCM local backup archives",
              testTag = "settings_item_backup",
              onClick = { onNavigateDestination("backup") },
            )
            HorizontalDivider()
            SettingsLinkRow(
              icon = Icons.Filled.Assessment,
              title = "Reports & Export",
              subtitle = "Filter by period or person and export CSV or PDF reports",
              testTag = "settings_item_reports",
              onClick = { onNavigateDestination("reports") },
            )
          }
        }
      }
    }
  }
}

@Composable
private fun SettingsGroupHeader(title: String, testTag: String) {
  Text(
    text = title,
    style = MaterialTheme.typography.titleSmall,
    fontWeight = FontWeight.Bold,
    color = MaterialTheme.colorScheme.primary,
    modifier = Modifier.padding(horizontal = 4.dp).semantics { heading() }.testTag(testTag),
  )
}

@Composable
private fun SettingsLinkRow(
  icon: ImageVector,
  title: String,
  subtitle: String,
  testTag: String,
  onClick: () -> Unit,
) {
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .defaultMinSize(minHeight = 48.dp)
        .birrPressable(onClick = onClick)
        .padding(vertical = 4.dp)
        .testTag(testTag),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = MaterialTheme.colorScheme.primary,
    )
    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(text = title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    Icon(
      imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
      contentDescription = null,
      tint = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

@Composable
private fun MoneyPlanRow(
  icon: ImageVector,
  title: String,
  count: Int,
  countLabel: String,
  emptyLabel: String,
  testTag: String,
  buttonTestTag: String,
  onClick: () -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag(testTag),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = MaterialTheme.colorScheme.primary,
    )
    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(text = title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
      Text(
        text = if (count > 0) countLabel else emptyLabel,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    OutlinedButton(
      onClick = onClick,
      modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag(buttonTestTag),
    ) {
      Text(if (count > 0) "Manage" else "Add")
    }
  }
}

private fun formatAutoLockLabel(seconds: Int): String =
  when (seconds) {
    0 -> "Immediate"
    30 -> "30s"
    60 -> "1 min"
    300 -> "5 min"
    900 -> "15 min"
    else -> "${seconds}s"
  }
