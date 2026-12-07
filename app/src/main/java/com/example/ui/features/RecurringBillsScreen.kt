package com.example.ui.features

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.domain.model.Money
import com.example.domain.model.RecurringFrequency
import com.example.domain.model.RecurringRule
import com.example.domain.model.TransactionType
import com.example.ui.phase3.ExtendedFeaturesUiState
import com.example.ui.theme.BirrCard
import com.example.ui.theme.BirrSectionHeader
import com.example.ui.theme.HeroAccentGold
import com.example.ui.theme.HeroOnGold
import java.math.BigDecimal

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecurringBillsScreen(
  state: ExtendedFeaturesUiState,
  onCreateRule: (String, BigDecimal, String, TransactionType, Long?, Long?, RecurringFrequency, Int, Long, Int, String?) -> Unit,
  onToggleEnabled: (RecurringRule, Boolean) -> Unit,
  onLogNow: (RecurringRule) -> Unit,
  onDeleteRule: (Long) -> Unit,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
  openAddOnStart: Boolean = false,
  initialIsSubscription: Boolean = false,
) {
  BackHandler { onBack() }
  val haptics = LocalHapticFeedback.current

  var showCreateDialog by remember(openAddOnStart) { mutableStateOf(openAddOnStart) }
  var isSubscription by remember(initialIsSubscription) { mutableStateOf(initialIsSubscription) }
  var titleInput by remember { mutableStateOf("") }
  var amountInput by remember { mutableStateOf("") }

  LazyColumn(
    modifier = modifier.fillMaxSize().testTag("recurring_screen_list"),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        BirrSectionHeader(title = "Recurring Bills & Subscriptions")
        Button(
          onClick = {
            isSubscription = false
            showCreateDialog = true
          },
          colors = ButtonDefaults.buttonColors(containerColor = HeroAccentGold, contentColor = HeroOnGold),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.testTag("create_recurring_btn"),
        ) {
          Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
          Text(" New Bill")
        }
      }
    }

    if (showCreateDialog) {
      item {
        BirrCard(modifier = Modifier.fillMaxWidth().testTag("recurring_add_form")) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
              text = if (isSubscription) "Add Subscription" else "Add Recurring Bill",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
              modifier = Modifier.testTag("recurring_add_form_title"),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              FilterChip(
                selected = !isSubscription,
                onClick = { isSubscription = false },
                label = { Text("Bill") },
                modifier = Modifier.testTag("recurring_type_bill_chip"),
              )
              FilterChip(
                selected = isSubscription,
                onClick = { isSubscription = true },
                label = { Text("Subscription") },
                modifier = Modifier.testTag("recurring_type_subscription_chip"),
              )
            }
            OutlinedTextField(
              value = titleInput,
              onValueChange = { titleInput = it },
              label = {
                Text(
                  if (isSubscription) "Subscription Title (e.g. Netflix, Fiber Wi-Fi)"
                  else "Bill Title (e.g. House Rent, Fiber Wi-Fi)"
                )
              },
              singleLine = true,
              modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
              value = amountInput,
              onValueChange = { amountInput = it },
              label = { Text("Amount (ETB)") },
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
              singleLine = true,
              modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              OutlinedButton(onClick = { showCreateDialog = false }, modifier = Modifier.weight(1f)) {
                Text("Cancel")
              }
              Button(
                onClick = {
                  val amt = Money.parseEtb(amountInput) ?: BigDecimal.ZERO
                  if (titleInput.isNotBlank() && amt > BigDecimal.ZERO) {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onCreateRule(
                      titleInput, amt, "ETB", TransactionType.EXPENSE, null, null,
                      RecurringFrequency.MONTHLY, 30, System.currentTimeMillis() + 15L*24*3600*1000L, 2,
                      if (isSubscription) "Subscription" else null,
                    )
                    titleInput = ""
                    amountInput = ""
                    showCreateDialog = false
                  }
                },
                modifier = Modifier.weight(1f),
              ) {
                Text("Save")
              }
            }
          }
        }
      }
    }

    if (state.recurringRules.isEmpty()) {
      item {
        BirrCard(modifier = Modifier.fillMaxWidth()) {
          Text(
            text = "No recurring bills or subscriptions configured. Tap New Bill above to track rent, airtime, and subscriptions.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(18.dp),
          )
        }
      }
    } else {
      items(state.recurringRules, key = { it.id }) { rule ->
        BirrCard(modifier = Modifier.fillMaxWidth().testTag("recurring_card_${rule.id}")) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(text = rule.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
              Switch(
                checked = rule.isEnabled,
                onCheckedChange = { onToggleEnabled(rule, it) },
                modifier = Modifier.testTag("recurring_switch_${rule.id}"),
              )
            }
            Text(
              text = "${Money.formatDisplayEtb(rule.amount, false)} · ${rule.frequency.label}",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Button(
                onClick = {
                  haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                  onLogNow(rule)
                },
                modifier = Modifier.weight(1f).testTag("recurring_log_${rule.id}"),
              ) {
                Text("Log Payment Now")
              }
              OutlinedButton(
                onClick = {
                  haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                  onDeleteRule(rule.id)
                },
                modifier = Modifier.testTag("recurring_delete_${rule.id}"),
              ) {
                Text("Delete")
              }
            }
          }
        }
      }
    }
  }
}
