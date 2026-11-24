package com.example.domain.ledger

import com.example.domain.model.Budget
import com.example.domain.model.Category
import com.example.domain.model.Money
import com.example.domain.model.Transaction
import com.example.domain.model.TransactionType
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId

enum class BudgetAlertLevel {
  NORMAL,
  WARNING_80,
  EXCEEDED_100,
}

data class CategorySpendSlice(
  val categoryId: Long?,
  val categoryName: String,
  val colorHex: Long,
  val amount: BigDecimal,
  val percentOfTotal: Int,
  val transactionCount: Int,
)

data class DailySpendPoint(
  val dayOfMonth: Int,
  val expense: BigDecimal,
  val income: BigDecimal,
)

data class BudgetProgress(
  val budget: Budget,
  val category: Category,
  val spent: BigDecimal,
  val remaining: BigDecimal,
  val percentUsed: Int,
  val alertLevel: BudgetAlertLevel,
)

data class DashboardInsightsSnapshot(
  val yearMonth: YearMonth = YearMonth.now(ZoneId.of("Africa/Addis_Ababa")),
  val summary: PeriodLedgerSummary = PeriodLedgerSummary(),
  val prevMonthExpense: BigDecimal = Money.ZERO,
  val expenseDeltaPercent: Int? = null,
  val savingsRatePercent: Int? = null,
  val categorySlices: List<CategorySpendSlice> = emptyList(),
  val topMerchants: List<Pair<String, BigDecimal>> = emptyList(),
  val dailyTrend: List<DailySpendPoint> = emptyList(),
  val budgetProgressList: List<BudgetProgress> = emptyList(),
  val totalBudgeted: BigDecimal = Money.ZERO,
  val totalBudgetSpent: BigDecimal = Money.ZERO,
  val activeAlertCount: Int = 0,
  val uncategorizedExpenseTotal: BigDecimal = Money.ZERO,
)

object DashboardAnalytics {

  private val addisZone: ZoneId = ZoneId.of("Africa/Addis_Ababa")
  private val HUNDRED = BigDecimal(100)
  private val EIGHTY = BigDecimal(80)

  fun currentYearMonth(): YearMonth = YearMonth.now(addisZone)

  fun evaluateBudgetLevel(spent: BigDecimal, monthlyLimit: BigDecimal): BudgetAlertLevel {
    if (monthlyLimit <= BigDecimal.ZERO) return BudgetAlertLevel.NORMAL
    return when {
      spent >= monthlyLimit -> BudgetAlertLevel.EXCEEDED_100
      spent.multiply(HUNDRED) >= monthlyLimit.multiply(EIGHTY) -> BudgetAlertLevel.WARNING_80
      else -> BudgetAlertLevel.NORMAL
    }
  }

  fun computePercentUsed(spent: BigDecimal, limit: BigDecimal): Int {
    if (limit <= BigDecimal.ZERO || spent <= BigDecimal.ZERO) return 0
    return spent
      .multiply(HUNDRED)
      .divide(limit, 0, RoundingMode.HALF_UP)
      .toInt()
      .coerceAtLeast(0)
  }

  fun computeCategoryExpensesForMonth(
    transactions: List<Transaction>,
    yearMonth: YearMonth,
  ): Map<Long?, BigDecimal> {
    val sums = linkedMapOf<Long?, BigDecimal>()
    for (tx in transactions) {
      if (tx.isExcludedFromTotals || tx.type == TransactionType.OWN_ACCOUNT_TRANSFER) continue
      if (LedgerCalculator.yearMonthOf(tx.timestamp) != yearMonth) continue
      if (tx.type != TransactionType.EXPENSE && tx.type != TransactionType.TRANSFER_OUT) continue

      val prev = sums[tx.categoryId] ?: Money.ZERO
      sums[tx.categoryId] = Money.normalizeScale(prev + tx.totalDebited)
    }
    return sums
  }

