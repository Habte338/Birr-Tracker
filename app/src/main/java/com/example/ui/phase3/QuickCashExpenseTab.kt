package com.example.ui.phase3

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.LocalCafe
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Wallet
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.security.BalanceMaskKeys
import com.example.domain.ledger.CashCategoryPreset
import com.example.domain.ledger.LoanAndCashCalculator
import com.example.domain.model.Category
import com.example.domain.model.Money
import com.example.domain.model.Transaction
import com.example.ui.theme.BirrCard
import com.example.ui.theme.BirrSectionHeader
import com.example.ui.theme.CashHeroGradientEnd
import com.example.ui.theme.CashHeroGradientMid
import com.example.ui.theme.CashHeroGradientStart
import com.example.ui.theme.HeroAccentGold
import com.example.ui.theme.HeroOnGold
import com.example.ui.theme.SemanticCash
import com.example.ui.theme.SemanticCashBg
import com.example.ui.theme.SemanticExpense
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuickCashExpenseTab(
  state: BirrTrackerUiState,
  onLogCashExpense: (amountText: String, presetLabel: String, categoryId: Long?, notes: String) -> String?,
  onToggleItemBalanceMask: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val cashSummary = state.cashExpenseSummary
  val masked = state.securitySettings.isItemMasked(BalanceMaskKeys.HERO_CASH)
  val categoriesById = remember(state.categories) { state.categories.associateBy { it.id } }

  var selectedPreset by remember { mutableStateOf(LoanAndCashCalculator.CASH_PRESETS.first()) }
  var selectedCategoryId by remember(state.categories) {
    mutableStateOf(
      LoanAndCashCalculator.resolvePresetCategory(LoanAndCashCalculator.CASH_PRESETS.first(), state.categories)?.id
    )
  }
  var amountInput by remember { mutableStateOf("") }
  var noteInput by remember { mutableStateOf("") }
  var statusMessage by remember { mutableStateOf<String?>(null) }
  var isError by remember { mutableStateOf(false) }

  val todayLabel = remember {
    Instant.ofEpochMilli(System.currentTimeMillis())
      .atZone(ZoneId.of("Africa/Addis_Ababa"))
      .toLocalDate()
      .format(DateTimeFormatter.ofPattern("EEE, dd MMM", Locale.US))
  }

  val earlierCash =
    remember(cashSummary.allCashTransactions, cashSummary.todayTransactions) {
      val todayIds = cashSummary.todayTransactions.map { it.id }.toSet()
      cashSummary.allCashTransactions.filterNot { it.id in todayIds }
    }

  LazyColumn(
    modifier = modifier.fillMaxSize().testTag("cash_log_list"),
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    // Today's Cash Expense Total Hero Card
    item {
      Box(
        modifier =
          Modifier.fillMaxWidth()
            .shadow(
              elevation = 4.dp,
              shape = RoundedCornerShape(24.dp),
              ambientColor = Color.Black.copy(alpha = 0.16f),
              spotColor = Color.Black.copy(alpha = 0.18f),
            )
            .clip(RoundedCornerShape(24.dp))
            .background(
              Brush.linearGradient(
                colors = listOf(CashHeroGradientStart, CashHeroGradientMid, CashHeroGradientEnd)
              )
            )
      ) {
        Canvas(modifier = Modifier.matchParentSize()) {
          drawCircle(
            color = Color.White.copy(alpha = 0.06f),
            radius = size.maxDimension * 0.36f,
            center = Offset(size.width * 0.90f, size.height * 0.16f),
          )
          drawCircle(
            color = Color.White.copy(alpha = 0.08f),
            radius = size.maxDimension * 0.24f,
            center = Offset(size.width * 0.86f, size.height * 0.86f),
            style = Stroke(width = 2.5f),
          )
        }

        Column(
          modifier = Modifier.padding(18.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
              Text(
                text = "Today's Cash Total · $todayLabel",
                style = MaterialTheme.typography.labelLarge,
                color = Color.White.copy(alpha = 0.86f),
              )
              Text(
                text = "${cashSummary.todayCount} cash expense(s) today",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.72f),
              )
            }
            IconButton(
              onClick = { onToggleItemBalanceMask(BalanceMaskKeys.HERO_CASH) },
              modifier = Modifier.size(40.dp).testTag("mask_btn_hero_cash"),
            ) {
              Icon(
                imageVector = if (masked) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                contentDescription =
                  stringResource(
                    if (masked) R.string.action_unmask_balances else R.string.action_mask_balances
                  ),
                tint = Color.White,
              )
            }
          }

          Text(
            text = Money.formatDisplayEtb(cashSummary.todayTotal, masked),
            style =
              MaterialTheme.typography.headlineMedium.copy(
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
              ),
            color = Color.White,
            modifier = Modifier.testTag("cash_daily_total_text"),
          )

          Surface(
            color = Color.White.copy(alpha = 0.15f),
            shape = RoundedCornerShape(12.dp),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(
                imageVector = Icons.Filled.Wallet,
                contentDescription = null,
                tint = HeroAccentGold,
                modifier = Modifier.size(16.dp),
              )
              Text(
                text = "This week cash: ${Money.formatDisplayEtb(cashSummary.weekTotal, masked)}",
                style = MaterialTheme.typography.labelMedium,
                color = Color.White,
              )
            }
          }
        }
      }
    }

    // Fast 2-Tap Cash Logger Card
    item {
      BirrCard(modifier = Modifier.fillMaxWidth().testTag("quick_cash_logger_card")) {
        Column(
          modifier = Modifier.padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Text(
            text = "Quick Cash Expense",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
          )

          Text(
            text = "Category Presets",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            LoanAndCashCalculator.CASH_PRESETS.forEach { preset ->
              val isSelected = selectedPreset.id == preset.id
              FilterChip(
                selected = isSelected,
                onClick = {
                  selectedPreset = preset
                  selectedCategoryId =
                    LoanAndCashCalculator.resolvePresetCategory(preset, state.categories)?.id
                  statusMessage = null
                  isError = false
                },
                leadingIcon = {
                  Icon(
                    imageVector = presetIcon(preset),
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                  )
                },
                label = { Text(preset.label) },
                modifier = Modifier.testTag("cash_preset_${preset.id}"),
              )
            }
          }

          OutlinedTextField(
            value = amountInput,
            onValueChange = {
              amountInput = it
              statusMessage = null
              isError = false
            },
            label = { Text("Cash Amount (ETB)") },
            placeholder = { Text("e.g. 150") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            colors =
              OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
              ),
            modifier = Modifier.fillMaxWidth().testTag("cash_amount_input"),
          )

          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            listOf("50", "100", "200", "500", "1000").forEach { quickAmt ->
              AssistChip(
                onClick = {
                  amountInput = quickAmt
                  statusMessage = null
                  isError = false
                },
                label = { Text("$quickAmt ETB") },
                modifier = Modifier.testTag("cash_quick_amount_$quickAmt"),
              )
            }
          }

          OutlinedTextField(
            value = noteInput,
            onValueChange = { noteInput = it },
            label = { Text("Note (optional)") },
            placeholder = { Text(selectedPreset.defaultNote) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().testTag("cash_note_input"),
          )

          Button(
            onClick = {
              val err =
                onLogCashExpense(
                  amountInput,
                  selectedPreset.label,
                  selectedCategoryId,
                  noteInput,
                )
              if (err == null) {
                val loggedAmt = amountInput.trim()
                statusMessage = "Logged $loggedAmt ETB under ${selectedPreset.label}."
                isError = false
                amountInput = ""
                noteInput = ""
              } else {
                statusMessage = err
                isError = true
              }
            },
            colors =
              ButtonDefaults.buttonColors(
                containerColor = HeroAccentGold,
                contentColor = HeroOnGold,
              ),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("log_cash_expense_btn"),
          ) {
            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Log Cash Expense", fontWeight = FontWeight.Bold)
          }

          statusMessage?.let { msg ->
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              if (!isError) {
                Icon(
                  imageVector = Icons.Filled.CheckCircle,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(16.dp),
                )
              }
              Text(
                text = msg,
                style = MaterialTheme.typography.bodySmall,
                color =
                  if (isError) MaterialTheme.colorScheme.error
                  else MaterialTheme.colorScheme.primary,
                modifier = Modifier.testTag("cash_log_status"),
              )
            }
          }
        }
      }
    }

    // Today's Cash Items
    item {
      BirrSectionHeader(
        title = "Today's Cash Log",
        trailingText = "${cashSummary.todayCount} item(s)",
      )
    }

    if (cashSummary.todayTransactions.isEmpty()) {
      item {
        BirrCard(modifier = Modifier.fillMaxWidth()) {
          Text(
            text = "No cash expenses logged today. Pick a category preset above and tap Log Cash Expense.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(18.dp),
          )
        }
      }
    } else {
      items(cashSummary.todayTransactions, key = { it.id }) { tx ->
        CashExpenseRowCard(
          tx = tx,
          category = tx.categoryId?.let { categoriesById[it] },
          masked = masked,
        )
      }
    }

    if (earlierCash.isNotEmpty()) {
      item {
        BirrSectionHeader(
          title = "Earlier Cash Expenses",
          trailingText = "${earlierCash.size} item(s)",
        )
      }
      items(earlierCash.take(25), key = { it.id }) { tx ->
        CashExpenseRowCard(
          tx = tx,
          category = tx.categoryId?.let { categoriesById[it] },
          masked = masked,
        )
      }
    }
  }
}

