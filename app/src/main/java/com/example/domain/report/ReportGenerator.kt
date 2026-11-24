package com.example.domain.report

import com.example.domain.ledger.CategorySpendSlice
import com.example.domain.ledger.LedgerCalculator
import com.example.domain.ledger.PeriodLedgerSummary
import com.example.domain.model.Account
import com.example.domain.model.Category
import com.example.domain.model.Money
import com.example.domain.model.Transaction
import com.example.domain.model.TransactionType
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

data class ReportAccountLine(
  val displayName: String,
  val channel: String,
  val maskedNumber: String?,
  val currentBalance: BigDecimal?,
)

data class ReportTransactionRow(
  val dateIso: String,
  val timeFormatted: String,
  val type: String,
  val categoryName: String,
  val accountName: String,
  val counterpartyOrBiller: String,
  val amount: BigDecimal,
  val fee: BigDecimal,
  val vatOnFee: BigDecimal,
  val otherCharges: BigDecimal,
  val totalDebited: BigDecimal,
  val balanceAfter: BigDecimal?,
  val currency: String,
  val source: String,
  val referenceId: String,
  val isExcludedOwnTransfer: Boolean,
  val notes: String,
)

enum class ReportGroupingPeriod(val label: String) {
  DAILY("Daily"),
  WEEKLY("Weekly"),
  MONTHLY("Monthly"),
}

data class PeriodBreakdownBucket(
  val sortKey: Long,
  val label: String,
  val shortLabel: String,
  val sublabel: String,
  val income: BigDecimal,
  val expense: BigDecimal,
  val net: BigDecimal,
  val transactionCount: Int,
)

data class FinancialReportSnapshot(
  val selectedMonth: YearMonth?,
  val groupingPeriod: ReportGroupingPeriod = ReportGroupingPeriod.MONTHLY,
  val periodLabel: String,
  val generatedAtLabel: String,
  val suggestedFileStem: String,
  val includeOwnTransfersInRows: Boolean,
  val summary: PeriodLedgerSummary,
  val accounts: List<ReportAccountLine>,
  val categoryBreakdown: List<CategorySpendSlice>,
  val periodBreakdown: List<PeriodBreakdownBucket> = emptyList(),
  val rows: List<ReportTransactionRow>,
)

object ReportSnapshotBuilder {

