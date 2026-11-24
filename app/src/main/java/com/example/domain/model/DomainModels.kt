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
)

data class CategoryRule(
  val id: Long = 0L,
  val pattern: String,
  val matchType: RuleMatchType,
  val categoryId: Long,
  val priority: Int = 100,
  val isUserLearned: Boolean = false,
  val isEnabled: Boolean = true,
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
  val needsReview: Boolean = false,
  val isExcludedFromTotals: Boolean = false,
  val linkedTransferGroupId: String? = null,
  val isTransferConfirmed: Boolean = true,
  val rawSmsId: Long? = null,
  val notes: String? = null,
  val createdAt: Long = System.currentTimeMillis(),
) {
  val totalFees: BigDecimal
    get() = fee + vatOnFee + otherCharges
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
)
