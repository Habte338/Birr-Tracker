package com.example.data.local.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.local.db.entity.EqubContributionEntity
import com.example.data.local.db.entity.EqubGroupEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface EqubDao {
  @Query("SELECT * FROM equb_groups WHERE isArchived = 0 ORDER BY nextDueMillis ASC, id DESC")
  fun observeActiveGroups(): Flow<List<EqubGroupEntity>>

  @Query("SELECT * FROM equb_groups ORDER BY isArchived ASC, nextDueMillis ASC, id DESC")
  fun observeAllGroups(): Flow<List<EqubGroupEntity>>

  @Query("SELECT * FROM equb_groups ORDER BY id ASC")
  suspend fun getAllGroups(): List<EqubGroupEntity>

  @Query("SELECT * FROM equb_contributions WHERE equbId = :equbId ORDER BY roundNumber DESC, paidAtMillis DESC")
  fun observeContributionsForGroup(equbId: Long): Flow<List<EqubContributionEntity>>

  @Query("SELECT * FROM equb_contributions ORDER BY paidAtMillis DESC")
  fun observeAllContributions(): Flow<List<EqubContributionEntity>>

  @Query("SELECT * FROM equb_contributions ORDER BY id ASC")
  suspend fun getAllContributions(): List<EqubContributionEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertGroup(group: EqubGroupEntity): Long

  @Update suspend fun updateGroup(group: EqubGroupEntity)

  @Query("DELETE FROM equb_groups WHERE id = :id")
  suspend fun deleteGroupById(id: Long)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertContribution(contribution: EqubContributionEntity): Long

  @Query("DELETE FROM equb_contributions WHERE id = :id")
  suspend fun deleteContributionById(id: Long)
}
