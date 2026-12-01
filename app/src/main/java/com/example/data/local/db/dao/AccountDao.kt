package com.example.data.local.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.local.db.entity.AccountEntity
import java.math.BigDecimal
import kotlinx.coroutines.flow.Flow

@Dao
interface AccountDao {
  @Query("SELECT * FROM accounts WHERE isArchived = 0 AND deletedAtMillis IS NULL ORDER BY senderType ASC, displayName ASC")
  fun observeActiveAccounts(): Flow<List<AccountEntity>>

  @Query("SELECT * FROM accounts WHERE deletedAtMillis IS NULL ORDER BY senderType ASC, displayName ASC")
  fun observeAllAccounts(): Flow<List<AccountEntity>>

  @Query("SELECT * FROM accounts ORDER BY id ASC")
  suspend fun getAllAccountsIncludingDeleted(): List<AccountEntity>

  @Query("SELECT COUNT(*) FROM accounts WHERE syncPending = 1")
  fun observePendingSyncCount(): Flow<Int>

  @Query("SELECT COUNT(*) FROM accounts WHERE deletedAtMillis IS NULL")
  suspend fun count(): Int

  @Query("SELECT * FROM accounts WHERE accountKey = :accountKey LIMIT 1")
  suspend fun findByAccountKey(accountKey: String): AccountEntity?

  @Query("SELECT * FROM accounts WHERE syncId = :syncId LIMIT 1")
  suspend fun findBySyncId(syncId: String): AccountEntity?

  @Query("SELECT * FROM accounts WHERE id = :id LIMIT 1")
  suspend fun findById(id: Long): AccountEntity?

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insert(account: AccountEntity): Long

  @Update suspend fun update(account: AccountEntity)

  @Query(
    """
    UPDATE accounts
    SET displayName = :displayName,
        clientUpdatedAtMillis = :updatedAtMillis,
        syncPending = 1
    WHERE id = :accountId
    """
  )
  suspend fun renameAccount(
    accountId: Long,
    displayName: String,
    updatedAtMillis: Long = System.currentTimeMillis(),
  )

  @Query(
    """
    UPDATE accounts
    SET currentBalance = :balance,
        lastBalanceUpdatedAt = :updatedAt,
        hasBalanceDiscrepancy = :hasDiscrepancy,
        clientUpdatedAtMillis = :syncedAtMillis,
        syncPending = 1
    WHERE id = :accountId
    """
  )
  suspend fun updateBalance(
    accountId: Long,
    balance: BigDecimal?,
    updatedAt: Long,
    hasDiscrepancy: Boolean,
    syncedAtMillis: Long = System.currentTimeMillis(),
  )

  @Query(
    """
    UPDATE accounts
    SET syncPending = 0
    WHERE id = :accountId AND clientUpdatedAtMillis <= :syncedAtMillis
    """
  )
  suspend fun markSynced(accountId: Long, syncedAtMillis: Long)
}
