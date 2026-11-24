package com.example.domain.ledger

import com.example.domain.model.Account
import com.example.domain.model.Category
import com.example.domain.model.LoanDirection
import com.example.domain.model.LoanEntry
import com.example.domain.model.Money
import com.example.domain.model.SenderType
import com.example.domain.model.Transaction
import com.example.domain.model.TransactionType
import java.math.BigDecimal
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import java.util.Locale

data class LoanSummarySnapshot(
  val openCount: Int = 0,
  val paidCount: Int = 0,
  val overdueCount: Int = 0,
  val dueThisWeekCount: Int = 0,
  val totalLentOpen: BigDecimal = Money.ZERO,
  val totalBorrowedOpen: BigDecimal = Money.ZERO,
  val netLoanPosition: BigDecimal = Money.ZERO,
  val openLoans: List<LoanEntry> = emptyList(),
  val paidLoans: List<LoanEntry> = emptyList(),
)

data class CashCategoryPreset(
  val id: String,
  val label: String,
  val targetCategoryName: String,
  val defaultNote: String,
)

data class CashExpenseDailySnapshot(
  val todayTotal: BigDecimal = Money.ZERO,
  val todayCount: Int = 0,
  val weekTotal: BigDecimal = Money.ZERO,
  val todayTransactions: List<Transaction> = emptyList(),
  val allCashTransactions: List<Transaction> = emptyList(),
  val categoryTotalsToday: Map<Long?, BigDecimal> = emptyMap(),
)

object LoanAndCashCalculator {

  val addisZone: ZoneId = ZoneId.of("Africa/Addis_Ababa")
  private val shortDateFmt = DateTimeFormatter.ofPattern("dd MMM", Locale.US)

  val CASH_PRESETS: List<CashCategoryPreset> =
    listOf(
      CashCategoryPreset("coffee", "Coffee & Tea", "Food", "Coffee & Tea (Cash)"),
      CashCategoryPreset("food", "Food & Lunch", "Food", "Meal (Cash)"),
      CashCategoryPreset("transport", "Transport", "Transport", "Taxi / Ride (Cash)"),
      CashCategoryPreset("groceries", "Groceries", "Shopping", "Groceries (Cash)"),
      CashCategoryPreset("airtime", "Airtime & Data", "Airtime & Data", "Mobile Top-up (Cash)"),
      CashCategoryPreset("utilities", "Utilities", "Utilities", "Utility Bill (Cash)"),
      CashCategoryPreset("health", "Health", "Health", "Pharmacy / Clinic (Cash)"),
      CashCategoryPreset("other", "Other Cash", "Other", "Cash Expense"),
    )

  fun resolvePresetCategory(preset: CashCategoryPreset, categories: List<Category>): Category? {
    val nonTransfer = categories.filter { !it.isInternalTransfer }
    return nonTransfer.firstOrNull { it.name.equals(preset.targetCategoryName, ignoreCase = true) }
      ?: nonTransfer.firstOrNull {
        it.name.contains(preset.targetCategoryName, ignoreCase = true) ||
          it.name.contains(preset.label, ignoreCase = true)
      }
      ?: nonTransfer.firstOrNull { it.name.equals("Other", ignoreCase = true) }
      ?: nonTransfer.firstOrNull()
  }

  fun computeLoanSummary(
    loans: List<LoanEntry>,
    nowMillis: Long = System.currentTimeMillis(),
  ): LoanSummarySnapshot {
    val today = Instant.ofEpochMilli(nowMillis).atZone(addisZone).toLocalDate()
    val open =
      loans
        .filter { !it.isPaid }
        .sortedWith(
          compareBy<LoanEntry> { it.dueDateMillis ?: Long.MAX_VALUE }
            .thenByDescending { it.loanDateMillis }
        )
    val paid = loans.filter { it.isPaid }.sortedByDescending { it.paidAtMillis ?: it.loanDateMillis }

    var lentTotal = Money.ZERO
    var borrowedTotal = Money.ZERO
    var overdueCount = 0
    var dueSoonCount = 0

    for (loan in open) {
      when (loan.direction) {
        LoanDirection.LENT -> lentTotal += loan.amount
        LoanDirection.BORROWED -> borrowedTotal += loan.amount
      }
      val dueMs = loan.dueDateMillis
      if (dueMs != null) {
        val dueDay = Instant.ofEpochMilli(dueMs).atZone(addisZone).toLocalDate()
        val daysDelta = ChronoUnit.DAYS.between(today, dueDay)
        if (daysDelta < 0L) {
          overdueCount++
        } else if (daysDelta <= 7L) {
          dueSoonCount++
        }
      }
    }

    return LoanSummarySnapshot(
      openCount = open.size,
      paidCount = paid.size,
      overdueCount = overdueCount,
      dueThisWeekCount = dueSoonCount,
      totalLentOpen = Money.normalizeScale(lentTotal),
      totalBorrowedOpen = Money.normalizeScale(borrowedTotal),
      netLoanPosition = Money.normalizeScale(lentTotal - borrowedTotal),
      openLoans = open,
      paidLoans = paid,
    )
  }

