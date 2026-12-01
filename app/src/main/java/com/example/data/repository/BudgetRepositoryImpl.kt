package com.example.data.repository

import com.example.data.local.db.dao.BudgetDao
import com.example.data.local.db.dao.CategoryDao
import com.example.data.local.db.entity.BudgetEntity
import com.example.domain.model.Budget
import com.example.domain.model.Money
import com.example.domain.model.SyncIds
import com.example.domain.repository.BudgetRepository
import java.math.BigDecimal
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Singleton
class BudgetRepositoryImpl @Inject constructor(
  private val budgetDao: BudgetDao,
  private val categoryDao: CategoryDao? = null,
) : BudgetRepository {

  override fun observeBudgetsForMonth(yearMonth: String): Flow<List<Budget>> =
    budgetDao.observeByMonth(yearMonth).map { list -> list.map { it.toDomain() } }

  override suspend fun getBudgetsForMonth(yearMonth: String): List<Budget> =
    budgetDao.getByMonth(yearMonth).map { it.toDomain() }

  override suspend fun upsertBudgetLimit(
    categoryId: Long,
    yearMonth: String,
    monthlyLimit: BigDecimal,
  ): Long {
    require(monthlyLimit > BigDecimal.ZERO) { "Monthly budget limit must be positive." }
    val now = System.currentTimeMillis()
    val normalizedLimit = Money.normalizeScale(monthlyLimit)
    val existing = budgetDao.findByCategoryAndMonth(categoryId, yearMonth)
    val categorySyncId =
      categoryDao?.getAllCategoriesIncludingDeleted()?.firstOrNull { it.id == categoryId }
        ?.let { it.syncId.ifBlank { SyncIds.categorySyncId(it.name) } }
        ?: "cat_$categoryId"
    val resolvedSyncId = SyncIds.budgetSyncId(yearMonth, categorySyncId)
    val entity =
      if (existing != null) {
        val wasDeleted = existing.deletedAtMillis != null
        val limitIncreased = normalizedLimit > existing.monthlyLimit || wasDeleted
        existing.copy(
          monthlyLimit = normalizedLimit,
          alert80Triggered = if (limitIncreased) false else existing.alert80Triggered,
          alert100Triggered = if (limitIncreased) false else existing.alert100Triggered,
          syncId = existing.syncId.ifBlank { resolvedSyncId },
          clientUpdatedAtMillis = now,
          deletedAtMillis = null,
          syncPending = true,
        )
      } else {
        BudgetEntity(
          categoryId = categoryId,
          yearMonth = yearMonth,
          monthlyLimit = normalizedLimit,
          syncId = resolvedSyncId,
          clientUpdatedAtMillis = now,
          deletedAtMillis = null,
          syncPending = true,
        )
      }
    val rowId = budgetDao.upsert(entity)
    return if (existing != null && existing.id > 0L) existing.id else rowId
  }

  override suspend fun updateAlertFlags(
    budgetId: Long,
    alert80Triggered: Boolean,
    alert100Triggered: Boolean,
  ) {
    budgetDao.updateAlertFlags(budgetId, alert80Triggered, alert100Triggered)
  }

  override suspend fun deleteBudget(budgetId: Long) {
    budgetDao.deleteById(budgetId)
  }
}
