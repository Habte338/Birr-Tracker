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
  @Query("SELECT * FROM category_rules ORDER BY priority ASC, id ASC")
  fun observeAllRules(): Flow<List<CategoryRuleEntity>>

  @Query("SELECT * FROM category_rules WHERE isEnabled = 1 ORDER BY priority ASC, id ASC")
  suspend fun getEnabledRules(): List<CategoryRuleEntity>

  @Query("SELECT COUNT(*) FROM category_rules")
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

  @Query("UPDATE category_rules SET isEnabled = :enabled WHERE id = :id")
  suspend fun setRuleEnabled(id: Long, enabled: Boolean)

  @Query("DELETE FROM category_rules WHERE id = :id")
  suspend fun deleteById(id: Long)
}
