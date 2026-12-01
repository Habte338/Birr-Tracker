package com.example.domain.ledger

import com.example.domain.model.Account
import com.example.domain.model.EqubFrequency
import com.example.domain.model.EqubGroup
import com.example.domain.model.Money
import com.example.domain.model.RecurringFrequency
import com.example.domain.model.RecurringRule
import com.example.domain.model.Transaction
import com.example.domain.model.TransactionType
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.ChronoUnit

data class FeesBreakdown(
  val serviceFees: BigDecimal = Money.ZERO,
  val vatFees: BigDecimal = Money.ZERO,
  val disasterAndOtherFees: BigDecimal = Money.ZERO,
  val totalFees: BigDecimal = Money.ZERO,
  val transactionsWithFeesCount: Int = 0,
  val periodLabel: String = "",
)

data class MonthOverMonthSummary(
  val currentSpend: BigDecimal,
  val previousSpend: BigDecimal,
  val spendDelta: BigDecimal,
  val spendDeltaPercent: Int?,
  val currentIncome: BigDecimal,
  val previousIncome: BigDecimal,
  val plainLanguageHeadline: String,
)

data class CashFlowForecast(
  val currentLiquidBalance: BigDecimal,
  val upcomingRecurring30d: BigDecimal,
  val upcomingEqub30d: BigDecimal,
  val avgDailySpend30d: BigDecimal,
  val projectedBalanceAfterBills: BigDecimal,
  val estimatedRunwayDays: Int?,
  val summaryLine: String,
)

data class TopCounterparty(
  val name: String,
  val totalAmount: BigDecimal,
  val transactionCount: Int,
)

enum class ObligationKind {
  RECURRING_BILL,
  EQUB_CONTRIBUTION,
}

data class UpcomingObligation(
  val id: Long,
  val kind: ObligationKind,
  val title: String,
  val amountEtb: BigDecimal,
  val dueMillis: Long,
  val isOverdue: Boolean,
  val isDueSoon: Boolean,
)

object EqubAndRecurringCalculator {
  private val addisZone: ZoneId = ZoneId.of("Africa/Addis_Ababa")

  fun nextRecurringDueMillis(
    currentDueMillis: Long,
    frequency: RecurringFrequency,
    customIntervalDays: Int = 30,
  ): Long {
    val zdt = Instant.ofEpochMilli(currentDueMillis).atZone(addisZone)
    val next =
      when (frequency) {
        RecurringFrequency.WEEKLY -> zdt.plusWeeks(1)
        RecurringFrequency.MONTHLY -> zdt.plusMonths(1)
        RecurringFrequency.YEARLY -> zdt.plusYears(1)
        RecurringFrequency.CUSTOM_DAYS -> zdt.plusDays(customIntervalDays.coerceAtLeast(1).toLong())
      }
    return next.toInstant().toEpochMilli()
  }

  fun nextEqubDueMillis(
    currentDueMillis: Long,
    frequency: EqubFrequency,
  ): Long {
    val zdt = Instant.ofEpochMilli(currentDueMillis).atZone(addisZone)
    val next =
      when (frequency) {
        EqubFrequency.WEEKLY -> zdt.plusWeeks(1)
        EqubFrequency.BIWEEKLY -> zdt.plusWeeks(2)
        EqubFrequency.MONTHLY -> zdt.plusMonths(1)
      }
    return next.toInstant().toEpochMilli()
  }

