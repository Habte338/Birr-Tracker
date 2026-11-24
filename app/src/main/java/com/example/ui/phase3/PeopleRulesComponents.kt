package com.example.ui.phase3

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.domain.categorization.PersonCategorySummary
import com.example.domain.model.Category
import com.example.domain.model.Money

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AssignPersonCategorySheet(
  person: PersonCategorySummary,
  categories: List<Category>,
  onDismiss: () -> Unit,
  onCreateCategoryAndSelect: (String, (Long) -> Unit) -> Unit,
  onSaveMapping: (personName: String, categoryId: Long, applyToPast: Boolean, alwaysApplyFuture: Boolean) -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val selectableCategories = remember(categories) {
    categories.filter { !it.isInternalTransfer }.ifEmpty { categories }
  }
  var selectedCategoryId by remember(person.normalizedKey) {
    mutableStateOf(person.matchedCategory?.id ?: selectableCategories.firstOrNull()?.id)
  }
  var applyToPast by remember(person.normalizedKey) { mutableStateOf(true) }
  var alwaysApplyFuture by remember(person.normalizedKey) { mutableStateOf(true) }
  var showInlineNewCategory by remember { mutableStateOf(false) }
  var newCategoryDraft by remember { mutableStateOf("") }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 20.dp)
          .padding(bottom = 28.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Icon(Icons.Filled.Person, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Column {
          Text(
            text = person.displayName,
            style = MaterialTheme.typography.titleLarge,
          )
          Text(
            text =
              "${person.transactionCount} transactions · Out ${Money.formatEtb(person.totalExpense)} · In ${Money.formatEtb(person.totalIncome)}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      Text(
        text = "Choose Category (or create a custom one like Gym)",
        style = MaterialTheme.typography.titleSmall,
      )

      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        selectableCategories.forEach { cat ->
          val selected = selectedCategoryId == cat.id
          FilterChip(
            selected = selected,
            onClick = { selectedCategoryId = cat.id },
            leadingIcon =
              if (selected) {
                { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
              } else null,
            label = { Text(cat.name) },
            modifier = Modifier.testTag("person_pick_category_${cat.id}"),
          )
        }
        AssistChip(
          onClick = { showInlineNewCategory = !showInlineNewCategory },
          leadingIcon = { Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp)) },
          label = { Text("New Category") },
          modifier = Modifier.testTag("person_inline_new_cat_chip"),
        )
      }

      if (showInlineNewCategory) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          OutlinedTextField(
            value = newCategoryDraft,
            onValueChange = { newCategoryDraft = it },
            label = { Text("Category name (e.g. Gym)") },
            singleLine = true,
            modifier = Modifier.weight(1f).testTag("person_inline_cat_input"),
          )
          Button(
            onClick = {
              val clean = newCategoryDraft.trim()
              if (clean.isNotEmpty()) {
                onCreateCategoryAndSelect(clean) { createdId ->
                  selectedCategoryId = createdId
                  newCategoryDraft = ""
                  showInlineNewCategory = false
                }
              }
            },
            enabled = newCategoryDraft.isNotBlank(),
            modifier = Modifier.heightIn(min = 48.dp).testTag("person_inline_cat_create_btn"),
          ) {
            Text("Add")
          }
        }
      }

      Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.padding(12.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
              Text(
                text = "Auto-categorize future SMS/entries",
                style = MaterialTheme.typography.titleSmall,
              )
              Text(
                text = "Saves an exact rule for \"${person.displayName}\"",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Switch(
              checked = alwaysApplyFuture,
              onCheckedChange = { alwaysApplyFuture = it },
              modifier = Modifier.testTag("person_future_rule_switch"),
            )
          }

          if (person.transactionCount > 0) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                  text = "Update ${person.transactionCount} past transaction(s)",
                  style = MaterialTheme.typography.titleSmall,
                )
                Text(
                  text = "Re-assigns previous payments with \"${person.displayName}\"",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Switch(
                checked = applyToPast,
                onCheckedChange = { applyToPast = it },
                modifier = Modifier.testTag("person_apply_past_switch"),
              )
            }
          }
        }
      }

      Button(
        onClick = {
          val catId = selectedCategoryId
          if (catId != null) {
            onSaveMapping(person.displayName, catId, applyToPast, alwaysApplyFuture)
            onDismiss()
          }
        },
        enabled = selectedCategoryId != null && (applyToPast || alwaysApplyFuture),
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("person_save_mapping_btn"),
      ) {
        val catName = selectableCategories.firstOrNull { it.id == selectedCategoryId }?.name ?: "Category"
        Text("Save \"${person.displayName}\" -> $catName")
      }
      Spacer(modifier = Modifier.height(6.dp))
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddPersonMappingDialog(
  categories: List<Category>,
  onDismiss: () -> Unit,
  onCreateCategoryAndSelect: (String, (Long) -> Unit) -> Unit,
  onSaveMapping: (personName: String, categoryId: Long, applyToPast: Boolean, alwaysApplyFuture: Boolean) -> Unit,
) {
  val selectableCategories = remember(categories) {
    categories.filter { !it.isInternalTransfer }.ifEmpty { categories }
  }
  var personNameInput by remember { mutableStateOf("") }
  var selectedCategoryId by remember {
    mutableStateOf(selectableCategories.firstOrNull()?.id)
  }
  var showInlineNewCategory by remember { mutableStateOf(false) }
  var newCatDraft by remember { mutableStateOf("") }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Map Person / Payee to Category") },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        OutlinedTextField(
          value = personNameInput,
          onValueChange = { personNameInput = it },
          label = { Text("Person or payee name (e.g. Abeba)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("new_person_name_input"),
        )
        Text("Category", style = MaterialTheme.typography.labelLarge)
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          selectableCategories.forEach { cat ->
            FilterChip(
              selected = selectedCategoryId == cat.id,
              onClick = { selectedCategoryId = cat.id },
              label = { Text(cat.name) },
            )
          }
          AssistChip(
            onClick = { showInlineNewCategory = !showInlineNewCategory },
            leadingIcon = { Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp)) },
            label = { Text("New") },
          )
        }
        if (showInlineNewCategory) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            OutlinedTextField(
              value = newCatDraft,
              onValueChange = { newCatDraft = it },
              label = { Text("e.g. Gym") },
              singleLine = true,
              modifier = Modifier.weight(1f),
            )
            OutlinedButton(
              onClick = {
                val clean = newCatDraft.trim()
                if (clean.isNotEmpty()) {
                  onCreateCategoryAndSelect(clean) { createdId ->
                    selectedCategoryId = createdId
                    newCatDraft = ""
                    showInlineNewCategory = false
                  }
                }
              },
              enabled = newCatDraft.isNotBlank(),
            ) {
              Text("Add")
            }
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          val catId = selectedCategoryId
          if (personNameInput.isNotBlank() && catId != null) {
            onSaveMapping(personNameInput.trim(), catId, true, true)
            onDismiss()
          }
        },
        enabled = personNameInput.isNotBlank() && selectedCategoryId != null,
        modifier = Modifier.testTag("save_new_person_mapping_btn"),
      ) {
        Text("Save Rule")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancel") }
    },
  )
}
