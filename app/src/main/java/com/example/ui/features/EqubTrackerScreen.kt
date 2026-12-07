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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import com.example.domain.model.EqubFrequency
import com.example.domain.model.EqubGroup
import com.example.domain.model.Money
import com.example.ui.phase3.ExtendedFeaturesUiState
import com.example.ui.theme.BirrCard
import com.example.ui.theme.BirrSectionHeader
import com.example.ui.theme.HeroAccentGold
import com.example.ui.theme.HeroOnGold
import java.math.BigDecimal

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EqubTrackerScreen(
  state: ExtendedFeaturesUiState,
  onCreateGroup: (String, BigDecimal, String, Int, Int, EqubFrequency, Long, String?) -> Unit,
  onLogContribution: (EqubGroup, Boolean, Long?, Long?) -> Unit,
  onMarkPayout: (EqubGroup, Boolean, Long?) -> Unit,
  onArchiveGroup: (EqubGroup, Boolean) -> Unit,
  onDeleteGroup: (Long) -> Unit,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
  openAddOnStart: Boolean = false,
) {
  BackHandler { onBack() }
  val haptics = LocalHapticFeedback.current

  var showCreateDialog by remember(openAddOnStart) { mutableStateOf(openAddOnStart) }
  var nameInput by remember { mutableStateOf("") }
  var amountInput by remember { mutableStateOf("") }
  var membersInput by remember { mutableStateOf("10") }
  var turnInput by remember { mutableStateOf("1") }

  LazyColumn(
    modifier = modifier.fillMaxSize().testTag("equb_screen_list"),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        BirrSectionHeader(title = "Equb / Iqub Tracker")
        Button(
          onClick = { showCreateDialog = true },
          colors = ButtonDefaults.buttonColors(containerColor = HeroAccentGold, contentColor = HeroOnGold),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.testTag("create_equb_btn"),
        ) {
          Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
          Text(" New Equb")
        }
      }
    }

    if (showCreateDialog) {
      item {
        BirrCard(modifier = Modifier.fillMaxWidth().testTag("equb_add_form")) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Create New Equb Group", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            OutlinedTextField(
              value = nameInput,
              onValueChange = { nameInput = it },
              label = { Text("Equb Name (e.g. Office Equb)") },
              singleLine = true,
              modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
              value = amountInput,
              onValueChange = { amountInput = it },
              label = { Text("Contribution Amount per Round (ETB)") },
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
              singleLine = true,
              modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              OutlinedTextField(
                value = membersInput,
                onValueChange = { membersInput = it },
                label = { Text("Members") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.weight(1f),
              )
              OutlinedTextField(
                value = turnInput,
                onValueChange = { turnInput = it },
                label = { Text("My Payout Turn") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.weight(1f),
              )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              OutlinedButton(onClick = { showCreateDialog = false }, modifier = Modifier.weight(1f)) {
                Text("Cancel")
              }
              Button(
                onClick = {
                  val amt = Money.parseEtb(amountInput) ?: BigDecimal.ZERO
                  val mem = membersInput.toIntOrNull() ?: 10
                  val trn = turnInput.toIntOrNull() ?: 1
                  if (amt > BigDecimal.ZERO) {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onCreateGroup(nameInput, amt, "ETB", mem, trn, EqubFrequency.MONTHLY, System.currentTimeMillis() + 30L*24*3600*1000L, null)
                    nameInput = ""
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

    if (state.equbGroups.isEmpty()) {
      item {
        BirrCard(modifier = Modifier.fillMaxWidth()) {
          Text(
            text = "No active Equb groups. Tap New Equb above to track traditional rotating savings pools and payout turns.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(18.dp),
          )
        }
      }
    } else {
      items(state.equbGroups, key = { it.id }) { group ->
        val paidRoundsCount = state.equbContributions.count { it.equbId == group.id }
        BirrCard(modifier = Modifier.fillMaxWidth().testTag("equb_card_${group.id}")) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(text = group.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
              Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(8.dp)) {
                Text(
                  text = "Turn #${group.payoutTurn} of ${group.memberCount}",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onPrimaryContainer,
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
              }
            }
            Text(
              text = "Contribution: ${Money.formatDisplayEtb(group.contributionAmount, false)} per round · Total Pot: ${Money.formatDisplayEtb(group.totalPotAmount, false)}",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
              text = "Completed rounds: $paidRoundsCount · Payout received: ${if (group.hasReceivedPayout) "Yes" else "Pending"}",
              style = MaterialTheme.typography.bodySmall,
            )
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              OutlinedButton(
                onClick = {
                  haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                  onLogContribution(group, true, null, null)
                },
                modifier = Modifier.weight(1f).testTag("equb_contrib_${group.id}"),
              ) {
                Text("Log Contribution")
              }
              if (!group.hasReceivedPayout) {
                Button(
                  onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onMarkPayout(group, true, null)
                  },
                  modifier = Modifier.weight(1f).testTag("equb_payout_${group.id}"),
                ) {
                  Text("Receive Payout")
                }
              }
            }
          }
        }
      }
    }
  }
}
