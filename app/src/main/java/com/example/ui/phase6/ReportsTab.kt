package com.example.ui.phase6

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.security.BalanceMaskKeys
import com.example.domain.ledger.DashboardAnalytics
import com.example.domain.model.Money
import com.example.domain.report.PeriodBreakdownBucket
import com.example.domain.report.ReportFilterSpec
import com.example.domain.report.ReportGroupingPeriod
import com.example.domain.report.ReportTransactionRow
import com.example.ui.phase3.BirrTrackerUiState
import com.example.ui.theme.BirrCard
import com.example.ui.theme.BirrSectionHeader
import com.example.ui.theme.HeroAccentGold
import com.example.ui.theme.HeroOnGold
import com.example.ui.theme.SemanticExpense
import com.example.ui.theme.SemanticIncome
import com.example.ui.theme.SemanticTransfer
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun ReportsTab(
  state: BirrTrackerUiState,
  onSelectReportMonth: (YearMonth?) -> Unit,
  onSetIncludeOwnTransfers: (Boolean) -> Unit,
  onExportCsvToUri: (Uri) -> Unit,
  onExportPdfToUri: (Uri) -> Unit,
  onPrepareCsvShare: () -> Unit,
  onPreparePdfShare: () -> Unit,
  onConsumePendingShare: () -> Unit,
  onClearStatus: () -> Unit,
  onReportShareError: (String) -> Unit,
  modifier: Modifier = Modifier,
  onSelectGroupingPeriod: (ReportGroupingPeriod) -> Unit = {},
  onToggleItemBalanceMask: (String) -> Unit = {},
  onUpdateReportFilterSpec: (ReportFilterSpec) -> Unit = {},
  onResetReportFilters: () -> Unit = {},
  onSetIncludeTaxSummaryInCsv: (Boolean) -> Unit = {},
) {
  val context = LocalContext.current
  val reportUi = state.reportUiState
  val snapshot = state.reportSnapshot
  val reportMasked = state.securitySettings.isItemMasked(BalanceMaskKeys.HERO_REPORTS)
  var showExpenseMetric by remember { mutableStateOf(true) }
  var showFilterSheet by remember { mutableStateOf(false) }
  val monthFmt = remember { DateTimeFormatter.ofPattern("MMM yyyy", Locale.US) }

  val scopeMonths =
    remember(state.availableMonths) {
      (state.availableMonths + DashboardAnalytics.currentYearMonth()).distinct().sortedDescending()
    }
  val scopeYears =
    remember(scopeMonths) {
      scopeMonths.map { it.year }.distinct().sortedDescending()
    }
  val availableTags =
    remember(state.allTransactions) {
      state.allTransactions.flatMap { it.tags }.distinct().sorted()
    }

  val csvSaveLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
      if (uri != null) {
        onExportCsvToUri(uri)
      }
    }

  val pdfSaveLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri
      ->
      if (uri != null) {
        onExportPdfToUri(uri)
      }
    }

  LaunchedEffect(reportUi.pendingShareUri) {
    val uri = reportUi.pendingShareUri ?: return@LaunchedEffect
    val mimeType = reportUi.pendingShareMimeType ?: "*/*"
    val title = reportUi.pendingShareTitle ?: "Birr Tracker Statement"
    runCatching {
      val shareIntent =
        Intent(Intent.ACTION_SEND).apply {
          type = mimeType
          putExtra(Intent.EXTRA_STREAM, uri)
          putExtra(Intent.EXTRA_SUBJECT, title)
          addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
      context.startActivity(Intent.createChooser(shareIntent, title))
    }.onFailure { err ->
      onReportShareError(err.localizedMessage ?: "No app available to share this report.")
    }
    onConsumePendingShare()
  }

  LazyColumn(
    modifier = modifier.fillMaxSize().testTag("reports_list"),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    // Statistics Chart Card (Daily | Weekly | Monthly + Expense | Income, Image 3 style)
    item {
      StatisticsBreakdownCard(
        groupingPeriod = reportUi.groupingPeriod,
        buckets = snapshot.periodBreakdown,
        totalExpense = snapshot.summary.totalExpense,
        totalIncome = snapshot.summary.totalIncome,
        showExpenseMetric = showExpenseMetric,
        masked = reportMasked,
        onToggleMetric = { showExpenseMetric = it },
        onSelectGroupingPeriod = onSelectGroupingPeriod,
        onToggleMask = { onToggleItemBalanceMask(BalanceMaskKeys.HERO_REPORTS) },
      )
    }

    // Period Breakdown Rows (Day-by-Day / Week-by-Week / Month-by-Month / Year-by-Year)
    if (snapshot.periodBreakdown.isNotEmpty()) {
      item {
        val headerText =
          when (reportUi.groupingPeriod) {
            ReportGroupingPeriod.DAILY -> "Daily Breakdown (Day by Day)"
            ReportGroupingPeriod.WEEKLY -> "Weekly Breakdown (Week by Week)"
            ReportGroupingPeriod.MONTHLY -> "Monthly Breakdown (Month by Month)"
            ReportGroupingPeriod.YEARLY -> "Yearly Breakdown (Year by Year)"
          }
        Text(
          text = headerText,
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold,
          modifier = Modifier.semantics { heading() }.testTag("period_breakdown_heading"),
        )
      }
      items(snapshot.periodBreakdown.take(14), key = { "${reportUi.groupingPeriod.name}_${it.sortKey}" }) { bucket ->
        PeriodBreakdownBucketCard(bucket = bucket, masked = reportMasked)
      }
    }

    // Scope & Pre-Export Filter Card
    item {
      BirrCard(
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = stringResource(R.string.reports_title),
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.SemiBold,
              modifier = Modifier.semantics { heading() }.weight(1f),
            )
            val activeCount = reportUi.filterSpec.activeFilterCount
            AssistChip(
              onClick = { showFilterSheet = true },
              leadingIcon = {
                Icon(
                  imageVector = Icons.Filled.FilterList,
                  contentDescription = null,
                  modifier = Modifier.size(16.dp),
                )
              },
              label = {
                Text(if (activeCount > 0) "Filters ($activeCount)" else "Filter Data")
              },
              modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("report_open_filters_btn"),
            )
          }

          Text(
            text = "Active scope: ${snapshot.activeFilterSummary}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )

          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            FilterChip(
              selected = reportUi.selectedMonth == null && reportUi.filterSpec.year == null,
              onClick = { onResetReportFilters() },
              label = { Text("All-Time") },
              modifier = Modifier.testTag("report_month_all"),
            )
            scopeYears.forEach { yr ->
              FilterChip(
                selected = reportUi.selectedMonth == null && reportUi.filterSpec.year == yr,
                onClick = {
                  onUpdateReportFilterSpec(
                    reportUi.filterSpec.copy(year = yr, month = null)
                  )
                },
                label = { Text("$yr Yearly") },
                modifier = Modifier.testTag("report_year_$yr"),
              )
            }
            FilterChip(
              selected = reportUi.filterSpec.taxDeductibleOnly,
              onClick = {
                onUpdateReportFilterSpec(
                  reportUi.filterSpec.copy(taxDeductibleOnly = !reportUi.filterSpec.taxDeductibleOnly)
                )
              },
              label = { Text("Tax / Deductible") },
              modifier = Modifier.testTag("report_quick_tax_chip"),
            )
            scopeMonths.forEach { ym ->
              FilterChip(
                selected = reportUi.selectedMonth == ym,
                onClick = { onSelectReportMonth(ym) },
                label = { Text(ym.format(monthFmt)) },
                modifier = Modifier.testTag("report_month_$ym"),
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
              Text(
                text = "Include own transfers in ledger table",
                style = MaterialTheme.typography.bodyMedium,
              )
              Text(
                text = "Always excluded from Income/Expense totals to prevent double-counting",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Switch(
              checked = reportUi.includeOwnTransfersInRows,
              onCheckedChange = onSetIncludeOwnTransfers,
              modifier = Modifier.testTag("report_include_own_transfers_switch"),
            )
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
              Text(
                text = "Include tax & fee summary block in CSV",
                style = MaterialTheme.typography.bodyMedium,
              )
              Text(
                text = "Adds gross income, deductible expenses, service fees, and 15% VAT summary header rows",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Switch(
              checked = snapshot.includeTaxSummaryInCsv,
              onCheckedChange = onSetIncludeTaxSummaryInCsv,
              modifier = Modifier.testTag("report_tax_csv_switch"),
            )
          }
        }
      }
    }

    // Export Progress & Status Feedback
    if (reportUi.isExporting) {
      item {
        LinearProgressIndicator(
          modifier = Modifier.fillMaxWidth().testTag("report_export_progress")
        )
      }
    }

    if (reportUi.exportStatusMessage != null) {
      item {
        Card(
          modifier = Modifier.fillMaxWidth().testTag("report_status_banner"),
          shape = RoundedCornerShape(16.dp),
          colors =
            CardDefaults.cardColors(
              containerColor = MaterialTheme.colorScheme.primaryContainer,
              contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            ),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              imageVector = Icons.Filled.CheckCircle,
              contentDescription = "Export succeeded",
              modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
              text = reportUi.exportStatusMessage,
              style = MaterialTheme.typography.bodySmall,
              modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onClearStatus) {
              Icon(Icons.Filled.Close, contentDescription = "Dismiss export status")
            }
          }
        }
      }
    }

    if (reportUi.exportError != null) {
      item {
        Card(
          modifier = Modifier.fillMaxWidth().testTag("report_error_banner"),
          shape = RoundedCornerShape(16.dp),
          colors =
            CardDefaults.cardColors(
              containerColor = MaterialTheme.colorScheme.errorContainer,
              contentColor = MaterialTheme.colorScheme.onErrorContainer,
            ),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              imageVector = Icons.Filled.ErrorOutline,
              contentDescription = "Export error",
              modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
              text = reportUi.exportError,
              style = MaterialTheme.typography.bodySmall,
              modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onClearStatus) {
              Icon(Icons.Filled.Close, contentDescription = "Dismiss export error")
            }
          }
        }
      }
    }

    // Export Action Cards (CSV + PDF)
    item {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // CSV Export Card
        BirrCard(
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(
                imageVector = Icons.Filled.TableChart,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
              )
              Spacer(modifier = Modifier.width(10.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = "CSV Spreadsheet (.csv)",
                  style = MaterialTheme.typography.titleSmall,
                )
                Text(
                  text = "UTF-8 BOM with exact BigDecimal ETB amounts, fees, VAT & reference IDs",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Button(
                onClick = { csvSaveLauncher.launch("${snapshot.suggestedFileStem}.csv") },
                enabled = !reportUi.isExporting,
                shape = RoundedCornerShape(14.dp),
                modifier =
                  Modifier.weight(1f)
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("save_csv_btn"),
              ) {
                Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.action_save_csv))
              }
              OutlinedButton(
                onClick = onPrepareCsvShare,
                enabled = !reportUi.isExporting,
                shape = RoundedCornerShape(14.dp),
                modifier =
                  Modifier.weight(1f)
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("share_csv_btn"),
              ) {
                Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.action_share_csv))
              }
            }
          }
        }

        // PDF Statement Card
        BirrCard(
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(
                imageVector = Icons.Filled.PictureAsPdf,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
              )
              Spacer(modifier = Modifier.width(10.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = "PDF Statement (.pdf)",
                  style = MaterialTheme.typography.titleSmall,
                )
                Text(
                  text = "Multi-page A4 statement with executive summary, accounts, categories & ledger",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Button(
                onClick = { pdfSaveLauncher.launch("${snapshot.suggestedFileStem}.pdf") },
                enabled = !reportUi.isExporting,
                shape = RoundedCornerShape(14.dp),
                modifier =
                  Modifier.weight(1f)
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("save_pdf_btn"),
              ) {
                Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.action_save_pdf))
              }
              OutlinedButton(
                onClick = onPreparePdfShare,
                enabled = !reportUi.isExporting,
                shape = RoundedCornerShape(14.dp),
                modifier =
                  Modifier.weight(1f)
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("share_pdf_btn"),
              ) {
                Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.action_share_pdf))
              }
            }
          }
        }
      }
    }

    // Live Statement Preview Card
    item {
      BirrCard(
        modifier = Modifier.fillMaxWidth().testTag("report_preview_card"),
      ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "Statement Preview · ${snapshot.periodLabel}",
                style = MaterialTheme.typography.titleSmall,
              )
              Text(
                text = "${snapshot.rows.size} row(s) ready · ${snapshot.accounts.size} active account(s)",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }

          HorizontalDivider()

          ReportMetricLine(
            label = "Total Income",
            value = Money.formatDisplayEtb(snapshot.summary.totalIncome, reportMasked, includeSign = true),
            valueColor = SemanticIncome,
          )
          ReportMetricLine(
            label = "Total Expense (incl. fees & VAT)",
            value = "-${Money.formatDisplayEtb(snapshot.summary.totalExpense, reportMasked)}",
            valueColor = SemanticExpense,
          )
          ReportMetricLine(
            label = "Fees, VAT & Charges",
            value = Money.formatDisplayEtb(snapshot.summary.totalFees, reportMasked),
            valueColor = MaterialTheme.colorScheme.onSurface,
          )
          ReportMetricLine(
            label = "Net Cashflow",
            value = Money.formatDisplayEtb(snapshot.summary.netCashflow, reportMasked, includeSign = true),
            valueColor =
              if (snapshot.summary.netCashflow >= Money.ZERO) SemanticIncome else SemanticExpense,
          )
          ReportMetricLine(
            label = "Excluded Own Transfers",
            value = Money.formatDisplayEtb(snapshot.summary.excludedTransferTotal, reportMasked),
            valueColor = SemanticTransfer,
          )
          ReportMetricLine(
            label = "Tax-Tagged / Deductible (${snapshot.taxSummary.deductibleCount} entries)",
            value = Money.formatDisplayEtb(snapshot.taxSummary.deductibleOrTaxTaggedExpense, reportMasked),
            valueColor = MaterialTheme.colorScheme.primary,
          )
          ReportMetricLine(
            label = "15% VAT Paid on Service Fees",
            value = Money.formatDisplayEtb(snapshot.taxSummary.vatPaidTotal, reportMasked),
            valueColor = MaterialTheme.colorScheme.onSurface,
          )

          if (snapshot.categoryBreakdown.isNotEmpty()) {
            HorizontalDivider()
            Text(
              text = "Top Expense Categories",
              style = MaterialTheme.typography.labelLarge,
            )
            snapshot.categoryBreakdown.take(3).forEach { slice ->
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Box(
                    modifier = Modifier.size(10.dp).clip(CircleShape).background(Color(slice.colorHex))
                  )
                  Spacer(modifier = Modifier.width(8.dp))
                  Text(
                    text = "${slice.categoryName} (${slice.transactionCount})",
                    style = MaterialTheme.typography.bodySmall,
                  )
                }
                Text(
                  text = "${Money.formatDisplayEtb(slice.amount, reportMasked)} (${slice.percentOfTotal}%)",
                  style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                )
              }
            }
          }

          HorizontalDivider()
          Text(
            text = "Sample Ledger Rows",
            style = MaterialTheme.typography.labelLarge,
          )
          if (snapshot.rows.isEmpty()) {
            Text(
              text = "No transactions match this statement period yet.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          } else {
            snapshot.rows.take(5).forEach { row ->
              ReportSampleRowItem(row = row, masked = reportMasked)
            }
            if (snapshot.rows.size > 5) {
              Text(
                text = "+ ${snapshot.rows.size - 5} more rows included in CSV and PDF exports",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
              )
            }
          }
        }
      }
    }

    // Privacy Guarantee Card
    item {
      Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors =
          CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
          ),
      ) {
        Row(
          modifier = Modifier.padding(14.dp),
          verticalAlignment = Alignment.Top,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Icon(
            imageVector = Icons.Filled.Shield,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp),
          )
          Text(
            text = stringResource(R.string.reports_privacy_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }

  if (showFilterSheet) {
    ReportPreExportFilterSheet(
      initialFilter = reportUi.filterSpec,
      availableYears = scopeYears,
      availableMonths = scopeMonths,
      accounts = state.accounts,
      categories = state.categories,
      availableTags = availableTags,
      onApply = onUpdateReportFilterSpec,
      onReset = onResetReportFilters,
      onDismiss = { showFilterSheet = false },
    )
  }
}

@Composable
private fun StatisticsBreakdownCard(
  groupingPeriod: ReportGroupingPeriod,
  buckets: List<PeriodBreakdownBucket>,
  totalExpense: BigDecimal,
  totalIncome: BigDecimal,
  showExpenseMetric: Boolean,
  masked: Boolean,
  onToggleMetric: (Boolean) -> Unit,
  onSelectGroupingPeriod: (ReportGroupingPeriod) -> Unit,
  onToggleMask: () -> Unit,
) {
  val chartBuckets = remember(buckets) { buckets.take(7).reversed() }
  val activeTotal = if (showExpenseMetric) totalExpense else totalIncome
  val barColor = if (showExpenseMetric) MaterialTheme.colorScheme.primary else SemanticIncome
  val guideColor = MaterialTheme.colorScheme.outlineVariant

  BirrCard(
    shape = RoundedCornerShape(22.dp),
    shadowElevation = 2.dp,
    modifier = Modifier.fillMaxWidth().testTag("statistics_chart_card"),
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      // Expense | Income Segmented Pill Switcher (Image 3 style)
      Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.padding(4.dp),
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          listOf(true to "Expense", false to "Income").forEach { (isExpenseOption, title) ->
            val selected = showExpenseMetric == isExpenseOption
            Surface(
              color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
              shape = RoundedCornerShape(10.dp),
              modifier =
                Modifier.weight(1f)
                  .clip(RoundedCornerShape(10.dp))
                  .clickable { onToggleMetric(isExpenseOption) }
                  .testTag(if (isExpenseOption) "stats_metric_expense" else "stats_metric_income"),
            ) {
              Box(
                modifier = Modifier.padding(vertical = 10.dp),
                contentAlignment = Alignment.Center,
              ) {
                Text(
                  text = title,
                  style = MaterialTheme.typography.labelLarge,
                  fontWeight = FontWeight.SemiBold,
                  color =
                    if (selected) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
        }
      }

      // Total Value + Per-Card Eye Toggle + Daily / Weekly / Monthly Chips
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = if (showExpenseMetric) "Total Expenses" else "Total Income",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Text(
            text = Money.formatDisplayEtb(activeTotal, masked),
            style = MaterialTheme.typography.headlineSmall.copy(
              fontFamily = FontFamily.Monospace,
              fontWeight = FontWeight.Bold,
            ),
            color = MaterialTheme.colorScheme.onSurface,
          )
        }
        IconButton(
          onClick = onToggleMask,
          modifier = Modifier.testTag("mask_btn_hero_reports"),
        ) {
          Icon(
            imageVector = if (masked) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
            contentDescription = if (masked) "Show report balances" else "Hide report balances",
          )
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        ReportGroupingPeriod.entries.forEach { period ->
          FilterChip(
            selected = groupingPeriod == period,
            onClick = { onSelectGroupingPeriod(period) },
            label = { Text(period.label) },
            modifier = Modifier.testTag("report_period_${period.name.lowercase()}"),
          )
        }
      }

      if (chartBuckets.isEmpty()) {
        Text(
          text = "No ${groupingPeriod.label.lowercase()} data yet in this period.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      } else {
        val maxAmount =
          remember(chartBuckets, showExpenseMetric) {
            chartBuckets
              .maxOfOrNull { if (showExpenseMetric) it.expense else it.income }
              ?.takeIf { it > BigDecimal.ZERO } ?: BigDecimal.ONE
          }
        val barRatios =
          remember(chartBuckets, showExpenseMetric, maxAmount) {
            chartBuckets.map { bucket ->
              val rawVal = if (showExpenseMetric) bucket.expense else bucket.income
              val hasValue = rawVal > BigDecimal.ZERO
              val ratio =
                if (hasValue) {
                  rawVal.divide(maxAmount, 4, RoundingMode.HALF_UP).toFloat().coerceIn(0f, 1f)
                } else 0f
              hasValue to ratio
            }
          }

        Canvas(modifier = Modifier.fillMaxWidth().height(132.dp)) {
          val chartHeight = size.height - 8f
          val count = barRatios.size
          val slotWidth = size.width / count.toFloat()
          val barWidth = (slotWidth * 0.48f).coerceIn(10f, 36f)

          // Horizontal guide lines
          listOf(0.25f, 0.5f, 0.75f, 1f).forEach { fraction ->
            val y = chartHeight * fraction
            drawLine(
              color = guideColor.copy(alpha = 0.65f),
              start = Offset(0f, y),
              end = Offset(size.width, y),
              strokeWidth = 1.2f,
            )
          }

          barRatios.forEachIndexed { idx, (hasValue, ratio) ->
            val barHeight = if (hasValue) (chartHeight * ratio).coerceAtLeast(8f) else 4f
            val left = idx * slotWidth + (slotWidth - barWidth) / 2f
            val top = chartHeight - barHeight
            drawRoundRect(
              color = if (hasValue) barColor else guideColor,
              topLeft = Offset(left, top),
              size = Size(barWidth, barHeight),
              cornerRadius = CornerRadius(10f, 10f),
            )
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          chartBuckets.forEach { bucket ->
            Text(
              text = bucket.shortLabel,
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f),
            )
          }
        }

        // Comparison delta banner (Image 3 style)
        if (chartBuckets.size >= 2) {
          val latest = chartBuckets.last()
          val prev = chartBuckets[chartBuckets.size - 2]
          val latestVal = if (showExpenseMetric) latest.expense else latest.income
          val prevVal = if (showExpenseMetric) prev.expense else prev.income
          val diff = Money.normalizeScale(latestVal - prevVal)
          val diffPrefix = if (diff >= BigDecimal.ZERO) "+" else "-"
          Surface(
            color = HeroAccentGold,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(
              text =
                "${latest.shortLabel} vs ${prev.shortLabel}: " +
                  if (masked) "ETB •••" else "$diffPrefix${Money.formatEtb(diff.abs())}",
              style = MaterialTheme.typography.labelLarge,
              fontWeight = FontWeight.SemiBold,
              color = HeroOnGold,
              modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun PeriodBreakdownBucketCard(
  bucket: PeriodBreakdownBucket,
  masked: Boolean,
) {
  BirrCard(
    shape = RoundedCornerShape(16.dp),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
        Text(
          text = bucket.label,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
        )
        Text(
          text = bucket.sublabel,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = "+${Money.formatDisplayEtb(bucket.income, masked)} / -${Money.formatDisplayEtb(bucket.expense, masked)}",
          style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = "Net ${Money.formatDisplayEtb(bucket.net, masked, includeSign = true)}",
          style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
          color = if (bucket.net >= Money.ZERO) SemanticIncome else SemanticExpense,
        )
      }
    }
  }
}

@Composable
private fun ReportMetricLine(
  label: String,
  value: String,
  valueColor: Color,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Text(
      text = value,
      style =
        MaterialTheme.typography.bodyMedium.copy(
          fontFamily = FontFamily.Monospace,
          fontWeight = FontWeight.SemiBold,
        ),
      color = valueColor,
    )
  }
}

@Composable
private fun ReportSampleRowItem(row: ReportTransactionRow, masked: Boolean) {
  Row(
    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Text(
          text = row.counterpartyOrBiller,
          style = MaterialTheme.typography.bodySmall,
          fontWeight = FontWeight.Medium,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        if (row.isExcludedOwnTransfer) {
          Surface(
            color = SemanticTransfer.copy(alpha = 0.14f),
            shape = MaterialTheme.shapes.extraSmall,
          ) {
            Text(
              text = "OWN",
              style = MaterialTheme.typography.labelSmall,
              color = SemanticTransfer,
              modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
            )
          }
        }
      }
      Text(
        text = "${row.dateIso} · ${row.categoryName} · ${row.accountName}",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }

    val amountText =
      when {
        masked -> "ETB •••"
        row.type == "INCOME" || row.type == "TRANSFER_IN" -> "+${Money.formatEtb(row.amount)}"
        row.isExcludedOwnTransfer -> Money.formatEtb(row.totalDebited)
        else -> "-${Money.formatEtb(row.totalDebited)}"
      }
    val amountColor =
      when {
        row.isExcludedOwnTransfer -> SemanticTransfer
        row.type == "INCOME" || row.type == "TRANSFER_IN" -> SemanticIncome
        else -> SemanticExpense
      }

    Text(
      text = amountText,
      style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
      color = amountColor,
    )
  }
}