  private val addisZone: ZoneId = ZoneId.of("Africa/Addis_Ababa")
  private val dateFmt = DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.US)
  private val timeFmt = DateTimeFormatter.ofPattern("HH:mm:ss", Locale.US)
  private val monthTitleFmt = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.US)
  private val dayTitleFmt = DateTimeFormatter.ofPattern("EEE, dd MMM yyyy", Locale.US)
  private val dayShortFmt = DateTimeFormatter.ofPattern("dd/MM", Locale.US)
  private val monthShortFmt = DateTimeFormatter.ofPattern("MMM yy", Locale.US)
  private val weekRangeFmt = DateTimeFormatter.ofPattern("dd MMM", Locale.US)
  private val generatedFmt = DateTimeFormatter.ofPattern("dd MMM yyyy · HH:mm", Locale.US)
  private val hundred = BigDecimal(100)

  fun build(
    selectedMonth: YearMonth?,
    includeOwnTransfersInRows: Boolean,
    accounts: List<Account>,
    categories: List<Category>,
    transactions: List<Transaction>,
    generatedAtMillis: Long = System.currentTimeMillis(),
    groupingPeriod: ReportGroupingPeriod = ReportGroupingPeriod.MONTHLY,
  ): FinancialReportSnapshot {
    val summary = LedgerCalculator.computePeriodSummary(transactions, selectedMonth)
    val accountsById = accounts.associateBy { it.id }
    val categoriesById = categories.associateBy { it.id }

    val monthScoped =
      if (selectedMonth == null) {
        transactions
      } else {
        transactions.filter { LedgerCalculator.yearMonthOf(it.timestamp) == selectedMonth }
      }

    // Category expense breakdown (always excludes OWN_ACCOUNT_TRANSFER)
    val expenseByCat = linkedMapOf<Long?, Pair<BigDecimal, Int>>()
    for (tx in monthScoped) {
      if (tx.isExcludedFromTotals || tx.type == TransactionType.OWN_ACCOUNT_TRANSFER) continue
      if (tx.type != TransactionType.EXPENSE && tx.type != TransactionType.TRANSFER_OUT) continue
      val (cur, count) = expenseByCat[tx.categoryId] ?: (Money.ZERO to 0)
      expenseByCat[tx.categoryId] = Money.normalizeScale(cur + tx.totalDebited) to (count + 1)
    }

    val categoryBreakdown =
      expenseByCat.entries
        .map { (catId, pair) ->
          val cat = catId?.let { categoriesById[it] }
          val pct =
            if (summary.totalExpense > BigDecimal.ZERO) {
              pair.first.multiply(hundred).divide(summary.totalExpense, 0, RoundingMode.HALF_UP).toInt()
            } else 0
          CategorySpendSlice(
            categoryId = catId,
            categoryName = cat?.name ?: "Uncategorized",
            colorHex = cat?.colorHex ?: 0xFF78909C,
            amount = pair.first,
            percentOfTotal = pct,
            transactionCount = pair.second,
          )
        }
        .sortedByDescending { it.amount }

    val periodBreakdown = buildPeriodBreakdown(monthScoped, groupingPeriod)

    val filteredForRows =
      monthScoped
        .filter { tx ->
          includeOwnTransfersInRows ||
            (!tx.isExcludedFromTotals && tx.type != TransactionType.OWN_ACCOUNT_TRANSFER)
        }
        .sortedWith(compareByDescending<Transaction> { it.timestamp }.thenByDescending { it.id })

    val rows =
      filteredForRows.map { tx ->
        val dt = Instant.ofEpochMilli(tx.timestamp).atZone(addisZone)
        val accName = accountsById[tx.accountId]?.displayName ?: tx.rawSender
        val catName = tx.categoryId?.let { categoriesById[it]?.name } ?: "Uncategorized"
        val party =
          tx.counterpartyName?.takeIf { it.isNotBlank() }
            ?: tx.billerName?.takeIf { it.isNotBlank() }
            ?: tx.packageName?.takeIf { it.isNotBlank() }
            ?: "${tx.rawSender} Entry"
        ReportTransactionRow(
          dateIso = dateFmt.format(dt),
          timeFormatted = timeFmt.format(dt),
          type = tx.type.name,
          categoryName = catName,
          accountName = accName,
          counterpartyOrBiller = party,
          amount = Money.normalizeScale(tx.amount),
          fee = Money.normalizeScale(tx.fee),
          vatOnFee = Money.normalizeScale(tx.vatOnFee),
          otherCharges = Money.normalizeScale(tx.otherCharges),
          totalDebited = Money.normalizeScale(tx.totalDebited),
          balanceAfter = tx.balanceAfter?.let { Money.normalizeScale(it) },
          currency = tx.currency,
          source = tx.source.name,
          referenceId = tx.referenceId.orEmpty(),
          isExcludedOwnTransfer =
            tx.isExcludedFromTotals || tx.type == TransactionType.OWN_ACCOUNT_TRANSFER,
          notes = tx.notes.orEmpty(),
        )
      }

    val accountLines =
      accounts
        .filter { !it.isArchived }
        .map { acc ->
          ReportAccountLine(
            displayName = acc.displayName,
            channel = acc.senderType.name,
            maskedNumber = acc.maskedNumber,
            currentBalance = acc.currentBalance?.let { Money.normalizeScale(it) },
          )
        }

    val periodLabel =
      selectedMonth?.format(monthTitleFmt) ?: "All-Time Ledger"
    val fileSuffix = selectedMonth?.toString() ?: "all_time"
    val generatedLabel =
      generatedFmt.format(Instant.ofEpochMilli(generatedAtMillis).atZone(addisZone))

    return FinancialReportSnapshot(
      selectedMonth = selectedMonth,
      groupingPeriod = groupingPeriod,
      periodLabel = periodLabel,
      generatedAtLabel = generatedLabel,
      suggestedFileStem = "birr_tracker_${fileSuffix}",
      includeOwnTransfersInRows = includeOwnTransfersInRows,
      summary = summary,
      accounts = accountLines,
      categoryBreakdown = categoryBreakdown,
      periodBreakdown = periodBreakdown,
      rows = rows,
    )
  }

  private fun buildPeriodBreakdown(
    transactions: List<Transaction>,
    groupingPeriod: ReportGroupingPeriod,
  ): List<PeriodBreakdownBucket> {
    val counted =
      transactions.filter { !it.isExcludedFromTotals && it.type != TransactionType.OWN_ACCOUNT_TRANSFER }
    if (counted.isEmpty()) return emptyList()

    val grouped =
      when (groupingPeriod) {
        ReportGroupingPeriod.DAILY ->
          counted.groupBy { tx ->
            Instant.ofEpochMilli(tx.timestamp).atZone(addisZone).toLocalDate()
          }
            .map { (date, txs) ->
              buildBucket(
                sortKey = date.toEpochDay(),
                label = date.format(dayTitleFmt),
                shortLabel = date.format(dayShortFmt),
                sublabel = "${txs.size} tx",
                txs = txs,
              )
            }
        ReportGroupingPeriod.WEEKLY ->
          counted.groupBy { tx ->
            val d = Instant.ofEpochMilli(tx.timestamp).atZone(addisZone).toLocalDate()
            d.with(java.time.temporal.TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY))
          }
            .map { (monday, txs) ->
              val sunday = monday.plusDays(6)
              buildBucket(
                sortKey = monday.toEpochDay(),
                label = "Week of ${monday.format(weekRangeFmt)} – ${sunday.format(weekRangeFmt)}",
                shortLabel = monday.format(dayShortFmt),
                sublabel = "${txs.size} tx",
                txs = txs,
              )
            }
        ReportGroupingPeriod.MONTHLY ->
          counted.groupBy { tx ->
            LedgerCalculator.yearMonthOf(tx.timestamp)
          }
            .map { (ym, txs) ->
              buildBucket(
                sortKey = ym.year.toLong() * 12L + ym.monthValue,
                label = ym.format(monthTitleFmt),
                shortLabel = ym.format(monthShortFmt),
                sublabel = "${txs.size} tx",
                txs = txs,
              )
            }
      }

    return grouped.sortedBy { it.sortKey }
  }

  private fun buildBucket(
    sortKey: Long,
    label: String,
    shortLabel: String,
    sublabel: String,
    txs: List<Transaction>,
  ): PeriodBreakdownBucket {
    var income = Money.ZERO
    var expense = Money.ZERO
    txs.forEach { tx ->
      when (tx.type) {
        TransactionType.INCOME,
        TransactionType.TRANSFER_IN -> income += tx.amount
        TransactionType.EXPENSE,
        TransactionType.TRANSFER_OUT -> expense += tx.totalDebited
        TransactionType.OWN_ACCOUNT_TRANSFER -> Unit
      }
    }
    return PeriodBreakdownBucket(
      sortKey = sortKey,
      label = label,
      shortLabel = shortLabel,
      sublabel = sublabel,
      income = Money.normalizeScale(income),
      expense = Money.normalizeScale(expense),
      net = Money.normalizeScale(income - expense),
      transactionCount = txs.size,
    )
  }
}

