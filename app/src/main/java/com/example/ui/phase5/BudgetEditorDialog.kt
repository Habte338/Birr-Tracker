package com.example.ui.phase5

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.domain.model.Budget
import com.example.domain.model.Category
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BudgetEditorDialog(
  yearMonth: YearMonth,
  categories: List<Category>,
  existingBudgets: List<Budget>,
  initialCategoryId: Long? = null,
  onDismiss: () -> Unit,
  onSave: (categoryId: Long, limitText: String) -> String?,
) {
  val selectableCategories = remember(categories) {
    categories.filter { !it.isInternalTransfer && it.name != "Salary" && it.name != "Gifts" }
      .ifEmpty { categories.filter { !it.isInternalTransfer } }
  }
  val budgetsByCat = remember(existingBudgets) { existingBudgets.associateBy { it.categoryId } }

  var selectedCategoryId by remember(initialCategoryId, selectableCategories) {
    mutableStateOf(
      initialCategoryId ?: selectableCategories.firstOrNull()?.id ?: 0L
    )
  }
  var limitInput by remember(selectedCategoryId, budgetsByCat) {
    mutableStateOf(budgetsByCat[selectedCategoryId]?.monthlyLimit?.toPlainString().orEmpty())
  }
  var validationError by remember { mutableStateOf<String?>(null) }

  val monthLabel = remember(yearMonth) {
    yearMonth.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.US))
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Monthly Budget · $monthLabel") },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Text(
          text = "Choose a category and monthly ETB limit. Alerts trigger at 80% and 100%.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          selectableCategories.forEach { cat ->
            FilterChip(
              selected = selectedCategoryId == cat.id,
              onClick = {
                selectedCategoryId = cat.id
                limitInput = budgetsByCat[cat.id]?.monthlyLimit?.toPlainString().orEmpty()
                validationError = null
              },
              label = { Text(cat.name) },
              modifier = Modifier.testTag("budget_cat_chip_${cat.id}"),
            )
          }
        }

        OutlinedTextField(
          value = limitInput,
          onValueChange = {
            limitInput = it
            validationError = null
          },
          label = { Text("Monthly Limit (ETB)") },
          placeholder = { Text("e.g. 5000") },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("budget_limit_input"),
        )

        validationError?.let { err ->
          Text(
            text = err,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
          )
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          if (selectedCategoryId == 0L) {
            validationError = "Select a category."
            return@Button
          }
          val err = onSave(selectedCategoryId, limitInput)
          if (err == null) {
            onDismiss()
          } else {
            validationError = err
          }
        },
        modifier = Modifier.testTag("save_budget_button"),
      ) {
        Text("Save Budget")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancel") }
    },
  )
}