@Composable
private fun CashExpenseRowCard(
  tx: Transaction,
  category: Category?,
  masked: Boolean,
) {
  val timeText =
    remember(tx.timestamp) {
      val dt = Instant.ofEpochMilli(tx.timestamp).atZone(ZoneId.of("Africa/Addis_Ababa"))
      DateTimeFormatter.ofPattern("dd MMM · HH:mm", Locale.US).format(dt)
    }

  BirrCard(modifier = Modifier.fillMaxWidth().testTag("cash_tx_row_${tx.id}")) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Surface(
        shape = RoundedCornerShape(12.dp),
        color = SemanticCashBg,
        modifier = Modifier.size(42.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = Icons.Filled.Payments,
            contentDescription = null,
            tint = SemanticCash,
            modifier = Modifier.size(20.dp),
          )
        }
      }

      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
          text = tx.counterpartyName ?: tx.notes ?: "Cash Expense",
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Row(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Surface(
            color =
              category?.let { Color(it.colorHex).copy(alpha = 0.14f) }
                ?: MaterialTheme.colorScheme.surfaceVariant,
            shape = RoundedCornerShape(8.dp),
          ) {
            Text(
              text = category?.name ?: "Cash",
              style = MaterialTheme.typography.labelSmall,
              color =
                category?.let { Color(it.colorHex) }
                  ?: MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
            )
          }
          Text(
            text = timeText,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      Text(
        text = "-${Money.formatDisplayEtb(tx.totalDebited, masked, tx.currency)}",
        style =
          MaterialTheme.typography.titleSmall.copy(
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
          ),
        color = SemanticExpense,
      )
    }
  }
}

private fun presetIcon(preset: CashCategoryPreset): ImageVector =
  when (preset.id) {
    "coffee" -> Icons.Filled.LocalCafe
    "food" -> Icons.Filled.Restaurant
    "transport" -> Icons.Filled.DirectionsCar
    "groceries" -> Icons.Filled.ShoppingBag
    "airtime" -> Icons.Filled.PhoneAndroid
    "utilities" -> Icons.Filled.Bolt
    "health" -> Icons.Filled.MedicalServices
    else -> Icons.Filled.Payments
  }