  fun buildDashboardInsights(
    yearMonth: YearMonth,
    allTransactions: List<Transaction>,
    categories: List<Category>,
    budgetsForMonth: List<Budget>,
  ): DashboardInsightsSnapshot {
    val summary = LedgerCalculator.computePeriodSummary(allTransactions, yearMonth)
    val prevMonth = yearMonth.minusMonths(1)
    val prevSummary = LedgerCalculator.computePeriodSummary(allTransactions, prevMonth)

    val expenseDeltaPercent =
      if (prevSummary.totalExpense > BigDecimal.ZERO) {
        val diff = summary.totalExpense - prevSummary.totalExpense
        diff
          .multiply(HUNDRED)
          .divide(prevSummary.totalExpense, 0, RoundingMode.HALF_UP)
          .toInt()
      } else {
        null
      }

    val savingsRatePercent =
      if (summary.totalIncome > BigDecimal.ZERO) {
        summary.netCashflow
          .multiply(HUNDRED)
          .divide(summary.totalIncome, 0, RoundingMode.HALF_UP)
          .toInt()
      } else {
        null
      }

    val categoriesById = categories.associateBy { it.id }
    val monthTxs =
      allTransactions.filter {
        !it.isExcludedFromTotals &&
          it.type != TransactionType.OWN_ACCOUNT_TRANSFER &&
          LedgerCalculator.yearMonthOf(it.timestamp) == yearMonth
      }

    val monthExpenses =
      monthTxs.filter { it.type == TransactionType.EXPENSE || it.type == TransactionType.TRANSFER_OUT }

    // Category spend breakdown
    val byCat = linkedMapOf<Long?, Pair<BigDecimal, Int>>()
    var uncategorizedTotal = Money.ZERO
    for (tx in monthExpenses) {
      val (curAmt, curCount) = byCat[tx.categoryId] ?: (Money.ZERO to 0)
      byCat[tx.categoryId] = Money.normalizeScale(curAmt + tx.totalDebited) to (curCount + 1)
      if (tx.categoryId == null) {
        uncategorizedTotal = Money.normalizeScale(uncategorizedTotal + tx.totalDebited)
      }
    }

    val totalExp = summary.totalExpense
    val categorySlices =
      byCat.entries
        .map { (catId, pair) ->
          val cat = catId?.let { categoriesById[it] }
          val pct =
            if (totalExp > BigDecimal.ZERO) {
              pair.first.multiply(HUNDRED).divide(totalExp, 0, RoundingMode.HALF_UP).toInt()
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

    // Top merchants / billers / counterparties
    val merchantTotals = linkedMapOf<String, BigDecimal>()
    for (tx in monthExpenses) {
      val label =
        tx.counterpartyName?.takeIf { it.isNotBlank() }
          ?: tx.billerName?.takeIf { it.isNotBlank() }
          ?: tx.packageName?.takeIf { it.isNotBlank() }
          ?: "${tx.rawSender} Debit"
      val prev = merchantTotals[label] ?: Money.ZERO
      merchantTotals[label] = Money.normalizeScale(prev + tx.totalDebited)
    }
    val topMerchants =
      merchantTotals.entries
        .sortedByDescending { it.value }
        .take(5)
        .map { it.key to it.value }

    // Daily trend across the month (1..daysInMonth)
    val daysInMonth = yearMonth.lengthOfMonth()
    val dailyExpenses = Array(daysInMonth + 1) { Money.ZERO }
    val dailyIncome = Array(daysInMonth + 1) { Money.ZERO }
    for (tx in monthTxs) {
      val day = Instant.ofEpochMilli(tx.timestamp).atZone(addisZone).dayOfMonth
      if (day in 1..daysInMonth) {
        if (tx.type == TransactionType.INCOME || tx.type == TransactionType.TRANSFER_IN) {
          dailyIncome[day] = Money.normalizeScale(dailyIncome[day] + tx.amount)
        } else if (tx.type == TransactionType.EXPENSE || tx.type == TransactionType.TRANSFER_OUT) {
          dailyExpenses[day] = Money.normalizeScale(dailyExpenses[day] + tx.totalDebited)
        }
      }
    }
    val dailyTrend =
      (1..daysInMonth).map { day ->
        DailySpendPoint(dayOfMonth = day, expense = dailyExpenses[day], income = dailyIncome[day])
      }

    // Monthly Budgets & 80%/100% progress
    val expenseSumsByCategoryId = byCat.mapValues { it.value.first }
    val budgetProgressList =
      budgetsForMonth
        .mapNotNull { budget ->
          val category = categoriesById[budget.categoryId] ?: return@mapNotNull null
          val spent = Money.normalizeScale(expenseSumsByCategoryId[budget.categoryId] ?: Money.ZERO)
          val remaining = Money.normalizeScale(budget.monthlyLimit - spent)
          val percentUsed = computePercentUsed(spent, budget.monthlyLimit)
          val level = evaluateBudgetLevel(spent, budget.monthlyLimit)
          BudgetProgress(
            budget = budget,
            category = category,
            spent = spent,
            remaining = remaining,
            percentUsed = percentUsed,
            alertLevel = level,
          )
        }
        .sortedWith(
          compareByDescending<BudgetProgress> { it.alertLevel.ordinal }
            .thenByDescending { it.percentUsed }
        )

    val totalBudgeted =
      Money.normalizeScale(
        budgetProgressList.fold(Money.ZERO) { acc, item -> acc + item.budget.monthlyLimit }
      )
    val totalBudgetSpent =
      Money.normalizeScale(budgetProgressList.fold(Money.ZERO) { acc, item -> acc + item.spent })
    val activeAlertCount = budgetProgressList.count { it.alertLevel != BudgetAlertLevel.NORMAL }

    return DashboardInsightsSnapshot(
      yearMonth = yearMonth,
      summary = summary,
      prevMonthExpense = prevSummary.totalExpense,
      expenseDeltaPercent = expenseDeltaPercent,
      savingsRatePercent = savingsRatePercent,
      categorySlices = categorySlices,
      topMerchants = topMerchants,
      dailyTrend = dailyTrend,
      budgetProgressList = budgetProgressList,
      totalBudgeted = totalBudgeted,
      totalBudgetSpent = totalBudgetSpent,
      activeAlertCount = activeAlertCount,
      uncategorizedExpenseTotal = uncategorizedTotal,
    )
  }
}
