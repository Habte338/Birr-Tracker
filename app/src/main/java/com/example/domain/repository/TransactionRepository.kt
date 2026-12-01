package com.example.domain.repository

import com.example.domain.model.RawSmsParseStatus
import com.example.domain.model.RawSmsRecord
import com.example.domain.model.Transaction
import java.math.BigDecimal
import kotlinx.coroutines.flow.Flow

interface TransactionRepository {
  fun observeAllTransactions(): Flow<List<Transaction>>

  fun observeTransactionsForAccount(accountId: Long): Flow<List<Transaction>>

  fun observeNeedsReviewTransactions(): Flow<List<Transaction>>

  fun observeUnparsedSms(): Flow<List<RawSmsRecord>>

  suspend fun insertRawSms(record: RawSmsRecord): Long

  suspend fun updateRawSmsOutcome(
    rawSmsId: Long,
    status: RawSmsParseStatus,
    error: String?,
    transactionId: Long?,
    parserVersion: Int = 1,
    confidenceLabel: String? = null,
  )

  suspend fun findExistingTransaction(referenceId: String?, dedupeHash: String): Transaction?

  suspend fun findLatestWithBalanceBefore(accountId: Long, timestamp: Long): Transaction?

  suspend fun findTransferCandidates(
    accountId: Long,
    amount: BigDecimal,
    minTimestamp: Long,
    maxTimestamp: Long,
    targetTimestamp: Long,
  ): List<Transaction>

  suspend fun insertTransaction(transaction: Transaction): Long

  suspend fun assignCategory(transactionId: Long, categoryId: Long)

  suspend fun assignCategoryToCounterparty(counterpartyName: String, categoryId: Long): Int

  suspend fun setTransferConfirmation(groupId: String, confirmed: Boolean, excluded: Boolean)

  suspend fun linkInternalTransfer(
    transactionId: Long,
    groupId: String,
    internalCategoryId: Long?,
  )

  suspend fun updateTransferStatus(
    transactionId: Long,
    newType: com.example.domain.model.TransactionType,
    categoryId: Long?,
    excluded: Boolean,
    confirmed: Boolean,
    needsReview: Boolean,
  )

  suspend fun updateNotes(transactionId: Long, notes: String?)

  suspend fun updateTags(transactionId: Long, tags: List<String>)

  suspend fun updateReceiptImagePath(transactionId: Long, receiptImagePath: String?)

  suspend fun updateCurrencyAndRate(
    transactionId: Long,
    currency: String,
    exchangeRateToEtb: BigDecimal?,
  )

  suspend fun bulkAssignCategory(ids: List<Long>, categoryId: Long)

  suspend fun bulkSetExcluded(ids: List<Long>, excluded: Boolean)

  suspend fun bulkAddTag(ids: List<Long>, tag: String)

  suspend fun softDeleteTransactions(ids: List<Long>)

  suspend fun restoreSoftDeletedTransactions(ids: List<Long>)

  suspend fun approveLowConfidenceTransaction(transactionId: Long, rawSmsId: Long?)

  suspend fun dismissLowConfidenceTransaction(transactionId: Long, rawSmsId: Long?)

  suspend fun countTransactions(): Int

  suspend fun countRawSms(): Int
}
