package com.example.data.local.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.local.db.entity.RecurringRuleEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface RecurringRuleDao {
  @Query("SELECT * FROM recurring_rules ORDER BY isEnabled DESC, nextDueMillis ASC")
  fun observeAll(): Flow<List<RecurringRuleEntity>>

  @Query("SELECT * FROM recurring_rules ORDER BY id ASC")
  suspend fun getAll(): List<RecurringRuleEntity>

  @Query("SELECT * FROM recurring_rules WHERE isEnabled = 1 ORDER BY nextDueMillis ASC")
  suspend fun getEnabledRules(): List<RecurringRuleEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(rule: RecurringRuleEntity): Long

  @Update suspend fun update(rule: RecurringRuleEntity)

  @Query(
    """
    UPDATE recurring_rules
    SET lastTriggeredMillis = :triggeredAtMillis,
        nextDueMillis = :nextDueMillis
    WHERE id = :id
    """
  )
  suspend fun markTriggered(id: Long, triggeredAtMillis: Long, nextDueMillis: Long)

  @Query("DELETE FROM recurring_rules WHERE id = :id")
  suspend fun deleteById(id: Long)
}
