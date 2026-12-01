package com.example.data.local.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.local.db.entity.TransactionEntity
import java.math.BigDecimal
import kotlinx.coroutines.flow.Flow

@Dao
interface TransactionDao {
  @Query("SELECT * FROM transactions WHERE deletedAtMillis IS NULL ORDER BY timestamp DESC, id DESC")
  fun observeAll(): Flow<List<TransactionEntity>>

  @Query("SELECT * FROM transactions WHERE accountId = :accountId AND deletedAtMillis IS NULL ORDER BY timestamp DESC, id DESC")
  fun observeByAccount(accountId: Long): Flow<List<TransactionEntity>>

  @Query("SELECT * FROM transactions WHERE needsReview = 1 AND deletedAtMillis IS NULL ORDER BY timestamp DESC, id DESC")
  fun observeNeedsReview(): Flow<List<TransactionEntity>>

  @Query("SELECT * FROM transactions ORDER BY timestamp DESC, id DESC")
  suspend fun getAllIncludingDeleted(): List<TransactionEntity>

  @Query("SELECT COUNT(*) FROM transactions WHERE syncPending = 1")
  fun observePendingSyncCount(): Flow<Int>

  @Query("SELECT COUNT(*) FROM transactions WHERE deletedAtMillis IS NULL")
  suspend fun count(): Int

  @Query("SELECT * FROM transactions WHERE id = :id LIMIT 1")
  suspend fun findById(id: Long): TransactionEntity?

  @Query("SELECT * FROM transactions WHERE id IN (:ids)")
  suspend fun findByIds(ids: List<Long>): List<TransactionEntity>

  @Query("SELECT * FROM transactions WHERE referenceId = :referenceId LIMIT 1")
  suspend fun findByReferenceId(referenceId: String): TransactionEntity?

  @Query("SELECT * FROM transactions WHERE dedupeHash = :dedupeHash LIMIT 1")
  suspend fun findByDedupeHash(dedupeHash: String): TransactionEntity?

  @Query("SELECT * FROM transactions WHERE syncId = :syncId LIMIT 1")
  suspend fun findBySyncId(syncId: String): TransactionEntity?

  @Query(
    """
    SELECT * FROM transactions
    WHERE accountId = :accountId
      AND deletedAtMillis IS NULL
      AND timestamp <= :timestamp
      AND balanceAfter IS NOT NULL
    ORDER BY timestamp DESC, id DESC
    LIMIT 1
    """
  )
  suspend fun findLatestWithBalanceBefore(accountId: Long, timestamp: Long): TransactionEntity?

  @Query(
    """
    SELECT * FROM transactions
    WHERE accountId != :accountId
      AND deletedAtMillis IS NULL
      AND amount = :amount
      AND timestamp BETWEEN :minTimestamp AND :maxTimestamp
    ORDER BY ABS(timestamp - :targetTimestamp) ASC
    """
  )
  suspend fun findTransferCandidates(
    accountId: Long,
    amount: BigDecimal,
    minTimestamp: Long,
    maxTimestamp: Long,
    targetTimestamp: Long,
  ): List<TransactionEntity>

  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun insert(transaction: TransactionEntity): Long

  @Update suspend fun update(transaction: TransactionEntity)

  @Query(
    """
    UPDATE transactions
    SET categoryId = :categoryId,
        needsReview = 0,
        clientUpdatedAtMillis = :updatedAtMillis,
        syncPending = 1
    WHERE id = :transactionId
    """
  )
  suspend fun assignCategory(
    transactionId: Long,
    categoryId: Long,
    updatedAtMillis: Long = System.currentTimeMillis(),
  )

  @Query(
    """
    UPDATE transactions
    SET categoryId = :categoryId,
        needsReview = 0,
        clientUpdatedAtMillis = :updatedAtMillis,
        syncPending = 1
    WHERE id IN (:ids)
    """
  )
  suspend fun bulkAssignCategory(
    ids: List<Long>,
    categoryId: Long,
    updatedAtMillis: Long = System.currentTimeMillis(),
  )

  @Query(
    """
    UPDATE transactions
    SET isExcludedFromTotals = :excluded,
        clientUpdatedAtMillis = :updatedAtMillis,
        syncPending = 1
    WHERE id IN (:ids)
    """
  )
  suspend fun bulkSetExcluded(
    ids: List<Long>,
    excluded: Boolean,
    updatedAtMillis: Long = System.currentTimeMillis(),
  )

  @Query(
    """
    UPDATE transactions
    SET deletedAtMillis = :deletedAtMillis,
        clientUpdatedAtMillis = :deletedAtMillis,
        syncPending = 1
    WHERE id IN (:ids)
    """
  )
  suspend fun softDeleteByIds(
    ids: List<Long>,
    deletedAtMillis: Long = System.currentTimeMillis(),
  )

  @Query(
    """
    UPDATE transactions
    SET deletedAtMillis = NULL,
        clientUpdatedAtMillis = :updatedAtMillis,
        syncPending = 1
    WHERE id IN (:ids)
    """
  )
  suspend fun restoreSoftDeletedByIds(
    ids: List<Long>,
    updatedAtMillis: Long = System.currentTimeMillis(),
  )

