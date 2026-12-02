package com.example.ui.features

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.security.BirrNumberFormat
import com.example.core.security.LedgerDefaultPeriod
import com.example.core.security.NotificationSettingsConfig
import com.example.domain.model.Account
import com.example.ui.theme.BirrCard
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationsSettingsCard(
  notificationSettings: NotificationSettingsConfig,
  onToggleDailySummary: (Boolean) -> Unit,
  onToggleWeeklySummary: (Boolean) -> Unit,
  onToggleMonthlySummary: (Boolean) -> Unit,
  onSetSummaryDeliveryTime: (hour: Int, minute: Int) -> Unit,
  onToggleBudgetAlert80: (Boolean) -> Unit,
  onToggleBudgetAlert100: (Boolean) -> Unit,
  onOpenSecurityNotifications: () -> Unit,
) {
  var showTimePicker by remember { mutableStateOf(false) }

  BirrCard(modifier = Modifier.fillMaxWidth()) {
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      SettingsToggleRow(
        title = "Daily summary",
        subtitle = "End-of-day total spend and cashflow summary",
        checked = notificationSettings.dailySummaryEnabled,
        onCheckedChange = onToggleDailySummary,
        testTag = "settings_summary_daily_switch",
      )
      HorizontalDivider()
      SettingsToggleRow(
        title = "Weekly summary",
        subtitle = "Sunday summary of week spend and top categories",
        checked = notificationSettings.weeklySummaryEnabled,
        onCheckedChange = onToggleWeeklySummary,
        testTag = "settings_summary_weekly_switch",
      )
      HorizontalDivider()
      SettingsToggleRow(
        title = "Monthly summary",
        subtitle = "End-of-month ledger totals and savings snapshot",
        checked = notificationSettings.monthlySummaryEnabled,
        onCheckedChange = onToggleMonthlySummary,
        testTag = "settings_summary_monthly_switch",
      )
      HorizontalDivider()
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
          Text("Summary delivery time", style = MaterialTheme.typography.titleSmall)
          Text(
            text =
              String.format(
                Locale.US,
                "Scheduled at %02d:%02d",
                notificationSettings.summaryHour,
                notificationSettings.summaryMinute,
              ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        OutlinedButton(
          onClick = { showTimePicker = true },
          modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("settings_summary_time_btn"),
        ) {
          Icon(imageVector = Icons.Filled.Schedule, contentDescription = null)
          Text(
            text =
              " " +
                String.format(
                  Locale.US,
                  "%02d:%02d",
                  notificationSettings.summaryHour,
                  notificationSettings.summaryMinute,
                ),
            fontWeight = FontWeight.SemiBold,
          )
        }
      }
      HorizontalDivider()
      SettingsToggleRow(
        title = "Budget alert at 80%",
        subtitle = "Warn when a category reaches 80% of its monthly limit",
        checked = notificationSettings.budgetAlert80Enabled,
        onCheckedChange = onToggleBudgetAlert80,
        testTag = "settings_budget_80_switch",
      )
      HorizontalDivider()
      SettingsToggleRow(
        title = "Budget alert at 100%",
        subtitle = "Notify when a category reaches or exceeds its limit",
        checked = notificationSettings.budgetAlert100Enabled,
        onCheckedChange = onToggleBudgetAlert100,
        testTag = "settings_budget_100_switch",
      )
      HorizontalDivider()
      OutlinedButton(
        onClick = onOpenSecurityNotifications,
        modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("settings_item_notifications"),
      ) {
        Text("All Alerts, Quick-Add & Loan Reminders")
      }
    }
  }

  if (showTimePicker) {
    val pickerState =
      rememberTimePickerState(
        initialHour = notificationSettings.summaryHour,
        initialMinute = notificationSettings.summaryMinute,
        is24Hour = true,
      )
    AlertDialog(
      onDismissRequest = { showTimePicker = false },
      title = { Text("Summary Delivery Time") },
      text = { TimePicker(state = pickerState) },
      confirmButton = {
        TextButton(
          onClick = {
            onSetSummaryDeliveryTime(pickerState.hour, pickerState.minute)
            showTimePicker = false
          },
          modifier = Modifier.testTag("summary_time_confirm_btn"),
        ) {
          Text("Save")
        }
      },
      dismissButton = {
        TextButton(onClick = { showTimePicker = false }) { Text("Cancel") }
      },
    )
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MoneyAndDisplaySettingsCard(
  numberFormat: BirrNumberFormat,
  ledgerDefaultPeriod: LedgerDefaultPeriod,
  onSelectNumberFormat: (BirrNumberFormat) -> Unit,
  onSelectLedgerDefaultPeriod: (LedgerDefaultPeriod) -> Unit,
) {
  BirrCard(modifier = Modifier.fillMaxWidth()) {
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Text("Number format", style = MaterialTheme.typography.titleSmall)
      Text(
        text = "Preview: ${numberFormat.example}",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        BirrNumberFormat.entries.forEach { format ->
          FilterChip(
            selected = numberFormat == format,
            onClick = { onSelectNumberFormat(format) },
            label = { Text(format.label) },
            modifier = Modifier.testTag("settings_number_format_${format.storageKey}"),
          )
        }
      }
      HorizontalDivider()
      Text("Ledger default period", style = MaterialTheme.typography.titleSmall)
      Text(
        text = "Default time window when viewing the Ledger tab",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        LedgerDefaultPeriod.entries.forEach { period ->
          FilterChip(
            selected = ledgerDefaultPeriod == period,
            onClick = { onSelectLedgerDefaultPeriod(period) },
            label = { Text(period.label) },
            modifier = Modifier.testTag("settings_ledger_period_${period.storageKey}"),
          )
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeWidgetSettingsCard(
  widgetEnabled: Boolean,
  accounts: List<Account>,
  selectedAccountIds: Set<Long>,
  onToggleWidgetEnabled: (Boolean) -> Unit,
  onSelectAllAccounts: () -> Unit,
  onToggleAccount: (Long) -> Unit,
) {
  val activeAccounts = remember(accounts) { accounts.filter { !it.isArchived } }
  val isAllSelected = selectedAccountIds.isEmpty()

  BirrCard(modifier = Modifier.fillMaxWidth()) {
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      SettingsToggleRow(
        title = "Home widget enabled",
        subtitle = "Show today's spend total and Quick Cash button on your home screen",
        checked = widgetEnabled,
        onCheckedChange = onToggleWidgetEnabled,
        testTag = "settings_widget_enabled_switch",
      )
      HorizontalDivider()
      Text("Widget accounts", style = MaterialTheme.typography.titleSmall)
      Text(
        text =
          if (isAllSelected) {
            "Showing today's spend across all active accounts"
          } else {
            "Filtered to ${selectedAccountIds.size} selected account(s)"
          },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(
          selected = isAllSelected,
          enabled = widgetEnabled,
          onClick = onSelectAllAccounts,
          label = { Text("All Accounts") },
          modifier = Modifier.testTag("settings_widget_accounts_all"),
        )
        activeAccounts.forEach { account ->
          val checked = isAllSelected || account.id in selectedAccountIds
          FilterChip(
            selected = checked,
            enabled = widgetEnabled,
            onClick = { onToggleAccount(account.id) },
            label = { Text(account.displayName) },
            modifier = Modifier.testTag("settings_widget_account_${account.id}"),
          )
        }
      }
    }
  }
}

@Composable
fun SettingsToggleRow(
  title: String,
  subtitle: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
  testTag: String,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier = modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
      Text(text = title, style = MaterialTheme.typography.titleSmall)
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    Switch(
      checked = checked,
      onCheckedChange = onCheckedChange,
      modifier = Modifier.testTag(testTag),
    )
  }
}
