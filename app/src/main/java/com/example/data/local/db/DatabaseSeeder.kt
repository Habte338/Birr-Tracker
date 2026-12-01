package com.example.data.local.db

import com.example.data.local.db.dao.CategoryDao
import com.example.data.local.db.dao.CategoryRuleDao
import com.example.data.local.db.entity.CategoryEntity
import com.example.data.local.db.entity.CategoryRuleEntity
import com.example.domain.model.RuleMatchType
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Seeds the 14 default user categories, the system Internal Transfer category, and the starter
 * keyword categorization rules specified for Birr Tracker. Safe to invoke idempotently.
 */
@Singleton
class DatabaseSeeder @Inject constructor(
  private val categoryDao: CategoryDao,
  private val categoryRuleDao: CategoryRuleDao,
) {

  suspend fun seedIfEmpty() {
    if (categoryDao.count() == 0) {
      categoryDao.insertAll(
        DEFAULT_CATEGORIES.map { it.copy(clientUpdatedAtMillis = 1L, syncPending = false) }
      )
    }
    if (categoryRuleDao.count() == 0) {
      val categoriesByName = categoryDao.getAllCategories().associateBy { it.name }
      val starterRules =
        buildStarterRules(categoriesByName).map {
          it.copy(clientUpdatedAtMillis = 1L, syncPending = false)
        }
      if (starterRules.isNotEmpty()) {
        categoryRuleDao.insertAll(starterRules)
      }
    }
  }

  private fun buildStarterRules(categoriesByName: Map<String, CategoryEntity>): List<CategoryRuleEntity> {
    val rules = mutableListOf<CategoryRuleEntity>()

    categoriesByName["Internal Transfer"]?.let { internal ->
      rules += CategoryRuleEntity(
        pattern = "A/r Tele Birr",
        matchType = RuleMatchType.KEYWORD,
        categoryId = internal.id,
        priority = 10,
        isUserLearned = false,
      )
    }

    categoriesByName["Airtime & Data"]?.let { airtime ->
      listOf("package", "Ethio telecom", "airtime").forEachIndexed { idx, pattern ->
        rules += CategoryRuleEntity(
          pattern = pattern,
          matchType = RuleMatchType.KEYWORD,
          categoryId = airtime.id,
          priority = 20 + idx,
          isUserLearned = false,
        )
      }
    }

    categoriesByName["Utilities"]?.let { utilities ->
      listOf("Water and Sewerage", "EEU", "Electric").forEachIndexed { idx, pattern ->
        rules += CategoryRuleEntity(
          pattern = pattern,
          matchType = RuleMatchType.KEYWORD,
          categoryId = utilities.id,
          priority = 30 + idx,
          isUserLearned = false,
        )
      }
    }

    return rules
  }

  companion object {
    val DEFAULT_CATEGORIES: List<CategoryEntity> =
      listOf(
        CategoryEntity(name = "Food", iconKey = "restaurant", colorHex = 0xFFD97706, sortOrder = 1),
        CategoryEntity(name = "Transport", iconKey = "directions_car", colorHex = 0xFF0284C7, sortOrder = 2),
        CategoryEntity(name = "Rent", iconKey = "home", colorHex = 0xFF7C3AED, sortOrder = 3),
        CategoryEntity(name = "Utilities", iconKey = "bolt", colorHex = 0xFF0D9488, sortOrder = 4),
        CategoryEntity(name = "Airtime & Data", iconKey = "cell_tower", colorHex = 0xFF2563EB, sortOrder = 5),
        CategoryEntity(name = "Shopping", iconKey = "shopping_bag", colorHex = 0xFFDB2777, sortOrder = 6),
        CategoryEntity(name = "Health", iconKey = "medical_services", colorHex = 0xFFDC2626, sortOrder = 7),
        CategoryEntity(name = "Education", iconKey = "school", colorHex = 0xFF4F46E5, sortOrder = 8),
        CategoryEntity(name = "Entertainment", iconKey = "movie", colorHex = 0xFF9333EA, sortOrder = 9),
        CategoryEntity(name = "Savings", iconKey = "savings", colorHex = 0xFF059669, sortOrder = 10),
        CategoryEntity(name = "Salary", iconKey = "payments", colorHex = 0xFF15803D, sortOrder = 11),
        CategoryEntity(name = "Business", iconKey = "storefront", colorHex = 0xFF0F766E, sortOrder = 12),
        CategoryEntity(name = "Gifts", iconKey = "card_giftcard", colorHex = 0xFFE11D48, sortOrder = 13),
        CategoryEntity(name = "Other", iconKey = "category", colorHex = 0xFF64748B, sortOrder = 14),
        CategoryEntity(
          name = "Internal Transfer",
          iconKey = "swap_horiz",
          colorHex = 0xFF475569,
          isSystem = true,
          isInternalTransfer = true,
          sortOrder = 99,
        ),
      )
  }
}