  fun computeUpcomingObligations(
    recurringRules: List<RecurringRule>,
    equbGroups: List<EqubGroup>,
    nowMillis: Long = System.currentTimeMillis(),
    horizonDays: Long = 30L,
    defaultUsdRate: BigDecimal = Money.DEFAULT_USD_RATE_ETB,
  ): List<UpcomingObligation> {
    val horizonMillis = nowMillis + horizonDays * 24L * 60L * 60L * 1000L
    val soonWindowMs = 3L * 24L * 60L * 60L * 1000L
    val items = mutableListOf<UpcomingObligation>()

    for (rule in recurringRules) {
      if (!rule.isEnabled) continue
      if (rule.type == TransactionType.INCOME || rule.type == TransactionType.TRANSFER_IN) continue
      if (rule.nextDueMillis <= horizonMillis) {
        items.add(
          UpcomingObligation(
            id = rule.id,
            kind = ObligationKind.RECURRING_BILL,
            title = rule.title,
            amountEtb = Money.toEtbEquivalent(rule.amount, rule.currency, defaultUsdRateToEtb = defaultUsdRate),
            dueMillis = rule.nextDueMillis,
            isOverdue = rule.nextDueMillis < nowMillis,
            isDueSoon = rule.nextDueMillis <= nowMillis + rule.reminderDaysBefore.coerceAtLeast(1) * 24L * 60L * 60L * 1000L,
          )
        )
      }
    }

    for (equb in equbGroups) {
      if (equb.isArchived) continue
      if (equb.nextDueMillis <= horizonMillis) {
        items.add(
          UpcomingObligation(
            id = equb.id,
            kind = ObligationKind.EQUB_CONTRIBUTION,
            title = "${equb.name} (Equb)",
            amountEtb = Money.toEtbEquivalent(equb.contributionAmount, equb.currency, defaultUsdRateToEtb = defaultUsdRate),
            dueMillis = equb.nextDueMillis,
            isOverdue = equb.nextDueMillis < nowMillis,
            isDueSoon = equb.nextDueMillis <= nowMillis + soonWindowMs,
          )
        )
      }
    }

    return items.sortedBy { it.dueMillis }
  }

  fun upcomingBudgetCommitmentForMonth(
    recurringRules: List<RecurringRule>,
    equbGroups: List<EqubGroup>,
    yearMonth: YearMonth,
    defaultUsdRate: BigDecimal = Money.DEFAULT_USD_RATE_ETB,
  ): BigDecimal {
    var total = Money.ZERO
    for (rule in recurringRules) {
      if (!rule.isEnabled) continue
      if (rule.type != TransactionType.EXPENSE && rule.type != TransactionType.TRANSFER_OUT) continue
      val dueMonth = YearMonth.from(Instant.ofEpochMilli(rule.nextDueMillis).atZone(addisZone))
      if (dueMonth == yearMonth) {
        total = Money.normalizeScale(total + Money.toEtbEquivalent(rule.amount, rule.currency, defaultUsdRateToEtb = defaultUsdRate))
      }
    }
    for (equb in equbGroups) {
      if (equb.isArchived) continue
      val dueMonth = YearMonth.from(Instant.ofEpochMilli(equb.nextDueMillis).atZone(addisZone))
      if (dueMonth == yearMonth) {
        total = Money.normalizeScale(total + Money.toEtbEquivalent(equb.contributionAmount, equb.currency, defaultUsdRateToEtb = defaultUsdRate))
      }
    }
    return total
  }
}

object FeesAndForecastCalculator {
  private val addisZone: ZoneId = ZoneId.of("Africa/Addis_Ababa")
  private val HUNDRED = BigDecimal(100)

  fun computeFeesForMonth(
    transactions: List<Transaction>,
    yearMonth: YearMonth,
    defaultUsdRate: BigDecimal = Money.DEFAULT_USD_RATE_ETB,
  ): FeesBreakdown =
    computeFees(
      transactions =
        transactions.filter { !it.isExcludedFromTotals && LedgerCalculator.yearMonthOf(it.timestamp) == yearMonth },
      periodLabel = yearMonth.toString(),
      defaultUsdRate = defaultUsdRate,
    )

  fun computeFeesForYear(
    transactions: List<Transaction>,
    year: Int,
    defaultUsdRate: BigDecimal = Money.DEFAULT_USD_RATE_ETB,
  ): FeesBreakdown =
    computeFees(
      transactions =
        transactions.filter {
          !it.isExcludedFromTotals &&
            Instant.ofEpochMilli(it.timestamp).atZone(addisZone).year == year
        },
      periodLabel = year.toString(),
      defaultUsdRate = defaultUsdRate,
    )

