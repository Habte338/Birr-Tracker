package com.example.data.local.db.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.domain.model.Category
import com.example.domain.model.SyncIds

@Entity(
  tableName = "categories",
  indices = [
    Index(value = ["name"], unique = true),
    Index(value = ["syncId"]),
  ],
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
  val syncId: String = SyncIds.categorySyncId(name),
  val clientUpdatedAtMillis: Long = System.currentTimeMillis(),
  val deletedAtMillis: Long? = null,
  val syncPending: Boolean = true,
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
      syncId = syncId.ifBlank { SyncIds.categorySyncId(name) },
      clientUpdatedAtMillis = clientUpdatedAtMillis,
      deletedAtMillis = deletedAtMillis,
      syncPending = syncPending,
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
        syncId = category.syncId.ifBlank { SyncIds.categorySyncId(category.name) },
        clientUpdatedAtMillis = category.clientUpdatedAtMillis,
        deletedAtMillis = category.deletedAtMillis,
        syncPending = category.syncPending,
      )
  }
}
