package com.example.data.local.db.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.domain.model.CategoryRule
import com.example.domain.model.RuleMatchType

@Entity(
  tableName = "category_rules",
  foreignKeys = [
    ForeignKey(
      entity = CategoryEntity::class,
      parentColumns = ["id"],
      childColumns = ["categoryId"],
      onDelete = ForeignKey.CASCADE,
    ),
  ],
  indices = [
    Index(value = ["categoryId"]),
    Index(value = ["priority"]),
  ],
)
data class CategoryRuleEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val pattern: String,
  val matchType: RuleMatchType,
  val categoryId: Long,
  val priority: Int = 100,
  val isUserLearned: Boolean = false,
  val isEnabled: Boolean = true,
) {
  fun toDomain(): CategoryRule =
    CategoryRule(
      id = id,
      pattern = pattern,
      matchType = matchType,
      categoryId = categoryId,
      priority = priority,
      isUserLearned = isUserLearned,
      isEnabled = isEnabled,
    )

  companion object {
    fun fromDomain(rule: CategoryRule): CategoryRuleEntity =
      CategoryRuleEntity(
        id = rule.id,
        pattern = rule.pattern,
        matchType = rule.matchType,
        categoryId = rule.categoryId,
        priority = rule.priority,
        isUserLearned = rule.isUserLearned,
        isEnabled = rule.isEnabled,
      )
  }
}
