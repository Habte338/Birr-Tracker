package com.example.domain.repository

import com.example.domain.model.Budget
import java.math.BigDecimal
import kotlinx.coroutines.flow.Flow

interface BudgetRepository {
  fun observeBudgetsForMonth(yearMonth: String): Flow<List<Budget>>

  suspend fun getBudgetsForMonth(yearMonth: String): List<Budget>

  suspend fun upsertBudgetLimit(
    categoryId: Long,
    yearMonth: String,
    monthlyLimit: BigDecimal,
  ): Long

  suspend fun updateAlertFlags(
    budgetId: Long,
    alert80Triggered: Boolean,
    alert100Triggered: Boolean,
  )

  suspend fun deleteBudget(budgetId: Long)
}
