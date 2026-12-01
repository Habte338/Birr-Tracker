package com.example.domain.model

import java.math.BigDecimal

data class Account(
  val id: Long = 0L,
  val senderType: SenderType,
  val senderKey: String,
  val maskedNumber: String? = null,
  val accountKey: String,
  val displayName: String,
  val currentBalance: BigDecimal? = null,
  val lastBalanceUpdatedAt: Long? = null,
  val currency: String = Money.DEFAULT_CURRENCY,
  val hasBalanceDiscrepancy: Boolean = false,
  val isArchived: Boolean = false,
  val syncId: String = SyncIds.accountSyncId(accountKey),
  val clientUpdatedAtMillis: Long = System.currentTimeMillis(),
  val deletedAtMillis: Long? = null,
  val syncPending: Boolean = true,
)

data class Category(
  val id: Long = 0L,
  val name: String,
  val iconKey: String,
  val colorHex: Long,
  val isSystem: Boolean = false,
  val isInternalTransfer: Boolean = false,
  val isCustom: Boolean = false,
  val sortOrder: Int = 0,
  val syncId: String = SyncIds.categorySyncId(name),
  val clientUpdatedAtMillis: Long = System.currentTimeMillis(),
  val deletedAtMillis: Long? = null,
  val syncPending: Boolean = true,
)

data class CategoryRule(
  val id: Long = 0L,
  val pattern: String,
  val matchType: RuleMatchType,
  val categoryId: Long,
  val priority: Int = 100,
  val isUserLearned: Boolean = false,
  val isEnabled: Boolean = true,
  val syncId: String = SyncIds.ruleSyncId(matchType, pattern),
  val clientUpdatedAtMillis: Long = System.currentTimeMillis(),
  val deletedAtMillis: Long? = null,
  val syncPending: Boolean = true,
)

data class RawSmsRecord(
  val id: Long = 0L,
  val senderAddress: String,
  val body: String,
  val receivedAt: Long,
  val contentHash: String,
  val parseStatus: RawSmsParseStatus,
  val parseError: String? = null,
  val parsedTransactionId: Long? = null,
  val parserVersion: Int = 1,
  val confidenceLabel: String? = null,
)

data class Transaction(
  val id: Long = 0L,
  val accountId: Long,
  val categoryId: Long? = null,
  val amount: BigDecimal,
  val fee: BigDecimal = Money.ZERO,
  val vatOnFee: BigDecimal = Money.ZERO,
  val otherCharges: BigDecimal = Money.ZERO,
  val totalDebited: BigDecimal,
  val currency: String = Money.DEFAULT_CURRENCY,
  val type: TransactionType,
  val subtype: TransactionSubtype,
  val source: TransactionSource = TransactionSource.SMS,
  val balanceAfter: BigDecimal? = null,
  val counterpartyName: String? = null,
  val counterpartyAccount: String? = null,
  val accountMasked: String? = null,
  val referenceId: String? = null,
  val dedupeHash: String,
  val timestamp: Long,
  val receiptUrl: String? = null,
  val packageName: String? = null,
  val beneficiaryPhone: String? = null,
  val isForSomeoneElse: Boolean = false,
  val billerName: String? = null,
  val billReference: String? = null,
  val rawSender: String,
  val parseConfidence: ParseConfidence = ParseConfidence.HIGH,
  val parserVersion: Int = 1,
  val needsReview: Boolean = false,
  val isExcludedFromTotals: Boolean = false,
  val linkedTransferGroupId: String? = null,
  val isTransferConfirmed: Boolean = true,
  val rawSmsId: Long? = null,
  val notes: String? = null,
  val tags: List<String> = emptyList(),
  val receiptImagePath: String? = null,
  val recurringRuleId: Long? = null,
  val exchangeRateToEtb: BigDecimal? = null,
  val createdAt: Long = System.currentTimeMillis(),
  val syncId: String = SyncIds.transactionSyncId(dedupeHash),
  val clientUpdatedAtMillis: Long = createdAt,
  val deletedAtMillis: Long? = null,
  val syncPending: Boolean = true,
) {
  val totalFees: BigDecimal
    get() = fee + vatOnFee + otherCharges

  fun etbEquivalentTotal(defaultUsdRate: BigDecimal = Money.DEFAULT_USD_RATE_ETB): BigDecimal =
    Money.toEtbEquivalent(
      amount = if (type == TransactionType.INCOME || type == TransactionType.TRANSFER_IN) amount else totalDebited,
      currency = currency,
      customRateToEtb = exchangeRateToEtb,
      defaultUsdRateToEtb = defaultUsdRate,
    )
}

/**
 * Reserved for Phase 5 monthly category budgets and 80%/100% alerts.
 */
data class Budget(
  val id: Long = 0L,
  val categoryId: Long,
  val yearMonth: String,
  val monthlyLimit: BigDecimal,
  val alert80Triggered: Boolean = false,
  val alert100Triggered: Boolean = false,
  val syncId: String = "",
  val clientUpdatedAtMillis: Long = System.currentTimeMillis(),
  val deletedAtMillis: Long? = null,
  val syncPending: Boolean = true,
)

