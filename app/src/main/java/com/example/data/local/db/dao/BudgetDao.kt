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
  @Query("SELECT * FROM budgets WHERE yearMonth = :yearMonth ORDER BY categoryId ASC")
  fun observeByMonth(yearMonth: String): Flow<List<BudgetEntity>>

  @Query("SELECT * FROM budgets WHERE yearMonth = :yearMonth ORDER BY categoryId ASC")
  suspend fun getByMonth(yearMonth: String): List<BudgetEntity>

  @Query("SELECT * FROM budgets WHERE categoryId = :categoryId AND yearMonth = :yearMonth LIMIT 1")
  suspend fun findByCategoryAndMonth(categoryId: Long, yearMonth: String): BudgetEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(budget: BudgetEntity): Long

  @Query(
    """
    UPDATE budgets
    SET alert80Triggered = :alert80Triggered,
        alert100Triggered = :alert100Triggered
    WHERE id = :budgetId
    """
  )
  suspend fun updateAlertFlags(
    budgetId: Long,
    alert80Triggered: Boolean,
    alert100Triggered: Boolean,
  )

  @Query("DELETE FROM budgets WHERE id = :budgetId")
  suspend fun deleteById(budgetId: Long)

  @Query("SELECT COUNT(*) FROM budgets")
  suspend fun count(): Int
}