object ReportCsvFormatter {

  private const val UTF8_BOM = "\uFEFF"

  fun formatCsv(snapshot: FinancialReportSnapshot): String {
    val sb = StringBuilder()
    sb.append(UTF8_BOM)
    sb.appendLine(
      "Date,Time,Type,Category,Account,Counterparty,Amount_ETB,Fee_ETB,VAT_ETB,Other_Charges_ETB,Total_Debited_ETB,Balance_After_ETB,Currency,Source,Reference_ID,Excluded_Own_Transfer,Notes"
    )
    for (row in snapshot.rows) {
      val fields =
        listOf(
          row.dateIso,
          row.timeFormatted,
          row.type,
          escapeTextCell(row.categoryName),
          escapeTextCell(row.accountName),
          escapeTextCell(row.counterpartyOrBiller),
          row.amount.toPlainString(),
          row.fee.toPlainString(),
          row.vatOnFee.toPlainString(),
          row.otherCharges.toPlainString(),
          row.totalDebited.toPlainString(),
          row.balanceAfter?.toPlainString().orEmpty(),
          row.currency,
          row.source,
          escapeTextCell(row.referenceId),
          row.isExcludedOwnTransfer.toString(),
          escapeTextCell(row.notes),
        )
      sb.appendLine(fields.joinToString(",") { rfc4180Quote(it) })
    }
    return sb.toString()
  }

  private fun escapeTextCell(value: String): String {
    val cleaned = value.replace("\r\n", " ").replace('\n', ' ').replace('\r', ' ').trim()
    return if (cleaned.isNotEmpty() && cleaned.first() in setOf('=', '+', '-', '@')) {
      "'$cleaned"
    } else {
      cleaned
    }
  }

  private fun rfc4180Quote(field: String): String {
    val needsQuotes =
      field.contains(',') || field.contains('"') || field.contains('\n') || field.contains('\r')
    return if (needsQuotes) {
      "\"${field.replace("\"", "\"\"")}\""
    } else {
      field
    }
  }
}
