package com.example.data.local.db.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.domain.model.Money
import com.example.domain.model.SavingsGoal
import com.example.domain.model.TransactionSplit
import java.math.BigDecimal

@Entity(
  tableName = "savings_goals",
  indices = [Index(value = ["isCompleted"])],
)
data class SavingsGoalEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val name: String,
  val targetAmount: BigDecimal,
  val currentAmount: BigDecimal = Money.ZERO,
  val currency: String = Money.DEFAULT_CURRENCY,
  val targetDateMillis: Long? = null,
  val iconKey: String = "savings",
  val colorHex: Long = 0xFF0C6B53,
  val isCompleted: Boolean = false,
  val notes: String? = null,
  val createdAtMillis: Long = System.currentTimeMillis(),
) {
  fun toDomain(): SavingsGoal =
    SavingsGoal(
      id = id,
      name = name,
      targetAmount = targetAmount,
      currentAmount = currentAmount,
      currency = currency,
      targetDateMillis = targetDateMillis,
      iconKey = iconKey,
      colorHex = colorHex,
      isCompleted = isCompleted,
      notes = notes,
      createdAtMillis = createdAtMillis,
    )

  companion object {
    fun fromDomain(goal: SavingsGoal): SavingsGoalEntity =
      SavingsGoalEntity(
        id = goal.id,
        name = goal.name,
        targetAmount = goal.targetAmount,
        currentAmount = goal.currentAmount,
        currency = goal.currency,
        targetDateMillis = goal.targetDateMillis,
        iconKey = goal.iconKey,
        colorHex = goal.colorHex,
        isCompleted = goal.isCompleted,
        notes = goal.notes,
        createdAtMillis = goal.createdAtMillis,
      )
  }
}

@Entity(
  tableName = "transaction_splits",
  foreignKeys = [
    ForeignKey(
      entity = TransactionEntity::class,
      parentColumns = ["id"],
      childColumns = ["transactionId"],
      onDelete = ForeignKey.CASCADE,
    ),
    ForeignKey(
      entity = CategoryEntity::class,
      parentColumns = ["id"],
      childColumns = ["categoryId"],
      onDelete = ForeignKey.SET_NULL,
    ),
  ],
  indices = [
    Index(value = ["transactionId"]),
    Index(value = ["categoryId"]),
  ],
)
data class TransactionSplitEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val transactionId: Long,
  val categoryId: Long?,
  val amount: BigDecimal,
  val note: String? = null,
) {
  fun toDomain(): TransactionSplit =
    TransactionSplit(
      id = id,
      transactionId = transactionId,
      categoryId = categoryId,
      amount = amount,
      note = note,
    )

  companion object {
    fun fromDomain(split: TransactionSplit): TransactionSplitEntity =
      TransactionSplitEntity(
        id = split.id,
        transactionId = split.transactionId,
        categoryId = split.categoryId,
        amount = split.amount,
        note = split.note,
      )
  }
}
