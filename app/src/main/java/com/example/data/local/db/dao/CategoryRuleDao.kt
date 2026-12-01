package com.example.data.local.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.local.db.entity.CategoryRuleEntity
import com.example.domain.model.RuleMatchType
import kotlinx.coroutines.flow.Flow

@Dao
interface CategoryRuleDao {
  @Query("SELECT * FROM category_rules WHERE deletedAtMillis IS NULL ORDER BY priority ASC, id ASC")
  fun observeAllRules(): Flow<List<CategoryRuleEntity>>

  @Query(
    "SELECT * FROM category_rules WHERE isEnabled = 1 AND deletedAtMillis IS NULL ORDER BY priority ASC, id ASC"
  )
  suspend fun getEnabledRules(): List<CategoryRuleEntity>

  @Query("SELECT * FROM category_rules ORDER BY priority ASC, id ASC")
  suspend fun getAllRulesIncludingDeleted(): List<CategoryRuleEntity>

  @Query("SELECT COUNT(*) FROM category_rules WHERE syncPending = 1")
  fun observePendingSyncCount(): Flow<Int>

  @Query("SELECT COUNT(*) FROM category_rules WHERE deletedAtMillis IS NULL")
  suspend fun count(): Int

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(rule: CategoryRuleEntity): Long

  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun insertAll(rules: List<CategoryRuleEntity>): List<Long>

  @Update suspend fun update(rule: CategoryRuleEntity)

  @Query(
    """
    SELECT * FROM category_rules
    WHERE LOWER(TRIM(pattern)) = LOWER(TRIM(:pattern))
      AND matchType = :matchType
    LIMIT 1
    """
  )
  suspend fun findMatchingRule(pattern: String, matchType: RuleMatchType): CategoryRuleEntity?

  @Query("SELECT * FROM category_rules WHERE syncId = :syncId LIMIT 1")
  suspend fun findBySyncId(syncId: String): CategoryRuleEntity?

  @Query(
    """
    UPDATE category_rules
    SET isEnabled = :enabled,
        clientUpdatedAtMillis = :updatedAtMillis,
        syncPending = 1
    WHERE id = :id
    """
  )
  suspend fun setRuleEnabled(
    id: Long,
    enabled: Boolean,
    updatedAtMillis: Long = System.currentTimeMillis(),
  )

  @Query(
    """
    UPDATE category_rules
    SET syncPending = 0
    WHERE id = :id AND clientUpdatedAtMillis <= :syncedAtMillis
    """
  )
  suspend fun markSynced(id: Long, syncedAtMillis: Long)

  @Query(
    """
    UPDATE category_rules
    SET deletedAtMillis = :deletedAtMillis,
        clientUpdatedAtMillis = :deletedAtMillis,
        syncPending = 1
    WHERE id = :id
    """
  )
  suspend fun deleteById(id: Long, deletedAtMillis: Long = System.currentTimeMillis())
}
