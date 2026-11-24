package com.example.domain.notifications

import com.example.domain.model.Category
import com.example.domain.model.Money
import com.example.domain.model.Transaction
import com.example.domain.model.TransactionType
import java.math.BigDecimal
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale

enum class SummaryPeriod(val storageKey: String, val label: String) {
  DAILY("daily", "Daily"),
  WEEKLY("weekly", "Weekly"),
  MONTHLY("monthly", "Monthly"),
}

data class PeriodSummaryReport(
  val period: SummaryPeriod,
  val periodLabel: String,
  val transactionCount: Int,
  val totalIncome: BigDecimal,
  val totalExpense: BigDecimal,
  val netCashflow: BigDecimal,
  val topExpenseCategoryName: String?,
  val topExpenseCategoryAmount: BigDecimal,
  val breakdownSummary: String = "",
) {
  fun toNotificationTitle(): String =
    when (period) {
      SummaryPeriod.DAILY -> "Daily Summary · $periodLabel"
      SummaryPeriod.WEEKLY -> "Weekly Summary · $periodLabel"
      SummaryPeriod.MONTHLY -> "Monthly Summary · $periodLabel"
    }

  fun toNotificationBody(): String {
    if (transactionCount == 0) {
      return "No counted ETB transactions recorded for $periodLabel."
    }
    val topPart =
      if (topExpenseCategoryName != null && topExpenseCategoryAmount > Money.ZERO) {
        " Top: $topExpenseCategoryName (${Money.formatEtb(topExpenseCategoryAmount)})."
      } else {
        ""
      }
    val breakdownPart = if (breakdownSummary.isNotBlank()) "\n$breakdownSummary" else ""
    return "$transactionCount tx · In +${Money.formatEtb(totalIncome)} · Out -${Money.formatEtb(totalExpense)} · Net ${Money.formatEtb(netCashflow, includeSign = true)}.$topPart$breakdownPart"
  }
}

object SummaryCalculator {

  private val addisZone: ZoneId = ZoneId.of("Africa/Addis_Ababa")
  private val shortDayFmt = DateTimeFormatter.ofPattern("EEE dd", Locale.US)

  fun compute(
    period: SummaryPeriod,
    transactions: List<Transaction>,
    categories: List<Category>,
    nowMillis: Long = System.currentTimeMillis(),
  ): PeriodSummaryReport {
    val today = Instant.ofEpochMilli(nowMillis).atZone(addisZone).toLocalDate()
    val (startInclusive, endExclusive, periodLabel) = resolveWindow(period, today)

    val categoriesById = categories.associateBy { it.id }
    val counted =
      transactions.filter { tx ->
        !tx.isExcludedFromTotals &&
          tx.type != TransactionType.OWN_ACCOUNT_TRANSFER &&
          tx.timestamp in startInclusive until endExclusive
      }

    var income = Money.ZERO
    var expense = Money.ZERO
    val categorySpend = linkedMapOf<Long, BigDecimal>()

    for (tx in counted) {
      when (tx.type) {
        TransactionType.INCOME,
        TransactionType.TRANSFER_IN -> {
          income += tx.amount
        }
        TransactionType.EXPENSE,
        TransactionType.TRANSFER_OUT -> {
          expense += tx.totalDebited
          val catId = tx.categoryId
          if (catId != null) {
            categorySpend[catId] = (categorySpend[catId] ?: Money.ZERO) + tx.totalDebited
          }
        }
        TransactionType.OWN_ACCOUNT_TRANSFER -> Unit
      }
    }

    val topCatEntry = categorySpend.maxByOrNull { it.value }
    val topCatName = topCatEntry?.key?.let { categoriesById[it]?.name }
    val topCatAmount = Money.normalizeScale(topCatEntry?.value ?: Money.ZERO)

    val breakdownSummary = buildPeriodBreakdownLine(period, counted, today)

    return PeriodSummaryReport(
      period = period,
      periodLabel = periodLabel,
      transactionCount = counted.size,
      totalIncome = Money.normalizeScale(income),
      totalExpense = Money.normalizeScale(expense),
      netCashflow = Money.normalizeScale(income - expense),
      topExpenseCategoryName = topCatName,
      topExpenseCategoryAmount = topCatAmount,
      breakdownSummary = breakdownSummary,
    )
  }