  private fun computeFees(
    transactions: List<Transaction>,
    periodLabel: String,
    defaultUsdRate: BigDecimal,
  ): FeesBreakdown {
    var service = Money.ZERO
    var vat = Money.ZERO
    var other = Money.ZERO
    var count = 0
    for (tx in transactions) {
      val s = Money.toEtbEquivalent(tx.fee, tx.currency, tx.exchangeRateToEtb, defaultUsdRate)
      val v = Money.toEtbEquivalent(tx.vatOnFee, tx.currency, tx.exchangeRateToEtb, defaultUsdRate)
      val o = Money.toEtbEquivalent(tx.otherCharges, tx.currency, tx.exchangeRateToEtb, defaultUsdRate)
      val rowTotal = s + v + o
      if (rowTotal > BigDecimal.ZERO) {
        service = Money.normalizeScale(service + s)
        vat = Money.normalizeScale(vat + v)
        other = Money.normalizeScale(other + o)
        count++
      }
    }
    val total = Money.normalizeScale(service + vat + other)
    return FeesBreakdown(
      serviceFees = service,
      vatFees = vat,
      disasterAndOtherFees = other,
      totalFees = total,
      transactionsWithFeesCount = count,
      periodLabel = periodLabel,
    )
  }

  fun computeMonthOverMonth(
    transactions: List<Transaction>,
    yearMonth: YearMonth,
    defaultUsdRate: BigDecimal = Money.DEFAULT_USD_RATE_ETB,
  ): MonthOverMonthSummary {
    val prevMonth = yearMonth.minusMonths(1)
    var curExp = Money.ZERO
    var prevExp = Money.ZERO
    var curInc = Money.ZERO
    var prevInc = Money.ZERO

    for (tx in transactions) {
      if (tx.isExcludedFromTotals || tx.type == TransactionType.OWN_ACCOUNT_TRANSFER) continue
      val ym = LedgerCalculator.yearMonthOf(tx.timestamp)
      val etb = tx.etbEquivalentTotal(defaultUsdRate)
      when (ym) {
        yearMonth -> {
          if (tx.type == TransactionType.INCOME || tx.type == TransactionType.TRANSFER_IN) {
            curInc = Money.normalizeScale(curInc + etb)
          } else {
            curExp = Money.normalizeScale(curExp + etb)
          }
        }
        prevMonth -> {
          if (tx.type == TransactionType.INCOME || tx.type == TransactionType.TRANSFER_IN) {
            prevInc = Money.normalizeScale(prevInc + etb)
          } else {
            prevExp = Money.normalizeScale(prevExp + etb)
          }
        }
      }
    }

    val delta = Money.normalizeScale(curExp - prevExp)
    val deltaPct =
      if (prevExp > BigDecimal.ZERO) {
        delta.multiply(HUNDRED).divide(prevExp, 0, RoundingMode.HALF_UP).toInt()
      } else null

    val headline =
      when {
        prevExp <= BigDecimal.ZERO && curExp <= BigDecimal.ZERO ->
          "No expenses recorded across this month or last month yet."
        prevExp <= BigDecimal.ZERO ->
          "You spent ${Money.formatEtb(curExp)} so far this month."
        delta > BigDecimal.ZERO ->
          "Spending is up ${deltaPct ?: 0}% (${Money.formatEtb(delta)}) compared to last month."
        delta < BigDecimal.ZERO ->
          "Spending is down ${kotlin.math.abs(deltaPct ?: 0)}% (${Money.formatEtb(delta.abs())}) compared to last month."
        else ->
          "Spending matches last month's pace (${Money.formatEtb(curExp)})."
      }

    return MonthOverMonthSummary(
      currentSpend = curExp,
      previousSpend = prevExp,
      spendDelta = delta,
      spendDeltaPercent = deltaPct,
      currentIncome = curInc,
      previousIncome = prevInc,
      plainLanguageHeadline = headline,
    )
  }

