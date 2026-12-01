package com.example.data.local.db.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.domain.model.Budget
import com.example.domain.model.SyncIds
import java.math.BigDecimal

/**
 * Reserved schema for Phase 5 monthly budgets and 80%/100% alerts.
 */
@Entity(
  tableName = "budgets",
  foreignKeys = [
    ForeignKey(
      entity = CategoryEntity::class,
      parentColumns = ["id"],
      childColumns = ["categoryId"],
      onDelete = ForeignKey.CASCADE,
    ),
  ],
  indices = [
    Index(value = ["categoryId", "yearMonth"], unique = true),
    Index(value = ["syncId"]),
  ],
)
data class BudgetEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val categoryId: Long,
  val yearMonth: String,
  val monthlyLimit: BigDecimal,
  val alert80Triggered: Boolean = false,
  val alert100Triggered: Boolean = false,
  val syncId: String = SyncIds.sanitizeDocId("${yearMonth}_cat_$categoryId", prefix = "bgt"),
  val clientUpdatedAtMillis: Long = System.currentTimeMillis(),
  val deletedAtMillis: Long? = null,
  val syncPending: Boolean = true,
) {
  fun toDomain(): Budget =
    Budget(
      id = id,
      categoryId = categoryId,
      yearMonth = yearMonth,
      monthlyLimit = monthlyLimit,
      alert80Triggered = alert80Triggered,
      alert100Triggered = alert100Triggered,
      syncId = syncId,
      clientUpdatedAtMillis = clientUpdatedAtMillis,
      deletedAtMillis = deletedAtMillis,
      syncPending = syncPending,
    )

  companion object {
    fun fromDomain(budget: Budget): BudgetEntity =
      BudgetEntity(
        id = budget.id,
        categoryId = budget.categoryId,
        yearMonth = budget.yearMonth,
        monthlyLimit = budget.monthlyLimit,
        alert80Triggered = budget.alert80Triggered,
        alert100Triggered = budget.alert100Triggered,
        syncId =
          budget.syncId.ifBlank {
            SyncIds.sanitizeDocId("${budget.yearMonth}_cat_${budget.categoryId}", prefix = "bgt")
          },
        clientUpdatedAtMillis = budget.clientUpdatedAtMillis,
        deletedAtMillis = budget.deletedAtMillis,
        syncPending = budget.syncPending,
      )
  }
}
