package com.example.ui.phase3

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.ai.VoiceParsedDraft
import com.example.domain.categorization.NameSuggestionHelper
import com.example.domain.model.Account
import com.example.domain.model.Category
import com.example.domain.model.Money
import com.example.domain.model.TransactionType
import java.math.BigDecimal

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ManualTransactionDialog(
  accounts: List<Account>,
  categories: List<Category>,
  initialAmount: String = "",
  initialCounterparty: String = "",
  initialNotes: String = "",
  savedNameSuggestions: List<String> = emptyList(),
  usdExchangeRateToEtb: BigDecimal = Money.DEFAULT_USD_RATE_ETB,
  onDismiss: () -> Unit,
  onSmartParse: (String, (VoiceParsedDraft) -> Unit, (String) -> Unit) -> Unit = { _, _, _ -> },
  onCreateCategoryAndSelect: (String, (Long) -> Unit) -> Unit = { _, _ -> },
  onCreate: (
    accountId: Long,
    type: TransactionType,
    amountText: String,
    categoryId: Long?,
    counterparty: String,
    notes: String,
    currency: String,
    exchangeRateToEtb: BigDecimal?,
  ) -> String?,
) {
  val haptics = LocalHapticFeedback.current
  var selectedAccountId by remember(accounts) { mutableStateOf(accounts.firstOrNull()?.id ?: 0L) }
  var selectedType by remember { mutableStateOf(TransactionType.EXPENSE) }
  var selectedCurrency by remember { mutableStateOf(Money.DEFAULT_CURRENCY) }
  var amountInput by remember(initialAmount) { mutableStateOf(initialAmount) }
  var selectedCategoryId by remember { mutableStateOf<Long?>(null) }
  var counterpartyInput by remember(initialCounterparty) { mutableStateOf(initialCounterparty) }
  var notesInput by remember(initialNotes) { mutableStateOf(initialNotes) }
  var validationError by remember { mutableStateOf<String?>(null) }

  var smartTextInput by remember { mutableStateOf("") }
  var isSmartParsing by remember { mutableStateOf(false) }
  var smartStatusMessage by remember { mutableStateOf<String?>(null) }
  var isSmartError by remember { mutableStateOf(false) }

  var showInlineNewCat by remember { mutableStateOf(false) }
  var newCatDraft by remember { mutableStateOf("") }
  val filteredNameSuggestions =
    remember(savedNameSuggestions, counterpartyInput) {
      NameSuggestionHelper.filterSuggestions(savedNameSuggestions, counterpartyInput, limit = 5)
    }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Add Expense / Income") },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        if (accounts.isEmpty()) {
          Text(
            text = "Import at least one SMS or fixture first so an account exists, or use Voice Entry (creates Cash Wallet automatically).",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
          )
        } else {
          // Fast AI + Offline Smart Quick Fill
          Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(10.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Icon(
                  imageVector = Icons.Filled.AutoAwesome,
                  contentDescription = null,
                  modifier = Modifier.size(16.dp),
                  tint = MaterialTheme.colorScheme.primary,
                )
                Text("AI Smart Fill (EN / አማርኛ)", style = MaterialTheme.typography.labelLarge)
              }
              OutlinedTextField(
                value = smartTextInput,
                onValueChange = {
                  smartTextInput = it
                  smartStatusMessage = null
                  isSmartError = false
                },
                placeholder = { Text("e.g. Paid 800 to Abeba for gym") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("manual_smart_fill_input"),
              )
              OutlinedButton(
                onClick = {
                  isSmartParsing = true
                  smartStatusMessage = null
                  isSmartError = false
                  onSmartParse(
                    smartTextInput,
                    { draft ->
                      isSmartParsing = false
                      isSmartError = false
                      selectedType = draft.transactionType
                      amountInput = draft.amount.toPlainString()
                      draft.matchedAccountId?.let { selectedAccountId = it }
                      draft.matchedCategoryId?.let { selectedCategoryId = it }
                      draft.counterpartyOrMerchant?.let { counterpartyInput = it }
                      draft.notes?.let { notesInput = it }
                      smartStatusMessage =
                        draft.attributionLabel
                          ?: draft.statusBanner
                          ?: "Auto-filled ${draft.matchedCategoryName} · review & save."
                    },
                    { err ->
                      isSmartParsing = false
                      isSmartError = true
                      smartStatusMessage = err
                    },
                  )
                },
                enabled = smartTextInput.isNotBlank() && !isSmartParsing,
                modifier = Modifier.fillMaxWidth().testTag("manual_smart_fill_btn"),
              ) {
                if (isSmartParsing) {
                  CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                  Spacer(modifier = Modifier.width(6.dp))
                  Text("Extracting...")
                } else {
                  Text("Smart Fill")
                }
              }
              smartStatusMessage?.let { msg ->
                Text(
                  text = msg,
                  style = MaterialTheme.typography.labelSmall,
                  color =
                    if (isSmartError) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.primary,
                  modifier = Modifier.testTag("manual_smart_status_text"),
                )
              }
            }
          }

          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(TransactionType.EXPENSE to "Expense", TransactionType.INCOME to "Income")
              .forEach { (type, label) ->
                FilterChip(
                  selected = selectedType == type,
                  onClick = { selectedType = type },
                  label = { Text(label) },
                )
              }
          }

          Text("Account", style = MaterialTheme.typography.labelLarge)
          FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            accounts.forEach { acc ->
              FilterChip(
                selected = selectedAccountId == acc.id,
                onClick = { selectedAccountId = acc.id },
                label = { Text(acc.displayName) },
              )
            }
          }

          Text("Currency", style = MaterialTheme.typography.labelLarge)
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Money.SUPPORTED_CURRENCIES.forEach { curr ->
              FilterChip(
                selected = selectedCurrency == curr,
                onClick = { selectedCurrency = curr },
                label = { Text(curr) },
                modifier = Modifier.testTag("manual_currency_${curr.lowercase()}"),
              )
            }
          }

          OutlinedTextField(
            value = amountInput,
            onValueChange = {
              amountInput = it
              validationError = null
            },
            label = { Text("Amount ($selectedCurrency)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("manual_amount_input"),
          )

          if (selectedCurrency != Money.DEFAULT_CURRENCY) {
            val parsed = Money.parseEtb(amountInput)
            val rateForCurr =
              when (selectedCurrency) {
                Money.CURRENCY_USD -> usdExchangeRateToEtb
                Money.CURRENCY_EUR -> usdExchangeRateToEtb.multiply(BigDecimal("1.08"))
                Money.CURRENCY_GBP -> usdExchangeRateToEtb.multiply(BigDecimal("1.26"))
                else -> BigDecimal.ONE
              }
            val equivText =
              if (parsed != null && parsed > BigDecimal.ZERO) {
                "≈ ${Money.formatEtb(Money.toEtbEquivalent(parsed, selectedCurrency, rateForCurr, usdExchangeRateToEtb))}"
              } else {
                "1 $selectedCurrency ≈ ${Money.normalizeScale(rateForCurr).toPlainString()} ETB"
              }
            Text(
              text = equivText,
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.primary,
              modifier = Modifier.testTag("manual_currency_equiv"),
            )
          }

          OutlinedTextField(
            value = counterpartyInput,
            onValueChange = { counterpartyInput = it },
            label = { Text("Person / Merchant (e.g. Abeba)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("manual_counterparty_input"),
          )

          if (filteredNameSuggestions.isNotEmpty()) {
            FlowRow(
              modifier = Modifier.fillMaxWidth().testTag("manual_name_suggestions_row"),
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              filteredNameSuggestions.forEachIndexed { idx, suggestion ->
                AssistChip(
                  onClick = { counterpartyInput = suggestion },
                  label = { Text(suggestion, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                  modifier = Modifier.testTag("manual_name_suggestion_$idx"),
                )
              }
            }
          }

          Text("Category", style = MaterialTheme.typography.labelLarge)
          FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            categories.filter { !it.isInternalTransfer }.forEach { cat ->
              FilterChip(
                selected = selectedCategoryId == cat.id,
                onClick = { selectedCategoryId = cat.id },
                label = { Text(cat.name) },
              )
            }
            AssistChip(
              onClick = { showInlineNewCat = !showInlineNewCat },
              leadingIcon = { Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp)) },
              label = { Text("New") },
              modifier = Modifier.testTag("manual_inline_new_cat_chip"),
            )
          }

          if (showInlineNewCat) {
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
                      showInlineNewCat = false
                    }
                  }
                },
                enabled = newCatDraft.isNotBlank(),
              ) {
                Text("Add")
              }
            }
          }

          OutlinedTextField(
            value = notesInput,
            onValueChange = { notesInput = it },
            label = { Text("Note (optional)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )

          validationError?.let { err ->
            Text(
              text = err,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.error,
            )
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          val rateForCurr =
            when (selectedCurrency) {
              Money.DEFAULT_CURRENCY -> null
              Money.CURRENCY_USD -> usdExchangeRateToEtb
              Money.CURRENCY_EUR -> usdExchangeRateToEtb.multiply(BigDecimal("1.08"))
              Money.CURRENCY_GBP -> usdExchangeRateToEtb.multiply(BigDecimal("1.26"))
              else -> null
            }
          val err =
            onCreate(
              selectedAccountId,
              selectedType,
              amountInput,
              selectedCategoryId,
              counterpartyInput,
              notesInput,
              selectedCurrency,
              rateForCurr,
            )
          if (err == null) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            onDismiss()
          } else {
            validationError = err
          }
        },
        enabled = accounts.isNotEmpty(),
        modifier = Modifier.testTag("save_manual_tx_button"),
      ) {
        Text("Save Entry")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancel") }
    },
  )
}