  @Query(
    """
    UPDATE transactions
    SET categoryId = :categoryId,
        needsReview = 0,
        clientUpdatedAtMillis = :updatedAtMillis,
        syncPending = 1
    WHERE deletedAtMillis IS NULL
      AND ((counterpartyName IS NOT NULL AND LOWER(TRIM(counterpartyName)) = LOWER(TRIM(:counterpartyName)))
       OR (billerName IS NOT NULL AND LOWER(TRIM(billerName)) = LOWER(TRIM(:counterpartyName))))
    """
  )
  suspend fun assignCategoryToCounterparty(
    counterpartyName: String,
    categoryId: Long,
    updatedAtMillis: Long = System.currentTimeMillis(),
  ): Int

  @Query(
    """
    UPDATE transactions
    SET isTransferConfirmed = :confirmed,
        isExcludedFromTotals = :excluded,
        clientUpdatedAtMillis = :updatedAtMillis,
        syncPending = 1
    WHERE linkedTransferGroupId = :groupId
    """
  )
  suspend fun updateTransferConfirmation(
    groupId: String,
    confirmed: Boolean,
    excluded: Boolean,
    updatedAtMillis: Long = System.currentTimeMillis(),
  )

  @Query(
    """
    UPDATE transactions
    SET type = 'OWN_ACCOUNT_TRANSFER',
        categoryId = COALESCE(:internalCategoryId, categoryId),
        linkedTransferGroupId = :groupId,
        isTransferConfirmed = 1,
        isExcludedFromTotals = 1,
        needsReview = 0,
        clientUpdatedAtMillis = :updatedAtMillis,
        syncPending = 1
    WHERE id = :transactionId
    """
  )
  suspend fun linkInternalTransfer(
    transactionId: Long,
    groupId: String,
    internalCategoryId: Long?,
    updatedAtMillis: Long = System.currentTimeMillis(),
  )

  @Query(
    """
    UPDATE transactions
    SET type = :newType,
        categoryId = :categoryId,
        isExcludedFromTotals = :excluded,
        isTransferConfirmed = :confirmed,
        needsReview = :needsReview,
        clientUpdatedAtMillis = :updatedAtMillis,
        syncPending = 1
    WHERE id = :transactionId
    """
  )
  suspend fun updateTransferStatus(
    transactionId: Long,
    newType: com.example.domain.model.TransactionType,
    categoryId: Long?,
    excluded: Boolean,
    confirmed: Boolean,
    needsReview: Boolean,
    updatedAtMillis: Long = System.currentTimeMillis(),
  )

  @Query(
    """
    UPDATE transactions
    SET notes = :notes,
        clientUpdatedAtMillis = :updatedAtMillis,
        syncPending = 1
    WHERE id = :transactionId
    """
  )
  suspend fun updateNotes(
    transactionId: Long,
    notes: String?,
    updatedAtMillis: Long = System.currentTimeMillis(),
  )

  @Query(
    """
    UPDATE transactions
    SET tagsCsv = :tagsCsv,
        clientUpdatedAtMillis = :updatedAtMillis,
        syncPending = 1
    WHERE id = :transactionId
    """
  )
  suspend fun updateTags(
    transactionId: Long,
    tagsCsv: String,
    updatedAtMillis: Long = System.currentTimeMillis(),
  )

  @Query(
    """
    UPDATE transactions
    SET receiptImagePath = :receiptImagePath,
        clientUpdatedAtMillis = :updatedAtMillis,
        syncPending = 1
    WHERE id = :transactionId
    """
  )
  suspend fun updateReceiptImagePath(
    transactionId: Long,
    receiptImagePath: String?,
    updatedAtMillis: Long = System.currentTimeMillis(),
  )

  @Query(
    """
    UPDATE transactions
    SET currency = :currency,
        exchangeRateToEtb = :exchangeRateToEtb,
        clientUpdatedAtMillis = :updatedAtMillis,
        syncPending = 1
    WHERE id = :transactionId
    """
  )
  suspend fun updateCurrencyAndRate(
    transactionId: Long,
    currency: String,
    exchangeRateToEtb: BigDecimal?,
    updatedAtMillis: Long = System.currentTimeMillis(),
  )

  @Query(
    """
    UPDATE transactions
    SET needsReview = 0,
        isExcludedFromTotals = :excluded,
        parseConfidence = 'HIGH',
        clientUpdatedAtMillis = :updatedAtMillis,
        syncPending = 1
    WHERE id = :transactionId
    """
  )
  suspend fun resolveLowConfidence(
    transactionId: Long,
    excluded: Boolean,
    updatedAtMillis: Long = System.currentTimeMillis(),
  )

  @Query(
    """
    UPDATE transactions
    SET syncPending = 0
    WHERE id = :transactionId AND clientUpdatedAtMillis <= :syncedAtMillis
    """
  )
  suspend fun markSynced(transactionId: Long, syncedAtMillis: Long)
}
