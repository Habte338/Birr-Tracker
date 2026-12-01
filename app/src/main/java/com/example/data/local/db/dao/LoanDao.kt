package com.example.data.local.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.local.db.entity.LoanEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface LoanDao {
  @Query(
    "SELECT * FROM loans WHERE deletedAtMillis IS NULL ORDER BY isPaid ASC, COALESCE(dueDateMillis, 9223372036854775807) ASC, loanDateMillis DESC"
  )
  fun observeAllLoans(): Flow<List<LoanEntity>>

  @Query(
    "SELECT * FROM loans WHERE isPaid = 0 AND deletedAtMillis IS NULL ORDER BY COALESCE(dueDateMillis, 9223372036854775807) ASC, loanDateMillis DESC"
  )
  fun observeOpenLoans(): Flow<List<LoanEntity>>

  @Query(
    "SELECT * FROM loans WHERE isPaid = 0 AND deletedAtMillis IS NULL ORDER BY COALESCE(dueDateMillis, 9223372036854775807) ASC, loanDateMillis DESC"
  )
  suspend fun getOpenLoansOnce(): List<LoanEntity>

  @Query("SELECT * FROM loans ORDER BY id ASC")
  suspend fun getAllLoansIncludingDeleted(): List<LoanEntity>

  @Query("SELECT COUNT(*) FROM loans WHERE syncPending = 1")
  fun observePendingSyncCount(): Flow<Int>

  @Query("SELECT * FROM loans WHERE syncId = :syncId LIMIT 1")
  suspend fun findBySyncId(syncId: String): LoanEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(loan: LoanEntity): Long

  @Query(
    """
    UPDATE loans
    SET isPaid = 1,
        paidAtMillis = :paidAtMillis,
        clientUpdatedAtMillis = :updatedAtMillis,
        syncPending = 1
    WHERE id = :loanId
    """
  )
  suspend fun markAsPaid(
    loanId: Long,
    paidAtMillis: Long,
    updatedAtMillis: Long = System.currentTimeMillis(),
  )

  @Query(
    """
    UPDATE loans
    SET isPaid = 0,
        paidAtMillis = NULL,
        clientUpdatedAtMillis = :updatedAtMillis,
        syncPending = 1
    WHERE id = :loanId
    """
  )
  suspend fun markAsOpen(loanId: Long, updatedAtMillis: Long = System.currentTimeMillis())

  @Query(
    """
    UPDATE loans
    SET syncPending = 0
    WHERE id = :loanId AND clientUpdatedAtMillis <= :syncedAtMillis
    """
  )
  suspend fun markSynced(loanId: Long, syncedAtMillis: Long)

  @Query(
    """
    UPDATE loans
    SET deletedAtMillis = :deletedAtMillis,
        clientUpdatedAtMillis = :deletedAtMillis,
        syncPending = 1
    WHERE id = :loanId
    """
  )
  suspend fun deleteById(loanId: Long, deletedAtMillis: Long = System.currentTimeMillis())
}
