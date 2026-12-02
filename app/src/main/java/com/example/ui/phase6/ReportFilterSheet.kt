package com.example.ui.phase6

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.model.Account
import com.example.domain.model.Category
import com.example.domain.model.TransactionType
import com.example.domain.report.ReportFilterSpec
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ReportPreExportFilterSheet(
  initialFilter: ReportFilterSpec,
  availableYears: List<Int>,
  availableMonths: List<YearMonth>,
  accounts: List<Account>,
  categories: List<Category>,
  availableTags: List<String>,
  onApply: (ReportFilterSpec) -> Unit,
  onReset: () -> Unit,
  onDismiss: () -> Unit,
) {
  var draft by remember(initialFilter) { mutableStateOf(initialFilter) }
  val monthFmt = remember { DateTimeFormatter.ofPattern("MMM yyyy", Locale.US) }
  val addisZone = remember { ZoneId.of("Africa/Addis_Ababa") }
  val today = remember { LocalDate.now(addisZone) }

  val suggestedTags =
    remember(availableTags) {
      (listOf("tax", "deductible", "business", "vat", "rent") + availableTags)
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .distinctBy { it.lowercase(Locale.US) }
        .take(12)
    }

  val startInvalid =
    remember(draft.startDateIso) {
      draft.startDateIso.isNotBlank() && ReportFilterSpec.parseIsoDateOrNull(draft.startDateIso) == null
    }
  val endInvalid =
    remember(draft.endDateIso) {
      draft.endDateIso.isNotBlank() && ReportFilterSpec.parseIsoDateOrNull(draft.endDateIso) == null
    }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 20.dp)
          .padding(bottom = 28.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(
        text = "Filter Before Exporting",
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
      )
      Text(
        text = "Combine any filters by year, month, custom date range, person, category, account, tag, type, or tax-deductible scope before saving CSV or PDF.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      // Year Filter
      Text("Year", style = MaterialTheme.typography.labelLarge)
      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        FilterChip(
          selected = draft.year == null,
          onClick = { draft = draft.copy(year = null) },
          label = { Text("All Years") },
          modifier = Modifier.testTag("filter_year_all"),
        )
        availableYears.forEach { yr ->
          FilterChip(
            selected = draft.year == yr,
            onClick = {
              val nextMonth = draft.month?.takeIf { it.year == yr }
              draft = draft.copy(year = yr, month = nextMonth)
            },
            label = { Text(yr.toString()) },
            modifier = Modifier.testTag("filter_year_$yr"),
          )
        }
      }

      // Month Filter
      Text("Month", style = MaterialTheme.typography.labelLarge)
      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        FilterChip(
          selected = draft.month == null,
          onClick = { draft = draft.copy(month = null) },
          label = { Text("All Months") },
          modifier = Modifier.testTag("filter_month_all"),
        )
        availableMonths.forEach { ym ->
          FilterChip(
            selected = draft.month == ym,
            onClick = { draft = draft.copy(month = ym, year = ym.year) },
            label = { Text(ym.format(monthFmt)) },
            modifier = Modifier.testTag("filter_month_$ym"),
          )
        }
      }

      // Custom Date Range
      Text("Date Range (YYYY-MM-DD)", style = MaterialTheme.typography.labelLarge)
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        FilterChip(
          selected = draft.startDateIso.isBlank() && draft.endDateIso.isBlank(),
          onClick = { draft = draft.copy(startDateIso = "", endDateIso = "") },
          label = { Text("Any Date") },
        )
        FilterChip(
          selected = draft.startDateIso == today.minusDays(29).toString() && draft.endDateIso == today.toString(),
          onClick = {
            draft =
              draft.copy(
                year = null,
                month = null,
                startDateIso = today.minusDays(29).toString(),
                endDateIso = today.toString(),
              )
          },
          label = { Text("Last 30 Days") },
        )
        FilterChip(
          selected = draft.startDateIso == LocalDate.of(today.year, 1, 1).toString() && draft.endDateIso == today.toString(),
          onClick = {
            draft =
              draft.copy(
                year = today.year,
                month = null,
                startDateIso = LocalDate.of(today.year, 1, 1).toString(),
                endDateIso = today.toString(),
              )
          },
          label = { Text("Year to Date") },
        )
      }
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedTextField(
          value = draft.startDateIso,
          onValueChange = { draft = draft.copy(startDateIso = it.trim()) },
          label = { Text("From Date") },
          placeholder = { Text("2025-01-01") },
          isError = startInvalid,
          singleLine = true,
          modifier = Modifier.weight(1f).testTag("report_filter_start_date"),
        )
        OutlinedTextField(
          value = draft.endDateIso,
          onValueChange = { draft = draft.copy(endDateIso = it.trim()) },
          label = { Text("To Date") },
          placeholder = { Text("2025-12-31") },
          isError = endInvalid,
          singleLine = true,
          modifier = Modifier.weight(1f).testTag("report_filter_end_date"),
        )
      }

      // Person / Counterparty / Reference search
      OutlinedTextField(
        value = draft.personOrSearchQuery,
        onValueChange = { draft = draft.copy(personOrSearchQuery = it) },
        label = { Text("Person, Merchant, Reference or Note") },
        placeholder = { Text("e.g. Abebe, Ethio Telecom, Kaldi's") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("report_filter_person_input"),
      )

      // Tag filter
      OutlinedTextField(
        value = draft.tagQuery,
        onValueChange = { draft = draft.copy(tagQuery = it) },
        label = { Text("Filter by Tag") },
        placeholder = { Text("e.g. tax, deductible, business") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("report_filter_tag_input"),
      )
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        suggestedTags.forEach { tag ->
          FilterChip(
            selected = draft.tagQuery.equals(tag, ignoreCase = true),
            onClick = {
              draft =
                draft.copy(
                  tagQuery = if (draft.tagQuery.equals(tag, ignoreCase = true)) "" else tag
                )
            },
            label = { Text("#$tag") },
          )
        }
      }

      // Transaction Type
      Text("Transaction Type", style = MaterialTheme.typography.labelLarge)
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        FilterChip(
          selected = draft.transactionType == null,
          onClick = { draft = draft.copy(transactionType = null) },
          label = { Text("All Types") },
        )
        TransactionType.entries.forEach { tType ->
          FilterChip(
            selected = draft.transactionType == tType,
            onClick = { draft = draft.copy(transactionType = tType) },
            label = { Text(tType.name.replace('_', ' ')) },
          )
        }
      }

      // Category
      Text("Category", style = MaterialTheme.typography.labelLarge)
      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        FilterChip(
          selected = draft.categoryId == null,
          onClick = { draft = draft.copy(categoryId = null) },
          label = { Text("All Categories") },
        )
        categories.forEach { cat ->
          FilterChip(
            selected = draft.categoryId == cat.id,
            onClick = { draft = draft.copy(categoryId = cat.id) },
            label = { Text(cat.name) },
          )
        }
      }

      // Account
      Text("Account", style = MaterialTheme.typography.labelLarge)
      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        FilterChip(
          selected = draft.accountId == null,
          onClick = { draft = draft.copy(accountId = null) },
          label = { Text("All Accounts") },
        )
        val activeAccounts = remember(accounts) { accounts.filter { !it.isArchived } }
        activeAccounts.forEach { acc ->
          FilterChip(
            selected = draft.accountId == acc.id,
            onClick = { draft = draft.copy(accountId = acc.id) },
            label = { Text(acc.displayName) },
          )
        }
      }

      HorizontalDivider()

      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
          Text("Tax-Tagged / Deductible Only", style = MaterialTheme.typography.bodyMedium)
          Text(
            text = "Only entries with tax/vat/deductible/business tags, fees, or deductible categories",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Switch(
          checked = draft.taxDeductibleOnly,
          onCheckedChange = { draft = draft.copy(taxDeductibleOnly = it) },
          modifier = Modifier.testTag("report_filter_tax_only_switch"),
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
          Text("Include own transfers in ledger table", style = MaterialTheme.typography.bodyMedium)
          Text(
            text = "Always excluded from Income/Expense totals",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Switch(
          checked = draft.includeOwnTransfersInRows,
          onCheckedChange = { draft = draft.copy(includeOwnTransfersInRows = it) },
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        OutlinedButton(
          onClick = {
            onReset()
            onDismiss()
          },
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp).testTag("report_filter_reset_btn"),
        ) {
          Text("Reset All")
        }
        Button(
          onClick = {
            onApply(draft)
            onDismiss()
          },
          enabled = !startInvalid && !endInvalid,
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp).testTag("report_filter_apply_btn"),
        ) {
          Spacer(modifier = Modifier.width(2.dp))
          Text("Apply Filters")
        }
      }
    }
  }
}
