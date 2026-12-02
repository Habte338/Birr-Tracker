package com.example.ui.phase3

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CallSplit
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Label
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.ai.AiCategorySuggestion
import com.example.domain.calendar.EthiopianCalendar
import com.example.domain.model.Account
import com.example.domain.model.CalendarMode
import com.example.domain.model.Category
import com.example.domain.model.Money
import com.example.domain.model.Transaction
import com.example.domain.model.TransactionSplit
import com.example.domain.model.TransactionType
import java.io.File
import java.math.BigDecimal

@OptIn(ExperimentalMaterial3Api::class)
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
  calendarMode: CalendarMode = CalendarMode.GREGORIAN,
  isAmharic: Boolean = false,
  existingSplits: List<TransactionSplit> = emptyList(),
  onSaveSplits: (List<TransactionSplit>) -> Unit = {},
  onUpdateTags: (List<String>) -> Unit = {},
  onAttachReceipt: (Uri) -> Unit = {},
  onRemoveReceipt: () -> Unit = {},
  onSuppressNextBackgroundLock: () -> Unit = {},
  onDeleteTransaction: (() -> Unit)? = null,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
  ) {
    TransactionDetailContent(
      transaction = transaction,
      account = account,
      categories = categories,
      aiSuggestion = aiSuggestion,
      isAiSuggesting = isAiSuggesting,
      aiError = aiError,
      onDismiss = onDismiss,
      onSaveCategorization = onSaveCategorization,
      onSuggestWithAi = onSuggestWithAi,
      onConfirmOwnTransfer = onConfirmOwnTransfer,
      onUndoOwnTransfer = onUndoOwnTransfer,
      onCreateCategoryAndSelect = onCreateCategoryAndSelect,
      calendarMode = calendarMode,
      isAmharic = isAmharic,
      existingSplits = existingSplits,
      onSaveSplits = onSaveSplits,
      onUpdateTags = onUpdateTags,
      onAttachReceipt = onAttachReceipt,
      onRemoveReceipt = onRemoveReceipt,
      onSuppressNextBackgroundLock = onSuppressNextBackgroundLock,
      onDeleteTransaction = onDeleteTransaction,
      modifier =
        Modifier.fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 20.dp)
          .padding(bottom = 28.dp),
    )
  }
}

