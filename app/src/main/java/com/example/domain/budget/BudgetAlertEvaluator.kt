package com.example.domain.budget

import com.example.data.local.preferences.UserPreferencesRepository
import com.example.data.notifications.BudgetNotifier
import com.example.domain.ledger.BudgetAlertLevel
import com.example.domain.ledger.DashboardAnalytics
import com.example.domain.ledger.LedgerCalculator
import com.example.domain.model.Money
import com.example.domain.repository.BudgetRepository
import com.example.domain.repository.CategoryRepository
import com.example.domain.repository.TransactionRepository
import java.math.BigDecimal
import java.time.YearMonth
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first

data class BudgetAlertEvent(
  val budgetId: Long,
  val categoryId: Long,
  val categoryName: String,
  val yearMonth: YearMonth,
  val spent: BigDecimal,
  val limit: BigDecimal,
  val percentUsed: Int,
  val level: BudgetAlertLevel,
) {
  fun toBannerMessage(): String =
    when (level) {
      BudgetAlertLevel.EXCEEDED_100 ->
        "100% Budget Alert ($categoryName): Spent ${Money.formatEtb(spent)} of ${Money.formatEtb(limit)} ($percentUsed%)."
      BudgetAlertLevel.WARNING_80 ->
        "80% Budget Alert ($categoryName): Spent ${Money.formatEtb(spent)} of ${Money.formatEtb(limit)} ($percentUsed%)."
      BudgetAlertLevel.NORMAL -> ""
    }
}

@Singleton
class BudgetAlertEvaluator @Inject constructor(
  private val budgetRepository: BudgetRepository,
  private val categoryRepository: CategoryRepository,
  private val transactionRepository: TransactionRepository,
  private val notifier: BudgetNotifier,
  private val preferencesRepository: UserPreferencesRepository?,
) {
  constructor(
    budgetRepository: BudgetRepository,
    categoryRepository: CategoryRepository,
    transactionRepository: TransactionRepository,
    notifier: BudgetNotifier,
  ) : this(budgetRepository, categoryRepository, transactionRepository, notifier, null)

  suspend fun evaluateForTimestamp(timestampMillis: Long): List<BudgetAlertEvent> =
    evaluateForMonth(LedgerCalculator.yearMonthOf(timestampMillis))

  suspend fun evaluateForMonth(yearMonth: YearMonth): List<BudgetAlertEvent> {
    val budgets = budgetRepository.getBudgetsForMonth(yearMonth.toString())
    if (budgets.isEmpty()) return emptyList()

    val notifSettings = preferencesRepository?.notificationSettings?.first()
    val alert80Enabled = notifSettings?.budgetAlert80Enabled ?: true
    val alert100Enabled = notifSettings?.budgetAlert100Enabled ?: true

    val categoriesById = categoryRepository.observeCategories().first().associateBy { it.id }
    val transactions = transactionRepository.observeAllTransactions().first()
    val categoryTotals = DashboardAnalytics.computeCategoryExpensesForMonth(transactions, yearMonth)

    val triggeredEvents = mutableListOf<BudgetAlertEvent>()

    for (budget in budgets) {
      val spent = categoryTotals[budget.categoryId] ?: Money.ZERO
      val level = DashboardAnalytics.evaluateBudgetLevel(spent, budget.monthlyLimit)
      val percentUsed = DashboardAnalytics.computePercentUsed(spent, budget.monthlyLimit)
      val categoryName = categoriesById[budget.categoryId]?.name ?: "Category #${budget.categoryId}"

      when (level) {
        BudgetAlertLevel.EXCEEDED_100 -> {
          if (alert100Enabled && !budget.alert100Triggered) {
            budgetRepository.updateAlertFlags(
              budgetId = budget.id,
              alert80Triggered = true,
              alert100Triggered = true,
            )
            notifier.notifyThresholdCrossed(
              budgetId = budget.id,
              categoryName = categoryName,
              yearMonth = yearMonth,
              spent = spent,
              limit = budget.monthlyLimit,
              percentUsed = percentUsed,
              level = BudgetAlertLevel.EXCEEDED_100,
            )
            triggeredEvents +=
              BudgetAlertEvent(
                budgetId = budget.id,
                categoryId = budget.categoryId,
                categoryName = categoryName,
                yearMonth = yearMonth,
                spent = spent,
                limit = budget.monthlyLimit,
                percentUsed = percentUsed,
                level = BudgetAlertLevel.EXCEEDED_100,
              )
          }
        }

        BudgetAlertLevel.WARNING_80 -> {
          if (alert80Enabled && !budget.alert80Triggered) {
            budgetRepository.updateAlertFlags(
              budgetId = budget.id,
              alert80Triggered = true,
              alert100Triggered = false,
            )
            notifier.notifyThresholdCrossed(
              budgetId = budget.id,
              categoryName = categoryName,
              yearMonth = yearMonth,
              spent = spent,
              limit = budget.monthlyLimit,
              percentUsed = percentUsed,
              level = BudgetAlertLevel.WARNING_80,
            )
            triggeredEvents +=
              BudgetAlertEvent(
                budgetId = budget.id,
                categoryId = budget.categoryId,
                categoryName = categoryName,
                yearMonth = yearMonth,
                spent = spent,
                limit = budget.monthlyLimit,
                percentUsed = percentUsed,
                level = BudgetAlertLevel.WARNING_80,
              )
          }
        }

        BudgetAlertLevel.NORMAL -> Unit
      }
    }

    return triggeredEvents
  }
}