  fun dueStatusLabel(dueDateMillis: Long?, isPaid: Boolean, nowMillis: Long = System.currentTimeMillis()): String {
    if (isPaid) return "Paid"
    if (dueDateMillis == null) return "No due date"
    val today = Instant.ofEpochMilli(nowMillis).atZone(addisZone).toLocalDate()
    val dueDate = Instant.ofEpochMilli(dueDateMillis).atZone(addisZone).toLocalDate()
    val delta = ChronoUnit.DAYS.between(today, dueDate)
    return when {
      delta < 0L -> "Overdue by ${-delta}d (${dueDate.format(shortDateFmt)})"
      delta == 0L -> "Due today (${dueDate.format(shortDateFmt)})"
      delta <= 7L -> "Due in ${delta}d (${dueDate.format(shortDateFmt)})"
      else -> "Due ${dueDate.format(shortDateFmt)}"
    }
  }

  fun isOverdue(loan: LoanEntry, nowMillis: Long = System.currentTimeMillis()): Boolean {
    if (loan.isPaid || loan.dueDateMillis == null) return false
    val today = Instant.ofEpochMilli(nowMillis).atZone(addisZone).toLocalDate()
    val dueDate = Instant.ofEpochMilli(loan.dueDateMillis).atZone(addisZone).toLocalDate()
    return dueDate.isBefore(today)
  }

  fun buildWeeklyLoanReminderText(
    openLoans: List<LoanEntry>,
    nowMillis: Long = System.currentTimeMillis(),
  ): Pair<String, String> {
    if (openLoans.isEmpty()) {
      return "Weekly Loan Reminder" to "All loans are settled. You have 0 open loan entries."
    }
    val summary = computeLoanSummary(openLoans, nowMillis)
    val title =
      "Weekly Loan Reminder · ${summary.openCount} open" +
        if (summary.overdueCount > 0) " (${summary.overdueCount} overdue)" else ""
    val header =
      "Lent: ${Money.formatEtb(summary.totalLentOpen)} · Borrowed: ${Money.formatEtb(summary.totalBorrowedOpen)}"
    val lines =
      summary.openLoans.take(6).map { loan ->
        val dir = if (loan.direction == LoanDirection.LENT) "Lent to" else "Borrowed from"
        val due = dueStatusLabel(loan.dueDateMillis, loan.isPaid, nowMillis)
        "• $dir ${loan.personName}: ${Money.formatEtb(loan.amount)} ($due)"
      }
    val moreLine =
      if (summary.openLoans.size > 6) "\n+ ${summary.openLoans.size - 6} more open entry(ies)" else ""
    return title to "$header\n${lines.joinToString("\n")}$moreLine"
  }

  fun computeCashExpenseSummary(
    transactions: List<Transaction>,
    accounts: List<Account>,
    nowMillis: Long = System.currentTimeMillis(),
  ): CashExpenseDailySnapshot {
    val cashAccountIds =
      accounts
        .filter {
          (it.senderType == SenderType.CUSTOM && it.senderKey.equals("CASH", ignoreCase = true)) ||
            it.accountKey.equals("CUSTOM:CASH", ignoreCase = true) ||
            it.displayName.equals("Cash Wallet", ignoreCase = true)
        }
        .map { it.id }
        .toSet()

    val cashExpenses =
      transactions
        .filter { tx ->
          !tx.isExcludedFromTotals &&
            tx.type == TransactionType.EXPENSE &&
            (tx.accountId in cashAccountIds || tx.rawSender.equals("Cash", ignoreCase = true))
        }
        .sortedByDescending { it.timestamp }

    val today = Instant.ofEpochMilli(nowMillis).atZone(addisZone).toLocalDate()
    val startOfToday = today.atStartOfDay(addisZone).toInstant().toEpochMilli()
    val endOfToday = today.plusDays(1).atStartOfDay(addisZone).toInstant().toEpochMilli()
    val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val startOfWeek = monday.atStartOfDay(addisZone).toInstant().toEpochMilli()

    val todayTxs = cashExpenses.filter { it.timestamp in startOfToday until endOfToday }
    val weekTxs = cashExpenses.filter { it.timestamp in startOfWeek until endOfToday }

    val todayTotal = Money.normalizeScale(todayTxs.fold(Money.ZERO) { acc, tx -> acc + tx.totalDebited })
    val weekTotal = Money.normalizeScale(weekTxs.fold(Money.ZERO) { acc, tx -> acc + tx.totalDebited })

    val byCat = linkedMapOf<Long?, BigDecimal>()
    todayTxs.forEach { tx ->
      byCat[tx.categoryId] = Money.normalizeScale((byCat[tx.categoryId] ?: Money.ZERO) + tx.totalDebited)
    }

    return CashExpenseDailySnapshot(
      todayTotal = todayTotal,
      todayCount = todayTxs.size,
      weekTotal = weekTotal,
      todayTransactions = todayTxs,
      allCashTransactions = cashExpenses,
      categoryTotalsToday = byCat,
    )
  }
}