  fun computeCashFlowForecast(
    accounts: List<Account>,
    transactions: List<Transaction>,
    recurringRules: List<RecurringRule>,
    equbGroups: List<EqubGroup>,
    nowMillis: Long = System.currentTimeMillis(),
    defaultUsdRate: BigDecimal = Money.DEFAULT_USD_RATE_ETB,
  ): CashFlowForecast {
    val liquidBalance =
      Money.normalizeScale(
        accounts
          .filter { !it.isArchived }
          .mapNotNull { account ->
            account.currentBalance?.let { bal ->
              Money.toEtbEquivalent(bal, account.currency, defaultUsdRateToEtb = defaultUsdRate)
            }
          }
          .fold(Money.ZERO) { acc, item -> acc + item }
      )

    val obligations =
      EqubAndRecurringCalculator.computeUpcomingObligations(
        recurringRules = recurringRules,
        equbGroups = equbGroups,
        nowMillis = nowMillis,
        horizonDays = 30L,
        defaultUsdRate = defaultUsdRate,
      )
    val upcomingRecurring =
      Money.normalizeScale(
        obligations
          .filter { it.kind == ObligationKind.RECURRING_BILL }
          .fold(Money.ZERO) { acc, item -> acc + item.amountEtb }
      )
    val upcomingEqub =
      Money.normalizeScale(
        obligations
          .filter { it.kind == ObligationKind.EQUB_CONTRIBUTION }
          .fold(Money.ZERO) { acc, item -> acc + item.amountEtb }
      )

    val thirtyDaysAgo = Instant.ofEpochMilli(nowMillis).minus(30, ChronoUnit.DAYS).toEpochMilli()
    val spendLast30d =
      transactions
        .filter {
          !it.isExcludedFromTotals &&
            it.timestamp in thirtyDaysAgo..nowMillis &&
            (it.type == TransactionType.EXPENSE || it.type == TransactionType.TRANSFER_OUT)
        }
        .fold(Money.ZERO) { acc, tx -> Money.normalizeScale(acc + tx.etbEquivalentTotal(defaultUsdRate)) }

    val avgDailySpend =
      if (spendLast30d > BigDecimal.ZERO) {
        spendLast30d.divide(BigDecimal(30), 2, RoundingMode.HALF_UP)
      } else Money.ZERO

    val projectedAfterBills = Money.normalizeScale(liquidBalance - upcomingRecurring - upcomingEqub)
    val runwayDays =
      if (avgDailySpend > BigDecimal.ZERO && projectedAfterBills > BigDecimal.ZERO) {
        projectedAfterBills.divide(avgDailySpend, 0, RoundingMode.DOWN).toInt()
      } else if (projectedAfterBills <= BigDecimal.ZERO && (upcomingRecurring + upcomingEqub) > BigDecimal.ZERO) {
        0
      } else {
        null
      }

    val summaryLine =
      when {
        liquidBalance <= BigDecimal.ZERO && (upcomingRecurring + upcomingEqub) <= BigDecimal.ZERO ->
          "Add account balances or recurring bills to preview your 30-day cash outlook."
        projectedAfterBills < BigDecimal.ZERO ->
          "Upcoming bills & Equb exceed current balances by ${Money.formatEtb(projectedAfterBills.abs())}."
        runwayDays != null ->
          "After ${Money.formatEtb(upcomingRecurring + upcomingEqub)} in upcoming bills/Equb, ${Money.formatEtb(projectedAfterBills)} remains (~$runwayDays days at current pace)."
        else ->
          "After upcoming obligations, projected balance is ${Money.formatEtb(projectedAfterBills)}."
      }

    return CashFlowForecast(
      currentLiquidBalance = liquidBalance,
      upcomingRecurring30d = upcomingRecurring,
      upcomingEqub30d = upcomingEqub,
      avgDailySpend30d = avgDailySpend,
      projectedBalanceAfterBills = projectedAfterBills,
      estimatedRunwayDays = runwayDays,
      summaryLine = summaryLine,
    )
  }

  fun computeTopCounterparties(
    transactions: List<Transaction>,
    limit: Int = 8,
    defaultUsdRate: BigDecimal = Money.DEFAULT_USD_RATE_ETB,
  ): List<TopCounterparty> {
    val totals = linkedMapOf<String, Pair<BigDecimal, Int>>()
    for (tx in transactions) {
      if (tx.isExcludedFromTotals || tx.type == TransactionType.OWN_ACCOUNT_TRANSFER) continue
      if (tx.type != TransactionType.EXPENSE && tx.type != TransactionType.TRANSFER_OUT) continue
      val label =
        tx.counterpartyName?.takeIf { it.isNotBlank() }
          ?: tx.billerName?.takeIf { it.isNotBlank() }
          ?: tx.packageName?.takeIf { it.isNotBlank() }
          ?: continue
      val (curAmt, curCnt) = totals[label] ?: (Money.ZERO to 0)
      totals[label] = Money.normalizeScale(curAmt + tx.etbEquivalentTotal(defaultUsdRate)) to (curCnt + 1)
    }
    return totals.entries
      .map { TopCounterparty(it.key, it.value.first, it.value.second) }
      .sortedByDescending { it.totalAmount }
      .take(limit)
  }
}
