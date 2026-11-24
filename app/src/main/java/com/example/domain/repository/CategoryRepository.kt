package com.example.domain.repository

import com.example.domain.model.Category
import com.example.domain.model.CategoryRule
import com.example.domain.model.RuleMatchType
import kotlinx.coroutines.flow.Flow

interface CategoryRepository {
  fun observeCategories(): Flow<List<Category>>

  fun observeRules(): Flow<List<CategoryRule>>

  suspend fun seedDefaultsIfEmpty()

  suspend fun createCustomCategory(name: String, iconKey: String, colorHex: Long): Long

  suspend fun addOrUpdateRule(
    pattern: String,
    matchType: RuleMatchType,
    categoryId: Long,
    priority: Int = 50,
    isUserLearned: Boolean = true,
  ): Long

  suspend fun setRuleEnabled(ruleId: Long, enabled: Boolean)

  suspend fun deleteRule(ruleId: Long)

  suspend fun countCategories(): Int

  suspend fun countRules(): Int
}
