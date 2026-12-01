package com.example.data.local.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.local.db.entity.CategoryEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface CategoryDao {
  @Query("SELECT * FROM categories WHERE deletedAtMillis IS NULL ORDER BY sortOrder ASC, name ASC")
  fun observeAllCategories(): Flow<List<CategoryEntity>>

  @Query("SELECT * FROM categories WHERE deletedAtMillis IS NULL ORDER BY sortOrder ASC, name ASC")
  suspend fun getAllCategories(): List<CategoryEntity>

  @Query("SELECT * FROM categories ORDER BY sortOrder ASC, id ASC")
  suspend fun getAllCategoriesIncludingDeleted(): List<CategoryEntity>

  @Query("SELECT COUNT(*) FROM categories WHERE syncPending = 1")
  fun observePendingSyncCount(): Flow<Int>

  @Query("SELECT COUNT(*) FROM categories WHERE deletedAtMillis IS NULL")
  suspend fun count(): Int

  @Query("SELECT * FROM categories WHERE name = :name COLLATE NOCASE LIMIT 1")
  suspend fun findByName(name: String): CategoryEntity?

  @Query("SELECT * FROM categories WHERE syncId = :syncId LIMIT 1")
  suspend fun findBySyncId(syncId: String): CategoryEntity?

  @Query("SELECT * FROM categories WHERE isInternalTransfer = 1 AND deletedAtMillis IS NULL LIMIT 1")
  suspend fun findInternalTransferCategory(): CategoryEntity?

  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun insert(category: CategoryEntity): Long

  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun insertAll(categories: List<CategoryEntity>): List<Long>

  @Update suspend fun update(category: CategoryEntity)

  @Query(
    """
    UPDATE categories
    SET syncPending = 0
    WHERE id = :id AND clientUpdatedAtMillis <= :syncedAtMillis
    """
  )
  suspend fun markSynced(id: Long, syncedAtMillis: Long)

  @Query(
    """
    UPDATE categories
    SET deletedAtMillis = :deletedAtMillis,
        clientUpdatedAtMillis = :deletedAtMillis,
        syncPending = 1
    WHERE id = :id AND isSystem = 0
    """
  )
  suspend fun deleteCustomById(id: Long, deletedAtMillis: Long = System.currentTimeMillis())
}
