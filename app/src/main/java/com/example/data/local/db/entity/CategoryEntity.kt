package com.example.data.local.db.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.domain.model.Category

@Entity(
  tableName = "categories",
  indices = [Index(value = ["name"], unique = true)],
)
data class CategoryEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val name: String,
  val iconKey: String,
  val colorHex: Long,
  val isSystem: Boolean = false,
  val isInternalTransfer: Boolean = false,
  val isCustom: Boolean = false,
  val sortOrder: Int = 0,
) {
  fun toDomain(): Category =
    Category(
      id = id,
      name = name,
      iconKey = iconKey,
      colorHex = colorHex,
      isSystem = isSystem,
      isInternalTransfer = isInternalTransfer,
      isCustom = isCustom,
      sortOrder = sortOrder,
    )

  companion object {
    fun fromDomain(category: Category): CategoryEntity =
      CategoryEntity(
        id = category.id,
        name = category.name,
        iconKey = category.iconKey,
        colorHex = category.colorHex,
        isSystem = category.isSystem,
        isInternalTransfer = category.isInternalTransfer,
        isCustom = category.isCustom,
        sortOrder = category.sortOrder,
      )
  }
}
