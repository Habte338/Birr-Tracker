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
  @Query("SELECT * FROM accounts WHERE isArchived = 0 ORDER BY senderType ASC, displayName ASC")
  fun observeActiveAccounts(): Flow<List<AccountEntity>>

  @Query("SELECT * FROM accounts ORDER BY senderType ASC, displayName ASC")
  fun observeAllAccounts(): Flow<List<AccountEntity>>

  @Query("SELECT COUNT(*) FROM accounts")
  suspend fun count(): Int

  @Query("SELECT * FROM accounts WHERE accountKey = :accountKey LIMIT 1")
  suspend fun findByAccountKey(accountKey: String): AccountEntity?

  @Query("SELECT * FROM accounts WHERE id = :id LIMIT 1")
  suspend fun findById(id: Long): AccountEntity?

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insert(account: AccountEntity): Long

  @Update suspend fun update(account: AccountEntity)

  @Query("UPDATE accounts SET displayName = :displayName WHERE id = :accountId")
  suspend fun renameAccount(accountId: Long, displayName: String)

  @Query(
    """
    UPDATE accounts
    SET currentBalance = :balance,
        lastBalanceUpdatedAt = :updatedAt,
        hasBalanceDiscrepancy = :hasDiscrepancy
    WHERE id = :accountId
    """
  )
  suspend fun updateBalance(
    accountId: Long,
    balance: BigDecimal?,
    updatedAt: Long,
    hasDiscrepancy: Boolean,
  )
}
