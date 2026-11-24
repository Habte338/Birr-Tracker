package com.example.domain.ledger

import com.example.domain.model.Account
import com.example.domain.model.Money
import com.example.domain.model.SenderType
import com.example.domain.model.Transaction
import com.example.domain.model.TransactionType
import java.math.BigDecimal
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId

data class PeriodLedgerSummary(
  val totalIncome: BigDecimal = Money.ZERO,
  val totalExpense: BigDecimal = Money.ZERO,
  val totalFees: BigDecimal = Money.ZERO,
  val netCashflow: BigDecimal = Money.ZERO,
  val excludedTransferTotal: BigDecimal = Money.ZERO,
  val includedCount: Int = 0,
  val needsReviewCount: Int = 0,
)

data class BalanceDiscrepancyDetail(
  val transactionId: Long,
  val expectedBalance: BigDecimal,
  val actualBalance: BigDecimal,
  val delta: BigDecimal,
)

data class BalanceChainAudit(
  val accountId: Long,
  val checkedTransactions: Int,
  val discrepancies: List<BalanceDiscrepancyDetail>,
  val latestBalance: BigDecimal?,
  val latestTimestamp: Long?,
) {
  val hasDiscrepancy: Boolean
    get() = discrepancies.isNotEmpty()
}

object LedgerCalculator {

  private val addisZone: ZoneId = ZoneId.of("Africa/Addis_Ababa")

  fun yearMonthOf(timestampMillis: Long): YearMonth =
    Instant.ofEpochMilli(timestampMillis).atZone(addisZone).let { YearMonth.from(it) }

  fun availableMonths(transactions: List<Transaction>): List<YearMonth> =
    transactions.map { yearMonthOf(it.timestamp) }.distinct().sortedDescending()

  fun computePeriodSummary(
    transactions: List<Transaction>,
    selectedMonth: YearMonth? = null,
  ): PeriodLedgerSummary {
    val scoped =
      if (selectedMonth == null) {
        transactions
      } else {
        transactions.filter { yearMonthOf(it.timestamp) == selectedMonth }
      }

    var income = Money.ZERO
    var expense = Money.ZERO
    var fees = Money.ZERO
    var excludedTransfers = Money.ZERO
    var included = 0
    var needsReview = 0

    for (tx in scoped) {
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
        TransactionType.TRANSFER_IN -> income += tx.amount
        TransactionType.EXPENSE,
        TransactionType.TRANSFER_OUT -> expense += tx.totalDebited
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

  fun verifyAccountBalanceChain(
    account: Account,
    accountTransactions: List<Transaction>,
  ): BalanceChainAudit {
    val chronological =
      accountTransactions
        .filter { it.balanceAfter != null }
        .sortedWith(compareBy({ it.timestamp }, { it.id }))

    val discrepancies = mutableListOf<BalanceDiscrepancyDetail>()
    var previousBalance: BigDecimal? = null

    for (tx in chronological) {
      val currentBalance = tx.balanceAfter ?: continue
      if (previousBalance != null) {
        val expected =
          when (tx.type) {
            TransactionType.INCOME,
            TransactionType.TRANSFER_IN -> previousBalance + tx.amount
            TransactionType.EXPENSE,
            TransactionType.TRANSFER_OUT -> previousBalance - tx.totalDebited
            TransactionType.OWN_ACCOUNT_TRANSFER -> {
              val isIncomingOwn =
                (tx.senderTypeIsIncomingBoa(account.senderType, currentBalance, previousBalance))
              if (isIncomingOwn) previousBalance + tx.amount else previousBalance - tx.totalDebited
            }
          }
        if (!Money.approximatelyEqual(expected, currentBalance)) {
          discrepancies +=
            BalanceDiscrepancyDetail(
              transactionId = tx.id,
              expectedBalance = Money.normalizeScale(expected),
              actualBalance = Money.normalizeScale(currentBalance),
              delta = Money.normalizeScale(currentBalance - expected),
            )
        }
      }
      previousBalance = currentBalance
    }

    val latest = chronological.lastOrNull()
    return BalanceChainAudit(
      accountId = account.id,
      checkedTransactions = chronological.size,
      discrepancies = discrepancies,
      latestBalance = latest?.balanceAfter ?: account.currentBalance,
      latestTimestamp = latest?.timestamp ?: account.lastBalanceUpdatedAt,
    )
  }

  private fun Transaction.senderTypeIsIncomingBoa(
    senderType: SenderType,
    currentBalance: BigDecimal,
    previousBalance: BigDecimal,
  ): Boolean {
    if (senderType == SenderType.BOA && counterpartyName?.contains("Tele Birr", ignoreCase = true) == true) {
      return true
    }
    val creditDiff = ((previousBalance + amount) - currentBalance).abs()
    val debitDiff = ((previousBalance - totalDebited) - currentBalance).abs()
    return creditDiff <= debitDiff
  }
}
