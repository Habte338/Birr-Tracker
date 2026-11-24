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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.example.data.ai.AiCategorySuggestion
import com.example.domain.model.Account
import com.example.domain.model.Category
import com.example.domain.model.Money
import com.example.domain.model.Transaction
import com.example.domain.model.TransactionType
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TransactionDetailSheet(
  transaction: Transaction,
  account: Account?,
  categories: List<Category>,
  aiSuggestion: AiCategorySuggestion?,
  isAiSuggesting: Boolean,
  aiError: String?,
  onDismiss: () -> Unit,
  onSaveCategorization: (categoryId: Long, alwaysApplyRule: Boolean, customPattern: String?, notes: String) -> Unit,
  onSuggestWithAi: () -> Unit,
  onConfirmOwnTransfer: () -> Unit,
  onUndoOwnTransfer: () -> Unit,
  onCreateCategoryAndSelect: (String, (Long) -> Unit) -> Unit = { _, _ -> },
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  var selectedCategoryId by remember(transaction.id) { mutableStateOf(transaction.categoryId) }
  val suggestedPattern = remember(transaction.id) {
    transaction.billerName?.trim()
      ?: transaction.counterpartyName?.trim()
      ?: transaction.packageName?.trim()
      ?: ""
  }
  var alwaysApplyRule by remember(transaction.id) { mutableStateOf(suggestedPattern.isNotEmpty()) }
  var patternInput by remember(transaction.id) { mutableStateOf(suggestedPattern) }
  var notesInput by remember(transaction.id) { mutableStateOf(transaction.notes.orEmpty()) }

  val dateLabel = remember(transaction.timestamp) {
    val dt =
      Instant.ofEpochMilli(transaction.timestamp)
        .atZone(ZoneId.of("Africa/Addis_Ababa"))
    DateTimeFormatter.ofPattern("dd MMM yyyy · HH:mm", Locale.US).format(dt)
  }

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
      Text(
        text =
          transaction.counterpartyName
            ?: transaction.billerName
            ?: transaction.packageName
            ?: "${transaction.rawSender} Entry",
        style = MaterialTheme.typography.titleLarge,
      )
      Text(
        text = "${account?.displayName ?: transaction.rawSender} · $dateLabel · ${transaction.source.name}",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      // Exact BigDecimal Breakdown
      Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.padding(14.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          BreakdownRow("Amount", Money.formatEtb(transaction.amount, transaction.currency))
          if (transaction.fee > Money.ZERO) {
            BreakdownRow("Service Fee", Money.formatEtb(transaction.fee, transaction.currency))
          }
          if (transaction.vatOnFee > Money.ZERO) {
            BreakdownRow("15% VAT on Fee", Money.formatEtb(transaction.vatOnFee, transaction.currency))
          }
          if (transaction.otherCharges > Money.ZERO) {
            BreakdownRow("Other Charges", Money.formatEtb(transaction.otherCharges, transaction.currency))
          }
          HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
          BreakdownRow("Total Effect", Money.formatEtb(transaction.totalDebited, transaction.currency))
          transaction.balanceAfter?.let { bal ->
            BreakdownRow("Balance After", Money.formatEtb(bal, transaction.currency))
          }
          transaction.referenceId?.let { ref ->
            BreakdownRow("Reference ID", ref)
          }
          transaction.billReference?.let { billRef ->
            BreakdownRow("Bill Ref", billRef)
          }
          transaction.beneficiaryPhone?.let { phone ->
            BreakdownRow(
              if (transaction.isForSomeoneElse) "For Someone Else" else "Beneficiary Phone",
              phone,
            )
          }
          transaction.receiptUrl?.let { url ->
            Text(
              text = "Receipt URL (stored offline only): $url",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }

      // Internal Transfer Confirm / Undo
      val isOwnTransfer =
        transaction.type == TransactionType.OWN_ACCOUNT_TRANSFER || transaction.isExcludedFromTotals
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        if (isOwnTransfer) {
          OutlinedButton(
            onClick = {
              onUndoOwnTransfer()
              onDismiss()
            },
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("undo_own_transfer_btn"),
          ) {
            Icon(Icons.Filled.SwapHoriz, contentDescription = null)
            Text(" Undo Own Transfer")
          }
        } else {
          OutlinedButton(
            onClick = {
              onConfirmOwnTransfer()
              onDismiss()
            },
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("mark_own_transfer_btn"),
          ) {
            Icon(Icons.Filled.SwapHoriz, contentDescription = null)
            Text(" Mark as Own Transfer")
          }
        }
      }

      // Gemini AI Category Suggestion
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "Assign Category",
          style = MaterialTheme.typography.titleMedium,
        )
        AssistChip(
          onClick = onSuggestWithAi,
          enabled = !isAiSuggesting,
          leadingIcon = {
            if (isAiSuggesting) {
              CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
            } else {
              Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
            }
          },
          label = { Text(if (isAiSuggesting) "Thinking..." else "AI Suggest") },
          modifier = Modifier.testTag("sheet_ai_suggest_chip"),
        )
      }

      if (aiSuggestion != null) {
        val suggestedCategory =
          categories.firstOrNull { it.name.equals(aiSuggestion.categoryName, ignoreCase = true) }
        Surface(
          color = MaterialTheme.colorScheme.secondaryContainer,
          shape = MaterialTheme.shapes.medium,
          modifier = Modifier.fillMaxWidth().testTag("sheet_ai_suggestion_card"),
        ) {
          Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            aiSuggestion.attributionLabel?.let { attr ->
              Text(
                text = attr,
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                color = MaterialTheme.colorScheme.primary,
              )
            }
            Text(
              text = "AI recommends ${aiSuggestion.categoryName} (${aiSuggestion.confidenceLabel}): ${aiSuggestion.rationale}",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            if (suggestedCategory != null) {
              AssistChip(
                onClick = { selectedCategoryId = suggestedCategory.id },
                label = { Text("Select ${suggestedCategory.name}") },
              )
            }
          }
        }
      }

      if (aiError != null) {
        Surface(
          color = MaterialTheme.colorScheme.errorContainer,
          shape = MaterialTheme.shapes.medium,
          modifier = Modifier.fillMaxWidth().testTag("sheet_ai_error"),
        ) {
          Text(
            text = aiError,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.padding(12.dp),
          )
        }
      }

      var showInlineNewCategory by remember { mutableStateOf(false) }
      var newCategoryDraft by remember { mutableStateOf("") }

      // Category Picker Grid
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        categories.forEach { category ->
          val isSelected = selectedCategoryId == category.id
          FilterChip(
            selected = isSelected,
            onClick = { selectedCategoryId = category.id },
            leadingIcon =
              if (isSelected) {
                { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
              } else null,
            label = { Text(category.name) },
            modifier = Modifier.testTag("pick_category_${category.id}"),
          )
        }
        AssistChip(
          onClick = { showInlineNewCategory = !showInlineNewCategory },
          leadingIcon = { Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp)) },
          label = { Text("New Category") },
          modifier = Modifier.testTag("sheet_inline_new_cat_chip"),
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
            modifier = Modifier.weight(1f).testTag("sheet_inline_cat_input"),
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
            modifier = Modifier.heightIn(min = 48.dp).testTag("sheet_inline_cat_add_btn"),
          ) {
            Text("Add")
          }
        }
      }

      // Rule Learning Toggle
      Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.padding(12.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text =
                  if (suggestedPattern.isNotEmpty()) {
                    "Always apply for \"$suggestedPattern\""
                  } else {
                    "Create auto-rule from keyword"
                  },
                style = MaterialTheme.typography.titleSmall,
              )
              Text(
                text = "Saves a CategoryRule for future SMS & matching entries",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Switch(
              checked = alwaysApplyRule,
              onCheckedChange = { alwaysApplyRule = it },
              modifier = Modifier.testTag("always_apply_rule_switch"),
            )
          }
          if (alwaysApplyRule) {
            OutlinedTextField(
              value = patternInput,
              onValueChange = { patternInput = it },
              label = { Text("Rule match text") },
              singleLine = true,
              modifier = Modifier.fillMaxWidth(),
            )
          }
        }
      }

      OutlinedTextField(
        value = notesInput,
        onValueChange = { notesInput = it },
        label = { Text("Personal note (optional)") },
        maxLines = 3,
        modifier = Modifier.fillMaxWidth().testTag("tx_notes_input"),
      )

      Button(
        onClick = {
          val chosenId = selectedCategoryId
          if (chosenId != null) {
            onSaveCategorization(
              chosenId,
              alwaysApplyRule,
              patternInput.takeIf { it != suggestedPattern && it.isNotBlank() },
              notesInput,
            )
          }
          onDismiss()
        },
        enabled = selectedCategoryId != null,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("save_tx_detail_btn"),
      ) {
        Text(if (alwaysApplyRule) "Save Category & Learn Rule" else "Save Category")
      }
      Spacer(modifier = Modifier.height(6.dp))
    }
  }
}

@Composable
private fun BreakdownRow(label: String, value: String) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Text(
      text = value,
      style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
    )
  }
}
