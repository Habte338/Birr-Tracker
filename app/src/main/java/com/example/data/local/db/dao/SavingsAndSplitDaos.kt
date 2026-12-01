package com.example.data.local.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.example.data.local.db.entity.SavingsGoalEntity
import com.example.data.local.db.entity.TransactionSplitEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SavingsGoalDao {
  @Query("SELECT * FROM savings_goals ORDER BY isCompleted ASC, id DESC")
  fun observeAll(): Flow<List<SavingsGoalEntity>>

  @Query("SELECT * FROM savings_goals ORDER BY id ASC")
  suspend fun getAll(): List<SavingsGoalEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(goal: SavingsGoalEntity): Long

  @Update suspend fun update(goal: SavingsGoalEntity)

  @Query("DELETE FROM savings_goals WHERE id = :id")
  suspend fun deleteById(id: Long)
}

@Dao
interface TransactionSplitDao {
  @Query("SELECT * FROM transaction_splits WHERE transactionId = :transactionId ORDER BY id ASC")
  fun observeForTransaction(transactionId: Long): Flow<List<TransactionSplitEntity>>

  @Query("SELECT * FROM transaction_splits ORDER BY transactionId ASC, id ASC")
  fun observeAll(): Flow<List<TransactionSplitEntity>>

  @Query("SELECT * FROM transaction_splits ORDER BY id ASC")
  suspend fun getAll(): List<TransactionSplitEntity>

  @Query("SELECT * FROM transaction_splits WHERE transactionId = :transactionId ORDER BY id ASC")
  suspend fun getForTransaction(transactionId: Long): List<TransactionSplitEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertAll(splits: List<TransactionSplitEntity>): List<Long>

  @Query("DELETE FROM transaction_splits WHERE transactionId = :transactionId")
  suspend fun deleteForTransaction(transactionId: Long)

  @Transaction
  suspend fun replaceForTransaction(transactionId: Long, splits: List<TransactionSplitEntity>) {
    deleteForTransaction(transactionId)
    if (splits.isNotEmpty()) {
      insertAll(splits.map { it.copy(id = 0L, transactionId = transactionId) })
    }
  }
}