  private fun buildPeriodBreakdownLine(
    period: SummaryPeriod,
    counted: List<Transaction>,
    today: LocalDate,
  ): String {
    if (counted.isEmpty()) return ""
    return when (period) {
      SummaryPeriod.DAILY -> {
        val inCount = counted.count { it.type == TransactionType.INCOME || it.type == TransactionType.TRANSFER_IN }
        val outCount = counted.size - inCount
        "Day breakdown (${today.format(shortDayFmt)}): $inCount credit(s), $outCount debit(s)"
      }
      SummaryPeriod.WEEKLY -> {
        val byDay =
          counted
            .groupBy { Instant.ofEpochMilli(it.timestamp).atZone(addisZone).toLocalDate() }
            .toSortedMap()
        val parts =
          byDay.entries.map { (day, txs) ->
            val dayOut =
              txs
                .filter { it.type == TransactionType.EXPENSE || it.type == TransactionType.TRANSFER_OUT }
                .fold(Money.ZERO) { acc, t -> acc + t.totalDebited }
            val dayIn =
              txs
                .filter { it.type == TransactionType.INCOME || it.type == TransactionType.TRANSFER_IN }
                .fold(Money.ZERO) { acc, t -> acc + t.amount }
            val netPart =
              when {
                dayOut > Money.ZERO && dayIn > Money.ZERO -> "+${dayIn.toPlainString()}/-${dayOut.toPlainString()}"
                dayIn > Money.ZERO -> "+${dayIn.toPlainString()}"
                else -> "-${dayOut.toPlainString()}"
              }
            "${day.format(shortDayFmt)}: $netPart"
          }
        "By day: " + parts.joinToString(" · ")
      }
      SummaryPeriod.MONTHLY -> {
        val byWeek =
          counted
            .groupBy { tx ->
              val dom = Instant.ofEpochMilli(tx.timestamp).atZone(addisZone).toLocalDate().dayOfMonth
              ((dom - 1) / 7) + 1
            }
            .toSortedMap()
        val parts =
          byWeek.entries.map { (weekIdx, txs) ->
            val wkOut =
              txs
                .filter { it.type == TransactionType.EXPENSE || it.type == TransactionType.TRANSFER_OUT }
                .fold(Money.ZERO) { acc, t -> acc + t.totalDebited }
            "Wk$weekIdx -${Money.formatEtb(wkOut)}"
          }
        "By week: " + parts.joinToString(" · ")
      }
    }
  }

  private fun resolveWindow(period: SummaryPeriod, today: LocalDate): Triple<Long, Long, String> {
    return when (period) {
      SummaryPeriod.DAILY -> {
        val start = today.atStartOfDay(addisZone).toInstant().toEpochMilli()
        val end = today.plusDays(1).atStartOfDay(addisZone).toInstant().toEpochMilli()
        val label = today.format(DateTimeFormatter.ofPattern("EEE, dd MMM", Locale.US))
        Triple(start, end, label)
      }
      SummaryPeriod.WEEKLY -> {
        val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val start = monday.atStartOfDay(addisZone).toInstant().toEpochMilli()
        val end = today.plusDays(1).atStartOfDay(addisZone).toInstant().toEpochMilli()
        val fmt = DateTimeFormatter.ofPattern("dd MMM", Locale.US)
        Triple(start, end, "${monday.format(fmt)} – ${today.format(fmt)}")
      }
      SummaryPeriod.MONTHLY -> {
        val ym = YearMonth.from(today)
        val start = ym.atDay(1).atStartOfDay(addisZone).toInstant().toEpochMilli()
        val end = ym.plusMonths(1).atDay(1).atStartOfDay(addisZone).toInstant().toEpochMilli()
        val label = ym.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.US))
        Triple(start, end, label)
      }
    }
  }
}
