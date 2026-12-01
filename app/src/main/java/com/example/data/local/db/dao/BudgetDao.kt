package com.example.data.local.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.local.db.entity.BudgetEntity
import kotlinx.coroutines.flow.Flow

/**
 * Reserved for Phase 5 monthly category budgets.
 */
@Dao
interface BudgetDao {
  @Query("SELECT * FROM budgets WHERE yearMonth = :yearMonth AND deletedAtMillis IS NULL ORDER BY categoryId ASC")
  fun observeByMonth(yearMonth: String): Flow<List<BudgetEntity>>

  @Query("SELECT * FROM budgets WHERE yearMonth = :yearMonth AND deletedAtMillis IS NULL ORDER BY categoryId ASC")
  suspend fun getByMonth(yearMonth: String): List<BudgetEntity>

  @Query("SELECT * FROM budgets ORDER BY yearMonth DESC, categoryId ASC")
  suspend fun getAllIncludingDeleted(): List<BudgetEntity>

  @Query("SELECT COUNT(*) FROM budgets WHERE syncPending = 1")
  fun observePendingSyncCount(): Flow<Int>

  @Query("SELECT * FROM budgets WHERE categoryId = :categoryId AND yearMonth = :yearMonth LIMIT 1")
  suspend fun findByCategoryAndMonth(categoryId: Long, yearMonth: String): BudgetEntity?

  @Query("SELECT * FROM budgets WHERE syncId = :syncId LIMIT 1")
  suspend fun findBySyncId(syncId: String): BudgetEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(budget: BudgetEntity): Long

  @Query(
    """
    UPDATE budgets
    SET alert80Triggered = :alert80Triggered,
        alert100Triggered = :alert100Triggered,
        clientUpdatedAtMillis = :updatedAtMillis,
        syncPending = 1
    WHERE id = :budgetId
    """
  )
  suspend fun updateAlertFlags(
    budgetId: Long,
    alert80Triggered: Boolean,
    alert100Triggered: Boolean,
    updatedAtMillis: Long = System.currentTimeMillis(),
  )

  @Query(
    """
    UPDATE budgets
    SET syncPending = 0
    WHERE id = :budgetId AND clientUpdatedAtMillis <= :syncedAtMillis
    """
  )
  suspend fun markSynced(budgetId: Long, syncedAtMillis: Long)

  @Query(
    """
    UPDATE budgets
    SET deletedAtMillis = :deletedAtMillis,
        clientUpdatedAtMillis = :deletedAtMillis,
        syncPending = 1
    WHERE id = :budgetId
    """
  )
  suspend fun deleteById(budgetId: Long, deletedAtMillis: Long = System.currentTimeMillis())

  @Query("SELECT COUNT(*) FROM budgets WHERE deletedAtMillis IS NULL")
  suspend fun count(): Int
}
