package com.example.ui.phase3

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.categorization.PersonCategorySummary
import com.example.domain.model.Category
import com.example.domain.model.Money
import com.example.domain.model.RuleMatchType

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RulesSettingsTab(
  state: BirrTrackerUiState,
  onCreateRule: (String, RuleMatchType, Long, Int) -> Unit,
  onCreateCustomCategory: (String) -> Unit,
  onCreateCategoryAndSelect: (String, (Long) -> Unit) -> Unit = { _, _ -> },
  onAssignPersonCategory: (String, Long, Boolean, Boolean) -> Unit = { _, _, _, _ -> },
  onToggleRule: (Long, Boolean) -> Unit,
  onDeleteRule: (Long) -> Unit,
  onRerunRules: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val categoriesById = remember(state.categories) { state.categories.associateBy { it.id } }
  var showAddRuleDialog by remember { mutableStateOf(false) }
  var showAddCategoryDialog by remember { mutableStateOf(false) }
  var showAddPersonDialog by remember { mutableStateOf(false) }
  var selectedPerson by remember { mutableStateOf<PersonCategorySummary?>(null) }
  var personSearchQuery by remember { mutableStateOf("") }

  val filteredPeople =
    remember(state.peopleDirectory, personSearchQuery) {
      val q = personSearchQuery.trim()
      if (q.isEmpty()) state.peopleDirectory
      else state.peopleDirectory.filter { it.displayName.contains(q, ignoreCase = true) }
    }

  LazyColumn(
    modifier = modifier.fillMaxSize().testTag("rules_list"),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    // Common People & Payees Section (e.g. Abeba -> Gym)
    item {
      Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth().testTag("people_directory_card"),
      ) {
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
              modifier = Modifier.weight(1f),
            ) {
              Icon(
                imageVector = Icons.Filled.Person,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
              )
              Text(
                text = "Frequent People & Payees (${state.peopleDirectory.size})",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() },
              )
            }
            OutlinedButton(
              onClick = { showAddPersonDialog = true },
              modifier = Modifier.heightIn(min = 40.dp).testTag("add_person_mapping_btn"),
            ) {
              Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(4.dp))
              Text("Add Person")
            }
          }

          Text(
            text = "Tap any person or merchant (for example Abeba) to link them to a custom or built-in category like Gym for both past and future SMS.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )

          if (state.peopleDirectory.size > 4) {
            OutlinedTextField(
              value = personSearchQuery,
              onValueChange = { personSearchQuery = it },
              label = { Text("Search person or payee") },
              singleLine = true,
              modifier = Modifier.fillMaxWidth().testTag("people_search_input"),
            )
          }

          if (filteredPeople.isEmpty()) {
            Text(
              text = "No people or payees recorded yet. Import SMS or tap \"Add Person\" to map someone like Abeba -> Gym.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              filteredPeople.take(15).forEach { person ->
                Surface(
                  color =
                    if (person.uncategorizedCount > 0 || person.matchedCategory == null) {
                      MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
                    } else {
                      MaterialTheme.colorScheme.surfaceVariant
                    },
                  shape = MaterialTheme.shapes.medium,
                  modifier =
                    Modifier.fillMaxWidth()
                      .clickable { selectedPerson = person }
                      .testTag("person_row_${person.normalizedKey}"),
                ) {
                  Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Column(
                      modifier = Modifier.weight(1f).padding(end = 8.dp),
                      verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                      Text(
                        text = person.displayName,
                        style = MaterialTheme.typography.titleSmall,
                      )
                      val totalsText = buildString {
                        append("${person.transactionCount} tx")
                        if (person.totalExpense > Money.ZERO) {
                          append(" · Out ${Money.formatEtb(person.totalExpense)}")
                        }
                        if (person.totalIncome > Money.ZERO) {
                          append(" · In ${Money.formatEtb(person.totalIncome)}")
                        }
                      }
                      Text(
                        text = totalsText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                      )
                    }
                    Surface(
                      color =
                        if (person.matchedCategory != null) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.errorContainer,
                      shape = MaterialTheme.shapes.small,
                    ) {
                      Text(
                        text =
                          person.matchedCategory?.name?.let { name ->
                            if (person.uncategorizedCount > 0) "$name (${person.uncategorizedCount} uncategorized)"
                            else name
                          } ?: "Tap to set category",
                        style = MaterialTheme.typography.labelSmall,
                        color =
                          if (person.matchedCategory != null) MaterialTheme.colorScheme.onPrimaryContainer
                          else MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                      )
                    }
                  }
                }
              }
            }
          }
        }
      }
    }

    // Rule & Category Controls
    item {
      Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Text(
            text = "Rule-Based Categorization (${state.rules.size})",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { heading() },
          )
          Text(
            text = "Rules automatically classify Telebirr, BOA, and CBE SMS by biller, exact counterparty, keyword, or sender.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Button(
              onClick = { showAddRuleDialog = true },
              modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("add_rule_button"),
            ) {
              Icon(Icons.Filled.Add, contentDescription = null)
              Text(" " + stringResource(R.string.action_add_rule))
            }
            OutlinedButton(
              onClick = { showAddCategoryDialog = true },
              modifier = Modifier.heightIn(min = 48.dp).testTag("add_category_button"),
            ) {
              Text(stringResource(R.string.action_add_category))
            }
          }

          OutlinedButton(
            onClick = onRerunRules,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("rerun_rules_button"),
          ) {
            Icon(Icons.Filled.PlayArrow, contentDescription = null)
            Text(" " + stringResource(R.string.action_rerun_rules))
          }

          state.extras.ruleActionBanner?.let { banner ->
            Surface(
              color = MaterialTheme.colorScheme.primaryContainer,
              shape = MaterialTheme.shapes.medium,
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text(
                text = banner,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(10.dp),
              )
            }
          }
        }
      }
    }

    items(state.rules, key = { it.id }) { rule ->
      val catName = categoriesById[rule.categoryId]?.name ?: "Unknown"
      Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth().testTag("rule_card_${rule.id}"),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(14.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(
            modifier = Modifier.weight(1f).padding(end = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Text(
              text = "\"${rule.pattern}\" -> $catName",
              style = MaterialTheme.typography.titleSmall,
            )
            Text(
              text = "${rule.matchType.name} · Priority ${rule.priority}" +
                if (rule.isUserLearned) " · User Learned" else " · Seeded",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }

          Row(verticalAlignment = Alignment.CenterVertically) {
            Switch(
              checked = rule.isEnabled,
              onCheckedChange = { enabled -> onToggleRule(rule.id, enabled) },
              modifier = Modifier.testTag("toggle_rule_${rule.id}"),
            )
            IconButton(
              onClick = { onDeleteRule(rule.id) },
              modifier = Modifier.testTag("delete_rule_${rule.id}"),
            ) {
              Icon(
                imageVector = Icons.Filled.Delete,
                contentDescription = "Delete rule ${rule.pattern}",
              )
            }
          }
        }
      }
    }
  }

  selectedPerson?.let { person ->
    AssignPersonCategorySheet(
      person = person,
      categories = state.categories,
      onDismiss = { selectedPerson = null },
      onCreateCategoryAndSelect = onCreateCategoryAndSelect,
      onSaveMapping = onAssignPersonCategory,
    )
  }

  if (showAddPersonDialog) {
    AddPersonMappingDialog(
      categories = state.categories,
      onDismiss = { showAddPersonDialog = false },
      onCreateCategoryAndSelect = onCreateCategoryAndSelect,
      onSaveMapping = onAssignPersonCategory,
    )
  }

  if (showAddRuleDialog) {
    AddRuleDialog(
      categories = state.categories,
      onDismiss = { showAddRuleDialog = false },
      onSave = { pattern, matchType, categoryId ->
        onCreateRule(pattern, matchType, categoryId, 20)
        showAddRuleDialog = false
      },
    )
  }

  if (showAddCategoryDialog) {
    var catName by remember { mutableStateOf("") }
    AlertDialog(
      onDismissRequest = { showAddCategoryDialog = false },
      title = { Text("Create Custom Category") },
      text = {
        OutlinedTextField(
          value = catName,
          onValueChange = { catName = it },
          label = { Text("Category name (e.g. Gym)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("custom_category_input"),
        )
      },
      confirmButton = {
        Button(
          onClick = {
            onCreateCustomCategory(catName)
            showAddCategoryDialog = false
          },
          enabled = catName.isNotBlank(),
          modifier = Modifier.testTag("save_custom_category_btn"),
        ) {
          Text("Create")
        }
      },
      dismissButton = {
        TextButton(onClick = { showAddCategoryDialog = false }) { Text("Cancel") }
      },
    )
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddRuleDialog(
  categories: List<Category>,
  onDismiss: () -> Unit,
  onSave: (String, RuleMatchType, Long) -> Unit,
) {
  var pattern by remember { mutableStateOf("") }
  var matchType by remember { mutableStateOf(RuleMatchType.KEYWORD) }
  var selectedCategoryId by remember(categories) { mutableStateOf(categories.firstOrNull()?.id ?: 0L) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("New Categorization Rule") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
          value = pattern,
          onValueChange = { pattern = it },
          label = { Text("Match pattern (e.g. Kaldi's or Abeba)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("new_rule_pattern_input"),
        )

        Text("Match Type", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          RuleMatchType.entries.forEach { type ->
            FilterChip(
              selected = matchType == type,
              onClick = { matchType = type },
              label = { Text(type.name) },
            )
          }
        }

        Text("Assign Category", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          categories.forEach { cat ->
            FilterChip(
              selected = selectedCategoryId == cat.id,
              onClick = { selectedCategoryId = cat.id },
              label = { Text(cat.name) },
            )
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = { onSave(pattern, matchType, selectedCategoryId) },
        enabled = pattern.isNotBlank() && selectedCategoryId > 0L,
        modifier = Modifier.testTag("save_new_rule_btn"),
      ) {
        Text("Save Rule")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancel") }
    },
  )
}
