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
import java.time.LocalDate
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
  val tags: List<String> = emptyList(),
  val isTaxTagged: Boolean = false,
)

enum class ReportGroupingPeriod(val label: String) {
  DAILY("Daily"),
  WEEKLY("Weekly"),
  MONTHLY("Monthly"),
  YEARLY("Yearly"),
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

data class ReportFilterSpec(
  val year: Int? = null,
  val month: YearMonth? = null,
  val startDateIso: String = "",
  val endDateIso: String = "",
  val personOrSearchQuery: String = "",
  val categoryId: Long? = null,
  val accountId: Long? = null,
  val tagQuery: String = "",
  val transactionType: TransactionType? = null,
  val taxDeductibleOnly: Boolean = false,
  val includeOwnTransfersInRows: Boolean = true,
) {
  val parsedStartDate: LocalDate?
    get() = parseIsoDateOrNull(startDateIso)

  val parsedEndDate: LocalDate?
    get() = parseIsoDateOrNull(endDateIso)

  val hasCustomScopeFilters: Boolean
    get() =
      year != null ||
        parsedStartDate != null ||
        parsedEndDate != null ||
        personOrSearchQuery.isNotBlank() ||
        categoryId != null ||
        accountId != null ||
        tagQuery.isNotBlank() ||
        transactionType != null ||
        taxDeductibleOnly

  val activeFilterCount: Int
    get() =
      listOf(
        year != null,
        month != null,
        parsedStartDate != null || parsedEndDate != null,
        personOrSearchQuery.isNotBlank(),
        categoryId != null,
        accountId != null,
        tagQuery.isNotBlank(),
        transactionType != null,
        taxDeductibleOnly,
      ).count { it }

  fun describeSummary(
    accountsById: Map<Long, Account>,
    categoriesById: Map<Long, Category>,
  ): String {
    val parts = buildList {
      when {
        month != null -> add(month.format(DateTimeFormatter.ofPattern("MMM yyyy", Locale.US)))
        year != null -> add("Year $year")
      }
      val start = parsedStartDate
      val end = parsedEndDate
      if (start != null || end != null) {
        add("${start ?: "..."} -> ${end ?: "..."}")
      }
      if (personOrSearchQuery.isNotBlank()) add("Person/Query: \"${personOrSearchQuery.trim()}\"")
      categoryId?.let { id -> add("Category: ${categoriesById[id]?.name ?: "#$id"}") }
      accountId?.let { id -> add("Account: ${accountsById[id]?.displayName ?: "#$id"}") }
      if (tagQuery.isNotBlank()) add("Tag: #${tagQuery.trim()}")
      transactionType?.let { add("Type: ${it.name}") }
      if (taxDeductibleOnly) add("Tax / Deductible Only")
    }
    return if (parts.isEmpty()) "All-Time Ledger · No filters" else parts.joinToString(" · ")
  }

  companion object {
    fun parseIsoDateOrNull(raw: String): LocalDate? {
      val trimmed = raw.trim()
      if (trimmed.isEmpty()) return null
      return runCatching { LocalDate.parse(trimmed) }.getOrNull()
    }
  }
}

data class TaxReportSummary(
  val grossIncome: BigDecimal = Money.ZERO,
  val totalExpense: BigDecimal = Money.ZERO,
  val deductibleOrTaxTaggedExpense: BigDecimal = Money.ZERO,
  val deductibleCount: Int = 0,
  val serviceFeesTotal: BigDecimal = Money.ZERO,
  val vatPaidTotal: BigDecimal = Money.ZERO,
  val otherChargesTotal: BigDecimal = Money.ZERO,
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
  val filterSpec: ReportFilterSpec = ReportFilterSpec(month = selectedMonth, includeOwnTransfersInRows = includeOwnTransfersInRows),
  val activeFilterSummary: String = "All-Time Ledger",
  val taxSummary: TaxReportSummary = TaxReportSummary(),
  val includeTaxSummaryInCsv: Boolean = false,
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

  private val taxKeywords = setOf("tax", "vat", "deductible", "business", "invoice", "withholding", "payroll", "rent")

  fun isTaxTaggedTransaction(
    tx: Transaction,
    categoriesById: Map<Long, Category>,
  ): Boolean {
    if (tx.tags.any { tag -> taxKeywords.any { kw -> tag.contains(kw, ignoreCase = true) } }) {
      return true
    }
    if (tx.totalFees > BigDecimal.ZERO) {
      return true
    }
    val categoryName = tx.categoryId?.let { categoriesById[it]?.name }.orEmpty()
    if (taxKeywords.any { kw -> categoryName.contains(kw, ignoreCase = true) } ||
      categoryName.contains("Utilities", ignoreCase = true) ||
      categoryName.contains("Bank", ignoreCase = true) ||
      categoryName.contains("Health", ignoreCase = true) ||
      categoryName.contains("Education", ignoreCase = true)
    ) {
      return true
    }
    val notesText = tx.notes.orEmpty()
    return taxKeywords.any { kw -> notesText.contains(kw, ignoreCase = true) }
  }

  fun build(
    selectedMonth: YearMonth?,
    includeOwnTransfersInRows: Boolean,
    accounts: List<Account>,
    categories: List<Category>,
    transactions: List<Transaction>,
    generatedAtMillis: Long = System.currentTimeMillis(),
    groupingPeriod: ReportGroupingPeriod = ReportGroupingPeriod.MONTHLY,
    filterSpec: ReportFilterSpec? = null,
    includeTaxSummaryInCsv: Boolean = false,
    usdRateToEtb: BigDecimal = Money.DEFAULT_USD_RATE_ETB,
  ): FinancialReportSnapshot {
    val effectiveFilter =
      filterSpec ?: ReportFilterSpec(
        month = selectedMonth,
        includeOwnTransfersInRows = includeOwnTransfersInRows,
      )
    val accountsById = accounts.associateBy { it.id }
    val categoriesById = categories.associateBy { it.id }

    val startDate = effectiveFilter.parsedStartDate
    val endDate = effectiveFilter.parsedEndDate
    val personQuery = effectiveFilter.personOrSearchQuery.trim()
    val tagQuery = effectiveFilter.tagQuery.trim()

    val filteredTransactions =
      transactions.filter { tx ->
        val dt = Instant.ofEpochMilli(tx.timestamp).atZone(addisZone)
        val txDate = dt.toLocalDate()
        val txMonth = YearMonth.from(dt)

        val monthOk = effectiveFilter.month == null || txMonth == effectiveFilter.month
        val yearOk = effectiveFilter.year == null || txDate.year == effectiveFilter.year
        val startOk = startDate == null || !txDate.isBefore(startDate)
        val endOk = endDate == null || !txDate.isAfter(endDate)
        val catOk = effectiveFilter.categoryId == null || tx.categoryId == effectiveFilter.categoryId
        val accOk = effectiveFilter.accountId == null || tx.accountId == effectiveFilter.accountId
        val typeOk = effectiveFilter.transactionType == null || tx.type == effectiveFilter.transactionType
        val tagOk =
          tagQuery.isEmpty() || tx.tags.any { it.contains(tagQuery, ignoreCase = true) }
        val personOk =
          personQuery.isEmpty() ||
            listOfNotNull(
              tx.counterpartyName,
              tx.billerName,
              tx.packageName,
              tx.referenceId,
              tx.notes,
              tx.rawSender,
              accountsById[tx.accountId]?.displayName,
              tx.amount.toPlainString(),
            ).any { it.contains(personQuery, ignoreCase = true) }
        val taxOk =
          !effectiveFilter.taxDeductibleOnly || isTaxTaggedTransaction(tx, categoriesById)

        monthOk && yearOk && startOk && endOk && catOk && accOk && typeOk && tagOk && personOk && taxOk
      }

    // Compute totals over the already-filtered transactions
    val summary = computeSummary(filteredTransactions, usdRateToEtb)

    // Category expense breakdown (always excludes OWN_ACCOUNT_TRANSFER)
    val expenseByCat = linkedMapOf<Long?, Pair<BigDecimal, Int>>()
    for (tx in filteredTransactions) {
      if (tx.isExcludedFromTotals || tx.type == TransactionType.OWN_ACCOUNT_TRANSFER) continue
      if (tx.type != TransactionType.EXPENSE && tx.type != TransactionType.TRANSFER_OUT) continue
      val etbAmount = tx.etbEquivalentTotal(usdRateToEtb)
      val (cur, count) = expenseByCat[tx.categoryId] ?: (Money.ZERO to 0)
      expenseByCat[tx.categoryId] = Money.normalizeScale(cur + etbAmount) to (count + 1)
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

    val periodBreakdown = buildPeriodBreakdown(filteredTransactions, groupingPeriod, usdRateToEtb)

    val filteredForRows =
      filteredTransactions
        .filter { tx ->
          effectiveFilter.includeOwnTransfersInRows ||
            (!tx.isExcludedFromTotals && tx.type != TransactionType.OWN_ACCOUNT_TRANSFER)
        }
        .sortedWith(compareByDescending<Transaction> { it.timestamp }.thenByDescending { it.id })

    var deductibleExpenseTotal = Money.ZERO
    var deductibleCount = 0
    var serviceFeeSum = Money.ZERO
    var vatSum = Money.ZERO
    var otherChargesSum = Money.ZERO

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
        val taxTagged = isTaxTaggedTransaction(tx, categoriesById)
        val isExcludedOwn =
          tx.isExcludedFromTotals || tx.type == TransactionType.OWN_ACCOUNT_TRANSFER

        if (!isExcludedOwn) {
          serviceFeeSum += tx.fee
          vatSum += tx.vatOnFee
          otherChargesSum += tx.otherCharges
          if (taxTagged && (tx.type == TransactionType.EXPENSE || tx.type == TransactionType.TRANSFER_OUT)) {
            deductibleExpenseTotal += tx.etbEquivalentTotal(usdRateToEtb)
            deductibleCount++
          }
        }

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
          isExcludedOwnTransfer = isExcludedOwn,
          notes = tx.notes.orEmpty(),
          tags = tx.tags,
          isTaxTagged = taxTagged,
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
      when {
        effectiveFilter.month != null -> effectiveFilter.month.format(monthTitleFmt)
        effectiveFilter.year != null -> "Year ${effectiveFilter.year}"
        effectiveFilter.hasCustomScopeFilters -> "Filtered Statement"
        else -> "All-Time Ledger"
      }

    val fileSuffix =
      if (!effectiveFilter.hasCustomScopeFilters) {
        effectiveFilter.month?.toString() ?: "all_time"
      } else {
        buildString {
          append(effectiveFilter.month?.toString() ?: effectiveFilter.year?.toString() ?: "filtered")
          if (effectiveFilter.taxDeductibleOnly) append("_tax")
          else append("_custom")
        }
      }

    val generatedLabel =
      generatedFmt.format(Instant.ofEpochMilli(generatedAtMillis).atZone(addisZone))

    val taxSummary =
      TaxReportSummary(
        grossIncome = summary.totalIncome,
        totalExpense = summary.totalExpense,
        deductibleOrTaxTaggedExpense = Money.normalizeScale(deductibleExpenseTotal),
        deductibleCount = deductibleCount,
        serviceFeesTotal = Money.normalizeScale(serviceFeeSum),
        vatPaidTotal = Money.normalizeScale(vatSum),
        otherChargesTotal = Money.normalizeScale(otherChargesSum),
      )

    return FinancialReportSnapshot(
      selectedMonth = effectiveFilter.month,
      groupingPeriod = groupingPeriod,
      periodLabel = periodLabel,
      generatedAtLabel = generatedLabel,
      suggestedFileStem = "birr_tracker_${fileSuffix}",
      includeOwnTransfersInRows = effectiveFilter.includeOwnTransfersInRows,
      summary = summary,
      accounts = accountLines,
      categoryBreakdown = categoryBreakdown,
      periodBreakdown = periodBreakdown,
      rows = rows,
      filterSpec = effectiveFilter,
      activeFilterSummary = effectiveFilter.describeSummary(accountsById, categoriesById),
      taxSummary = taxSummary,
      includeTaxSummaryInCsv = includeTaxSummaryInCsv || effectiveFilter.hasCustomScopeFilters,
    )
  }

  private fun computeSummary(
    transactions: List<Transaction>,
    usdRateToEtb: BigDecimal,
  ): PeriodLedgerSummary {
    var income = Money.ZERO
    var expense = Money.ZERO
    var fees = Money.ZERO
    var excludedTransfers = Money.ZERO
    var included = 0
    var needsReview = 0

    for (tx in transactions) {
      if (tx.needsReview) needsReview++
      val isInternalExcluded =
        tx.isExcludedFromTotals || tx.type == TransactionType.OWN_ACCOUNT_TRANSFER
      if (isInternalExcluded) {
        excludedTransfers += tx.amount
        fees += tx.totalFees
        continue
      }
      included++
      fees += tx.totalFees
      when (tx.type) {
        TransactionType.INCOME,
        TransactionType.TRANSFER_IN -> income += tx.etbEquivalentTotal(usdRateToEtb)
        TransactionType.EXPENSE,
        TransactionType.TRANSFER_OUT -> expense += tx.etbEquivalentTotal(usdRateToEtb)
        TransactionType.OWN_ACCOUNT_TRANSFER -> Unit
      }
    }

    return PeriodLedgerSummary(
      totalIncome = Money.normalizeScale(income),
      totalExpense = Money.normalizeScale(expense),
      totalFees = Money.normalizeScale(fees),
      netCashflow = Money.normalizeScale(income - expense),
      excludedTransferTotal = Money.normalizeScale(excludedTransfers),
      includedCount = included,
      needsReviewCount = needsReview,
    )
  }

  private fun buildPeriodBreakdown(
    transactions: List<Transaction>,
    groupingPeriod: ReportGroupingPeriod,
    usdRateToEtb: BigDecimal,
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
                usdRateToEtb = usdRateToEtb,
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
                usdRateToEtb = usdRateToEtb,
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
                usdRateToEtb = usdRateToEtb,
              )
            }
        ReportGroupingPeriod.YEARLY ->
          counted.groupBy { tx ->
            Instant.ofEpochMilli(tx.timestamp).atZone(addisZone).year
          }
            .map { (year, txs) ->
              buildBucket(
                sortKey = year.toLong(),
                label = "Year $year",
                shortLabel = year.toString(),
                sublabel = "${txs.size} tx",
                txs = txs,
                usdRateToEtb = usdRateToEtb,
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
    usdRateToEtb: BigDecimal,
  ): PeriodBreakdownBucket {
    var income = Money.ZERO
    var expense = Money.ZERO
    txs.forEach { tx ->
      val etbAmount = tx.etbEquivalentTotal(usdRateToEtb)
      when (tx.type) {
        TransactionType.INCOME,
        TransactionType.TRANSFER_IN -> income += etbAmount
        TransactionType.EXPENSE,
        TransactionType.TRANSFER_OUT -> expense += etbAmount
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

  fun formatCsv(
    snapshot: FinancialReportSnapshot,
    includeTaxSummarySection: Boolean = snapshot.includeTaxSummaryInCsv,
  ): String {
    val sb = StringBuilder()
    sb.append(UTF8_BOM)
    if (includeTaxSummarySection) {
      sb.appendLine("# Birr Tracker Tax & Financial Statement")
      sb.appendLine("# Filters: ${escapeTextCell(snapshot.activeFilterSummary)}")
      sb.appendLine(
        "# Gross_Income_ETB=${snapshot.taxSummary.grossIncome.toPlainString()}, Total_Expense_ETB=${snapshot.taxSummary.totalExpense.toPlainString()}, Tax_Deductible_ETB=${snapshot.taxSummary.deductibleOrTaxTaggedExpense.toPlainString()}, Service_Fees_ETB=${snapshot.taxSummary.serviceFeesTotal.toPlainString()}, VAT_15pct_ETB=${snapshot.taxSummary.vatPaidTotal.toPlainString()}, Other_Charges_ETB=${snapshot.taxSummary.otherChargesTotal.toPlainString()}"
      )
    }
    sb.appendLine(
      "Date,Time,Type,Category,Account,Counterparty,Amount_ETB,Fee_ETB,VAT_ETB,Other_Charges_ETB,Total_Debited_ETB,Balance_After_ETB,Currency,Source,Reference_ID,Excluded_Own_Transfer,Notes,Tax_Tagged,Tags"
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
          row.isTaxTagged.toString(),
          escapeTextCell(row.tags.joinToString("; ")),
        )
      sb.appendLine(fields.joinToString(",") { rfc4180Quote(it) })
    }
    return sb.toString()
  }

  private fun escapeTextCell(value: String): String {
    val cleaned = value.replace("\r\n", " ").replace('\n', ' ').replace('\r', ' ').trim()
    return if (cleaned.isNotEmpty() && cleaned.first() in setOf('=', '+', '-', '@', '#')) {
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