data class SenderConfiguration(
  val telebirrSenders: Set<String> = DEFAULT_TELEBIRR_SENDERS,
  val boaSenders: Set<String> = DEFAULT_BOA_SENDERS,
  val cbeSenders: Set<String> = DEFAULT_CBE_SENDERS,
) {
  companion object {
    val DEFAULT_TELEBIRR_SENDERS = setOf("127", "telebirr", "Telebirr")
    val DEFAULT_BOA_SENDERS = setOf("BOA", "Bank of Abyssinia", "Abyssinia")
    val DEFAULT_CBE_SENDERS = setOf("CBE", "Commercial Bank")
  }
}

data class UserIdentityConfig(
  val ownPhoneNumbers: Set<String> = emptySet(),
  val ownNameAliases: Set<String> = emptySet(),
  val suggestedNamesFromSms: Set<String> = emptySet(),
  val hasCompletedInitialScan: Boolean = false,
)

data class VaultStatus(
  val isDatabaseOpen: Boolean,
  val isSqlCipherEncrypted: Boolean,
  val isHardwareKeystoreBacked: Boolean,
  val categoryCount: Int,
  val ruleCount: Int,
  val accountCount: Int,
  val transactionCount: Int,
  val rawSmsCount: Int,
  val hasInternetPermission: Boolean,
)

data class LoanEntry(
  val id: Long = 0L,
  val personName: String,
  val amount: BigDecimal,
  val direction: LoanDirection,
  val loanDateMillis: Long,
  val dueDateMillis: Long? = null,
  val isPaid: Boolean = false,
  val paidAtMillis: Long? = null,
  val notes: String? = null,
  val createdAtMillis: Long = System.currentTimeMillis(),
  val syncId: String = SyncIds.newLoanSyncId(),
  val clientUpdatedAtMillis: Long = createdAtMillis,
  val deletedAtMillis: Long? = null,
  val syncPending: Boolean = true,
)

data class RecurringRule(
  val id: Long = 0L,
  val title: String,
  val amount: BigDecimal,
  val currency: String = Money.DEFAULT_CURRENCY,
  val type: TransactionType = TransactionType.EXPENSE,
  val categoryId: Long? = null,
  val accountId: Long? = null,
  val frequency: RecurringFrequency = RecurringFrequency.MONTHLY,
  val customIntervalDays: Int = 30,
  val nextDueMillis: Long,
  val reminderDaysBefore: Int = 2,
  val autoCreateEntry: Boolean = false,
  val isEnabled: Boolean = true,
  val lastTriggeredMillis: Long? = null,
  val notes: String? = null,
  val createdAtMillis: Long = System.currentTimeMillis(),
)

data class EqubGroup(
  val id: Long = 0L,
  val name: String,
  val contributionAmount: BigDecimal,
  val currency: String = Money.DEFAULT_CURRENCY,
  val memberCount: Int,
  val payoutTurn: Int,
  val frequency: EqubFrequency = EqubFrequency.MONTHLY,
  val nextDueMillis: Long,
  val startMillis: Long = System.currentTimeMillis(),
  val hasReceivedPayout: Boolean = false,
  val payoutReceivedMillis: Long? = null,
  val isArchived: Boolean = false,
  val notes: String? = null,
  val createdAtMillis: Long = System.currentTimeMillis(),
) {
  val totalPotAmount: BigDecimal
    get() = Money.normalizeScale(contributionAmount.multiply(BigDecimal(memberCount.coerceAtLeast(1))))
}

data class EqubContribution(
  val id: Long = 0L,
  val equbId: Long,
  val roundNumber: Int,
  val amount: BigDecimal,
  val paidAtMillis: Long = System.currentTimeMillis(),
  val isPayoutReceived: Boolean = false,
  val notes: String? = null,
)

data class SavingsGoal(
  val id: Long = 0L,
  val name: String,
  val targetAmount: BigDecimal,
  val currentAmount: BigDecimal = Money.ZERO,
  val currency: String = Money.DEFAULT_CURRENCY,
  val targetDateMillis: Long? = null,
  val iconKey: String = "savings",
  val colorHex: Long = 0xFF0C6B53,
  val isCompleted: Boolean = false,
  val notes: String? = null,
  val createdAtMillis: Long = System.currentTimeMillis(),
) {
  val progressPercent: Int
    get() {
      if (targetAmount <= BigDecimal.ZERO || currentAmount <= BigDecimal.ZERO) return 0
      return currentAmount
        .multiply(BigDecimal(100))
        .divide(targetAmount, 0, java.math.RoundingMode.HALF_UP)
        .toInt()
        .coerceIn(0, 100)
    }
}

data class TransactionSplit(
  val id: Long = 0L,
  val transactionId: Long,
  val categoryId: Long?,
  val amount: BigDecimal,
  val note: String? = null,
)

