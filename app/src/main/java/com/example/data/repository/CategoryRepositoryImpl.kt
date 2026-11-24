package com.example.data.repository

import com.example.data.local.db.DatabaseSeeder
import com.example.data.local.db.dao.CategoryDao
import com.example.data.local.db.dao.CategoryRuleDao
import com.example.data.local.db.entity.CategoryEntity
import com.example.data.local.db.entity.CategoryRuleEntity
import com.example.domain.model.Category
import com.example.domain.model.CategoryRule
import com.example.domain.model.RuleMatchType
import com.example.domain.repository.CategoryRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Singleton
class CategoryRepositoryImpl @Inject constructor(
  private val categoryDao: CategoryDao,
  private val categoryRuleDao: CategoryRuleDao,
  private val databaseSeeder: DatabaseSeeder,
) : CategoryRepository {

  override fun observeCategories(): Flow<List<Category>> =
    categoryDao.observeAllCategories().map { list -> list.map { it.toDomain() } }

  override fun observeRules(): Flow<List<CategoryRule>> =
    categoryRuleDao.observeAllRules().map { list -> list.map { it.toDomain() } }

  override suspend fun seedDefaultsIfEmpty() {
    databaseSeeder.seedIfEmpty()
  }

  override suspend fun createCustomCategory(
    name: String,
    iconKey: String,
    colorHex: Long,
  ): Long {
    val existing = categoryDao.findByName(name.trim())
    if (existing != null) return existing.id
    return categoryDao.insert(
      CategoryEntity(
        name = name.trim(),
        iconKey = iconKey,
        colorHex = colorHex,
        isSystem = false,
        isInternalTransfer = false,
        isCustom = true,
        sortOrder = 50,
      )
    )
  }

  override suspend fun addOrUpdateRule(
    pattern: String,
    matchType: RuleMatchType,
    categoryId: Long,
    priority: Int,
    isUserLearned: Boolean,
  ): Long {
    val cleanPattern = pattern.trim()
    val existing = categoryRuleDao.findMatchingRule(cleanPattern, matchType)
    return if (existing != null) {
      categoryRuleDao.insert(
        existing.copy(
          pattern = cleanPattern,
          categoryId = categoryId,
          priority = priority,
          isUserLearned = isUserLearned,
          isEnabled = true,
        )
      )
    } else {
      categoryRuleDao.insert(
        CategoryRuleEntity(
          pattern = cleanPattern,
          matchType = matchType,
          categoryId = categoryId,
          priority = priority,
          isUserLearned = isUserLearned,
          isEnabled = true,
        )
      )
    }
  }

  override suspend fun setRuleEnabled(ruleId: Long, enabled: Boolean) {
    categoryRuleDao.setRuleEnabled(ruleId, enabled)
  }

  override suspend fun deleteRule(ruleId: Long) {
    categoryRuleDao.deleteById(ruleId)
  }

  override suspend fun countCategories(): Int = categoryDao.count()

  override suspend fun countRules(): Int = categoryRuleDao.count()
}
