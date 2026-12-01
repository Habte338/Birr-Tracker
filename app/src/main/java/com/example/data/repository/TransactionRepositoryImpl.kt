package com.example.data.repository

import com.example.data.local.db.dao.RawSmsDao
import com.example.data.local.db.dao.TransactionDao
import com.example.data.local.db.entity.RawSmsRecordEntity
import com.example.data.local.db.entity.TransactionEntity
import com.example.domain.model.RawSmsParseStatus
import com.example.domain.model.RawSmsRecord
import com.example.domain.model.Transaction
import com.example.domain.repository.TransactionRepository
import java.math.BigDecimal
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Singleton
class TransactionRepositoryImpl @Inject constructor(
  private val transactionDao: TransactionDao,
  private val rawSmsDao: RawSmsDao,
) : TransactionRepository {

  override fun observeAllTransactions(): Flow<List<Transaction>> =
    transactionDao.observeAll().map { list -> list.map { it.toDomain() } }

  override fun observeTransactionsForAccount(accountId: Long): Flow<List<Transaction>> =
    transactionDao.observeByAccount(accountId).map { list -> list.map { it.toDomain() } }

  override fun observeNeedsReviewTransactions(): Flow<List<Transaction>> =
    transactionDao.observeNeedsReview().map { list -> list.map { it.toDomain() } }

  override fun observeUnparsedSms(): Flow<List<RawSmsRecord>> =
    rawSmsDao.observeNeedsReview().map { list -> list.map { it.toDomain() } }

  override suspend fun insertRawSms(record: RawSmsRecord): Long {
    rawSmsDao.findByContentHash(record.contentHash)?.let { return it.id }
    return rawSmsDao.insert(RawSmsRecordEntity.fromDomain(record))
  }

  override suspend fun updateRawSmsOutcome(
    rawSmsId: Long,
    status: RawSmsParseStatus,
    error: String?,
    transactionId: Long?,
    parserVersion: Int,
    confidenceLabel: String?,
  ) {
    rawSmsDao.updateParseOutcome(rawSmsId, status, error, transactionId, parserVersion, confidenceLabel)
  }

  override suspend fun findExistingTransaction(
    referenceId: String?,
    dedupeHash: String,
  ): Transaction? {
    if (!referenceId.isNullOrBlank()) {
      transactionDao.findByReferenceId(referenceId)?.let { return it.toDomain() }
    }
    return transactionDao.findByDedupeHash(dedupeHash)?.toDomain()
  }

  override suspend fun findLatestWithBalanceBefore(
    accountId: Long,
    timestamp: Long,
  ): Transaction? = transactionDao.findLatestWithBalanceBefore(accountId, timestamp)?.toDomain()

  override suspend fun findTransferCandidates(
    accountId: Long,
    amount: BigDecimal,
    minTimestamp: Long,
    maxTimestamp: Long,
    targetTimestamp: Long,
  ): List<Transaction> =
    transactionDao
      .findTransferCandidates(accountId, amount, minTimestamp, maxTimestamp, targetTimestamp)
      .map { it.toDomain() }

  override suspend fun insertTransaction(transaction: Transaction): Long =
    transactionDao.insert(TransactionEntity.fromDomain(transaction))

  override suspend fun assignCategory(transactionId: Long, categoryId: Long) {
    transactionDao.assignCategory(transactionId, categoryId)
  }

  override suspend fun assignCategoryToCounterparty(
    counterpartyName: String,
    categoryId: Long,
  ): Int = transactionDao.assignCategoryToCounterparty(counterpartyName.trim(), categoryId)

  override suspend fun setTransferConfirmation(
    groupId: String,
    confirmed: Boolean,
    excluded: Boolean,
  ) {
    transactionDao.updateTransferConfirmation(groupId, confirmed, excluded)
  }

  override suspend fun linkInternalTransfer(
    transactionId: Long,
    groupId: String,
    internalCategoryId: Long?,
  ) {
    transactionDao.linkInternalTransfer(transactionId, groupId, internalCategoryId)
  }

  override suspend fun updateTransferStatus(
    transactionId: Long,
    newType: com.example.domain.model.TransactionType,
    categoryId: Long?,
    excluded: Boolean,
    confirmed: Boolean,
    needsReview: Boolean,
  ) {
    transactionDao.updateTransferStatus(
      transactionId = transactionId,
      newType = newType,
      categoryId = categoryId,
      excluded = excluded,
      confirmed = confirmed,
      needsReview = needsReview,
    )
  }

  override suspend fun updateNotes(transactionId: Long, notes: String?) {
    transactionDao.updateNotes(transactionId, notes?.trim()?.takeIf { it.isNotEmpty() })
  }

  override suspend fun updateTags(transactionId: Long, tags: List<String>) {
    transactionDao.updateTags(transactionId, TransactionEntity.encodeTags(tags))
  }

  override suspend fun updateReceiptImagePath(transactionId: Long, receiptImagePath: String?) {
    transactionDao.updateReceiptImagePath(transactionId, receiptImagePath)
  }

  override suspend fun updateCurrencyAndRate(
    transactionId: Long,
    currency: String,
    exchangeRateToEtb: BigDecimal?,
  ) {
    transactionDao.updateCurrencyAndRate(
      transactionId = transactionId,
      currency = currency.trim().uppercase().ifEmpty { "ETB" },
      exchangeRateToEtb = exchangeRateToEtb,
    )
  }

  override suspend fun bulkAssignCategory(ids: List<Long>, categoryId: Long) {
    if (ids.isEmpty()) return
    transactionDao.bulkAssignCategory(ids, categoryId)
  }

  override suspend fun bulkSetExcluded(ids: List<Long>, excluded: Boolean) {
    if (ids.isEmpty()) return
    transactionDao.bulkSetExcluded(ids, excluded)
  }

  override suspend fun bulkAddTag(ids: List<Long>, tag: String) {
    val cleanTag = tag.trim().replace(",", " ")
    if (ids.isEmpty() || cleanTag.isEmpty()) return
    val items = transactionDao.findByIds(ids)
    items.forEach { entity ->
      val updatedTags = TransactionEntity.decodeTags(entity.tagsCsv) + cleanTag
      transactionDao.updateTags(entity.id, TransactionEntity.encodeTags(updatedTags))
    }
  }

  override suspend fun softDeleteTransactions(ids: List<Long>) {
    if (ids.isEmpty()) return
    transactionDao.softDeleteByIds(ids)
  }

  override suspend fun restoreSoftDeletedTransactions(ids: List<Long>) {
    if (ids.isEmpty()) return
    transactionDao.restoreSoftDeletedByIds(ids)
  }

  override suspend fun approveLowConfidenceTransaction(transactionId: Long, rawSmsId: Long?) {
    val tx = transactionDao.findById(transactionId)
    val keepExcluded = tx?.type == com.example.domain.model.TransactionType.OWN_ACCOUNT_TRANSFER
    transactionDao.resolveLowConfidence(transactionId, excluded = keepExcluded)
    if (rawSmsId != null) {
      rawSmsDao.updateParseOutcome(
        id = rawSmsId,
        status = RawSmsParseStatus.PARSED,
        error = null,
        transactionId = transactionId,
        parserVersion = tx?.parserVersion ?: 1,
        confidenceLabel = "APPROVED",
      )
    }
  }

  override suspend fun dismissLowConfidenceTransaction(transactionId: Long, rawSmsId: Long?) {
    transactionDao.resolveLowConfidence(transactionId, excluded = true)
    if (rawSmsId != null) {
      rawSmsDao.updateParseOutcome(
        id = rawSmsId,
        status = RawSmsParseStatus.IGNORED_OTP_OR_PROMO,
        error = "Dismissed from review queue",
        transactionId = transactionId,
        parserVersion = 1,
        confidenceLabel = "DISMISSED",
      )
    }
  }

  override suspend fun countTransactions(): Int = transactionDao.count()

  override suspend fun countRawSms(): Int = rawSmsDao.count()
}
