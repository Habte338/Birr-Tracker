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
  @Query("SELECT * FROM transactions ORDER BY timestamp DESC, id DESC")
  fun observeAll(): Flow<List<TransactionEntity>>

  @Query("SELECT * FROM transactions WHERE accountId = :accountId ORDER BY timestamp DESC, id DESC")
  fun observeByAccount(accountId: Long): Flow<List<TransactionEntity>>

  @Query("SELECT * FROM transactions WHERE needsReview = 1 ORDER BY timestamp DESC, id DESC")
  fun observeNeedsReview(): Flow<List<TransactionEntity>>

  @Query("SELECT COUNT(*) FROM transactions")
  suspend fun count(): Int

  @Query("SELECT * FROM transactions WHERE id = :id LIMIT 1")
  suspend fun findById(id: Long): TransactionEntity?

  @Query("SELECT * FROM transactions WHERE referenceId = :referenceId LIMIT 1")
  suspend fun findByReferenceId(referenceId: String): TransactionEntity?

  @Query("SELECT * FROM transactions WHERE dedupeHash = :dedupeHash LIMIT 1")
  suspend fun findByDedupeHash(dedupeHash: String): TransactionEntity?

  @Query(
    """
    SELECT * FROM transactions
    WHERE accountId = :accountId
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
        needsReview = 0
    WHERE id = :transactionId
    """
  )
  suspend fun assignCategory(transactionId: Long, categoryId: Long)

  @Query(
    """
    UPDATE transactions
    SET categoryId = :categoryId,
        needsReview = 0
    WHERE (counterpartyName IS NOT NULL AND LOWER(TRIM(counterpartyName)) = LOWER(TRIM(:counterpartyName)))
       OR (billerName IS NOT NULL AND LOWER(TRIM(billerName)) = LOWER(TRIM(:counterpartyName)))
    """
  )
  suspend fun assignCategoryToCounterparty(counterpartyName: String, categoryId: Long): Int

  @Query(
    """
    UPDATE transactions
    SET isTransferConfirmed = :confirmed,
        isExcludedFromTotals = :excluded
    WHERE linkedTransferGroupId = :groupId
    """
  )
  suspend fun updateTransferConfirmation(groupId: String, confirmed: Boolean, excluded: Boolean)

  @Query(
    """
    UPDATE transactions
    SET type = 'OWN_ACCOUNT_TRANSFER',
        categoryId = COALESCE(:internalCategoryId, categoryId),
        linkedTransferGroupId = :groupId,
        isTransferConfirmed = 1,
        isExcludedFromTotals = 1,
        needsReview = 0
    WHERE id = :transactionId
    """
  )
  suspend fun linkInternalTransfer(
    transactionId: Long,
    groupId: String,
    internalCategoryId: Long?,
  )

  @Query(
    """
    UPDATE transactions
    SET type = :newType,
        categoryId = :categoryId,
        isExcludedFromTotals = :excluded,
        isTransferConfirmed = :confirmed,
        needsReview = :needsReview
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
  )

  @Query("UPDATE transactions SET notes = :notes WHERE id = :transactionId")
  suspend fun updateNotes(transactionId: Long, notes: String?)
}