private data class DraftSplitRow(
  val categoryId: Long?,
  val amountText: String,
  val note: String,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TransactionDetailContent(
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
  calendarMode: CalendarMode = CalendarMode.GREGORIAN,
  isAmharic: Boolean = false,
  existingSplits: List<TransactionSplit> = emptyList(),
  onSaveSplits: (List<TransactionSplit>) -> Unit = {},
  onUpdateTags: (List<String>) -> Unit = {},
  onAttachReceipt: (Uri) -> Unit = {},
  onRemoveReceipt: () -> Unit = {},
  onSuppressNextBackgroundLock: () -> Unit = {},
  onDeleteTransaction: (() -> Unit)? = null,
  headerCardModifier: Modifier = Modifier,
  modifier: Modifier = Modifier,
) {
  val haptics = LocalHapticFeedback.current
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

  // Tags state
  var tagsList by remember(transaction.id, transaction.tags) { mutableStateOf(transaction.tags) }
  var tagDraft by remember(transaction.id) { mutableStateOf("") }
  val presetTags = remember { listOf("Work", "Family", "Tax", "Reimbursable", "Equb") }

  // Splits state
  var showSplitEditor by remember(transaction.id) { mutableStateOf(existingSplits.isNotEmpty()) }
  val draftSplits = remember(transaction.id, existingSplits) {
    mutableStateListOf<DraftSplitRow>().apply {
      existingSplits.forEach { split ->
        add(DraftSplitRow(split.categoryId, split.amount.toPlainString(), split.note.orEmpty()))
      }
    }
  }
  var splitFeedback by remember(transaction.id) { mutableStateOf<String?>(null) }

  // Zero-permission Photo Picker for receipt attachment
  val receiptPickerLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
      if (uri != null) {
        onAttachReceipt(uri)
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
      }
    }

  val receiptBitmap =
    remember(transaction.receiptImagePath) {
      val path = transaction.receiptImagePath
      if (path.isNullOrBlank()) null
      else {
        runCatching {
          val file = File(path)
          if (!file.exists()) null
          else {
            val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
            BitmapFactory.decodeFile(file.absolutePath, opts)?.asImageBitmap()
          }
        }.getOrNull()
      }
    }

  val dateLabel =
    remember(transaction.timestamp, calendarMode, isAmharic) {
      EthiopianCalendar.formatDateWithTime(transaction.timestamp, calendarMode, isAmharic)
    }

  Column(
    modifier = modifier,
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    // Summary & Exact BigDecimal Breakdown Card (sharedBounds target)
    Card(
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
      modifier = headerCardModifier.fillMaxWidth().testTag("tx_detail_summary_card"),
    ) {
      Column(
        modifier = Modifier.padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text(
          text =
            transaction.counterpartyName
              ?: transaction.billerName
              ?: transaction.packageName
              ?: "${transaction.rawSender} Entry",
          style = MaterialTheme.typography.titleLarge,
          fontWeight = FontWeight.Bold,
        )
        Text(
          text = "${account?.displayName ?: transaction.rawSender} · $dateLabel · ${transaction.source.name}",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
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
        if (transaction.currency != Money.DEFAULT_CURRENCY) {
          BreakdownRow(
            "ETB Equivalent",
            Money.formatEtb(transaction.etbEquivalentTotal(), Money.DEFAULT_CURRENCY),
          )
        }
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
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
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
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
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

    // Tags Card
    Card(
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
      modifier = Modifier.fillMaxWidth().testTag("tx_tags_card"),
    ) {
      Column(
        modifier = Modifier.padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Icon(Icons.Filled.Label, contentDescription = null, modifier = Modifier.size(18.dp))
          Text("Tags", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        }
        if (tagsList.isNotEmpty()) {
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            tagsList.forEach { tag ->
              InputChip(
                selected = true,
                onClick = {
                  val updated = tagsList.filterNot { it.equals(tag, ignoreCase = true) }
                  tagsList = updated
                  onUpdateTags(updated)
                },
                label = { Text("#$tag") },
                trailingIcon = {
                  Icon(Icons.Filled.Close, contentDescription = "Remove tag $tag", modifier = Modifier.size(14.dp))
                },
                modifier = Modifier.testTag("tx_tag_chip_${tag.lowercase()}"),
              )
            }
          }
        }
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          presetTags.forEach { preset ->
            val alreadyAdded = tagsList.any { it.equals(preset, ignoreCase = true) }
            if (!alreadyAdded) {
              AssistChip(
                onClick = {
                  val updated = (tagsList + preset).distinct()
                  tagsList = updated
                  onUpdateTags(updated)
                  haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                },
                label = { Text("+ $preset") },
                modifier = Modifier.testTag("tx_preset_tag_${preset.lowercase()}"),
              )
            }
          }
        }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          OutlinedTextField(
            value = tagDraft,
            onValueChange = { tagDraft = it },
            label = { Text("Custom tag") },
            singleLine = true,
            modifier = Modifier.weight(1f).testTag("tx_custom_tag_input"),
          )
          Button(
            onClick = {
              val clean = tagDraft.trim()
              if (clean.isNotEmpty()) {
                val updated = (tagsList + clean).distinctBy { it.lowercase() }
                tagsList = updated
                onUpdateTags(updated)
                tagDraft = ""
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
              }
            },
            enabled = tagDraft.isNotBlank(),
            modifier = Modifier.heightIn(min = 48.dp).testTag("tx_add_tag_btn"),
          ) {
            Text("Add Tag")
          }
        }
      }
    }

    // Transaction Splitting Card
    Card(
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
      modifier = Modifier.fillMaxWidth().testTag("tx_split_card"),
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
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Icon(Icons.Filled.CallSplit, contentDescription = null, modifier = Modifier.size(18.dp))
            Text(
              text = "Split Across Categories (${draftSplits.size})",
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.SemiBold,
            )
          }
          TextButton(
            onClick = { showSplitEditor = !showSplitEditor },
            modifier = Modifier.testTag("toggle_split_editor_btn"),
          ) {
            Text(if (showSplitEditor) "Hide" else "Split Entry")
          }
        }

        if (showSplitEditor) {
          val allocated by
            remember(transaction.amount, draftSplits) {
              derivedStateOf {
                draftSplits.fold(Money.ZERO) { acc, item ->
                  val amt = Money.parseEtb(item.amountText) ?: Money.ZERO
                  Money.normalizeScale(acc + amt)
                }
              }
            }
          val remaining by
            remember(transaction.amount, draftSplits) {
              derivedStateOf { Money.normalizeScale(transaction.amount - allocated) }
            }
          Text(
            text = "Allocated ${Money.formatEtb(allocated, transaction.currency)} / ${Money.formatEtb(transaction.amount, transaction.currency)} · Remaining ${Money.formatEtb(remaining, transaction.currency)}",
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
            color =
              if (remaining.abs() <= BigDecimal("0.01")) MaterialTheme.colorScheme.primary
              else MaterialTheme.colorScheme.onSurfaceVariant,
          )

          draftSplits.forEachIndexed { idx, row ->
            Column(
              verticalArrangement = Arrangement.spacedBy(6.dp),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                OutlinedTextField(
                  value = row.amountText,
                  onValueChange = { v ->
                    draftSplits[idx] = row.copy(amountText = v)
                    splitFeedback = null
                  },
                  label = { Text("Amount") },
                  keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                  singleLine = true,
                  modifier = Modifier.weight(1f).testTag("split_amount_$idx"),
                )
                OutlinedTextField(
                  value = row.note,
                  onValueChange = { v -> draftSplits[idx] = row.copy(note = v) },
                  label = { Text("Note") },
                  singleLine = true,
                  modifier = Modifier.weight(1f),
                )
                IconButton(
                  onClick = {
                    draftSplits.removeAt(idx)
                    splitFeedback = null
                  },
                  modifier = Modifier.size(48.dp).testTag("split_remove_$idx"),
                ) {
                  Icon(Icons.Filled.DeleteOutline, contentDescription = "Remove split row")
                }
              }
              FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                categories.take(8).forEach { cat ->
                  FilterChip(
                    selected = row.categoryId == cat.id,
                    onClick = { draftSplits[idx] = row.copy(categoryId = cat.id) },
                    label = { Text(cat.name) },
                  )
                }
              }
            }
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            OutlinedButton(
              onClick = {
                val nextDefault = if (remaining > BigDecimal.ZERO) remaining.toPlainString() else ""
                draftSplits.add(
                  DraftSplitRow(
                    categoryId = selectedCategoryId ?: categories.firstOrNull()?.id,
                    amountText = nextDefault,
                    note = "",
                  )
                )
              },
              modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("add_split_row_btn"),
            ) {
              Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(4.dp))
              Text("Add Split")
            }
            Button(
              onClick = {
                val parsedSplits =
                  draftSplits.mapNotNull { item ->
                    val amt = Money.parseEtb(item.amountText)
                    if (amt != null && amt > BigDecimal.ZERO) {
                      TransactionSplit(
                        transactionId = transaction.id,
                        categoryId = item.categoryId,
                        amount = Money.normalizeScale(amt),
                        note = item.note.trim().takeIf { it.isNotEmpty() },
                      )
                    } else null
                  }
                onSaveSplits(parsedSplits)
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                splitFeedback = "Saved ${parsedSplits.size} split(s)."
              },
              modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("save_splits_btn"),
            ) {
              Text("Save Splits")
            }
          }

          splitFeedback?.let { msg ->
            Text(
              text = msg,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.primary,
            )
          }
        }
      }
    }

    // Receipt Photo Attachment Card (Zero-permission Photo Picker)
    Card(
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
      modifier = Modifier.fillMaxWidth().testTag("tx_receipt_photo_card"),
    ) {
      Column(
        modifier = Modifier.padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Icon(Icons.Filled.ReceiptLong, contentDescription = null, modifier = Modifier.size(18.dp))
          Text(
            text = "Receipt Photo Attachment",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
          )
        }
        if (receiptBitmap != null) {
          Image(
            bitmap = receiptBitmap,
            contentDescription = "Attached receipt photo",
            contentScale = ContentScale.Crop,
            modifier =
              Modifier.fillMaxWidth()
                .height(170.dp)
                .clip(RoundedCornerShape(12.dp))
                .testTag("tx_receipt_thumbnail"),
          )
        }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OutlinedButton(
            onClick = {
              onSuppressNextBackgroundLock()
              receiptPickerLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
              )
            },
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("attach_receipt_btn"),
          ) {
            Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(if (receiptBitmap != null) "Replace Photo" else "Attach Receipt Photo")
          }
          if (!transaction.receiptImagePath.isNullOrBlank()) {
            OutlinedButton(
              onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                onRemoveReceipt()
              },
              modifier = Modifier.heightIn(min = 48.dp).testTag("remove_receipt_btn"),
            ) {
              Text("Remove")
            }
          }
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
          haptics.performHapticFeedback(HapticFeedbackType.LongPress)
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

    if (onDeleteTransaction != null) {
      OutlinedButton(
        onClick = {
          haptics.performHapticFeedback(HapticFeedbackType.LongPress)
          onDeleteTransaction()
          onDismiss()
        },
        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("delete_tx_detail_btn"),
      ) {
        Icon(Icons.Filled.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text("Delete Transaction")
      }
    }

    Spacer(modifier = Modifier.height(6.dp))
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
