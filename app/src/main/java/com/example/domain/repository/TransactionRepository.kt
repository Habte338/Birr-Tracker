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

  suspend fun countTransactions(): Int

  suspend fun countRawSms(): Int
}
