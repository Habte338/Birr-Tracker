package com.example.ui.features

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material3.LinearProgressIndicator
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
import com.example.domain.model.Money
import com.example.domain.model.SavingsGoal
import com.example.ui.phase3.ExtendedFeaturesUiState
import com.example.ui.theme.BirrCard
import com.example.ui.theme.BirrSectionHeader
import com.example.ui.theme.HeroAccentGold
import com.example.ui.theme.HeroOnGold
import java.math.BigDecimal

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SavingsGoalsScreen(
  state: ExtendedFeaturesUiState,
  onCreateGoal: (String, BigDecimal, Long?, String?) -> Unit,
  onContribute: (SavingsGoal, BigDecimal) -> Unit,
  onDeleteGoal: (Long) -> Unit,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
  openAddOnStart: Boolean = false,
) {
  BackHandler { onBack() }
  val haptics = LocalHapticFeedback.current

  var showCreateDialog by remember(openAddOnStart) { mutableStateOf(openAddOnStart) }
  var nameInput by remember { mutableStateOf("") }
  var targetInput by remember { mutableStateOf("") }

  LazyColumn(
    modifier = modifier.fillMaxSize().testTag("savings_screen_list"),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        BirrSectionHeader(title = "Savings Goals")
        Button(
          onClick = { showCreateDialog = true },
          colors = ButtonDefaults.buttonColors(containerColor = HeroAccentGold, contentColor = HeroOnGold),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.testTag("create_goal_btn"),
        ) {
          Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
          Text(" New Goal")
        }
      }
    }

    if (showCreateDialog) {
      item {
        BirrCard(modifier = Modifier.fillMaxWidth().testTag("savings_add_form")) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Create Savings Goal", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            OutlinedTextField(
              value = nameInput,
              onValueChange = { nameInput = it },
              label = { Text("Goal Name (e.g. Emergency Fund, New Laptop)") },
              singleLine = true,
              modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
              value = targetInput,
              onValueChange = { targetInput = it },
              label = { Text("Target Amount (ETB)") },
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
                  val target = Money.parseEtb(targetInput) ?: BigDecimal.ZERO
                  if (nameInput.isNotBlank() && target > BigDecimal.ZERO) {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onCreateGoal(nameInput, target, null, null)
                    nameInput = ""
                    targetInput = ""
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

    if (state.savingsGoals.isEmpty()) {
      item {
        BirrCard(modifier = Modifier.fillMaxWidth()) {
          Text(
            text = "No savings goals created yet. Tap New Goal above to set financial targets and track progress.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(18.dp),
          )
        }
      }
    } else {
      items(state.savingsGoals, key = { it.id }) { goal ->
        val pct = goal.progressPercent
        BirrCard(modifier = Modifier.fillMaxWidth().testTag("goal_card_${goal.id}")) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(text = goal.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
              Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(8.dp)) {
                Text(
                  text = "$pct%",
                  style = MaterialTheme.typography.labelMedium,
                  color = MaterialTheme.colorScheme.onPrimaryContainer,
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
              }
            }
            LinearProgressIndicator(
              progress = { (pct / 100f).coerceIn(0f, 1f) },
              modifier = Modifier.fillMaxWidth().height(8.dp),
            )
            Text(
              text = "${Money.formatDisplayEtb(goal.currentAmount, false)} saved of ${Money.formatDisplayEtb(goal.targetAmount, false)} target",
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
                  onContribute(goal, BigDecimal("500.00"))
                },
                modifier = Modifier.weight(1f).testTag("goal_contribute_${goal.id}"),
              ) {
                Text("+ 500 ETB Deposit")
              }
              OutlinedButton(
                onClick = {
                  haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                  onDeleteGoal(goal.id)
                },
                modifier = Modifier.testTag("goal_delete_${goal.id}"),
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
