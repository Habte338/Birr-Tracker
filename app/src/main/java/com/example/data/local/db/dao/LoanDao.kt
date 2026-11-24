package com.example.data.local.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.local.db.entity.LoanEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface LoanDao {
  @Query("SELECT * FROM loans ORDER BY isPaid ASC, COALESCE(dueDateMillis, 9223372036854775807) ASC, loanDateMillis DESC")
  fun observeAllLoans(): Flow<List<LoanEntity>>

  @Query("SELECT * FROM loans WHERE isPaid = 0 ORDER BY COALESCE(dueDateMillis, 9223372036854775807) ASC, loanDateMillis DESC")
  fun observeOpenLoans(): Flow<List<LoanEntity>>

  @Query("SELECT * FROM loans WHERE isPaid = 0 ORDER BY COALESCE(dueDateMillis, 9223372036854775807) ASC, loanDateMillis DESC")
  suspend fun getOpenLoansOnce(): List<LoanEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(loan: LoanEntity): Long

  @Query("UPDATE loans SET isPaid = 1, paidAtMillis = :paidAtMillis WHERE id = :loanId")
  suspend fun markAsPaid(loanId: Long, paidAtMillis: Long)

  @Query("UPDATE loans SET isPaid = 0, paidAtMillis = NULL WHERE id = :loanId")
  suspend fun markAsOpen(loanId: Long)

  @Query("DELETE FROM loans WHERE id = :loanId")
  suspend fun deleteById(loanId: Long)
}
