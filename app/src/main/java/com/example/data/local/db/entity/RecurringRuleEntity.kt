package com.example.data.local.db.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.domain.model.Money
import com.example.domain.model.RecurringFrequency
import com.example.domain.model.RecurringRule
import com.example.domain.model.TransactionType
import java.math.BigDecimal

@Entity(
  tableName = "recurring_rules",
  indices = [
    Index(value = ["isEnabled"]),
    Index(value = ["nextDueMillis"]),
  ],
)
data class RecurringRuleEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val title: String,
  val amount: BigDecimal,
  val currency: String = Money.DEFAULT_CURRENCY,
  val type: TransactionType = TransactionType.EXPENSE,
  val categoryId: Long? = null,
  val accountId: Long? = null,
  val frequency: RecurringFrequency = RecurringFrequency.MONTHLY,
  val customIntervalDays: Int = 30,
  val nextDueMillis: Long,
  val reminderDaysBefore: Int = 2,
  val autoCreateEntry: Boolean = false,
  val isEnabled: Boolean = true,
  val lastTriggeredMillis: Long? = null,
  val notes: String? = null,
  val createdAtMillis: Long = System.currentTimeMillis(),
) {
  fun toDomain(): RecurringRule =
    RecurringRule(
      id = id,
      title = title,
      amount = amount,
      currency = currency,
      type = type,
      categoryId = categoryId,
      accountId = accountId,
      frequency = frequency,
      customIntervalDays = customIntervalDays,
      nextDueMillis = nextDueMillis,
      reminderDaysBefore = reminderDaysBefore,
      autoCreateEntry = autoCreateEntry,
      isEnabled = isEnabled,
      lastTriggeredMillis = lastTriggeredMillis,
      notes = notes,
      createdAtMillis = createdAtMillis,
    )

  companion object {
    fun fromDomain(rule: RecurringRule): RecurringRuleEntity =
      RecurringRuleEntity(
        id = rule.id,
        title = rule.title,
        amount = rule.amount,
        currency = rule.currency,
        type = rule.type,
        categoryId = rule.categoryId,
        accountId = rule.accountId,
        frequency = rule.frequency,
        customIntervalDays = rule.customIntervalDays,
        nextDueMillis = rule.nextDueMillis,
        reminderDaysBefore = rule.reminderDaysBefore,
        autoCreateEntry = rule.autoCreateEntry,
        isEnabled = rule.isEnabled,
        lastTriggeredMillis = rule.lastTriggeredMillis,
        notes = rule.notes,
        createdAtMillis = rule.createdAtMillis,
      )
  }
}
